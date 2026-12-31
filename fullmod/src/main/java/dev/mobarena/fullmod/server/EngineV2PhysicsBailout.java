package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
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
    private static final double DOOR_RADIUS = 3.5;
    private static final double DOME_RADIUS = 4.3;
    private static final double HOOF_RADIUS = 1.9;
    private static final double WINDWALL_RADIUS = 2.2;
    // ---- Spider Jockey ----
    private static final class JockeyState {
        double mountHp;
        double maxMountHp;
        boolean dismounted;
        double courage;
        long remountReadyAt;
        long lastMountHurtAt;
        long swingUntil;
        Vec3 swingAnchor;
        boolean swingGroundStake;
        double swingRadius;
        double swingAngle;
        int swingSign;
        int qRank = 1;
        long nextAutoArrow;
        long nextSwingVfx;
        Vec3 lastSwingPos;
        long perchUntil;
        long perchArmedAt;
        Vec3 perchOrigin;
        int perchShots;
        int perchRank = 1;
        long huntUntil;
        Vec3 huntStart;
        Vec3 huntEnd;
        int huntRank = 1;
        int huntShotCount;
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
        long quakeAt;
        double quakeDmg;
    }
    private static final Map<UUID, GiantState> GIANTS = new HashMap<>();

    // ---- Breeze ----
    private static final class BreezeState {
        long airborneUntil;
        long airDiveRecastUntil;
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
    }
    private record BailoutBurn(ServerPlayer caster, long until, long nextDrain, double drainPerTick) {}
    private static final Map<UUID, VillagerState> VILLAGERS = new HashMap<>();
    private static final Map<UUID, BailoutBurn> BAILOUT_BURNS = new HashMap<>();

    // ---- Zombie Horse ----
    private record HoofNode(Vec3 pos, Vec3 dir, long until) {}
    private static final class HorseState {
        Vec3 saddlePos;
        long saddleUntil;
        double saddleShield;
        long highwayUntil;
        Vec3 highwayStart;
        Vec3 highwayEnd;
        Vec3 lastTrailPos;
        final List<HoofNode> hoofs = new ArrayList<>();
    }
    private static final Map<UUID, HorseState> HORSES = new HashMap<>();

    // ---- Mutant Zombie ----
    private static final Map<UUID, Long> MUTANT_REVENGE = new HashMap<>();

    // ---- Zoglin ----
    private static final class ZoglinState {
        long frenzyUntil;
        int frenzyRank;
        UUID frenzyTarget;
        long undyingUntil;
    }
    private static final Map<UUID, ZoglinState> ZOGLINS = new HashMap<>();

    // ---- Killer Rabbit ----
    private static final class VitalMark {
        int quadrant; // 0=+X, 1=-X, 2=+Z, 3=-Z
        long respawnAt;
    }
    private static final Map<UUID, Map<UUID, VitalMark>> RABBIT_VITALS = new HashMap<>();

    // ---- Skeleton Horse Rider ----
    private static final class RiderState {
        long ringUntil;
        long nextRingTick;
        double ringDmg;
        long chargeStart;
        long chargeUntil;
        int chargeRank;
    }
    private static final Map<UUID, RiderState> RIDERS = new HashMap<>();

    // ---- Zombie Nautilus ----
    private record PendingRiptide(Vec3 origin, int wave, double dmg, long fireAt, RepeatHits hits) {}
    private static final class NautilusState {
        final Map<UUID, Long> rootIcd = new HashMap<>();
        long rollUntil;
        double rollDmg;
        LivingEntity depthTarget;
        Vec3 depthPos;
        double depthDmg;
        long depthUntil;
        long nextDepthTrailAt;
        final Set<UUID> depthHit = new HashSet<>();
        final List<PendingRiptide> riptides = new ArrayList<>();
    }
    private static final Map<UUID, NautilusState> NAUTILUSES = new HashMap<>();

    // ---- Mutant Zombie R (Delayed Impact Rush) ----
    private static final class MutantRushState {
        Vec3 dest;
        double dmg;
        long endAt;
        String skillId;
    }
    private static final Map<UUID, MutantRushState> MUTANT_RUSHES = new HashMap<>();

    // ---- Wither Skeleton (Fiora W Riposte) ----
    static final class WitherParryState {
        long fireAt;
        Vec3 dir;
        double dmg;
        boolean blockedCc;
        String skillId;

        boolean guarding(long now) { return now < fireAt; }
        void rejectControl(long now) {
            if (guarding(now)) blockedCc = true;
        }
    }
    private static final Map<UUID, WitherParryState> WITHER_PARRIES = new HashMap<>();

    // ---- Magma Cube (R 3-Bounce Caldera) ----
    private static final class MagmaBounceState {
        int bouncesLeft;
        long nextBounceAt;
        double dmg;
        String skillId;
        final Set<UUID> knockedUp = new HashSet<>();
    }
    private static final Map<UUID, MagmaBounceState> MAGMA_BOUNCES = new HashMap<>();

    // ---- Piglin Brute ----
    private static final class BruteState {
        long ragnarokUntil;
        long ragnarokCapUntil;
        int ragnarokRank;
    }
    private static final Map<UUID, BruteState> BRUTES = new HashMap<>();

    // ---- Slime / Hoglin / Camel Husk ----
    record SlimePalm(long until, double damage) {
        static SlimePalm consume(Map<UUID, SlimePalm> charges, UUID owner, long now) {
            SlimePalm charge = charges.remove(owner);
            return charge != null && charge.until > now ? charge : null;
        }
    }
    private static final Map<UUID, SlimePalm> SLIME_BILLIARD = new HashMap<>();
    private static final Map<UUID, Long> HOGLIN_R_RECAST = new HashMap<>();
    private static final Map<UUID, Long> CAMEL_R_WINDOW = new HashMap<>();

    private EngineV2PhysicsBailout() {}

    /** Only a settled arrow or wave spends that victim's full-damage first hit. */
    static final class RepeatHits {
        private final Set<UUID> landed = new HashSet<>();

        boolean hit(UUID victim, double damage, double repeatScale, java.util.function.DoublePredicate resolve) {
            if (!resolve.test(landed.contains(victim) ? damage * repeatScale : damage)) return false;
            landed.add(victim);
            return true;
        }

        boolean any() { return !landed.isEmpty(); }
    }

    private static boolean liveEnemy(ServerPlayer source, LivingEntity target) {
        return ArenaFields.recipient(source, target, "enemy") && sameLayer(source, target);
    }

    static boolean huntBite(boolean critical, int shot, double distanceSqr) {
        return (critical || shot % 2 == 0) && distanceSqr <= 6.5 * 6.5;
    }

    static boolean startsAirDive(long airborneUntil, long recastUntil, long now) {
        // Launching another wind charge during the recast cannot arm a third dash.
        return recastUntil <= now && airborneUntil > now;
    }

    static boolean crimsonBleed(boolean basic, String skill) {
        return basic || "q".equals(skill) || "w".equals(skill) || "e".equals(skill) || "r".equals(skill);
    }

    static double throatRipHeal(boolean basic, String skill, boolean frenzy, double dealt) {
        return !basic && !frenzy && "w".equals(skill) ? dealt * 0.55 : 0;
    }

    static boolean canCast(ServerPlayer owner, String id, JsonObject skill, LivingEntity target, Vec3 center, long now) {
        if (!"iron_golem".equals(ArenaServer.heroId(owner))) return true;
        for (var elem : skill.getAsJsonArray("effects")) {
            if (elem.isJsonObject() && "golem_hero_drop".equals(str(elem.getAsJsonObject(), "type", ""))) {
                boolean hasAlly = !alliesInRadius(owner, owner.position(), 22.0, false).isEmpty();
                if (!hasAlly) {
                    owner.displayClientMessage(net.minecraft.network.chat.Component.literal("守护天降：22 格内需要一名友方英雄目标"), true);
                    return false;
                }
            }
        }
        return true;
    }

    static boolean executeEffect(ArenaSkills skills, ServerPlayer owner, ArenaSummons summons, String id,
                                 JsonObject e, LivingEntity target, double amount, int rank,
                                 Vec3 center, boolean passive, long now, Vec3 origin) {
        String type = str(e, "type", "");
        return switch (type) {
            case "jockey_web_swing" -> castJockeyQ(owner, id, rank, center, now);
            case "jockey_wall_perch" -> castJockeyW(owner, id, rank, center, now);
            case "jockey_pounce_net" -> castJockeyE(owner, id, rank, center, now);
            case "jockey_hunt_field" -> castJockeyR(owner, id, rank, center, now);
            case "giant_rock_ridge" -> castGiantQ(owner, id, rank, center, now);
            case "giant_rock_door" -> castGiantW(owner, id, rank, center, now);
            case "giant_titan_clap" -> castGiantE(owner, id, rank, center, now);
            case "giant_mountain_quake" -> castGiantR(owner, id, rank, now);
            case "breeze_rocket_charge" -> castBreezeQ(owner, id, rank, center, now);
            case "breeze_wind_wall" -> castBreezeW(owner, id, rank, center, now);
            case "breeze_air_dive" -> castBreezeE(owner, skills, id, rank, center, now);
            case "breeze_gale_corridor" -> castBreezeR(owner, id, rank, center, now);
            case "elder_bullet_time" -> castElderE(owner, id, rank, center, now);
            case "golem_anti_dash_dome" -> castGolemW(owner, id, rank, now);
            case "golem_shoulder_charge" -> castGolemE(owner, id, rank, center, now);
            case "golem_hero_drop" -> castGolemR(owner, id, rank, center, now);
            case "villager_golden_apple" -> castVillagerW(owner, id, rank, center, now);
            case "villager_tether_chain" -> castVillagerE(owner, id, rank, target, center, now);
            case "villager_warning_bell" -> castVillagerR(owner, id, rank, now);
            case "horse_soul_hook" -> castHorseQ(owner, id, rank, center, now);
            case "horse_phantom_saddle" -> castHorseW(owner, id, rank, center, now);
            case "horse_bridle_charge" -> castHorseE(owner, id, rank, center, now);
            case "horse_cavalry_highway" -> castHorseR(owner, id, rank, center, now);
            case "mutant_live_throw" -> castMutantW(owner, id, rank, target, center, now);
            case "mutant_unstoppable_rush" -> castMutantR(owner, id, rank, center, now);
            case "zoglin_bone_pounce" -> castZoglinQ(owner, id, rank, center, now);
            case "zoglin_blood_frenzy" -> castZoglinW(owner, id, rank, center, now);
            case "zoglin_clear_roar" -> castZoglinE(owner, id, rank, center, now);
            case "zoglin_undying_rage" -> castZoglinR(owner, id, rank, center, now);
            case "rabbit_vital_leap" -> castRabbitQ(owner, skills, id, rank, center, now);
            case "rabbit_vital_spin" -> castRabbitE(owner, id, rank, center, now);
            case "vindicator_apprehend" -> castVindicatorE(owner, id, rank, center, now);
            case "vindicator_guillotine" -> castVindicatorR(owner, skills, id, rank, e, target, center);
            case "rider_whirl_halberd" -> castRiderQ(owner, skills, id, rank, now);
            case "rider_lightning_ring" -> castRiderW(owner, id, rank, now);
            case "rider_devastating_charge" -> castRiderE(owner, id, rank, now);
            case "nautilus_anchor_hook" -> castNautilusQ(owner, skills, id, rank, center, now);
            case "nautilus_shell_roll" -> castNautilusW(owner, id, rank, center, now);
            case "nautilus_riptide_rings" -> castNautilusE(owner, id, rank, now);
            case "nautilus_depth_charge" -> castNautilusR(owner, id, rank, target, center, now);
            case "brute_shield_shatter" -> castBruteQ(owner, id, rank, center, now);
            case "brute_ragnarok" -> castBruteR(owner, id, rank, now);
            case "wither_fiora_parry" -> castWitherParry(owner, id, rank, center, now);
            case "magma_slingshot" -> castMagmaW(owner, id, rank, center, now);
            case "magma_caldera_bounce" -> castMagmaR(owner, id, rank, now);
            case "slime_billiard_slam" -> castSlimeQ(owner, rank, now);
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

    static double jockeyBonusRange(ServerPlayer owner, long now) {
        if (!"spider_jockey".equals(ArenaServer.heroId(owner))) return 0.0;
        JockeyState j = JOCKEYS.get(owner.getUUID());
        if (j == null) return 0.0;
        if (j.dismounted) return 1.2;
        if (j.perchUntil > now && j.perchShots > 0) return 2.2;
        return 0.0;
    }

    static boolean mobileBasicWindup(ServerPlayer owner) {
        if (!"spider_jockey".equals(ArenaServer.heroId(owner))) return false;
        if (ArenaStatuses.has(owner, "break_passive")) return false;
        return !jockey(owner).dismounted;
    }

    private static boolean castJockeyQ(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        JockeyState j = jockey(owner);
        Vec3 dir = aimDir(owner, center);
        double arrowDmg = 26 + (rank - 1) * 9 + ad(owner) * 0.32;
        if (j.dismounted) {
            // Dismounted Q (散射骨矢): Fires a crisp 3-arrow bone-silk fan volley (7.8m, ±13°), dealing physical damage & building +15 Courage on hit!
            Vec3 eye = owner.getEyePosition().add(0, -0.15, 0);
            Vec3 right = new Vec3(-dir.z, 0, dir.x);
            RepeatHits hitTargets = new RepeatHits();
            for (int k = -1; k <= 1; k++) {
                double ang = Math.toRadians(k * 13.0);
                Vec3 ray = dir.scale(Math.cos(ang)).add(right.scale(Math.sin(ang))).normalize();
                Vec3 tip = eye.add(ray.scale(7.8));
                var wall = ArenaFields.clip(owner, eye, tip);
                if (wall.getType() != HitResult.Type.MISS) tip = wall.getLocation();
                List<LivingEntity> onRay = enemiesOnLine(owner, eye, tip, 0.72);
                if (!onRay.isEmpty()) {
                    LivingEntity first = onRay.get(0);
                    tip = first.getBoundingBox().getCenter();
                    hitTargets.hit(first.getUUID(), arrowDmg, 0.35,
                            damage -> ArenaServer.damage(owner, first, damage, "physical_projectile", false, id));
                }
                EngineV2VisualEvents.beam(owner, "jockey_arrow", eye, tip, 5);
            }
            if (hitTargets.any()) addJockeyCourage(owner, j, 15, now);
            return true;
        }
        // Recasting Q during an active swing detaches cleanly!
        if (j.swingUntil > now) {
            j.swingUntil = 0;
            if (j.swingGroundStake && j.swingAnchor != null) {
                EngineV2VisualEvents.end(owner, "jockey_anchor_stake", j.swingAnchor);
            }
            return true;
        }
        var wall = ArenaFields.clip(owner, owner.getEyePosition(), owner.getEyePosition().add(dir.scale(8.5)));
        boolean hitWall = wall.getType() != HitResult.Type.MISS;
        Vec3 rawAnchor;
        if (hitWall) {
            rawAnchor = wall.getLocation();
        } else if (center != null && Double.isFinite(center.x)) {
            Vec3 toCursor = center.subtract(owner.position()).multiply(1, 0, 1);
            double d = Math.clamp(toCursor.length(), 2.8, 6.6);
            Vec3 cDir = toCursor.lengthSqr() > 1e-4 ? toCursor.normalize() : dir;
            rawAnchor = findFloorSpot(owner, owner.position().add(cDir.scale(d)), owner.position().add(cDir.scale(4.8)));
        } else {
            rawAnchor = findFloorSpot(owner, owner.position().add(dir.scale(5.2)), owner.position().add(dir.scale(5.2)));
        }
        j.swingAnchor = new Vec3(rawAnchor.x, hitWall ? owner.getY() : rawAnchor.y, rawAnchor.z);
        j.swingGroundStake = !hitWall;
        j.swingRadius = Math.clamp(owner.position().subtract(j.swingAnchor).horizontalDistance(), 2.6, 6.8);
        j.swingAngle = Math.atan2(owner.getZ() - j.swingAnchor.z, owner.getX() - j.swingAnchor.x);
        // Choose swing orbit direction naturally from the rider's current lateral strafe/aim offset!
        Vec3 radVec = owner.position().subtract(j.swingAnchor).multiply(1, 0, 1);
        Vec3 vel = owner.getDeltaMovement();
        double tangentCross = radVec.x * vel.z - radVec.z * vel.x;
        if (Math.abs(tangentCross) > 0.002) {
            j.swingSign = tangentCross >= 0 ? 1 : -1;
        } else {
            double aimCross = radVec.x * dir.z - radVec.z * dir.x;
            j.swingSign = aimCross >= 0 ? 1 : -1;
        }
        j.qRank = rank;
        j.swingUntil = now + sec(1.4);
        j.nextAutoArrow = now;
        j.nextSwingVfx = now;
        j.lastSwingPos = owner.position();
        if (j.swingGroundStake) {
            // Plant a visible 3D sculpted Bone-Silk Anchor Spire into the floor so open-field swings have a clear physical pivot!
            EngineV2VisualEvents.area(owner, "jockey_anchor_stake", j.swingAnchor, 0.85, 29);
        }
        EngineV2VisualEvents.beam(owner, "jockey_web_line", owner.getEyePosition(), j.swingAnchor.add(0, 0.95, 0), 4);
        return true;
    }

    private static boolean castJockeyW(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        JockeyState j = jockey(owner);
        Vec3 dir = aimDir(owner, center);
        Vec3 from = owner.position();
        if (j.dismounted) {
            // Dismounted W: Nimble 2.4m foot-archer tumble + 2.0s Attack Speed burst & +10 Courage on next shot!
            dash(owner, dir, 2.4, 5, 0.18f);
            j.perchOrigin = null;
            j.perchUntil = now + sec(2.0);
            j.perchShots = 1;
            j.perchRank = rank;
            ArenaStatuses.apply(owner, owner, "attack_haste", 0.30 + (rank - 1) * 0.05, 40, 1, "", 1, false, now);
            ArenaServer.sync(owner);
            return true;
        }
        if (j.perchOrigin != null && j.perchUntil > now) {
            EngineV2VisualEvents.end(owner, "jockey_perch_nest", j.perchOrigin);
            EngineV2VisualEvents.end(owner, "jockey_perch_elevated", owner.position());
        }
        // Unrestricted Anywhere-Deployable 3D Silk & Bone Watchtower Perch (随地筑起织网高台):
        // Vaults up to 3.8m to target floor spot (or braces against any nearby wall for +1 bonus sniper shot & silk barrier),
        // erecting a 1.42m-tall 3D Bone-Tripod & Gossamer Silk Watchtower granting 10m cross-wall vision & wall-ignoring sniper shots!
        Vec3 targetSpot = (center != null && Double.isFinite(center.x))
                ? clampReach(from, center, 3.8)
                : from.add(dir.scale(3.4));
        var wall = ArenaFields.clip(owner, owner.getEyePosition(), owner.getEyePosition().add(dir.scale(4.2)));
        boolean wallBraced = wall.getType() != HitResult.Type.MISS;
        Vec3 perchDest;
        if (wallBraced) {
            Vec3 beforeWall = wall.getLocation().subtract(dir.scale(0.85));
            perchDest = findFloorSpot(owner, new Vec3(beforeWall.x, from.y, beforeWall.z), from);
        } else {
            perchDest = findFloorSpot(owner, targetSpot, from);
        }
        if (perchDest.distanceToSqr(from) > 0.20) {
            ServerMotion.wallFlight(owner, perchDest, 6, 0.65f);
        }
        j.perchOrigin = perchDest;
        j.perchArmedAt = now + toEngine(8);
        j.perchUntil = now + sec(4.5);
        j.perchShots = wallBraced ? 4 : 3;
        j.perchRank = rank;
        if (wallBraced) {
            ArenaStatuses.shield(owner, owner, 45 + (rank - 1) * 18, 90, "timed", 0, 1, now,
                    id, "", "universal", "replace", false, false);
        }
        ArenaStatuses.apply(owner, owner, "attack_haste", 0.30 + (rank - 1) * 0.05, 90, 1,
                "jockey_perch_haste", 1, false, now);
        ArenaServer.sync(owner);
        EngineV2VisualEvents.beam(owner, "jockey_web_line", from.add(0, 0.9, 0), perchDest.add(0, 1.38, 0), 8);
        EngineV2VisualEvents.area(owner, "jockey_perch_nest", perchDest, 2.8, 90);
        EngineV2VisualEvents.on(owner, owner, "jockey_perch_elevated", perchDest, new Vec3(1.38, 0, 0), 90);
        return true;
    }

    private static boolean castJockeyE(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        JockeyState j = jockey(owner);
        Vec3 dir = aimDir(owner, center);
        double dmg = 55 + (rank - 1) * 20 + bonusAd(owner) * 0.50;
        if (j.dismounted) {
            // Dismounted E: Weighted bone-silk bola net forward + 2.4m recoil back-tumble (+25 Courage ONLY on real enemy hit!)
            Vec3 end = owner.position().add(dir.scale(4.6));
            boolean hitEnemy = false;
            for (LivingEntity enemy : enemiesOnLine(owner, owner.position(), end, 1.55)) {
                if (!ArenaServer.damage(owner, enemy, dmg * 0.85, "physical", false, id)) continue;
                hitEnemy = true;
                ArenaStatuses.apply(owner, enemy, "slow", 0.40, 30, 1, "", 1, false, now);
            }
            if (hitEnemy) addJockeyCourage(owner, j, 25, now);
            dash(owner, dir.scale(-1), 2.4, 6, 0.18f);
            EngineV2VisualEvents.beam(owner, "jockey_net", owner.position().add(0, 0.65, 0), end.add(0, 0.35, 0), 10);
            return true;
        }
        if (j.swingUntil > now) {
            j.swingUntil = 0;
            if (j.swingGroundStake && j.swingAnchor != null) EngineV2VisualEvents.end(owner, "jockey_anchor_stake", j.swingAnchor);
        }
        // Mounted E: Spider pounces 4.5m forward -> snares first enemy in a 3D bone-silk cocoon (0.8s root) -> vaults 2.2m backward into kiting range!
        Vec3 from = owner.position();
        Vec3 end = from.add(dir.scale(4.5));
        List<LivingEntity> previewHits = enemiesOnLine(owner, from, end, 1.25);
        double dashDist = previewHits.isEmpty() ? 4.5
                : Math.max(0.0, previewHits.get(0).position().subtract(from).horizontalDistance() - 1.05);
        Set<UUID> hitOnce = new HashSet<>();
        Vec3[] prev = {from};
        ServerMotion.DashStep step = (to, arrived) -> {
            long tickNow = ArenaServer.now(owner);
            if (!hitOnce.isEmpty()) { prev[0] = to; return; }
            List<LivingEntity> contacts = enemiesOnLine(owner, prev[0], to.add(dir.scale(1.15)), 1.35);
            if (!contacts.isEmpty()) {
                LivingEntity first = contacts.get(0);
                if (hitOnce.add(first.getUUID())) {
                    ArenaServer.damage(owner, first, dmg, "physical", false, id);
                    ArenaStatuses.apply(owner, first, "root", 1, 16, 1, "", 1, false, tickNow);
                    EngineV2VisualEvents.area(owner, "jockey_net", first.position(), 1.6, 14);
                    CombatSounds.skillById(owner, id, "hit", first.position());
                    // Vault 2.2m backward off the snared victim into optimal kiting range!
                    Vec3 recoilTarget = findFloorSpot(owner, to.subtract(dir.scale(2.2)), to);
                    if (recoilTarget.distanceToSqr(to) > 0.25) {
                        ServerMotion.wallFlight(owner, recoilTarget, 5, 0.44f);
                    }
                }
            }
            prev[0] = to;
        };
        if (dashDist > 0.35) {
            dash(owner, dir, dashDist, Math.max(4, (int) Math.round(dashDist * 1.45)), 0.22f, step);
        } else {
            step.moved(from, true);
        }
        EngineV2VisualEvents.beam(owner, "jockey_pounce", from.add(0, 0.55, 0), from.add(dir.scale(Math.max(1.2, dashDist))).add(0, 0.55, 0), 10);
        return true;
    }

    private static boolean castJockeyR(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        JockeyState j = jockey(owner);
        Vec3 dir = aimDir(owner, center);
        j.huntStart = owner.position();
        j.huntEnd = owner.position().add(dir.scale(12.0));
        j.huntRank = rank;
        j.huntShotCount = 0;
        j.huntUntil = now + sec(5.0);
        EngineV2VisualEvents.beam(owner, "jockey_hunt_field", j.huntStart.add(0, 0.15, 0), j.huntEnd.add(0, 0.15, 0), 100);
        // Immediate opening burst of domain speed & attack haste on deployment, then sustained while fighting inside the hunting ground!
        ArenaStatuses.apply(owner, owner, "haste", 0.30 + (rank - 1) * 0.08, 28, 1, "", 1, false, now);
        ArenaStatuses.apply(owner, owner, "attack_haste", 0.25 + (rank - 1) * 0.10, 28, 1, "", 1, false, now);
        return true;
    }

    private static void addJockeyCourage(ServerPlayer owner, JockeyState j, double delta, long now) {
        if (!j.dismounted || j.remountReadyAt > now || ArenaStatuses.has(owner, "break_passive")) return;
        j.courage = Math.min(100.0, j.courage + delta);
        if (j.courage >= 100.0) {
            j.dismounted = false;
            j.perchShots = 0;
            j.perchUntil = 0;
            j.courage = 0;
            j.maxMountHp = mountMaxHp(lv(owner));
            j.mountHp = j.maxMountHp * 0.55;
            j.lastMountHurtAt = now;
            ArenaStatuses.remove(owner, STATUS_JOCKEY_DISMOUNT);
            ArenaServer.sync(owner);
            EngineV2VisualEvents.area(owner, "jockey_remount", owner.position(), 2.3, 18);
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
        // Align physical terrain blocks & sculpted v23_giant_ridge slabs on the EXACT same cardinal line!
        var facing = owner.getDirection();
        Vec3 dir = new Vec3(facing.getStepX(), 0, facing.getStepZ());
        Vec3 perp = new Vec3(-dir.z, 0, dir.x).normalize();
        Vec3 blockOrigin = ArenaFields.terrain(owner, "cracked_stone_bricks", owner.position(), 80, now, id, new JsonObject());
        Vec3 mid = blockOrigin != null ? blockOrigin : owner.position().add(dir.scale(3.2));
        g.ridgeA = mid.add(perp.scale(-2.25));
        g.ridgeB = mid.add(perp.scale(2.25));
        g.ridgeUntil = now + sec(4.0);
        g.ridgeRank = rank;
        double dmg = 60 + (rank - 1) * 22 + bonusAd(owner) * 0.45;
        EngineV2VisualEvents.beam(owner, "giant_ridge", g.ridgeA.add(0, 0.05, 0), g.ridgeB.add(0, 0.05, 0), 80);
        for (LivingEntity enemy : enemiesOnLine(owner, g.ridgeA, g.ridgeB, 1.35)) {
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
        // Actor-attached obsidian door moves smoothly with Giant & rises from earth!
        EngineV2VisualEvents.on(owner, owner, "giant_door", owner.position(), g.doorDir.scale(DOOR_RADIUS), 64);
        return true;
    }

    private static boolean castGiantE(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        Vec3 mid = owner.position().add(dir.scale(2.0));
        double dmg = 65 + (rank - 1) * 25 + owner.getMaxHealth() * 0.04;
        double radius = 3.4;
        List<LivingEntity> caught = enemiesInRadius(owner, mid, radius);
        EngineV2VisualEvents.area(owner, "giant_clap", mid, radius, 12);
        for (LivingEntity enemy : caught) {
            ArenaServer.damage(owner, enemy, dmg, "physical", false, id);
            ServerMotion.grab(owner, enemy, mid, 6);
            if (caught.size() >= 2) ArenaStatuses.apply(owner, enemy, "stun", 1, 18, 1, "", 1, false, now);
        }
        return true;
    }

    private static boolean castGiantR(ServerPlayer owner, String id, int rank, long now) {
        GiantState g = giant(owner);
        g.quakeDmg = 150 + (rank - 1) * 75 + owner.getMaxHealth() * 0.07;
        g.quakeAt = now + sec(0.65);
        EngineV2VisualEvents.area(owner, "giant_quake_warn", owner.position(), 5.2, 13);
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
        Vec3 land = findFloorSpot(owner, at, at);
        double dmg = 75 + (rank - 1) * 27 + ap(owner) * 0.62;
        double dist = owner.position().distanceTo(land);
        int flightTicks = dist <= 2.2 ? 1 : Math.clamp((int) Math.round(dist * 0.72), 2, 7);
        EngineV2VisualEvents.beam(owner, "breeze_charge_lob", owner.getEyePosition().add(0, -0.25, 0), land.add(0, 0.25, 0), flightTicks);
        java.util.function.BiConsumer<ServerPlayer, Long> detonate = (caster, hitNow) -> {
            EngineV2VisualEvents.area(caster, "breeze_charge", land, 2.4, 14);
            for (LivingEntity enemy : enemiesInRadius(caster, land, 2.4)) {
                ArenaServer.damage(caster, enemy, dmg, "magic", false, id);
                ArenaStatuses.apply(caster, enemy, "airborne", 0.30, 7, 1, "", 1, false, hitNow);
            }
            // Self/ally zero-damage rocket jump over walls (with reliable fallback vertical hop + generous 1.35s E air-dive window!)
            for (ServerPlayer ally : alliesInRadius(caster, land, 2.8, true)) {
                Vec3 away = ally.position().subtract(land).multiply(1, 0, 1);
                Vec3 launchDir = away.lengthSqr() < 0.04 ? aimDir(ally, null) : away.normalize();
                boolean launched = false;
                for (double reach = 5.2; reach >= 1.2 && !launched; reach -= 1.3) {
                    Vec3 dest = findFloorSpot(ally, ally.position().add(launchDir.scale(reach)), ally.position());
                    launched = ServerMotion.wallFlight(ally, dest, 10, 1.8f);
                }
                if (!launched) {
                    launched = ServerMotion.wallFlight(ally, ally.position(), 9, 1.55f);
                }
                if (launched && ally == caster) {
                    b.airborneUntil = hitNow + sec(1.35);
                    if (b.windBladeUntil <= hitNow) ArenaSkills.confirmedPassive(caster, caster, hitNow, false);
                    b.windBladeUntil = hitNow + sec(4.0);
                }
            }
        };
        if (flightTicks <= 1) {
            detonate.accept(owner, now);
        } else {
            EngineV2Projectile.schedule(owner, now + toEngine(flightTicks), detonate::accept);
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
        EngineV2VisualEvents.areaDir(owner, "breeze_windwall", b.wallPos, dir.scale(3.6), 45);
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
        EngineV2VisualEvents.end(owner, "breeze_windwall", start);
        EngineV2VisualEvents.beam(owner, "breeze_windbeam", start.add(0, 0.8, 0), end.add(0, 0.8, 0), 12);
        for (LivingEntity enemy : enemiesOnLine(owner, start, end, 1.4)) {
            ArenaServer.damage(owner, enemy, dmg, "magic", false, id);
        }
    }

    private static boolean castBreezeE(ServerPlayer owner, ArenaSkills skills, String id, int rank, Vec3 center, long now) {
        BreezeState b = breeze(owner);
        boolean airDive = startsAirDive(b.airborneUntil, b.airDiveRecastUntil, now);
        b.airborneUntil = 0;
        b.airDiveRecastUntil = 0;
        if (b.windBladeUntil <= now) ArenaSkills.confirmedPassive(owner, owner, now, false);
        b.windBladeUntil = now + sec(4.0);
        Vec3 dir = aimDir(owner, center);
        Vec3 from = owner.position();
        Vec3 dest = findFloorSpot(owner, from.add(dir.scale(airDive ? 5.6 : 4.6)), from);
        double dmg = (50 + (rank - 1) * 18 + ap(owner) * 0.42) * (airDive ? 1.35 : 1.0);
        EngineV2VisualEvents.beam(owner, airDive ? "breeze_air_dive" : "breeze_dash", from.add(0, 0.6, 0), dest.add(0, 0.6, 0), 10);
        Set<UUID> hit = new HashSet<>();
        Vec3[] prev = {from};
        ServerMotion.DashStep step = (to, arrived) -> {
            long tickNow = ArenaServer.now(owner);
            for (LivingEntity enemy : enemiesOnLine(owner, prev[0], to, airDive ? 2.1 : 1.35)) {
                if (!hit.add(enemy.getUUID())) continue;
                ArenaServer.damage(owner, enemy, dmg, "magic", false, id);
                if (airDive) ArenaStatuses.apply(owner, enemy, "airborne", 0.45, 14, 1, "", 1, false, tickNow);
            }
            prev[0] = to;
        };
        if (airDive) {
            ServerMotion.cancel(owner);
            if (!ServerMotion.wallFlight(owner, dest, 7, 0.55f, ArenaServer.inputSequence(owner), step)) {
                step.moved(dest, true);
            }
            b.airDiveRecastUntil = now + sec(3.0);
        } else {
            if (!dash(owner, dir, 4.6, 7, 0.14f, step)) step.moved(dest, true);
        }
        return true;
    }

    private static boolean castBreezeR(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        BreezeState b = breeze(owner);
        Vec3 dir = aimDir(owner, center);
        b.corridorStart = owner.position();
        b.corridorEnd = owner.position().add(dir.scale(11.0));
        b.corridorUntil = now + sec(3.0);
        double dmg = 165 + (rank - 1) * 75 + ap(owner) * 0.82;
        EngineV2VisualEvents.beam(owner, "breeze_corridor", b.corridorStart.add(0, 0.15, 0), b.corridorEnd.add(0, 0.15, 0), 60);
        // Travelling 3D funnel hitbox sweeps 0 -> 11m cleanly matching the advancing tornado VFX!
        EngineV2Projectile.launch(owner, b.corridorStart.add(0, 0.6, 0), dir, 11.0, 0.90, 2.0, false, (enemy, pt, hitNow) -> {
            ArenaServer.damage(owner, enemy, dmg, "magic", false, id);
            ArenaStatuses.apply(owner, enemy, "airborne", 0.55, 18, 1, "", 1, false, hitNow);
            CombatSounds.skillById(owner, id, "hit", pt);
            return false;
        }, null);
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
        EngineV2VisualEvents.area(owner, "golem_anti_dash", owner.position(), DOME_RADIUS, 48);
        return true;
    }

    private static boolean castGolemE(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        Vec3 from = owner.position();
        Vec3 end = findFloorSpot(owner, from.add(dir.scale(3.8)), from.add(dir.scale(2.0)));
        double dmg = 60 + (rank - 1) * 25 + bonusAd(owner) * 0.50;
        EngineV2VisualEvents.beam(owner, "golem_shoulder", from.add(0, 0.85, 0), end.add(0, 0.85, 0), 10);
        Set<UUID> hit = new HashSet<>();
        boolean[] healed = {false};
        Vec3[] prev = {from};
        ServerMotion.DashStep step = (to, arrived) -> {
            long tickNow = ArenaServer.now(owner);
            for (LivingEntity enemy : enemiesOnLine(owner, prev[0], to, 1.55)) {
                if (!hit.add(enemy.getUUID())) continue;
                if (ArenaServer.damage(owner, enemy, dmg, "physical", false, id)) {
                    ArenaStatuses.apply(owner, enemy, "armor_break", 15, 60, 1, "", 1, false, tickNow);
                    if (heroTarget(enemy) && !healed[0]) {
                        healed[0] = true;
                        double missing = Math.max(0, owner.getMaxHealth() - owner.getHealth());
                        ArenaServer.heal(owner, owner, 50 + (rank - 1) * 20 + missing * 0.06);
                    }
                }
            }
            prev[0] = to;
        };
        if (!dash(owner, dir, 3.8, 7, 0.08f, step)) step.moved(end, true);
        return true;
    }

    private static boolean castGolemR(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        GolemState g = golem(owner);
        Vec3 pick = center != null ? center : owner.position();
        ServerPlayer ally = alliesInRadius(owner, owner.position(), 22.0, false).stream()
                .min(Comparator.comparingDouble(a -> distSqr(owner, a.position(), pick))).orElse(null);
        if (ally == null) {
            owner.displayClientMessage(net.minecraft.network.chat.Component.literal("守护天降：22 格内需要一名友方英雄目标"), true);
            return false;
        }
        Vec3 targetAt = ally.position();
        double shieldAmt = 110 + (rank - 1) * 55 + owner.getMaxHealth() * 0.08;
        for (ServerPlayer a : alliesInRadius(owner, targetAt, 4.0, true)) {
            ArenaStatuses.shield(owner, a, shieldAmt, 70, "timed", 0, 1, now, id, "", "universal", "replace", false, false);
        }
        g.dropPos = targetAt;
        g.dropDmg = 140 + (rank - 1) * 70 + owner.getMaxHealth() * 0.06;
        g.dropAt = now + sec(0.75);
        EngineV2VisualEvents.area(owner, "golem_drop_warn", targetAt, 4.5, 15);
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
        if (lv(owner) >= 12 && v.emeralds >= 5 && ArenaStatuses.stacks(ally, STATUS_MASTERWORK) == 0
                && ArenaStatuses.apply(owner, ally, STATUS_MASTERWORK, 0.15, 2400, 1, "", 1, true, now)) {
            v.emeralds -= 5;
        }
        EngineV2VisualEvents.on(owner, ally, "villager_bailout", ally.position(), Vec3.ZERO, 100);
        return true;
    }

    private static boolean castVillagerE(ServerPlayer owner, String id, int rank, LivingEntity target, Vec3 center, long now) {
        var line = obj(obj(obj(ArenaServer.definition(owner), "skills"), id), "area");
        var from = owner.position();
        var candidates = ArenaFields.targets(owner, line, from, from, aimDir(owner, center),
                enemy -> liveEnemy(owner, enemy) && CombatVision.entity(owner, enemy)
                        && (!enemy.isInvisibleTo(owner) || PillagerRuntime.revealed(owner, enemy)));
        LivingEntity victim = candidates.contains(target) ? target : candidates.stream().findFirst().orElse(null);
        if (victim == null) return false;
        double dmg = 55 + (rank - 1) * 23 + ap(owner) * 0.48;
        if (!ArenaServer.damage(owner, victim, dmg, "magic", false, id) || !liveEnemy(owner, victim)) return true;
        VillagerState v = villager(owner);
        v.tetherTarget = victim;
        v.tetherSnapAt = now + sec(1.5);
        // Live 60 FPS entity-tracked tether chain follows moving target smoothly!
        EngineV2VisualEvents.on(owner, owner, "villager_tether_live", owner.position(), new Vec3(victim.getId(), 0, 0), 34);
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
        v.bailoutAllies.replaceAll((uuid, until) -> {
            if (until <= now) return until;
            var ally = owner.level().getServer().getPlayerList().getPlayer(uuid);
            if (!alliedHero(owner, ally) || distSqr(owner, owner.position(), ally.position()) > 11.0 * 11.0) return until;
            long extended = until + sec(2.5);
            int remaining = (int) Math.ceil(EngineClock.engineTicksToLegacy(extended - now));
            EngineV2VisualEvents.on(owner, ally, "villager_bailout", ally.position(), Vec3.ZERO, remaining);
            return extended;
        });
        return true;
    }

    // =========================================================================
    // 7. ZOMBIE HORSE: Thresh Phantom Saddle & Kled Cavalry Highway
    // =========================================================================
    private static HorseState horse(ServerPlayer owner) {
        return HORSES.computeIfAbsent(owner.getUUID(), k -> new HorseState());
    }

    private static boolean castHorseQ(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        // Server-authoritative live hook-head flight (#8a): anchor tip position is streamed directly from server projectile!
        Vec3 dir = aimDir(owner, center);
        Vec3 start = owner.getEyePosition().add(0, -0.25, 0);
        Vec3 maxEnd = start.add(dir.scale(9.2));
        var wall = ArenaFields.clip(owner, start, maxEnd);
        Vec3 clipEnd = wall.getType() != HitResult.Type.MISS ? wall.getLocation() : maxEnd;
        double maxDist = Math.max(0.5, start.distanceTo(clipEnd));
        double dmg = 65 + (rank - 1) * 25 + ap(owner) * 0.55;
        EngineV2VisualEvents.on(owner, owner, "horse_hook_flight", owner.position(), start.add(dir.scale(0.6)), 4);
        EngineV2Projectile.launch(owner, start, dir, maxDist, 1.15, 0.58, true, (victim, pt, hitNow) -> {
            EngineV2VisualEvents.on(owner, owner, "horse_hook_flight", owner.position(), Vec3.ZERO, 0);
            if (!ArenaServer.damage(owner, victim, dmg, "magic_projectile", false, id)
                    || !liveEnemy(owner, victim)) return true;
            ArenaStatuses.apply(owner, victim, "stun", 1, 22, 1, "", 1, false, hitNow);
            CombatSounds.skillById(owner, id, "hit", pt);
            EngineV2VisualEvents.on(owner, owner, "horse_hook_live", owner.position(), new Vec3(victim.getId(), 0, 0), 14);
            Vec3 pullDir = owner.position().subtract(victim.position()).multiply(1, 0, 1);
            if (pullDir.length() > 0.6 && ArenaStatuses.canDisplace(victim)) {
                double pull = Math.min(2.4, pullDir.length() - 0.6);
                ServerMotion.grab(owner, victim, victim.position().add(pullDir.normalize().scale(pull)), 8);
            }
            return true;
        }, (endPt, hitEnemy, hitWall, finNow) -> {
            EngineV2VisualEvents.on(owner, owner, "horse_hook_flight", owner.position(), Vec3.ZERO, 0);
        }, (caster, tipPos, stepNow) -> {
            EngineV2VisualEvents.on(caster, caster, "horse_hook_flight", caster.position(), tipPos, 4);
        });
        return true;
    }

    private static boolean castHorseW(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        HorseState h = horse(owner);
        Vec3 at = center != null ? clampReach(owner.position(), center, 11.5)
                : owner.position().add(aimDir(owner, null).scale(7.5));
        Vec3 land = findFloorSpot(owner, at, at);
        EngineV2VisualEvents.beam(owner, "horse_saddle_lob", owner.position().add(0, 1.1, 0), land.add(0, 0.4, 0), 5);
        EngineV2Projectile.schedule(owner, now + toEngine(5), (caster, landNow) -> {
            h.saddlePos = land;
            h.saddleUntil = landNow + sec(4.0);
            h.saddleShield = 75 + (rank - 1) * 30 + ap(caster) * 0.45;
            EngineV2VisualEvents.area(caster, "horse_saddle", land, 2.2, 80);
            CombatSounds.skillById(caster, id, "impact", land);
        });
        return true;
    }

    private static boolean castHorseE(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        Vec3 side = new Vec3(-dir.z, 0, dir.x).normalize();
        Vec3 from = owner.position();
        Vec3 end = findFloorSpot(owner, from.add(dir.scale(5.5)), from.add(dir.scale(3.0)));
        double dmg = 60 + (rank - 1) * 25 + ap(owner) * 0.50;
        double shred = 14 + (rank - 1) * 2;
        EngineV2VisualEvents.beam(owner, "horse_charge", from.add(0, 0.5, 0), end.add(0, 0.5, 0), 12);
        Set<UUID> hit = new HashSet<>();
        Vec3[] prev = {from};
        ServerMotion.DashStep step = (to, arrived) -> {
            long tickNow = ArenaServer.now(owner);
            for (LivingEntity enemy : enemiesOnLine(owner, prev[0], to, 1.65)) {
                if (!hit.add(enemy.getUUID())) continue;
                ArenaServer.damage(owner, enemy, dmg, "magic", false, id);
                ArenaStatuses.apply(owner, enemy, "armor_break", shred, 60, 1, "", 1, false, tickNow);
                ArenaStatuses.apply(owner, enemy, "mr_break", shred, 60, 1, "", 1, false, tickNow);
                if (ArenaStatuses.canDisplace(enemy)) {
                    double sgn = enemy.position().subtract(from).dot(side) >= 0 ? 1.0 : -1.0;
                    ServerMotion.grab(owner, enemy, enemy.position().add(side.scale(sgn * 1.9)), 6);
                }
            }
            prev[0] = to;
        };
        if (!dash(owner, dir, 5.5, 8, 0.08f, step)) step.moved(end, true);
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
        EngineV2VisualEvents.beam(owner, "horse_highway", from.add(0, 0.2, 0), dest.add(0, 0.2, 0), 100);
        double dmg = 140 + (rank - 1) * 70 + ap(owner) * 0.65;
        boolean[] crashed = {false};
        Vec3[] prev = {from};
        ServerMotion.DashStep step = (to, arrived) -> {
            if (crashed[0]) { prev[0] = to; return; }
            long tickNow = ArenaServer.now(owner);
            List<LivingEntity> hits = enemiesOnLine(owner, prev[0], to, 1.85).stream()
                    .filter(EngineV2Mechanics::heroTarget).toList();
            prev[0] = to;
            if (!hits.isEmpty()) {
                crashed[0] = true;
                LivingEntity first = hits.get(0);
                ServerMotion.cancel(owner);
                EngineV2VisualEvents.area(owner, "horse_crash", first.position(), 3.6, 16);
                CombatSounds.skillById(owner, id, "impact", first.position());
                for (LivingEntity enemy : enemiesInRadius(owner, first.position(), 3.6)) {
                    ArenaServer.damage(owner, enemy, dmg, "magic", false, id);
                    ArenaStatuses.apply(owner, enemy, "fear", 1, 21, 1, "", 1, false, tickNow);
                }
            }
        };
        if (!ServerMotion.wallFlight(owner, dest, 18, 0.3f, ArenaServer.inputSequence(owner), step)) {
            step.moved(dest, true);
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
        if (!ServerMotion.grab(owner, victim, land, 10, 1.1f)) return false;
        double aoeDmg = 75 + (rank - 1) * 28 + victim.getMaxHealth() * 0.06;
        EngineV2VisualEvents.beam(owner, "mutant_throw", victim.position(), land, 10);
        // Resolve landing splash & collision stun when the thrown victim ACTUALLY lands!
        EngineV2Projectile.schedule(owner, now + toEngine(9), (caster, landNow) -> {
            if (!liveEnemy(caster, victim)) return;
            Vec3 hitSpot = victim.position();
            EngineV2VisualEvents.area(caster, "mutant_slam", hitSpot, 2.6, 12);
            CombatSounds.skillById(caster, id, "impact", hitSpot);
            for (LivingEntity enemy : enemiesInRadius(caster, hitSpot, 2.6)) {
                if (ArenaServer.damage(caster, enemy, aoeDmg, "physical", false, id)
                        && enemy != victim && heroTarget(enemy)) {
                    ArenaStatuses.apply(caster, enemy, "stun", 1, 15, 1, "", 1, false, landNow);
                    ArenaStatuses.apply(caster, victim, "stun", 1, 15, 1, "", 1, false, landNow);
                }
            }
        });
        return true;
    }

    private static boolean castMutantR(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        Vec3 from = owner.position();
        Vec3 end = findFloorSpot(owner, from.add(dir.scale(18.0)), from.add(dir.scale(10.0)));
        double totalDist = Math.max(1.0, end.subtract(from).horizontalDistance());
        int travelLegacyTicks = Math.clamp((int) Math.round(totalDist / 0.85), 6, 22);
        ArenaStatuses.apply(owner, owner, "cc_immune", 1, travelLegacyTicks + 6, 1, "", 1, false, now);
        // Rush FIRST; slam & knockup resolve ONLY when Mutant Zombie actually collides or reaches the end!
        ServerMotion.wallFlight(owner, end, travelLegacyTicks, 0.08f);
        MutantRushState rush = new MutantRushState();
        rush.dest = end;
        rush.dmg = 150 + (rank - 1) * 75 + bonusAd(owner) * 0.80;
        rush.endAt = now + toEngine(travelLegacyTicks);
        rush.skillId = id;
        MUTANT_RUSHES.put(owner.getUUID(), rush);
        return true;
    }

    private static void tickMutant(ServerPlayer owner, long now) {
        MutantRushState rush = MUTANT_RUSHES.get(owner.getUUID());
        if (rush == null) return;
        Vec3 cur = owner.position();
        boolean collided = !enemiesInRadius(owner, cur, 2.05).isEmpty();
        boolean arrived = now >= rush.endAt || distSqr(owner, cur, rush.dest) <= 1.25 * 1.25;
        if (!collided && !arrived) return;
        MUTANT_RUSHES.remove(owner.getUUID());
        if (collided) ServerMotion.cancel(owner);
        EngineV2VisualEvents.area(owner, "mutant_slam", cur, 3.8, 16);
        CombatSounds.skillById(owner, rush.skillId, "impact", cur);
        for (LivingEntity enemy : enemiesInRadius(owner, cur, 3.8)) {
            ArenaServer.damage(owner, enemy, rush.dmg, "physical", false, rush.skillId);
            ArenaStatuses.apply(owner, enemy, "airborne", 0.55, 22, 1, "", 1, false, now);
        }
    }

    // =========================================================================
    // 9. ZOGLIN: Briar Frenzy, Clear Roar & Tryndamere Undying Rage
    // =========================================================================
    private static ZoglinState zoglin(ServerPlayer owner) {
        return ZOGLINS.computeIfAbsent(owner.getUUID(), k -> new ZoglinState());
    }

    private static boolean castZoglinQ(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        Vec3 from = owner.position();
        Vec3 dest = center != null ? clampReach(from, center, 4.8) : from.add(dir.scale(4.4));
        dest = findFloorSpot(owner, dest, from.add(dir.scale(2.5)));
        double dmg = 60 + (rank - 1) * 24 + bonusAd(owner) * 0.70;
        double shred = 12 + (rank - 1) * 2;
        boolean[] done = {false};
        ServerMotion.DashStep onLand = (to, arrived) -> {
            if (!arrived || done[0]) return;
            done[0] = true;
            long tickNow = ArenaServer.now(owner);
            EngineV2VisualEvents.area(owner, "zoglin_pounce", to, 2.2, 12);
            CombatSounds.skillById(owner, id, "impact", to);
            ZoglinState z = zoglin(owner);
            for (LivingEntity enemy : enemiesInRadius(owner, to, 2.2)) {
                if (!ArenaServer.damage(owner, enemy, dmg, "physical", false, id) || !liveEnemy(owner, enemy)) continue;
                ArenaStatuses.apply(owner, enemy, "stun", 1, 13, 1, "", 1, false, tickNow);
                ArenaStatuses.apply(owner, enemy, "armor_break", shred, 60, 1, "", 1, false, tickNow);
                z.frenzyTarget = enemy.getUUID();
            }
        };
        if (!dash(owner, dest.subtract(from), Math.min(4.8, dest.subtract(from).horizontalDistance()), 6, 0.35f, onLand)) {
            onLand.moved(from, true);
        }
        return true;
    }

    private static boolean castZoglinW(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        ZoglinState z = zoglin(owner);
        if (z.frenzyUntil > now) {
            // W2 Recast: Throat-Rip execute chomp + crimson fang VFX + 55% heal!
            z.frenzyUntil = 0;
            z.frenzyTarget = null;
            ArenaStatuses.releaseLease(owner, STATUS_ZOGLIN_FRENZY, 0, now);
            EngineV2VisualEvents.on(owner, owner, "zoglin_frenzy", owner.position(), Vec3.ZERO, 0);
            Vec3 dir = aimDir(owner, center);
            LivingEntity victim = nearestEnemy(owner, owner.position().add(dir.scale(1.2)), 3.8);
            Vec3 bitePos = victim != null ? victim.position() : owner.position().add(dir.scale(2.2));
            EngineV2VisualEvents.areaDir(owner, "zoglin_throat_rip", bitePos.add(0, 0.8, 0), dir.scale(2.4), 14);
            CombatSounds.skillById(owner, id, "impact", bitePos);
            if (victim != null) {
                double missing = Math.max(0, victim.getMaxHealth() - victim.getHealth());
                double dmg = 65 + (z.frenzyRank - 1) * 24 + bonusAd(owner) * 0.65 + missing * 0.12;
                // The hit callback has the actual damage, including armor and overkill limits.
                ArenaServer.damage(owner, victim, dmg, "physical", false, id);
            }
            return true;
        }
        z.frenzyUntil = now + sec(4.0);
        z.frenzyRank = rank;
        LivingEntity lock = nearestEnemy(owner, owner.position(), 10.0);
        z.frenzyTarget = lock != null ? lock.getUUID() : null;
        dash(owner, aimDir(owner, center), 2.8, 6, 0.15f);
        ArenaStatuses.apply(owner, owner, STATUS_ZOGLIN_FRENZY, 1, 80, 1, STATUS_ZOGLIN_FRENZY, 1, false, now);
        ArenaStatuses.apply(owner, owner, "haste", 0.40 + (rank - 1) * 0.05, 80, 1, STATUS_ZOGLIN_FRENZY, 1, false, now);
        ArenaStatuses.apply(owner, owner, "attack_haste", 0.55 + (rank - 1) * 0.10, 80, 1, STATUS_ZOGLIN_FRENZY, 1, false, now);
        EngineV2VisualEvents.on(owner, owner, "zoglin_frenzy", owner.position(), new Vec3(2.2, 0, 0), 80);
        return true;
    }

    private static boolean castZoglinE(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        ZoglinState z = zoglin(owner);
        z.frenzyUntil = 0;
        z.frenzyTarget = null;
        ArenaStatuses.releaseLease(owner, STATUS_ZOGLIN_FRENZY, 0, now);
        EngineV2VisualEvents.on(owner, owner, "zoglin_frenzy", owner.position(), Vec3.ZERO, 0);
        ArenaStatuses.apply(owner, owner, "damage_reduction", 0.40, 16, 1, "", 1, false, now);
        ArenaServer.heal(owner, owner, owner.getMaxHealth() * 0.04);
        Vec3 dir = aimDir(owner, center);
        Vec3 end = owner.position().add(dir.scale(4.6));
        double dmg = 70 + (rank - 1) * 25 + bonusAd(owner) * 0.60;
        EngineV2VisualEvents.beam(owner, "zoglin_roar", owner.position().add(0, 0.8, 0), end.add(0, 0.8, 0), 12);
        for (LivingEntity enemy : enemiesOnLine(owner, owner.position(), end, 1.8)) {
            if (!ArenaServer.damage(owner, enemy, dmg, "physical", false, id) || !liveEnemy(owner, enemy)) continue;
            Vec3 pushEnd = enemy.position().add(dir.scale(2.8));
            var wall = ArenaFields.clip(owner, enemy.position().add(0, 0.6, 0), pushEnd.add(0, 0.6, 0));
            boolean pushed = ServerMotion.grab(owner, enemy, wall.getType() != HitResult.Type.MISS ? wall.getLocation() : pushEnd, 6);
            if (pushed && wall.getType() != HitResult.Type.MISS) {
                EngineV2Projectile.schedule(owner, now + toEngine(5), (caster, wallNow) -> {
                    if (liveEnemy(caster, enemy) && ArenaServer.damage(caster, enemy, dmg * 0.65, "physical", false, id)) {
                        ArenaStatuses.apply(caster, enemy, "stun", 1, 22, 1, "", 1, false, wallNow);
                        CombatSounds.skillById(caster, id, "hit", enemy.position());
                    }
                });
            }
        }
        return true;
    }

    private static boolean castZoglinR(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        ZoglinState z = zoglin(owner);
        z.undyingUntil = now + sec(3.5);
        ArenaStatuses.apply(owner, owner, STATUS_ZOGLIN_UNDYING, 1, 70, 1, "", 1, false, now);
        Vec3 from = owner.position();
        Vec3 dest = center != null ? clampReach(from, center, 7.5)
                : from.add(aimDir(owner, null).scale(6.0));
        dest = findFloorSpot(owner, dest, from);
        double dmg = 130 + (rank - 1) * 65 + bonusAd(owner) * 0.80;
        boolean[] done = {false};
        ServerMotion.DashStep onLand = (to, arrived) -> {
            if (!arrived || done[0]) return;
            done[0] = true;
            long tickNow = ArenaServer.now(owner);
            EngineV2VisualEvents.area(owner, "zoglin_undying", to, 3.2, 20);
            CombatSounds.skillById(owner, id, "impact", to);
            for (LivingEntity enemy : enemiesInRadius(owner, to, 3.2)) {
                ArenaServer.damage(owner, enemy, dmg, "physical", false, id);
                ArenaStatuses.apply(owner, enemy, "fear", 1, 10, 1, "", 1, false, tickNow);
            }
        };
        if (!ServerMotion.wallFlight(owner, dest, 10, 0.8f, ArenaServer.inputSequence(owner), onLand)) {
            onLand.moved(from, true);
        }
        return true;
    }

    // =========================================================================
    // 10. KILLER RABBIT: 4-Quadrant Artery Vitals & Charge Refund
    // =========================================================================
    private static boolean checkAndProcVital(ServerPlayer rabbit, LivingEntity target, long now) {
        if (!heroTarget(target) || !liveEnemy(rabbit, target) || ArenaStatuses.has(rabbit, "break_passive")) return false;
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
        if (!ArenaServer.riderDamage(rabbit, target, trueDmg, "true", "belly")) return false;
        ArenaServer.heal(rabbit, rabbit, 26 + 3.0 * lv(rabbit));
        ArenaStatuses.apply(rabbit, rabbit, "haste", 0.25, 30, 1, "", 1, true, now);
        mark.quadrant = (mark.quadrant + 1 + rabbit.getRandom().nextInt(3)) % 4;
        mark.respawnAt = now + sec(1.2);
        EngineV2VisualEvents.area(rabbit, "rabbit_vital_pop", target.getBoundingBox().getCenter(), 1.6, 10);
        return true;
    }

    private static boolean castRabbitQ(ServerPlayer owner, ArenaSkills skills, String id, int rank, Vec3 center, long now) {
        Vec3 from = owner.position();
        Vec3 dest = center != null ? clampReach(from, center, 3.8)
                : from.add(aimDir(owner, null).scale(3.6));
        dest = findFloorSpot(owner, dest, from);
        double dmg = 36 + (rank - 1) * 13 + ad(owner) * 0.42;
        boolean[] done = {false};
        ServerMotion.DashStep onLand = (to, arrived) -> {
            if (!arrived || done[0]) return;
            done[0] = true;
            long tickNow = ArenaServer.now(owner);
            boolean proced = false;
            EngineV2VisualEvents.area(owner,"rabbit_leap",to,1.95,9);
            for (LivingEntity enemy : enemiesInRadius(owner, to, 1.95)) {
                if (ArenaServer.damage(owner, enemy, dmg, "physical", false, id))
                    proced |= checkAndProcVital(owner, enemy, tickNow);
            }
            if (proced && skills != null) skills.refundOneCharge(id, tickNow);
        };
        if (!ServerMotion.wallFlight(owner, dest, 6, 0.45f, ArenaServer.inputSequence(owner), onLand)) {
            onLand.moved(from, true);
        }
        return true;
    }

    private static boolean castRabbitE(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        Vec3 from = owner.position();
        Vec3 dest = findFloorSpot(owner, from.add(dir.scale(4.4)), from);
        double dmg = 48 + (rank - 1) * 17 + bonusAd(owner) * 0.50;
        EngineV2VisualEvents.area(owner,"rabbit_spin",from,2.8,9);
        for (LivingEntity enemy : enemiesInRadius(owner, from, 2.8)) {
            if (!ArenaServer.damage(owner, enemy, dmg, "physical", false, id)
                    || !heroTarget(enemy) || !liveEnemy(owner, enemy) || ArenaStatuses.has(owner, "break_passive")) continue;
            // Force enemy vital to face Rabbit's landing spot!
            var map = RABBIT_VITALS.computeIfAbsent(owner.getUUID(), k -> new HashMap<>());
            VitalMark mark = map.computeIfAbsent(enemy.getUUID(), k -> new VitalMark());
            if (mark.respawnAt > now) continue;
            Vec3 d = dest.subtract(enemy.position());
            mark.quadrant = Math.abs(d.x) >= Math.abs(d.z) ? (d.x >= 0 ? 0 : 1) : (d.z >= 0 ? 2 : 3);
        }
        ServerMotion.wallFlight(owner, dest, 7, 0.55f);
        return true;
    }

    // =========================================================================
    // 11. VINDICATOR: Darius 5-Stack Blood Fury & Guillotine Reset
    // =========================================================================
    private static void vindicatorFury(ServerPlayer owner, long now) {
        if (!ArenaStatuses.has(owner, "break_passive"))
            ArenaStatuses.apply(owner, owner, STATUS_VIND_FURY, 1, 0, 1, "", 1, true, now);
    }

    private static void vindicatorBleed(ServerPlayer source, LivingEntity target, boolean basic, String skill, long now) {
        if (ArenaStatuses.has(source, "break_passive") || !target.isAlive()
                || target instanceof ServerPlayer p && MatchParticipant.waiting(p)) return;
        boolean axe = "q".equals(skill);
        JsonObject q = axe ? obj(obj(ArenaServer.definition(source), "skills"), "q") : null;
        if (!VindicatorRules.appliesBleed(basic, skill, q, axe ? ArenaGeometry.centerDistanceSqr(source, target) : 0)) return;
        boolean fury = ArenaStatuses.hasFrom(source, STATUS_VIND_FURY, source);
        int add = fury ? VindicatorRules.MAX_BLEED : 1;
        // Strength, level scaling and lifetime belong to the bleed status, not the triggering hit.
        if (ArenaStatuses.apply(source, target, STATUS_VIND_BLEED, 0, 0, add, "", 1, true, now)
                && !fury && heroTarget(target)
                && ArenaStatuses.stacksFrom(source, target, STATUS_VIND_BLEED) >= VindicatorRules.MAX_BLEED)
            vindicatorFury(source, now);
    }

    private static boolean castVindicatorE(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        EngineV2VisualEvents.areaDir(owner, "vindicator_pull", owner.position(), dir.scale(3.8), 12);
        Vec3 pullSpot = owner.position().add(dir.scale(1.25));
        for (LivingEntity enemy : enemiesInCone(owner, owner.position(), dir, 3.8, 42.5)) {
            if (ArenaStatuses.canDisplace(enemy)) ServerMotion.grab(owner, enemy, pullSpot, 5);
            if (isFacing(enemy, owner.position())) {
                ArenaStatuses.apply(owner, enemy, "taunt", 1, 13, 1, "", 1, false, now);
            } else {
                ArenaStatuses.apply(owner, enemy, "slow", 0.40, 30, 1, "", 1, false, now);
            }
            ArenaStatuses.apply(owner, enemy, "armor_break", 15 + (rank - 1) * 3, 60, 1, "", 1, false, now);
        }
        return true;
    }

    private static boolean castVindicatorR(ServerPlayer owner, ArenaSkills skills, String id, int rank,
                                           JsonObject effect, LivingEntity target, Vec3 center) {
        Vec3 from = owner.position();
        JsonObject area = obj(obj(obj(ArenaServer.definition(owner), "skills"), id), "area");
        var candidates = ArenaFields.targets(owner, area, from, from, aimDir(owner, center),
                e -> heroTarget(e) && ArenaFields.recipient(owner, e, "enemy") && CombatVision.entity(owner, e)
                        && (!e.isInvisibleTo(owner) || PillagerRuntime.revealed(owner, e)));
        LivingEntity victim = candidates.contains(target) ? target : candidates.stream()
                .min(Comparator.comparingDouble(e -> distSqr(owner, e.position(), center != null ? center : from)))
                .orElse(null);
        if (victim == null) return false;
        int stacks = ArenaStatuses.stacksFrom(owner, victim, STATUS_VIND_BLEED);
        double dmg = VindicatorRules.guillotineDamage(effect, rank, bonusAd(owner), stacks);
        Vec3 toVictim = victim.position().subtract(from).multiply(1, 0, 1);
        Vec3 flatDir = toVictim.lengthSqr() > 1e-4 ? toVictim.normalize() : aimDir(owner, center);
        Vec3 dunkSpot = findFloorSpot(owner, victim.position().subtract(flatDir.scale(1.05)), from);
        // #12a Vindicator R: anchor axe butt directly to Vindicator's live actor & aim dynamically onto target's crown!
        EngineV2VisualEvents.on(owner, owner, "vindicator_guillotine", owner.position(), victim.position(), 15);
        boolean[] dunked = {false};
        ServerMotion.DashStep onDunk = (landedAt, arrived) -> {
            if (!arrived || dunked[0]) return;
            dunked[0] = true;
            long tickNow = ArenaServer.now(owner);
            Vec3 hitPos = victim.isAlive() ? victim.position() : landedAt;
            CombatSounds.skillById(owner, id, "impact", hitPos);
            // Someone else's kill during the leap cannot grant the execution reset.
            if (!ArenaFields.recipient(owner, victim, "enemy")
                    || !ArenaServer.damage(owner, victim, dmg, "true", false, id)) return;
            if (!victim.isAlive() || (victim instanceof ServerPlayer p && MatchParticipant.waiting(p))) {
                vindicatorFury(owner, tickNow);
                if (skills != null) skills.refundCooldown(id, 1.0, tickNow);
            }
        };
        if (!ServerMotion.wallFlight(owner, dunkSpot, 7, 1.35f, ArenaServer.inputSequence(owner), onDunk)) {
            onDunk.moved(from, true);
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
        double base = 62 + (rank - 1) * 22 + bonusAd(owner) * 0.78;
        int hits = 0;
        EngineV2VisualEvents.area(owner, "rider_whirl", owner.position(), 3.9, 8);
        for (LivingEntity enemy : enemiesInRadius(owner, owner.position(), 3.9)) {
            double d = Math.sqrt(distSqr(owner, owner.position(), enemy.position()));
            double mult = d >= 2.3 ? 1.30 : 1.0;
            if (ArenaServer.damage(owner, enemy, base * mult, "physical", false, id)) hits++;
        }
        if (hits > 0 && skills != null) {
            skills.reduceCooldown(id, Math.min(2, hits), 0, now);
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

    private static boolean castRiderE(ServerPlayer owner, String id, int rank, long now) {
        RiderState r = rider(owner);
        r.chargeStart = now;
        r.chargeUntil = now + sec(3.5);
        r.chargeRank = Math.max(1, rank);
        ArenaStatuses.apply(owner, owner, "haste", 0.25, 70, 1, "rider_charge_ms", 1, false, now);
        EngineV2VisualEvents.on(owner, owner, "rider_charge_aura", owner.position(), Vec3.ZERO, 70);
        return true;
    }

    // =========================================================================
    // 13. ZOMBIE NAUTILUS: Anchor Hook (Midpoint/Wall), Shell Roll & Depth Charge
    // =========================================================================
    private static NautilusState nautilus(ServerPlayer owner) {
        return NAUTILUSES.computeIfAbsent(owner.getUUID(), k -> new NautilusState());
    }

    private static boolean castNautilusQ(ServerPlayer owner, ArenaSkills skills, String id, int rank, Vec3 center, long now) {
        // Server-authoritative live anchor-head flight (#8a): visual anchor head tracks exact server projectile pos, NEVER chain-hit desync!
        Vec3 dir = aimDir(owner, center);
        Vec3 start = owner.getEyePosition().add(0, -0.2, 0);
        Vec3 end = start.add(dir.scale(11.5));
        var wall = ArenaFields.clip(owner, start, end);
        Vec3 clipEnd = wall.getType() != HitResult.Type.MISS ? wall.getLocation() : end;
        double maxDist = Math.max(0.5, start.distanceTo(clipEnd));
        double dmg = 70 + (rank - 1) * 30 + ap(owner) * 0.65;
        EngineV2VisualEvents.on(owner, owner, "nautilus_hook_flight", owner.position(), start.add(dir.scale(0.6)), 4);
        EngineV2Projectile.launch(owner, start, dir, maxDist, 1.1, 0.55, true, (victim, pt, hitNow) -> {
            EngineV2VisualEvents.on(owner, owner, "nautilus_hook_flight", owner.position(), Vec3.ZERO, 0);
            if (!ArenaServer.damage(owner, victim, dmg, "magic_projectile", false, id)
                    || !liveEnemy(owner, victim)) return true;
            CombatSounds.skillById(owner, id, "hit", pt);
            EngineV2VisualEvents.on(owner, owner, "nautilus_hook_live", owner.position(), new Vec3(victim.getId(), 0, 0), 12);
            Vec3 mid = owner.position().lerp(victim.position(), 0.5);
            ServerMotion.grab(owner, victim, mid, 8);
            ServerMotion.wallFlight(owner, findFloorSpot(owner, mid, owner.position()), 8, 0.1f);
            return true;
        }, (endPt, hitEnemy, hitWall, finNow) -> {
            EngineV2VisualEvents.on(owner, owner, "nautilus_hook_flight", owner.position(), Vec3.ZERO, 0);
            if (!hitEnemy && (hitWall || wall.getType() != HitResult.Type.MISS)) {
                Vec3 pullPos = findFloorSpot(owner, endPt.subtract(dir.scale(1.1)), owner.position());
                ServerMotion.wallFlight(owner, pullPos, 9, 0.15f);
                if (skills != null) skills.refundCooldown(id, 0.50, finNow);
                ArenaServer.resource(owner, 10);
                CombatSounds.skillById(owner, id, "impact", endPt);
            }
        }, (caster, tipPos, stepNow) -> {
            EngineV2VisualEvents.on(caster, caster, "nautilus_hook_flight", caster.position(), tipPos, 4);
        });
        return true;
    }

    private static final double ROLL_RADIUS = 1.8;

    private static boolean castNautilusW(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        NautilusState n = nautilus(owner);
        double shield = 75 + (rank - 1) * 30 + owner.getMaxHealth() * 0.09;
        ArenaStatuses.shield(owner, owner, shield, 60, "timed", 0, 1, now, id, "", "universal", "replace", false, false);
        n.rollUntil = now + sec(1.8);
        n.rollDmg = 55 + (rank - 1) * 24 + ap(owner) * 0.45;
        ArenaStatuses.apply(owner, owner, "haste", 0.35, 36, 1, "", 1, false, now);
        EngineV2VisualEvents.area(owner, "nautilus_roll", owner.position(), ROLL_RADIUS, 36);
        return true;
    }

    private static boolean castNautilusE(ServerPlayer owner, String id, int rank, long now) {
        NautilusState n = nautilus(owner);
        double dmg = 45 + (rank - 1) * 17 + ap(owner) * 0.35;
        RepeatHits hitOnce = new RepeatHits();
        Vec3 origin = owner.position();
        for (int w = 0; w < 3; w++) {
            n.riptides.add(new PendingRiptide(origin, w, dmg, now + (w == 0 ? 0 : sec(0.18 * w)), hitOnce));
        }
        return true;
    }

    private static boolean castNautilusR(ServerPlayer owner, String id, int rank, LivingEntity target, Vec3 center, long now) {
        Vec3 pick = center != null ? center : owner.position();
        var candidates = enemiesInRadius(owner, owner.position(), 10.5).stream()
                .filter(EngineV2Mechanics::heroTarget)
                .filter(e -> CombatVision.entity(owner, e) && (!e.isInvisibleTo(owner) || PillagerRuntime.revealed(owner, e)))
                .toList();
        LivingEntity victim = candidates.contains(target) ? target : candidates.stream()
                .min(Comparator.comparingDouble(e -> distSqr(owner, e.position(), pick))).orElse(null);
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
        double base = 82 + (rank - 1) * 30 + ad(owner) * 0.90;
        double shred = 14 + (rank - 1) * 3;
        boolean fury = ArenaServer.resource(owner) >= 70;
        if (fury) ArenaServer.resource(owner, -25);
        else ArenaServer.resource(owner, 15);
        EngineV2VisualEvents.areaDir(owner, "brute_shatter", owner.position(), dir.scale(4.0), 10);
        for (LivingEntity enemy : enemiesInCone(owner, owner.position(), dir, 4.0, 41.0)) {
            double sh = ArenaStatuses.shieldAmount(enemy);
            if (sh > 0) {
                ArenaStatuses.breakShield(enemy, sh + 1000);
                ArenaServer.damage(owner, enemy, Math.min(320.0, sh * 0.60), "true", false, id);
            }
            ArenaServer.damage(owner, enemy, base, "physical", false, id);
            ArenaStatuses.apply(owner, enemy, "armor_break", shred, 60, 1, "", 1, false, now);
            if (fury) ArenaStatuses.apply(owner, enemy, "break_passive", 1, 50, 1, "", 1, false, now);
        }
        return true;
    }

    private static boolean castWitherParry(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        // Brief guard stance blocking damage + CC, then fire riposte slash synced with live blade position & counter animation!
        dash(owner, dir.scale(-1), 1.1, 4, 0.04f);
        ArenaStatuses.apply(owner, owner, "cc_immune", 1, 12, 1, "", 1, false, now);
        WitherParryState st = new WitherParryState();
        st.dir = dir;
        st.dmg = 80 + (rank - 1) * 30 + bonusAd(owner) * 0.85;
        st.fireAt = now + sec(0.55);
        st.skillId = id;
        WITHER_PARRIES.put(owner.getUUID(), st);
        return true;
    }

    private static boolean castMagmaW(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        double maxReach = 11.0 + (Math.max(1, rank) - 1) * 1.5; // 11 / 12.5 / 14 / 15.5 / 17
        double frac = Math.clamp((castScale() - 0.1) / 0.9, 0.0, 1.0);
        double reach = 4.5 + (maxReach - 4.5) * frac;
        Vec3 from = owner.position();
        Vec3 goal = center != null ? clampReach(from, center, reach) : from.add(dir.scale(reach));
        Vec3 dest = findFloorSpot(owner, goal, from.add(dir.scale(Math.min(reach, 6.0))));
        double dmg = 80 + (rank - 1) * 35 + ap(owner) * 0.60;
        int airTicks = (int) Math.round(15 + 5 * frac);
        int flightTicks = Math.clamp((int) Math.round(7 + reach * 0.35), 8, 14);
        boolean[] landedOnce = {false};
        ServerMotion.DashStep onLand = (to, arrived) -> {
            if (!arrived || landedOnce[0]) return;
            landedOnce[0] = true;
            long tickNow = ArenaServer.now(owner);
            EngineV2VisualEvents.area(owner, "magma_meteor", to, 2.8, 18);
            CombatSounds.skillById(owner, id, "impact", to);
            for (LivingEntity enemy : enemiesInRadius(owner, to, 2.8)) {
                ArenaServer.damage(owner, enemy, dmg, "magic", false, id);
                ArenaStatuses.apply(owner, enemy, "airborne", 0.55, airTicks, 1, "", 1, false, tickNow);
            }
        };
        if (!ServerMotion.wallFlight(owner, dest, flightTicks, 1.65f, ArenaServer.inputSequence(owner), onLand)) {
            onLand.moved(from, true);
        }
        return true;
    }

    private static boolean castMagmaR(ServerPlayer owner, String id, int rank, long now) {
        MagmaBounceState mb = new MagmaBounceState();
        mb.bouncesLeft = 3;
        mb.nextBounceAt = now;
        mb.dmg = 85 + (rank - 1) * 40 + ap(owner) * 0.40;
        mb.skillId = id;
        MAGMA_BOUNCES.put(owner.getUUID(), mb);
        ArenaStatuses.apply(owner, owner, "haste", 0.35, 50, 1, "", 1, false, now);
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

    private static boolean castSlimeQ(ServerPlayer owner, int rank, long now) {
        double dmg = 45 + (rank - 1) * 20 + owner.getMaxHealth() * 0.04;
        SLIME_BILLIARD.put(owner.getUUID(), new SlimePalm(now + sec(3.0), dmg));
        return true;
    }

    /** Consumed by the confirmed basic hit. A blob pickup without Q still uses its ordinary knockback. */
    static boolean consumeSlimeQ(ServerPlayer owner, LivingEntity victim, long now) {
        var palm = SlimePalm.consume(SLIME_BILLIARD, owner.getUUID(), now);
        if (palm == null) return false;
        double dmg = palm.damage();
        String id = "bank_shot";
        Vec3 dir = aimDir(owner, victim.position());
        if (!ArenaServer.riderDamage(owner, victim, dmg, "magic", id) || !liveEnemy(owner, victim)) return true;
        Vec3 pushEnd = victim.position().add(dir.scale(2.6));
        var wall = ArenaFields.clip(owner, victim.position().add(0, 0.5, 0), pushEnd.add(0, 0.5, 0));
        Vec3 stop = wall.getType() != HitResult.Type.MISS ? wall.getLocation() : pushEnd;
        if (!ServerMotion.grab(owner, victim, stop, 6)) return true;
        LivingEntity collided = enemiesOnLine(owner, victim.position(), stop, 1.1).stream()
                .filter(e -> e != victim && heroTarget(e) && e.position().subtract(stop).dot(dir) <= 0)
                .findFirst().orElse(null);
        if (wall.getType() != HitResult.Type.MISS || collided != null) {
            EngineV2Projectile.schedule(owner, now + toEngine(5), (caster, hitNow) -> {
                if (!liveEnemy(caster, victim)) return;
                boolean hitHero = collided != null && liveEnemy(caster, collided)
                        && distSqr(caster, victim.position(), collided.position()) <= 2.0 * 2.0;
                if (!hitHero && wall.getType() == HitResult.Type.MISS) return;
                if (ArenaServer.damage(caster, victim, dmg * 0.55, "magic", false, id))
                    ArenaStatuses.apply(caster, victim, "stun", 1, 18, 1, "", 1, false, hitNow);
                if (hitHero && ArenaServer.damage(caster, collided, dmg * 0.55, "magic", false, id)) {
                    ArenaStatuses.apply(caster, collided, "stun", 1, 18, 1, "", 1, false, hitNow);
                }
            });
        }
        return true;
    }

    private static boolean castHoglinE(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        Vec3 from = owner.position();
        Vec3 end = findFloorSpot(owner, from.add(dir.scale(6.2)), from.add(dir.scale(3.0)));
        double dmg = 55 + (rank - 1) * 20 + bonusAd(owner) * 0.55;
        boolean[] grabbed = {false};
        Vec3[] prev = {from};
        ServerMotion.DashStep step = (to, arrived) -> {
            if (grabbed[0]) { prev[0] = to; return; }
            List<LivingEntity> hits = enemiesOnLine(owner, prev[0], to, 1.45).stream()
                    .filter(EngineV2Mechanics::heroTarget).toList();
            if (arrived || !hits.isEmpty()) EngineV2VisualEvents.beam(owner,"hoglin_ram",from,to,9);
            prev[0] = to;
            if (!hits.isEmpty()) {
                grabbed[0] = true;
                LivingEntity first = hits.get(0);
                if (!ArenaServer.damage(owner, first, dmg, "physical", false, id) || !liveEnemy(owner, first)) return;
                ServerMotion.grab(owner, first, end.add(dir.scale(0.8)), 7);
                CombatSounds.skillById(owner, id, "hit", first.position());
            }
        };
        if (!dash(owner, dir, 6.2, 9, 0.1f, step)) step.moved(end, true);
        return true;
    }

    private static boolean castHoglinR(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        Vec3 from = owner.position();
        boolean secondLeg = HOGLIN_R_RECAST.getOrDefault(owner.getUUID(), 0L) > now;
        double legDist = secondLeg ? 7.5 : 9.0;
        if (secondLeg) HOGLIN_R_RECAST.remove(owner.getUUID());
        else HOGLIN_R_RECAST.put(owner.getUUID(), now + sec(1.8));
        Vec3 end = findFloorSpot(owner, from.add(dir.scale(legDist)), from.add(dir.scale(5.0)));
        double dmg = (120 + (rank - 1) * 60 + bonusAd(owner) * 0.75) * (secondLeg ? 0.80 : 1.0);
        EngineV2VisualEvents.beam(owner, "hoglin_rush", from.add(0, 0.5, 0), end.add(0, 0.5, 0), 12);
        Set<UUID> hit = new HashSet<>();
        Vec3[] prev = {from};
        ServerMotion.DashStep step = (to, arrived) -> {
            long tickNow = ArenaServer.now(owner);
            for (LivingEntity enemy : enemiesOnLine(owner, prev[0], to, 1.65)) {
                if (!hit.add(enemy.getUUID())) continue;
                ArenaServer.damage(owner, enemy, dmg, "physical", false, id);
                ArenaStatuses.apply(owner, enemy, "armor_break", 20, 70, 1, "", 1, false, tickNow);
                if (secondLeg) ArenaStatuses.apply(owner, enemy, "airborne", 0.45, 16, 1, "", 1, false, tickNow);
                CombatSounds.skillById(owner, id, "hit", enemy.position());
            }
            prev[0] = to;
        };
        if (!dash(owner, dir, legDist, secondLeg ? 9 : 11, 0.12f, step)) step.moved(end, true);
        return true;
    }

    private static boolean castCamelR(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        if (CAMEL_R_WINDOW.getOrDefault(owner.getUUID(), 0L) > now) {
            CAMEL_R_WINDOW.remove(owner.getUUID());
            EngineV2VisualEvents.on(owner, owner, "camel_sandstorm", owner.position(), Vec3.ZERO, 0);
            Vec3 from = owner.position();
            Vec3 dest = center != null ? clampReach(from, center, 7.5)
                    : from.add(aimDir(owner, null).scale(6.5));
            dest = findFloorSpot(owner, dest, from);
            double dmg = 140 + (rank - 1) * 65 + bonusAd(owner) * 0.70;
            boolean[] slammed = {false};
            ServerMotion.DashStep onLand = (to, arrived) -> {
                if (!arrived || slammed[0]) return;
                slammed[0] = true;
                long tickNow = ArenaServer.now(owner);
                EngineV2VisualEvents.area(owner, "camel_dune_slam", to, 3.4, 18);
                CombatSounds.skillById(owner, id, "impact", to);
                for (LivingEntity enemy : enemiesInRadius(owner, to, 3.4)) {
                    ArenaServer.damage(owner, enemy, dmg, "physical", false, id);
                    ArenaStatuses.apply(owner, enemy, "airborne", 0.50, 18, 1, "", 1, false, tickNow);
                }
            };
            if (!ServerMotion.wallFlight(owner, dest, 10, 0.9f, ArenaServer.inputSequence(owner), onLand)) {
                onLand.moved(from, true);
            }
            return true;
        }
        // R1 Cast: Sandstorm Rally aura + golden war-bell burst + 5s R2 leap window!
        CAMEL_R_WINDOW.put(owner.getUUID(), now + sec(5.0));
        ArenaStatuses.apply(owner, owner, "slow_immune", 1, 100, 1, "", 1, false, now);
        double as = 0.25 + (rank - 1) * 0.075;
        for (ServerPlayer ally : alliesInRadius(owner, owner.position(), 5.0, true)) {
            ArenaStatuses.apply(owner, ally, "attack_haste", as, 100, 1, "", 1, false, now);
        }
        EngineV2VisualEvents.area(owner, "camel_rally_burst", owner.position(), 5.0, 18);
        EngineV2VisualEvents.on(owner, owner, "camel_sandstorm", owner.position(), new Vec3(5.0, 0, 0), 100);
        CombatSounds.skillById(owner, id, "release", owner.position());
        return true;
    }

    // =========================================================================
    // Tick, Damage, Intercept & Global Hooks
    // =========================================================================
    static void tickPlayer(ServerPlayer owner, ArenaSkills skills, long now) {
        String hero = ArenaServer.heroId(owner);
        switch (hero) {
            case "spider_jockey" -> tickJockey(owner, now);
            case "giant" -> tickGiant(owner, now);
            case "breeze" -> {
                BreezeState b = BREEZES.get(owner.getUUID());
                if (b != null && b.wallUntil > 0 && now >= b.wallUntil) fireBreezeWindBeam(owner, b, "w", null, now);
            }
            case "elder_guardian" -> tickElder(owner, now);
            case "iron_golem" -> tickGolem(owner, now);
            case "zombie_villager" -> tickVillager(owner, now);
            case "zombie_horse" -> tickHorse(owner, now);
            case "mutant_zombie" -> tickMutant(owner, now);
            case "zoglin" -> tickZoglin(owner, now);
            case "skeleton_horse_rider" -> tickRider(owner, now);
            case "zombie_nautilus" -> tickNautilus(owner, now);
            case "wither_skeleton" -> tickWitherParry(owner, now);
            case "magma_cube" -> tickMagma(owner, now);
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
        if (j.dismounted) {
            // Keep dismount status perpetually active until remounted so the spider mount model never reappears prematurely!
            if (now % sec(2.0) == 0 || !ArenaStatuses.hasFrom(owner, STATUS_JOCKEY_DISMOUNT, owner)) {
                ArenaStatuses.apply(owner, owner, STATUS_JOCKEY_DISMOUNT, 1, 120, 1, "", 1, true, now);
            }
        } else if (j.mountHp < j.maxMountHp && now - j.lastMountHurtAt > sec(5.5) && now % sec(0.5) == 0) {
            j.mountHp = Math.min(j.maxMountHp, j.mountHp + j.maxMountHp * 0.025);
        }
        if (j.perchUntil > now && now >= j.perchArmedAt && j.perchOrigin != null
                && distSqr(owner, owner.position(), j.perchOrigin) > 3.10 * 3.10) {
            // Player stepped off the Silk Watchtower Canopy — end bonus range, remaining shots, haste & platform cleanly!
            EngineV2VisualEvents.end(owner, "jockey_perch_nest", j.perchOrigin);
            EngineV2VisualEvents.end(owner, "jockey_perch_elevated", owner.position());
            j.perchUntil = 0;
            j.perchShots = 0;
            j.perchOrigin = null;
            ArenaStatuses.releaseLease(owner, "jockey_perch_haste", 0, now);
            ArenaServer.sync(owner);
        } else if (j.perchUntil > 0 && now >= j.perchUntil && j.perchShots > 0) {
            j.perchShots = 0;
            j.perchOrigin = null;
            ArenaServer.sync(owner);
        }
        if (j.swingUntil > now && j.swingAnchor != null) {
            double angStep = EngineClock.perLegacyTickToEngine(0.132) * (j.swingSign == 0 ? 1 : j.swingSign);
            j.swingAngle += angStep;
            Vec3 next = new Vec3(j.swingAnchor.x + Math.cos(j.swingAngle) * j.swingRadius,
                    owner.getY(), j.swingAnchor.z + Math.sin(j.swingAngle) * j.swingRadius);
            boolean hitHeroObstacle = !enemiesInRadius(owner, next, 0.95).stream()
                    .filter(e -> e instanceof ServerPlayer).toList().isEmpty();
            if (!hitHeroObstacle && ServerMotion.canPlace(owner, next)) {
                ServerMotion.commitCarried(owner, next, Vec3.ZERO);
                if (now >= j.nextSwingVfx) {
                    j.nextSwingVfx = now + Math.max(1, toEngine(1));
                    EngineV2VisualEvents.beam(owner, "jockey_web_line",
                            next.add(0, 1.05, 0), j.swingAnchor.add(0, 0.92, 0), 3);
                    if (j.lastSwingPos != null && j.lastSwingPos.distanceToSqr(next) > 0.05) {
                        EngineV2VisualEvents.beam(owner, "jockey_swing_arc",
                                j.lastSwingPos.add(0, 0.28, 0), next.add(0, 0.28, 0), 14);
                    }
                    j.lastSwingPos = next;
                }
            } else {
                j.swingUntil = 0;
                if (j.swingGroundStake) EngineV2VisualEvents.end(owner, "jockey_anchor_stake", j.swingAnchor);
            }
            if (now >= j.nextAutoArrow) {
                j.nextAutoArrow = now + sec(0.25);
                // Prioritize enemy heroes within 7.8m, falling back to nearest hostile target!
                LivingEntity target = enemiesInRadius(owner, owner.position(), 7.8).stream()
                        .min(Comparator.<LivingEntity, Boolean>comparing(e -> !(e instanceof ServerPlayer))
                                .thenComparingDouble(e -> distSqr(owner, owner.position(), e.position())))
                        .orElse(null);
                if (target != null) {
                    double qDmg = 26 + (j.qRank - 1) * 9 + ad(owner) * 0.32;
                    ArenaServer.damage(owner, target, qDmg, "physical_projectile", false, "shaft");
                    EngineV2VisualEvents.beam(owner, "jockey_arrow", owner.getEyePosition(), target.getBoundingBox().getCenter(), 5);
                }
            }
        }
        if (j.huntUntil > now && j.huntStart != null && now % sec(0.25) == 0) {
            for (LivingEntity e : enemiesOnLine(owner, j.huntStart, j.huntEnd, 2.25)) {
                ArenaStatuses.apply(owner, e, "slow", 0.28, 16, 1, "", 1, false, now);
                ArenaStatuses.apply(owner, e, RevealMark.KEY, 1, 16, 1, "", 1, false, now);
            }
            // Refresh domain Move Speed & Attack Speed while Spider Jockey fights inside (or within 1.2m of) the web corridor!
            Vec3 seg = j.huntEnd.subtract(j.huntStart).multiply(1, 0, 1);
            double segLenSq = Math.max(1e-4, seg.lengthSqr());
            double proj = Math.clamp(owner.position().subtract(j.huntStart).multiply(1, 0, 1).dot(seg) / segLenSq, 0.0, 1.0);
            Vec3 closest = j.huntStart.add(seg.scale(proj));
            if (distSqr(owner, owner.position(), closest) <= 2.65 * 2.65) {
                ArenaStatuses.apply(owner, owner, "haste", 0.30 + (j.huntRank - 1) * 0.08, 18, 1, "", 1, false, now);
                ArenaStatuses.apply(owner, owner, "attack_haste", 0.25 + (j.huntRank - 1) * 0.10, 18, 1, "", 1, false, now);
            }
        }
    }

    private static void tickGiant(ServerPlayer owner, long now) {
        GiantState g = GIANTS.get(owner.getUUID());
        if (g == null || g.quakeAt <= 0 || now < g.quakeAt) return;
        g.quakeAt = 0;
        Vec3 at = owner.position();
        EngineV2VisualEvents.area(owner, "giant_quake", at, 5.2, 20);
        CombatSounds.skillById(owner, "r", "impact", at);
        ArenaFields.breakWallsInRadius(owner, at, 5.2);
        for (LivingEntity enemy : enemiesInRadius(owner, at, 5.2)) {
            boolean inner = distSqr(owner, at, enemy.position()) <= 2.6 * 2.6;
            ArenaServer.damage(owner, enemy, inner ? g.quakeDmg : g.quakeDmg * 0.75, "physical", false, "r");
            if (inner) ArenaStatuses.apply(owner, enemy, "airborne", 0.65, 22, 1, "", 1, false, now);
            else ArenaStatuses.apply(owner, enemy, "grounded", 1, 36, 1, "", 1, false, now);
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
            EngineV2VisualEvents.area(owner, "golem_drop_land", at, 4.5, 18);
            for (LivingEntity enemy : enemiesInRadius(owner, at, 4.5)) {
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
            int before = v.emeralds;
            v.emeralds = Math.min(10, v.emeralds + 1);
            if (v.emeralds > before) ArenaSkills.confirmedPassive(owner, owner, now, true);
        }
        if (v.tetherTarget != null) {
            if (!liveEnemy(owner, v.tetherTarget) || distSqr(owner, owner.position(), v.tetherTarget.position()) > 9.2 * 9.2) {
                v.tetherTarget = null;
                EngineV2VisualEvents.on(owner, owner, "villager_tether_live", owner.position(), Vec3.ZERO, 0);
            } else if (now >= v.tetherSnapAt) {
                LivingEntity t = v.tetherTarget;
                v.tetherTarget = null;
                EngineV2VisualEvents.on(owner, owner, "villager_tether_live", owner.position(), Vec3.ZERO, 0);
                // The initial contact already dealt the spell's damage. A sustained tether
                // only roots the victim and shields one nearby ally at the snap.
                ArenaStatuses.apply(owner, t, "root", 1, 22, 1, "", 1, false, now);
                var ally = alliesInRadius(owner, owner.position(), 6.0, true).stream()
                        .min(Comparator.<ServerPlayer, Boolean>comparing(a -> a == owner)
                                .thenComparingDouble(a -> EngineV2SpatialAnchors.pointSegmentDistSqr(
                                        a.position(), owner.position(), t.position()))).orElse(null);
                if (ally != null) ArenaStatuses.shield(owner, ally, 70 + ap(owner) * 0.35, 50, "timed", 0, 1,
                        now, "e", "", "universal", "replace", false, false);
            }
        }
    }

    private static void tickHorse(ServerPlayer owner, long now) {
        if (ArenaStatuses.has(owner, "break_passive")) return;
        HorseState h = horse(owner);
        h.hoofs.removeIf(node -> node.until <= now);
        Vec3 cur = owner.position();
        if (h.lastTrailPos == null || cur.subtract(h.lastTrailPos).horizontalDistanceSqr() >= 1.15 * 1.15) {
            Vec3 stepDir = h.lastTrailPos == null ? aimDir(owner, null)
                    : cur.subtract(h.lastTrailPos).multiply(1, 0, 1).normalize();
            h.lastTrailPos = cur;
            h.hoofs.add(new HoofNode(cur, stepDir, now + sec(2.0)));
            EngineV2VisualEvents.area(owner, "horse_hoofprint", cur.add(0, 0.04, 0), HOOF_RADIUS, 40);
        }
        if (now % sec(0.35) == 0) {
            for (ServerPlayer ally : alliesInRadius(owner, cur, 10.0, false)) {
                boolean onTrail = distSqr(owner, cur, ally.position()) <= 4.5 * 4.5;
                if (!onTrail) {
                    for (HoofNode node : h.hoofs) {
                        if (distSqr(owner, node.pos, ally.position()) <= HOOF_RADIUS * HOOF_RADIUS) { onTrail = true; break; }
                    }
                }
                if (onTrail) {
                    ArenaStatuses.apply(owner, ally, "haste", 0.12 + lv(owner) * 0.003, 20, 1, "", 1, true, now);
                }
            }
        }
    }

    private static void tickZoglin(ServerPlayer owner, long now) {
        ZoglinState z = zoglin(owner);
        // Surface missing-HP healing amplification as live buff badge above skill bar!
        if (now % sec(0.4) == 0 && !ArenaStatuses.has(owner, "break_passive")) {
            double missingRatio = Math.clamp(1.0 - owner.getHealth() / Math.max(1.0, owner.getMaxHealth()), 0, 1);
            int ampPct = (int) Math.round(45.0 * missingRatio);
            if (ampPct > 0) {
                // This is an absolute percentage, so each sample replaces the previous reading.
                ArenaStatuses.apply(owner, owner, "zoglin_crimson_curse_v23", ampPct * 0.01, 20,
                        ampPct, "zoglin_crimson_meter", 1, true, now);
            } else {
                ArenaStatuses.remove(owner, "zoglin_crimson_curse_v23");
            }
        }
        if (z.frenzyUntil > now && now % sec(0.15) == 0) {
            LivingEntity target = zoglinForcedTarget(owner);
            if (target != null) {
                Vec3 dir = target.position().subtract(owner.position()).multiply(1, 0, 1);
                if (dir.lengthSqr() > 1.5) ServerMotion.steer(owner, dir.normalize(), 0.24);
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
        if (r.chargeUntil > now && now % sec(0.25) == 0) {
            double frac = Math.clamp((now - r.chargeStart) / (double) Math.max(1, r.chargeUntil - r.chargeStart), 0, 1);
            ArenaStatuses.apply(owner, owner, "haste", 0.25 + 0.50 * frac, 10, 1, "rider_charge_ms", 1, false, now);
        }
    }

    static void blockedControl(LivingEntity target, long now) {
        if (!(target instanceof ServerPlayer) || WITHER_PARRIES.isEmpty()) return;
        var state = WITHER_PARRIES.get(target.getUUID());
        if (state != null) state.rejectControl(now);
    }

    private static void tickWitherParry(ServerPlayer owner, long now) {
        WitherParryState st = WITHER_PARRIES.get(owner.getUUID());
        if (st == null || st.guarding(now)) return;
        WITHER_PARRIES.remove(owner.getUUID());
        // Always erupt straight from Wither Skeleton's LIVE facing & position so blade and slash align 1:1!
        Vec3 liveDir = aimDir(owner, null);
        Vec3 dir = liveDir.horizontalDistanceSqr() > 1e-4 ? liveDir : (st.dir != null ? st.dir : new Vec3(0, 0, 1));
        Vec3 start = owner.position().add(0, 0.95, 0);
        Vec3 line = dir.scale(4.2);
        Vec3 end = start.add(line);
        EngineV2VisualEvents.beam(owner, "wither_riposte", start, end, 12);
        CombatSounds.skillById(owner, st.skillId, "impact", end);
        boolean hitAny = false;
        for (LivingEntity enemy : enemiesOnLine(owner, owner.position(), owner.position().add(line), SkillShapeGeometry.WITHER_RIPOSTE_RADIUS)) {
            if (ArenaServer.damage(owner, enemy, st.dmg, "physical", false, st.skillId)) {
                hitAny = true;
                EngineV2VisualEvents.areaDir(owner, "wither_riposte_hit",
                        enemy.position().add(0, enemy.getBbHeight() * 0.55, 0), dir, 5);
                ArenaStatuses.apply(owner, enemy, "duelist_focus_v18", 0.16, 60, 1, "", 1, false, now);
                if (st.blockedCc) ArenaStatuses.apply(owner, enemy, "stun", 1, 19, 1, "", 1, false, now);
            }
        }
        if (hitAny || st.blockedCc) {
            ArenaStatuses.apply(owner, owner, "haste", 0.30, 35, 1, "", 1, false, now);
        }
    }

    static LivingEntity zoglinForcedTarget(ServerPlayer owner) {
        if (owner == null || !"zoglin".equals(ArenaServer.heroId(owner))) return null;
        ZoglinState z = ZOGLINS.get(owner.getUUID());
        long now = ArenaServer.now(owner);
        if (z == null || z.frenzyUntil <= now) return null;
        if (z.frenzyTarget != null) {
            for (LivingEntity e : enemiesInRadius(owner, owner.position(), 10.5)) {
                if (e.getUUID().equals(z.frenzyTarget) && e.isAlive()) return e;
            }
        }
        return nearestEnemy(owner, owner.position(), 10.0);
    }

    private static void tickMagma(ServerPlayer owner, long now) {
        MagmaBounceState mb = MAGMA_BOUNCES.get(owner.getUUID());
        if (mb == null || mb.bouncesLeft <= 0 || now < mb.nextBounceAt) return;
        mb.bouncesLeft--;
        mb.nextBounceAt = now + sec(0.75);
        Vec3 from = owner.position();
        Vec3 hopDir = aimDir(owner, null);
        Vec3 targetHop = findFloorSpot(owner, from.add(hopDir.scale(2.8)), from);
        boolean[] slamDone = {false};
        ServerMotion.DashStep onSlam = (at, arrived) -> {
            if (!arrived || slamDone[0]) return;
            slamDone[0] = true;
            long tickNow = ArenaServer.now(owner);
            EngineV2VisualEvents.area(owner, "magma_bounce", at, 3.8, 18);
            CombatSounds.skillById(owner, mb.skillId, "impact", at);
            for (LivingEntity enemy : enemiesInRadius(owner, at, 3.8)) {
                if (!ArenaServer.damage(owner, enemy, mb.dmg, "magic", false, mb.skillId)
                        || !liveEnemy(owner, enemy)) continue;
                ArenaStatuses.apply(owner, enemy, "ignite", 16 + lv(owner) * 2.0, 50, 1, "", 1, false, tickNow);
                if (mb.knockedUp.add(enemy.getUUID())) {
                    ArenaStatuses.apply(owner, enemy, "airborne", 0.50, 15, 1, "", 1, false, tickNow);
                } else {
                    ArenaStatuses.apply(owner, enemy, "slow", 0.40, 26, 1, "", 1, false, tickNow);
                }
            }
        };
        if (!ServerMotion.wallFlight(owner, targetHop, 7, 1.35f, 0, onSlam)) {
            onSlam.moved(from, true);
        }
        if (mb.bouncesLeft <= 0) MAGMA_BOUNCES.remove(owner.getUUID());
    }

    private static void tickNautilus(ServerPlayer owner, long now) {
        NautilusState n = nautilus(owner);
        if (!n.riptides.isEmpty()) {
            for (var it = n.riptides.iterator(); it.hasNext();) {
                PendingRiptide rip = it.next();
                if (now < rip.fireAt) continue;
                it.remove();
                double r = 2.2 + rip.wave * 1.4;
                EngineV2VisualEvents.area(owner, "nautilus_riptide", rip.origin, r, 10);
                CombatSounds.skillById(owner, "e", "impact", rip.origin);
                for (LivingEntity enemy : enemiesInRadius(owner, rip.origin, r)) {
                    if (!rip.hits.hit(enemy.getUUID(), rip.dmg, 0.50,
                            damage -> ArenaServer.damage(owner, enemy, damage, "magic", false, "e"))) continue;
                    ArenaStatuses.apply(owner, enemy, "slow", 0.34, 30, 1, "", 1, false, now);
                }
            }
        }
        if (n.rollUntil > now) {
            LivingEntity hit = enemiesInRadius(owner, owner.position(), ROLL_RADIUS).stream()
                    .filter(EngineV2Mechanics::heroTarget).findFirst().orElse(null);
            if (hit != null) {
                n.rollUntil = 0;
                EngineV2VisualEvents.on(owner, owner, "nautilus_roll", owner.position(), Vec3.ZERO, 0);
                ArenaServer.damage(owner, hit, n.rollDmg, "magic", false, "w");
                ArenaStatuses.apply(owner, hit, "airborne", 0.45, 10, 1, "", 1, false, now);
                CombatSounds.skillById(owner, "w", "impact", hit.position());
            }
        }
        if (n.depthTarget != null) {
            if (n.depthUntil <= now || !liveEnemy(owner, n.depthTarget)) {
                EngineV2VisualEvents.on(owner, n.depthTarget, "nautilus_depth_lock", n.depthTarget.position(), Vec3.ZERO, 0);
                n.depthTarget = null;
                return;
            }
            Vec3 to = n.depthTarget.position().subtract(n.depthPos).multiply(1, 0, 1);
            double step = EngineClock.perLegacyTickToEngine(0.62);
            if (to.length() <= step + 0.85) {
                LivingEntity main = n.depthTarget;
                n.depthTarget = null;
                EngineV2VisualEvents.on(owner, main, "nautilus_depth_lock", main.position(), Vec3.ZERO, 0);
                double radius = 2.6;
                EngineV2VisualEvents.area(owner, "nautilus_geyser", main.position(), radius, 22);
                CombatSounds.skillById(owner, "r", "impact", main.position());
                for (LivingEntity enemy : enemiesInRadius(owner, main.position(), radius)) {
                    ArenaServer.damage(owner, enemy, enemy == main ? n.depthDmg : n.depthDmg * 0.80, "magic", false, "r");
                    ArenaStatuses.apply(owner, enemy, "airborne", 0.65, 22, 1, "", 1, false, now);
                    ArenaStatuses.apply(owner, enemy, "stun", 1, 22, 1, "", 1, false, now);
                }
            } else {
                Vec3 next = n.depthPos.add(to.normalize().scale(step));
                if (now >= n.nextDepthTrailAt) {
                    n.nextDepthTrailAt = now + toEngine(3);
                    EngineV2VisualEvents.area(owner, "nautilus_depth_trail", next, 1.35, 12);
                    EngineV2VisualEvents.on(owner, n.depthTarget, "nautilus_depth_lock", n.depthTarget.position(), new Vec3(1.5, 0, 0), 16);
                }
                for (LivingEntity e : enemiesOnLine(owner, n.depthPos, next, 1.35)) {
                    if (e != n.depthTarget && n.depthHit.add(e.getUUID())) {
                        ArenaServer.damage(owner, e, n.depthDmg * 0.65, "magic", false, "r");
                        ArenaStatuses.apply(owner, e, "airborne", 0.40, 12, 1, "", 1, false, now);
                        EngineV2VisualEvents.area(owner, "nautilus_depth_trail", e.position(), 1.55, 12);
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
            boolean enters = EngineV2SpatialAnchors.pointSegmentDistSqr(golem.position(), from, to) <= DOME_RADIUS * DOME_RADIUS;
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
                    && distSqr(giant, giant.position(), target.position()) <= DOOR_RADIUS * DOOR_RADIUS)) {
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
            if (EngineV2SpatialAnchors.pointSegmentDistSqr(b.wallPos, incomingOrigin, target.position()) <= WINDWALL_RADIUS * WINDWALL_RADIUS) {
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

    static boolean guarding(LivingEntity target) {
        if (!(target instanceof ServerPlayer) || WITHER_PARRIES.isEmpty()) return false;
        var state = WITHER_PARRIES.get(target.getUUID());
        return state != null && state.guarding(ArenaServer.now(target));
    }
    static double modifyIncomingDamage(LivingEntity source, LivingEntity target, double amount,
                                       String kind, boolean projectile, boolean periodic, String skill) {
        long now = ArenaServer.now(target);
        // 0. Parry blocks damage, but only a rejected enemy control can empower the riposte.
        if (guarding(target)) return 0;
        // 1. Spider Jockey Split Mount HP absorbs incoming damage BEFORE rider HP!
        if (target instanceof ServerPlayer defender && "spider_jockey".equals(ArenaServer.heroId(defender))
                && !ArenaStatuses.has(defender, "break_passive")) {
            JockeyState j = jockey(defender);
            if (!j.dismounted && j.mountHp > 0) {
                j.lastMountHurtAt = now;
                if (amount < j.mountHp) {
                    j.mountHp -= amount;
                    return 0;
                }
                // Excess damage on dismount is clamped cleanly (Kled rule: dismount absorbs the overkill blow!)
                if (j.swingUntil > now && j.swingGroundStake && j.swingAnchor != null) {
                    EngineV2VisualEvents.end(defender, "jockey_anchor_stake", j.swingAnchor);
                }
                if (j.perchOrigin != null) {
                    EngineV2VisualEvents.end(defender, "jockey_perch_nest", j.perchOrigin);
                }
                j.swingUntil = 0;
                j.perchUntil = 0;
                j.perchShots = 0;
                j.perchOrigin = null;
                j.mountHp = 0;
                j.dismounted = true;
                j.courage = 0;
                j.remountReadyAt = now + sec(2.0);
                ArenaStatuses.releaseLease(defender, "jockey_perch_haste", 0, now);
                ArenaStatuses.apply(defender, defender, STATUS_JOCKEY_DISMOUNT, 1, 200, 1, "", 1, true, now);
                ArenaServer.sync(defender);
                EngineV2VisualEvents.area(defender, "jockey_dismount", defender.position(), 2.1, 18);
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
                    if (amount > 0) ArenaSkills.confirmedPassive(giant, ally, now, false);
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
                    if (alliedHero(caster, victim)) {
                        entry.getValue().bailoutAllies.remove(victim.getUUID());
                        EngineV2VisualEvents.on(caster, victim, "villager_bailout", victim.position(), Vec3.ZERO, 0);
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
            boolean onFoot = j.dismounted;
            int courage = heroTarget(target) ? 15 : 5;
            if (j.perchUntil > now && j.perchShots > 0) {
                j.perchShots--;
                if (onFoot) {
                    courage += 10;
                } else if (ArenaServer.riderDamage(source, target,
                        24 + (j.perchRank - 1) * 12 + bonusAd(source) * 0.28, "physical", "shove")) {
                    ArenaStatuses.apply(source, target, "armor_break", 14, 60, 1, "", 1, false, now);
                }
                if (j.perchShots == 0) {
                    if (j.perchOrigin != null) EngineV2VisualEvents.end(source, "jockey_perch_nest", j.perchOrigin);
                    j.perchOrigin = null;
                    ArenaServer.sync(source);
                }
            }
            // A shot that finishes remounting was still fired on foot.
            if (onFoot) addJockeyCourage(source, j, courage, now);
            else if (j.huntUntil > now) {
                j.huntShotCount++;
                if (huntBite(critical, j.huntShotCount, distSqr(source, source.position(), target.position()))) {
                    double biteDmg = 30 + (j.huntRank - 1) * 15 + ad(source) * 0.25;
                    ArenaServer.riderDamage(source, target, biteDmg, "magic", "palisade");
                    EngineV2VisualEvents.beam(source, "jockey_web_line",
                            source.position().add(0, 0.55, 0), target.getBoundingBox().getCenter(), 5);
                }
            }
        }
        // Skeleton Horse Rider E Devastating Charge empowered lunge basic attack!
        if ("skeleton_horse_rider".equals(hero) && basic) {
            RiderState r = RIDERS.get(source.getUUID());
            if (r != null && r.chargeUntil > now) {
                double frac = Math.clamp((now - r.chargeStart) / (double) Math.max(1, r.chargeUntil - r.chargeStart), 0, 1);
                r.chargeUntil = 0;
                double base = (55 + (r.chargeRank - 1) * 25) * (1.0 + frac) + bonusAd(source) * (0.60 + 0.60 * frac);
                if (ArenaServer.riderDamage(source, target, base, "physical", "sidestep") && liveEnemy(source, target)) {
                    int stunTicks = (int) Math.round(10 + 8 * frac);
                    ArenaStatuses.apply(source, target, "stun", 1, stunTicks, 1, "", 1, false, now);
                    Vec3 pushDir = target.position().subtract(source.position()).multiply(1, 0, 1);
                    if (pushDir.lengthSqr() > 0.04 && ArenaStatuses.canDisplace(target)) {
                        ServerMotion.grab(source, target, target.position().add(pushDir.normalize().scale(1.8 + frac)), 6);
                    }
                    EngineV2VisualEvents.area(source, "rider_charge_hit", target.position(), 2.2, 12);
                }
            }
        }
        // Breeze passive Wind Blade on basic attack
        if ("breeze".equals(hero) && basic) {
            BreezeState b = BREEZES.get(source.getUUID());
            if (b != null && b.windBladeUntil > now) {
                b.windBladeUntil = 0;
                if (!ArenaStatuses.has(source, "break_passive") && ArenaServer.riderDamage(source, target,
                        22 + 5.0 * lv(source) + ap(source) * 0.28, "magic", "passive"))
                    ArenaServer.resource(source, 8);
            }
        }
        // Elder Guardian Mining Fatigue on skill hit or when basic-attacked
        if ("elder_guardian".equals(hero) && !basic && skill != null && !ArenaStatuses.has(source, "break_passive")) {
            ArenaStatuses.apply(source, target, STATUS_ELDER_FATIGUE, 0.28, 50, 1, "", 1, true, now);
        }
        if (target instanceof ServerPlayer defender && "elder_guardian".equals(ArenaServer.heroId(defender)) && basic
                && !ArenaStatuses.has(defender, "break_passive")) {
            ArenaStatuses.apply(defender, source, STATUS_ELDER_FATIGUE, 0.28, 50, 1, "", 1, true, now);
        }
        // Killer Rabbit Artery Vital on basic attack
        if ("killer_rabbit".equals(hero) && basic) checkAndProcVital(source, target, now);
        // Vindicator 5-stack Bleed -> Blood Fury
        if ("vindicator".equals(hero)) vindicatorBleed(source, target, basic, skill, now);
        // Zoglin passive 5-stack crimson bleed + W frenzy 50% AoE cleave!
        if ("zoglin".equals(hero)) {
            ZoglinState z = ZOGLINS.get(source.getUUID());
            boolean frenzy = z != null && z.frenzyUntil > now;
            if (crimsonBleed(basic, skill) && liveEnemy(source, target) && !ArenaStatuses.has(source, "break_passive"))
                ArenaStatuses.apply(source, target, "zoglin_bleed_v23", 0, 0, 1, "", 1, true, now);
            double heal = throatRipHeal(basic, skill, frenzy, dealt);
            if (heal > 0) ArenaServer.heal(source, source, heal);
            if (basic && frenzy) {
                for (LivingEntity cleave : enemiesInRadius(source, target.position(), 2.6)) {
                    if (cleave != target) ArenaServer.riderDamage(source, cleave, dealt * 0.50, "physical", "w");
                }
            }
        }
        // Zombie Nautilus Passive (Rebalanced: 9.0s per-target ICD, 0.50s root, 8 + 2.5*lv bonus damage)
        if ("zombie_nautilus".equals(hero) && basic && !ArenaStatuses.has(source, "break_passive")) {
            NautilusState n = nautilus(source);
            if (n.rootIcd.getOrDefault(target.getUUID(), 0L) <= now
                    && ArenaServer.riderDamage(source, target, 8 + 2.5 * lv(source), "physical", "passive")) {
                n.rootIcd.put(target.getUUID(), now + sec(9.0));
                ArenaStatuses.apply(source, target, "root", 1, 10, 1, "", 1, true, now);
            }
        }
        // Piglin Brute R Ragnarok extension on basic attack vs hero
        if ("piglin_brute".equals(hero) && basic && heroTarget(target)) {
            BruteState b = BRUTES.get(source.getUUID());
            if (b != null && b.ragnarokUntil > now) {
                b.ragnarokUntil = Math.min(b.ragnarokCapUntil, b.ragnarokUntil + sec(0.6));
                int remLegacy = Math.max(2, (int) EngineClock.engineTicksToLegacy(b.ragnarokUntil - now));
                ArenaStatuses.apply(source, source, "cc_immune", 1, remLegacy, 1, "", 1, false, now);
                EngineV2VisualEvents.on(source,source,"brute_ragnarok",source.position(),Vec3.ZERO,remLegacy);
            }
        }
        // Mutant Zombie post-death berserk 7% max HP on-hit
        if ("mutant_zombie".equals(hero) && basic && MUTANT_REVENGE.getOrDefault(source.getUUID(), 0L) > now) {
            ArenaServer.riderDamage(source, target, Math.min(180.0, target.getMaxHealth() * 0.07), "physical", "frenzy");
        }
    }

    // The ring responds to damage taken, including periodic damage, independently of on-hit procs.
    static void healRiders(LivingEntity target, double dealt, long now) {
        if (!RIDERS.isEmpty()) {
            for (var entry : RIDERS.entrySet()) {
                RiderState r = entry.getValue();
                if (r.ringUntil <= now) continue;
                var rider = target.level().getServer().getPlayerList().getPlayer(entry.getKey());
                if (rider != null && available(rider) && ArenaServer.hostilePair(rider, target)
                        && distSqr(rider, rider.position(), target.position()) <= 4.0 * 4.0) {
                    ArenaServer.heal(rider, rider, dealt * (heroTarget(target) ? 0.22 : 0.08));
                }
            }
        }
    }

    static void onEntityDeath(LivingEntity dead, DamageSource source) {
        if (!(dead instanceof ServerPlayer) || !(source.getEntity() instanceof ServerPlayer killer)
                || !ArenaServer.hostilePair(killer, dead)) return;
        long now = ArenaServer.now(killer);
        // Zombie Villager Bailout Burn takedown revives ally at 28% HP!
        BailoutBurn burn = BAILOUT_BURNS.remove(killer.getUUID());
        if (burn != null && killer.isAlive()) {
            ArenaStatuses.remove(killer, STATUS_BAILOUT_BURN);
            EngineV2VisualEvents.on(burn.caster, killer, "villager_bailout_burn", killer.position(), Vec3.ZERO, 0);
            killer.setHealth((float) Math.max(1.0, killer.getMaxHealth() * 0.28));
            VillagerState v = villager(burn.caster);
            int before = v.emeralds;
            v.emeralds = Math.min(10, v.emeralds + 2);
            if (v.emeralds > before && "zombie_villager".equals(ArenaServer.heroId(burn.caster)))
                ArenaSkills.confirmedPassive(burn.caster, burn.caster, ArenaServer.now(burn.caster), true);
            EngineV2VisualEvents.area(burn.caster, "villager_bailout_revive", killer.position(), 2.4, 20);
            CombatSounds.skillById(burn.caster, "w", "impact", killer.position());
        }
        // Zoglin passive: heal 8% missing HP on enemy hero takedown!
        if ("zoglin".equals(ArenaServer.heroId(killer)) && killer.isAlive() && !ArenaStatuses.has(killer, "break_passive")) {
            double missing = Math.max(0, killer.getMaxHealth() - killer.getHealth());
            if (missing > 1) {
                float before = killer.getHealth();
                ArenaServer.heal(killer, killer, missing * 0.08);
                if (killer.getHealth() > before) ArenaSkills.confirmedPassive(killer, killer, now, false);
            }
        }
        // Villager kill/assist emerald gain
        if ("zombie_villager".equals(ArenaServer.heroId(killer)) && (burn == null || burn.caster != killer)) {
            VillagerState v = villager(killer);
            int before = v.emeralds;
            v.emeralds = Math.min(10, v.emeralds + 2);
            if (v.emeralds > before) ArenaSkills.confirmedPassive(killer, killer, now, true);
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
        if ("vindicator".equals(hero) && "attack_damage".equals(key)
                && ArenaStatuses.hasFrom(owner, STATUS_VIND_FURY, owner))
            return VindicatorRules.furyAttackDamage(lv(owner));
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
        if (ArenaStatuses.stacks(owner, STATUS_MASTERWORK) > 0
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
        for (var entry : JOCKEYS.entrySet()) {
            JockeyState j = entry.getValue();
            if (j.dismounted || j.perchOrigin == null) continue;
            var p = room.level().getServer().getPlayerList().getPlayer(entry.getKey());
            if (p != null && room.side(p) == side && j.perchUntil > ArenaServer.now(p)
                    && j.perchOrigin.subtract(point).horizontalDistanceSqr() <= 10.0 * 10.0) return true;
        }
        return false;
    }

    public static boolean isJockeyPerched(ServerPlayer owner) {
        if (owner == null || !"spider_jockey".equals(ArenaServer.heroId(owner))) return false;
        JockeyState j = JOCKEYS.get(owner.getUUID());
        return j != null && !j.dismounted && j.perchOrigin != null
                && j.perchUntil > ArenaServer.now(owner) && j.perchShots > 0;
    }

    static boolean recastAvailable(ServerPlayer owner, String skillId, long now) {
        return switch (ArenaServer.heroId(owner)) {
            case "giant" -> {
                GiantState g = GIANTS.get(owner.getUUID());
                yield !"q".equals(skillId) || (g != null && g.ridgeUntil > now);
            }
            case "breeze" -> {
                BreezeState b = BREEZES.get(owner.getUUID());
                if ("w".equals(skillId)) yield b != null && b.wallUntil > now;
                if ("e".equals(skillId)) yield b != null && b.airDiveRecastUntil > now;
                yield true;
            }
            case "zoglin" -> {
                ZoglinState z = ZOGLINS.get(owner.getUUID());
                yield "w".equals(skillId) && z != null && z.frenzyUntil > now;
            }
            case "hoglin" -> !"r".equals(skillId) || HOGLIN_R_RECAST.getOrDefault(owner.getUUID(), 0L) > now;
            case "camel_husk" -> !"r".equals(skillId) || CAMEL_R_WINDOW.getOrDefault(owner.getUUID(), 0L) > now;
            case "spider_jockey" -> {
                JockeyState j = JOCKEYS.get(owner.getUUID());
                yield !"shaft".equals(skillId) || (j != null && j.swingUntil > now);
            }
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
                boolean fury = ArenaStatuses.hasFrom(player, STATUS_VIND_FURY, player);
                resources.add(hudItem("vindicator_fury", fury ? "灾厄血怒（激活）" : "灾厄血怒", "bar",
                        fury ? 1 : 0, 1, fury, "#E84848", "EngineV2.vindicator",
                        fury ? "攻击力 +" + VindicatorRules.furyAttackDamage(lv(player)) + "，施加流血时直接叠满 5 层。"
                                : "对英雄叠满 5 层流血或用断头誓约击杀英雄，触发 5 秒血怒。",
                        "自身施加的每层流血使断头誓约伤害提高 15%，最多提高 75%。"));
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
        for (var state : VILLAGERS.values()) state.bailoutAllies.remove(id);
        BAILOUT_BURNS.remove(id);
        HORSES.remove(id);
        MUTANT_REVENGE.remove(id);
        MUTANT_RUSHES.remove(id);
        ZOGLINS.remove(id);
        RABBIT_VITALS.remove(id);
        RIDERS.remove(id);
        NAUTILUSES.remove(id);
        BRUTES.remove(id);
        WITHER_PARRIES.remove(id);
        MAGMA_BOUNCES.remove(id);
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
        MUTANT_RUSHES.clear();
        ZOGLINS.clear();
        RABBIT_VITALS.clear();
        RIDERS.clear();
        NAUTILUSES.clear();
        BRUTES.clear();
        WITHER_PARRIES.clear();
        MAGMA_BOUNCES.clear();
        SLIME_BILLIARD.clear();
        HOGLIN_R_RECAST.clear();
        CAMEL_R_WINDOW.clear();
    }
}
