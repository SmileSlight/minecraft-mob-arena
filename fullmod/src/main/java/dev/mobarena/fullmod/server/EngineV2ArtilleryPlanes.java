package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.engine.EngineClock;
import java.util.*;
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
    private static final class GhastArtillery {
        int shotsLeft;
        int shotsFired;
        int streak;
        int rank;
        double maxRange;
        double baseDmg;
        long until;
        String skillId;
    }
    private record PendingShell(Vec3 at, double dmg, String skillId, long landAt) {}
    private static final Map<UUID, GhastBall> GHAST_BALLS = new HashMap<>();
    private static final Map<UUID, GhastBell> GHAST_BELLS = new HashMap<>();
    private static final Map<UUID, GhastArtillery> GHAST_ARTILLERY = new HashMap<>();
    private static final Map<UUID, List<PendingShell>> GHAST_SHELLS = new HashMap<>();
    private static final Map<UUID, Map<UUID, Long>> GHAST_ECHO_ICD = new HashMap<>();

    // ---- Silverfish ----
    private static final Map<UUID, Boolean> BURROWED = new HashMap<>();
    private static final Map<UUID, Long> BURROW_CD = new HashMap<>();

    // ---- Vex ----
    private static final class VexState {
        boolean wasInWall;
        long empoweredUntil;
        long perchUntil;
        Vec3 perchDest;
        double perchDmg;
        LivingEntity infestHost;
        long infestUntil;
        double infestDmg;
        final Map<UUID, Long> recentDamaged = new HashMap<>();
    }
    private static final Map<UUID, VexState> VEXES = new HashMap<>();

    // ---- Phantom ----
    private static final Map<UUID, Map<UUID, Long>> PHANTOM_PROC_ICD = new HashMap<>();

    private EngineV2ArtilleryPlanes() {}

    static boolean executeEffect(ArenaSkills skills, ServerPlayer owner, ArenaSummons summons, String id,
                                 JsonObject e, LivingEntity target, double amount, int rank,
                                 Vec3 center, boolean passive, long now, Vec3 origin) {
        String type = str(e, "type", "");
        return switch (type) {
            case "ghast_pingpong_fireball" -> castGhastQ(owner, id, rank, center, now);
            case "ghast_resonance_bell" -> castGhastW(owner, id, rank, center, now);
            case "ghast_artillery_ritual" -> castGhastR(owner, skills, id, rank, center, now);
            case "silverfish_burrow_toggle" -> castSilverfishQOrBurrow(owner, id, e, rank, center, now);
            case "silverfish_mana_void" -> castSilverfishR(owner, id, rank, target, center, now);
            case "vex_wall_phase" -> castVexW(owner, id, rank, now);
            case "vex_blade_perch" -> castVexE(owner, id, rank, center, now);
            case "vex_shadow_infest" -> castVexR(owner, skills, id, rank, target, center, now);
            case "phantom_nightfall_raid" -> castPhantomR(owner, id, rank, center, now);
            case "warden_darkness_sonic" -> castWardenR(owner, id, rank, center, now);
            default -> false;
        };
    }

    // =========================================================================
    // 1. GHAST: Ping-Pong Fireball, Resonance Bell & Xerath Artillery Stance
    // =========================================================================
    private static void triggerGhastEcho(ServerPlayer owner, LivingEntity victim, String skillId, long now) {
        if (ArenaStatuses.has(owner, "break_passive") || !ArenaStatuses.has(victim, "ignite")) return;
        var icd = GHAST_ECHO_ICD.computeIfAbsent(owner.getUUID(), k -> new HashMap<>());
        if (icd.getOrDefault(victim.getUUID(), 0L) > now) return;
        icd.put(victim.getUUID(), now + sec(4.0));
        int tier = Math.min(3, (lv(owner) - 1) / 5);
        double dmg = 40 + tier * 16 + ap(owner) * 0.32;
        ArenaServer.damage(owner, victim, dmg, "magic", false, skillId);
        ArenaStatuses.apply(owner, victim, "mr_break", 10 + tier * 3, 60, 1, "", 1, true, now);
        ArenaServer.resource(owner, 8);
        EngineV2VisualEvents.area(owner, "ghast_echo", victim.getBoundingBox().getCenter(), 1.8, 8);
        CombatSounds.heroAt(owner, "passive_proc", victim.position());
    }

    private static void checkBellDetonation(ServerPlayer owner, Vec3 blastAt, double extraDmg, String skillId, long now) {
        GhastBell bell = GHAST_BELLS.get(owner.getUUID());
        if (bell == null || bell.until <= now) return;
        if (distSqr(owner, blastAt, bell.pos) <= 3.0 * 3.0) {
            GHAST_BELLS.remove(owner.getUUID());
            EngineV2VisualEvents.area(owner, "ghast_bell_boom", bell.pos, 4.5, 16);
            CombatSounds.skillById(owner, "feint", "impact", bell.pos);
            for (LivingEntity enemy : enemiesInRadius(owner, bell.pos, 4.5)) {
                ArenaServer.damage(owner, enemy, bell.dmg + extraDmg * 0.4, "magic", false, skillId);
                ArenaStatuses.apply(owner, enemy, "blind", 1, 20, 1, "", 1, false, now);
                triggerGhastEcho(owner, enemy, skillId, now);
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
            triggerGhastEcho(owner, enemy, ball.skillId, now);
            ArenaServer.damage(owner, enemy, ball.dmg, "magic", false, ball.skillId);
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
            triggerGhastEcho(owner, enemy, id, now);
            ArenaServer.damage(owner, enemy, dmg, "magic", false, id);
            ArenaStatuses.apply(owner, enemy, "slow", 0.32, 36, 1, "", 1, false, now);
        }
        return true;
    }

    private static boolean castGhastR(ServerPlayer owner, ArenaSkills skills, String id, int rank, Vec3 center, long now) {
        GhastArtillery st = GHAST_ARTILLERY.get(owner.getUUID());
        if (st != null && st.until > now && st.shotsLeft > 0) {
            // Fire one long-range mortar shell
            Vec3 targetAt = center != null ? clampReach(owner.position(), center, st.maxRange)
                    : owner.position().add(aimDir(owner, null).scale(Math.min(st.maxRange, 16.0)));
            targetAt = findFloorSpot(owner, targetAt, targetAt);
            double ramp = 1.0 + Math.min(3, st.streak) * 0.18;
            double dmg = st.baseDmg * ramp;
            GHAST_SHELLS.computeIfAbsent(owner.getUUID(), k -> new ArrayList<>())
                    .add(new PendingShell(targetAt, dmg, id, now + sec(0.55)));
            st.shotsLeft--;
            st.shotsFired++;
            EngineV2VisualEvents.area(owner, "ghast_mortar_warn", targetAt, 2.4, 11);
            if (st.shotsLeft <= 0) endGhastArtillery(owner, skills, false, now);
            return true;
        }
        GhastArtillery art = new GhastArtillery();
        art.rank = Math.clamp(rank, 1, 3);
        art.shotsLeft = 2 + art.rank; // 3 / 4 / 5 shells
        art.maxRange = 21.0 + art.rank * 5.0; // 26 / 31 / 36 blocks
        art.baseDmg = 115 + (art.rank - 1) * 50 + ap(owner) * 0.52;
        art.until = now + sec(9.0);
        art.skillId = id;
        GHAST_ARTILLERY.put(owner.getUUID(), art);
        ArenaStatuses.apply(owner, owner, STATUS_GHAST_ARTILLERY, 1, 180, 1, "", 1, false, now);
        EngineV2VisualEvents.area(owner, "ghast_ritual_stance", owner.position(), 2.8, 180);
        return true;
    }

    private static void endGhastArtillery(ServerPlayer owner, ArenaSkills skills, boolean refundIfUnused, long now) {
        GhastArtillery art = GHAST_ARTILLERY.remove(owner.getUUID());
        ArenaStatuses.remove(owner, STATUS_GHAST_ARTILLERY);
        if (art != null && refundIfUnused && art.shotsFired == 0 && skills != null) {
            skills.refundCooldown(art.skillId, 0.50, now);
        }
    }

    static boolean artilleryRooted(ServerPlayer owner) {
        GhastArtillery art = GHAST_ARTILLERY.get(owner.getUUID());
        return art != null && art.until > ArenaServer.now(owner);
    }

    // =========================================================================
    // 2. SILVERFISH: Burrowed Stance & Anti-Mage Mana Void
    // =========================================================================
    private static boolean castSilverfishQOrBurrow(ServerPlayer owner, String id, JsonObject e, int rank, Vec3 center, long now) {
        String mode = str(e, "mode", "gnaw");
        if (mode.equals("toggle")) {
            if (BURROW_CD.getOrDefault(owner.getUUID(), 0L) > now) return false;
            boolean next = !BURROWED.getOrDefault(owner.getUUID(), false);
            BURROWED.put(owner.getUUID(), next);
            BURROW_CD.put(owner.getUUID(), now + sec(4.0));
            if (next) {
                ArenaStatuses.apply(owner, owner, STATUS_SILVERFISH_BURROW, 0.24 + lv(owner) * 0.006, 600, 1, "", 1, true, now);
                EngineV2VisualEvents.area(owner, "silverfish_burrow", owner.position(), 1.8, 16);
            } else {
                ArenaStatuses.remove(owner, STATUS_SILVERFISH_BURROW);
                unburrowUpheaval(owner, id, rank, now);
            }
            return true;
        }
        // Q gnaw: burrowed = 10.5m stone bolt; unburrowed (or enemy nearby) = knockup + silence + drain
        boolean burrowed = BURROWED.getOrDefault(owner.getUUID(), false);
        LivingEntity closeEnemy = nearestEnemy(owner, owner.position(), 3.0);
        if (burrowed && closeEnemy == null) {
            Vec3 dir = aimDir(owner, center);
            Vec3 start = owner.position().add(0, 0.5, 0);
            Vec3 end = start.add(dir.scale(10.5));
            double dmg = 60 + (rank - 1) * 25 + ap(owner) * 0.55;
            EngineV2VisualEvents.beam(owner, "silverfish_bolt", start, end, 10);
            List<LivingEntity> hits = enemiesOnLine(owner, start, end, 0.9);
            if (!hits.isEmpty()) {
                LivingEntity victim = hits.get(0);
                ArenaServer.damage(owner, victim, dmg, "magic_projectile", false, id);
                ArenaStatuses.apply(owner, victim, RevealMark.KEY, 1, 60, 1, "", 1, false, now);
                ArenaStatuses.apply(owner, victim, SilverfishEffects.DRAIN, 8 + rank * 2, 60, 1, "", 1, false, now);
            }
            return true;
        }
        if (burrowed) {
            BURROWED.put(owner.getUUID(), false);
            ArenaStatuses.remove(owner, STATUS_SILVERFISH_BURROW);
        }
        return unburrowUpheaval(owner, id, rank, now);
    }

    private static boolean unburrowUpheaval(ServerPlayer owner, String id, int rank, long now) {
        double dmg = 70 + (rank - 1) * 26 + ap(owner) * 0.55;
        EngineV2VisualEvents.area(owner, "silverfish_unburrow", owner.position(), 3.0, 14);
        CombatSounds.skillById(owner, id, "impact", owner.position());
        for (LivingEntity enemy : enemiesInRadius(owner, owner.position(), 3.0)) {
            ArenaServer.damage(owner, enemy, dmg, "magic", false, id);
            ArenaStatuses.apply(owner, enemy, "airborne", 0.45, 16, 1, "", 1, false, now);
            ArenaStatuses.apply(owner, enemy, "silence", 1, 12, 1, "", 1, false, now);
            ArenaStatuses.apply(owner, enemy, SilverfishEffects.DRAIN, 10 + rank * 2, 60, 1, "", 1, false, now);
        }
        return true;
    }

    private static boolean castSilverfishR(ServerPlayer owner, String id, int rank, LivingEntity target, Vec3 center, long now) {
        LivingEntity primary = (target instanceof ServerPlayer && ArenaFields.recipient(owner, target, "enemy"))
                ? target : enemiesInRadius(owner, center != null ? center : owner.position(), 9.5).stream()
                .filter(e -> e instanceof ServerPlayer).findFirst().orElse(nearestEnemy(owner, owner.position(), 9.5));
        if (primary == null) return false;
        Vec3 dir = primary.position().subtract(owner.position()).multiply(1, 0, 1);
        dir = dir.lengthSqr() < 1e-4 ? aimDir(owner, center) : dir.normalize();
        Vec3 lineEnd = owner.position().add(dir.scale(12.0));
        double baseDmg = 135 + (rank - 1) * 65 + ap(owner) * 0.72;
        EngineV2VisualEvents.beam(owner, "silverfish_fault", owner.position().add(0, 0.2, 0), lineEnd.add(0, 0.2, 0), 16);
        for (LivingEntity enemy : enemiesOnLine(owner, owner.position(), lineEnd, 1.35)) {
            ArenaServer.damage(owner, enemy, baseDmg, "magic", false, id);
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
    // 3. VEX: Kayn Wall-Phase, Fizz Blade-Perch & Shadow Infest
    // =========================================================================
    private static VexState vex(ServerPlayer owner) {
        return VEXES.computeIfAbsent(owner.getUUID(), k -> new VexState());
    }

    private static boolean castVexW(ServerPlayer owner, String id, int rank, long now) {
        boolean inCombat = vex(owner).recentDamaged.values().stream().anyMatch(t -> t > now - sec(3.0));
        int durLegacy = inCombat ? 30 : 70; // 1.5s in combat, 3.5s OOC
        ArenaStatuses.apply(owner, owner, STATUS_VEX_WALL_PHASE, 0.40, durLegacy, 1, "", 1, false, now);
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
        if (v.infestHost != null && v.infestUntil > now) {
            // Recast burst dash out
            LivingEntity host = v.infestHost;
            double dmg = v.infestDmg;
            v.infestHost = null;
            v.infestUntil = 0;
            ArenaStatuses.remove(owner, "invulnerable");
            ArenaStatuses.remove(owner, "invisible");
            Vec3 dir = aimDir(owner, center);
            Vec3 outPos = findFloorSpot(owner, host.position().add(dir.scale(4.0)), host.position());
            if (ServerMotion.canPlace(owner, outPos)) ServerMotion.commitWallBlink(owner, outPos, ArenaServer.inputSequence(owner));
            if (host.isAlive()) ArenaServer.damage(owner, host, dmg, "magic", false, id);
            if (skills != null) skills.refundCooldown("w", 1.0, now);
            EngineV2VisualEvents.beam(owner, "vex_infest_exit", host.position(), outPos, 12);
            CombatSounds.skillById(owner, id, "impact", host.position());
            return true;
        }
        LivingEntity host = (target instanceof ServerPlayer && ArenaFields.recipient(owner, target, "enemy"))
                ? target : nearestEnemy(owner, center != null ? center : owner.position(), 7.5);
        if (host == null || distSqr(owner, owner.position(), host.position()) > 7.8 * 7.8) return false;
        if (v.recentDamaged.getOrDefault(host.getUUID(), 0L) < now - sec(4.5)) return false;
        v.infestHost = host;
        v.infestUntil = now + sec(1.5);
        v.infestDmg = 155 + (rank - 1) * 75 + ap(owner) * 0.78;
        ArenaStatuses.apply(owner, owner, "invulnerable", 1, 30, 1, "", 1, false, now);
        ArenaStatuses.apply(owner, owner, "invisible", 1, 30, 1, "", 1, false, now);
        EngineV2VisualEvents.on(owner, host, "vex_infest", host.position().add(0, 1.0, 0), Vec3.ZERO, 30);
        return true;
    }

    // =========================================================================
    // 4. PHANTOM: Blood Mark & Nocturne Nightfall Raid
    // =========================================================================
    private static boolean castPhantomR(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        // Inflict 3s Nearsight on all enemy heroes in room/level
        for (ServerPlayer enemy : owner.level().players()) {
            if (!ArenaFields.recipient(owner, enemy, "enemy") || !available(enemy)) continue;
            ArenaStatuses.apply(owner, enemy, STATUS_NEARSIGHT, 6.0, 60, 1, "", 1, false, now);
        }
        Vec3 dir = aimDir(owner, center);
        Vec3 from = owner.position();
        Vec3 dest = findFloorSpot(owner, from.add(dir.scale(14.0)), from.add(dir.scale(8.0)));
        double dmg = 145 + (rank - 1) * 65 + bonusAd(owner) * 0.85;
        EngineV2VisualEvents.beam(owner, "phantom_raid", from.add(0, 1.0, 0), dest.add(0, 1.0, 0), 18);
        for (LivingEntity enemy : enemiesOnLine(owner, from, dest, 2.4)) {
            ArenaServer.damage(owner, enemy, dmg, "physical", false, id);
            ArenaStatuses.apply(owner, enemy, STATUS_PHANTOM_MARK, 1, 100, 1, "", 1, true, now);
            ArenaStatuses.apply(owner, enemy, RevealMark.KEY, 1, 80, 1, "", 1, true, now);
        }
        if (ServerMotion.canPlace(owner, dest)) {
            ServerMotion.wallFlight(owner, dest, 12, 1.2f);
        }
        return true;
    }

    // =========================================================================
    // 5. WARDEN: Piercing Darkness Sonic Boom & Tremor Sonar
    // =========================================================================
    private static boolean castWardenR(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        Vec3 start = owner.position().add(0, 1.1, 0);
        Vec3 end = start.add(dir.scale(13.0));
        double dmg = 160 + (rank - 1) * 75 + ap(owner) * 0.70;
        EngineV2VisualEvents.beam(owner, "warden_sonic", start, end, 16);
        for (LivingEntity enemy : enemiesOnLine(owner, start, end, 1.45)) {
            int echoes = ArenaStatuses.stacks(enemy, "sculk_echo");
            ArenaServer.damage(owner, enemy, dmg, "magic", false, id);
            ArenaStatuses.apply(owner, enemy, STATUS_NEARSIGHT, 6.0, 40, 1, "", 1, false, now);
            if (echoes >= 3) {
                ArenaStatuses.consumeStacks(enemy, "sculk_echo", 3);
                ArenaServer.damage(owner, enemy, 85 + (rank - 1) * 40 + enemy.getMaxHealth() * 0.06, "true", false, id);
                ArenaStatuses.apply(owner, enemy, "fear", 1, 20, 1, "", 1, false, now);
            }
        }
        return true;
    }

    // =========================================================================
    // Tick & Hooks
    // =========================================================================
    static void tickPlayer(ServerPlayer owner, ArenaSkills skills, long now) {
        switch (ArenaServer.heroId(owner)) {
            case "ghast" -> tickGhast(owner, skills, now);
            case "silverfish" -> tickSonar(owner, 13.0, "silverfish_sonar", now);
            case "warden" -> tickSonar(owner, 13.0, "warden_sonar", now);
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
                EngineV2VisualEvents.area(owner, "ghast_mortar_boom", sh.at, 2.4, 14);
                CombatSounds.skillById(owner, sh.skillId, "impact", sh.at);
                boolean hitHero = false;
                for (LivingEntity enemy : enemiesInRadius(owner, sh.at, 2.4)) {
                    triggerGhastEcho(owner, enemy, sh.skillId, now);
                    ArenaServer.damage(owner, enemy, sh.dmg, "magic", false, sh.skillId);
                    ArenaStatuses.apply(owner, enemy, "ignite", 14 + lv(owner) * 2.0, 40, 1, "", 1, false, now);
                    if (enemy instanceof ServerPlayer) hitHero = true;
                }
                checkBellDetonation(owner, sh.at, sh.dmg, sh.skillId, now);
                GhastArtillery cur = GHAST_ARTILLERY.get(owner.getUUID());
                if (cur != null) cur.streak = hitHero ? Math.min(3, cur.streak + 1) : 0;
            }
        }
    }

    private static void tickSonar(ServerPlayer owner, double radius, String fxKey, long now) {
        if (now % sec(0.5) != 0 || ArenaStatuses.has(owner, "break_passive")) return;
        for (LivingEntity enemy : enemiesInRadius(owner, owner.position(), radius)) {
            if (enemy instanceof ServerPlayer p && p.isShiftKeyDown()) continue;
            if (enemy.getDeltaMovement().horizontalDistanceSqr() > 0.0004 || enemy instanceof ServerPlayer) {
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
            } else if (inWall && !v.wasInWall) {
                ArenaServer.heal(owner, owner, 45 + lv(owner) * 8.0 + ap(owner) * 0.25);
            }
        }
        if (v.wasInWall && !inWall) {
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
                ArenaServer.damage(owner, enemy, v.perchDmg, "magic", false, "e");
                ArenaStatuses.apply(owner, enemy, "slow", 0.35, 30, 1, "", 1, false, now);
            }
        }
        if (v.infestHost != null) {
            if (v.infestUntil <= now || !v.infestHost.isAlive()) {
                LivingEntity host = v.infestHost;
                double dmg = v.infestDmg;
                v.infestHost = null;
                v.infestUntil = 0;
                ArenaStatuses.remove(owner, "invulnerable");
                ArenaStatuses.remove(owner, "invisible");
                if (host.isAlive()) ArenaServer.damage(owner, host, dmg, "magic", false, "r");
            } else {
                ServerMotion.commitCarried(owner, v.infestHost.position().add(0, 0.9, 0), Vec3.ZERO);
            }
        }
    }

    private static void tickPhantom(ServerPlayer owner, long now) {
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
        if ("vex".equals(hero)) {
            VexState v = vex(source);
            v.recentDamaged.put(target.getUUID(), now);
            if (v.empoweredUntil > now && target instanceof ServerPlayer) {
                v.empoweredUntil = 0;
                double bonus = 32 + 7.0 * lv(source) + ap(source) * 0.35;
                ArenaServer.damage(source, target, bonus, "magic", false, "passive");
                ArenaStatuses.apply(source, target, "silence", 1, 10, 1, "", 1, true, now);
                ArenaServer.resource(source, 20);
            }
        }
        if ("phantom".equals(hero) && ArenaStatuses.hasFrom(target, STATUS_PHANTOM_MARK, source)) {
            var icd = PHANTOM_PROC_ICD.computeIfAbsent(source.getUUID(), k -> new HashMap<>());
            if (icd.getOrDefault(target.getUUID(), 0L) <= now) {
                icd.put(target.getUUID(), now + sec(6.0));
                ArenaServer.damage(source, target, 28 + 5.0 * lv(source) + bonusAd(source) * 0.35, "physical", false, "nightfall");
                ArenaServer.resource(source, 18);
            }
        }
        // Enemy basic attack hitting an active Ghast Q ball deflects it back toward Ghast!
        if (basic && !GHAST_BALLS.isEmpty()) {
            for (var entry : GHAST_BALLS.entrySet()) {
                GhastBall ball = entry.getValue();
                if (!ball.returning && ball.until > now && distSqr(source, source.position(), ball.pos) <= 3.5 * 3.5) {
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
            return v != null && v.infestHost != null && v.infestUntil > now;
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
                        burrowed ? "移速提升且可隔墙听声，Q发射钻地碎石弹。" : "Q破土顶飞并沉默敌人。",
                        "按潜行切换潜地/地面姿态（冷却4秒）。"));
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
        VEXES.remove(id);
        PHANTOM_PROC_ICD.remove(id);
    }

    static void reset() {
        GHAST_BALLS.clear();
        GHAST_BELLS.clear();
        GHAST_ARTILLERY.clear();
        GHAST_SHELLS.clear();
        GHAST_ECHO_ICD.clear();
        BURROWED.clear();
        BURROW_CD.clear();
        VEXES.clear();
        PHANTOM_PROC_ICD.clear();
    }
}
