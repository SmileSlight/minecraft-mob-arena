package dev.mobarena.fullmod.server;

import com.mojang.math.Transformation;
import dev.mobarena.fullmod.Wire;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Inlaid springboards in Crown Court. A visit never changes the saved pavement or adds world entities. */
final class HubLaunchPads implements AutoCloseable {
    private static final int COOLDOWN = 40; // 20 Hz hub ticks, including the flight
    private static final int SKY = 0x77E8FF, SUN = 0xFFCF56, ROSE = 0xFF9FBC, DUSK = 0xD8A4FF, JADE = 0x76F3C2;

    record Pad(String destination, Vec3 base, Vec3 landing, int ticks, float lift, int color) {
        Vec3 forward() { return landing.subtract(base).multiply(1, 0, 1).normalize(); }

        Quaternionf rotation(int wing) {
            Vec3 dir = forward();
            return new Quaternionf().rotateY((float)Math.atan2(dir.x, dir.z) + wing * .65f);
        }

        Vec3 point(double side, double up, double along) {
            Vec3 dir = forward();
            return base.add(side * dir.z + along * dir.x, up, along * dir.z - side * dir.x);
        }

        boolean covers(Vec3 feet, double margin) {
            Vec3 offset = feet.subtract(base);
            Vec3 dir = forward();
            return Math.abs(offset.y) <= .08 + margin && Math.abs(offset.dot(dir)) <= .9 + margin
                    && Math.abs(offset.x * dir.z - offset.z * dir.x) <= .8 + margin;
        }
    }

    // Leave the cardinal paths through spawn clear. Land outside each portal, including its exit margin.
    static final List<Pad> PADS = List.of(
            route("北门 · 对战广场", -3, 0, -7, -3, 5, -34, 26, 7, SKY),
            route("南庭 · 飞越喷泉", 3, 0, 6, 3, 4, 24, 34, 12, JADE),
            route("西翼 · 商店", -7, 0, 3, -29, 0, 3, 20, 4, SUN),
            route("东翼 · 社交", 7, 0, 3, 29, 0, 3, 20, 4, ROSE),
            route("西北 · 训练场前庭", -14, 0, -5, -25, 3, -19, 22, 5.5f, SUN),
            route("东北 · 跑酷前庭", 14, 0, -5, 25, 3, -19, 22, 5.5f, DUSK),
            route("南向 · 返回王城中心", 3, 5, -34, 3, 0, -4, 28, 8, SKY),
            route("北向 · 返回王城中心", -3, 4, 24, -3, 0, 3, 32, 11, JADE),
            route("西南 · 空中长廊", -10, 0, 16, -19, 17, 40, 36, 10, DUSK),
            route("东南 · 空中长廊", 10, 0, 16, 19, 17, 40, 36, 10, DUSK));

    private static Pad route(String name, int x, int y, int z, int tx, int ty, int tz, int ticks, float arc, int color) {
        return new Pad(name, HubTerrain.point(x, y, z), HubTerrain.point(tx, ty, tz), ticks, arc, color);
    }

    /** One entry per physical step. A sneaking crossing, teleport or blocked attempt consumes the edge. */
    static final class Visit {
        private Vec3 previous;
        private Pad held, flight, hint;
        private int cooldown, notice;

        boolean step(Vec3 feet, Pad pad, boolean enabled) {
            boolean nearby = previous != null && previous.distanceToSqr(feet) <= 4;
            previous = feet;
            if (cooldown > 0) cooldown--;
            if (held != null && !held.covers(feet, .3)) held = null;
            if (pad == null || held != null) return false;
            held = pad;
            return enabled && nearby && cooldown == 0;
        }

        void launched(Pad pad) {
            flight = pad;
            cooldown = COOLDOWN;
        }
    }

    private final ServerLevel level;
    private final Map<ServerPlayer, Visit> visitors = new HashMap<>();
    private final ClientboundBundlePacket show;
    private final ClientboundRemoveEntitiesPacket hide;

    HubLaunchPads(ServerLevel level) {
        this.level = level;
        var art = new Art(level);
        for (var pad : PADS) art.build(pad);
        show = new ClientboundBundlePacket(List.copyOf(art.packets));
        hide = new ClientboundRemoveEntitiesPacket(art.ids.stream().mapToInt(Integer::intValue).toArray());
    }

    void tick(HubParkour course) {
        visitors.keySet().removeIf(player -> {
            if (present(player, course)) return false;
            leave(player);
            return true;
        });
        for (var player : level.players()) {
            if (!present(player, course)) continue;
            var visit = visitors.computeIfAbsent(player, p -> {
                p.connection.send(show);
                return new Visit();
            });
            update(player, visit);
        }
    }

    private boolean present(ServerPlayer p, HubParkour course) {
        if (p.level() != level || p.isRemoved() || !p.isAlive() || p.isSpectator() || MatchBot.isBot(p)
                || !HubTerrain.inside(p.position()) || !HubServer.free(p) || course.playing(p)
                || p.connection == null || !p.connection.isAcceptingMessages() || !p.connection.hasClientLoaded()) return false;
        var room = MatchRooms.room(p);
        return room == null || room.preparing();
    }

    // Cancel before a room transition or hub teleport so a late motion step cannot undo it.
    void cancel(ServerPlayer player) {
        var visit = visitors.get(player);
        if (visit == null) return;
        visit.previous = null;
        if (visit.flight == null) return;
        visit.flight = null;
        if (ServerMotion.active(player) && HubServer.free(player)) ServerMotion.cancel(player);
    }

    private void leave(ServerPlayer player) {
        cancel(player);
        if (player.connection != null && player.connection.isAcceptingMessages()) player.connection.send(hide);
    }

    @Override public void close() {
        visitors.keySet().forEach(this::leave);
        visitors.clear();
    }

    private void update(ServerPlayer p, Visit visit) {
        Vec3 feet = p.position();
        boolean moving = ServerMotion.active(p);
        boolean walking = !moving && !p.isPassenger() && !p.isFallFlying() && !p.getAbilities().flying
                && p.containerMenu == p.inventoryMenu;
        Pad near = null;
        if (walking && p.onGround()) {
            for (var pad : PADS) if (feet.distanceToSqr(pad.base) < 8) {
                near = pad;
                break;
            }
        }
        boolean launch = visit.step(feet, near != null && near.covers(feet, 0) ? near : null,
                walking && !p.isShiftKeyDown());
        if (visit.flight != null) {
            p.resetFallDistance();
            if (moving) {
                if (visit.cooldown % 3 == 0) level.sendParticles(new DustParticleOptions(visit.flight.color, .9f),
                        feet.x, feet.y + .15, feet.z, 4, .13, .08, .13, .01);
                return;
            }
            if (feet.distanceToSqr(visit.flight.landing) < 1) {
                level.sendParticles(ParticleTypes.END_ROD, feet.x, feet.y + .1, feet.z, 14, .5, .04, .5, .035);
                level.playSound(null, feet.x, feet.y, feet.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, .55f, 1.55f);
            }
            visit.flight = null;
        }
        if (near == null) {
            visit.hint = null;
            return;
        }
        if (launch) {
            // ServerMotion sweeps the player's entire body through loaded chunks and checks again in flight.
            if (!ServerPlayNetworking.canSend(p, Wire.Motion.TYPE) || !supported(near.landing)
                    || !ServerMotion.move(p, near.landing, near.ticks, near.lift, 0, false)) {
                p.displayClientMessage(Component.literal("弹射路线暂不可用，离开弹力板后可重试").withColor(SUN), true);
                return;
            }
            visit.launched(near);
            p.displayClientMessage(Component.literal("✦  " + near.destination).withColor(near.color), true);
            level.playSound(null, feet.x, feet.y, feet.z, SoundEvents.SLIME_JUMP, SoundSource.BLOCKS, .58f, 1.32f);
            level.sendParticles(ParticleTypes.CLOUD, feet.x, feet.y + .1, feet.z, 18, .42, .05, .42, .07);
            return;
        }
        if (visit.hint != near || --visit.notice <= 0) {
            visit.notice = 48;
            visit.hint = near;
            p.displayClientMessage(Component.literal("弹力板  ·  " + near.destination)
                    .withColor(near.color).append(Component.literal("    踩箭头弹射，潜行可绕过").withColor(0xFFF4DB)), true);
        }
    }

    private boolean supported(Vec3 landing) {
        BlockPos floor = BlockPos.containing(landing).below();
        return level.hasChunkAt(floor) && level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP)
                && level.getFluidState(floor.above()).isEmpty();
    }

    /** Local +Z points down the flight path. Two bright chevrons remain readable with particles disabled. */
    private static final class Art {
        private final ServerLevel level;
        private final List<Packet<? super ClientGamePacketListener>> packets = new ArrayList<>();
        private final List<Integer> ids = new ArrayList<>();

        Art(ServerLevel level) { this.level = level; }

        void build(Pad pad) {
            Block trim = switch (pad.color) {
                case DUSK -> Blocks.AMETHYST_BLOCK;
                case ROSE -> Blocks.PINK_CONCRETE;
                case SUN -> Blocks.GOLD_BLOCK;
                case JADE -> Blocks.EMERALD_BLOCK;
                default -> Blocks.DIAMOND_BLOCK;
            };
            tile(pad, trim, 0, .018, 0, 1.92f, 2.16f, 0);
            tile(pad, Blocks.DEEPSLATE_TILES, 0, .042, 0, 1.69f, 1.92f, 0);
            for (int side : new int[]{-1, 1}) {
                tile(pad, Blocks.SEA_LANTERN, side * .9, .05, 0, .075f, .72f, 0);
                tile(pad, trim, side * .27, .07, -.38, .76f, .19f, side);
                tile(pad, Blocks.OCHRE_FROGLIGHT, side * .27, .07, .32, .76f, .22f, side);
            }
        }

        private void tile(Pad pad, Block block, double side, double up, double along, float width, float length, int wing) {
            var display = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, level);
            display.setBlockState(block.defaultBlockState());
            Vec3 point = pad.point(side, up, along);
            var rotation = pad.rotation(wing);
            var origin = new Vector3f(-width / 2, -.011f, -length / 2).rotate(rotation);
            display.setTransformation(new Transformation(origin, rotation, new Vector3f(width, .022f, length), null));
            display.setWidth(2.5f);
            display.setHeight(.3f);
            display.setViewRange(.64f);
            display.setBrightnessOverride(Brightness.FULL_BRIGHT);
            display.setPos(point);
            var data = display.getEntityData().getNonDefaultValues();
            if (data == null) return;
            ids.add(display.getId());
            packets.add(new ClientboundAddEntityPacket(display.getId(), display.getUUID(),
                    point.x, point.y, point.z, 0, 0, display.getType(), 0, Vec3.ZERO, 0));
            packets.add(new ClientboundSetEntityDataPacket(display.getId(), data));
        }
    }
}
