package dev.mobarena.fullmod.server;

import it.unimi.dsi.fastutil.ints.IntList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ParkourCourse.*;

/** The crown ascent. The landing sequence and the actual island geometry share the same pad data. */
final class HubParkour implements AutoCloseable {
    private static final class Run extends Progress {
        final ServerPlayer player;
        final boolean creative;
        int falls, completed, seconds, notice, elapsed;
        boolean paused;

        Run(ServerPlayer player) {
            this.player = player;
            creative = player.gameMode() == GameType.CREATIVE;
        }
    }

    private final ServerLevel level;
    private final HubBuilder builder;
    private final Map<UUID, Run> runners = new HashMap<>();

    HubParkour(ServerLevel level) {
        this.level = level;
        builder = new HubBuilder(level, "天穹跑酷", X, Y, Z, HALF, LOW, HIGH,
                new ParkourIslands(false), new ParkourIslands(true));
    }

    static boolean inside(Vec3 pos) {
        return pos.y >= Y + LOW && Math.abs(Math.floor(pos.x) - X) <= HALF && Math.abs(Math.floor(pos.z) - Z) <= HALF;
    }

    boolean ready() { return builder.ready(); }
    String error() { return builder.error(); }

    boolean playing(ServerPlayer p) {
        Run run = runners.get(p.getUUID());
        return run != null && run.player == p;
    }

    void enter(ServerPlayer p) {
        if (!ready() || !p.isAlive() || playing(p)) return;
        Run run = new Run(p);
        if (run.creative) p.setGameMode(GameType.ADVENTURE);
        runners.put(p.getUUID(), run);
        respawn(run);
        title(p, "天穹跑酷", STAGES.getFirst().hint(), 36);
    }

    void leave(ServerPlayer p) {
        if (!playing(p)) return;
        Run run = runners.remove(p.getUUID());
        if (run.creative && p.gameMode() == GameType.ADVENTURE) p.setGameMode(GameType.CREATIVE);
    }

    @Override public void close() {
        for (Run run : List.copyOf(runners.values())) leave(run.player);
        builder.close();
    }

    void tick() {
        builder.tick();
        if (!ready() || runners.isEmpty()) return;
        // The finish callback can move a player to the hub or remove another runner via the draft.
        for (Run run : List.copyOf(runners.values())) {
            ServerPlayer p = run.player;
            if (runners.get(p.getUUID()) != run) continue;
            if (p.hasDisconnected() || p.isRemoved() || !p.isAlive() || p.level() != level) {
                leave(p);
                continue;
            }
            p.resetFallDistance();
            if (p.getFoodData().getFoodLevel() < 20) p.getFoodData().setFoodLevel(20);
            if (run.completed > 0) {
                celebrate(run);
                continue;
            }
            advance(run);
        }
    }

    private void advance(Run run) {
        ServerPlayer p = run.player;
        if (run.started) run.elapsed++;
        if (restricted(p)) {
            if (!run.paused) {
                run.paused = true;
                restart(run, "请使用冒险模式，关闭飞行和移动增益");
            }
            return;
        }
        if (run.paused) {
            run.paused = false;
            respawn(run);
            return;
        }
        Result result = run.sample(p.position(), p.onGround());
        switch (result) {
            case FINISHED -> {
                run.seconds = Math.max(1, (run.elapsed + 19) / 20);
                run.completed = 1;
                teleport(p, COURSE.getLast().center(), -90, -18);
                title(p, "王冠加冕", "用时 " + time(run.seconds) + "  ·  失足 " + run.falls + " 次", 38);
                return;
            }
            case STAGE, SAVED -> {
                Stage stage = STAGES.get(run.stage);
                if (result == Result.STAGE)
                    title(p, (run.stage + 1) + "/" + STAGES.size() + "  " + stage.name(), stage.hint(), 26);
                var center = COURSE.get(run.pad).center();
                level.sendParticles(p, ParticleTypes.END_ROD, false, false, center.x, center.y + .3, center.z,
                        24, result == Result.STAGE ? 1.8 : .6, .12, result == Result.STAGE ? 1.8 : .6, .035);
                p.displayClientMessage(Component.literal("◆  进度已保存  ·  " + stage.name()).withColor(0x7DFFD8), true);
                run.notice = 20;
            }
            case BURNED, CLOSED, FELL, MISSED, OUT_OF_RANGE -> {
                restart(run, switch (result) {
                    case BURNED -> "红台过热，请尽快起跳";
                    case CLOSED -> "等绿灯再起跳";
                    case FELL -> "坠落";
                    case MISSED -> "请依次踏过浮台";
                    default -> "超出跳跃范围";
                });
                return;
            }
            case LANDED -> run.notice = 0;
            case MOVING -> { }
        }
        if (run.notice > 0) run.notice--;
        boolean timed = COURSE.get(run.pad).kind() == Kind.SIGNAL || COURSE.get(run.pad).kind() == Kind.EMBER;
        if (run.sinceLanding % (timed ? 2 : 6) == 0) guide(run);
    }

    private static boolean restricted(ServerPlayer p) {
        return p.gameMode() != GameType.ADVENTURE || p.getAbilities().mayfly || p.getAbilities().flying || p.isPassenger()
                || p.isFallFlying() || p.isAutoSpinAttack() || p.hasEffect(MobEffects.LEVITATION)
                || p.hasEffect(MobEffects.SPEED) || p.hasEffect(MobEffects.JUMP_BOOST)
                || p.hasEffect(MobEffects.SLOW_FALLING);
    }

    private void restart(Run run, String reason) {
        run.falls++;
        respawn(run);
        run.notice = 24;
        run.player.displayClientMessage(Component.literal(reason + "  ·  已返回存档点")
                .withStyle(ChatFormatting.GOLD), true);
    }

    private void respawn(Run run) {
        Vec3 at = run.reset(), next = COURSE.get(run.pad + 1).center();
        float yaw = (float)Math.toDegrees(Math.atan2(at.x - next.x, next.z - at.z));
        teleport(run.player, at, yaw, 12);
    }

    private void teleport(ServerPlayer player, Vec3 point, float yaw, float pitch) {
        player.stopRiding();
        player.stopFallFlying();
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        player.teleportTo(level, point.x, point.y, point.z, Set.of(), yaw, pitch, true);
    }

    private void guide(Run run) {
        ServerPlayer p = run.player;
        var stage = STAGES.get(run.stage);
        var pad = COURSE.get(run.pad);
        var next = COURSE.get(run.pad + 1);
        String tip = switch (pad.kind()) {
            case ICE -> "冰面滑行，边缘起跳";
            case TUNNEL -> stage.hint();
            case SIGNAL -> run.air > 0 ? "已通过" : (run.green() ? "绿灯 · 起跳 " : "红灯 · 等待 ") + tenths(run.signalTicks());
            case EMBER -> run.air > 0 ? "已离台" : "红台倒数 " + tenths(run.emberTicks());
            case BRIDGE -> "沿木梁走到金色末端";
            default -> next.kind() == Kind.DROP ? "下落 3 格，看准紫晶台" : pad.gate() ? stage.hint() : "跟随光点";
        };
        int color = switch (pad.kind()) {
            case SIGNAL -> run.green() || run.air > 0 ? 0x58FFA1 : 0xFF5964;
            case EMBER -> run.emberTicks() > 14 ? 0xFFAF50 : 0xFF4747;
            default -> stage.color();
        };
        if (run.notice == 0) {
            p.displayClientMessage(Component.literal("◆ " + (run.stage + 1) + "/" + STAGES.size() + " " + stage.name())
                    .withColor(stage.color()).append(Component.literal("  ·  " + tip).withColor(color))
                    .append(Component.literal("  " + run.pad + "/" + FINISH + "  ").withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(run.started ? time(run.elapsed / 20) : "起步计时")
                            .withStyle(ChatFormatting.GOLD)), true);
        }
        var point = next.approachFrom(pad);
        var dust = new DustParticleOptions(color, .85f);
        level.sendParticles(p, dust, false, false, point.x, point.y + .18, point.z, 5, .18, .05, .18, 0);
        // No global block flicker. Each runner sees their own departure window.
        if (run.air == 0 && (pad.kind() == Kind.SIGNAL || pad.kind() == Kind.EMBER)) {
            Vec3 at = pad.center();
            for (int side : new int[]{-1, 1}) {
                boolean gate = pad.kind() == Kind.SIGNAL;
                boolean east = next.x() > pad.x() + 2;
                double x = at.x + (east ? 1.25 : side * 1.3);
                double z = at.z + (east ? side * 1.3 : 1.25);
                level.sendParticles(p, dust, false, false, x, at.y + (gate ? .75 : .12), z,
                        gate ? 8 : 4, .05, gate ? .33 : .09, .05, 0);
            }
        }
    }

    private static String tenths(int ticks) {
        int value = Math.max(0, (ticks + 1) / 2);
        return value / 10 + "." + value % 10 + "秒";
    }

    private static String time(int seconds) {
        return seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
    }

    private static void title(ServerPlayer p, String name, String subtitle, int ticks) {
        p.connection.send(new ClientboundSetTitlesAnimationPacket(4, ticks, 6));
        p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(subtitle).withColor(0xadf4ff)));
        p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(name).withColor(0xffdd86)));
    }

    private void celebrate(Run run) {
        ServerPlayer player = run.player;
        Vec3 at = COURSE.getLast().center();
        if (player.getY() < at.y - 1 || player.distanceToSqr(at) > 49) teleport(player, at, -90, -18);
        switch (run.completed++) {
            case 1 -> burst(at.add(13, 6, -4), FireworkExplosion.Shape.LARGE_BALL, 0x42ebff);
            case 7 -> burst(at.add(13, 6, 4), FireworkExplosion.Shape.LARGE_BALL, 0xc87bff);
            case 15 -> burst(at.add(16, 10, 0), FireworkExplosion.Shape.STAR, 0xffc541);
            case 22 -> {
                burst(at.add(12, 4, -7), FireworkExplosion.Shape.BURST, 0x95fff2);
                burst(at.add(12, 4, 7), FireworkExplosion.Shape.BURST, 0xffffa1);
            }
            case 54 -> {
                leave(player);
                HubServer.parkourFinish(player, run.seconds);
            }
        }
    }

    /** Send the real vanilla rocket metadata and explosion event. Never tick the damaging server projectile. */
    private void burst(Vec3 point, FireworkExplosion.Shape shape, int color) {
        ItemStack item = new ItemStack(Items.FIREWORK_ROCKET);
        var firework = new FireworkExplosion(shape, IntList.of(color, 0xffefaa, 0xffffff),
                IntList.of(0x5ecfff, 0xffb452), true, true);
        item.set(DataComponents.FIREWORKS, new Fireworks(1, List.of(firework)));
        var rocket = new FireworkRocketEntity(level, point.x, point.y, point.z, item);
        var data = rocket.getEntityData().getNonDefaultValues();
        if (data == null) return;
        var add = new ClientboundAddEntityPacket(rocket.getId(), rocket.getUUID(), point.x, point.y, point.z,
                0, 0, rocket.getType(), 0, Vec3.ZERO, 0);
        var sync = new ClientboundSetEntityDataPacket(rocket.getId(), data);
        var explode = new ClientboundEntityEventPacket(rocket, EntityEvent.FIREWORKS_EXPLODE);
        var remove = new ClientboundRemoveEntitiesPacket(rocket.getId());
        for (Run run : runners.values()) {
            var viewer = run.player;
            if (viewer.level() != level || viewer.distanceToSqr(point) > 48 * 48) continue;
            viewer.connection.send(add);
            viewer.connection.send(sync);
            viewer.connection.send(explode);
            viewer.connection.send(remove);
        }
    }
}
