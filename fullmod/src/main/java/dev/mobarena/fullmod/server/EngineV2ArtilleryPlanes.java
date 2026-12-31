package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.engine.EngineClock;
import java.util.*;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static dev.mobarena.fullmod.server.EngineV2Mechanics.*;

/**
 * Engine V2 Module 2: Long-Range Artillery, Wall-Phasing, Burrow Sonar & Nearsight Darkness Planes.
 * Covers: ghast, silverfish, vex, phantom, warden.
 */
final class EngineV2ArtilleryPlanes {
    // ---- Ghast ----
    private static final class GhastBall {
        Vec3 pos;
        Vec3 dir;
        double rem;
        double dmg;
        boolean returning;
        boolean doubleVolley;
        long until;
        String skillId;
    }
    private record GhastBell(Vec3 pos, double dmg, long until) {}
    static final class GhastArtillery {
        int shotsLeft;
        int shotsFired;
        int streak;
        int rank;
        double maxRange;
        double baseDmg;
        long startedAt;
        long until;
        String skillId;
    }
    record PendingShell(Vec3 at, double dmg, String skillId, long landAt, GhastArtillery volley) {
        // An airborne shell survives the stance. It cannot build or reset a later cast's streak.
        void landed(boolean hitHero) {
            volley.streak = hitHero ? Math.min(3, volley.streak + 1) : 0;
        }
    }
    private static final Map<UUID, GhastBall> GHAST_BALLS = new HashMap<>();
    private static final Map<UUID, GhastBell> GHAST_BELLS = new HashMap<>();
    private static final Map<UUID, GhastArtillery> GHAST_ARTILLERY = new HashMap<>();
    private static final Map<UUID, List<PendingShell>> GHAST_SHELLS = new HashMap<>();
    private static final Map<UUID, Map<UUID, Long>> GHAST_ECHO_ICD = new HashMap<>();

    // ---- Silverfish ----
    private static final Map<UUID, Boolean> BURROWED = new HashMap<>();
    private static final Map<UUID, Long> BURROW_CD = new HashMap<>();
    private static final Map<UUID, Long> SILVERFISH_COMBAT = new HashMap<>();
    private static final Map<UUID, Vec3> SILVERFISH_LAST_POS = new HashMap<>();
    private static final Map<UUID, Long> SILVERFISH_NEXT_TRAIL = new HashMap<>();

    // ---- Vex ----
    static final class VexState {
        boolean wasInWall;
        int wallHealRank;
        long empoweredUntil;
        long perchUntil;
        Vec3 perchDest;
        double perchDmg;
        long riftRecastStart;
        long riftRecastUntil;
        int riftRank;
        final Map<UUID, Long> crimsonMarks = new HashMap<>();
        final Map<UUID, Long> recentDamaged = new HashMap<>();

        int takeWallHeal(boolean inWall) {
            if (!inWall || wasInWall) return 0;
            int rank = wallHealRank;
            wallHealRank = 0;
            return rank;
        }
    }
    private static final Map<UUID, VexState> VEXES = new HashMap<>();

    // ---- Phantom (2-Stage Nocturne R + Forward Glide Wing-Scale Sleep Powder Corridor) ----
    private record PendingSleepMist(Vec3 from, Vec3 to, double halfWidth, int rank, String skillId, long fireAt, boolean snapMarked) {}
    private static final class PhantomState {
        long raidWindowStart;
        long raidWindowUntil;
        int raidRank;
        final List<PendingSleepMist> mists = new ArrayList<>();
    }
    private static final Map<UUID, PhantomState> PHANTOMS = new HashMap<>();
    private static final Map<UUID, Map<UUID, Long>> PHANTOM_PROC_ICD = new HashMap<>();

    // ---- Warden (Sustained Gradually-Expanding Sonic Cataclysm + Progressive Sculk Echo Upgrade) ----
    private static final class WardenSonic {
        final Vec3 origin;
        final Vec3 dir;
        final String skillId;
        final int rank;
        final long startTick;
        final long endTick;
        long nextPulseAt;
        int waveIndex;
        WardenSonic(Vec3 origin, Vec3 dir, String skillId, int rank, long startTick, long endTick) {
            this.origin = origin;
            this.dir = dir;
            this.skillId = skillId;
            this.rank = rank;
            this.startTick = startTick;
            this.endTick = endTick;
            this.nextPulseAt = startTick;
            this.waveIndex = 0;
        }
    }
    private static final Map<UUID, WardenSonic> WARDEN_SONICS = new HashMap<>();

    private static PhantomState phantom(ServerPlayer owner) {
        return PHANTOMS.computeIfAbsent(owner.getUUID(), k -> new PhantomState());
    }

    private EngineV2ArtilleryPlanes() {}

    static boolean executeEffect(ArenaSkills skills, ServerPlayer owner, ArenaSummons summons, String id,
                                 JsonObject e, LivingEntity target, double amount, int rank,
                                 Vec3 center, boolean passive, long now, Vec3 origin) {
        String type = str(e, "type", "");
        return switch (type) {
            case "ghast_pingpong_fireball" -> castGhastQ(owner, id, rank, center, now);
            case "ghast_resonance_bell" -> castGhastW(owner, id, rank, center, now);
            case "ghast_mist_recoil" -> castGhastE(owner, id, rank, center, now);
            case "ghast_artillery_ritual" -> castGhastR(owner, skills, id, rank, center, now);
            case "silverfish_burrow_toggle" -> castSilverfishQOrBurrow(owner, id, e, rank, center, now);
            case "silverfish_mana_void" -> castSilverfishR(owner, id, rank, target, center, now);
            case "vex_spin_slash" -> castVexQ(owner, id, rank, center, now);
            case "vex_wall_phase" -> castVexW(owner, id, rank, now);
            case "vex_blade_perch" -> castVexE(owner, id, rank, center, now);
            case "vex_shadow_infest" -> castVexR(owner, skills, id, rank, target, center, now);
            case "phantom_dusk_glide" -> castPhantomQ(owner, id, rank, center, now);
            case "phantom_sleep_mist" -> castPhantomW(owner, id, rank, center, now);
            case "phantom_nightfall_raid" -> castPhantomR(owner, id, rank, center, now);
            case "warden_darkness_sonic" -> castWardenR(owner, id, rank, center, now);
            default -> false;
        };
    }

    // =========================================================================
    // 1. GHAST: Ping-Pong Fireball, Resonance Bell & Xerath Artillery Stance
    // =========================================================================
    // Reserve the target before any synchronous damage callbacks, but only spend
    // the cooldown and pay a reward when the bonus actually lands.
    static boolean tryBonus(Map<UUID, Long> cooldowns, UUID target, long now, int interval, BooleanSupplier deal) {
        if (cooldowns.getOrDefault(target, 0L) > now) return false;
        cooldowns.put(target, now + interval);
        if (deal.getAsBoolean()) return true;
        cooldowns.remove(target);
        return false;
    }

    private static boolean ghastHit(ServerPlayer owner, LivingEntity victim, double damage, String skillId, long now) {
        boolean echo = !ArenaStatuses.has(owner, "break_passive") && ArenaStatuses.has(victim, "ignite");
        if (!ArenaServer.damage(owner, victim, damage, "magic", false, skillId)) return false;
        if (!echo) return true;
        var icd = GHAST_ECHO_ICD.computeIfAbsent(owner.getUUID(), k -> new HashMap<>());
        int tier = Math.min(3, (lv(owner) - 1) / 5);
        double dmg = 40 + tier * 16 + ap(owner) * 0.32;
        if (!tryBonus(icd, victim.getUUID(), now, sec(4.0),
                () -> ArenaServer.riderDamage(owner, victim, dmg, "magic", skillId))) return true;
        ArenaStatuses.apply(owner, victim, "mr_break", 10 + tier * 3, 60, 1, "", 1, true, now);
        ArenaServer.resource(owner, 8);
        EngineV2VisualEvents.area(owner, "ghast_echo", victim.getBoundingBox().getCenter(), 1.8, 8);
        CombatSounds.heroAt(owner, "passive_proc", victim.position());
        return true;
    }

    private static void checkBellDetonation(ServerPlayer owner, Vec3 blastAt, double extraDmg, String skillId, long now) {
        GhastBell bell = GHAST_BELLS.get(owner.getUUID());
        if (bell == null || bell.until <= now) return;
        if (distSqr(owner, blastAt, bell.pos) <= 3.0 * 3.0) {
            GHAST_BELLS.remove(owner.getUUID());
            EngineV2VisualEvents.area(owner, "ghast_bell_boom", bell.pos, 4.5, 16);
            CombatSounds.skillById(owner, "feint", "impact", bell.pos);
            for (LivingEntity enemy : enemiesInRadius(owner, bell.pos, 4.5)) {
                if (!ghastHit(owner, enemy, bell.dmg + extraDmg * 0.4, skillId, now)) continue;
                ArenaStatuses.apply(owner, enemy, "blind", 1, 20, 1, "", 1, false, now);
            }
        }
    }

    private static boolean castGhastQ(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        GhastBall existing = GHAST_BALLS.get(owner.getUUID());
        if (existing != null && existing.until > now) {
            if (existing.returning && distSqr(owner, owner.position(), existing.pos) <= 4.5 * 4.5) {
                // Double volley return!
                existing.returning = false;
                existing.doubleVolley = true;
                existing.dir = aimDir(owner, center);
                existing.rem = 15.0;
                existing.dmg *= 1.35;
                existing.until = now + sec(1.6);
                EngineV2VisualEvents.beam(owner, "ghast_double_volley", existing.pos, existing.pos.add(existing.dir.scale(14)), 14);
                return true;
            }
            // Early detonate
            detonateGhastBall(owner, existing, now);
            GHAST_BALLS.remove(owner.getUUID());
            return true;
        }
        GhastBall ball = new GhastBall();
        ball.pos = owner.getEyePosition().add(0, -0.15, 0);
        ball.dir = aimDir(owner, center);
        ball.rem = 13.5;
        ball.dmg = 115 + (rank - 1) * 40 + ap(owner) * 0.92;
        ball.until = now + sec(2.0);
        ball.skillId = id;
        GHAST_BALLS.put(owner.getUUID(), ball);
        EngineV2VisualEvents.beam(owner, "ghast_fireball", ball.pos, ball.pos.add(ball.dir.scale(13.5)), 20);
        return true;
    }

    private static void detonateGhastBall(ServerPlayer owner, GhastBall ball, long now) {
        EngineV2VisualEvents.area(owner, "ghast_fireball_boom", ball.pos, 2.3, 12);
        CombatSounds.skillById(owner, ball.skillId, "impact", ball.pos);
        for (LivingEntity enemy : enemiesInRadius(owner, ball.pos, 2.3)) {
            if (!ghastHit(owner, enemy, ball.dmg, ball.skillId, now)) continue;
            ArenaStatuses.apply(owner, enemy, "ignite", 14 + lv(owner) * 2.0, 40, 1, "", 1, false, now);
            if (ball.doubleVolley) ArenaStatuses.apply(owner, enemy, "stun", 1, 18, 1, "", 1, false, now);
        }
        checkBellDetonation(owner, ball.pos, ball.dmg, ball.skillId, now);
    }

    private static boolean castGhastW(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 at = center != null ? clampReach(owner.position(), center, 13.0)
                : owner.position().add(aimDir(owner, null).scale(8.5));
        at = findFloorSpot(owner, at, at).add(0, 0.8, 0);
        double dmg = 85 + (rank - 1) * 30 + ap(owner) * 0.72;
        GHAST_BELLS.put(owner.getUUID(), new GhastBell(at, dmg, now + sec(4.0)));
        EngineV2VisualEvents.area(owner, "ghast_bell", at, 2.6, 80);
        for (LivingEntity enemy : enemiesInRadius(owner, at, 2.6)) {
            if (!ghastHit(owner, enemy, dmg, id, now)) continue;
            ArenaStatuses.apply(owner, enemy, "slow", 0.32, 36, 1, "", 1, false, now);
        }
        return true;
    }

    private static boolean castGhastE(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        double dmg = 55 + (rank - 1) * 20 + ap(owner) * 0.45;
        EngineV2VisualEvents.areaDir(owner, "ghast_mist", owner.position(), dir.scale(4.5), 14);
        for (LivingEntity enemy : enemiesInCone(owner, owner.position(), dir, 4.5, 42.0)) {
            if (!ghastHit(owner, enemy, dmg, id, now)) continue;
            ArenaStatuses.apply(owner, enemy, "slow", 0.40, 30, 1, "", 1, false, now);
        }
        // Recoil backward 3.2m over thin walls!
        Vec3 backDest = findFloorSpot(owner, owner.position().subtract(dir.scale(3.2)), owner.position());
        if (backDest.distanceToSqr(owner.position()) > 0.16) {
            ServerMotion.wallFlight(owner, backDest, 7, 0.45f);
        }
        ArenaStatuses.apply(owner, owner, "haste", 0.20, 24, 1, "", 1, false, now);
        return true;
    }

    private static boolean castGhastR(ServerPlayer owner, ArenaSkills skills, String id, int rank, Vec3 center, long now) {
        GhastArtillery st = GHAST_ARTILLERY.get(owner.getUUID());
        if (st != null && st.until > now && st.shotsLeft > 0) {
            // Fire one long-range delayed mortar shell (distinct from Pillager's fast straight-line R: wider radius, higher damage, 0.75s delayed drop!)
            Vec3 targetAt = center != null ? clampReach(owner.position(), center, st.maxRange)
                    : owner.position().add(aimDir(owner, null).scale(Math.min(st.maxRange, 22.0)));
            targetAt = findFloorSpot(owner, targetAt, targetAt);
            double ramp = 1.0 + Math.min(3, st.streak) * 0.18;
            double dmg = st.baseDmg * ramp;
            GHAST_SHELLS.computeIfAbsent(owner.getUUID(), k -> new ArrayList<>())
                    .add(new PendingShell(targetAt, dmg, id, now + sec(0.75), st));
            st.shotsLeft--;
            st.shotsFired++;
            EngineV2VisualEvents.beam(owner, "ghast_mortar_launch", owner.getEyePosition(), owner.getEyePosition().add(0, 7.5, 0), 10);
            EngineV2VisualEvents.area(owner, "ghast_mortar_warn", targetAt, 2.8, 15);
            if (st.shotsLeft <= 0) {
                endGhastArtillery(owner, skills, false, now);
            } else {
                int remLegacy = Math.max(4, (int) EngineClock.engineTicksToLegacy(st.until - now));
                EngineV2VisualEvents.on(owner, owner, "ghast_artillery_orbs", owner.position(),
                        new Vec3(st.shotsLeft, 2 + st.rank, 0), remLegacy);
            }
            return true;
        }
        GhastArtillery art = new GhastArtillery();
        art.rank = Math.clamp(rank, 1, 3);
        art.shotsLeft = 2 + art.rank; // 3 / 4 / 5 shells
        art.maxRange = 20.0; // Exact 1:1 match with ghast.json area.range (20.0) & ArenaSkills ground clamp!
        art.baseDmg = 145 + (art.rank - 1) * 65 + ap(owner) * 0.72;
        art.startedAt = now;
        art.until = now + sec(9.0);
        art.skillId = id;
        GHAST_ARTILLERY.put(owner.getUUID(), art);
        ArenaStatuses.apply(owner, owner, STATUS_GHAST_ARTILLERY, 1, 180, 1, "", 1, false, now);
        EngineV2VisualEvents.area(owner, "ghast_ritual_stance", owner.position(), 2.8, 180);
        EngineV2VisualEvents.on(owner, owner, "ghast_artillery_orbs", owner.position(),
                new Vec3(art.shotsLeft, 2 + art.rank, 0), 180);
        return true;
    }

    private static void endGhastArtillery(ServerPlayer owner, ArenaSkills skills, boolean refundIfUnused, long now) {
        GhastArtillery art = GHAST_ARTILLERY.remove(owner.getUUID());
        ArenaStatuses.remove(owner, STATUS_GHAST_ARTILLERY);
        EngineV2VisualEvents.on(owner, owner, "ghast_artillery_orbs", owner.position(), Vec3.ZERO, 0);
        if (art != null && refundIfUnused && art.shotsFired == 0 && skills != null) {
            skills.refundCooldown(art.skillId, 0.50, now);
        }
    }

    static void cancelArtillery(ServerPlayer owner, ArenaSkills skills, long now) {
        endGhastArtillery(owner, skills, true, now);
    }

    static boolean fireGhastArtilleryAt(ServerPlayer owner, ArenaSkills skills, Vec3 targetAt, long now) {
        GhastArtillery st = GHAST_ARTILLERY.get(owner.getUUID());
        if (st == null || st.until <= now || st.shotsLeft <= 0) return false;
        return castGhastR(owner, skills, st.skillId != null ? st.skillId : "salvo", st.rank, targetAt, now);
    }

    static boolean artilleryRooted(ServerPlayer owner) {
        GhastArtillery art = GHAST_ARTILLERY.get(owner.getUUID());
        return art != null && art.until > ArenaServer.now(owner);
    }

    // =========================================================================
    // 2. SILVERFISH: Burrowed Stance & Anti-Mage Mana Void
    // =========================================================================
    private static boolean enterSilverfishBurrow(ServerPlayer owner, long now) {
        UUID id = owner.getUUID();
        if (BURROWED.getOrDefault(id, false) || ArenaStatuses.has(owner, "break_passive")) return false;
        if (BURROW_CD.getOrDefault(id, 0L) > now) return false;
        long lastCombat = SILVERFISH_COMBAT.getOrDefault(id, Long.MIN_VALUE / 4);
        if (now - lastCombat < sec(2.5)) return false;
        BURROWED.put(id, true);
        ArenaStatuses.apply(owner, owner, STATUS_SILVERFISH_BURROW, 0.24 + lv(owner) * 0.006, 600, 1, "", 1, true, now);
        EngineV2VisualEvents.area(owner, "silverfish_burrow", owner.position(), 1.8, 16);
        return true;
    }

    private static void leaveSilverfishBurrow(ServerPlayer owner, long now) {
        UUID id = owner.getUUID();
        if (!BURROWED.getOrDefault(id, false)) return;
        BURROWED.put(id, false);
        BURROW_CD.put(id, now + sec(1.0));
        ArenaStatuses.remove(owner, STATUS_SILVERFISH_BURROW);
    }

    private static boolean castSilverfishQOrBurrow(ServerPlayer owner, String id, JsonObject e, int rank, Vec3 center, long now) {
        String mode = str(e, "mode", "gnaw");
        if (mode.equals("toggle")) {
            return enterSilverfishBurrow(owner, now);
        }
        SILVERFISH_COMBAT.put(owner.getUUID(), now);
        // Q gnaw (#1a): Burrowed (潜地) = unburrow & chomp knockup + silence (3.2m circle);
        //               Surface  (地表) = shoot 10.5m straight head-launched stone bolt!
        boolean burrowed = BURROWED.getOrDefault(owner.getUUID(), false);
        if (burrowed) {
            leaveSilverfishBurrow(owner, now);
            return unburrowUpheaval(owner, id, rank, now);
        }
        Vec3 dir = aimDir(owner, center);
        Vec3 start = owner.position().add(0, 0.55, 0);
        Vec3 maxEnd = start.add(dir.scale(10.5));
        var wall = ArenaFields.clip(owner, start, maxEnd);
        Vec3 end = wall.getType() != HitResult.Type.MISS ? wall.getLocation() : maxEnd;
        double dmg = 60 + (rank - 1) * 25 + ap(owner) * 0.55;
        EngineV2VisualEvents.beam(owner, "silverfish_bolt", start, end, 10);
        List<LivingEntity> hits = enemiesOnLine(owner, start, end, 0.9);
        if (!hits.isEmpty()) {
            LivingEntity victim = hits.get(0);
            if (!ArenaServer.damage(owner, victim, dmg, "magic_projectile", false, id)) return true;
            ArenaStatuses.apply(owner, victim, RevealMark.KEY, 1, 60, 1, "", 1, false, now);
            ArenaStatuses.apply(owner, victim, SilverfishEffects.DRAIN, 8 + rank * 2, 60, 1, "", 1, false, now);
        }
        return true;
    }

    private static boolean unburrowUpheaval(ServerPlayer owner, String id, int rank, long now) {
        double dmg = 75 + (rank - 1) * 27 + ap(owner) * 0.62;
        EngineV2VisualEvents.area(owner, "silverfish_unburrow", owner.position(), 3.2, 14);
        CombatSounds.skillById(owner, id, "impact", owner.position());
        for (LivingEntity enemy : enemiesInRadius(owner, owner.position(), 3.2)) {
            if (!ArenaServer.damage(owner, enemy, dmg, "magic", false, id)) continue;
            ArenaStatuses.apply(owner, enemy, "airborne", 0.45, 16, 1, "", 1, false, now);
            ArenaStatuses.apply(owner, enemy, "silence", 1, 15, 1, "", 1, false, now);
            ArenaStatuses.apply(owner, enemy, SilverfishEffects.DRAIN, 10 + rank * 2, 60, 1, "", 1, false, now);
        }
        return true;
    }

    private static boolean castSilverfishR(ServerPlayer owner, String id, int rank, LivingEntity target, Vec3 center, long now) {
        LivingEntity primary = (heroTarget(target) && ArenaFields.recipient(owner, target, "enemy"))
                ? target : enemiesInRadius(owner, center != null ? center : owner.position(), 9.5).stream()
                .filter(EngineV2Mechanics::heroTarget).findFirst().orElse(nearestEnemy(owner, owner.position(), 9.5));
        if (primary == null) return false;
        Vec3 dir = primary.position().subtract(owner.position()).multiply(1, 0, 1);
        dir = dir.lengthSqr() < 1e-4 ? aimDir(owner, center) : dir.normalize();
        Vec3 lineEnd = owner.position().add(dir.scale(12.0));
        double baseDmg = 135 + (rank - 1) * 65 + ap(owner) * 0.72;
        EngineV2VisualEvents.beam(owner, "silverfish_fault", owner.position().add(0, 0.2, 0), lineEnd.add(0, 0.2, 0), 16);
        for (LivingEntity enemy : enemiesOnLine(owner, owner.position(), lineEnd, 1.35)) {
            if (!ArenaServer.damage(owner, enemy, baseDmg, "magic", false, id)) continue;
            ArenaStatuses.apply(owner, enemy, "root", 1, 20, 1, "", 1, false, now);
        }
        // Anti-Mage Mana Void burst centered on primary target
        double ratio = 0.50 + (Math.clamp(rank, 1, 3) - 1) * 0.20;
        double voidDmg = computeManaVoidDamage(primary, ratio);
        EngineV2VisualEvents.area(owner, "silverfish_mana_void", primary.position(), 3.4, 18);
        if (voidDmg > 0) {
            for (LivingEntity enemy : enemiesInRadius(owner, primary.position(), 3.4)) {
                ArenaServer.damage(owner, enemy, voidDmg, "magic", false, id);
            }
        }
        return true;
    }

    static double computeManaVoidDamage(LivingEntity primary, double ratio) {
        if (primary instanceof ServerPlayer p) {
            var c = ArenaServer.combat(p);
            if (c != null && c.maximumResource() > 0) {
                double missing = Math.max(0, c.maximumResource() - c.resource());
                return Math.min(650.0, missing * ratio * 2.2);
            }
        }
        double missingHp = Math.max(0, primary.getMaxHealth() - primary.getHealth());
        return Math.min(480.0, missingHp * ratio * 0.65);
    }

    // =========================================================================
    // 3. VEX: Spin Slash, Kayn Wall-Phase, Fizz Blade-Perch & Crimson Rift-Blitz
    // =========================================================================
    private static VexState vex(ServerPlayer owner) {
        return VEXES.computeIfAbsent(owner.getUUID(), k -> new VexState());
    }

    private static boolean castVexQ(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        Vec3 from = owner.position();
        double lungeDmg = 50 + (rank - 1) * 18 + ap(owner) * 0.42;
        double spinDmg = 60 + (rank - 1) * 22 + ap(owner) * 0.50;
        int mrBreak = 10 + (rank - 1) * 3;
        Set<UUID> lungeHit = new HashSet<>();
        boolean[] spun = {false};
        Vec3[] prev = {from};
        ServerMotion.DashStep step = (to, arrived) -> {
            long tickNow = ArenaServer.now(owner);
            for (LivingEntity e : enemiesOnLine(owner, prev[0], to, 1.35)) {
                if (lungeHit.add(e.getUUID())) {
                    ArenaServer.damage(owner, e, lungeDmg, "magic", false, id);
                }
            }
            prev[0] = to;
            if (arrived && !spun[0]) {
                spun[0] = true;
                double radius = 2.45;
                EngineV2VisualEvents.area(owner, "vex_spin_slash", to, radius, 10);
                CombatSounds.skillById(owner, id, "hit", to);
                for (LivingEntity e : enemiesInRadius(owner, to, radius)) {
                    if (!ArenaServer.damage(owner, e, spinDmg, "magic", false, id)) continue;
                    ArenaStatuses.apply(owner, e, "mr_break", mrBreak, 60, 1, "", 1, false, tickNow);
                }
            }
        };
        if (!dash(owner, dir, 4.5, 6, 0.16f, step)) {
            step.moved(from, true);
        }
        return true;
    }

    private static boolean castVexW(ServerPlayer owner, String id, int rank, long now) {
        VexState v = vex(owner);
        boolean inCombat = v.recentDamaged.values().stream().anyMatch(t -> t > now - sec(3.0));
        int durLegacy = inCombat ? 30 : 70; // 1.5s in combat, 3.5s OOC
        if (!ArenaStatuses.apply(owner, owner, STATUS_VEX_WALL_PHASE, 0.40, durLegacy, 1, "", 1, false, now)) return false;
        v.wallHealRank = Math.max(1, rank);
        EngineV2VisualEvents.on(owner, owner, "vex_phase", owner.position(), Vec3.ZERO, durLegacy);
        return true;
    }

    private static boolean castVexE(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        VexState v = vex(owner);
        Vec3 dest = center != null ? clampReach(owner.position(), center, 3.8)
                : owner.position().add(aimDir(owner, null).scale(3.8));
        v.perchDest = findFloorSpot(owner, dest, owner.position());
        v.perchDmg = 75 + (rank - 1) * 30 + ap(owner) * 0.65;
        v.perchUntil = now + sec(0.65);
        ArenaStatuses.apply(owner, owner, "invulnerable", 1, 13, 1, "", 1, false, now);
        ArenaStatuses.apply(owner, owner, "ethereal", 0, 13, 1, "", 1, false, now);
        EngineV2VisualEvents.on(owner, owner, "vex_perch", owner.position().add(0, 1.4, 0), Vec3.ZERO, 13);
        return true;
    }

    private static boolean castVexR(ServerPlayer owner, ArenaSkills skills, String id, int rank,
                                    LivingEntity target, Vec3 center, long now) {
        VexState v = vex(owner);
        // R2 (Recast within 3s): Detonate all Crimson Dread marks into X-shaped spectral executions!
        if (v.riftRecastUntil > now) {
            v.riftRecastUntil = 0;
            v.riftRecastStart = 0;
            int r = Math.max(1, v.riftRank);
            double execBase = 90 + (r - 1) * 50 + ap(owner) * 0.45;
            LivingEntity lowestMarked = null;
            for (LivingEntity enemy : enemiesInRadius(owner, owner.position(), 18.0)) {
                if (v.crimsonMarks.getOrDefault(enemy.getUUID(), 0L) <= now) continue;
                double missing = Math.max(0, enemy.getMaxHealth() - enemy.getHealth());
                if (!ArenaServer.damage(owner, enemy, execBase + missing * 0.08, "magic", false, id)) continue;
                EngineV2VisualEvents.area(owner, "vex_crimson_exec", enemy.getBoundingBox().getCenter(), 2.2, 14);
                CombatSounds.skillById(owner, id, "impact", enemy.position());
                if (heroTarget(enemy) && ArenaFields.recipient(owner, enemy, "enemy")
                        && (lowestMarked == null || enemy.getHealth() < lowestMarked.getHealth())) lowestMarked = enemy;
            }
            v.crimsonMarks.clear();
            if (lowestMarked != null && lowestMarked.isAlive()) {
                Vec3 blinkSpot = findFloorSpot(owner, lowestMarked.position().add(aimDir(owner, lowestMarked.position()).scale(-1.2)), lowestMarked.position());
                if (ServerMotion.canPlace(owner, blinkSpot)) ServerMotion.commitWallBlink(owner, blinkSpot, ArenaServer.inputSequence(owner));
            }
            return true;
        }
        // R1: Crimson Charging Rift-Blitz — wall-piercing 10m dash + blade-wraith cross-flurry + resets W!
        v.riftRank = Math.clamp(rank, 1, 3);
        v.riftRecastStart = now;
        v.riftRecastUntil = now + sec(3.0);
        v.crimsonMarks.clear();
        if (skills != null) skills.refundCooldown("w", 1.0, now);
        ArenaStatuses.apply(owner, owner, "vex_crimson_frenzy_v24", 0.22, 80, 1, "", 1, false, now);
        Vec3 dir = aimDir(owner, center);
        Vec3 from = owner.position();
        Vec3 dest = findFloorSpot(owner, from.add(dir.scale(10.0)), from.add(dir.scale(6.0)));
        double riftDmg = 145 + (v.riftRank - 1) * 70 + ap(owner) * 0.75;
        EngineV2VisualEvents.beam(owner, "vex_crimson_rift", from.add(0, 0.9, 0), dest.add(0, 0.9, 0), 16);
        Set<UUID> hit = new HashSet<>();
        Vec3[] prev = {from};
        ServerMotion.DashStep step = (to, arrived) -> {
            long tickNow = ArenaServer.now(owner);
            for (LivingEntity e : enemiesOnLine(owner, prev[0], to, 1.9)) {
                if (!hit.add(e.getUUID())) continue;
                if (!ArenaServer.damage(owner, e, riftDmg, "magic", false, id)) continue;
                v.crimsonMarks.put(e.getUUID(), tickNow + sec(3.5));
                ArenaStatuses.apply(owner, e, RevealMark.KEY, 1, 70, 1, "", 1, false, tickNow);
                EngineV2VisualEvents.area(owner, "vex_crimson_exec", e.getBoundingBox().getCenter(), 1.5, 10);
            }
            prev[0] = to;
        };
        if (!ServerMotion.wallFlight(owner, dest, 9, 0.22f, ArenaServer.inputSequence(owner), step)) {
            step.moved(dest, true);
        }
        return true;
    }

    // =========================================================================
    // 4. PHANTOM: Sleep/Nightmare Synergy & 2-Stage Nocturne Nightfall Raid
    // =========================================================================
    // Only the settled direct hit can spend the sleep. The powder and the passive's
    // own damage must never wake a target for another burst or cooldown refund.
    static boolean claimNightmare(String skill, BooleanSupplier consumeSleep) {
        return !"bank".equals(skill) && !"nightfall".equals(skill) && consumeSleep.getAsBoolean();
    }

    private static void triggerNightmareBurst(ServerPlayer owner, LivingEntity victim, long now) {
        double missing = Math.max(0, victim.getMaxHealth() - victim.getHealth());
        double burst = 45 + 8.0 * lv(owner) + bonusAd(owner) * 0.45 + missing * 0.12;
        if (!ArenaServer.riderDamage(owner, victim, burst, "magic", "nightfall")) return;
        ArenaStatuses.apply(owner, victim, "armor_break", 18, 60, 1, "", 1, false, now);
        ArenaServer.resource(owner, 24);
        var combat = ArenaServer.combat(owner);
        if (combat != null) {
            combat.skills().refundCooldown("climb", 0.40, now);
            combat.skills().refundCooldown("dive", 0.40, now);
        }
        EngineV2VisualEvents.area(owner, "phantom_nightmare_pop", victim.getBoundingBox().getCenter(), 2.8, 14);
        CombatSounds.heroAt(owner, "passive_proc", victim.position());
    }

    private static boolean castPhantomQ(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        Vec3 from = owner.position();
        Vec3 dest = findFloorSpot(owner, from.add(dir.scale(5.5)), from.add(dir.scale(3.0)));
        double dmg = 55 + (rank - 1) * 20 + bonusAd(owner) * 0.65;
        ArenaStatuses.apply(owner, owner, "haste", 0.28, 36, 1, "", 1, false, now);
        EngineV2VisualEvents.beam(owner, "phantom_glide", from.add(0, 0.85, 0), dest.add(0, 0.85, 0), 12);
        Set<UUID> hit = new HashSet<>();
        Vec3[] prev = {from};
        ServerMotion.DashStep step = (to, arrived) -> {
            long tickNow = ArenaServer.now(owner);
            for (LivingEntity enemy : enemiesOnLine(owner, prev[0], to, 1.45)) {
                if (!hit.add(enemy.getUUID())) continue;
                boolean wasSleeping = ArenaStatuses.has(enemy, "sleep");
                if (!ArenaServer.damage(owner, enemy, dmg, "physical", false, id)) continue;
                ArenaStatuses.apply(owner, enemy, STATUS_PHANTOM_MARK, 1, 100, 1, "", 1, true, tickNow);
                ArenaStatuses.apply(owner, enemy, RevealMark.KEY, 1, 60, 1, "", 1, true, tickNow);
                if (wasSleeping) {
                    // onDamageDealt already settled the wake. Only Q's splash remains.
                    for (LivingEntity splash : enemiesInRadius(owner, enemy.position(), 3.0)) {
                        if (splash != enemy) ArenaServer.damage(owner, splash, dmg * 0.65, "magic", false, id);
                    }
                }
            }
            prev[0] = to;
        };
        if (!ServerMotion.wallFlight(owner, dest, 7, 0.35f, ArenaServer.inputSequence(owner), step)) {
            step.moved(dest, true);
        }
        return true;
    }

    private static boolean castPhantomW(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        // #18a Phantom Skill 2 (幻翼鳞粉): Glide forward 6.8m while scattering a 5.0m-wide (2.5m per wing)
        // luminous Wing-Scale Sleep Powder Corridor behind Phantom and out past both wingtips!
        Vec3 dir = aimDir(owner, center);
        Vec3 from = owner.position();
        double glideLen = 6.8;
        double halfWidth = 2.5;
        Vec3 dest = findFloorSpot(owner, from.add(dir.scale(glideLen)), from.add(dir.scale(4.2)));
        double actualLen = Math.max(2.0, from.subtract(dest).horizontalDistance());
        Vec3 endCorridor = from.add(dir.scale(actualLen));

        boolean anyMarked = enemiesOnLine(owner, from, endCorridor, halfWidth).stream()
                .anyMatch(e -> ArenaStatuses.hasFrom(e, STATUS_PHANTOM_MARK, owner));
        int delayTicks = anyMarked ? 4 : 9;
        phantom(owner).mists.add(new PendingSleepMist(from, endCorridor, halfWidth, rank, id, now + toEngine(delayTicks), anyMarked));

        ServerMotion.wallFlight(owner, dest, 8, 0.24f);
        EngineV2VisualEvents.beam(owner, "phantom_powder_wake", from.add(0, 0.85, 0), endCorridor.add(0, 0.45, 0), delayTicks + 18);
        return true;
    }

    private static boolean castPhantomR(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        PhantomState ph = phantom(owner);
        if (ph.raidWindowUntil > now) {
            // Stage 2 (Recast within 3s): Aimed 14m unstoppable straight-line Nightfall Swoop with swept collision!
            int r = Math.max(1, ph.raidRank);
            ph.raidWindowUntil = 0;
            ph.raidWindowStart = 0;
            Vec3 dir = aimDir(owner, center);
            Vec3 from = owner.position();
            Vec3 dest = findFloorSpot(owner, from.add(dir.scale(14.0)), from.add(dir.scale(8.0)));
            double dmg = 145 + (r - 1) * 65 + bonusAd(owner) * 0.85;
            EngineV2VisualEvents.beam(owner, "phantom_raid", from.add(0, 1.0, 0), dest.add(0, 1.0, 0), 18);
            CombatSounds.skillById(owner, id, "impact", dest);
            Set<UUID> hit = new HashSet<>();
            Vec3[] prev = {from};
            ServerMotion.DashStep step = (to, arrived) -> {
                long tickNow = ArenaServer.now(owner);
                for (LivingEntity enemy : enemiesOnLine(owner, prev[0], to, 2.3)) {
                    if (!hit.add(enemy.getUUID())) continue;
                    if (!ArenaServer.damage(owner, enemy, dmg, "physical", false, id)) continue;
                    ArenaStatuses.apply(owner, enemy, STATUS_PHANTOM_MARK, 1, 100, 1, "", 1, true, tickNow);
                    ArenaStatuses.apply(owner, enemy, RevealMark.KEY, 1, 80, 1, "", 1, true, tickNow);
                }
                prev[0] = to;
            };
            if (!ServerMotion.canPlace(owner, dest)
                    || !ServerMotion.wallFlight(owner, dest, 12, 0.9f, ArenaServer.inputSequence(owner), step)) {
                step.moved(dest, true);
            }
            return true;
        }
        // Global darkness for enemy heroes, local marks within 18 blocks.
        ph.raidRank = Math.clamp(rank, 1, 3);
        ph.raidWindowStart = now;
        ph.raidWindowUntil = now + sec(3.0);
        for (ServerPlayer enemy : owner.level().players()) {
            if (!ArenaFields.recipient(owner, enemy, "enemy") || !available(enemy)) continue;
            ArenaStatuses.apply(owner, enemy, STATUS_NEARSIGHT, 6.0, 60, 1, "", 1, false, now);
        }
        for (LivingEntity enemy : enemiesInRadius(owner, owner.position(), 18.0)) {
            if (!(enemy instanceof ServerPlayer))
                ArenaStatuses.apply(owner, enemy, STATUS_NEARSIGHT, 6.0, 60, 1, "", 1, false, now);
            ArenaStatuses.apply(owner, enemy, STATUS_PHANTOM_MARK, 1, 80, 1, "", 1, true, now);
        }
        EngineV2VisualEvents.on(owner, owner, "phantom_darkness", owner.position(), new Vec3(4.5, 0, 0), 60);
        owner.displayClientMessage(net.minecraft.network.chat.Component.literal("永夜降临：3 秒内再次施放 R 选择方向发动直穿空袭！"), true);
        return true;
    }

    // =========================================================================
    // 5. WARDEN: Sustained Gradually-Expanding Sonic Cataclysm & Echo Upgrade
    // =========================================================================
    private static boolean castWardenR(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        Vec3 start = owner.position().add(0, 1.1, 0);
        Vec3 maxEnd = start.add(dir.scale(14.0));
        // Emit one continuous 2.5s (50-legacy-tick) visual beam signature that smoothly grows in length & width on client!
        EngineV2VisualEvents.beam(owner, "warden_sonic", start, maxEnd, 52);
        WardenSonic sonic = new WardenSonic(owner.position(), dir, id, rank, now, now + sec(2.5));
        WARDEN_SONICS.put(owner.getUUID(), sonic);
        tickWardenSonic(owner, now);
        return true;
    }

    private static void tickWardenSonic(ServerPlayer owner, long now) {
        WardenSonic s = WARDEN_SONICS.get(owner.getUUID());
        if (s == null) return;
        if (!owner.isAlive() || now > s.endTick + toEngine(2) || s.waveIndex >= 6) {
            WARDEN_SONICS.remove(owner.getUUID());
            return;
        }
        if (now < s.nextPulseAt) return;
        double progress = Math.clamp(s.waveIndex / 5.0, 0.0, 1.0);
        s.waveIndex++;
        s.nextPulseAt = now + sec(0.5);

        // Gradually expand range (6.2m -> 14.0m) and half-width (0.75m -> 2.55m) & ramp damage wave by wave!
        double curLen = 6.2 + (14.0 - 6.2) * progress;
        double curHalfWidth = 0.75 + (2.55 - 0.75) * progress;
        double baseWave = 28 + (s.rank - 1) * 14 + ap(owner) * 0.14;
        double waveDmg = baseWave * (0.65 + 0.90 * progress);

        Vec3 start = s.origin.add(0, 1.1, 0);
        Vec3 curEnd = start.add(s.dir.scale(curLen));
        for (LivingEntity enemy : enemiesOnLine(owner, start, curEnd, curHalfWidth)) {
            if (!ArenaServer.damage(owner, enemy, waveDmg, "magic", false, s.skillId)) continue;
            ArenaStatuses.apply(owner, enemy, STATUS_NEARSIGHT, 6.0, 26, 1, "", 1, false, now);
            ArenaStatuses.apply(owner, enemy, "slow", 0.22 + 0.14 * progress, 16, 1, "", 1, false, now);
            // Gradually upgrade enemy sculk_echo (声纹) tier step-by-step (0 -> 1 -> 2 -> 3) inside the expanding wave!
            ArenaStatuses.apply(owner, enemy, "sculk_echo", 0, 100, 1, "", 1, false, now);
            if (ArenaStatuses.stacks(enemy, "sculk_echo") >= 3) {
                double resTrue = 18 + (s.rank - 1) * 9 + enemy.getMaxHealth() * 0.015;
                ArenaServer.riderDamage(owner, enemy, resTrue, "true", s.skillId);
            }
        }
    }

    // =========================================================================
    // Tick & Hooks
    // =========================================================================
    static void tickPlayer(ServerPlayer owner, ArenaSkills skills, long now) {
        switch (ArenaServer.heroId(owner)) {
            case "ghast" -> tickGhast(owner, skills, now);
            case "silverfish" -> {
                tickSonar(owner, 13.0, "silverfish_sonar", now);
                tickSilverfishBurrowTrail(owner, now);
            }
            case "warden" -> {
                tickSonar(owner, 13.0, "warden_sonar", now);
                tickWardenSonic(owner, now);
            }
            case "vex" -> tickVex(owner, now);
            case "phantom" -> tickPhantom(owner, now);
        }
    }

    private static void tickGhast(ServerPlayer owner, ArenaSkills skills, long now) {
        GhastBell bell = GHAST_BELLS.get(owner.getUUID());
        if (bell != null && bell.until <= now) GHAST_BELLS.remove(owner.getUUID());
        GhastBall ball = GHAST_BALLS.get(owner.getUUID());
        if (ball != null) {
            if (ball.until <= now || ball.rem <= 0) {
                detonateGhastBall(owner, ball, now);
                GHAST_BALLS.remove(owner.getUUID());
            } else {
                double speed = EngineClock.perLegacyTickToEngine(ball.doubleVolley ? 1.5 : 0.78);
                Vec3 next = ball.pos.add(ball.dir.scale(speed));
                var wall = ArenaFields.clip(owner, ball.pos, next);
                List<LivingEntity> hits = ball.returning ? List.of() : enemiesOnLine(owner, ball.pos, next, 0.85);
                if (wall.getType() != HitResult.Type.MISS || !hits.isEmpty()) {
                    ball.pos = !hits.isEmpty() ? hits.get(0).getBoundingBox().getCenter() : wall.getLocation();
                    detonateGhastBall(owner, ball, now);
                    GHAST_BALLS.remove(owner.getUUID());
                } else {
                    ball.pos = next;
                    ball.rem -= speed;
                }
            }
        }
        GhastArtillery art = GHAST_ARTILLERY.get(owner.getUUID());
        if (art != null && (art.until <= now || !ArenaStatuses.canChannel(owner, false))) {
            endGhastArtillery(owner, skills, true, now);
        }
        var shells = GHAST_SHELLS.get(owner.getUUID());
        if (shells != null && !shells.isEmpty()) {
            for (var it = shells.iterator(); it.hasNext();) {
                PendingShell sh = it.next();
                if (now < sh.landAt) continue;
                it.remove();
                EngineV2VisualEvents.area(owner, "ghast_mortar_boom", sh.at, 2.8, 16);
                CombatSounds.skillById(owner, sh.skillId, "impact", sh.at);
                boolean hitHero = false;
                for (LivingEntity enemy : enemiesInRadius(owner, sh.at, 2.8)) {
                    if (!ghastHit(owner, enemy, sh.dmg, sh.skillId, now)) continue;
                    ArenaStatuses.apply(owner, enemy, "ignite", 14 + lv(owner) * 2.0, 40, 1, "", 1, false, now);
                    if (heroTarget(enemy)) hitHero = true;
                }
                checkBellDetonation(owner, sh.at, sh.dmg, sh.skillId, now);
                sh.landed(hitHero);
            }
        }
    }

    private static void tickSilverfishBurrowTrail(ServerPlayer owner, long now) {
        UUID id = owner.getUUID();
        // Clean passive out-of-combat check (#1c): whenever not attacking & not taking damage for 2.5s, smoothly auto-burrow!
        if (!BURROWED.getOrDefault(id, false)) {
            SILVERFISH_LAST_POS.remove(id);
            enterSilverfishBurrow(owner, now);
            return;
        }
        // Keep burrowed status topped up continuously while staying burrowed!
        if (now % sec(2.0) == 0) {
            ArenaStatuses.apply(owner, owner, STATUS_SILVERFISH_BURROW, 0.24 + lv(owner) * 0.006, 600, 1, "", 1, true, now);
        }
        Vec3 pos = owner.position();
        Vec3 prev = SILVERFISH_LAST_POS.put(id, pos);
        if (prev == null) return;
        Vec3 delta = pos.subtract(prev).multiply(1, 0, 1);
        if (delta.lengthSqr() > 0.0025 && now >= SILVERFISH_NEXT_TRAIL.getOrDefault(id, 0L)) {
            SILVERFISH_NEXT_TRAIL.put(id, now + toEngine(2));
            Vec3 fwd = delta.normalize();
            EngineV2VisualEvents.areaDir(owner, "silverfish_burrow_trail", pos, fwd.scale(2.4), 10);
        }
    }

    static void onIncomingDamage(LivingEntity victim) {
        if (victim instanceof ServerPlayer p && "silverfish".equals(ArenaServer.heroId(p))) {
            SILVERFISH_COMBAT.put(p.getUUID(), ArenaServer.now(p));
        }
    }

    private static void tickSonar(ServerPlayer owner, double radius, String fxKey, long now) {
        if (now % sec(0.5) != 0 || ArenaStatuses.has(owner, "break_passive")) return;
        for (LivingEntity enemy : enemiesInRadius(owner, owner.position(), radius)) {
            boolean moving = enemy.getDeltaMovement().horizontalDistanceSqr() > 0.0004
                    || enemy instanceof TrainingDummy d && d.recentlyMoved(now)
                    || enemy instanceof ServerPlayer;
            if (moving) {
                EngineV2VisualEvents.area(owner, fxKey, enemy.position(), 1.2, 8);
            }
        }
    }

    private static void tickVex(ServerPlayer owner, long now) {
        VexState v = vex(owner);
        boolean phasing = ArenaStatuses.has(owner, "wall_phase");
        boolean inWall = !owner.level().noCollision(owner, owner.getBoundingBox().deflate(0.05));
        if (phasing) {
            if (!ArenaStatuses.canMove(owner)) {
                ArenaStatuses.remove(owner, STATUS_VEX_WALL_PHASE);
            } else {
                int healRank = v.takeWallHeal(inWall);
                if (healRank > 0) ArenaServer.heal(owner, owner, 45 + (healRank - 1) * 20.0 + ap(owner) * 0.30);
            }
        }
        if (v.wasInWall && !inWall) {
            if (v.empoweredUntil <= now) ArenaSkills.confirmedPassive(owner, owner, now, true);
            v.empoweredUntil = now + sec(3.0);
        }
        v.wasInWall = inWall;
        if (v.perchUntil > 0 && now >= v.perchUntil) {
            v.perchUntil = 0;
            Vec3 dest = v.perchDest != null ? v.perchDest : owner.position();
            if (ServerMotion.canPlace(owner, dest)) ServerMotion.commitWallBlink(owner, dest, 0);
            EngineV2VisualEvents.area(owner, "vex_dive_cross", dest, 3.0, 12);
            CombatSounds.skillById(owner, "e", "impact", dest);
            for (LivingEntity enemy : enemiesInRadius(owner, dest, 3.0)) {
                if (!ArenaServer.damage(owner, enemy, v.perchDmg, "magic", false, "e")) continue;
                ArenaStatuses.apply(owner, enemy, "slow", 0.35, 30, 1, "", 1, false, now);
            }
        }
        if (v.riftRecastUntil > 0 && now >= v.riftRecastUntil) {
            v.riftRecastUntil = 0;
            v.riftRecastStart = 0;
        }
        v.crimsonMarks.entrySet().removeIf(e -> e.getValue() <= now);
    }

    private static void tickPhantom(ServerPlayer owner, long now) {
        PhantomState ph = PHANTOMS.get(owner.getUUID());
        if (ph != null && !ph.mists.isEmpty()) {
            for (var it = ph.mists.iterator(); it.hasNext();) {
                PendingSleepMist m = it.next();
                if (now < m.fireAt) continue;
                it.remove();
                Vec3 mid = m.from.lerp(m.to, 0.5);
                CombatSounds.skillById(owner, m.skillId, "impact", mid);
                double dmg = 35 + (m.rank - 1) * 14 + bonusAd(owner) * 0.25;
                int sleepTicks = 32; // 1.6s deep sleep!
                for (LivingEntity enemy : enemiesOnLine(owner, m.from, m.to, m.halfWidth)) {
                    if (!ArenaServer.damage(owner, enemy, dmg, "magic", false, m.skillId)) continue;
                    ArenaStatuses.apply(owner, enemy, "sleep", 1, sleepTicks, 1, "", 1, false, now);
                    ArenaStatuses.apply(owner, enemy, STATUS_PHANTOM_MARK, 1, 80, 1, "", 1, true, now);
                }
            }
        }
        if (now % sec(0.5) != 0 || ArenaStatuses.has(owner, "break_passive")) return;
        boolean chasingMarked = false;
        for (ServerPlayer enemy : owner.level().players()) {
            if (!ArenaFields.recipient(owner, enemy, "enemy") || !available(enemy)) continue;
            boolean lowHp = enemy.getHealth() < enemy.getMaxHealth() * 0.50;
            boolean sleeping = ArenaStatuses.has(enemy, "sleep");
            boolean isolated = owner.level().players().stream()
                    .noneMatch(other -> other != enemy && alliedHero(enemy, other)
                            && distSqr(owner, other.position(), enemy.position()) <= 4.2 * 4.2);
            if (lowHp || sleeping || isolated) {
                ArenaStatuses.apply(owner, enemy, STATUS_PHANTOM_MARK, 1, 30, 1, "", 1, true, now);
                ArenaStatuses.apply(owner, enemy, RevealMark.KEY, 1, 24, 1, "", 1, true, now);
                if (distSqr(owner, owner.position(), enemy.position()) <= 16.0 * 16.0 && isFacing(owner, enemy.position())) {
                    chasingMarked = true;
                }
            }
        }
        if (chasingMarked) {
            double ms = 0.20 + Math.min(3, (lv(owner) - 1) / 5) * 0.04;
            ArenaStatuses.apply(owner, owner, "haste", ms, 16, 1, "", 1, true, now);
        }
    }

    static void onDamageDealt(ServerPlayer source, LivingEntity target, double dealt, double hpLoss,
                              String kind, boolean basic, boolean critical, String skill) {
        String hero = ArenaServer.heroId(source);
        long now = ArenaServer.now(source);
        if ("silverfish".equals(hero)) {
            SILVERFISH_COMBAT.put(source.getUUID(), now);
            if (basic) leaveSilverfishBurrow(source, now);
        }
        if ("vex".equals(hero)) {
            VexState v = vex(source);
            v.recentDamaged.put(target.getUUID(), now);
            if (v.empoweredUntil > now && heroTarget(target) && !ArenaStatuses.has(source, "break_passive")) {
                v.empoweredUntil = 0;
                double bonus = 32 + 7.0 * lv(source) + ap(source) * 0.35;
                if (ArenaServer.riderDamage(source, target, bonus, "magic", "passive")) {
                    ArenaStatuses.apply(source, target, "silence", 1, 10, 1, "", 1, true, now);
                    ArenaServer.resource(source, 20);
                }
            }
        }
        if ("phantom".equals(hero) && !ArenaStatuses.has(source, "break_passive")) {
            if (target.isAlive() && claimNightmare(skill, () -> ArenaStatuses.consumeStacks(target, "sleep", 1))) {
                triggerNightmareBurst(source, target, now);
            }
            if (!"nightfall".equals(skill) && ArenaStatuses.hasFrom(target, STATUS_PHANTOM_MARK, source)) {
                var icd = PHANTOM_PROC_ICD.computeIfAbsent(source.getUUID(), k -> new HashMap<>());
                if (tryBonus(icd, target.getUUID(), now, sec(6.0),
                        () -> ArenaServer.riderDamage(source, target, 28 + 5.0 * lv(source) + bonusAd(source) * 0.35,
                                "physical", "nightfall"))) {
                    ArenaServer.resource(source, 18);
                }
            }
        }
        // Enemy basic attack hitting an active Ghast Q ball deflects it back toward Ghast!
        if (basic && !GHAST_BALLS.isEmpty()) {
            for (var entry : GHAST_BALLS.entrySet()) {
                GhastBall ball = entry.getValue();
                if (!ball.returning && !ball.doubleVolley && ball.until > now
                        && distSqr(source, source.position(), ball.pos) <= 3.5 * 3.5) {
                    var ghast = source.level().getServer().getPlayerList().getPlayer(entry.getKey());
                    if (ghast != null && ArenaServer.hostilePair(source, ghast)) {
                        ball.returning = true;
                        ball.dir = ghast.position().subtract(ball.pos).multiply(1, 0, 1).normalize();
                        ball.rem = 14.0;
                    }
                }
            }
        }
    }

    static boolean canSee(ServerPlayer viewer, LivingEntity target) {
        if (viewer == target || viewer.isAlliedTo(target)) return true;
        if (ArenaStatuses.has(viewer, "nearsight")) {
            return distSqr(viewer, viewer.position(), target.position()) <= 6.0 * 6.0;
        }
        return true;
    }

    static boolean canExplore(ServerPlayer viewer, Vec3 point) {
        if (ArenaStatuses.has(viewer, "nearsight")) {
            return viewer.position().subtract(point).horizontalDistanceSqr() <= 6.0 * 6.0;
        }
        return true;
    }

    static JsonObject ownerProgressSnapshot(ServerPlayer owner, long now) {
        String hero = ArenaServer.heroId(owner);
        if ("phantom".equals(hero)) {
            PhantomState ph = PHANTOMS.get(owner.getUUID());
            if (ph != null && ph.raidWindowUntil > now && ph.raidWindowStart > 0) {
                return progressJson("recast", "flyby", 9201, ph.raidWindowStart, ph.raidWindowUntil, now);
            }
        }
        if ("ghast".equals(hero)) {
            GhastArtillery art = GHAST_ARTILLERY.get(owner.getUUID());
            if (art != null && art.until > now && art.startedAt > 0) {
                return progressJson("channel", art.skillId != null ? art.skillId : "salvo", 9202, art.startedAt, art.until, now);
            }
        }
        if ("vex".equals(hero)) {
            VexState v = VEXES.get(owner.getUUID());
            if (v != null && v.riftRecastUntil > now && v.riftRecastStart > 0) {
                return progressJson("recast", "r", 9203, v.riftRecastStart, v.riftRecastUntil, now);
            }
        }
        return null;
    }

    private static JsonObject progressJson(String kind, String skill, int serial, long start, long end, long now) {
        var value = new JsonObject();
        value.addProperty("kind", kind);
        value.addProperty("skill", skill);
        value.addProperty("serial", serial);
        value.addProperty("startedTick", start);
        value.addProperty("endTick", end);
        value.addProperty("serverTick", now);
        return value;
    }

    static boolean recastAvailable(ServerPlayer owner, String skillId, long now) {
        String hero = ArenaServer.heroId(owner);
        if ("ghast".equals(hero)) {
            if ("tear".equals(skillId)) {
                GhastBall b = GHAST_BALLS.get(owner.getUUID());
                return b != null && b.until > now;
            }
            if ("salvo".equals(skillId)) {
                GhastArtillery a = GHAST_ARTILLERY.get(owner.getUUID());
                return a != null && a.until > now && a.shotsLeft > 0;
            }
        }
        if ("vex".equals(hero) && "r".equals(skillId)) {
            VexState v = VEXES.get(owner.getUUID());
            return v != null && v.riftRecastUntil > now;
        }
        if ("phantom".equals(hero) && "flyby".equals(skillId)) {
            PhantomState ph = PHANTOMS.get(owner.getUUID());
            return ph != null && ph.raidWindowUntil > now;
        }
        return true;
    }

    static void writeHud(JsonArray resources, ServerPlayer player, ArenaCombat actor, long now) {
        switch (actor.heroId) {
            case "ghast" -> {
                GhastArtillery art = GHAST_ARTILLERY.get(player.getUUID());
                if (art != null && art.until > now) {
                    resources.add(hudItem("ghast_artillery", "泣天陨弹", "segments", art.shotsLeft, 2 + art.rank,
                            art.shotsLeft > 0, "#F86D52", "EngineV2.ghast",
                            "剩余" + art.shotsLeft + "发高空魂火陨弹（连中+" + (art.streak * 18) + "%）。",
                            "射程" + (int) art.maxRange + "格，无视墙体与前排阻挡。"));
                }
            }
            case "silverfish" -> {
                boolean burrowed = BURROWED.getOrDefault(player.getUUID(), false);
                resources.add(hudItem("silverfish_stance", burrowed ? "潜地姿态" : "地面姿态", "bar",
                        burrowed ? 1 : 0, 1, burrowed, "#94B3B9", "EngineV2.silverfish",
                        burrowed ? "潜地姿态：Q破土啃咬击飞沉默，可隔墙听声。" : "地表姿态：Q发射10.5格直线碎石弹。",
                        "不主动攻击且不受伤满 2.5 秒后自动潜地。"));
            }
        }
    }

    static void clearPlayer(ServerPlayer owner) {
        UUID id = owner.getUUID();
        GHAST_BALLS.remove(id);
        GHAST_BELLS.remove(id);
        GHAST_ARTILLERY.remove(id);
        GHAST_SHELLS.remove(id);
        GHAST_ECHO_ICD.remove(id);
        BURROWED.remove(id);
        BURROW_CD.remove(id);
        SILVERFISH_COMBAT.remove(id);
        SILVERFISH_LAST_POS.remove(id);
        SILVERFISH_NEXT_TRAIL.remove(id);
        VEXES.remove(id);
        PHANTOMS.remove(id);
        PHANTOM_PROC_ICD.remove(id);
        WARDEN_SONICS.remove(id);
    }

    static void reset() {
        GHAST_BALLS.clear();
        GHAST_BELLS.clear();
        GHAST_ARTILLERY.clear();
        GHAST_SHELLS.clear();
        GHAST_ECHO_ICD.clear();
        BURROWED.clear();
        BURROW_CD.clear();
        SILVERFISH_COMBAT.clear();
        SILVERFISH_LAST_POS.clear();
        SILVERFISH_NEXT_TRAIL.clear();
        VEXES.clear();
        PHANTOMS.clear();
        PHANTOM_PROC_ICD.clear();
        WARDEN_SONICS.clear();
    }
}
