package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.BlazeOrbitRange;
import dev.mobarena.fullmod.engine.EngineClock;
import java.util.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static dev.mobarena.fullmod.server.EngineV2Mechanics.*;

/**
 * Engine V2 Module 1: Spatial Anchors, Refractive Prisms, Orbiting Rods, Hidden Heart & Multi-Head Turrets.
 * Covers: shulker, guardian, blaze, creaking, wither.
 */
final class EngineV2SpatialAnchors {
    // ---- Shulker (Evolving 1 -> 2 -> 3 Purpur Turret Shells!) ----
    static final class ShellNode {
        Vec3 pos;
        long nextVisualRefresh;
        long nextTurretShot;
        ShellNode(Vec3 pos) { this.pos = pos; }
    }
    private static final class ShulkerShell {
        final List<ShellNode> nodes = new ArrayList<>();
        ServerPlayer attachedAlly;
        ShellNode attachedShell;
        long attachUntil;
        long stillSince;
        boolean closeShown;
        Vec3 lastOwnerPos;
        long pendingWAt = -1;
        List<Vec3> pendingWPositions = List.of();
        double pendingWDmg;
        long pendingRAt = -1;
        List<Vec3> pendingRPositions = List.of();
        double pendingRDmg;
    }
    private static final Map<UUID, ShulkerShell> SHELLS = new HashMap<>();

    // ---- Guardian ----
    private static final class PrismNode {
        Vec3 pos;
        double yaw;
        long until;
        PrismNode(Vec3 pos, double yaw, long until) { this.pos = pos; this.yaw = yaw; this.until = until; }
    }
    private static final class LaserTether {
        final LivingEntity target;
        final PrismNode prism;
        final double tickDmg;
        final String skillId;
        long nextTick;
        int ticksLeft;
        LaserTether(LivingEntity target, PrismNode prism, double tickDmg, String skillId, long nextTick, int ticksLeft) {
            this.target = target; this.prism = prism; this.tickDmg = tickDmg; this.skillId = skillId;
            this.nextTick = nextTick; this.ticksLeft = ticksLeft;
        }
    }
    private static final class FusionBeam {
        Vec3 dir;
        final double tickDmg;
        final String skillId;
        final long startedAt;
        final long endAt;
        long nextDamageTick;
        long nextVfxTick;
        int ticksLeft;
        FusionBeam(Vec3 dir, double tickDmg, String skillId, long startedAt, long endAt, int ticksLeft) {
            this.dir = dir; this.tickDmg = tickDmg; this.skillId = skillId;
            this.startedAt = startedAt; this.endAt = endAt;
            this.nextDamageTick = startedAt; this.nextVfxTick = startedAt; this.ticksLeft = ticksLeft;
        }
    }
    enum BeamHit { NORMAL, CROSS, SKIP }

    /** One ledger per E cast or R pulse. Only a settled primary hit can earn one prism crossing. */
    static final class BeamHits {
        private final Map<UUID, BeamHit> remaining = new HashMap<>();
        private final Set<PrismNode> flashed = new HashSet<>();

        void primary(UUID target, boolean landed) {
            remaining.put(target, landed ? BeamHit.CROSS : BeamHit.SKIP);
        }

        BeamHit branch(UUID target, boolean refracted) {
            BeamHit prior = remaining.putIfAbsent(target, BeamHit.SKIP);
            if (prior == null) return BeamHit.NORMAL;
            if (!refracted || prior != BeamHit.CROSS) return BeamHit.SKIP;
            remaining.put(target, BeamHit.SKIP);
            return BeamHit.CROSS;
        }
    }

    private static final class PrismBolt {
        final Vec3 start;
        Vec3 pos;
        final Vec3 dir;
        double rem;
        final double dmg;
        final String skillId;
        final long until;
        boolean splitDone;
        final BeamHits hit = new BeamHits();
        PrismBolt(Vec3 start, Vec3 dir, double rem, double dmg, String skillId, long until) {
            this.start = start; this.pos = start; this.dir = dir; this.rem = rem;
            this.dmg = dmg; this.skillId = skillId; this.until = until;
        }
    }

    private static final Map<UUID, List<PrismNode>> PRISMS = new HashMap<>();
    private static final Map<UUID, LaserTether> TETHERS = new HashMap<>();
    private static final Map<UUID, FusionBeam> FUSION_BEAMS = new HashMap<>();
    private static final Map<UUID, PrismBolt> PRISM_BOLTS = new HashMap<>();

    // ---- Blaze ----
    private static final class BlazeState {
        double orbitAngle;
        long expandUntil;
        long overheatUntil;
        final Map<UUID, Long> rodHitIcd = new HashMap<>();
        final List<FireWire> wires = new ArrayList<>();
        final List<InfernoCarpet> carpets = new ArrayList<>();
    }
    private record FireWire(Vec3 a, Vec3 b, double dmg, String skillId, long until, Set<UUID> hit) {}
    private record InfernoCarpet(Vec3 start, Vec3 end, double radius, double tickDmg, String skillId,
                                 StatusPulse pulse, long until) {}
    private static final Map<UUID, BlazeState> BLAZES = new HashMap<>();

    // ---- Creaking ----
    private static final class CreakingHeart {
        Vec3 pos;
        Vec3 reformPosition;
        int hp = 3;
        long reviveReadyAt;
        long reformAt = -1;
        long nextVisualRefresh;
    }
    private static final Map<UUID, CreakingHeart> HEARTS = new HashMap<>();

    // ---- Wither ----
    private static final class WitherState {
        int soulShards;
        long nextSideShot;
        long eclipseUntil;
        long nextEclipseTick;
        double eclipseTickDmg;
        double eclipseRecastDmg;
        Vec3 skullPos;
        Vec3 skullStart;
        Vec3 skullEnd;
        Vec3 skullDir;
        double skullRem;
        double skullDmg;
        long skullUntil;
    }
    private static final Map<UUID, WitherState> WITHERS = new HashMap<>();

    public static boolean isWitherStorm(ServerPlayer owner) {
        if (owner == null || !"wither".equals(ArenaServer.heroId(owner))) return false;
        WitherState w = WITHERS.get(owner.getUUID());
        return w != null && w.eclipseUntil > ArenaServer.now(owner);
    }

    private EngineV2SpatialAnchors() {}

    static boolean executeEffect(ArenaSkills skills, ServerPlayer owner, ArenaSummons summons, String id,
                                 JsonObject e, LivingEntity target, double amount, int rank,
                                 Vec3 center, boolean passive, long now, Vec3 origin) {
        String type = str(e, "type", "");
        return switch (type) {
            case "shulker_shell_command" -> castShulkerQ(owner, id, rank, center, now);
            case "shulker_levitate_field" -> castShulkerW(owner, id, rank, now);
            case "shulker_teleport_box" -> castShulkerE(owner, id, rank, center, now);
            case "shulker_singularity" -> castShulkerR(owner, id, rank, now);
            case "guardian_laser_tether" -> castGuardianQ(owner, id, rank, target, center, now);
            case "guardian_prism_node" -> castGuardianW(owner, id, center, now);
            case "guardian_prism_slice" -> castGuardianE(owner, id, rank, center, now);
            case "guardian_fusion_beam" -> castGuardianR(owner, id, rank, center, now);
            case "blaze_orbit_salvo" -> castBlazeQ(owner, id, amount, center, now);
            case "blaze_fire_tripwire" -> castBlazeW(owner, id, amount, center, now);
            case "blaze_ember_siphon" -> castBlazeE(owner, id, amount, rank, now);
            case "blaze_inferno_line" -> castBlazeR(owner, id, amount, center, now);
            case "creaking_heart_plant" -> castCreakingHeart(owner, center, now);
            case "creaking_gaze_strike" -> castCreakingGaze(owner, id, e, rank, center, now);
            case "wither_blue_skull" -> castWitherQ(owner, id, rank, center, now);
            case "wither_soul_eclipse" -> castWitherR(owner, id, rank, now);
            default -> false;
        };
    }

    // =========================================================================
    // 1. SHULKER: Evolving 1 -> 2 -> 3 Armored Purpur Turret Shells
    // =========================================================================
    private static int shulkerMaxShells(ServerPlayer owner) {
        int level = lv(owner);
        return level >= 11 ? 3 : level >= 6 ? 2 : 1;
    }

    private static ShulkerShell shell(ServerPlayer owner, long now) {
        return SHELLS.computeIfAbsent(owner.getUUID(), k -> {
            var s = new ShulkerShell();
            Vec3 init = owner.position().add(0, 0.95, 0);
            s.nodes.add(new ShellNode(init));
            s.lastOwnerPos = owner.position();
            s.stillSince = now;
            return s;
        });
    }

    static List<Vec3> shulkerActivePositions(ServerPlayer owner, long now) {
        ShulkerShell s = shell(owner, now);
        Vec3 attached = s.attachedAlly != null && s.attachUntil > now && alliedHero(owner, s.attachedAlly)
                ? s.attachedAlly.position().add(0, 1.1, 0) : null;
        return shellCastPositions(s.nodes, s.attachedShell, attached, owner.position().add(0, 0.95, 0));
    }

    /** E moves one shell's W/R origin. Its parked position cannot also resolve the cast. */
    static List<Vec3> shellCastPositions(List<ShellNode> nodes, ShellNode carried, Vec3 attached, Vec3 fallback) {
        List<Vec3> list = new ArrayList<>();
        for (ShellNode n : nodes) {
            Vec3 at = n == carried && attached != null ? attached : n.pos;
            if (at != null) list.add(at);
        }
        if (list.isEmpty()) list.add(fallback);
        return list;
    }

    private static boolean castShulkerQ(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        ShulkerShell s = shell(owner, now);
        int cap = shulkerMaxShells(owner);
        Vec3 dest = center != null ? clampReach(owner.position(), center, 11.0)
                : owner.position().add(aimDir(owner, null).scale(9.0));
        dest = findFloorSpot(owner, dest, dest).add(0, 0.95, 0);
        Vec3 from;
        ShellNode node;
        if (s.nodes.size() < cap) {
            from = owner.position().add(0, 0.95, 0);
            node = new ShellNode(dest);
            s.nodes.add(node);
        } else {
            node = s.nodes.remove(0);
            from = node.pos != null ? node.pos : owner.position().add(0, 0.95, 0);
            if (node.pos != null) EngineV2VisualEvents.end(owner, "shulker_core", node.pos);
            node.pos = dest;
            node.nextVisualRefresh = 0;
            s.nodes.add(node);
        }
        double lineDmg = 50 + (rank - 1) * 22 + ap(owner) * 0.45;
        double boltDmg = 34 + (rank - 1) * 14 + ap(owner) * 0.30;
        EngineV2VisualEvents.beam(owner, "shulker_move", from, dest, 10);
        Vec3 travelDir = dest.subtract(from).multiply(1, 0, 1);
        double travelDist = travelDir.length();
        Vec3 finalDest = dest;
        if (travelDist > 0.4) {
            EngineV2Projectile.launch(owner, from, travelDir.normalize(), travelDist, 1.45, 1.35, false, (enemy, pt, hitNow) -> {
                ArenaServer.damage(owner, enemy, lineDmg, "magic", false, id);
                return false;
            }, (endPt, hitE, hitW, finNow) -> fireShulkerHomingBolt(owner, finalDest, boltDmg, id, finNow));
        } else {
            fireShulkerHomingBolt(owner, finalDest, boltDmg, id, now);
        }
        EngineV2VisualEvents.area(owner, "shulker_core", dest, 1.1, 44);
        node.nextVisualRefresh = now + sec(1.0);
        node.nextTurretShot = now + sec(1.6);
        return true;
    }

    private static void fireShulkerHomingBolt(ServerPlayer owner, Vec3 origin, double boltDmg, String id, long now) {
        LivingEntity homing = nearestEnemy(owner, origin, 5.5);
        if (homing == null) return;
        EngineV2VisualEvents.beam(owner, "shulker_bolt", origin, homing.getBoundingBox().getCenter(), 10);
        if (!ArenaStatuses.interceptProjectile(owner, homing, origin)
                && ArenaServer.damage(owner, homing, boltDmg, "magic_projectile", false, id)) {
            ArenaStatuses.apply(owner, homing, "exposed", 0.12, 60, 1, "", 1, false, now);
        }
    }

    private static boolean castShulkerW(ServerPlayer owner, String id, int rank, long now) {
        ShulkerShell s = shell(owner, now);
        List<Vec3> positions = shulkerActivePositions(owner, now);
        s.pendingWPositions = positions;
        s.pendingWDmg = 70 + (rank - 1) * 28 + ap(owner) * 0.58;
        s.pendingWAt = now + sec(0.40);
        for (Vec3 at : positions) {
            EngineV2VisualEvents.area(owner, "shulker_levitate_warn", at, 2.4, 8);
        }
        return true;
    }

    private static boolean castShulkerE(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        ShulkerShell s = shell(owner, now);
        // Recast while attached to an ally teleports ally directly to Shulker!
        if (s.attachedAlly != null && s.attachedAlly != owner && s.attachUntil > now && alliedHero(owner, s.attachedAlly)) {
            ServerPlayer ally = s.attachedAlly;
            EngineV2VisualEvents.on(owner, ally, "shulker_box", ally.position(), Vec3.ZERO, 0);
            s.attachedAlly = null;
            s.attachedShell = null;
            s.attachUntil = 0;
            Vec3 landing = findFloorSpot(ally, owner.position().add(0.8, 0, 0.8), owner.position());
            if (ServerMotion.canPlace(ally, landing)) {
                Vec3 departure = ally.position();
                ServerMotion.commitWallBlink(ally, landing, 0);
                ArenaStatuses.clearSlows(ally);
                EngineV2VisualEvents.beam(owner, "shulker_tp", departure, landing, 12);
                return true;
            }
            return false;
        }
        Vec3 pick = center != null ? center : owner.position();
        ServerPlayer chosen = alliesInRadius(owner, owner.position(), 11.0, false).stream()
                .min(Comparator.comparingDouble(a -> distSqr(owner, a.position(), pick)))
                .orElse(owner);
        s.attachedShell = s.nodes.isEmpty() ? null : s.nodes.get(0);
        Vec3 from = s.attachedShell == null ? owner.position().add(0, 0.95, 0) : s.attachedShell.pos;
        s.attachedAlly = chosen;
        s.attachUntil = now + sec(3.0);
        double shieldAmt = 75 + (rank - 1) * 30 + ap(owner) * 0.45;
        ArenaStatuses.shield(owner, chosen, shieldAmt, 60, "timed", 0, 1, now, id, "", "universal", "replace", false, false);
        EngineV2VisualEvents.beam(owner, "shulker_move", from, chosen.position().add(0, 1.1, 0), 10);
        EngineV2VisualEvents.on(owner, chosen, "shulker_box", chosen.position().add(0, 1.1, 0), Vec3.ZERO, 60);
        return true;
    }

    private static boolean castShulkerR(ServerPlayer owner, String id, int rank, long now) {
        ShulkerShell s = shell(owner, now);
        List<Vec3> positions = shulkerActivePositions(owner, now);
        s.pendingRPositions = positions;
        s.pendingRDmg = 145 + (rank - 1) * 70 + ap(owner) * 0.70;
        s.pendingRAt = now + sec(0.55);
        for (Vec3 at : positions) {
            EngineV2VisualEvents.area(owner, "shulker_singularity_warn", at, 3.6, 11);
        }
        return true;
    }

    // =========================================================================
    // 2. GUARDIAN: Refractive Prisms & Sweeping Fusion Beam
    // =========================================================================
    private static void applyPrismBrand(ServerPlayer owner, LivingEntity target, String skillId, long now) {
        if (ArenaStatuses.has(owner, "break_passive") || !ArenaFields.recipient(owner, target, "enemy")) return;
        if (!ArenaStatuses.apply(owner, target, STATUS_PRISM_BRAND, 1, 90, 1, "", 1, true, now)) return;
        if (ArenaStatuses.consumeStacksFrom(owner, target, STATUS_PRISM_BRAND, 3)) {
            double trueDmg = 32 + 8.0 * lv(owner) + ap(owner) * 0.35;
            if (!ArenaServer.damage(owner, target, trueDmg, "true", false, skillId)) return;
            EngineV2VisualEvents.area(owner, "guardian_brand_pop", target.getBoundingBox().getCenter(), 1.6, 8);
            CombatSounds.heroAt(owner, "passive_proc", target.position());
        }
    }

    private static boolean castGuardianW(ServerPlayer owner, String id, Vec3 center, long now) {
        Vec3 aim = aimDir(owner, center);
        double yaw = Math.atan2(aim.z, aim.x);
        Vec3 dest = center != null ? clampReach(owner.position(), center, 12.0)
                : owner.position().add(aim.scale(7.5));
        dest = findFloorSpot(owner, dest, dest).add(0, 1.1, 0);
        var list = PRISMS.computeIfAbsent(owner.getUUID(), k -> new ArrayList<>());
        list.removeIf(p -> p.until <= now);
        while (list.size() >= 2) {
            PrismNode old = list.remove(0);
            EngineV2VisualEvents.end(owner, "guardian_prism", old.pos);
        }
        list.add(new PrismNode(dest, yaw, now + sec(14.0)));
        EngineV2VisualEvents.beam(owner, "guardian_refract", owner.getEyePosition(), dest, 8);
        // Encode prism orientation yaw in data.y so client aim preview computes identical Snell refraction!
        EngineV2VisualEvents.areaDir(owner, "guardian_prism", dest, new Vec3(0.9, yaw, 0), 280);
        return true;
    }

    private static PrismNode nearestPrism(ServerPlayer owner, Vec3 point, double radius, long now) {
        var list = PRISMS.get(owner.getUUID());
        if (list == null) return null;
        return list.stream().filter(p -> p.until > now && distSqr(owner, p.pos, point) <= radius * radius)
                .min(Comparator.comparingDouble(p -> distSqr(owner, p.pos, point)))
                .orElse(null);
    }

    private static boolean castGuardianQ(ServerPlayer owner, String id, int rank, LivingEntity target, Vec3 center, long now) {
        double tickDmg = 34 + (rank - 1) * 14 + ap(owner) * 0.36;
        Vec3 aimPoint = center != null ? center : owner.position().add(aimDir(owner, null).scale(8.0));
        PrismNode prism = nearestPrism(owner, aimPoint, 2.2, now);
        if (prism != null && distSqr(owner, owner.position(), prism.pos) <= 10.5 * 10.5) {
            TETHERS.put(owner.getUUID(), new LaserTether(null, prism, tickDmg, id, now, 4));
            EngineV2VisualEvents.on(owner, owner, "guardian_laser_prism", owner.position(), prism.pos, 44);
            return true;
        }
        LivingEntity victim = (target != null && ArenaFields.recipient(owner, target, "enemy")
                && distSqr(owner, owner.position(), target.position()) <= 10.5 * 10.5)
                ? target : nearestEnemy(owner, aimPoint, 4.0);
        if (victim == null) victim = nearestEnemy(owner, owner.position(), 10.0);
        if (victim == null) return false;
        TETHERS.put(owner.getUUID(), new LaserTether(victim, null, tickDmg, id, now, 4));
        // Live 60 FPS actor-to-target laser tether (never freezes in midair when Guardian walks!)
        EngineV2VisualEvents.on(owner, owner, "guardian_laser_live", owner.position(), new Vec3(victim.getId(), 0, 0), 44);
        return true;
    }

    private static boolean castGuardianE(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        // Guardian E (3技能): ALWAYS travels to the split point (enemy hit, E2 recast, wall, or 10.5m end)!
        PrismBolt active = PRISM_BOLTS.get(owner.getUUID());
        if (active != null && !active.splitDone && active.until > now) {
            splitPrismBolt(owner, active, null, now);
            PRISM_BOLTS.remove(owner.getUUID());
            return true;
        }
        Vec3 dir = aimDir(owner, center);
        Vec3 start = owner.getEyePosition().add(0, -0.22, 0);
        Vec3 maxEnd = start.add(dir.scale(10.5));
        var wall = ArenaFields.clip(owner, start, maxEnd);
        Vec3 clipEnd = wall.getType() != HitResult.Type.MISS ? wall.getLocation() : maxEnd;
        double maxDist = Math.max(0.8, start.distanceTo(clipEnd));
        int flightTicks = Math.max(4, (int) Math.round(maxDist / 1.05));
        double dmg = 78 + (rank - 1) * 30 + ap(owner) * 0.68;
        PrismBolt bolt = new PrismBolt(start, dir, maxDist, dmg, id, now + toEngine(flightTicks + 4));
        PRISM_BOLTS.put(owner.getUUID(), bolt);
        EngineV2VisualEvents.beam(owner, "guardian_tsplit_bolt", start, clipEnd, flightTicks);
        return true;
    }

    private static double guardianPrismRadius(ServerPlayer owner) {
        int wRank = Math.clamp(ArenaServer.rank(owner, 1), 1, 5);
        return 5.0 + wRank; // W Rank 1..5 -> 6 / 7 / 8 / 9 / 10 blocks!
    }

    private static void splitPrismBolt(ServerPlayer owner, PrismBolt bolt, PrismNode directHitPrism, long now) {
        if (bolt.splitDone) return;
        bolt.splitDone = true;
        EngineV2VisualEvents.end(owner, "guardian_tsplit_bolt", bolt.start);
        Vec3 pivot = bolt.pos;
        EngineV2VisualEvents.area(owner, "guardian_tsplit_node", pivot, 1.35, 10);
        CombatSounds.skillById(owner, bolt.skillId, "impact", pivot);
        var prisms = PRISMS.get(owner.getUUID());

        // If E directly struck a prism in flight, refract immediately through that prism's refraction chain!
        if (directHitPrism != null) {
            Set<PrismNode> visited = new HashSet<>();
            runPrismRefractionChain(owner, directHitPrism, bolt.dir, prisms, visited, 6.5, bolt.dmg, bolt.skillId,
                    bolt.hit, true, true, now);
            return;
        }

        // At split point (pivot): check a 6/7/8/9/10m circle (scales with W rank!) centered on pivot!
        // Independently for LEFT & RIGHT halves: whichever side has a prism within chainR bends its split arm into
        // the closest prism on that side (entering the Prism Refraction Chain); the other side keeps its 90° split!
        // If BOTH sides have prisms within chainR, BOTH arms bend into their respective prisms!
        double chainR = guardianPrismRadius(owner);
        double chainR2 = chainR * chainR;
        Vec3 left = new Vec3(-bolt.dir.z, 0, bolt.dir.x).normalize();
        Vec3 right = left.scale(-1);
        PrismNode leftPrism = null, rightPrism = null;
        double bestLeftSq = chainR2, bestRightSq = chainR2;
        if (prisms != null) {
            for (PrismNode p : prisms) {
                if (p.until <= now) continue;
                Vec3 toP = p.pos.subtract(pivot).multiply(1, 0, 1);
                double d2 = toP.lengthSqr();
                if (d2 > chainR2 || d2 < 0.04) continue;
                if (toP.dot(left) >= 0) {
                    if (d2 < bestLeftSq) { bestLeftSq = d2; leftPrism = p; }
                } else {
                    if (d2 < bestRightSq) { bestRightSq = d2; rightPrism = p; }
                }
            }
        }
        PrismNode[] sidePrisms = {leftPrism, rightPrism};
        Vec3[] defaultDirs = {left, right};
        for (int s = 0; s < 2; s++) {
            PrismNode chosen = sidePrisms[s];
            if (chosen != null) {
                Vec3 targetPos = chosen.pos.add(0, 0.55, 0);
                Vec3 inDir = targetPos.subtract(pivot).multiply(1, 0, 1);
                inDir = inDir.lengthSqr() > 1e-4 ? inDir.normalize() : defaultDirs[s];
                EngineV2VisualEvents.beam(owner, "guardian_tsplit_arm", pivot, targetPos, 11);
                damageGuardianBeamLine(owner, pivot, targetPos, 1.15, bolt.dmg, bolt.skillId, bolt.hit, true, false, now);
                Set<PrismNode> visited = new HashSet<>();
                // Avoid immediately re-bouncing into the opposite side's already-chosen split prism unless it's the only link
                runPrismRefractionChain(owner, chosen, inDir, prisms, visited, 6.5, bolt.dmg, bolt.skillId,
                        bolt.hit, true, true, now);
            } else {
                Vec3 armMax = pivot.add(defaultDirs[s].scale(6.8));
                var wall = ArenaFields.clip(owner, pivot, armMax);
                Vec3 armEnd = wall.getType() != HitResult.Type.MISS ? wall.getLocation() : armMax;
                EngineV2VisualEvents.beam(owner, "guardian_tsplit_arm", pivot, armEnd, 11);
                damageGuardianBeamLine(owner, pivot, armEnd, 1.15, bolt.dmg, bolt.skillId, bolt.hit, true, false, now);
            }
        }
    }

    /**
     * Shared Guardian E/R Prism Refraction Chain:
     * 1. From {@code current}, search within 5.0m for any UNVISITED live W Prism -> refract straight into it and recurse!
     * 2. If no unvisited prism exists within 5.0m -> exit along exact physical Snell's Law equilateral prism refraction!
     */
    private static void runPrismRefractionChain(ServerPlayer owner, PrismNode startPrism, Vec3 incidentDir,
                                                List<PrismNode> prisms, Set<PrismNode> visited, double exitLen,
                                                double dmg, String skillId, BeamHits alreadyHit,
                                                boolean isE, boolean applyDamage, long now) {
        PrismNode cur = startPrism;
        Vec3 inDir = incidentDir.multiply(1, 0, 1);
        inDir = inDir.lengthSqr() > 1e-4 ? inDir.normalize() : new Vec3(0, 0, 1);
        int hops = 0;
        while (cur != null && hops++ < 4) {
            visited.add(cur);
            Vec3 curPos = cur.pos.add(0, 0.55, 0);
            if (isE && applyDamage && alreadyHit.flashed.add(cur)) flashPrism(owner, cur.pos, dmg, skillId, now);
            // Priority check: any UNVISITED live prism within 6/7/8/9/10m (scales with W rank) of cur?
            double chainR = guardianPrismRadius(owner);
            PrismNode nextPrism = null;
            double bestSq = chainR * chainR;
            if (prisms != null) {
                for (PrismNode candidate : prisms) {
                    if (candidate.until <= now || visited.contains(candidate)) continue;
                    double d2 = candidate.pos.subtract(cur.pos).horizontalDistanceSqr();
                    if (d2 <= bestSq && d2 > 0.04) {
                        bestSq = d2;
                        nextPrism = candidate;
                    }
                }
            }
            if (nextPrism != null) {
                Vec3 nextPos = nextPrism.pos.add(0, 0.55, 0);
                EngineV2VisualEvents.beam(owner, isE ? "guardian_tsplit_arm" : "guardian_refract", curPos, nextPos, isE ? 12 : 5);
                if (applyDamage) {
                    damageGuardianBeamLine(owner, curPos, nextPos, isE ? 1.15 : 1.25,
                            isE ? dmg : dmg * 0.85, skillId, alreadyHit, isE, true, now);
                }
                Vec3 stepDir = nextPos.subtract(curPos).multiply(1, 0, 1);
                inDir = stepDir.lengthSqr() > 1e-4 ? stepDir.normalize() : inDir;
                cur = nextPrism;
            } else {
                // Physical Snell's Law equilateral prism refraction!
                Vec3 outDir = dev.mobarena.fullmod.data.SkillShapeGeometry.refractEquilateralPrism(inDir, cur.yaw);
                Vec3 exitMax = curPos.add(outDir.scale(exitLen));
                var wall = ArenaFields.clip(owner, curPos, exitMax);
                Vec3 exitEnd = wall.getType() != HitResult.Type.MISS ? wall.getLocation() : exitMax;
                EngineV2VisualEvents.beam(owner, isE ? "guardian_tsplit_arm" : "guardian_refract", curPos, exitEnd, isE ? 12 : 5);
                if (applyDamage) {
                    damageGuardianBeamLine(owner, curPos, exitEnd, isE ? 1.15 : 1.25,
                            isE ? dmg : dmg * 0.85, skillId, alreadyHit, isE, true, now);
                }
                break;
            }
        }
    }

    private static void damageGuardianBeamLine(ServerPlayer owner, Vec3 a, Vec3 b, double width, double dmg,
                                               String skillId, BeamHits alreadyHit, boolean isE, boolean refracted, long now) {
        for (LivingEntity enemy : enemiesOnLine(owner, a, b, width)) {
            BeamHit hit = alreadyHit.branch(enemy.getUUID(), refracted);
            if (hit == BeamHit.NORMAL) {
                if (!ArenaServer.damage(owner, enemy, dmg, isE ? "magic_projectile" : "magic_area_periodic", false, skillId)) continue;
                if (isE) ArenaStatuses.apply(owner, enemy, "slow", 0.34, 30, 1, "", 1, false, now);
                applyPrismBrand(owner, enemy, skillId, now);
            } else if (hit == BeamHit.CROSS) {
                // Cross-beam overlap converts 35% of overlapping damage into true damage (Guardian W synergy!)
                ArenaServer.damage(owner, enemy, dmg * 0.35, isE ? "true" : "true_area_periodic", false, skillId);
            }
        }
    }

    private static void flashPrism(ServerPlayer owner, Vec3 pos, double dmg, String skillId, long now) {
        EngineV2VisualEvents.area(owner, "guardian_prism_flash", pos, 3.5, 14);
        for (LivingEntity enemy : enemiesInRadius(owner, pos, 3.5)) {
            if (!ArenaServer.damage(owner, enemy, dmg * 0.55, "magic", false, skillId)) continue;
            ArenaStatuses.apply(owner, enemy, "blind", 1, 22, 1, "", 1, false, now);
            applyPrismBrand(owner, enemy, skillId, now);
        }
    }

    private static boolean castGuardianR(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        double tickDmg = 26 + (rank - 1) * 12 + ap(owner) * 0.16;
        Vec3 dir = aimDir(owner, center);
        long endAt = now + sec(2.5);
        FUSION_BEAMS.put(owner.getUUID(), new FusionBeam(dir, tickDmg, id, now, endAt, 10));
        EngineV2VisualEvents.on(owner, owner, "guardian_fusion", owner.getEyePosition().add(0, -0.2, 0), dir.scale(15.5), 6);
        return true;
    }

    static JsonObject ownerProgressSnapshot(ServerPlayer owner, long now) {
        if (!"guardian".equals(ArenaServer.heroId(owner))) return null;
        FusionBeam beam = FUSION_BEAMS.get(owner.getUUID());
        if (beam != null && beam.ticksLeft > 0 && now < beam.endAt) {
            var value = new JsonObject();
            value.addProperty("kind", "channel");
            value.addProperty("skill", beam.skillId != null ? beam.skillId : "prism");
            value.addProperty("serial", 9210);
            value.addProperty("startedTick", beam.startedAt);
            value.addProperty("endTick", beam.endAt);
            value.addProperty("serverTick", now);
            return value;
        }
        return null;
    }

    // =========================================================================
    // 3. BLAZE: 12-Rod Rotating Orbit, White-Hot/Overheat & Fire Tripwire
    // =========================================================================
    private static BlazeState blaze(ServerPlayer owner) {
        return BLAZES.computeIfAbsent(owner.getUUID(), k -> new BlazeState());
    }

    /** Resume the current orbit when tracking starts, without replaying the cast or exposing a hidden owner. */
    static void replayBlazeOrbit(ServerPlayer viewer, ServerPlayer owner) {
        BlazeState b = BLAZES.get(owner.getUUID());
        if (b == null || !ArenaServer.active(owner) || !"blaze".equals(ArenaServer.heroId(owner))) return;
        long now = ArenaServer.now(owner);
        var orbit = BlazeOrbitRange.active(b.overheatUntil > now, b.expandUntil > now);
        if (orbit == BlazeOrbitRange.NORMAL || owner.level() != viewer.level() || viewer.distanceToSqr(owner) > 96 * 96
                || !MatchVision.allowEffect(viewer, owner.getId(), owner.position())
                || !ServerPlayNetworking.canSend(viewer, Wire.Fx.TYPE)) return;
        long until = orbit == BlazeOrbitRange.OVERHEATED ? b.overheatUntil : b.expandUntil;
        ServerPlayNetworking.send(viewer, new Wire.Fx(orbit.kind(), owner.getId(), owner.getX(), owner.getY(), owner.getZ(),
                (float)orbit.track, 0, 0, (int)(until - now)));
    }

    private static double blazeHeat(ServerPlayer owner) {
        var c = ArenaServer.combat(owner);
        return c == null ? 0 : c.resource();
    }

    private static double blazeHeatedDamage(ServerPlayer owner, double amount) {
        if (ArenaStatuses.has(owner, "break_passive")) return amount;
        return BlazeRules.heatedDamage(ArenaServer.definition(owner), blazeHeat(owner), amount);
    }

    private static void addBlazeHeat(ServerPlayer owner, double delta, long now) {
        ArenaServer.resource(owner, delta);
        if (blazeHeat(owner) >= 100) {
            BlazeState b = blaze(owner);
            if (b.overheatUntil <= now) {
                var orbit = BlazeOrbitRange.OVERHEATED;
                b.overheatUntil = now + sec(orbit.seconds());
                ArenaStatuses.apply(owner, owner, STATUS_BLAZE_OVERHEAT, 1, orbit.legacyTicks, 1, "", 1, true, now);
                ArenaStatuses.apply(owner, owner, "silence", 1, orbit.legacyTicks, 1, "", 1, true, now);
                EngineV2VisualEvents.area(owner, orbit.event, owner.position(), orbit.track, orbit.legacyTicks);
                CombatSounds.heroAt(owner, "passive_proc", owner.position());
            }
        }
    }

    private static boolean castBlazeQ(ServerPlayer owner, String id, double amount, Vec3 center, long now) {
        BlazeState b = blaze(owner);
        double dmg = blazeHeatedDamage(owner, amount);
        Vec3 dir = aimDir(owner, center);
        Vec3 start = owner.getEyePosition().add(0, -0.2, 0);
        var area = obj(obj(obj(ArenaServer.definition(owner), "skills"), id), "area");
        Vec3 aim = start.add(dir.scale(num(area, "length", 10.5)));
        var wall = ArenaFields.clip(owner, start, aim);
        Vec3 end = wall.getType() == HitResult.Type.MISS ? aim : wall.getLocation();
        double maxDist = start.distanceTo(end);
        EngineV2VisualEvents.beam(owner, "blaze_salvo", start, end, Math.max(6, (int) Math.ceil(maxDist / 1.35)));
        EngineV2Projectile.launch(owner, start, dir, maxDist, 1.35, num(area, "radius", .85), true, (first, contact, hitNow) -> {
            if (!ArenaStatuses.interceptProjectile(owner, first, start)
                    && ArenaServer.damage(owner, first, dmg, "magic_projectile", false, id)) {
                ArenaStatuses.apply(owner, first, "ignite", 12 + lv(owner) * 2.0, 50, 1, "", 1, false, hitNow);
                CombatSounds.skillById(owner, id, "hit", contact);
            }
            return true;
        }, (point, hitEnemy, hitWall, finNow) -> {
            // SignatureVisuals keys a projectile by its original segment, including direction.
            if (hitEnemy || hitWall) EngineV2VisualEvents.beam(owner, "blaze_salvo", start, end, 0);
        });
        var orbit = BlazeOrbitRange.EXPANDED;
        b.expandUntil = Math.max(b.expandUntil, now + sec(orbit.seconds()));
        addBlazeHeat(owner, 20, now);
        EngineV2VisualEvents.area(owner, orbit.event, owner.position(), orbit.track, orbit.legacyTicks);
        return true;
    }

    private static boolean castBlazeW(ServerPlayer owner, String id, double amount, Vec3 center, long now) {
        BlazeState b = blaze(owner);
        double dmg = blazeHeatedDamage(owner, amount);
        Vec3 dir = aimDir(owner, center);
        Vec3 perp = new Vec3(-dir.z, 0, dir.x).normalize();
        Vec3 mid = center != null ? clampReach(owner.position(), center, 9.0) : owner.position().add(dir.scale(5.5));
        Vec3 a = mid.add(perp.scale(-2.75));
        Vec3 c = mid.add(perp.scale(2.75));
        b.wires.add(new FireWire(a, c, dmg, id, now + sec(3.5), new HashSet<>()));
        addBlazeHeat(owner, 20, now);
        EngineV2VisualEvents.beam(owner, "blaze_wire", a.add(0, 0.5, 0), c.add(0, 0.5, 0), 70);
        return true;
    }

    private static boolean castBlazeE(ServerPlayer owner, String id, double dmg, int rank, long now) {
        ArenaServer.resource(owner, -30);
        int heroHits = 0;
        for (LivingEntity enemy : enemiesInRadius(owner, owner.position(), 6.5)) {
            if (!ArenaStatuses.has(enemy, "ignite")) continue;
            if (!ArenaServer.damage(owner, enemy, dmg, "magic", false, id)) continue;
            EngineV2VisualEvents.beam(owner, "blaze_siphon", enemy.getBoundingBox().getCenter(), owner.getBoundingBox().getCenter(), 10);
            if (enemy instanceof ServerPlayer) heroHits++;
        }
        double shield = (65 + (rank - 1) * 22 + ap(owner) * 0.45) * (1 + Math.min(3, heroHits) * 0.35);
        ArenaStatuses.shield(owner, owner, shield, 60, "timed", 0, 1, now, id, "", "universal", "replace", false, false);
        EngineV2VisualEvents.area(owner, "blaze_siphon_ring", owner.position(), 6.5, 12);
        return true;
    }

    private static boolean castBlazeR(ServerPlayer owner, String id, double tickDmg, Vec3 center, long now) {
        BlazeState b = blaze(owner);
        Vec3 dir = aimDir(owner, center);
        Vec3 start = owner.position().add(dir.scale(0.8));
        var area = obj(obj(obj(ArenaServer.definition(owner), "skills"), id), "area");
        Vec3 end = start.add(dir.scale(num(area, "length", 13.5)));
        b.carpets.add(new InfernoCarpet(start, end, num(area, "radius", 1.45), tickDmg, id,
                new StatusPulse(now, toEngine(10), true), now + sec(4.5)));
        if (blazeHeat(owner) < 50) ArenaServer.resource(owner, 50 - blazeHeat(owner));
        addBlazeHeat(owner, 30, now);
        EngineV2VisualEvents.beam(owner, "blaze_carpet", start.add(0, 0.12, 0), end.add(0, 0.12, 0), 90);
        return true;
    }

    // =========================================================================
    // 4. CREAKING: Hidden Heart Respawn & Gaze-Check Control
    // =========================================================================
    private static boolean castCreakingHeart(ServerPlayer owner, Vec3 center, long now) {
        CreakingHeart h = HEARTS.computeIfAbsent(owner.getUUID(), k -> new CreakingHeart());
        if (h.pos != null) EngineV2VisualEvents.end(owner, "creaking_heart", h.pos);
        Vec3 spot = center != null ? clampReach(owner.position(), center, 5.0) : owner.position();
        h.pos = findFloorSpot(owner, spot, owner.position());
        h.hp = 3;
        h.nextVisualRefresh = now + sec(2.0);
        EngineV2VisualEvents.beam(owner, "creaking_trail", owner.position().add(0, 0.35, 0), h.pos.add(0, 0.35, 0), 10);
        EngineV2VisualEvents.area(owner, "creaking_heart", h.pos, 0.9, 50);
        return true;
    }

    private static boolean castCreakingGaze(ServerPlayer owner, String id, JsonObject e, int rank, Vec3 center, long now) {
        String mode = str(e, "mode", "root");
        if (mode.equals("fear_ring")) {
            double dmg = 140 + (rank - 1) * 65 + bonusAd(owner) * 0.65;
            EngineV2VisualEvents.area(owner, "creaking_nightmare", owner.position(), 4.8, 16);
            for (LivingEntity enemy : enemiesInRadius(owner, owner.position(), 4.8)) {
                if (!ArenaServer.damage(owner, enemy, dmg, "magic", false, id)) continue;
                if (isFacing(enemy, owner.position())) {
                    ArenaStatuses.apply(owner, enemy, "slow", 0.50, 36, 1, "", 1, false, now);
                } else {
                    ArenaStatuses.apply(owner, enemy, "fear", 1, 30, 1, "", 1, false, now);
                }
            }
            return true;
        }
        // Q root line: roots enemies NOT looking at Creaking
        Vec3 dir = aimDir(owner, center);
        Vec3 end = owner.position().add(dir.scale(4.8));
        double dmg = 68 + (rank - 1) * 24 + bonusAd(owner) * 0.65;
        EngineV2VisualEvents.beam(owner, "creaking_roots", owner.position().add(0, 0.4, 0), end.add(0, 0.4, 0), 10);
        for (LivingEntity enemy : enemiesOnLine(owner, owner.position(), end, 1.25)) {
            if (!ArenaServer.damage(owner, enemy, dmg, "physical", false, id)) continue;
            if (!isFacing(enemy, owner.position())) {
                ArenaStatuses.apply(owner, enemy, "root", 1, 21, 1, "", 1, false, now);
            }
        }
        return true;
    }

    // =========================================================================
    // 5. WITHER: Dual Side-Head Auto-Turrets, Blue Skull & Soul Eclipse
    // =========================================================================
    private static WitherState wither(ServerPlayer owner) {
        return WITHERS.computeIfAbsent(owner.getUUID(), k -> new WitherState());
    }

    private static boolean castWitherQ(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        WitherState w = wither(owner);
        // Recast detonates in-flight blue skull early
        if (w.skullPos != null && w.skullUntil > now) {
            detonateBlueSkull(owner, w, id, now);
            return true;
        }
        Vec3 dir = aimDir(owner, center);
        w.skullPos = owner.getEyePosition().add(0, -0.2, 0);
        w.skullDir = dir;
        w.skullRem = 10.0;
        w.skullStart = w.skullPos;
        w.skullEnd = w.skullPos.add(dir.scale(10.0));
        w.skullDmg = 95 + (rank - 1) * 35 + ap(owner) * 0.82;
        w.skullUntil = now + sec(1.3);
        EngineV2VisualEvents.beam(owner, "wither_blue_skull", w.skullStart, w.skullEnd, 13);
        return true;
    }

    private static void detonateBlueSkull(ServerPlayer owner, WitherState w, String id, long now) {
        Vec3 at = w.skullPos;
        Vec3 sStart = w.skullStart;
        Vec3 sEnd = w.skullEnd;
        double dmg = w.skullDmg;
        w.skullPos = null;
        w.skullStart = null;
        w.skullEnd = null;
        w.skullUntil = 0;
        if (sStart != null && sEnd != null) {
            EngineV2VisualEvents.beam(owner, "wither_blue_skull", sStart, sEnd, 0);
        }
        if (at == null) return;
        ArenaFields.breakWall(owner);
        EngineV2VisualEvents.area(owner, "wither_blue_boom", at, 2.2, 12);
        for (LivingEntity enemy : enemiesInRadius(owner, at, 2.2)) {
            if (ArenaStatuses.shieldAmount(enemy) > 0) ArenaStatuses.breakShield(enemy, dmg);
            if (!ArenaServer.damage(owner, enemy, dmg, "magic", false, id)) continue;
            ArenaStatuses.apply(owner, enemy, "wither", 12 + lv(owner) * 1.8, 80, 1, "", 1, false, now);
        }
    }

    private static boolean castWitherR(ServerPlayer owner, String id, int rank, long now) {
        WitherState w = wither(owner);
        if (w.eclipseUntil > now) {
            // Recast 黑日爆裂 (Soul Eclipse Supernova): ends eclipse aura and detonates a huge black-sun nova!
            w.eclipseUntil = 0;
            EngineV2VisualEvents.end(owner, "wither_eclipse", owner.position());
            EngineV2VisualEvents.area(owner, "wither_eclipse_nova", owner.position(), 5.4, 22);
            CombatSounds.skillById(owner, id, "impact", owner.position());
            for (LivingEntity enemy : enemiesInRadius(owner, owner.position(), 5.4)) {
                if (!ArenaServer.damage(owner, enemy, w.eclipseRecastDmg, "magic", false, id)) continue;
                ArenaStatuses.apply(owner, enemy, "slow", 0.45, 40, 1, "", 1, false, now);
            }
            return true;
        }
        double burst = 110 + (rank - 1) * 50 + ap(owner) * 0.55;
        w.eclipseTickDmg = 34 + (rank - 1) * 16 + ap(owner) * 0.22;
        w.eclipseRecastDmg = 140 + (rank - 1) * 70 + ap(owner) * 0.70;
        w.eclipseUntil = now + sec(6.5);
        w.nextEclipseTick = now + sec(1.0);
        // Single actor-attached eclipse aura (followsActor=true ensures only ONE triangle ever renders — never a 6-point star!)
        EngineV2VisualEvents.on(owner, owner, "wither_eclipse", owner.position(), new Vec3(5.2, 0, 0), 130);
        for (LivingEntity enemy : enemiesInRadius(owner, owner.position(), 5.2)) {
            if (!ArenaServer.damage(owner, enemy, burst, "magic", false, id)) continue;
            ArenaStatuses.apply(owner, enemy, "wither", 14 + lv(owner) * 2.0, 80, 1, "", 1, false, now);
        }
        return true;
    }

    // =========================================================================
    // Tick & Hooks
    // =========================================================================
    static void tickPlayer(ServerPlayer owner, ArenaSkills skills, long now) {
        String hero = ArenaServer.heroId(owner);
        switch (hero) {
            case "shulker" -> tickShulker(owner, now);
            case "guardian" -> tickGuardian(owner, now);
            case "blaze" -> tickBlaze(owner, now);
            case "creaking" -> tickCreaking(owner, now);
            case "wither" -> tickWither(owner, now);
        }
    }

    private static void tickShulker(ServerPlayer owner, long now) {
        ShulkerShell s = shell(owner, now);
        if (s.lastOwnerPos == null || s.lastOwnerPos.distanceToSqr(owner.position()) > 0.002) {
            s.lastOwnerPos = owner.position();
            s.stillSince = now;
        }
        if (s.attachedAlly != null && (s.attachUntil <= now || !alliedHero(owner, s.attachedAlly))) {
            s.attachedAlly = null;
            s.attachedShell = null;
            s.attachUntil = 0;
        }
        int cap = shulkerMaxShells(owner);
        while (s.nodes.size() > cap) {
            ShellNode removed = s.nodes.remove(0);
            if (removed.pos != null) EngineV2VisualEvents.end(owner, "shulker_core", removed.pos);
        }
        if (s.nodes.isEmpty()) {
            s.nodes.add(new ShellNode(owner.position().add(0, 0.95, 0)));
        }
        boolean closed = now - s.stillSince >= sec(1.2);
        // The shell's armour is a computed stat, not a status effect. Only signal the transition.
        if (closed && !s.closeShown) ArenaSkills.confirmedPassive(owner, owner, now, false);
        s.closeShown = closed;
        long fireIcd = closed ? sec(1.85) : sec(2.65);
        double turretDmg = 22 + 4.0 * lv(owner) + ap(owner) * 0.18;
        for (ShellNode n : s.nodes) {
            if (n.pos == null) continue;
            if (distSqr(owner, owner.position(), n.pos) > 15.5 * 15.5) {
                EngineV2VisualEvents.end(owner, "shulker_core", n.pos);
                n.pos = owner.position().add(0, 0.95, 0);
                n.nextVisualRefresh = 0;
            }
            if (now >= n.nextVisualRefresh) {
                n.nextVisualRefresh = now + sec(1.0);
                EngineV2VisualEvents.area(owner, "shulker_core", n.pos, 1.1, 44);
            }
            if (!ArenaStatuses.has(owner, "break_passive") && now >= n.nextTurretShot) {
                LivingEntity target = nearestEnemy(owner, n.pos, 5.5);
                if (target != null) {
                    n.nextTurretShot = now + fireIcd;
                    fireShulkerHomingBolt(owner, n.pos, turretDmg, "passive", now);
                }
            }
        }
        if (s.pendingWAt > 0 && now >= s.pendingWAt) {
            List<Vec3> list = s.pendingWPositions;
            double dmg = s.pendingWDmg;
            s.pendingWAt = -1;
            Set<UUID> hit = new HashSet<>();
            for (Vec3 at : list) {
                EngineV2VisualEvents.area(owner, "shulker_levitate", at, 2.4, 21);
                for (LivingEntity enemy : enemiesInRadius(owner, at, 2.4)) {
                    double mult = hit.add(enemy.getUUID()) ? 1.0 : 0.45;
                    if (!ArenaServer.damage(owner, enemy, dmg * mult, "magic", false, "w")) continue;
                    ArenaStatuses.apply(owner, enemy, "airborne", 0.55, 21, 1, "", 1, false, now);
                }
            }
            // Triangulated Resonance Beams between any pair of shells within 7.5m!
            for (int i = 0; i < list.size(); i++) {
                for (int j = i + 1; j < list.size(); j++) {
                    if (list.get(i).distanceToSqr(list.get(j)) <= 7.5 * 7.5) {
                        EngineV2VisualEvents.beam(owner, "shulker_resonance", list.get(i), list.get(j), 18);
                        for (LivingEntity enemy : enemiesOnLine(owner, list.get(i), list.get(j), 1.2)) {
                            if (!ArenaServer.damage(owner, enemy, dmg * 0.40, "magic", false, "w")) continue;
                            ArenaStatuses.apply(owner, enemy, "airborne", 0.55, 25, 1, "", 1, false, now);
                        }
                    }
                }
            }
        }
        if (s.pendingRAt > 0 && now >= s.pendingRAt) {
            List<Vec3> list = s.pendingRPositions;
            double dmg = s.pendingRDmg;
            s.pendingRAt = -1;
            Set<UUID> hit = new HashSet<>();
            for (Vec3 at : list) {
                EngineV2VisualEvents.area(owner, "shulker_singularity", at, 3.6, 20);
                for (LivingEntity enemy : enemiesInRadius(owner, at, 3.6)) {
                    double mult = hit.add(enemy.getUUID()) ? 1.0 : 0.45;
                    if (!ArenaServer.damage(owner, enemy, dmg * mult, "magic", false, "r")) continue;
                    ServerMotion.grab(owner, enemy, at, 10);
                    ArenaStatuses.apply(owner, enemy, "grounded", 0.30, 32, 1, "", 1, false, now);
                }
            }
            for (int i = 0; i < list.size(); i++) {
                for (int j = i + 1; j < list.size(); j++) {
                    EngineV2VisualEvents.beam(owner, "shulker_resonance", list.get(i), list.get(j), 22);
                    for (LivingEntity enemy : enemiesOnLine(owner, list.get(i), list.get(j), 1.35)) {
                        ArenaServer.damage(owner, enemy, dmg * 0.35, "magic", false, "r");
                    }
                }
            }
        }
    }

    private static void tickGuardian(ServerPlayer owner, long now) {
        var prisms = PRISMS.get(owner.getUUID());
        if (prisms != null) {
            prisms.removeIf(p -> p.until <= now);
            // Subtle optical resonance thread between two live prisms when within W-rank chain distance (6/7/8/9/10m)!
            if (prisms.size() >= 2 && now % toEngine(10) == 0) {
                double chainR = guardianPrismRadius(owner);
                double chainR2 = chainR * chainR;
                for (int i = 0; i < prisms.size(); i++) {
                    for (int j = i + 1; j < prisms.size(); j++) {
                        if (prisms.get(i).pos.subtract(prisms.get(j).pos).horizontalDistanceSqr() <= chainR2) {
                            EngineV2VisualEvents.beam(owner, "guardian_prism_link",
                                    prisms.get(i).pos.add(0, 0.55, 0), prisms.get(j).pos.add(0, 0.55, 0), 12);
                        }
                    }
                }
            }
        }
        // Q tether (live 60 FPS client tracking; server checks range every tick & damages every 0.5s!)
        LaserTether tether = TETHERS.get(owner.getUUID());
        if (tether != null) {
            boolean broken = tether.ticksLeft <= 0
                    || (tether.prism != null && (prisms == null || !prisms.contains(tether.prism)
                    || tether.prism.until <= now || distSqr(owner, owner.position(), tether.prism.pos) > 12.5 * 12.5))
                    || (tether.prism == null && (tether.target == null || !tether.target.isAlive()
                    || distSqr(owner, owner.position(), tether.target.position()) > 12.0 * 12.0));
            if (broken) {
                TETHERS.remove(owner.getUUID());
                EngineV2VisualEvents.on(owner, owner, tether.prism != null ? "guardian_laser_prism" : "guardian_laser_live",
                        owner.position(), Vec3.ZERO, 0);
            } else if (now >= tether.nextTick) {
                if (tether.prism != null) {
                    List<LivingEntity> split = enemiesInRadius(owner, tether.prism.pos, 7.0);
                    int count = 0;
                    for (LivingEntity enemy : split) {
                        if (count++ >= 3) break;
                        EngineV2VisualEvents.beam(owner, "guardian_refract", tether.prism.pos, enemy.getBoundingBox().getCenter(), 10);
                        if (!ArenaServer.damage(owner, enemy, tether.tickDmg * 0.85, "magic", false, tether.skillId)) continue;
                        applyPrismBrand(owner, enemy, tether.skillId, now);
                        if (tether.ticksLeft == 1) ArenaStatuses.apply(owner, enemy, "stun", 1, 16, 1, "", 1, false, now);
                    }
                } else if (ArenaServer.damage(owner, tether.target, tether.tickDmg, "magic", false, tether.skillId)) {
                    applyPrismBrand(owner, tether.target, tether.skillId, now);
                    if (tether.ticksLeft == 1) ArenaStatuses.apply(owner, tether.target, "stun", 1, 16, 1, "", 1, false, now);
                }
                tether.ticksLeft--;
                tether.nextTick = now + sec(0.5);
                if (tether.ticksLeft <= 0) {
                    TETHERS.remove(owner.getUUID());
                    EngineV2VisualEvents.on(owner, owner, tether.prism != null ? "guardian_laser_prism" : "guardian_laser_live",
                            owner.position(), Vec3.ZERO, 0);
                }
            }
        }
        // E Vel'Koz-Q 90-degree T-Split Prism Bolt stepping
        PrismBolt bolt = PRISM_BOLTS.get(owner.getUUID());
        if (bolt != null) {
            if (bolt.splitDone || bolt.until <= now || bolt.rem <= 0) {
                if (!bolt.splitDone) splitPrismBolt(owner, bolt, null, now);
                PRISM_BOLTS.remove(owner.getUUID());
            } else {
                double step = Math.min(bolt.rem, EngineClock.perLegacyTickToEngine(1.05));
                Vec3 next = bolt.pos.add(bolt.dir.scale(step));
                var wall = ArenaFields.clip(owner, bolt.pos, next);
                List<LivingEntity> hits = enemiesOnLine(owner, bolt.pos, next, 0.95);
                PrismNode touchedPrism = null;
                if (prisms != null) {
                    for (PrismNode p : prisms) {
                        if (pointSegmentDistSqr(p.pos, bolt.pos, next) <= 1.65 * 1.65) {
                            touchedPrism = p;
                            break;
                        }
                    }
                }
                if (!hits.isEmpty()) {
                    LivingEntity first = hits.get(0);
                    bolt.pos = first.getBoundingBox().getCenter();
                    boolean landed = ArenaServer.damage(owner, first, bolt.dmg, "magic_projectile", false, bolt.skillId);
                    bolt.hit.primary(first.getUUID(), landed);
                    if (landed) {
                        ArenaStatuses.apply(owner, first, "slow", 0.34, 30, 1, "", 1, false, now);
                        applyPrismBrand(owner, first, bolt.skillId, now);
                    }
                    splitPrismBolt(owner, bolt, null, now);
                    PRISM_BOLTS.remove(owner.getUUID());
                } else if (touchedPrism != null) {
                    bolt.pos = touchedPrism.pos.add(0, 0.65, 0);
                    splitPrismBolt(owner, bolt, touchedPrism, now);
                    PRISM_BOLTS.remove(owner.getUUID());
                } else if (wall.getType() != HitResult.Type.MISS) {
                    bolt.pos = wall.getLocation();
                    splitPrismBolt(owner, bolt, null, now);
                    PRISM_BOLTS.remove(owner.getUUID());
                } else {
                    bolt.pos = next;
                    bolt.rem -= step;
                    if (bolt.rem <= 0.05) {
                        splitPrismBolt(owner, bolt, null, now);
                        PRISM_BOLTS.remove(owner.getUUID());
                    }
                }
            }
        }
        // R sweeping fusion beam: tracks live mouse aim EVERY tick via ServerAimIntent!
        FusionBeam beam = FUSION_BEAMS.get(owner.getUUID());
        if (beam != null) {
            if (beam.ticksLeft <= 0 || now >= beam.endAt || !ArenaStatuses.canChannel(owner, true)) {
                FUSION_BEAMS.remove(owner.getUUID());
                EngineV2VisualEvents.on(owner, owner, "guardian_fusion", owner.position(), Vec3.ZERO, 0);
            } else {
                Vec3 liveAim = ServerAimIntent.direction(owner);
                Vec3 desired = (liveAim != null && liveAim.horizontalDistanceSqr() > 1e-4)
                        ? liveAim.multiply(1, 0, 1).normalize() : aimDir(owner, null);
                // Crisp angular slew (~3.6 rad/s) toward live mouse cursor!
                double curAng = Math.atan2(beam.dir.z, beam.dir.x);
                double tgtAng = Math.atan2(desired.z, desired.x);
                double diff = Math.atan2(Math.sin(tgtAng - curAng), Math.cos(tgtAng - curAng));
                double maxTurn = EngineClock.perLegacyTickToEngine(0.18);
                double nextAng = curAng + Math.clamp(diff, -maxTurn, maxTurn);
                beam.dir = new Vec3(Math.cos(nextAng), 0, Math.sin(nextAng));
                float yaw = (float) (Math.toDegrees(Math.atan2(-beam.dir.x, beam.dir.z)));
                owner.setYRot(yaw);
                owner.setYHeadRot(yaw);
                Vec3 start = owner.getEyePosition().add(0, -0.2, 0);
                Vec3 fullEnd = start.add(beam.dir.scale(15.5));
                // R ONLY refracts when the sweeping main beam DIRECTLY hits a live W Prism (closest hit along beam)!
                PrismNode hitPrism = null;
                double hitPrismDistSq = Double.POSITIVE_INFINITY;
                if (prisms != null) {
                    for (PrismNode p : prisms) {
                        if (p.until <= now) continue;
                        if (pointSegmentDistSqr(p.pos, start, fullEnd) <= 1.25 * 1.25) {
                            double d2 = p.pos.subtract(start).horizontalDistanceSqr();
                            if (d2 < hitPrismDistSq) { hitPrismDistSq = d2; hitPrism = p; }
                        }
                    }
                }
                Vec3 mainEnd = hitPrism != null ? hitPrism.pos.add(0, 0.55, 0) : fullEnd;
                if (now >= beam.nextVfxTick) {
                    beam.nextVfxTick = now + Math.max(1, toEngine(1));
                    EngineV2VisualEvents.on(owner, owner, "guardian_fusion", start, mainEnd.subtract(start), 5);
                    if (hitPrism != null) {
                        runPrismRefractionChain(owner, hitPrism, beam.dir, prisms, new HashSet<>(), 10.0,
                                beam.tickDmg, beam.skillId, null, false, false, now);
                    }
                }
                if (now >= beam.nextDamageTick) {
                    beam.nextDamageTick = now + sec(0.25);
                    beam.ticksLeft--;
                    CombatSounds.skillById(owner, beam.skillId, "loop", owner.position());
                    BeamHits mainHits = new BeamHits();
                    for (LivingEntity enemy : enemiesOnLine(owner, start, mainEnd, 1.35)) {
                        boolean landed = ArenaServer.damage(owner, enemy, beam.tickDmg, "magic_area_periodic", false, beam.skillId);
                        mainHits.primary(enemy.getUUID(), landed);
                        if (!landed) continue;
                        ArenaStatuses.apply(owner, enemy, "slow", 0.25, 16, 1, "", 1, false, now);
                        applyPrismBrand(owner, enemy, beam.skillId, now);
                    }
                    if (hitPrism != null) {
                        runPrismRefractionChain(owner, hitPrism, beam.dir, prisms, new HashSet<>(), 10.0,
                                beam.tickDmg, beam.skillId, mainHits, false, true, now);
                    }
                    if (beam.ticksLeft <= 0) {
                        FUSION_BEAMS.remove(owner.getUUID());
                        EngineV2VisualEvents.on(owner, owner, "guardian_fusion", owner.position(), Vec3.ZERO, 0);
                    }
                }
            }
        }
    }

    private static void tickBlaze(ServerPlayer owner, long now) {
        BlazeState b = blaze(owner);
        boolean overheat = b.overheatUntil > now;
        var orbit = BlazeOrbitRange.active(overheat, b.expandUntil > now);
        b.orbitAngle = (b.orbitAngle + orbit.radiansPerTick()) % (Math.PI * 2);
        // All twelve rods share a single cooldown per victim.
        if (!ArenaStatuses.has(owner, "break_passive") && now % toEngine(4) == 0) {
            var passive = BlazeRules.passive(ArenaServer.definition(owner));
            long icd = sec(BlazeRules.orbitInterval(passive, overheat));
            double rodDmg = BlazeRules.orbitDamage(passive, lv(owner), ap(owner), overheat);
            for (LivingEntity enemy : enemiesInRadius(owner, owner.position(), orbit.outer(orbit.track))) {
                double d = Math.sqrt(distSqr(owner, owner.position(), enemy.position()));
                if (d < orbit.inner(orbit.track)) continue;
                if (b.rodHitIcd.getOrDefault(enemy.getUUID(), 0L) > now) continue;
                b.rodHitIcd.put(enemy.getUUID(), now + icd);
                if (!ArenaServer.damage(owner, enemy, rodDmg, "magic", false, "cage")) continue;
                ArenaStatuses.apply(owner, enemy, "ignite", 10 + lv(owner) * 1.5, 40, 1, "", 1, true, now);
            }
        }
        // W fire tripwires
        b.wires.removeIf(w -> w.until <= now);
        for (FireWire w : b.wires) {
            for (LivingEntity enemy : enemiesOnLine(owner, w.a, w.b, 0.75)) {
                if (w.hit.add(enemy.getUUID()) && ArenaServer.damage(owner, enemy, w.dmg, "magic", false, w.skillId)) {
                    ArenaStatuses.apply(owner, enemy, "slow", 0.35, 36, 1, "", 1, false, now);
                    ArenaStatuses.apply(owner, enemy, "ignite", 12 + lv(owner) * 2.0, 50, 1, "", 1, false, now);
                    CombatSounds.skillById(owner, w.skillId, "impact", enemy.position());
                }
            }
            if (pointSegmentDistSqr(owner.position(), w.a, w.b) <= 1.2 * 1.2) {
                ArenaStatuses.apply(owner, owner, "haste", 0.30, 30, 1, "", 1, false, now);
            }
        }
        // R inferno carpets
        for (var it = b.carpets.iterator(); it.hasNext();) {
            InfernoCarpet c = it.next();
            if (now >= c.until) { it.remove(); continue; }
            if (c.pulse.claim(now, c.until)) {
                for (LivingEntity enemy : enemiesOnLine(owner, c.start, c.end, c.radius)) {
                    if (!ArenaServer.damage(owner, enemy, c.tickDmg, "magic_area_periodic", false, c.skillId)) continue;
                    ArenaStatuses.apply(owner, enemy, "slow", 0.25, 16, 1, "", 1, false, now);
                    ArenaStatuses.apply(owner, enemy, "ignite", 12 + lv(owner) * 2.0, 40, 1, "", 1, false, now);
                }
            }
        }
    }

    private static void tickCreaking(ServerPlayer owner, long now) {
        CreakingHeart h = HEARTS.get(owner.getUUID());
        if (h == null) {
            // Auto-plant initial heart when OOC
            if (now % sec(2.0) == 0) castCreakingHeart(owner, owner.position(), now);
            return;
        }
        if (h.pos != null && h.hp > 0 && now >= h.nextVisualRefresh) {
            h.nextVisualRefresh = now + sec(2.0);
            EngineV2VisualEvents.area(owner, "creaking_heart", h.pos, 0.9, 50);
        }
        if (h.reformAt > 0) {
            owner.setHealth(1.0f);
            if (now >= h.reformAt) {
                h.reformAt = -1;
                ArenaStatuses.remove(owner, "invulnerable");
                // The heart may have been broken or replanted during the two-second reform.
                Vec3 dest = findFloorSpot(owner, h.reformPosition, owner.position());
                h.reformPosition = null;
                if (ServerMotion.canPlace(owner, dest)) ServerMotion.commitWallBlink(owner, dest, 0);
                owner.setHealth((float) Math.max(1.0, owner.getMaxHealth() * 0.35));
                EngineV2VisualEvents.area(owner, "creaking_reform", dest, 2.2, 20);
                CombatSounds.heroAt(owner, "passive_proc", dest);
            }
        }
    }

    private static void tickWither(ServerPlayer owner, long now) {
        WitherState w = wither(owner);
        // Blue skull flight
        if (w.skullPos != null) {
            if (w.skullUntil <= now || w.skullRem <= 0) {
                detonateBlueSkull(owner, w, "skull", now);
            } else {
                double step = EngineClock.perLegacyTickToEngine(0.85);
                Vec3 next = w.skullPos.add(w.skullDir.scale(step));
                var wall = ArenaFields.clip(owner, w.skullPos, next);
                List<LivingEntity> hit = enemiesOnLine(owner, w.skullPos, next, 0.75);
                if (wall.getType() != HitResult.Type.MISS || !hit.isEmpty()) {
                    w.skullPos = !hit.isEmpty() ? hit.get(0).getBoundingBox().getCenter() : wall.getLocation();
                    detonateBlueSkull(owner, w, "skull", now);
                } else {
                    w.skullPos = next;
                    w.skullRem -= step;
                }
            }
        }
        // Dual side-head auto-turrets (7m withered enemies, 2x rate during Soul Eclipse)
        boolean eclipse = w.eclipseUntil > now;
        if (!ArenaStatuses.has(owner, "break_passive") && now >= w.nextSideShot) {
            List<LivingEntity> withered = enemiesInRadius(owner, owner.position(), 7.0).stream()
                    .filter(e -> ArenaStatuses.has(e, "wither")).toList();
            if (!withered.isEmpty()) {
                double skullDmg = 18 + 3.5 * lv(owner) + ap(owner) * 0.16;
                int shots = Math.min(2, withered.size());
                Vec3 look = aimDir(owner, null);
                Vec3 right = new Vec3(-look.z, 0, look.x).normalize();
                for (int i = 0; i < shots; i++) {
                    LivingEntity t = withered.get(i);
                    Vec3 headOrigin = owner.getEyePosition().add(right.scale(i == 0 ? 0.72 : -0.72));
                    EngineV2VisualEvents.beam(owner, "wither_side_skull", headOrigin, t.getBoundingBox().getCenter(), 6);
                    ArenaServer.damage(owner, t, skullDmg, "magic_projectile", false, "armor");
                }
                w.nextSideShot = now + (eclipse ? sec(0.75) : sec(1.5));
            }
        }
        // Soul Eclipse drain aura
        if (eclipse && now >= w.nextEclipseTick) {
            w.nextEclipseTick = now + sec(1.0);
            EngineV2VisualEvents.area(owner, "wither_eclipse_pulse", owner.position(), 5.2, 10);
            CombatSounds.skillById(owner, "storm", "loop", owner.position());
            for (LivingEntity enemy : enemiesInRadius(owner, owner.position(), 5.2)) {
                if (ArenaServer.damage(owner, enemy, w.eclipseTickDmg, "magic_area_periodic", false, "storm")) {
                    ArenaServer.heal(owner, owner, w.eclipseTickDmg * (enemy instanceof ServerPlayer ? 0.45 : 0.18));
                }
            }
        }
    }

    static double modifyIncomingDamage(LivingEntity source, LivingEntity target, double amount,
                                       String kind, boolean projectile, boolean periodic, String skill) {
        if (target instanceof ServerPlayer defender && "creaking".equals(ArenaServer.heroId(defender))) {
            CreakingHeart h = HEARTS.get(defender.getUUID());
            if (h != null && h.pos != null && h.hp > 0 && distSqr(defender, defender.position(), h.pos) <= 22.0 * 22.0) {
                EngineV2VisualEvents.beam(defender, "creaking_trail", defender.position().add(0, 1.0, 0), h.pos.add(0, 0.5, 0), 10);
            }
        }
        return amount;
    }

    static boolean interceptFatalDamage(DamageSource cause, LivingEntity target, double amount, boolean bypassAbsorption) {
        if (!(target instanceof ServerPlayer victim) || !"creaking".equals(ArenaServer.heroId(victim))) return false;
        if (ArenaStatuses.has(victim, "break_passive") || !V19SignatureMechanics.lethal(amount, victim.getHealth(),
                victim.getAbsorptionAmount(), bypassAbsorption)) return false;
        long now = ArenaServer.now(victim);
        CreakingHeart h = HEARTS.get(victim.getUUID());
        if (h == null || h.pos == null || h.hp <= 0 || h.reformAt > 0 || h.reviveReadyAt > now) return false;
        if (distSqr(victim, victim.position(), h.pos) > 22.0 * 22.0) return false;
        h.reviveReadyAt = now + sec(155.0);
        h.reformAt = now + sec(2.0);
        h.reformPosition = h.pos;
        victim.setHealth(1.0f);
        ArenaStatuses.cleanse(victim, "debuff");
        ArenaStatuses.apply(victim, victim, "invulnerable", 1, 40, 1, "", 1, true, now);
        EngineV2VisualEvents.beam(victim, "creaking_trail", victim.position(), h.pos, 40);
        return true;
    }

    static void onDamageDealt(ServerPlayer source, LivingEntity target, double dealt, double hpLoss,
                              String kind, boolean basic, boolean critical, String skill) {
        String hero = ArenaServer.heroId(source);
        long now = ArenaServer.now(source);
        // Blaze Overheat on-hit magic damage
        if ("blaze".equals(hero) && basic) {
            BlazeState b = BLAZES.get(source.getUUID());
            if (b != null && b.overheatUntil > now && !ArenaStatuses.has(source, "break_passive")) {
                var passive = BlazeRules.passive(ArenaServer.definition(source));
                ArenaServer.riderDamage(source, target, BlazeRules.attackBonus(passive, lv(source), ap(source)), "magic", "cage");
            }
        }
        // Skeleton's ranged attack rewards belong exclusively to the catalog's "notch" attack trigger.
        // Creaking Heart can be broken by enemy basic attacks standing near it
        if (basic && !HEARTS.isEmpty()) {
            for (var entry : HEARTS.entrySet()) {
                CreakingHeart h = entry.getValue();
                if (h.pos != null && h.hp > 0 && distSqr(source, source.position(), h.pos) <= 4.0 * 4.0) {
                    var owner = source.level().getServer().getPlayerList().getPlayer(entry.getKey());
                    if (owner != null && ArenaServer.hostilePair(source, owner)) {
                        h.hp--;
                        if (h.hp <= 0) {
                            EngineV2VisualEvents.end(owner, "creaking_heart", h.pos);
                            h.pos = null;
                        }
                    }
                }
            }
        }
    }

    static void onEntityDeath(LivingEntity dead, DamageSource source) {
        if (!(dead instanceof ServerPlayer) || !(source.getEntity() instanceof ServerPlayer killer)) return;
        if ("wither".equals(ArenaServer.heroId(killer)) && ArenaServer.hostilePair(killer, dead)) {
            WitherState w = wither(killer);
            int before = w.soulShards;
            w.soulShards = Math.min(30, w.soulShards + 1);
            if (w.soulShards > before) ArenaSkills.confirmedPassive(killer, killer, ArenaServer.now(killer), true);
            ArenaServer.heal(killer, killer, 40 + 4.0 * lv(killer));
            ArenaServer.resource(killer, 16);
        }
    }

    static double statBonus(ServerPlayer owner, String key) {
        if ("wither".equals(ArenaServer.heroId(owner))) {
            WitherState w = WITHERS.get(owner.getUUID());
            if (w != null && w.soulShards > 0) {
                if ("health".equals(key)) return w.soulShards * 8.0;
                if ("mana".equals(key)) return w.soulShards * 8.0;
            }
        }
        return 0;
    }

    static double statMultiplier(ServerPlayer owner, String key) {
        if ("shulker".equals(ArenaServer.heroId(owner)) && ("armor".equals(key) || "magic_resist".equals(key))) {
            ShulkerShell s = SHELLS.get(owner.getUUID());
            if (s != null && ArenaServer.now(owner) - s.stillSince >= sec(1.2)) return 1.22;
        }
        return 1.0;
    }

    static boolean grantsVision(int side, MatchRoom room, Vec3 point) {
        for (var entry : SHELLS.entrySet()) {
            var p = room.level().getServer().getPlayerList().getPlayer(entry.getKey());
            if (p != null && room.side(p) == side) {
                for (ShellNode n : entry.getValue().nodes) {
                    if (n.pos != null && n.pos.subtract(point).horizontalDistanceSqr() <= 4.5 * 4.5) return true;
                }
            }
        }
        return false;
    }

    static boolean recastAvailable(ServerPlayer owner, String skillId, long now) {
        if ("shulker".equals(ArenaServer.heroId(owner)) && "e".equals(skillId)) {
            ShulkerShell s = SHELLS.get(owner.getUUID());
            return s != null && s.attachedAlly != null && s.attachedAlly != owner && s.attachUntil > now
                    && alliedHero(owner, s.attachedAlly);
        }
        if ("guardian".equals(ArenaServer.heroId(owner)) && "scale".equals(skillId)) {
            PrismBolt b = PRISM_BOLTS.get(owner.getUUID());
            return b != null && !b.splitDone && b.until > now;
        }
        if ("wither".equals(ArenaServer.heroId(owner))) {
            WitherState w = WITHERS.get(owner.getUUID());
            if ("skull".equals(skillId)) return w != null && w.skullPos != null && w.skullUntil > now;
            if ("storm".equals(skillId)) return w != null && w.eclipseUntil > now;
        }
        return true;
    }

    static void writeHud(JsonArray resources, ServerPlayer player, ArenaCombat actor, long now) {
        switch (actor.heroId) {
            case "shulker" -> {
                ShulkerShell s = SHELLS.get(player.getUUID());
                int active = s == null ? 0 : s.nodes.size();
                int cap = shulkerMaxShells(player);
                boolean closed = s != null && now - s.stillSince >= sec(1.2);
                resources.add(hudItem("shulker_shell", closed ? "紫晶壳阵（合壳）" : "紫晶壳阵", "segments",
                        active, cap, closed || active >= cap, "#B673FF", "EngineV2.shulker",
                        "已部署 " + active + "/" + cap + " 座紫晶炮台壳核（6/11级进化扩容）。",
                        "壳核自动发射拐弯潜影导弹，原地静止1.2秒合壳提高22%双抗并加速射击。"));
            }
            case "guardian" -> {
                var list = PRISMS.getOrDefault(player.getUUID(), List.of());
                long active = list.stream().filter(p -> p.until > now).count();
                resources.add(hudItem("guardian_prisms", "海晶棱镜", "segments", active, 2, active > 0,
                        "#53E5D8", "EngineV2.guardian", "最多部署2颗海晶折射棱镜。", "射线命中棱镜将折射延伸65%并触发交叉真实伤害。"));
            }
            case "wither" -> {
                WitherState w = WITHERS.get(player.getUUID());
                int shards = w == null ? 0 : w.soulShards;
                resources.add(hudItem("wither_souls", "凋零魂片", "segments", Math.min(shards, 12), 12, shards > 0,
                        "#7F649F", "EngineV2.wither", "当前收集" + shards + "枚魂片。", "每枚魂片永久提供8点最大生命与8点法力。"));
            }
            case "creaking" -> {
                CreakingHeart h = HEARTS.get(player.getUUID());
                boolean alive = h != null && h.pos != null && h.hp > 0;
                resources.add(hudItem("creaking_heart", "嘎枝之心", "segments", alive ? h.hp : 0, 3, alive,
                        "#F08C3A", "EngineV2.creaking", alive ? "树心已埋藏（22格内生效）。" : "树心未部署或已被击毁。",
                        "承受致命伤害时在树心位置以35%生命重塑（冷却155秒）。"));
            }
        }
    }

    static double pointSegmentDistSqr(Vec3 p, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a).multiply(1, 0, 1);
        Vec3 ap = p.subtract(a).multiply(1, 0, 1);
        double len2 = ab.lengthSqr();
        double t = len2 < 1e-6 ? 0 : Math.clamp(ap.dot(ab) / len2, 0, 1);
        Vec3 proj = a.add(ab.scale(t));
        return p.subtract(proj).horizontalDistanceSqr();
    }

    static void clearPlayer(ServerPlayer owner) {
        UUID id = owner.getUUID();
        SHELLS.remove(id);
        PRISMS.remove(id);
        TETHERS.remove(id);
        FUSION_BEAMS.remove(id);
        PRISM_BOLTS.remove(id);
        BLAZES.remove(id);
        HEARTS.remove(id);
        WITHERS.remove(id);
    }

    static void reset() {
        SHELLS.clear();
        PRISMS.clear();
        TETHERS.clear();
        FUSION_BEAMS.clear();
        PRISM_BOLTS.clear();
        BLAZES.clear();
        HEARTS.clear();
        WITHERS.clear();
    }
}
