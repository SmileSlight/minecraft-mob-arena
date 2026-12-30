package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.CombatFeedback;
import dev.mobarena.fullmod.TrainingTokens;
import dev.mobarena.fullmod.data.ArenaCatalog;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionResult;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Team;

/** A reversible practice session inside the hub. The outer practice-world save is never consumed. */
final class HubTraining implements AutoCloseable {
    private static final int CX = 3840, FLOOR = 224, CZ = 4096, HALF = 75;
    private static final int RESET = 5 * 20;
    private static final ResourceKey<DamageType> HEALTH_COST =
            ResourceKey.create(Registries.DAMAGE_TYPE, HeroKit.id("combat_true"));
    private static AttachmentType<MatchParticipant.ReturnState> lobby;
    private final ServerLevel level;
    private final HubBuilder builder;
    private final Map<UUID, Meter> students = new HashMap<>();
    private final List<Station> stations = new ArrayList<>();
    private final List<Mob> minions = new ArrayList<>();
    private final List<TrainingBot> bots = new ArrayList<>();
    private PlayerTeam team;
    private PlayerTeam enemyTeam;
    private long clock;

    static void register() {
        lobby = AttachmentRegistry.create(HeroKit.id("training_return"),
                b -> b.persistent(MatchParticipant.ReturnState.CODEC).copyOnDeath());
        ServerLivingEntityEvents.ALLOW_DEATH.register((body, source, amount) -> {
            if (body instanceof TrainingDummy dummy) {
                dummy.knockedOut();
                return false;
            }
            if (body instanceof TrainingBot bot) {
                bot.keepAlive();
                return false;
            }
            if (body instanceof ServerPlayer p && enrolled(p)) {
                p.setHealth(1);
                return false;
            }
            return true;
        });
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!(player instanceof ServerPlayer p) || !enrolled(p) || ArenaServer.active(p)) return InteractionResult.PASS;
            var stack = p.getItemInHand(hand);
            if (TrainingTokens.courtExit(stack)) {
                HubServer.open(p, "home");
                return InteractionResult.SUCCESS;
            }
            var model = stack.get(DataComponents.ITEM_MODEL);
            if (model != null && HeroKit.id("upgrade").equals(model)) {
                HubServer.open(p, "training");
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
    }

    HubTraining(ServerLevel level) {
        this.level = level;
        builder = new HubBuilder(level, "水晶演武场", CX, FLOOR, CZ, HALF, -8, 29, TrainingCourt::paint);
        station(0, -13, "青玉");
        for (var patrol : TrainingPatrol.lanes(spawn()))
            stations.add(new Station(patrol.center(), patrol.label(), patrol));
        station(-31, 0, "碧潮");
        station(31, 0, "紫晶");
        station(0, 31, "赤金");
        for (int x : new int[]{-1, 1}) for (int z : new int[]{-1, 1}) {
            String group = (z < 0 ? "北" : "南") + (x < 0 ? "西" : "东");
            station(x * 31, z * 31, group + "·中");
            station(x * 33, z * 31, group + "·翼");
            station(x * 31, z * 33, group + "·锋");
        }
    }

    static Vec3 spawn() { return new Vec3(CX + .5, FLOOR, CZ + .5); }

    static boolean inside(Vec3 pos) {
        return Math.abs(pos.x - CX - .5) <= HALF + .5 && Math.abs(pos.z - CZ - .5) <= HALF + .5
                && pos.y >= FLOOR - 8 && pos.y <= FLOOR + 60;
    }

    boolean ready() { return builder.ready(); }
    int progress() { return builder.progress(); }
    String error() { return builder.error(); }

    static boolean enrolled(ServerPlayer p) {
        return lobby != null && p.hasAttached(lobby) && HubProfile.saved(p) && !MatchParticipant.saved(p);
    }

    boolean playing(ServerPlayer p) { return enrolled(p); }

    void enter(ServerPlayer p) {
        if (!ready() || !HubProfile.saved(p) || MatchParticipant.saved(p) || !p.isAlive() || p.isSpectator()) return;
        if (!enrolled(p)) {
            if (ArenaServer.active(p)) return;
            p.setAttached(lobby, MatchParticipant.ReturnState.capture(p));
            try {
                // Capture the lobby mode first so leaving training restores creative flight.
                p.setGameMode(GameType.ADVENTURE);
                p.getInventory().clearContent();
                MatchParticipant.resetBody(p);
                fresh().save(p);
                // Provide fallback hero-pick & exit-to-hub tokens in case the player ever closes the picker without a hero!
                var pickToken = HeroKit.item("upgrade", "选择英雄");
                var exitToken = HeroKit.item("exit", "返回大厅");
                TrainingTokens.markCourtExit(exitToken);
                p.getInventory().setItem(7, pickToken);
                p.getInventory().setItem(8, exitToken);
                p.getInventory().setChanged();
                p.containerMenu.broadcastChanges();
                MatchParticipant.sync(p);
            } catch (RuntimeException failure) {
                leave(p);
                throw failure;
            }
        }
        students.computeIfAbsent(p.getUUID(), id -> new Meter());
        joinTeam(p);
        HubServer.page(p, "training", "");
    }

    private void ensureTeams() {
        var board = level.getScoreboard();
        if (team == null || board.getPlayerTeam(team.getName()) != team) {
            String key;
            do { key = "mbt_" + UUID.randomUUID().toString().substring(0, 10); }
            while (board.getPlayerTeam(key) != null);
            team = board.addPlayerTeam(key);
            team.setColor(net.minecraft.ChatFormatting.AQUA);
            team.setAllowFriendlyFire(false);
            team.setSeeFriendlyInvisibles(true);
            team.setCollisionRule(Team.CollisionRule.NEVER);
        }
        if (enemyTeam == null || board.getPlayerTeam(enemyTeam.getName()) != enemyTeam) {
            String key;
            do { key = "mbe_" + UUID.randomUUID().toString().substring(0, 10); }
            while (board.getPlayerTeam(key) != null);
            enemyTeam = board.addPlayerTeam(key);
            enemyTeam.setColor(net.minecraft.ChatFormatting.RED);
            enemyTeam.setAllowFriendlyFire(false);
            enemyTeam.setSeeFriendlyInvisibles(true);
            enemyTeam.setCollisionRule(Team.CollisionRule.NEVER);
        }
    }

    private void joinTeam(ServerPlayer p) {
        ensureTeams();
        var board = level.getScoreboard();
        if (p.getTeam() != team) board.addPlayerToTeam(p.getScoreboardName(), team);
    }

    private static HeroProfile fresh() {
        return new HeroProfile("", Map.of(), List.of(), 0, Optional.empty());
    }

    boolean choose(ServerPlayer p, String hero) {
        if (!ready() || !playing(p) || p.level() != level || !inside(p.position()) || !p.isAlive()
                || p.isSpectator() || p.containerMenu != p.inventoryMenu || !p.inventoryMenu.getCarried().isEmpty()) return false;
        var definition = ArenaCatalog.snapshot().hero(hero);
        if (definition == null || ArenaJson.bool(definition, "hidden", false)) return false;
        boolean switching = ArenaServer.active(p);
        if (switching && hero.equals(ArenaServer.heroId(p))) return true;
        // Closing the old actor saves its final cooldowns and releases its summons and movement.
        // Keep the court's inventory escrow and preferences attached throughout the swap.
        if (switching) ArenaServer.clear(p);
        ArenaStatuses.clearSource(p);
        MatchParticipant.resetBody(p);
        if (switching) {
            HeroProfile.get(p).switchInCourt(hero).save(p);
        } else {
            fresh().choose(hero).save(p);
            OpTraining.enableAllDefaults(p);
            HeroKit.equip(p);
        }
        MatchParticipant.activate(p, true);
        students.put(p.getUUID(), new Meter());
        // The portrait confirms a swap. Clear the old hero's last damage readout.
        p.displayClientMessage(switching ? Component.empty() : Component.literal("已选择 "
                + ArenaJson.str(definition, "name", hero) + "   ·   左上角切换英雄   ·   9 号栏返回大厅")
                .withColor(0x87e3ed), true);
        return true;
    }

    void leave(ServerPlayer p) {
        if (!enrolled(p)) return;
        students.remove(p.getUUID());
        MatchParticipant.restore(p, lobby, false);
        if (students.isEmpty()) release();
    }

    private static ServerPlayer dealer(DamageSource source) {
        if (source.getEntity() instanceof ServerPlayer player) return player;
        return source.getEntity() instanceof LivingEntity mob ? ArenaSummons.owner(mob) : null;
    }

    boolean teleport(ServerPlayer p, String spot) {
        if (!ready() || !valid(p)) return false;
        Vec3 s = spawn();
        Vec3 dest, lookAt;
        String label;
        switch (spot == null ? "" : spot) {
            case "spawn" -> { dest = s; lookAt = s.add(0, 0, -13); label = "中心原点"; }
            case "jade" -> { dest = s.add(0, 0, -9.2); lookAt = s.add(0, 0, -13); label = "青玉靶"; }
            case "slow" -> { dest = s.add(-7.2, 0, 0); lookAt = s.add(-11, 0, 0); label = "缓行巡逻靶"; }
            case "mid" -> { dest = s.add(7.2, 0, 0); lookAt = s.add(11, 0, 0); label = "匀速巡逻靶"; }
            case "fast" -> { dest = s.add(0, 0, 8.2); lookAt = s.add(0, 0, 12); label = "疾行巡逻靶"; }
            case "tide" -> { dest = s.add(-27.2, 0, 0); lookAt = s.add(-31, 0, 0); label = "碧潮靶"; }
            case "amethyst" -> { dest = s.add(27.2, 0, 0); lookAt = s.add(31, 0, 0); label = "紫晶靶"; }
            case "gold" -> { dest = s.add(0, 0, 27.2); lookAt = s.add(0, 0, 31); label = "赤金靶"; }
            case "nw" -> { dest = s.add(-27.6, 0, -27.6); lookAt = s.add(-31, 0, -31); label = "北西三靶"; }
            case "ne" -> { dest = s.add(27.6, 0, -27.6); lookAt = s.add(31, 0, -31); label = "北东三靶"; }
            case "sw" -> { dest = s.add(-27.6, 0, 27.6); lookAt = s.add(-31, 0, 31); label = "南西三靶"; }
            case "se" -> { dest = s.add(27.6, 0, 27.6); lookAt = s.add(31, 0, 31); label = "南东三靶"; }
            default -> { return false; }
        }
        Vec3 dir = lookAt.subtract(dest);
        float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
        ServerMotion.cancel(p);
        p.teleportTo(level, dest.x, dest.y, dest.z, java.util.Set.of(), yaw, p.getXRot(), true);
        ServerControl.reanchor(p);
        p.displayClientMessage(Component.literal("已传送至 " + label).withColor(0x81efda), true);
        return true;
    }

    boolean spawnMinions(ServerPlayer p, String mode) {
        if (!ready() || !valid(p)) return false;
        minions.removeIf(m -> m == null || m.isRemoved() || !m.isAlive());
        bots.removeIf(b -> b == null || b.isRemoved() || !b.isAlive());
        if ("clear".equals(mode)) {
            int minionCount = minions.size();
            for (Mob m : minions) if (m != null && !m.isRemoved()) { ArenaStatuses.clear(m); m.discard(); }
            minions.clear();
            int botCount = bots.size();
            for (TrainingBot b : List.copyOf(bots)) if (b != null) b.despawn();
            bots.clear();
            int total = minionCount + botCount;
            p.displayClientMessage(Component.literal(total > 0
                    ? "已清理训练单位（小兵 " + minionCount + " 只 · 白板英雄 " + botCount + " 名）"
                    : "当前没有可清理的训练小兵或白板英雄").withColor(0x8da6b1), true);
            return true;
        }
        // Keep a clean cap so repeated clicks refresh rather than flooding the arena.
        if (minions.size() >= 10) {
            for (Mob m : minions) if (m != null && !m.isRemoved()) { ArenaStatuses.clear(m); m.discard(); }
            minions.clear();
        }
        Vec3 fwd = p.getLookAngle().multiply(1, 0, 1);
        if (fwd.lengthSqr() < 1e-4) fwd = new Vec3(0, 0, 1);
        else fwd = fwd.normalize();
        Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
        Vec3 base = p.position().add(fwd.scale(4.8));
        double[][] offsets = {{0, 0}, {-1.6, 0.4}, {1.6, 0.4}, {-0.9, 1.8}, {0.9, 1.8}};
        int spawned = 0;
        for (double[] off : offsets) {
            Vec3 pos = base.add(right.scale(off[0])).add(fwd.scale(off[1]));
            double cx = Math.clamp(pos.x, CX - HALF + 3.0, CX + HALF - 3.0);
            double cz = Math.clamp(pos.z, CZ - HALF + 3.0, CZ + HALF - 3.0);
            var mob = EntityType.ZOMBIE.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            if (mob == null) continue;
            float yaw = (float) Math.toDegrees(Math.atan2(-(p.getX() - cx), p.getZ() - cz));
            mob.snapTo(cx, FLOOR, cz, yaw, 0);
            mob.setYHeadRot(yaw);
            mob.yBodyRot = yaw;
            mob.setNoAi(true);
            mob.setSilent(true);
            mob.setCanPickUpLoot(false);
            mob.setPersistenceRequired();
            mob.skipDropExperience();
            var hp = mob.getAttribute(Attributes.MAX_HEALTH);
            if (hp != null) hp.setBaseValue(420.0);
            mob.setHealth(420.0f);
            mob.setCustomName(Component.literal("训练小兵").withColor(0xff9682));
            mob.setCustomNameVisible(false);
            if (level.addFreshEntity(mob)) {
                minions.add(mob);
                spawned++;
            }
        }
        p.displayClientMessage(Component.literal("已生成 " + spawned + " 只可击杀训练小兵（420 生命）").withColor(0xff9682), true);
        return spawned > 0;
    }

    ServerPlayer bot(UUID id) {
        if (id == null) return null;
        for (TrainingBot bot : bots) {
            if (bot != null && !bot.isRemoved() && bot.getUUID().equals(id)) return bot;
        }
        return null;
    }

    boolean spawnTrainingBot(ServerPlayer p, String mode) {
        if (!ready() || !valid(p)) return false;
        bots.removeIf(b -> b == null || b.isRemoved() || !b.isAlive());
        if ("clear".equals(mode)) {
            int count = bots.size();
            for (TrainingBot b : List.copyOf(bots)) b.despawn();
            bots.clear();
            p.displayClientMessage(Component.literal(count > 0
                    ? "已清空 " + count + " 名训练白板角色" : "当前没有训练白板角色").withColor(0x8da6b1), true);
            return true;
        }
        TrainingBot.Kind kind = switch (mode == null ? "" : mode) {
            case "ally" -> TrainingBot.Kind.ALLY;
            case "enemy_melee" -> TrainingBot.Kind.ENEMY_MELEE;
            case "enemy_ranged" -> TrainingBot.Kind.ENEMY_RANGED;
            default -> null;
        };
        if (kind == null) return false;
        ensureTeams();
        while (bots.size() >= 6) {
            TrainingBot oldest = bots.removeFirst();
            if (oldest != null) oldest.despawn();
        }
        Vec3 fwd = p.getLookAngle().multiply(1, 0, 1);
        if (fwd.lengthSqr() < 1e-4) fwd = new Vec3(0, 0, 1);
        else fwd = fwd.normalize();
        double spawnDist = switch (kind) {
            case ALLY -> 3.4;
            case ENEMY_MELEE -> 2.8;
            case ENEMY_RANGED -> 5.4;
        };
        Vec3 rawPos = p.position().add(fwd.scale(spawnDist));
        double cx = Math.clamp(rawPos.x, CX - HALF + 3.0, CX + HALF - 3.0);
        double cz = Math.clamp(rawPos.z, CZ - HALF + 3.0, CZ + HALF - 3.0);
        float yaw = (float) Math.toDegrees(Math.atan2(-(p.getX() - cx), p.getZ() - cz));
        PlayerTeam assigned = kind.hostile ? enemyTeam : team;
        TrainingBot bot = TrainingBot.createAndSpawn(level, kind, assigned, new Vec3(cx, FLOOR, cz), yaw);
        if (bot == null) return false;
        bots.add(bot);
        String hint = switch (kind) {
            case ALLY -> "已生成 友方白板角色（原地不动 · 可测试治疗/护盾/连线/骑乘等友军技能）";
            case ENEMY_MELEE -> "已生成 敌方近战白板（原地不动不放技能 · 进入近战范围自动普攻玩家）";
            case ENEMY_RANGED -> "已生成 敌方远程白板（原地不动不放技能 · 进入射程自动射箭普攻玩家）";
        };
        p.displayClientMessage(Component.literal(hint).withColor(kind.accentColor), true);
        return true;
    }

    boolean allowDamage(LivingEntity target, DamageSource source) {
        ServerPlayer attacker = dealer(source);
        if (target instanceof TrainingDummy || (target instanceof Mob m && minions.contains(m)))
            return attacker != null && valid(attacker) && target.level() == level;
        if (target instanceof TrainingBot bot && bots.contains(bot)) {
            boolean allowed = attacker != null && valid(attacker) && target.level() == level && !attacker.isAlliedTo(bot);
            if (allowed) bot.lastCombatClock = clock;
            return allowed;
        }
        if (target instanceof ServerPlayer p && playing(p)) {
            if (attacker == p || source.getEntity() == null && source.is(HEALTH_COST)) return true;
            if (attacker instanceof TrainingBot bot && bot.hostile() && bots.contains(bot) && p.level() == level) {
                var meter = students.get(p.getUUID());
                if (meter != null) meter.lastTakenDamage = clock;
                return true;
            }
            return false;
        }
        return attacker == null || !playing(attacker);
    }

    private boolean valid(ServerPlayer player) {
        return playing(player) && player.isAlive() && !player.isSpectator() && player.level() == level
                && inside(player.position()) && ArenaServer.active(player);
    }

    /** Amount is the confirmed native health delta after resistances and shields. */
    void damage(LivingEntity target, DamageSource source, float amount) {
        if (!(amount > 0) || !Float.isFinite(amount)) return;
        String label = target instanceof TrainingDummy dummy ? dummy.label
                : (target instanceof Mob m && minions.contains(m)) ? "训练小兵"
                : (target instanceof TrainingBot bot && bots.contains(bot)) ? bot.label() : null;
        if (label == null) return;
        var player = dealer(source);
        if (player == null || !valid(player)) return;
        if (target instanceof TrainingDummy dummy) dummy.lastHit = clock;
        if (target instanceof TrainingBot bot) bot.lastCombatClock = clock;
        var meter = students.get(player.getUUID());
        if (meter != null) meter.hit(clock, label, amount);
    }

    private void station(int x, int z, String label) {
        stations.add(new Station(spawn().add(x, 0, z), label, null));
    }

    void tick() {
        builder.tick();
        if (!ready() || students.isEmpty()) return;
        clock++;
        List<ServerPlayer> activePlayers = new ArrayList<>();
        var iterator = students.entrySet().iterator();
        while (iterator.hasNext()) {
            var row = iterator.next();
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(row.getKey());
            if (p == null || p.hasDisconnected() || !enrolled(p)) {
                iterator.remove();
                continue;
            }
            if (p.level() != level || !inside(p.position())) continue;
            if (clock % 20 == 0 && p.getTeam() != team) joinTeam(p);
            Meter meter = row.getValue();
            if (meter.lastTakenDamage > 0 && clock - meter.lastTakenDamage >= RESET && p.getHealth() < p.getMaxHealth()) {
                p.setHealth(p.getMaxHealth());
                meter.lastTakenDamage = 0;
            }
            meter.show(p, clock);
            if (ArenaServer.active(p)) activePlayers.add(p);
        }
        if (students.isEmpty()) release();
        else {
            // Spawn at most two groups of display entities per tick, including after a chunk reload.
            int budget = 2;
            for (Station station : stations) {
                if (station.body != null && !station.body.intact()) station.clear();
                if (station.body == null && budget > 0 && level.getChunkSource().getChunkNow(
                        station.anchor.getX() >> 4, station.anchor.getZ() >> 4) != null) {
                    station.body = TrainingDummy.spawn(level, station.at, station.label, station.patrol);
                    budget--;
                }
                if (station.body != null) station.body.maintain(clock, RESET);
            }
            minions.removeIf(m -> m == null || m.isRemoved() || !m.isAlive());
            bots.removeIf(b -> b == null || b.isRemoved() || !b.isAlive());
            for (TrainingBot bot : List.copyOf(bots)) {
                bot.maintainAndAct(clock, RESET, activePlayers);
            }
        }
    }

    private void release() {
        for (Station station : stations) station.clear();
        for (Mob m : minions) if (m != null && !m.isRemoved()) { ArenaStatuses.clear(m); m.discard(); }
        minions.clear();
        for (TrainingBot b : List.copyOf(bots)) if (b != null) b.despawn();
        bots.clear();
        if (team != null && level.getScoreboard().getPlayerTeam(team.getName()) == team)
            level.getScoreboard().removePlayerTeam(team);
        team = null;
        if (enemyTeam != null && level.getScoreboard().getPlayerTeam(enemyTeam.getName()) == enemyTeam)
            level.getScoreboard().removePlayerTeam(enemyTeam);
        enemyTeam = null;
    }

    @Override public void close() {
        for (var p : List.copyOf(level.getServer().getPlayerList().getPlayers())) {
            if (playing(p) && !p.hasDisconnected()) leave(p);
        }
        students.clear();
        release();
        builder.close();
    }

    private static final class Station {
        final Vec3 at;
        final BlockPos anchor;
        final String label;
        final TrainingPatrol patrol;
        TrainingDummy body;
        Station(Vec3 at, String label, TrainingPatrol patrol) {
            this.at = at;
            this.anchor = BlockPos.containing(at);
            this.label = label;
            this.patrol = patrol;
        }
        void clear() {
            if (body != null) body.clearStation();
            body = null;
        }
    }

    /** Separate counters per player; an area hit can legitimately score on several targets. */
    private static final class Meter {
        long first, last, lastTakenDamage;
        int hits;
        double total;
        float recent;
        String label;
        boolean dirty;
        void hit(long now, String target, float amount) {
            if (hits == 0 || now - last >= RESET) {
                total = 0;
                hits = 0;
                first = now;
            }
            last = now;
            label = target;
            recent = amount;
            total += amount;
            hits++;
            dirty = true;
        }
        void show(ServerPlayer p, long now) {
            if (hits == 0 || now - last >= RESET || now % 4 != 0 || !dirty && now % 20 != 0) return;
            dirty = false;
            long dps = Math.round(total * 20 / Math.max(20, last - first + 1));
            p.displayClientMessage(CombatFeedback.TRAINING_METER.message(label + "  ").withColor(0x97dcea)
                    .append(Component.literal("伤害 " + Math.round(recent)).withColor(0xffc281))
                    .append(Component.literal("   累计 " + Math.round(total) + " · " + hits + " 次").withColor(0xfce7b6))
                    .append(Component.literal("   DPS " + dps).withColor(0x9fe5ab)), true);
        }
    }
}
