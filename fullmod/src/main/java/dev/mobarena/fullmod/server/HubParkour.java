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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** The crown ascent. The landing sequence and the actual island geometry share the same pad data. */
final class HubParkour implements AutoCloseable {
    private static final int X = 4352, Y = 224, Z = 4096, HALF = 75, LOW = -23, HIGH = 46;
    private static final String[] STAGES = {"晨曦前庭", "琉光飞桥", "紫晶琴阶", "回风钟楼", "金翼云廊", "天穹王座"};
    private static final int[] COLORS = {0x78eaff, 0x66f4d7, 0xe0a0ff, 0x99b6ff, 0xffd277, 0xffeeab};
    private static final List<Pad> COURSE = List.of(
            gate(0, 0, 0), step(7, 0, 0), step(11, -1, 0), step(15, -2, 1), step(19, -2, 1),
            step(24, 0, 1), step(28, 2, 1), step(32, 1, 2), step(36, 0, 2),
            gate(43, 0, 2), step(43, -7, 2), step(41, -11, 3), step(39, -16, 3),
            step(41, -20, 3), step(44, -24, 4), step(47, -28, 4), step(47, -32, 5), step(45, -37, 5),
            gate(43, -44, 5), step(36, -44, 5), new Pad(32, -45, 5, 0, 1), step(28, -46, 5),
            step(24, -47, 6), step(19, -49, 6), new Pad(15, -49, 6, 0, 1), step(11, -48, 6), step(7, -46, 7),
            gate(0, -46, 7), step(-7, -46, 7), step(-11, -44, 8), step(-16, -46, 8),
            step(-20, -49, 8), step(-25, -51, 8), step(-29, -51, 9), new Pad(-33, -51, 9, 0, 1),
            step(-37, -50, 9), step(-41, -48, 10),
            gate(-48, -45, 10), step(-48, -38, 10), new Pad(-49, -34, 10, 1, 0), step(-51, -30, 10),
            step(-52, -26, 11), pin(-52, -22, 11), step(-52, -18, 11), step(-50, -14, 12),
            pin(-49, -10, 12), step(-48, -6, 12),
            gate(-47, 1, 12), step(-47, 8, 12), new Pad(-47, 12, 12, 1, 0), pin(-47, 15, 12),
            step(-46, 19, 12), step(-43, 23, 13), pin(-40, 26, 13), step(-37, 29, 13),
            step(-33, 31, 14), pin(-29, 32, 14), pin(-26, 32, 14), step(-22, 32, 14), step(-18, 32, 15),
            gate(-11, 32, 15));
    private static final int FINISH = COURSE.size() - 1;

    private record Pad(int x, int z, int height, int rx, int rz) {
        boolean gate() { return rx == 4; }
        Vec3 center() { return new Vec3(X + x + .5, Y + height, Z + z + .5); }
        boolean over(Vec3 at) {
            // Include the edges where the player's real bounding box is still supported.
            return Math.abs(at.x - (X + x + .5)) < rx + .801 && Math.abs(at.z - (Z + z + .5)) < rz + .801;
        }
    }

    private static Pad gate(int x, int z, int h) { return new Pad(x, z, h, 4, 4); }
    private static Pad step(int x, int z, int h) { return new Pad(x, z, h, 1, 1); }
    private static Pad pin(int x, int z, int h) { return new Pad(x, z, h, 0, 0); }

    private static final class Run {
        final ServerPlayer player;
        final boolean creative;
        Vec3 last;
        int checkpoint, pad, stage, falls, air, elapsed, completed, seconds;
        int sinceLanding, grace, notice;
        double burst;
        boolean started, paused;

        Run(ServerPlayer player) {
            this.player = player;
            creative = player.gameMode() == GameType.CREATIVE;
        }
    }

    private final ServerLevel level;
    private final HubBuilder builder;
    private final Map<Integer, Block[]> columns = new HashMap<>();
    private final Map<UUID, Run> runners = new HashMap<>();

    HubParkour(ServerLevel level) {
        this.level = level;
        build();
        builder = new HubBuilder(level, "天穹跑酷", X, Y, Z, HALF, LOW, HIGH, this::column);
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
        title(p, "天穹跑酷", "跟随金色箭头疾跑跳跃  ·  踏上水晶台保存进度", 36);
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
        Vec3 pos = p.position();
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
        if (!run.started && pos.distanceToSqr(COURSE.getFirst().center()) > .3) run.started = true;
        if (run.grace > 0) {
            run.grace--;
            run.last = pos;
            return;
        }
        Pad last = COURSE.get(run.pad);
        Pad target = COURSE.get(run.pad + 1);
        Vec3 delta = pos.subtract(run.last);
        run.sinceLanding++;
        // Absorb short bursts of bunched movement packets. A sustained speed boost, a teleport,
        // or a rise beyond one native jump cannot advance the sequence.
        run.burst = Math.max(0, run.burst + delta.horizontalDistance() - .47);
        if (!inside(pos) || run.burst > 2.2 || delta.y > 1.55 || pos.y > Y + last.height + 1.95) {
            restart(run, "超出跳跃范围");
            return;
        }
        if (pos.y < Y + last.height - 2.2) {
            restart(run, "坠落");
            return;
        }
        // 60 Hz clients can land and start another jump between two 20 Hz samples.
        // Accept a low descending foot sample only above the next actual support block.
        double dy = pos.y - (Y + target.height);
        boolean touched = target.over(pos) && dy >= -.03 && (dy <= .08 && p.onGround()
                || run.pad + 1 < FINISH && dy <= .23 && delta.y < 0);
        if (touched) {
            if (run.sinceLanding < 5) {
                restart(run, "请依次跳过每个浮台");
                return;
            }
            run.pad++;
            run.sinceLanding = run.air = 0;
            if (run.pad == FINISH) {
                run.seconds = Math.max(1, (run.elapsed + 19) / 20);
                run.completed = 1;
                teleport(p, target.center(), -90, -18);
                title(p, "王冠加冕", "用时 " + time(run.seconds) + "  ·  失足 " + run.falls + " 次", 38);
                return;
            }
            if (target.gate()) {
                run.stage++;
                run.checkpoint = run.pad;
                title(p, STAGES[run.stage], "进度已保存  ·  第 " + (run.stage + 1) + " / " + STAGES.length + " 段", 21);
                var center = target.center();
                level.sendParticles(p, ParticleTypes.END_ROD, false, false, center.x, center.y + .3, center.z,
                        34, 1.8, .12, 1.8, .035);
            }
        } else if (last.over(pos) && Math.abs(pos.y - Y - last.height) <= .08 && p.onGround()) {
            run.air = 0;
        } else if (++run.air > 21 || p.onGround() && !last.over(pos) && !target.over(pos)) {
            restart(run, "请依次踏过浮台");
            return;
        }
        run.last = pos;
        if (run.notice > 0) run.notice--;
        if (run.sinceLanding % 6 == 0) guide(run);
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
        run.player.displayClientMessage(Component.literal(reason + "  ·  已返回 " + STAGES[run.stage])
                .withStyle(ChatFormatting.GOLD), true);
    }

    private void respawn(Run run) {
        run.pad = run.checkpoint;
        Vec3 at = COURSE.get(run.pad).center(), next = COURSE.get(run.pad + 1).center();
        run.last = at;
        run.sinceLanding = run.air = 0;
        run.burst = 0;
        run.grace = 4;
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
        if (run.notice == 0) {
            p.displayClientMessage(Component.literal("◆ " + STAGES[run.stage]).withColor(COLORS[run.stage])
                    .append(Component.literal("   " + run.pad + " / " + FINISH + "   ·   ").withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(run.started ? time(run.elapsed / 20) : "起步后计时")
                            .withStyle(ChatFormatting.GOLD)), true);
        }
        var point = COURSE.get(run.pad + 1).center();
        var dust = new DustParticleOptions(COLORS[run.stage], .85f);
        level.sendParticles(p, dust, false, false, point.x, point.y + .18, point.z, 5, .18, .05, .18, 0);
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

    private void build() {
        // The course frames a floating citadel. No decoration intersects the run or its headroom.
        island(0, -23, -4, 11);
        tower(0, -23, -4, 4, 23);
        for (int s : new int[]{-1, 1}) {
            tower(s * 7, -23, -4, 2, 14);
            tower(0, -23 + s * 7, -4, 2, 14);
            for (int i = 0; i < 10; i++) {
                put(s * (5 + i / 2), 18 + i, -23, i % 4 == 0 ? Blocks.SEA_LANTERN : Blocks.GOLD_BLOCK);
                put(0, 18 + i, -23 + s * (5 + i / 2), i % 4 == 0 ? Blocks.SEA_LANTERN : Blocks.GOLD_BLOCK);
            }
        }
        jewel(0, -23, 32, 4, Blocks.PURPLE_STAINED_GLASS);
        outpost(23, -23, -2, 12);
        outpost(-28, -26, 0, 17);
        outpost(-24, 12, 0, 15);
        outpost(34, 24, -3, 18);
        outpost(64, -24, -3, 11);
        outpost(-65, 20, 3, 20);
        outpost(-33, 53, 5, 17);
        outpost(12, 56, 0, 13);
        outpost(55, -63, 6, 16);
        outpost(-60, -63, 4, 19);

        int stage = -1;
        for (int i = 0; i <= FINISH; i++) {
            Pad pad = COURSE.get(i);
            Pad next = i == FINISH ? null : COURSE.get(i + 1);
            if (next != null) checkJump(pad, next);
            if (pad.gate()) stage++;
            if (pad.gate()) plaza(pad);
            else tile(pad, stage);
            if (next != null) arrow(pad, next);
        }
        if (stage != STAGES.length) throw new IllegalStateException("Missing parkour checkpoint");
    }

    // Bounds are measured from edge to edge. No jump needs a potion, ice, head bump or late input.
    private static void checkJump(Pad a, Pad b) {
        int dx = Math.max(0, Math.abs(a.x - b.x) - a.rx - b.rx - 1);
        int dz = Math.max(0, Math.abs(a.z - b.z) - a.rz - b.rz - 1);
        int gap = dx * dx + dz * dz, rise = b.height - a.height;
        if (rise < 0 || rise > 1 || gap == 0 || gap > (rise == 0 ? 4 : 1))
            throw new IllegalStateException("Unsafe parkour jump " + a + " -> " + b);
    }

    private void plaza(Pad pad) {
        int cx = pad.x, cz = pad.z, y = pad.height - 1;
        island(cx, cz, y - 1, 4);
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                int ring = Math.max(Math.abs(x), Math.abs(z)), diagonal = Math.abs(x) + Math.abs(z);
                Block floor = ring == 4 ? Blocks.QUARTZ_BRICKS : diagonal == 3 ? Blocks.GOLD_BLOCK
                        : diagonal == 2 ? Blocks.AMETHYST_BLOCK : ring <= 1 ? Blocks.DIAMOND_BLOCK : Blocks.SMOOTH_QUARTZ;
                if (diagonal == 0 || ring == 4 && diagonal % 2 == 0) floor = Blocks.SEA_LANTERN;
                put(cx + x, y, cz + z, floor);
                put(cx + x, y - 1, cz + z, ring == 4 ? Blocks.WAXED_OXIDIZED_CUT_COPPER : Blocks.DARK_PRISMARINE);
            }
        }
        for (int x : new int[]{-5, 5}) {
            for (int z : new int[]{-5, 5}) {
                int dx = cx + x, dz = cz + z;
                for (int i = -4; i <= 3; i++)
                    put(dx, y + i, dz, i == 0 || i == 3 ? Blocks.GOLD_BLOCK : Blocks.QUARTZ_PILLAR);
                put(dx, y - 5, dz, Blocks.PURPLE_STAINED_GLASS);
                put(dx, y + 4, dz, Blocks.SEA_LANTERN);
                put(dx, y + 5, dz, Blocks.AMETHYST_BLOCK);
                put(dx, y + 6, dz, Blocks.PURPLE_STAINED_GLASS);
            }
        }
    }

    private void tile(Pad pad, int stage) {
        int y = pad.height - 1;
        Block trim = switch (stage) {
            case 0 -> Blocks.LIGHT_BLUE_STAINED_GLASS;
            case 1 -> Blocks.WAXED_OXIDIZED_CUT_COPPER;
            case 2 -> Blocks.AMETHYST_BLOCK;
            case 3 -> Blocks.LAPIS_BLOCK;
            case 4 -> Blocks.WAXED_CUT_COPPER;
            default -> Blocks.GOLD_BLOCK;
        };
        boolean narrow = pad.rx == 0 || pad.rz == 0;
        for (int dx = -pad.rx; dx <= pad.rx; dx++) {
            for (int dz = -pad.rz; dz <= pad.rz; dz++) {
                int d = Math.abs(dx) + Math.abs(dz);
                put(pad.x + dx, y, pad.z + dz, d == 0 ? Blocks.SEA_LANTERN : d == 2 || narrow ? trim : Blocks.SMOOTH_QUARTZ);
                put(pad.x + dx, y - 1, pad.z + dz, d == 2 ? Blocks.GOLD_BLOCK : Blocks.DARK_PRISMARINE);
            }
        }
        put(pad.x, y - 2, pad.z, Blocks.QUARTZ_PILLAR);
        put(pad.x, y - 3, pad.z, trim);
        put(pad.x, y - 4, pad.z, Blocks.SEA_LANTERN);
        put(pad.x, y - 5, pad.z, Blocks.CYAN_STAINED_GLASS);
    }

    private void arrow(Pad pad, Pad next) {
        int dx = next.x - pad.x, dz = next.z - pad.z;
        boolean alongX = Math.abs(dx) >= Math.abs(dz);
        int x = alongX ? Integer.signum(dx) : 0, z = alongX ? 0 : Integer.signum(dz);
        int r = alongX ? pad.rx : pad.rz, y = pad.height - 1;
        if (r == 0) {
            put(pad.x, y, pad.z, Blocks.GOLD_BLOCK);
            put(pad.x, y - 1, pad.z, Blocks.SEA_LANTERN);
            return;
        }
        put(pad.x + x * r, y, pad.z + z * r, Blocks.GOLD_BLOCK);
        for (int side : new int[]{-1, 1}) {
            put(pad.x + x * (r - 1) + side * z, y, pad.z + z * (r - 1) + side * x, Blocks.GOLD_BLOCK);
        }
    }

    private void outpost(int x, int z, int y, int height) {
        island(x, z, y, 5);
        tower(x, z, y, 2, height);
    }

    private void island(int cx, int cz, int y, int r) {
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                double distance = Math.hypot(x, z);
                if (distance > r + .3) continue;
                int depth = (int)((r + .5 - distance) * 1.12) + 2 + Math.floorMod(x * 7 + z * 13, 3);
                put(cx + x, y, cz + z, distance >= r - .6 ? Blocks.QUARTZ_BRICKS : Blocks.DARK_PRISMARINE);
                for (int i = 1; i <= depth; i++) {
                    Block block = i == 1 ? Blocks.WAXED_OXIDIZED_CUT_COPPER : i == 2 ? Blocks.GOLD_BLOCK
                            : i == depth && depth % 3 == 0 ? Blocks.AMETHYST_BLOCK : Blocks.POLISHED_DEEPSLATE;
                    put(cx + x, y - i, cz + z, block);
                }
            }
        }
    }

    private void tower(int cx, int cz, int y, int r, int height) {
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                int d = Math.max(Math.abs(x), Math.abs(z));
                boolean rib = Math.abs(x) == Math.abs(z);
                if (d == r) {
                    for (int i = 1; i <= height; i++) {
                        boolean band = i == 2 || i == height - 1 || i % 7 == 0;
                        boolean window = (x == 0 || z == 0) && i % 7 >= 3;
                        Block material = band ? Blocks.GOLD_BLOCK : rib ? Blocks.QUARTZ_PILLAR
                                : window ? Blocks.CYAN_STAINED_GLASS : Blocks.QUARTZ_BRICKS;
                        put(cx + x, y + i, cz + z, material);
                        if (window) put(cx + x - Integer.signum(x), y + i, cz + z - Integer.signum(z), Blocks.SEA_LANTERN);
                    }
                }
                int roof = (r - d) * 2;
                for (int i = 0; i <= 1; i++) put(cx + x, y + height + roof + i, cz + z,
                        rib ? Blocks.GOLD_BLOCK : i == 0 ? Blocks.DEEPSLATE_TILES : Blocks.WAXED_OXIDIZED_CUT_COPPER);
            }
        }
        put(cx, y + height + 2 * r + 2, cz, Blocks.SEA_LANTERN);
        put(cx, y + height + 2 * r + 3, cz, Blocks.AMETHYST_BLOCK);
        put(cx, y + height + 2 * r + 4, cz, Blocks.PURPLE_STAINED_GLASS);
    }

    private void jewel(int x, int z, int y, int r, Block glass) {
        for (int dy = -r * 2; dy <= r * 2; dy++) {
            int width = r - Math.abs(dy) / 2;
            for (int dx = -width; dx <= width; dx++) {
                for (int dz = -width; dz <= width; dz++) {
                    int distance = Math.abs(dx) + Math.abs(dz);
                    if (distance > width) continue;
                    Block block = distance == width ? (dy == 0 ? Blocks.GOLD_BLOCK : glass)
                            : distance + 1 == width ? Blocks.AMETHYST_BLOCK : Blocks.SEA_LANTERN;
                    put(x + dx, y + dy, z + dz, block);
                }
            }
        }
    }

    private static int key(int x, int z) { return (z + HALF) * (HALF * 2 + 1) + x + HALF; }

    private void put(int x, int y, int z, Block block) {
        if (Math.abs(x) > HALF || Math.abs(z) > HALF || y < LOW || y > HIGH)
            throw new IllegalStateException("Parkour decoration outside reserved airspace");
        columns.computeIfAbsent(key(x, z), ignored -> new Block[HIGH - LOW + 1])[y - LOW] = block;
    }

    private void column(int dx, int dz, HubBuilder.Column out) {
        Block[] stack = columns.get(key(dx, dz));
        if (stack == null) return;
        for (int i = 0; i < stack.length; i++) if (stack[i] != null) out.set(LOW + i, stack[i]);
    }
}
