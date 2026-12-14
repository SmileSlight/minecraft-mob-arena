package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.match.MatchMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** One room's wave clock, siege order, neutral camps and combat. Room time is in 20 Hz logical ticks. */
final class MatchUnits implements AutoCloseable {
    private static final int SECOND = 20;
    private static final int FIRST_WAVE = 65 * SECOND;
    private static final int WAVE_PERIOD = 30 * SECOND;
    private static final int INHIBITOR_REBUILD = 300 * SECOND;
    // Bounds a deliberately stalled lane without removing or resetting units already in combat.
    private static final int MAX_PER_LANE = 36;
    private static final String MARKER = "mobarena_match_unit";
    private static final String BUILDING = "mobarena_match_building";
    private static final Map<UUID, Entity> TRACKED = new HashMap<>();
    private static final Map<UUID, Unit> ANCHORS = new HashMap<>();
    private static boolean registered;

    private enum Type {
        FRONT("近卫兵", EntityType.HUSK, .68, 360, 16, 1.65, 22, 21, 60),
        BACK("射手兵", EntityType.HUSK, .61, 230, 24, 6.4, 26, 14, 30),
        CANNON("破阵炮兵", EntityType.HUSK, .88, 720, 39, 7, 24, 60, 90),
        SUPER("攻城卫士", EntityType.HUSK, 1.13, 1350, 69, 2.1, 22, 90, 100),
        TOWER("防御塔", EntityType.HUSK, 1.69, 3350, 164, 13.5, 19, 140, 100),
        INHIBITOR("兵营水晶", EntityType.HUSK, 1.37, 2650, 0, 0, 0, 50, 100),
        NEXUS("基地核心", EntityType.HUSK, 1.7, 4400, 0, 0, 0, 0, 0),
        BLUE("潮汐守卫", EntityType.IRON_GOLEM, 1.13, 1580, 56, 2.6, 31, 105, 215),
        RED("赤岩兽", EntityType.RAVAGER, .96, 1580, 60, 2.6, 31, 105, 215),
        WOLVES("苍狼", EntityType.WOLF, 1.28, 830, 34, 1.8, 23, 60, 125),
        RAPTORS("翎爪兽", EntityType.SPIDER, 1.08, 740, 36, 2, 26, 50, 110),
        KRUGS("岩甲兽", EntityType.IRON_GOLEM, .8, 1250, 52, 2.1, 35, 85, 175),
        GROMP("沼泽巨蛙", EntityType.FROG, 2.8, 1350, 60, 3.5, 32, 95, 210),
        SMALL_WOLF("幼狼", EntityType.WOLF, .82, 285, 13, 1.5, 26, 18, 40),
        SMALL_RAPTOR("翎爪幼兽", EntityType.CAVE_SPIDER, .85, 195, 10, 1.5, 26, 12, 28),
        SMALL_KRUG("岩甲幼兽", EntityType.IRON_GOLEM, .48, 400, 19, 1.6, 30, 30, 55),
        SCUTTLE("河道巡蟹", EntityType.CAVE_SPIDER, 1.65, 1050, 0, 0, 0, 93, 155),
        DRAGON("小龙 · 风翼龙", EntityType.PHANTOM, 3.5, 4450, 114, 6, 30, 75, 265),
        BARON("大龙 · 渊脊龙", EntityType.PHANTOM, 5, 10200, 197, 7, 25, 115, 405);

        final String name;
        final EntityType<? extends Mob> entity;
        final double scale, health, damage, range;
        final int period, gold, xp;

        Type(String name, EntityType<? extends Mob> entity, double scale, double health,
             double damage, double range, int period, int gold, int xp) {
            this.name = name;
            this.entity = entity;
            this.scale = scale;
            this.health = health;
            this.damage = damage;
            this.range = range;
            this.period = period;
            this.gold = gold;
            this.xp = xp;
        }

        boolean minion() { return this == FRONT || this == BACK || this == CANNON || this == SUPER; }
        boolean structure() { return this == TOWER || this == INHIBITOR || this == NEXUS; }
        boolean boss() { return this == DRAGON || this == BARON; }
    }

    private static final class Unit {
        final Type type;
        final Mob mob;
        final int side;
        final Vec3 home;
        final int lane;
        final int tier;
        final Camp camp;
        final float damage;
        final DamageSource source;
        final List<Display.BlockDisplay> shell;
        int waypoint = 2;
        int nextAttack;
        int nextScan;
        int tauntUntil;
        int shots;
        int lastWaveNearby = Integer.MIN_VALUE;
        int returnStarted;
        int lastAttack;
        boolean returning;
        double lateral;
        LivingEntity target;

        Unit(Type type, Mob mob, Vec3 home, int side, int lane, int tier, Camp camp,
             float damage, List<Display.BlockDisplay> shell) {
            this.type = type;
            this.mob = mob;
            this.home = home;
            this.side = side;
            this.lane = lane;
            this.tier = tier;
            this.camp = camp;
            this.damage = damage;
            var key = ResourceKey.create(Registries.DAMAGE_TYPE, HeroKit.id("combat_physical"));
            var registry = mob.level().registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE);
            // Match damage should stay identical on easy, normal and hard survival worlds.
            source = new DamageSource(registry.getOrThrow(key), mob, mob) {
                @Override public boolean scalesWithDifficulty() { return false; }
            };
            this.shell = shell;
        }
    }

    private static final class Camp {
        final MatchMap.Camp site;
        final Type leader;
        final List<Unit> pack = new ArrayList<>();
        int due;
        int shrineSide = -1;
        int shrineUntil;

        Camp(MatchMap.Camp site) {
            this.site = site;
            leader = Type.valueOf(site.kind().toUpperCase(java.util.Locale.ROOT));
            due = SECOND * switch (leader) {
                case DRAGON -> 300;
                case BARON -> 1200;
                case SCUTTLE -> 210;
                default -> 90;
            };
        }

        int respawnDelay() {
            return SECOND * switch (leader) {
                case DRAGON, BLUE, RED -> 300;
                case BARON -> 360;
                case SCUTTLE -> 150;
                default -> 135;
            };
        }
    }

    private record Shot(Unit shooter, LivingEntity target, int impact, float damage) {}

    private final MatchRoom room;
    private final Map<UUID, Unit> actors = new LinkedHashMap<>();
    private final List<Camp> camps = new ArrayList<>();
    private final List<Shot> shots = new ArrayList<>();
    private final Unit[][][] towers = new Unit[2][3][3];
    private final Unit[][] inhibitors = new Unit[2][3];
    private final int[][] rebuild = new int[2][3];
    private final Unit[][] baseTowers = new Unit[2][2];
    private final int[] ancientUntil = new int[2];
    private final int[][] minions = new int[2][3];
    private int nextWave = FIRST_WAVE;
    private int wave;
    private boolean playing;

    MatchUnits(MatchRoom room) {
        this.room = room;
    }

    static void register() {
        if (registered) return;
        registered = true;
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity.getTags().contains(MARKER) && TRACKED.get(entity.getUUID()) != entity) {
                level.getScoreboard().removePlayerFromTeam(entity.getScoreboardName());
                entity.discard();
            }
        });
    }

    static boolean place(ServerLevel level, Entity entity) {
        entity.addTag(MARKER);
        TRACKED.put(entity.getUUID(), entity);
        if (level.addFreshEntity(entity)) return true;
        TRACKED.remove(entity.getUUID(), entity);
        entity.discard();
        return false;
    }

    private void discard(Entity entity) {
        TRACKED.remove(entity.getUUID(), entity);
        if (entity.getTeam() != null) room.level().getScoreboard().removePlayerFromTeam(entity.getScoreboardName());
        if (!entity.isRemoved()) entity.discard();
    }

    static boolean objective(LivingEntity entity) {
        return entity != null && entity.getTags().contains(MARKER);
    }

    static boolean building(LivingEntity entity) {
        return entity != null && entity.getTags().contains(BUILDING);
    }

    static double damageScale(LivingEntity target) {
        if (!building(target)) return 1;
        Unit structure = ANCHORS.get(target.getUUID());
        return structure != null && structure.lastWaveNearby != Integer.MIN_VALUE ? 1 : .30;
    }

    private Unit unit(LivingEntity entity) {
        if (entity == null) return null;
        var found = actors.get(entity.getUUID());
        return found != null && found.mob == entity ? found : null;
    }

    boolean owns(LivingEntity target) { return unit(target) != null; }
    boolean jungle(LivingEntity target) { var u = unit(target); return u != null && u.camp != null; }
    int side(LivingEntity target) { var u = unit(target); return u == null ? -1 : u.side; }

    void start() {
        if (playing) return;
        playing = true;
        MatchMap map = room.map();
        for (int side = 0; side < 2; side++) {
            for (int lane = 0; lane < 3; lane++) {
                for (int tier = 0; tier < 3; tier++) {
                    towers[side][lane][tier] = spawn(Type.TOWER, map.tower(side, lane, tier), side, lane, tier, null);
                }
                inhibitors[side][lane] = spawn(Type.INHIBITOR, map.inhibitor(side, lane), side, lane, 0, null);
            }
            for (int i = 0; i < 2; i++) {
                baseTowers[side][i] = spawn(Type.TOWER, map.baseTower(side, i), side, -1, i, null);
            }
            spawn(Type.NEXUS, map.nexus(side), side, -1, -1, null);
        }
        for (var site : map.camps()) camps.add(new Camp(site));
    }

    private Unit spawn(Type type, Vec3 at, int side, int lane, int tier, Camp camp) {
        ServerLevel level = room.level();
        Mob mob = type.entity.create(level, EntitySpawnReason.TRIGGERED);
        if (mob == null) throw new IllegalStateException("Unable to create " + type);
        mob.setNoAi(true);
        mob.setSilent(true);
        mob.setPersistenceRequired();
        mob.setCanPickUpLoot(false);
        mob.skipDropExperience();
        mob.setNoGravity(true);
        mob.getAttribute(Attributes.SCALE).setBaseValue(type.scale);
        mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(type.structure() || type.boss() ? 1 : .35);
        if (type.structure()) mob.addTag(BUILDING);
        if (type.minion()) {
            var weapon = switch (type) {
                case BACK -> Items.BOW;
                case CANNON -> Items.CROSSBOW;
                case SUPER -> Items.DIAMOND_AXE;
                default -> Items.IRON_SWORD;
            };
            MatchUnitArt.uniform(mob, side, type == Type.SUPER || type == Type.CANNON, weapon);
        }
        mob.setPos(at);
        double growth = type.structure() ? 1 : 1 + Math.min(15, room.age() / (90 * SECOND)) * (type.minion() ? .065 : .085);
        mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(type.health * growth);
        mob.setHealth(mob.getMaxHealth());
        if (mob.getAttribute(Attributes.ATTACK_DAMAGE) != null) mob.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(0);
        String label = type == Type.TOWER && lane < 0 ? "核心守卫塔" : type.name;
        mob.setCustomName(Component.literal(label).withStyle(side == 0 ? ChatFormatting.AQUA
                : side == 1 ? ChatFormatting.RED : ChatFormatting.GOLD));
        mob.setCustomNameVisible(type.structure() || type.boss());
        if (side >= 0) level.getScoreboard().addPlayerToTeam(mob.getScoreboardName(), room.team(side));
        if (!place(level, mob)) {
            level.getScoreboard().removePlayerFromTeam(mob.getScoreboardName());
            throw new IllegalStateException("Unable to place " + type + " at " + at);
        }
        var shell = type.structure() ? MatchUnitArt.monument(level, at, side, type.name().toLowerCase(java.util.Locale.ROOT))
                : List.<Display.BlockDisplay>of();
        var u = new Unit(type, mob, at, side, lane, tier, camp, (float)(type.damage * growth), shell);
        actors.put(mob.getUUID(), u);
        if (type.minion()) minions[side][lane]++;
        if (type.structure()) ANCHORS.put(mob.getUUID(), u);
        if (camp != null) camp.pack.add(u);
        return u;
    }

    private void spawnPack(Camp camp) {
        var at = camp.site.pos();
        spawn(camp.leader, at, -1, -1, 0, camp);
        switch (camp.leader) {
            case WOLVES -> {
                spawn(Type.SMALL_WOLF, at.add(1.6, 0, 1.2), -1, -1, 1, camp);
                spawn(Type.SMALL_WOLF, at.add(-1.6, 0, 1.2), -1, -1, 2, camp);
            }
            case RAPTORS -> {
                for (int i = 0; i < 4; i++) {
                    double a = i * Math.PI / 2;
                    spawn(Type.SMALL_RAPTOR, at.add(1.65 * Math.cos(a), 0, 1.65 * Math.sin(a)), -1, -1, i + 1, camp);
                }
            }
            case KRUGS -> spawn(Type.SMALL_KRUG, at.add(1.5, 0, 0), -1, -1, 1, camp);
            default -> {}
        }
        if (camp.leader.boss()) announce(camp.leader.name + " 已降临河谷");
    }

    private void spawnWave() {
        wave++;
        nextWave += WAVE_PERIOD;
        int interval = room.age() >= 25 * 60 * SECOND ? 1 : room.age() >= 15 * 60 * SECOND ? 2 : 3;
        for (int side = 0; side < 2; side++) {
            boolean overwhelming = inhibitors[1 - side][0] == null && inhibitors[1 - side][1] == null && inhibitors[1 - side][2] == null;
            for (int lane = 0; lane < 3; lane++) {
                if (minions[side][lane] >= MAX_PER_LANE) continue;
                List<Vec3> route = room.map().lane(side, lane);
                Vec3 forward = route.get(2).subtract(route.get(1)).normalize();
                Vec3 across = new Vec3(-forward.z, 0, forward.x);
                boolean superWave = inhibitors[1 - side][lane] == null;
                int count = 6 + (superWave ? (overwhelming ? 2 : 1) : wave % interval == 0 ? 1 : 0);
                for (int i = 0; i < count; i++) {
                    Type type = i < 3 ? Type.FRONT : i < 6 ? Type.BACK : superWave ? Type.SUPER : Type.CANNON;
                    double offset = i < 6 ? (i % 3 - 1) * 1.22 : count == 8 ? (i == 6 ? -.8 : .8) : 0;
                    Vec3 start = route.get(1).add(forward.scale(4.4 - i / 3 * 1.5)).add(across.scale(offset));
                    spawn(type, start, side, lane, -1, null).lateral = offset;
                }
            }
        }
    }

    private boolean exposed(Unit u) {
        if (!u.type.structure()) return true;
        if (u.type == Type.TOWER && u.lane >= 0) return u.tier == 0 || towers[u.side][u.lane][u.tier - 1] == null;
        if (u.type == Type.INHIBITOR) return towers[u.side][u.lane][2] == null;
        if (u.type == Type.NEXUS && (baseTowers[u.side][0] != null || baseTowers[u.side][1] != null)) return false;
        for (Unit inhibitor : inhibitors[u.side]) if (inhibitor == null) return true;
        return false;
    }

    private int allegiance(LivingEntity entity) {
        if (entity instanceof ServerPlayer p) return room.side(p);
        ServerPlayer owner = ArenaSummons.owner(entity);
        return owner != null ? room.side(owner) : side(entity);
    }

    boolean allowDamage(LivingEntity target, DamageSource source) {
        Unit u = unit(target);
        if (u == null) return true;
        if (!playing || !(source.getEntity() instanceof LivingEntity attacker)) return false;
        int team = allegiance(attacker);
        return team >= 0 && team != u.side && !u.returning && exposed(u);
    }

    /** Called only for real health losses. A hero damaging a defender draws tower and minion aggro. */
    void hit(ServerPlayer attacker, LivingEntity target) {
        if (!playing || room.side(attacker) < 0) return;
        Unit victim = unit(target);
        if (victim != null && victim.camp != null) {
            for (Unit u : victim.camp.pack) {
                if (!u.returning) u.target = attacker;
            }
        } else if (target instanceof ServerPlayer defender && room.side(defender) == 1 - room.side(attacker)) {
            for (Unit u : actors.values()) {
                if (u.side != room.side(defender) || !u.type.minion() && u.type != Type.TOWER) continue;
                double range = u.type == Type.TOWER ? u.type.range : 7.5;
                if (horizontal(u.mob.position(), attacker.position()) <= range * range) {
                    if (u.target != attacker) u.shots = 0;
                    u.target = attacker;
                    u.tauntUntil = room.age() + 3 * SECOND;
                }
            }
        }
    }

    boolean death(LivingEntity dead, DamageSource source) {
        Unit u = unit(dead);
        if (u == null) return false;
        if (!actors.remove(dead.getUUID(), u)) return true;
        ServerPlayer killer = source.getEntity() instanceof ServerPlayer player ? player : null;
        if (killer != null && room.side(killer) < 0) killer = null;
        remove(u);
        if (!playing) return true;
        if (u.type.minion()) {
            shareWave(u, killer);
        } else if (u.camp != null) {
            if (u.camp.pack.isEmpty()) u.camp.due = room.age() + u.camp.respawnDelay();
            if (killer != null) neutralReward(u, killer);
        } else {
            destroy(u, killer);
        }
        return true;
    }

    private void shareWave(Unit u, ServerPlayer killer) {
        List<ServerPlayer> nearby = room.players().stream().filter(p -> room.side(p) == 1 - u.side
                && p.isAlive() && !p.isSpectator() && p.level() == room.level()
                && (horizontal(p.position(), u.mob.position()) <= 19 * 19 || p == killer)).toList();
        if (nearby.isEmpty()) return;
        int xp = nearby.size() == 1 ? u.type.xp : Math.max(1, (int)(u.type.xp * 1.24 / nearby.size()));
        for (ServerPlayer player : nearby) room.reward(player, player == killer ? u.type.gold : 0, xp);
    }

    private void neutralReward(Unit u, ServerPlayer killer) {
        room.reward(killer, u.type.gold, u.type.xp);
        int side = room.side(killer);
        long now = ArenaServer.now();
        switch (u.type) {
            case RED, BLUE -> room.economy().grant(killer, u.camp.site.kind(), now + EngineClock.secondsToTicks(120));
            case SCUTTLE -> {
                u.camp.shrineSide = side;
                u.camp.shrineUntil = room.age() + 90 * SECOND;
            }
            case BARON, DRAGON -> {
                boolean ancient = u.type == Type.BARON;
                if (ancient) ancientUntil[side] = room.age() + 180 * SECOND;
                for (ServerPlayer player : room.players()) {
                    if (room.side(player) != side) continue;
                    room.reward(player, ancient ? 300 : 75, ancient ? 250 : 95);
                    room.economy().grant(player, ancient ? "ancient" : "dragon", now + EngineClock.secondsToTicks(ancient ? 180 : 300));
                }
                announce(sideName(side) + "击败了" + u.type.name + (ancient ? "，兵线获得强化" : "，全队获得风翼祝福"));
            }
            default -> {}
        }
    }

    private void destroy(Unit u, ServerPlayer killer) {
        int winningSide = 1 - u.side;
        if (u.type == Type.NEXUS) {
            playing = false;
            room.finish(winningSide);
            return;
        }
        if (u.type == Type.INHIBITOR) {
            inhibitors[u.side][u.lane] = null;
            rebuild[u.side][u.lane] = room.age() + INHIBITOR_REBUILD;
        } else if (u.lane < 0) {
            baseTowers[u.side][u.tier] = null;
        } else {
            towers[u.side][u.lane][u.tier] = null;
        }
        if (killer != null) room.reward(killer, u.type.gold, u.type.xp);
        for (ServerPlayer player : room.players()) if (room.side(player) == winningSide) room.reward(player, 50, 0);
        String name = u.lane >= 0 ? laneName(u.lane) + u.type.name : "核心守卫塔";
        announce(sideName(winningSide) + "摧毁了" + sideName(u.side) + name
                + (u.type == Type.INHIBITOR ? "，该路将派出攻城卫士" : ""));
    }

    private void announce(String message) {
        for (ServerPlayer p : room.players()) p.sendSystemMessage(Component.literal(message).withStyle(ChatFormatting.GOLD));
    }

    private static String laneName(int lane) {
        return switch (lane) { case 0 -> "上路"; case 1 -> "中路"; default -> "下路"; };
    }

    private static String sideName(int side) { return side == 0 ? "蓝方" : "红方"; }

    void tick() {
        if (!playing) return;
        if (room.level().getDifficulty() == Difficulty.PEACEFUL) {
            playing = false;
            announce("世界已切换到和平难度，比赛中止");
            room.finish(-1);
            return;
        }
        int now = room.age();
        for (int side = 0; side < 2; side++) {
            for (int lane = 0; lane < 3; lane++) {
                if (inhibitors[side][lane] == null && now >= rebuild[side][lane]) {
                    inhibitors[side][lane] = spawn(Type.INHIBITOR, room.map().inhibitor(side, lane), side, lane, 0, null);
                    announce(sideName(side) + laneName(lane) + "的兵营水晶已重建");
                }
            }
        }
        if (now >= nextWave) spawnWave();
        for (Camp camp : camps) {
            if (camp.pack.isEmpty() && now >= camp.due) spawnPack(camp);
        }
        // Damage callbacks can remove any unit and can also finish the entire room synchronously.
        for (int i = shots.size() - 1; i >= 0 && playing; i--) {
            Shot shot = shots.get(i);
            if (now < shot.impact) continue;
            shots.remove(i);
            if (shot.target.isAlive() && !shot.target.isRemoved() && shot.target.level() == room.level()
                    && shot.shooter.mob.isAlive() && !shot.shooter.mob.isRemoved()) {
                strike(shot.shooter, shot.target, shot.damage);
            }
        }
        if (!playing) return;
        for (Unit u : List.copyOf(actors.values())) {
            if (!playing) break;
            if (u.mob.isRemoved() || !u.mob.isAlive()) {
                if (actors.remove(u.mob.getUUID(), u)) replaceLost(u);
                continue;
            }
            u.mob.clearFire();
            u.mob.setDeltaMovement(Vec3.ZERO);
            if (u.type.structure()) {
                if (u.mob.distanceToSqr(u.home) > .001) u.mob.setPos(u.home);
                if (now % 10 == Math.floorMod(u.mob.getId(), 10)) updateProtection(u);
                if (u.type != Type.TOWER) continue;
            }
            if (u.camp != null) runNeutral(u, now);
            else runLane(u, now);
        }
    }

    private void updateProtection(Unit structure) {
        boolean escorted = false;
        for (Unit other : actors.values()) {
            if (other.side == 1 - structure.side && other.type.minion() && other.mob.isAlive()
                    && horizontal(other.mob.position(), structure.home) <= 15 * 15) {
                escorted = true;
                break;
            }
        }
        if (escorted) structure.lastWaveNearby = room.age();
        else if (room.age() - (long) structure.lastWaveNearby > 3 * SECOND) structure.lastWaveNearby = Integer.MIN_VALUE;
        boolean locked = !exposed(structure);
        String label = structure.type == Type.TOWER && structure.lane < 0 ? "核心守卫塔" : structure.type.name;
        Component title = Component.literal(locked ? "◆ " + label + " · 封印" : label)
                .withStyle(structure.side == 0 ? ChatFormatting.AQUA : ChatFormatting.RED);
        if (!title.equals(structure.mob.getCustomName())) structure.mob.setCustomName(title);
    }

    private void replaceLost(Unit u) {
        // An unloaded escort or externally discarded anchor never grants a bounty or opens a siege gate.
        float health = u.mob.getHealth();
        remove(u);
        if (u.type.structure()) {
            Unit replacement = spawn(u.type, u.home, u.side, u.lane, u.tier, null);
            replacement.mob.setHealth(Math.max(health, 1));
            if (u.type == Type.INHIBITOR) inhibitors[u.side][u.lane] = replacement;
            else if (u.type == Type.TOWER && u.lane >= 0) towers[u.side][u.lane][u.tier] = replacement;
            else if (u.type == Type.TOWER) baseTowers[u.side][u.tier] = replacement;
        } else if (u.camp != null && u.camp.pack.isEmpty()) {
            u.camp.due = room.age() + SECOND;
        }
    }

    private static double horizontal(Vec3 a, Vec3 b) {
        double dx = a.x - b.x, dz = a.z - b.z;
        return dx * dx + dz * dz;
    }

    private boolean inSight(Unit u, LivingEntity target, double range) {
        return target != null && target.isAlive() && !target.isRemoved() && !target.isSpectator()
                && (!(target instanceof ServerPlayer player) || room.side(player) >= 0 && !MatchParticipant.waiting(player))
                && target.level() == room.level() && horizontal(u.mob.position(), target.position()) <= range * range
                && (u.side < 0 ? !ArenaStealth.hiddenFrom(u.mob, target) : room.vision().sees(u.side, target))
                && u.mob.hasLineOfSight(target);
    }

    private void runLane(Unit u, int now) {
        boolean tower = u.type == Type.TOWER;
        double acquisition = tower ? u.type.range : 10.5;
        if (now >= u.nextScan || u.target != null && !u.target.isAlive()) {
            u.nextScan = now + 5 + Math.floorMod(u.mob.getId(), 3);
            boolean keep = inSight(u, u.target, acquisition) && allegiance(u.target) == 1 - u.side;
            if (!keep || !tower && now >= u.tauntUntil) {
                LivingEntity next = findTarget(u, acquisition);
                if (u.target != next) u.shots = 0;
                u.target = next;
            }
        }
        if (u.target != null && (!u.target.isAlive() || u.target.isRemoved() || u.target.level() != room.level()))
            u.target = null;
        if (u.target == null) {
            if (!tower) advance(u);
            return;
        }
        engage(u, now);
    }

    private LivingEntity findTarget(Unit u, double radius) {
        double bestScore = Double.POSITIVE_INFINITY;
        LivingEntity best = null;
        for (LivingEntity candidate : room.level().getEntitiesOfClass(LivingEntity.class, u.mob.getBoundingBox().inflate(radius))) {
            if (candidate == u.mob || allegiance(candidate) != 1 - u.side || MatchVision.isWard(candidate)) continue;
            Unit other = unit(candidate);
            boolean structure = other != null && other.type.structure();
            if (structure && (u.type == Type.TOWER || !exposed(other))) continue;
            // Once a wave has acquired a defender, it cannot trade up to a distant hero every tick.
            double d = horizontal(candidate.position(), u.mob.position());
            double score = d + (candidate instanceof ServerPlayer ? 110 : structure ? 140 : 0);
            if (score < bestScore && inSight(u, candidate, radius)) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }

    private void advance(Unit u) {
        List<Vec3> route = room.map().lane(u.side, u.lane);
        Vec3 next = route.get(u.waypoint);
        if (horizontal(u.mob.position(), next) <= 2.4 * 2.4 && u.waypoint < route.size() - 1) next = route.get(++u.waypoint);
        Vec3 forward = next.subtract(route.get(u.waypoint - 1)).normalize();
        Vec3 goal = next.add(-forward.z * u.lateral, 0, forward.x * u.lateral);
        move(u, goal, .2, 4.35);
    }

    private void runNeutral(Unit u, int now) {
        if (u.type == Type.SCUTTLE) {
            double along = 3.6 * Math.sin(now / 65.0);
            if (inSight(u, u.target, 5)) {
                along = u.target.getX() < u.mob.getX() ? 4 : -4;
            } else u.target = null;
            move(u, u.home.add(along, 0, along), .12, 3.6);
            return;
        }
        double leash = u.type.boss() ? 11 : 9.5;
        if (u.target != null && (!inSight(u, u.target, leash + 4) || horizontal(u.home, u.target.position()) > leash * leash
                || horizontal(u.mob.position(), u.home) > leash * leash)) {
            u.target = null;
            u.returning = true;
            u.returnStarted = now;
        }
        if (u.returning) {
            move(u, u.home, .15, 5.0);
            if (now % 4 == 0) u.mob.heal(u.mob.getMaxHealth() * .09f);
            if (horizontal(u.mob.position(), u.home) < .35 * .35 || now - u.returnStarted >= 4 * SECOND) {
                u.mob.setPos(u.home);
                u.mob.setHealth(u.mob.getMaxHealth());
                u.returning = false;
            }
        } else if (u.target != null) {
            engage(u, now);
        }
    }

    private void move(Unit u, Vec3 goal, double stop, double speed) {
        if (!ArenaStatuses.canMove(u.mob)) return;
        Vec3 delta = goal.subtract(u.mob.position()).multiply(1, 0, 1);
        double distance = delta.horizontalDistance();
        if (distance <= stop) return;
        double step = speed * Math.clamp(ArenaStatuses.multiplier(u.mob, "move_speed"), .1, 2.5) / SECOND;
        Vec3 motion = delta.scale(Math.min(step, distance - stop) / distance);
        face(u.mob, motion);
        u.mob.move(MoverType.SELF, motion);
        // Units are rooted to this flat arena, including after champion displacements.
        if (Math.abs(u.mob.getY() - u.home.y) > .02 && !ArenaStatuses.has(u.mob, "airborne"))
            u.mob.setPos(u.mob.getX(), u.home.y, u.mob.getZ());
    }

    private static void face(Mob mob, Vec3 direction) {
        float yaw = (float)Math.toDegrees(Math.atan2(-direction.x, direction.z));
        mob.setYRot(yaw);
        mob.setYHeadRot(yaw);
        mob.yBodyRot = yaw;
    }

    private void engage(Unit u, int now) {
        LivingEntity target = u.target;
        double reach = u.type.range + target.getBbWidth() * .5;
        if (horizontal(u.mob.position(), target.position()) > reach * reach) {
            if (u.type != Type.TOWER) move(u, target.position(), reach * .9, u.camp == null ? 4.35 : 3.35);
            return;
        }
        if (now < u.nextAttack || !inSight(u, target, reach) || !ArenaStatuses.canAttack(u.mob)) return;
        face(u.mob, target.position().subtract(u.mob.position()));
        u.mob.swing(InteractionHand.MAIN_HAND);
        u.nextAttack = now + u.type.period;
        double power = u.damage;
        if (u.type.minion() && now < ancientUntil[u.side]) power *= 1.45;
        if (u.type == Type.TOWER && target instanceof ServerPlayer) {
            if (now - u.lastAttack > SECOND * 3) u.shots = 0;
            power *= 1 + .28 * Math.min(4, u.shots++);
            u.lastAttack = now;
        }
        if (u.type == Type.TOWER && target instanceof Mob) power *= 1.15;
        if (u.type.boss()) {
            for (var other : room.players()) {
                if (other != target && inSight(u, other, 6) && other.distanceToSqr(target) <= 16)
                    strike(u, other, (float)(power * .42));
            }
        }
        if (u.type.range > 4) {
            int travel = Math.clamp((int)Math.ceil(u.mob.distanceTo(target) / 2.25), 1, 8);
            shots.add(new Shot(u, target, now + travel, (float)power));
            tracer(u, target);
        } else strike(u, target, (float)power);
    }

    private void strike(Unit u, LivingEntity target, float damage) {
        if (target.isRemoved() || !target.isAlive() || !playing) return;
        target.hurtServer(room.level(), u.source, damage);
    }

    private void tracer(Unit u, LivingEntity target) {
        Vec3 origin = u.mob.position().add(0, u.type == Type.TOWER ? 3.4 : u.mob.getBbHeight() * .7, 0);
        Vec3 end = target.getBoundingBox().getCenter();
        Vec3 delta = end.subtract(origin);
        var dust = new DustParticleOptions(u.side == 0 ? 0x67d9ff : u.side == 1 ? 0xff7451 : 0xedb4ff,
                u.type == Type.TOWER || u.type.boss() ? 1.05f : .60f);
        for (var viewer : room.players()) {
            if (viewer.level() != room.level() || viewer.distanceToSqr(origin) > 48 * 48) continue;
            int team = room.side(viewer);
            if (team < 0 || !room.vision().sees(team, u.mob) || !room.vision().sees(team, target)) continue;
            int count = u.type == Type.TOWER || u.type.boss() ? 8 : 3;
            for (int i = 1; i <= count; i++) {
                Vec3 p = origin.add(delta.scale(i / (double)count));
                room.level().sendParticles(viewer, dust, false, false, p.x, p.y, p.z, 1, .02, .02, .02, 0);
            }
            room.level().sendParticles(viewer, ParticleTypes.CRIT, false, false, end.x, end.y, end.z, 3, .09, .08, .09, .04);
        }
    }

    void vision(BiConsumer<Vec3, Integer> add, int side) {
        for (Unit u : actors.values()) {
            if (u.side == side && u.mob.isAlive() && !u.mob.isRemoved())
                add.accept(u.mob.position(), u.type.minion() ? 12 : 17);
        }
        for (Camp camp : camps) {
            if (camp.shrineSide == side && room.age() < camp.shrineUntil) add.accept(camp.site.pos(), 17);
        }
    }

    boolean detector(Vec3 point, int side) {
        for (Unit u : actors.values()) {
            if (u.side == side && u.type == Type.TOWER && u.mob.isAlive() && horizontal(point, u.home) <= 9 * 9)
                return true;
        }
        return false;
    }

    void write(ServerPlayer viewer, JsonObject root) {
        int viewerSide = room.side(viewer);
        if (!playing || viewerSide < 0) return;
        JsonObject state = new JsonObject();
        var points = new JsonArray();
        state.addProperty("wave", wave);
        state.addProperty("nextWave", countDown(nextWave));
        for (Camp camp : camps) {
            if (camp.leader.boss()) state.addProperty(camp.site.kind(), camp.pack.isEmpty() ? countDown(camp.due) : 0);
        }
        for (Unit u : actors.values()) {
            if (u.mob.isRemoved() || !u.mob.isAlive() || u.side != viewerSide && !room.vision().sees(viewerSide, u.mob)) continue;
            String kind = u.camp != null ? u.camp.site.kind() : u.type.minion() ? "minion" : u.type.name().toLowerCase(java.util.Locale.ROOT);
            points.add(point(u.mob, u.side, kind));
        }
        for (ServerPlayer hero : room.players()) {
            if (!hero.isAlive() || hero.isSpectator() || hero.level() != room.level()) continue;
            int side = room.side(hero);
            if (side < 0 || side != viewerSide && !room.vision().sees(viewerSide, hero)) continue;
            JsonObject point = point(hero, side, "hero");
            point.addProperty("hero", ArenaServer.heroId(hero));
            point.addProperty("uuid", hero.getUUID().toString());
            points.add(point);
        }
        state.add("points", points);
        root.add("units", state);
    }

    private int countDown(int deadline) {
        return Math.max(0, (deadline - room.age() + SECOND - 1) / SECOND);
    }

    private static JsonObject point(LivingEntity entity, int side, String kind) {
        JsonObject point = new JsonObject();
        point.addProperty("id", entity.getId());
        point.addProperty("k", kind);
        point.addProperty("side", side);
        point.addProperty("x", Math.round(entity.getX() * 10) / 10.0);
        point.addProperty("z", Math.round(entity.getZ() * 10) / 10.0);
        point.addProperty("hp", Math.round(100 * entity.getHealth() / Math.max(1, entity.getMaxHealth())) / 100.0);
        return point;
    }

    private void remove(Unit u) {
        if (u.type.minion()) minions[u.side][u.lane]--;
        if (u.type.structure()) ANCHORS.remove(u.mob.getUUID(), u);
        if (u.camp != null) u.camp.pack.remove(u);
        for (var part : u.shell) discard(part);
        discard(u.mob);
    }

    @Override public void close() {
        playing = false;
        shots.clear();
        for (Unit u : actors.values()) remove(u);
        actors.clear();
        camps.clear();
    }
}
