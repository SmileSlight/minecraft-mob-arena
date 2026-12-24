package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.engine.EngineClock;
import java.util.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static dev.mobarena.fullmod.server.EngineV2Mechanics.*;

/**
 * Engine V2 Module 4: Mount Split-HP, Directional Shields/Windwalls, Anti-Dash, Bullet Time,
 * Bailout, Frenzy, Vitals, Anchors, Guillotine & Cavalry Highway.
 */
final class EngineV2PhysicsBailout {
    // ---- Spider Jockey ----
    private static final class JockeyState {
        double mountHp;
        double maxMountHp;
        boolean dismounted;
        double courage;
        long remountReadyAt;
        long swingUntil;
        Vec3 swingAnchor;
        double swingRadius;
        double swingAngle;
        long nextAutoArrow;
        long perchUntil;
        int perchShots;
        int perchRank;
        long huntUntil;
        Vec3 huntStart;
        Vec3 huntEnd;
    }
    private static final Map<UUID, JockeyState> JOCKEYS = new HashMap<>();

    // ---- Giant ----
    private static final class GiantState {
        Vec3 ridgeA;
        Vec3 ridgeB;
        long ridgeUntil;
        int ridgeRank;
        long doorUntil;
        Vec3 doorDir;
        boolean doorFirstBlocked;
        int doorRank;
    }
    private static final Map<UUID, GiantState> GIANTS = new HashMap<>();

    // ---- Breeze ----
    private static final class BreezeState {
        long airborneUntil;
        long windBladeUntil;
        long wallUntil;
        Vec3 wallPos;
        Vec3 wallDir;
        int absorbedCount;
        int wallRank;
        long corridorUntil;
        Vec3 corridorStart;
        Vec3 corridorEnd;
    }
    private static final Map<UUID, BreezeState> BREEZES = new HashMap<>();

    // ---- Elder Guardian ----
    private record BulletTimeField(Vec3 pos, double radius, int rank, long until) {}
    private static final Map<UUID, BulletTimeField> BULLET_FIELDS = new HashMap<>();

    // ---- Iron Golem ----
    private static final class GolemState {
        long domeUntil;
        int domeRank;
        final Set<UUID> domeStopped = new HashSet<>();
        long dropAt;
        Vec3 dropPos;
        double dropDmg;
    }
    private static final Map<UUID, GolemState> GOLEMS = new HashMap<>();

    // ---- Zombie Villager ----
    private static final class VillagerState {
        int emeralds = 1;
        long nextPassiveEmerald;
        final Map<UUID, Long> bailoutAllies = new HashMap<>(); // ally UUID -> expiry
        LivingEntity tetherTarget;
        long tetherSnapAt;
        double tetherDmg;
    }
    private record BailoutBurn(ServerPlayer caster, long until, long nextDrain, double drainPerTick) {}
    private static final Map<UUID, VillagerState> VILLAGERS = new HashMap<>();
    private static final Map<UUID, BailoutBurn> BAILOUT_BURNS = new HashMap<>();

    // ---- Zombie Horse ----
    private static final class HorseState {
        Vec3 saddlePos;
        long saddleUntil;
        double saddleShield;
        long highwayUntil;
        Vec3 highwayStart;
        Vec3 highwayEnd;
    }
    private static final Map<UUID, HorseState> HORSES = new HashMap<>();

    // ---- Mutant Zombie ----
    private static final Map<UUID, Long> MUTANT_REVENGE = new HashMap<>();

    // ---- Zoglin ----
    private static final class ZoglinState {
        long frenzyUntil;
        int frenzyRank;
        long undyingUntil;
    }
    private static final Map<UUID, ZoglinState> ZOGLINS = new HashMap<>();

    // ---- Killer Rabbit ----
    private static final class VitalMark {
        int quadrant; // 0=+X, 1=-X, 2=+Z, 3=-Z
        long respawnAt;
    }
    private static final Map<UUID, Map<UUID, VitalMark>> RABBIT_VITALS = new HashMap<>();

    // ---- Vindicator ----
    private static final class VindicatorState {
        long furyUntil;
        long ultRecastUntil;
        int ultRank;
    }
    private static final Map<UUID, VindicatorState> VINDICATORS = new HashMap<>();

    // ---- Skeleton Horse Rider ----
    private static final class RiderState {
        int qStacks;
        long qStackUntil;
        long ringUntil;
        long nextRingTick;
        double ringDmg;
    }
    private static final Map<UUID, RiderState> RIDERS = new HashMap<>();

    // ---- Zombie Nautilus ----
    private static final class NautilusState {
        final Map<UUID, Long> rootIcd = new HashMap<>();
        long rollUntil;
        double rollDmg;
        LivingEntity depthTarget;
        Vec3 depthPos;
        double depthDmg;
        long depthUntil;
        final Set<UUID> depthHit = new HashSet<>();
    }
    private static final Map<UUID, NautilusState> NAUTILUSES = new HashMap<>();

    // ---- Piglin Brute ----
    private static final class BruteState {
        long ragnarokUntil;
        long ragnarokCapUntil;
        int ragnarokRank;
    }
    private static final Map<UUID, BruteState> BRUTES = new HashMap<>();

    // ---- Slime / Hoglin / Camel Husk ----
    private static final Map<UUID, Long> SLIME_BILLIARD = new HashMap<>();
    private static final Map<UUID, Long> HOGLIN_R_RECAST = new HashMap<>();
    private static final Map<UUID, Long> CAMEL_R_WINDOW = new HashMap<>();

    private EngineV2PhysicsBailout() {}

    static boolean executeEffect(ArenaSkills skills, ServerPlayer owner, ArenaSummons summons, String id,
                                 JsonObject e, LivingEntity target, double amount, int rank,
                                 Vec3 center, boolean passive, long now, Vec3 origin) {
        String type = str(e, "type", "");
        return switch (type) {
            case "jockey_web_swing" -> castJockeyQ(owner, id, rank, center, now);
            case "jockey_wall_perch" -> castJockeyW(owner, id, rank, now);
            case "jockey_pounce_net" -> castJockeyE(owner, id, rank, center, now);
            case "jockey_hunt_field" -> castJockeyR(owner, id, rank, center, now);
            case "giant_rock_ridge" -> castGiantQ(owner, id, rank, center, now);
            case "giant_rock_door" -> castGiantW(owner, id, rank, center, now);
            case "giant_titan_clap" -> castGiantE(owner, id, rank, center, now);
            case "breeze_rocket_charge" -> castBreezeQ(owner, id, rank, center, now);
            case "breeze_wind_wall" -> castBreezeW(owner, id, rank, center, now);
            case "breeze_air_dive" -> castBreezeE(owner, skills, id, rank, center, now);
            case "breeze_gale_corridor" -> castBreezeR(owner, id, rank, center, now);
            case "elder_bullet_time" -> castElderE(owner, id, rank, center, now);
            case "golem_anti_dash_dome" -> castGolemW(owner, id, rank, now);
            case "golem_hero_drop" -> castGolemR(owner, id, rank, center, now);
            case "villager_golden_apple" -> castVillagerW(owner, id, rank, center, now);
            case "villager_tether_chain" -> castVillagerE(owner, id, rank, target, center, now);
            case "villager_warning_bell" -> castVillagerR(owner, id, rank, now);
            case "horse_phantom_saddle" -> castHorseW(owner, id, rank, center, now);
            case "horse_cavalry_highway" -> castHorseR(owner, id, rank, center, now);
            case "mutant_live_throw" -> castMutantW(owner, id, rank, target, center, now);
            case "mutant_unstoppable_rush" -> castMutantR(owner, id, rank, center, now);
            case "zoglin_blood_frenzy" -> castZoglinW(owner, id, rank, center, now);
            case "zoglin_clear_roar" -> castZoglinE(owner, id, rank, center, now);
            case "zoglin_undying_rage" -> castZoglinR(owner, id, rank, center, now);
            case "rabbit_vital_leap" -> castRabbitQ(owner, skills, id, rank, center, now);
            case "rabbit_vital_spin" -> castRabbitE(owner, id, rank, center, now);
            case "vindicator_guillotine" -> castVindicatorR(owner, skills, id, rank, target, center, now);
            case "rider_whirl_halberd" -> castRiderQ(owner, skills, id, rank, now);
            case "rider_lightning_ring" -> castRiderW(owner, id, rank, now);
            case "nautilus_anchor_hook" -> castNautilusQ(owner, skills, id, rank, center, now);
            case "nautilus_shell_roll" -> castNautilusW(owner, id, rank, center, now);
            case "nautilus_depth_charge" -> castNautilusR(owner, id, rank, target, center, now);
            case "brute_shield_shatter" -> castBruteQ(owner, id, rank, center, now);
            case "brute_ragnarok" -> castBruteR(owner, id, rank, now);
            case "slime_billiard_slam" -> castSlimeQ(owner, id, rank, center, now);
            case "hoglin_ram_push" -> castHoglinE(owner, id, rank, center, now);
            case "hoglin_double_charge" -> castHoglinR(owner, id, rank, center, now);
            case "camel_dune_leap" -> castCamelR(owner, id, rank, center, now);
            default -> false;
        };
    }

    // =========================================================================
    // 1. SPIDER JOCKEY: Split Mount HP, Courage Remount, Swing & Wall Perch
    // =========================================================================
    private static JockeyState jockey(ServerPlayer owner) {
        return JOCKEYS.computeIfAbsent(owner.getUUID(), k -> {
            JockeyState j = new JockeyState();
            j.maxMountHp = mountMaxHp(lv(owner));
            j.mountHp = j.maxMountHp;
            return j;
        });
    }

    static double mountMaxHp(int level) {
        return 240.0 + (Math.max(1, level) - 1) * 26.0;
    }

    static boolean mobileBasicWindup(ServerPlayer owner) {
        if (!"spider_jockey".equals(ArenaServer.heroId(owner))) return false;
        if (ArenaStatuses.has(owner, "break_passive")) return false;
        return !jockey(owner).dismounted;
    }

    private static boolean castJockeyQ(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        JockeyState j = jockey(owner);
        if (j.dismounted) return false;
        Vec3 dir = aimDir(owner, center);
        var wall = ArenaFields.clip(owner, owner.getEyePosition(), owner.getEyePosition().add(dir.scale(8.5)));
        Vec3 anchor = wall.getType() != HitResult.Type.MISS ? wall.getLocation() : owner.position().add(dir.scale(5.5));
        j.swingAnchor = new Vec3(anchor.x, owner.getY(), anchor.z);
        j.swingRadius = Math.clamp(owner.position().subtract(j.swingAnchor).horizontalDistance(), 2.5, 7.0);
        j.swingAngle = Math.atan2(owner.getZ() - j.swingAnchor.z, owner.getX() - j.swingAnchor.x);
        j.swingUntil = now + sec(1.4);
        j.nextAutoArrow = now;
        EngineV2VisualEvents.beam(owner, "jockey_web_line", owner.getEyePosition(), anchor, 28);
        return true;
    }

    private static boolean castJockeyW(ServerPlayer owner, String id, int rank, long now) {
        JockeyState j = jockey(owner);
        if (j.dismounted) return false;
        j.perchUntil = now + sec(3.0);
        j.perchShots = 3;
        j.perchRank = rank;
        EngineV2VisualEvents.on(owner, owner, "jockey_perch", owner.position().add(0, 1.5, 0), Vec3.ZERO, 60);
        return true;
    }

    private static boolean castJockeyE(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        JockeyState j = jockey(owner);
        Vec3 dir = aimDir(owner, center);
        double dmg = 55 + (rank - 1) * 20 + bonusAd(owner) * 0.50;
        if (j.dismounted) {
            // Pocket shotgun net + recoil + +25 courage
            Vec3 end = owner.position().add(dir.scale(4.5));
            for (LivingEntity enemy : enemiesOnLine(owner, owner.position(), end, 1.6)) {
                ArenaServer.damage(owner, enemy, dmg * 0.85, "physical", false, id);
                ArenaStatuses.apply(owner, enemy, "slow", 0.40, 26, 1, "", 1, false, now);
            }
            addJockeyCourage(owner, j, 25, now);
            ServerMotion.arenaDash(owner, dir.scale(-1), 3.2, 6, 0.15f, null);
            EngineV2VisualEvents.beam(owner, "jockey_net", owner.position(), end, 10);
            return true;
        }
        // Mounted pounce + root + backflip
        Vec3 end = owner.position().add(dir.scale(4.5));
        List<LivingEntity> hits = enemiesOnLine(owner, owner.position(), end, 1.25);
        if (!hits.isEmpty()) {
            LivingEntity first = hits.get(0);
            ArenaServer.damage(owner, first, dmg, "physical", false, id);
            ArenaStatuses.apply(owner, first, "root", 1, 15, 1, "", 1, false, now);
            ServerMotion.arenaDash(owner, dir.scale(-1), 2.2, 6, 0.25f, null);
        } else {
            ServerMotion.arenaDash(owner, dir, 4.5, 7, 0.2f, null);
        }
        EngineV2VisualEvents.beam(owner, "jockey_pounce", owner.position(), end, 10);
        return true;
    }

    private static boolean castJockeyR(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        JockeyState j = jockey(owner);
        Vec3 dir = aimDir(owner, center);
        j.huntStart = owner.position();
        j.huntEnd = owner.position().add(dir.scale(12.0));
        j.huntUntil = now + sec(5.0);
        EngineV2VisualEvents.beam(owner, "jockey_hunt_field", j.huntStart.add(0, 0.15, 0), j.huntEnd.add(0, 0.15, 0), 100);
        ArenaStatuses.apply(owner, owner, "haste", 0.30 + (rank - 1) * 0.08, 100, 1, "", 1, false, now);
        ArenaStatuses.apply(owner, owner, "attack_haste", 0.25 + (rank - 1) * 0.10, 100, 1, "", 1, false, now);
        return true;
    }

    private static void addJockeyCourage(ServerPlayer owner, JockeyState j, double delta, long now) {
        if (!j.dismounted || j.remountReadyAt > now) return;
        j.courage = Math.min(100.0, j.courage + delta);
        if (j.courage >= 100.0) {
            j.dismounted = false;
            j.courage = 0;
            j.maxMountHp = mountMaxHp(lv(owner));
            j.mountHp = j.maxMountHp * 0.55;
            ArenaStatuses.remove(owner, STATUS_JOCKEY_DISMOUNT);
            EngineV2VisualEvents.area(owner, "jockey_remount", owner.position(), 2.2, 16);
        }
    }

    // =========================================================================
    // 2. GIANT: Granite Ridge Wall + Shatter, Braum Obsidian Door & Sett Clap
    // =========================================================================
    private static GiantState giant(ServerPlayer owner) {
        return GIANTS.computeIfAbsent(owner.getUUID(), k -> new GiantState());
    }

    private static boolean castGiantQ(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        GiantState g = giant(owner);
        if (g.ridgeUntil > now && g.ridgeA != null) {
            // Shatter rock ridge into boulder shotgun!
            Vec3 mid = g.ridgeA.lerp(g.ridgeB, 0.5);
            Vec3 dir = aimDir(owner, center);
            Vec3 end = mid.add(dir.scale(5.5));
            g.ridgeUntil = 0;
            double dmg = 85 + (g.ridgeRank - 1) * 26 + bonusAd(owner) * 0.65;
            EngineV2VisualEvents.beam(owner, "giant_shatter", mid.add(0, 0.8, 0), end.add(0, 0.8, 0), 12);
            for (LivingEntity enemy : enemiesOnLine(owner, mid, end, 2.2)) {
                ArenaServer.damage(owner, enemy, dmg, "physical", false, id);
                ArenaStatuses.apply(owner, enemy, "stun", 1, 14, 1, "", 1, false, now);
            }
            return true;
        }
        Vec3 dir = aimDir(owner, center);
        Vec3 perp = new Vec3(-dir.z, 0, dir.x).normalize();
        Vec3 mid = owner.position().add(dir.scale(3.2));
        g.ridgeA = mid.add(perp.scale(-2.25));
        g.ridgeB = mid.add(perp.scale(2.25));
        g.ridgeUntil = now + sec(4.0);
        g.ridgeRank = rank;
        double dmg = 60 + (rank - 1) * 22 + bonusAd(owner) * 0.45;
        ArenaFields.terrain(owner, "cracked_stone_bricks", mid, 80, now, id, new JsonObject());
        EngineV2VisualEvents.beam(owner, "giant_ridge", g.ridgeA.add(0, 0.5, 0), g.ridgeB.add(0, 0.5, 0), 80);
        for (LivingEntity enemy : enemiesOnLine(owner, g.ridgeA, g.ridgeB, 1.2)) {
            ArenaServer.damage(owner, enemy, dmg, "physical", false, id);
            if (ArenaStatuses.canDisplace(enemy)) ServerMotion.grab(owner, enemy, enemy.position().add(dir.scale(1.6)), 5);
        }
        return true;
    }

    private static boolean castGiantW(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        GiantState g = giant(owner);
        g.doorDir = aimDir(owner, center);
        g.doorUntil = now + sec(3.2);
        g.doorFirstBlocked = false;
        g.doorRank = rank;
        ArenaStatuses.apply(owner, owner, "haste", 0.10, 64, 1, "", 1, false, now);
        EngineV2VisualEvents.areaDir(owner, "giant_door", owner.position().add(0, 1.0, 0), g.doorDir.scale(4.2), 64);
        return true;
    }

    private static boolean castGiantE(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        Vec3 perp = new Vec3(-dir.z, 0, dir.x).normalize();
        Vec3 mid = owner.position().add(dir.scale(2.0));
        double dmg = 65 + (rank - 1) * 25 + owner.getMaxHealth() * 0.04;
        List<LivingEntity> caught = enemiesInRadius(owner, mid, 3.4);
        EngineV2VisualEvents.beam(owner, "giant_clap", mid.add(perp.scale(-3.2)), mid.add(perp.scale(3.2)), 12);
        for (LivingEntity enemy : caught) {
            ArenaServer.damage(owner, enemy, dmg, "physical", false, id);
            ServerMotion.grab(owner, enemy, mid, 6);
            if (caught.size() >= 2) ArenaStatuses.apply(owner, enemy, "stun", 1, 18, 1, "", 1, false, now);
        }
        return true;
    }

    // =========================================================================
    // 3. BREEZE: Rocket Jump, Yasuo Windwall+Recast, Air Dive & Gale Corridor
    // =========================================================================
    private static BreezeState breeze(ServerPlayer owner) {
        return BREEZES.computeIfAbsent(owner.getUUID(), k -> new BreezeState());
    }

    private static boolean castBreezeQ(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        BreezeState b = breeze(owner);
        Vec3 at = center != null ? clampReach(owner.position(), center, 9.5)
                : owner.position().add(aimDir(owner, null).scale(5.0));
        at = findFloorSpot(owner, at, at);
        double dmg = 75 + (rank - 1) * 27 + ap(owner) * 0.62;
        EngineV2VisualEvents.area(owner, "breeze_charge", at, 2.4, 12);
        for (LivingEntity enemy : enemiesInRadius(owner, at, 2.4)) {
            ArenaServer.damage(owner, enemy, dmg, "magic", false, id);
            ArenaStatuses.apply(owner, enemy, "airborne", 0.30, 7, 1, "", 1, false, now);
        }
        // Self/ally zero-damage rocket jump over walls!
        for (ServerPlayer ally : alliesInRadius(owner, at, 2.4, true)) {
            Vec3 away = ally.position().subtract(at).multiply(1, 0, 1);
            Vec3 launchDir = away.lengthSqr() < 0.04 ? aimDir(ally, null) : away.normalize();
            Vec3 dest = findFloorSpot(ally, ally.position().add(launchDir.scale(5.2)), ally.position());
            if (ServerMotion.wallFlight(ally, dest, 10, 1.8f)) {
                if (ally == owner) {
                    b.airborneUntil = now + sec(0.75);
                    b.windBladeUntil = now + sec(4.0);
                }
            }
        }
        return true;
    }

    private static boolean castBreezeW(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        BreezeState b = breeze(owner);
        if (b.wallUntil > now) {
            fireBreezeWindBeam(owner, b, id, center, now);
            return true;
        }
        Vec3 dir = aimDir(owner, center);
        b.wallPos = owner.position().add(dir.scale(2.2));
        b.wallDir = dir;
        b.wallUntil = now + sec(2.25);
        b.absorbedCount = 0;
        b.wallRank = rank;
        EngineV2VisualEvents.areaDir(owner, "breeze_windwall", b.wallPos.add(0, 1.0, 0), dir.scale(3.6), 45);
        return true;
    }

    private static void fireBreezeWindBeam(ServerPlayer owner, BreezeState b, String id, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        Vec3 start = b.wallPos != null ? b.wallPos : owner.position();
        Vec3 end = start.add(dir.scale(10.0));
        double mult = 1.0 + Math.min(3, b.absorbedCount) * 0.25;
        double dmg = (70 + (b.wallRank - 1) * 25 + ap(owner) * 0.55) * mult;
        b.wallUntil = 0;
        b.absorbedCount = 0;
        EngineV2VisualEvents.beam(owner, "breeze_windbeam", start.add(0, 0.8, 0), end.add(0, 0.8, 0), 12);
        for (LivingEntity enemy : enemiesOnLine(owner, start, end, 1.4)) {
            ArenaServer.damage(owner, enemy, dmg, "magic", false, id);
        }
    }

    private static boolean castBreezeE(ServerPlayer owner, ArenaSkills skills, String id, int rank, Vec3 center, long now) {
        BreezeState b = breeze(owner);
        boolean airDive = b.airborneUntil > now;
        b.airborneUntil = 0;
        b.windBladeUntil = now + sec(4.0);
        Vec3 dir = aimDir(owner, center);
        Vec3 from = owner.position();
        Vec3 dest = findFloorSpot(owner, from.add(dir.scale(4.6)), from);
        ServerMotion.arenaDash(owner, dir, 4.6, 8, airDive ? 0.6f : 0.12f, null);
        double dmg = (50 + (rank - 1) * 18 + ap(owner) * 0.42) * (airDive ? 1.45 : 1.0);
        EngineV2VisualEvents.beam(owner, airDive ? "breeze_air_dive" : "breeze_dash", from, dest, 10);
        for (LivingEntity enemy : enemiesOnLine(owner, from, dest, airDive ? 2.0 : 1.25)) {
            ArenaServer.damage(owner, enemy, dmg, "magic", false, id);
            if (airDive) ArenaStatuses.apply(owner, enemy, "airborne", 0.45, 14, 1, "", 1, false, now);
        }
        if (airDive && skills != null) skills.refundCooldown(id, 0.60, now);
        return true;
    }

    private static boolean castBreezeR(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        BreezeState b = breeze(owner);
        Vec3 dir = aimDir(owner, center);
        b.corridorStart = owner.position();
        b.corridorEnd = owner.position().add(dir.scale(11.0));
        b.corridorUntil = now + sec(3.0);
        double dmg = 165 + (rank - 1) * 75 + ap(owner) * 0.82;
        EngineV2VisualEvents.beam(owner, "breeze_corridor", b.corridorStart.add(0, 1.0, 0), b.corridorEnd.add(0, 1.0, 0), 60);
        for (LivingEntity enemy : enemiesOnLine(owner, b.corridorStart, b.corridorEnd, 1.9)) {
            ArenaServer.damage(owner, enemy, dmg, "magic", false, id);
            ArenaStatuses.apply(owner, enemy, "airborne", 0.55, 18, 1, "", 1, false, now);
        }
        return true;
    }

    // =========================================================================
    // 4. ELDER GUARDIAN: Bullet Time Field & Mining Fatigue
    // =========================================================================
    private static boolean castElderE(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 at = center != null ? clampReach(owner.position(), center, 7.0) : owner.position();
        BULLET_FIELDS.put(owner.getUUID(), new BulletTimeField(at, 4.2, rank, now + sec(3.0)));
        EngineV2VisualEvents.area(owner, "elder_bullet_time", at, 4.2, 60);
        return true;
    }

    // =========================================================================
    // 5. IRON GOLEM: Poppy Anti-Dash Dome & Galio Hero's Entrance Drop
    // =========================================================================
    private static GolemState golem(ServerPlayer owner) {
        return GOLEMS.computeIfAbsent(owner.getUUID(), k -> new GolemState());
    }

    private static boolean castGolemW(ServerPlayer owner, String id, int rank, long now) {
        GolemState g = golem(owner);
        g.domeUntil = now + sec(2.4);
        g.domeRank = rank;
        g.domeStopped.clear();
        ArenaStatuses.apply(owner, owner, "haste", 0.28, 48, 1, "", 1, false, now);
        EngineV2VisualEvents.on(owner, owner, "golem_anti_dash", owner.position(), new Vec3(4.2, 0, 0), 48);
        return true;
    }

    private static boolean castGolemR(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        GolemState g = golem(owner);
        Vec3 pick = center != null ? center : owner.position();
        ServerPlayer ally = alliesInRadius(owner, owner.position(), 22.0, false).stream()
                .min(Comparator.comparingDouble(a -> distSqr(owner, a.position(), pick))).orElse(owner);
        Vec3 targetAt = ally.position();
        double shieldAmt = 110 + (rank - 1) * 55 + owner.getMaxHealth() * 0.08;
        for (ServerPlayer a : alliesInRadius(owner, targetAt, 4.0, true)) {
            ArenaStatuses.shield(owner, a, shieldAmt, 70, "timed", 0, 1, now, id, "", "universal", "replace", false, false);
        }
        g.dropPos = targetAt;
        g.dropDmg = 150 + (rank - 1) * 75 + owner.getMaxHealth() * 0.07;
        g.dropAt = now + sec(0.75);
        EngineV2VisualEvents.area(owner, "golem_drop_warn", targetAt, 4.0, 15);
        return true;
    }

    // =========================================================================
    // 6. ZOMBIE VILLAGER: Renata Bailout, Emeralds, Tether & Warning Bell
    // =========================================================================
    private static VillagerState villager(ServerPlayer owner) {
        return VILLAGERS.computeIfAbsent(owner.getUUID(), k -> new VillagerState());
    }

    private static boolean castVillagerW(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        VillagerState v = villager(owner);
        Vec3 pick = center != null ? center : owner.position();
        ServerPlayer ally = alliesInRadius(owner, owner.position(), 8.0, true).stream()
                .min(Comparator.comparingDouble(a -> distSqr(owner, a.position(), pick))).orElse(owner);
        v.bailoutAllies.put(ally.getUUID(), now + sec(5.0));
        ArenaStatuses.apply(owner, ally, STATUS_BAILOUT, 0.30 + (rank - 1) * 0.08, 100, 1, "", 1, false, now);
        ArenaStatuses.apply(owner, ally, "attack_haste", 0.30 + (rank - 1) * 0.08, 100, 1, "", 1, false, now);
        ArenaStatuses.apply(owner, ally, "haste", 0.25, 100, 1, "", 1, false, now);
        // Lv12+ Masterwork auto-enchant when 5+ emeralds held
        if (lv(owner) >= 12 && v.emeralds >= 5 && !ArenaStatuses.has(ally, STATUS_MASTERWORK)) {
            v.emeralds -= 5;
            ArenaStatuses.apply(owner, ally, STATUS_MASTERWORK, 0.15, 2400, 1, "", 1, true, now);
        }
        EngineV2VisualEvents.on(owner, ally, "villager_bailout", ally.position(), Vec3.ZERO, 100);
        return true;
    }

    private static boolean castVillagerE(ServerPlayer owner, String id, int rank, LivingEntity target, Vec3 center, long now) {
        LivingEntity victim = (target != null && ArenaFields.recipient(owner, target, "enemy"))
                ? target : nearestEnemy(owner, center != null ? center : owner.position(), 8.0);
        if (victim == null) return false;
        double dmg = 55 + (rank - 1) * 23 + ap(owner) * 0.48;
        ArenaServer.damage(owner, victim, dmg, "magic", false, id);
        VillagerState v = villager(owner);
        v.tetherTarget = victim;
        v.tetherDmg = dmg;
        v.tetherSnapAt = now + sec(1.5);
        EngineV2VisualEvents.beam(owner, "villager_tether", owner.getEyePosition(), victim.getBoundingBox().getCenter(), 30);
        return true;
    }

    private static boolean castVillagerR(ServerPlayer owner, String id, int rank, long now) {
        VillagerState v = villager(owner);
        double dmg = 110 + (rank - 1) * 55 + ap(owner) * 0.55;
        EngineV2VisualEvents.area(owner, "villager_bell", owner.position(), 11.0, 24);
        for (LivingEntity enemy : enemiesInRadius(owner, owner.position(), 11.0)) {
            ArenaStatuses.breakConceal(enemy);
            ArenaStatuses.apply(owner, enemy, RevealMark.KEY, 1, 80, 1, "", 1, false, now);
            ArenaStatuses.apply(owner, enemy, "slow", 0.35, 40, 1, "", 1, false, now);
            ArenaServer.damage(owner, enemy, dmg, "magic", false, id);
        }
        // Extend active W bailout durations by +2.5s!
        v.bailoutAllies.replaceAll((uuid, until) -> until > now ? until + sec(2.5) : until);
        return true;
    }

    // =========================================================================
    // 7. ZOMBIE HORSE: Thresh Phantom Saddle & Kled Cavalry Highway
    // =========================================================================
    private static HorseState horse(ServerPlayer owner) {
        return HORSES.computeIfAbsent(owner.getUUID(), k -> new HorseState());
    }

    private static boolean castHorseW(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        HorseState h = horse(owner);
        Vec3 at = center != null ? clampReach(owner.position(), center, 11.5)
                : owner.position().add(aimDir(owner, null).scale(7.5));
        h.saddlePos = findFloorSpot(owner, at, at);
        h.saddleUntil = now + sec(4.0);
        h.saddleShield = 75 + (rank - 1) * 30 + ap(owner) * 0.45;
        EngineV2VisualEvents.area(owner, "horse_saddle", h.saddlePos, 2.2, 80);
        return true;
    }

    private static boolean castHorseR(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        HorseState h = horse(owner);
        Vec3 dir = aimDir(owner, center);
        double dist = 22.0 + Math.clamp(rank, 1, 3) * 2.0; // 24 / 26 / 28m
        Vec3 from = owner.position();
        Vec3 dest = findFloorSpot(owner, from.add(dir.scale(dist)), from.add(dir.scale(10.0)));
        h.highwayStart = from;
        h.highwayEnd = dest;
        h.highwayUntil = now + sec(5.0);
        ArenaStatuses.apply(owner, owner, "cc_immune", 1, 40, 1, "", 1, false, now);
        ArenaStatuses.shield(owner, owner, 180 + (rank - 1) * 90, 80, "timed", 0, 1, now, id, "", "universal", "replace", false, false);
        ServerMotion.wallFlight(owner, dest, 18, 0.3f);
        EngineV2VisualEvents.beam(owner, "horse_highway", from.add(0, 0.2, 0), dest.add(0, 0.2, 0), 100);
        List<LivingEntity> hits = enemiesOnLine(owner, from, dest, 1.8);
        if (!hits.isEmpty()) {
            LivingEntity first = hits.get(0);
            double dmg = 140 + (rank - 1) * 70 + ap(owner) * 0.65;
            EngineV2VisualEvents.area(owner, "horse_crash", first.position(), 3.6, 16);
            for (LivingEntity enemy : enemiesInRadius(owner, first.position(), 3.6)) {
                ArenaServer.damage(owner, enemy, dmg, "magic", false, id);
                ArenaStatuses.apply(owner, enemy, "fear", 1, 21, 1, "", 1, false, now);
            }
        }
        return true;
    }

    // =========================================================================
    // 8. MUTANT ZOMBIE: Live Throw, Sion Rush & Post-Death Berserk
    // =========================================================================
    private static boolean castMutantW(ServerPlayer owner, String id, int rank, LivingEntity target, Vec3 center, long now) {
        LivingEntity victim = (target != null && ArenaFields.recipient(owner, target, "enemy")
                && distSqr(owner, owner.position(), target.position()) <= 3.2 * 3.2)
                ? target : nearestEnemy(owner, owner.position(), 3.0);
        if (victim == null || !ArenaStatuses.canDisplace(victim)) return false;
        Vec3 dir = aimDir(owner, center);
        double dist = victim instanceof ServerPlayer ? 4.8 : 6.5;
        Vec3 land = findFloorSpot(owner, owner.position().add(dir.scale(dist)), owner.position().add(dir.scale(3.0)));
        ServerMotion.grab(owner, victim, land, 10, 1.1f);
        double aoeDmg = 75 + (rank - 1) * 28 + victim.getMaxHealth() * 0.06;
        EngineV2VisualEvents.beam(owner, "mutant_throw", victim.position(), land, 12);
        for (LivingEntity enemy : enemiesInRadius(owner, land, 2.6)) {
            ArenaServer.damage(owner, enemy, aoeDmg, "physical", false, id);
            if (enemy != victim && enemy instanceof ServerPlayer) {
                ArenaStatuses.apply(owner, enemy, "stun", 1, 15, 1, "", 1, false, now);
                ArenaStatuses.apply(owner, victim, "stun", 1, 15, 1, "", 1, false, now);
            }
        }
        return true;
    }

    private static boolean castMutantR(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        Vec3 from = owner.position();
        Vec3 end = findFloorSpot(owner, from.add(dir.scale(18.0)), from.add(dir.scale(10.0)));
        ArenaStatuses.apply(owner, owner, "cc_immune", 1, 30, 1, "", 1, false, now);
        List<LivingEntity> hits = enemiesOnLine(owner, from, end, 1.6);
        Vec3 impact = hits.isEmpty() ? end : hits.get(0).position();
        ServerMotion.wallFlight(owner, impact, 16, 0.15f);
        double dmg = 150 + (rank - 1) * 75 + bonusAd(owner) * 0.80;
        EngineV2VisualEvents.area(owner, "mutant_slam", impact, 3.8, 16);
        for (LivingEntity enemy : enemiesInRadius(owner, impact, 3.8)) {
            ArenaServer.damage(owner, enemy, dmg, "physical", false, id);
            ArenaStatuses.apply(owner, enemy, "airborne", 0.55, 22, 1, "", 1, false, now);
        }
        return true;
    }

    // =========================================================================
    // 9. ZOGLIN: Briar Frenzy, Clear Roar & Tryndamere Undying Rage
    // =========================================================================
    private static ZoglinState zoglin(ServerPlayer owner) {
        return ZOGLINS.computeIfAbsent(owner.getUUID(), k -> new ZoglinState());
    }

    private static boolean castZoglinW(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        ZoglinState z = zoglin(owner);
        if (z.frenzyUntil > now) {
            // Recast Throat-Rip execute bite + 45% heal
            z.frenzyUntil = 0;
            ArenaStatuses.remove(owner, STATUS_ZOGLIN_FRENZY);
            LivingEntity victim = nearestEnemy(owner, owner.position(), 3.6);
            if (victim != null) {
                double missing = Math.max(0, victim.getMaxHealth() - victim.getHealth());
                double dmg = 65 + (z.frenzyRank - 1) * 24 + bonusAd(owner) * 0.65 + missing * 0.12;
                if (ArenaServer.damage(owner, victim, dmg, "physical", false, id)) {
                    ArenaServer.heal(owner, owner, dmg * 0.45);
                }
            }
            return true;
        }
        z.frenzyUntil = now + sec(4.0);
        z.frenzyRank = rank;
        ServerMotion.arenaDash(owner, aimDir(owner, center), 2.8, 6, 0.15f, null);
        ArenaStatuses.apply(owner, owner, STATUS_ZOGLIN_FRENZY, 1, 80, 1, "", 1, false, now);
        ArenaStatuses.apply(owner, owner, "haste", 0.40 + (rank - 1) * 0.05, 80, 1, "", 1, false, now);
        ArenaStatuses.apply(owner, owner, "attack_haste", 0.55 + (rank - 1) * 0.10, 80, 1, "", 1, false, now);
        return true;
    }

    private static boolean castZoglinE(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        ZoglinState z = zoglin(owner);
        z.frenzyUntil = 0;
        ArenaStatuses.remove(owner, STATUS_ZOGLIN_FRENZY);
        ArenaStatuses.apply(owner, owner, "damage_reduction", 0.40, 16, 1, "", 1, false, now);
        ArenaServer.heal(owner, owner, owner.getMaxHealth() * 0.04);
        Vec3 dir = aimDir(owner, center);
        Vec3 end = owner.position().add(dir.scale(4.6));
        double dmg = 70 + (rank - 1) * 25 + bonusAd(owner) * 0.60;
        EngineV2VisualEvents.beam(owner, "zoglin_roar", owner.position().add(0, 0.8, 0), end.add(0, 0.8, 0), 12);
        for (LivingEntity enemy : enemiesOnLine(owner, owner.position(), end, 1.8)) {
            ArenaServer.damage(owner, enemy, dmg, "physical", false, id);
            Vec3 pushEnd = enemy.position().add(dir.scale(2.8));
            var wall = ArenaFields.clip(owner, enemy.position().add(0, 0.6, 0), pushEnd.add(0, 0.6, 0));
            ServerMotion.grab(owner, enemy, wall.getType() != HitResult.Type.MISS ? wall.getLocation() : pushEnd, 6);
            if (wall.getType() != HitResult.Type.MISS) {
                ArenaServer.damage(owner, enemy, dmg * 0.65, "physical", false, id);
                ArenaStatuses.apply(owner, enemy, "stun", 1, 22, 1, "", 1, false, now);
            }
        }
        return true;
    }

    private static boolean castZoglinR(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        ZoglinState z = zoglin(owner);
        z.undyingUntil = now + sec(3.5);
        ArenaStatuses.apply(owner, owner, STATUS_ZOGLIN_UNDYING, 1, 70, 1, "", 1, false, now);
        Vec3 dest = center != null ? clampReach(owner.position(), center, 7.5)
                : owner.position().add(aimDir(owner, null).scale(6.0));
        dest = findFloorSpot(owner, dest, owner.position());
        ServerMotion.wallFlight(owner, dest, 10, 0.8f);
        double dmg = 130 + (rank - 1) * 65 + bonusAd(owner) * 0.80;
        EngineV2VisualEvents.area(owner, "zoglin_undying", dest, 3.2, 20);
        for (LivingEntity enemy : enemiesInRadius(owner, dest, 3.2)) {
            ArenaServer.damage(owner, enemy, dmg, "physical", false, id);
            ArenaStatuses.apply(owner, enemy, "fear", 1, 10, 1, "", 1, false, now);
        }
        return true;
    }

    // =========================================================================
    // 10. KILLER RABBIT: 4-Quadrant Artery Vitals & Charge Refund
    // =========================================================================
    private static boolean checkAndProcVital(ServerPlayer rabbit, LivingEntity target, long now) {
        if (!(target instanceof ServerPlayer) || ArenaStatuses.has(rabbit, "break_passive")) return false;
        var map = RABBIT_VITALS.computeIfAbsent(rabbit.getUUID(), k -> new HashMap<>());
        VitalMark mark = map.computeIfAbsent(target.getUUID(), k -> {
            var m = new VitalMark();
            m.quadrant = rabbit.getRandom().nextInt(4);
            return m;
        });
        if (mark.respawnAt > now) return false;
        Vec3 delta = rabbit.position().subtract(target.position()).multiply(1, 0, 1);
        if (delta.lengthSqr() < 1e-4) return false;
        boolean hit = switch (mark.quadrant) {
            case 0 -> delta.x > Math.abs(delta.z) * 0.6;
            case 1 -> -delta.x > Math.abs(delta.z) * 0.6;
            case 2 -> delta.z > Math.abs(delta.x) * 0.6;
            default -> -delta.z > Math.abs(delta.x) * 0.6;
        };
        if (!hit) return false;
        double trueDmg = 24 + 4.0 * lv(rabbit) + bonusAd(rabbit) * 0.25 + target.getMaxHealth() * 0.035;
        ArenaServer.damage(rabbit, target, trueDmg, "true", false, "belly");
        ArenaServer.heal(rabbit, rabbit, 26 + 3.0 * lv(rabbit));
        ArenaStatuses.apply(rabbit, rabbit, "haste", 0.25, 30, 1, "", 1, true, now);
        mark.quadrant = (mark.quadrant + 1 + rabbit.getRandom().nextInt(3)) % 4;
        mark.respawnAt = now + sec(1.2);
        EngineV2VisualEvents.area(rabbit, "rabbit_vital_pop", target.getBoundingBox().getCenter(), 1.6, 10);
        return true;
    }

    private static boolean castRabbitQ(ServerPlayer owner, ArenaSkills skills, String id, int rank, Vec3 center, long now) {
        Vec3 dest = center != null ? clampReach(owner.position(), center, 3.8)
                : owner.position().add(aimDir(owner, null).scale(3.6));
        dest = findFloorSpot(owner, dest, owner.position());
        ServerMotion.wallFlight(owner, dest, 6, 0.45f);
        double dmg = 36 + (rank - 1) * 13 + ad(owner) * 0.42;
        boolean proced = false;
        for (LivingEntity enemy : enemiesInRadius(owner, dest, 1.9)) {
            ArenaServer.damage(owner, enemy, dmg, "physical", false, id);
            proced |= checkAndProcVital(owner, enemy, now);
        }
        if (proced && skills != null) skills.reduceCooldown(id, 4.0, 0.5, now);
        return true;
    }

    private static boolean castRabbitE(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        Vec3 from = owner.position();
        Vec3 dest = findFloorSpot(owner, from.add(dir.scale(4.4)), from);
        double dmg = 48 + (rank - 1) * 17 + bonusAd(owner) * 0.50;
        for (LivingEntity enemy : enemiesInRadius(owner, from, 2.8)) {
            ArenaServer.damage(owner, enemy, dmg, "physical", false, id);
            // Force enemy vital to face Rabbit's landing spot!
            var map = RABBIT_VITALS.computeIfAbsent(owner.getUUID(), k -> new HashMap<>());
            VitalMark mark = map.computeIfAbsent(enemy.getUUID(), k -> new VitalMark());
            Vec3 d = dest.subtract(enemy.position());
            mark.quadrant = Math.abs(d.x) >= Math.abs(d.z) ? (d.x >= 0 ? 0 : 1) : (d.z >= 0 ? 2 : 3);
            mark.respawnAt = 0;
        }
        ServerMotion.wallFlight(owner, dest, 7, 0.55f);
        return true;
    }

    // =========================================================================
    // 11. VINDICATOR: Darius 5-Stack Blood Fury & Guillotine Reset
    // =========================================================================
    private static VindicatorState vindicator(ServerPlayer owner) {
        return VINDICATORS.computeIfAbsent(owner.getUUID(), k -> new VindicatorState());
    }

    private static boolean castVindicatorR(ServerPlayer owner, ArenaSkills skills, String id, int rank,
                                           LivingEntity target, Vec3 center, long now) {
        LivingEntity victim = (target instanceof ServerPlayer && ArenaFields.recipient(owner, target, "enemy"))
                ? target : nearestEnemy(owner, center != null ? center : owner.position(), 4.5);
        if (victim == null || distSqr(owner, owner.position(), victim.position()) > 4.6 * 4.6) return false;
        VindicatorState v = vindicator(owner);
        int r = v.ultRecastUntil > now ? Math.max(1, v.ultRank) : Math.clamp(rank, 1, 3);
        v.ultRank = r;
        int stacks = ArenaStatuses.stacksFrom(owner, victim, STATUS_VIND_BLEED);
        double dmg = (120 + (r - 1) * 80 + bonusAd(owner) * 0.75) * (1.0 + stacks * 0.20);
        EngineV2VisualEvents.area(owner, "vindicator_guillotine", victim.position(), 2.0, 14);
        ArenaServer.damage(owner, victim, dmg, "true", false, id);
        if (!victim.isAlive() || (victim instanceof ServerPlayer p && MatchParticipant.waiting(p))) {
            v.furyUntil = now + sec(5.0);
            ArenaStatuses.apply(owner, owner, STATUS_VIND_FURY, 1, 100, 1, "", 1, true, now);
            v.ultRecastUntil = now + sec(20.0);
            if (skills != null) skills.refundCooldown(id, 1.0, now);
        }
        return true;
    }

    // =========================================================================
    // 12. SKELETON HORSE RIDER: Hecarim MS->AD, Mobile Outer-Ring Q & W Ring
    // =========================================================================
    private static RiderState rider(ServerPlayer owner) {
        return RIDERS.computeIfAbsent(owner.getUUID(), k -> new RiderState());
    }

    private static boolean castRiderQ(ServerPlayer owner, ArenaSkills skills, String id, int rank, long now) {
        RiderState r = rider(owner);
        double base = 62 + (rank - 1) * 22 + bonusAd(owner) * 0.78;
        boolean hit = false;
        EngineV2VisualEvents.area(owner, "rider_whirl", owner.position(), 3.9, 8);
        for (LivingEntity enemy : enemiesInRadius(owner, owner.position(), 3.9)) {
            double d = Math.sqrt(distSqr(owner, owner.position(), enemy.position()));
            double mult = d >= 2.3 ? 1.30 : 1.0;
            if (ArenaServer.damage(owner, enemy, base * mult, "physical", false, id)) hit = true;
        }
        if (hit) {
            r.qStacks = Math.min(2, r.qStacks + 1);
            r.qStackUntil = now + sec(6.0);
            if (skills != null) skills.reduceCooldown(id, r.qStacks, 0, now);
        }
        return true;
    }

    private static boolean castRiderW(ServerPlayer owner, String id, int rank, long now) {
        RiderState r = rider(owner);
        r.ringUntil = now + sec(4.0);
        r.nextRingTick = now;
        r.ringDmg = 24 + (rank - 1) * 10 + bonusAd(owner) * 0.25;
        EngineV2VisualEvents.on(owner, owner, "rider_lightning_ring", owner.position(), new Vec3(4.0, 0, 0), 80);
        return true;
    }

    // =========================================================================
    // 13. ZOMBIE NAUTILUS: Anchor Hook (Midpoint/Wall), Shell Roll & Depth Charge
    // =========================================================================
    private static NautilusState nautilus(ServerPlayer owner) {
        return NAUTILUSES.computeIfAbsent(owner.getUUID(), k -> new NautilusState());
    }

    private static boolean castNautilusQ(ServerPlayer owner, ArenaSkills skills, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        Vec3 start = owner.getEyePosition().add(0, -0.2, 0);
        Vec3 end = start.add(dir.scale(11.5));
        var wall = ArenaFields.clip(owner, start, end);
        Vec3 clipEnd = wall.getType() != HitResult.Type.MISS ? wall.getLocation() : end;
        List<LivingEntity> hits = enemiesOnLine(owner, start, clipEnd, 0.85);
        if (!hits.isEmpty()) {
            LivingEntity victim = hits.get(0);
            double dmg = 70 + (rank - 1) * 30 + ap(owner) * 0.65;
            EngineV2VisualEvents.beam(owner, "nautilus_hook", start, victim.getBoundingBox().getCenter(), 10);
            ArenaServer.damage(owner, victim, dmg, "magic_projectile", false, id);
            Vec3 mid = owner.position().lerp(victim.position(), 0.5);
            ServerMotion.grab(owner, victim, mid, 8);
            ServerMotion.wallFlight(owner, findFloorSpot(owner, mid, owner.position()), 8, 0.1f);
            return true;
        }
        if (wall.getType() != HitResult.Type.MISS) {
            // Terrain grapple + 50% CD & 10 mana refund!
            Vec3 pullPos = findFloorSpot(owner, wall.getLocation().subtract(dir.scale(1.1)), owner.position());
            EngineV2VisualEvents.beam(owner, "nautilus_hook", start, wall.getLocation(), 10);
            ServerMotion.wallFlight(owner, pullPos, 9, 0.15f);
            if (skills != null) skills.refundCooldown(id, 0.50, now);
            ArenaServer.resource(owner, 10);
            return true;
        }
        EngineV2VisualEvents.beam(owner, "nautilus_hook", start, end, 8);
        return true;
    }

    private static boolean castNautilusW(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        NautilusState n = nautilus(owner);
        double shield = 75 + (rank - 1) * 30 + owner.getMaxHealth() * 0.09;
        ArenaStatuses.shield(owner, owner, shield, 60, "timed", 0, 1, now, id, "", "universal", "replace", false, false);
        n.rollUntil = now + sec(1.8);
        n.rollDmg = 55 + (rank - 1) * 24 + ap(owner) * 0.45;
        ArenaStatuses.apply(owner, owner, "haste", 0.35, 36, 1, "", 1, false, now);
        EngineV2VisualEvents.on(owner, owner, "nautilus_roll", owner.position(), Vec3.ZERO, 36);
        return true;
    }

    private static boolean castNautilusR(ServerPlayer owner, String id, int rank, LivingEntity target, Vec3 center, long now) {
        LivingEntity victim = (target instanceof ServerPlayer && ArenaFields.recipient(owner, target, "enemy"))
                ? target : nearestEnemy(owner, center != null ? center : owner.position(), 10.5);
        if (victim == null) return false;
        NautilusState n = nautilus(owner);
        n.depthTarget = victim;
        n.depthPos = owner.position();
        n.depthDmg = 150 + (rank - 1) * 70 + ap(owner) * 0.65;
        n.depthUntil = now + sec(4.5);
        n.depthHit.clear();
        EngineV2VisualEvents.area(owner, "nautilus_geyser", n.depthPos, 1.6, 12);
        return true;
    }

    // =========================================================================
    // 14. PIGLIN BRUTE, SLIME, HOGLIN & CAMEL HUSK
    // =========================================================================
    private static boolean castBruteQ(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        Vec3 end = owner.position().add(dir.scale(3.8));
        double base = 82 + (rank - 1) * 30 + ad(owner) * 0.80;
        ArenaServer.resource(owner, 20);
        EngineV2VisualEvents.beam(owner, "brute_shatter", owner.position().add(0, 0.9, 0), end.add(0, 0.9, 0), 10);
        for (LivingEntity enemy : enemiesOnLine(owner, owner.position(), end, 1.7)) {
            double sh = ArenaStatuses.shieldAmount(enemy);
            if (sh > 0) {
                ArenaStatuses.breakShield(enemy, sh + 1000);
                ArenaServer.damage(owner, enemy, Math.min(320.0, sh * 0.60), "true", false, id);
            }
            ArenaServer.damage(owner, enemy, base, "physical", false, id);
        }
        return true;
    }

    private static boolean castBruteR(ServerPlayer owner, String id, int rank, long now) {
        ArenaStatuses.cleanse(owner, "control");
        ArenaServer.resource(owner, 100);
        BruteState b = BRUTES.computeIfAbsent(owner.getUUID(), k -> new BruteState());
        b.ragnarokRank = Math.clamp(rank, 1, 3);
        b.ragnarokUntil = now + sec(4.5);
        b.ragnarokCapUntil = now + sec(6.9);
        ArenaStatuses.apply(owner, owner, "cc_immune", 1, 90, 1, "", 1, false, now);
        ArenaStatuses.apply(owner, owner, "lifesteal", 0.16 + (b.ragnarokRank - 1) * 0.04, 90, 1, "", 1, false, now);
        EngineV2VisualEvents.on(owner, owner, "brute_ragnarok", owner.position(), Vec3.ZERO, 90);
        return true;
    }

    private static boolean castSlimeQ(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        ArenaStatuses.apply(owner, owner, "haste", 0.22, 40, 1, "", 1, false, now);
        LivingEntity victim = nearestEnemy(owner, owner.position().add(dir.scale(1.6)), 2.8);
        if (victim == null) { SLIME_BILLIARD.put(owner.getUUID(), now + sec(3.0)); return true; }
        double dmg = 45 + (rank - 1) * 20 + owner.getMaxHealth() * 0.04;
        ArenaServer.damage(owner, victim, dmg, "magic", false, id);
        Vec3 pushEnd = victim.position().add(dir.scale(2.6));
        var wall = ArenaFields.clip(owner, victim.position().add(0, 0.5, 0), pushEnd.add(0, 0.5, 0));
        LivingEntity collided = enemiesOnLine(owner, victim.position(), pushEnd, 1.1).stream()
                .filter(e -> e != victim).findFirst().orElse(null);
        ServerMotion.grab(owner, victim, wall.getType() != HitResult.Type.MISS ? wall.getLocation() : pushEnd, 6);
        if (wall.getType() != HitResult.Type.MISS || collided != null) {
            ArenaStatuses.apply(owner, victim, "stun", 1, 18, 1, "", 1, false, now);
            ArenaServer.damage(owner, victim, dmg * 0.55, "magic", false, id);
            if (collided != null) {
                ArenaStatuses.apply(owner, collided, "stun", 1, 18, 1, "", 1, false, now);
                ArenaServer.damage(owner, collided, dmg * 0.55, "magic", false, id);
            }
        }
        return true;
    }

    private static boolean castHoglinE(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        Vec3 from = owner.position();
        Vec3 end = findFloorSpot(owner, from.add(dir.scale(6.2)), from.add(dir.scale(3.0)));
        double dmg = 55 + (rank - 1) * 20 + bonusAd(owner) * 0.55;
        ServerMotion.arenaDash(owner, dir, 6.2, 9, 0.1f, null);
        List<LivingEntity> hits = enemiesOnLine(owner, from, end, 1.4);
        if (!hits.isEmpty()) {
            LivingEntity first = hits.get(0);
            ArenaServer.damage(owner, first, dmg, "physical", false, id);
            ServerMotion.grab(owner, first, end.add(dir.scale(0.8)), 9);
        }
        return true;
    }

    private static boolean castHoglinR(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        Vec3 from = owner.position();
        Vec3 end = findFloorSpot(owner, from.add(dir.scale(9.0)), from.add(dir.scale(5.0)));
        boolean secondLeg = HOGLIN_R_RECAST.getOrDefault(owner.getUUID(), 0L) > now;
        if (secondLeg) HOGLIN_R_RECAST.remove(owner.getUUID());
        else HOGLIN_R_RECAST.put(owner.getUUID(), now + sec(1.8));
        ServerMotion.arenaDash(owner, dir, 9.0, 11, 0.12f, null);
        double dmg = (120 + (rank - 1) * 60 + bonusAd(owner) * 0.75) * (secondLeg ? 0.80 : 1.0);
        for (LivingEntity enemy : enemiesOnLine(owner, from, end, 1.6)) {
            ArenaServer.damage(owner, enemy, dmg, "physical", false, id);
            ArenaStatuses.apply(owner, enemy, "armor_break", 20, 70, 1, "", 1, false, now);
            if (secondLeg) ArenaStatuses.apply(owner, enemy, "airborne", 0.45, 16, 1, "", 1, false, now);
        }
        return true;
    }

    private static boolean castCamelR(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        if (CAMEL_R_WINDOW.getOrDefault(owner.getUUID(), 0L) > now) {
            CAMEL_R_WINDOW.remove(owner.getUUID());
            Vec3 dest = center != null ? clampReach(owner.position(), center, 7.5)
                    : owner.position().add(aimDir(owner, null).scale(6.5));
            dest = findFloorSpot(owner, dest, owner.position());
            ServerMotion.wallFlight(owner, dest, 10, 0.9f);
            double dmg = 140 + (rank - 1) * 65 + bonusAd(owner) * 0.70;
            EngineV2VisualEvents.area(owner, "camel_dune_slam", dest, 3.4, 16);
            for (LivingEntity enemy : enemiesInRadius(owner, dest, 3.4)) {
                ArenaServer.damage(owner, enemy, dmg, "physical", false, id);
                ArenaStatuses.apply(owner, enemy, "airborne", 0.50, 18, 1, "", 1, false, now);
            }
            return true;
        }
        CAMEL_R_WINDOW.put(owner.getUUID(), now + sec(5.0));
        ArenaStatuses.apply(owner, owner, "slow_immune", 1, 100, 1, "", 1, false, now);
        double as = 0.25 + (rank - 1) * 0.075;
        for (ServerPlayer ally : alliesInRadius(owner, owner.position(), 5.0, true)) {
            ArenaStatuses.apply(owner, ally, "attack_haste", as, 100, 1, "", 1, false, now);
        }
        return true;
    }

    // =========================================================================
    // Tick, Damage, Intercept & Global Hooks
    // =========================================================================
    static void tickPlayer(ServerPlayer owner, ArenaSkills skills, long now) {
        String hero = ArenaServer.heroId(owner);
        switch (hero) {
            case "spider_jockey" -> tickJockey(owner, now);
            case "breeze" -> {
                BreezeState b = BREEZES.get(owner.getUUID());
                if (b != null && b.wallUntil > 0 && now >= b.wallUntil) fireBreezeWindBeam(owner, b, "w", null, now);
            }
            case "elder_guardian" -> tickElder(owner, now);
            case "iron_golem" -> tickGolem(owner, now);
            case "zombie_villager" -> tickVillager(owner, now);
            case "zombie_horse" -> tickHorse(owner, now);
            case "zoglin" -> tickZoglin(owner, now);
            case "skeleton_horse_rider" -> tickRider(owner, now);
            case "zombie_nautilus" -> tickNautilus(owner, now);
        }
    }

    static void tickGlobalPlayer(ServerPlayer player, long now) {
        // 1. Zombie Villager Bailout Burn HP decay
        BailoutBurn burn = BAILOUT_BURNS.get(player.getUUID());
        if (burn != null) {
            if (now >= burn.until || !player.isAlive()) {
                BAILOUT_BURNS.remove(player.getUUID());
                ArenaStatuses.remove(player, STATUS_BAILOUT_BURN);
                if (player.isAlive()) ArenaServer.trueSelfDamage(player, player.getHealth() + 100);
            } else if (now >= burn.nextDrain) {
                BAILOUT_BURNS.put(player.getUUID(), new BailoutBurn(burn.caster, burn.until, now + sec(0.25), burn.drainPerTick));
                float nextHp = (float) (player.getHealth() - burn.drainPerTick);
                if (nextHp <= 0.5f) {
                    BAILOUT_BURNS.remove(player.getUUID());
                    ArenaStatuses.remove(player, STATUS_BAILOUT_BURN);
                    ArenaServer.trueSelfDamage(player, player.getHealth() + 100);
                } else {
                    player.setHealth(nextHp);
                }
            }
        }
        // 2. Mutant Zombie post-death berserk decay
        Long revUntil = MUTANT_REVENGE.get(player.getUUID());
        if (revUntil != null) {
            if (now >= revUntil || !player.isAlive()) {
                MUTANT_REVENGE.remove(player.getUUID());
                ArenaStatuses.remove(player, STATUS_MUTANT_REVENGE);
                if (player.isAlive()) ArenaServer.trueSelfDamage(player, player.getHealth() + 100);
            } else if (now % sec(0.25) == 0) {
                float next = (float) (player.getHealth() - player.getMaxHealth() * 0.065);
                if (next <= 0.5f) {
                    MUTANT_REVENGE.remove(player.getUUID());
                    ArenaStatuses.remove(player, STATUS_MUTANT_REVENGE);
                    ArenaServer.trueSelfDamage(player, player.getHealth() + 100);
                } else player.setHealth(next);
            }
        }
        // 3. Zombie Horse Phantom Saddle ally pickup & Highway haste
        for (var entry : HORSES.entrySet()) {
            var horseOwner = player.level().getServer().getPlayerList().getPlayer(entry.getKey());
            if (horseOwner == null || !available(horseOwner) || horseOwner == player || !alliedHero(horseOwner, player)) continue;
            HorseState h = entry.getValue();
            if (h.saddleUntil > now && h.saddlePos != null && distSqr(horseOwner, player.position(), h.saddlePos) <= 2.2 * 2.2) {
                h.saddleUntil = 0;
                ArenaStatuses.shield(horseOwner, player, h.saddleShield, 60, "timed", 0, 1, now, "w", "", "universal", "replace", false, false);
                ServerMotion.rescuePull(horseOwner, player, horseOwner.position(), 10);
                EngineV2VisualEvents.beam(horseOwner, "horse_saddle_pull", player.position(), horseOwner.position(), 12);
            }
            if (h.highwayUntil > now && h.highwayStart != null
                    && EngineV2SpatialAnchors.pointSegmentDistSqr(player.position(), h.highwayStart, h.highwayEnd) <= 3.2 * 3.2) {
                ArenaStatuses.apply(horseOwner, player, "haste", 0.55, 16, 1, "", 1, false, now);
                ArenaStatuses.apply(horseOwner, player, "slow_immune", 1, 16, 1, "", 1, false, now);
            }
        }
    }

    private static void tickJockey(ServerPlayer owner, long now) {
        JockeyState j = jockey(owner);
        j.maxMountHp = mountMaxHp(lv(owner));
        if (j.mountHp > j.maxMountHp) j.mountHp = j.maxMountHp;
        if (j.swingUntil > now && j.swingAnchor != null) {
            j.swingAngle += 0.14;
            Vec3 next = new Vec3(j.swingAnchor.x + Math.cos(j.swingAngle) * j.swingRadius,
                    owner.getY(), j.swingAnchor.z + Math.sin(j.swingAngle) * j.swingRadius);
            if (ServerMotion.canPlace(owner, next)) ServerMotion.commitCarried(owner, next, Vec3.ZERO);
            else j.swingUntil = 0;
            if (now >= j.nextAutoArrow) {
                j.nextAutoArrow = now + sec(0.25);
                LivingEntity target = nearestEnemy(owner, owner.position(), 7.5);
                if (target != null) {
                    ArenaServer.damage(owner, target, ad(owner) * 0.65, "physical_projectile", false, "shaft");
                    EngineV2VisualEvents.beam(owner, "jockey_arrow", owner.getEyePosition(), target.getBoundingBox().getCenter(), 5);
                }
            }
        }
        if (j.huntUntil > now && j.huntStart != null && now % sec(0.5) == 0) {
            for (LivingEntity e : enemiesOnLine(owner, j.huntStart, j.huntEnd, 2.25)) {
                ArenaStatuses.apply(owner, e, "slow", 0.28, 20, 1, "", 1, false, now);
                ArenaStatuses.apply(owner, e, RevealMark.KEY, 1, 20, 1, "", 1, false, now);
            }
        }
    }

    private static void tickElder(ServerPlayer owner, long now) {
        BulletTimeField f = BULLET_FIELDS.get(owner.getUUID());
        if (f == null) return;
        if (f.until <= now) { BULLET_FIELDS.remove(owner.getUUID()); return; }
        if (now % sec(0.25) == 0) {
            for (LivingEntity e : enemiesInRadius(owner, f.pos, f.radius)) {
                ArenaStatuses.apply(owner, e, "slow", 0.35, 16, 1, "", 1, false, now);
            }
        }
    }

    private static void tickGolem(ServerPlayer owner, long now) {
        GolemState g = golem(owner);
        if (g.dropAt > 0 && now >= g.dropAt) {
            Vec3 at = g.dropPos;
            double dmg = g.dropDmg;
            g.dropAt = 0;
            if (ServerMotion.canPlace(owner, at)) ServerMotion.commitWallBlink(owner, at, 0);
            EngineV2VisualEvents.area(owner, "golem_drop_land", at, 4.0, 18);
            for (LivingEntity enemy : enemiesInRadius(owner, at, 4.0)) {
                ArenaServer.damage(owner, enemy, dmg, "magic", false, "watch");
                ArenaStatuses.apply(owner, enemy, "airborne", 0.55, 19, 1, "", 1, false, now);
            }
        }
    }

    private static void tickVillager(ServerPlayer owner, long now) {
        VillagerState v = villager(owner);
        if (v.nextPassiveEmerald == 0) v.nextPassiveEmerald = now + sec(90.0);
        else if (now >= v.nextPassiveEmerald) {
            v.nextPassiveEmerald = now + sec(90.0);
            v.emeralds = Math.min(10, v.emeralds + 1);
        }
        if (v.tetherTarget != null) {
            if (!v.tetherTarget.isAlive() || distSqr(owner, owner.position(), v.tetherTarget.position()) > 9.2 * 9.2) {
                v.tetherTarget = null;
            } else if (now >= v.tetherSnapAt) {
                LivingEntity t = v.tetherTarget;
                v.tetherTarget = null;
                ArenaServer.damage(owner, t, v.tetherDmg, "magic", false, "e");
                ArenaStatuses.apply(owner, t, "root", 1, 22, 1, "", 1, false, now);
                for (ServerPlayer a : alliesInRadius(owner, owner.position(), 6.0, true)) {
                    ArenaStatuses.shield(owner, a, 70 + ap(owner) * 0.35, 50, "timed", 0, 1, now, "e", "", "universal", "replace", false, false);
                }
            }
        }
    }

    private static void tickHorse(ServerPlayer owner, long now) {
        if (now % sec(0.5) != 0 || ArenaStatuses.has(owner, "break_passive")) return;
        for (ServerPlayer ally : alliesInRadius(owner, owner.position(), 4.5, false)) {
            ArenaStatuses.apply(owner, ally, "haste", 0.12 + lv(owner) * 0.003, 20, 1, "", 1, true, now);
        }
    }

    private static void tickZoglin(ServerPlayer owner, long now) {
        ZoglinState z = zoglin(owner);
        if (z.frenzyUntil > now && now % sec(0.15) == 0) {
            LivingEntity nearest = nearestEnemy(owner, owner.position(), 10.0);
            if (nearest != null) {
                Vec3 dir = nearest.position().subtract(owner.position()).multiply(1, 0, 1);
                if (dir.lengthSqr() > 1.5) ServerMotion.steer(owner, dir.normalize(), 0.22);
            }
        }
    }

    private static void tickRider(ServerPlayer owner, long now) {
        RiderState r = rider(owner);
        if (r.ringUntil > now && now >= r.nextRingTick) {
            r.nextRingTick = now + sec(1.0);
            for (LivingEntity enemy : enemiesInRadius(owner, owner.position(), 4.0)) {
                ArenaServer.damage(owner, enemy, r.ringDmg, "magic", false, "scabbard");
            }
        }
    }

    private static void tickNautilus(ServerPlayer owner, long now) {
        NautilusState n = nautilus(owner);
        if (n.rollUntil > now) {
            LivingEntity hit = enemiesInRadius(owner, owner.position(), 1.8).stream()
                    .filter(e -> e instanceof ServerPlayer).findFirst().orElse(null);
            if (hit != null) {
                n.rollUntil = 0;
                ArenaServer.damage(owner, hit, n.rollDmg, "magic", false, "w");
                ArenaStatuses.apply(owner, hit, "airborne", 0.45, 15, 1, "", 1, false, now);
                CombatSounds.skillById(owner, "w", "impact", hit.position());
            }
        }
        if (n.depthTarget != null) {
            if (n.depthUntil <= now || !n.depthTarget.isAlive()) { n.depthTarget = null; return; }
            Vec3 to = n.depthTarget.position().subtract(n.depthPos).multiply(1, 0, 1);
            double step = EngineClock.perLegacyTickToEngine(0.62);
            if (to.length() <= step + 0.8) {
                LivingEntity main = n.depthTarget;
                n.depthTarget = null;
                ArenaServer.damage(owner, main, n.depthDmg, "magic", false, "r");
                ArenaStatuses.apply(owner, main, "airborne", 0.65, 22, 1, "", 1, false, now);
                EngineV2VisualEvents.area(owner, "nautilus_geyser", main.position(), 2.6, 16);
                CombatSounds.skillById(owner, "r", "impact", main.position());
            } else {
                Vec3 next = n.depthPos.add(to.normalize().scale(step));
                for (LivingEntity e : enemiesOnLine(owner, n.depthPos, next, 1.35)) {
                    if (e != n.depthTarget && n.depthHit.add(e.getUUID())) {
                        ArenaServer.damage(owner, e, n.depthDmg * 0.65, "magic", false, "r");
                        ArenaStatuses.apply(owner, e, "airborne", 0.40, 12, 1, "", 1, false, now);
                    }
                }
                n.depthPos = next;
            }
        }
    }

    // ---- Intercepts & Modifiers ----
    static boolean interceptDash(ServerPlayer dasher, Vec3 from, Vec3 to, boolean voluntary) {
        if (!voluntary || GOLEMS.isEmpty()) return false;
        long now = ArenaServer.now(dasher);
        for (var entry : GOLEMS.entrySet()) {
            GolemState g = entry.getValue();
            if (g.domeUntil <= now) continue;
            var golem = dasher.level().getServer().getPlayerList().getPlayer(entry.getKey());
            if (golem == null || !available(golem) || !ArenaServer.hostilePair(golem, dasher)) continue;
            boolean enters = EngineV2SpatialAnchors.pointSegmentDistSqr(golem.position(), from, to) <= 4.3 * 4.3;
            if (enters && g.domeStopped.add(dasher.getUUID())) {
                double dmg = 70 + (g.domeRank - 1) * 26 + ap(golem) * 0.45;
                ArenaServer.damage(golem, dasher, dmg, "magic", false, "poppy");
                ArenaStatuses.apply(golem, dasher, "grounded", 0.40, 24, 1, "", 1, false, now);
                EngineV2VisualEvents.area(golem, "golem_dash_stop", dasher.position(), 1.8, 12);
                CombatSounds.skillById(golem, "poppy", "impact", dasher.position());
                return true;
            }
        }
        return false;
    }

    static boolean interceptProjectile(LivingEntity attacker, LivingEntity target, Vec3 incomingOrigin) {
        if (attacker == null || incomingOrigin == null) return false;
        long now = ArenaServer.now(target);
        // 1. Giant W Obsidian Door destroys frontal projectiles
        for (var entry : GIANTS.entrySet()) {
            GiantState g = entry.getValue();
            if (g.doorUntil <= now || g.doorDir == null) continue;
            var giant = target.level().getServer().getPlayerList().getPlayer(entry.getKey());
            if (giant == null || !available(giant) || !ArenaServer.hostilePair(giant, attacker)) continue;
            if (giant == target || (target instanceof ServerPlayer a && alliedHero(giant, a)
                    && distSqr(giant, giant.position(), target.position()) <= 3.5 * 3.5)) {
                Vec3 fromGiant = incomingOrigin.subtract(giant.position()).multiply(1, 0, 1);
                if (fromGiant.lengthSqr() > 0.01 && fromGiant.normalize().dot(g.doorDir) > 0.20) {
                    EngineV2VisualEvents.area(giant, "giant_block", giant.position().add(g.doorDir.scale(1.4)), 1.5, 8);
                    CombatSounds.skillById(giant, "w", "impact", giant.position());
                    return true;
                }
            }
        }
        // 2. Breeze W Windwall destroys frontal projectiles and stores power (+25% each, cap 3)
        for (var entry : BREEZES.entrySet()) {
            BreezeState b = entry.getValue();
            if (b.wallUntil <= now || b.wallPos == null || b.wallDir == null) continue;
            var breeze = target.level().getServer().getPlayerList().getPlayer(entry.getKey());
            if (breeze == null || !available(breeze) || !ArenaServer.hostilePair(breeze, attacker)) continue;
            if (EngineV2SpatialAnchors.pointSegmentDistSqr(b.wallPos, incomingOrigin, target.position()) <= 2.2 * 2.2) {
                b.absorbedCount = Math.min(3, b.absorbedCount + 1);
                EngineV2VisualEvents.area(breeze, "breeze_absorb", b.wallPos, 1.4, 8);
                CombatSounds.skillById(breeze, "w", "impact", b.wallPos);
                return true;
            }
        }
        return false;
    }

    static double projectileSpeedMultiplier(ServerPlayer shooter, Vec3 pos) {
        double mult = 1.0;
        long now = ArenaServer.now(shooter);
        for (var entry : BULLET_FIELDS.entrySet()) {
            BulletTimeField f = entry.getValue();
            if (f.until <= now) continue;
            var elder = shooter.level().getServer().getPlayerList().getPlayer(entry.getKey());
            if (elder != null && ArenaServer.hostilePair(elder, shooter)
                    && distSqr(shooter, pos, f.pos) <= f.radius * f.radius) {
                mult *= 0.35; // 65% slower enemy projectiles!
            }
        }
        for (var entry : BREEZES.entrySet()) {
            BreezeState b = entry.getValue();
            if (b.corridorUntil <= now || b.corridorStart == null) continue;
            var breeze = shooter.level().getServer().getPlayerList().getPlayer(entry.getKey());
            if (breeze != null && alliedHero(breeze, shooter)
                    && EngineV2SpatialAnchors.pointSegmentDistSqr(pos, b.corridorStart, b.corridorEnd) <= 2.2 * 2.2) {
                mult *= 1.40; // +40% speed boost for ally projectiles passing through Gale Corridor!
            }
        }
        return mult;
    }

    static double modifyIncomingDamage(LivingEntity source, LivingEntity target, double amount,
                                       String kind, boolean projectile, boolean periodic, String skill) {
        long now = ArenaServer.now(target);
        // 1. Spider Jockey Split Mount HP absorbs incoming damage BEFORE rider HP!
        if (target instanceof ServerPlayer defender && "spider_jockey".equals(ArenaServer.heroId(defender))
                && !ArenaStatuses.has(defender, "break_passive")) {
            JockeyState j = jockey(defender);
            if (!j.dismounted && j.mountHp > 0) {
                if (amount < j.mountHp) {
                    j.mountHp -= amount;
                    return 0;
                }
                // Excess damage on dismount is clamped cleanly (Kled rule: dismount absorbs the overkill blow!)
                j.mountHp = 0;
                j.dismounted = true;
                j.courage = 0;
                j.remountReadyAt = now + sec(28.0);
                ArenaStatuses.apply(defender, defender, STATUS_JOCKEY_DISMOUNT, 1, 600, 1, "", 1, true, now);
                EngineV2VisualEvents.area(defender, "jockey_dismount", defender.position(), 2.0, 16);
                CombatSounds.heroAt(defender, "passive_proc", defender.position());
                return 0;
            }
        }
        // 2. Giant W Obsidian Door frontal negation / reduction + Passive 12% AoE shadow shield for allies behind
        if (target instanceof ServerPlayer defender && "giant".equals(ArenaServer.heroId(defender))) {
            GiantState g = GIANTS.get(defender.getUUID());
            if (g != null && g.doorUntil > now && g.doorDir != null && source != null && !periodic) {
                Vec3 fromGiant = source.position().subtract(defender.position()).multiply(1, 0, 1);
                if (fromGiant.lengthSqr() > 0.01 && fromGiant.normalize().dot(g.doorDir) > 0.20) {
                    if (!g.doorFirstBlocked) { g.doorFirstBlocked = true; return 0; }
                    double red = 0.36 + (g.doorRank - 1) * 0.04;
                    amount *= (1.0 - red);
                }
            }
        }
        // Giant passive ally shadow AoE reduction
        if (target instanceof ServerPlayer ally && !projectile && !periodic && source != null) {
            for (ServerPlayer giant : ally.level().players()) {
                if (giant != ally && "giant".equals(ArenaServer.heroId(giant)) && alliedHero(giant, ally)
                        && distSqr(giant, giant.position(), ally.position()) <= 4.0 * 4.0) {
                    amount *= 0.88;
                    break;
                }
            }
        }
        return amount;
    }

    static boolean interceptFatalDamage(DamageSource cause, LivingEntity target, double amount, boolean bypassAbsorption) {
        if (!(target instanceof ServerPlayer victim) || !V19SignatureMechanics.lethal(amount, victim.getHealth(),
                victim.getAbsorptionAmount(), bypassAbsorption)) return false;
        long now = ArenaServer.now(victim);
        // 1. Zoglin Undying Rage: HP cannot drop below 1!
        ZoglinState z = ZOGLINS.get(victim.getUUID());
        if (z != null && z.undyingUntil > now) {
            victim.setHealth(1.0f);
            return true;
        }
        // 2. Zombie Villager W Bailout: enters 3.25s decaying burn HP
        if (!BAILOUT_BURNS.containsKey(victim.getUUID())) {
            for (var entry : VILLAGERS.entrySet()) {
                if (entry.getValue().bailoutAllies.getOrDefault(victim.getUUID(), 0L) > now) {
                    var caster = victim.level().getServer().getPlayerList().getPlayer(entry.getKey());
                    if (caster != null) {
                        entry.getValue().bailoutAllies.remove(victim.getUUID());
                        victim.setHealth(victim.getMaxHealth());
                        double drainPerStep = victim.getMaxHealth() / 13.0; // 3.25s / 0.25s = 13 steps
                        BAILOUT_BURNS.put(victim.getUUID(), new BailoutBurn(caster, now + sec(3.25), now + sec(0.25), drainPerStep));
                        ArenaStatuses.apply(caster, victim, STATUS_BAILOUT_BURN, 1, 65, 1, "", 1, false, now);
                        EngineV2VisualEvents.on(caster, victim, "villager_bailout_burn", victim.position(), Vec3.ZERO, 65);
                        CombatSounds.skillById(caster, "w", "impact", victim.position());
                        return true;
                    }
                }
            }
        }
        // 3. Mutant Zombie passive 4s post-death berserk
        if ("mutant_zombie".equals(ArenaServer.heroId(victim)) && !MUTANT_REVENGE.containsKey(victim.getUUID())
                && !ArenaStatuses.has(victim, "break_passive")) {
            MUTANT_REVENGE.put(victim.getUUID(), now + sec(4.0));
            victim.setHealth(victim.getMaxHealth());
            ArenaStatuses.apply(victim, victim, STATUS_MUTANT_REVENGE, 1, 80, 1, "", 1, true, now);
            ArenaStatuses.apply(victim, victim, "haste", 0.55, 80, 1, "", 1, true, now);
            EngineV2VisualEvents.on(victim, victim, "mutant_revenge", victim.position(), Vec3.ZERO, 80);
            return true;
        }
        return false;
    }

    static double modifyHeal(LivingEntity target, double rawAfterRecovery) {
        if (target instanceof ServerPlayer p && "zoglin".equals(ArenaServer.heroId(p))
                && !ArenaStatuses.has(p, "break_passive")) {
            double missingRatio = Math.clamp(1.0 - p.getHealth() / Math.max(1.0, p.getMaxHealth()), 0, 1);
            return rawAfterRecovery * (1.0 + 0.45 * missingRatio);
        }
        return rawAfterRecovery;
    }

    static void onDamageDealt(ServerPlayer source, LivingEntity target, double dealt, double hpLoss,
                              String kind, boolean basic, boolean critical, String skill) {
        String hero = ArenaServer.heroId(source);
        long now = ArenaServer.now(source);
        // Spider Jockey Courage + Perch bonus shots + Hunt crits
        if ("spider_jockey".equals(hero) && basic) {
            JockeyState j = jockey(source);
            if (j.dismounted) addJockeyCourage(source, j, target instanceof ServerPlayer ? 15 : 5, now);
            if (j.perchUntil > now && j.perchShots > 0) {
                j.perchShots--;
                ArenaServer.damage(source, target, 24 + (j.perchRank - 1) * 12 + bonusAd(source) * 0.25, "physical", false, "shove");
                ArenaStatuses.apply(source, target, "armor_break", 14, 60, 1, "", 1, false, now);
            }
            if (j.huntUntil > now && critical) {
                ArenaServer.damage(source, target, 28 + 4.0 * lv(source), "physical", false, "palisade");
            }
        }
        // Breeze passive Wind Blade on basic attack
        if ("breeze".equals(hero) && basic) {
            BreezeState b = BREEZES.get(source.getUUID());
            if (b != null && b.windBladeUntil > now) {
                b.windBladeUntil = 0;
                ArenaServer.damage(source, target, 22 + 5.0 * lv(source) + ap(source) * 0.28, "magic", false, "passive");
                ArenaServer.resource(source, 8);
            }
        }
        // Elder Guardian Mining Fatigue on skill hit or when basic-attacked
        if ("elder_guardian".equals(hero) && !basic) {
            ArenaStatuses.apply(source, target, STATUS_ELDER_FATIGUE, 0.28, 50, 1, "", 1, true, now);
        }
        if (target instanceof ServerPlayer defender && "elder_guardian".equals(ArenaServer.heroId(defender)) && basic) {
            ArenaStatuses.apply(defender, source, STATUS_ELDER_FATIGUE, 0.28, 50, 1, "", 1, true, now);
        }
        // Killer Rabbit Artery Vital on basic attack
        if ("killer_rabbit".equals(hero) && basic) checkAndProcVital(source, target, now);
        // Vindicator 5-stack Bleed -> Blood Fury
        if ("vindicator".equals(hero) && !ArenaStatuses.has(source, "break_passive")) {
            VindicatorState v = vindicator(source);
            int add = v.furyUntil > now ? 5 : 1;
            ArenaStatuses.apply(source, target, STATUS_VIND_BLEED, 10 + lv(source) * 1.5, 100, add, "", 1, true, now);
            if (target instanceof ServerPlayer && ArenaStatuses.stacksFrom(source, target, STATUS_VIND_BLEED) >= 5
                    && v.furyUntil <= now) {
                v.furyUntil = now + sec(5.0);
                ArenaStatuses.apply(source, source, STATUS_VIND_FURY, 1, 100, 1, "", 1, true, now);
            }
        }
        // Zombie Nautilus Passive basic attack 0.75s root (6s per-target ICD)
        if ("zombie_nautilus".equals(hero) && basic && !ArenaStatuses.has(source, "break_passive")) {
            NautilusState n = nautilus(source);
            if (n.rootIcd.getOrDefault(target.getUUID(), 0L) <= now) {
                n.rootIcd.put(target.getUUID(), now + sec(6.0));
                ArenaServer.damage(source, target, 14 + 4.0 * lv(source), "physical", false, "passive");
                ArenaStatuses.apply(source, target, "root", 1, 15, 1, "", 1, true, now);
            }
        }
        // Piglin Brute R Ragnarok extension on basic attack vs hero
        if ("piglin_brute".equals(hero) && basic && target instanceof ServerPlayer) {
            BruteState b = BRUTES.get(source.getUUID());
            if (b != null && b.ragnarokUntil > now) {
                b.ragnarokUntil = Math.min(b.ragnarokCapUntil, b.ragnarokUntil + sec(0.6));
                int remLegacy = Math.max(2, (int) EngineClock.engineTicksToLegacy(b.ragnarokUntil - now));
                ArenaStatuses.apply(source, source, "cc_immune", 1, remLegacy, 1, "", 1, false, now);
            }
        }
        // Skeleton Horse Rider W ring heals Rider for 22% of ALL damage enemies take inside!
        if (!RIDERS.isEmpty()) {
            for (var entry : RIDERS.entrySet()) {
                RiderState r = entry.getValue();
                if (r.ringUntil <= now) continue;
                var rider = target.level().getServer().getPlayerList().getPlayer(entry.getKey());
                if (rider != null && available(rider) && ArenaServer.hostilePair(rider, target)
                        && distSqr(rider, rider.position(), target.position()) <= 4.0 * 4.0) {
                    ArenaServer.heal(rider, rider, dealt * (target instanceof ServerPlayer ? 0.22 : 0.08));
                }
            }
        }
        // Mutant Zombie post-death berserk 7% max HP on-hit
        if ("mutant_zombie".equals(hero) && basic && MUTANT_REVENGE.getOrDefault(source.getUUID(), 0L) > now) {
            ArenaServer.damage(source, target, Math.min(180.0, target.getMaxHealth() * 0.07), "physical", false, "frenzy");
        }
    }

    static void onEntityDeath(LivingEntity dead, DamageSource source) {
        if (!(dead instanceof ServerPlayer) || !(source.getEntity() instanceof ServerPlayer killer)) return;
        long now = ArenaServer.now(killer);
        // Zombie Villager Bailout Burn takedown revives ally at 28% HP!
        BailoutBurn burn = BAILOUT_BURNS.remove(killer.getUUID());
        if (burn != null && killer.isAlive()) {
            ArenaStatuses.remove(killer, STATUS_BAILOUT_BURN);
            killer.setHealth((float) Math.max(1.0, killer.getMaxHealth() * 0.28));
            VillagerState v = villager(burn.caster);
            v.emeralds = Math.min(10, v.emeralds + 2);
            EngineV2VisualEvents.area(burn.caster, "villager_bailout_revive", killer.position(), 2.4, 20);
            CombatSounds.skillById(burn.caster, "w", "impact", killer.position());
        }
        // Villager kill/assist emerald gain
        if ("zombie_villager".equals(ArenaServer.heroId(killer))) {
            VillagerState v = villager(killer);
            v.emeralds = Math.min(10, v.emeralds + 2);
        }
    }

    static double statBonus(ServerPlayer owner, String key) {
        String hero = ArenaServer.heroId(owner);
        long now = ArenaServer.now(owner);
        if ("spider_jockey".equals(hero)) {
            JockeyState j = JOCKEYS.get(owner.getUUID());
            if (j != null) {
                if ("attack_range".equals(key)) {
                    if (j.dismounted) return 1.2;
                    if (j.perchUntil > now && j.perchShots > 0) return 2.2;
                }
                if ("move_speed".equals(key) && j.dismounted) return -0.0115;
            }
        }
        if ("vindicator".equals(hero) && "attack_damage".equals(key)) {
            VindicatorState v = VINDICATORS.get(owner.getUUID());
            if (v != null && v.furyUntil > now) return 28.0 + (lv(owner) - 1) * 4.5;
        }
        if ("skeleton_horse_rider".equals(hero) && "attack_damage".equals(key)) {
            var attr = owner.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
            if (attr != null) {
                double bonusMs = Math.max(0, (attr.getValue() - 0.115) * 1000.0);
                double ratio = 0.18 + Math.min(1.0, (lv(owner) - 1) / 17.0) * 0.12;
                return bonusMs * ratio;
            }
        }
        if ("piglin_brute".equals(hero) && "attack_damage".equals(key)) {
            BruteState b = BRUTES.get(owner.getUUID());
            if (b != null && b.ragnarokUntil > now) return 20.0 + (b.ragnarokRank - 1) * 10.0;
        }
        if ("elder_guardian".equals(hero) || !BULLET_FIELDS.isEmpty()) {
            if ("armor".equals(key) || "magic_resist".equals(key)) {
                for (var entry : BULLET_FIELDS.entrySet()) {
                    BulletTimeField f = entry.getValue();
                    if (f.until <= now) continue;
                    var elder = owner.level().getServer().getPlayerList().getPlayer(entry.getKey());
                    if (elder != null && alliedHero(elder, owner)
                            && distSqr(owner, owner.position(), f.pos) <= f.radius * f.radius) {
                        return 15.0 + (f.rank - 1) * 3.0;
                    }
                }
            }
        }
        return 0;
    }

    static double statMultiplier(ServerPlayer owner, String key) {
        if (ArenaStatuses.has(owner, STATUS_MASTERWORK)
                && ("attack_damage".equals(key) || "ability_power".equals(key) || "armor".equals(key) || "magic_resist".equals(key))) {
            return 1.15;
        }
        return 1.0;
    }

    static boolean grantsVision(int side, MatchRoom room, Vec3 point) {
        for (var entry : HORSES.entrySet()) {
            HorseState h = entry.getValue();
            if (h.saddlePos == null) continue;
            var p = room.level().getServer().getPlayerList().getPlayer(entry.getKey());
            if (p != null && room.side(p) == side && h.saddleUntil > ArenaServer.now(p)
                    && h.saddlePos.subtract(point).horizontalDistanceSqr() <= 4.5 * 4.5) return true;
        }
        return false;
    }

    static boolean recastAvailable(ServerPlayer owner, String skillId, long now) {
        return switch (ArenaServer.heroId(owner)) {
            case "giant" -> {
                GiantState g = GIANTS.get(owner.getUUID());
                yield !"q".equals(skillId) || (g != null && g.ridgeUntil > now);
            }
            case "breeze" -> {
                BreezeState b = BREEZES.get(owner.getUUID());
                yield !"w".equals(skillId) || (b != null && b.wallUntil > now);
            }
            case "zoglin" -> {
                ZoglinState z = ZOGLINS.get(owner.getUUID());
                yield !"w".equals(skillId) || (z != null && z.frenzyUntil > now);
            }
            case "hoglin" -> !"r".equals(skillId) || HOGLIN_R_RECAST.getOrDefault(owner.getUUID(), 0L) > now;
            case "camel_husk" -> !"r".equals(skillId) || CAMEL_R_WINDOW.getOrDefault(owner.getUUID(), 0L) > now;
            default -> true;
        };
    }

    static void writeHud(JsonArray resources, ServerPlayer player, ArenaCombat actor, long now) {
        switch (actor.heroId) {
            case "spider_jockey" -> {
                JockeyState j = jockey(player);
                if (!j.dismounted) {
                    var row = hudItem("jockey_mount_hp", "坐骑蜘蛛生命", "bar", j.mountHp, j.maxMountHp,
                            j.mountHp > j.maxMountHp * 0.25, "#74D66D", "EngineV2.jockey",
                            "承受伤害优先由坐骑吸收，骑乘期间可移动普攻。",
                            "当前坐骑生命：" + Math.round(j.mountHp) + "/" + Math.round(j.maxMountHp) + "。");
                    row.addProperty("primary", true);
                    resources.add(row);
                } else {
                    var row = hudItem("jockey_courage", "重聚勇气", "bar", j.courage, 100,
                            j.courage >= 100, "#FFAD4E", "EngineV2.jockey",
                            "普攻英雄+15、小兵+5、E退网+25，满100召唤蜘蛛重新骑乘。",
                            "当前勇气：" + Math.round(j.courage) + "/100。");
                    row.addProperty("primary", true);
                    resources.add(row);
                }
            }
            case "zombie_villager" -> {
                int em = villager(player).emeralds;
                resources.add(hudItem("villager_emeralds", "灾厄绿宝石", "segments", Math.min(em, 5), 5,
                        em >= 2, "#39D67A", "EngineV2.villager", "当前持有" + em + "枚绿宝石。",
                        "12级起消耗5枚为W目标附加+15%全属性大师附魔。"));
            }
            case "vindicator" -> {
                VindicatorState v = vindicator(player);
                boolean fury = v.furyUntil > now;
                resources.add(hudItem("vindicator_fury", fury ? "灾厄血怒（激活）" : "灾厄血怒", "bar",
                        fury ? 1 : 0, 1, fury, "#E84848", "EngineV2.vindicator",
                        fury ? "高额攻击力加成，攻击直接叠满5层流血。" : "叠满5层流血或R处决触发血怒。",
                        "R断头誓约每层流血提升20%真实伤害。"));
            }
        }
    }

    static void clearPlayer(ServerPlayer owner) {
        UUID id = owner.getUUID();
        JOCKEYS.remove(id);
        GIANTS.remove(id);
        BREEZES.remove(id);
        BULLET_FIELDS.remove(id);
        GOLEMS.remove(id);
        VILLAGERS.remove(id);
        BAILOUT_BURNS.remove(id);
        HORSES.remove(id);
        MUTANT_REVENGE.remove(id);
        ZOGLINS.remove(id);
        RABBIT_VITALS.remove(id);
        VINDICATORS.remove(id);
        RIDERS.remove(id);
        NAUTILUSES.remove(id);
        BRUTES.remove(id);
        SLIME_BILLIARD.remove(id);
        HOGLIN_R_RECAST.remove(id);
        CAMEL_R_WINDOW.remove(id);
    }

    static void reset() {
        JOCKEYS.clear();
        GIANTS.clear();
        BREEZES.clear();
        BULLET_FIELDS.clear();
        GOLEMS.clear();
        VILLAGERS.clear();
        BAILOUT_BURNS.clear();
        HORSES.clear();
        MUTANT_REVENGE.clear();
        ZOGLINS.clear();
        RABBIT_VITALS.clear();
        VINDICATORS.clear();
        RIDERS.clear();
        NAUTILUSES.clear();
        BRUTES.clear();
        SLIME_BILLIARD.clear();
        HOGLIN_R_RECAST.clear();
        CAMEL_R_WINDOW.clear();
    }
}
