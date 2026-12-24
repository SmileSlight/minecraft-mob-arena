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
 * Engine V2 Module 1: Spatial Anchors, Refractive Prisms, Orbiting Rods, Hidden Heart & Multi-Head Turrets.
 * Covers: shulker, guardian, blaze, creaking, wither (+ skeleton boomerang catch & piglin Q-coin synergy).
 */
final class EngineV2SpatialAnchors {
    // ---- Shulker ----
    private static final class ShulkerShell {
        Vec3 pos;
        ServerPlayer attachedAlly;
        long attachUntil;
        long stillSince;
        Vec3 lastOwnerPos;
        long pendingWAt = -1;
        Vec3 pendingWPos;
        double pendingWDmg;
        long pendingRAt = -1;
        Vec3 pendingRPos;
        double pendingRDmg;
    }
    private static final Map<UUID, ShulkerShell> SHELLS = new HashMap<>();

    // ---- Guardian ----
    private static final class PrismNode {
        Vec3 pos;
        long until;
        PrismNode(Vec3 pos, long until) { this.pos = pos; this.until = until; }
    }
    private record LaserTether(LivingEntity target, PrismNode prism, double tickDmg, String skillId,
                               long nextTick, int ticksLeft) {}
    private record FusionBeam(Vec3 dir, double tickDmg, String skillId, long nextTick, int ticksLeft) {}
    private record PendingSlice(Vec3 start, Vec3 end, double dmg, String skillId, long triggerAt) {}

    private static final Map<UUID, List<PrismNode>> PRISMS = new HashMap<>();
    private static final Map<UUID, LaserTether> TETHERS = new HashMap<>();
    private static final Map<UUID, FusionBeam> FUSION_BEAMS = new HashMap<>();
    private static final Map<UUID, List<PendingSlice>> PENDING_SLICES = new HashMap<>();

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
    private record InfernoCarpet(Vec3 start, Vec3 end, double tickDmg, String skillId, long nextTick, long until) {}
    private static final Map<UUID, BlazeState> BLAZES = new HashMap<>();

    // ---- Creaking ----
    private static final class CreakingHeart {
        Vec3 pos;
        int hp = 3;
        long reviveReadyAt;
        long reformAt = -1;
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
        Vec3 skullDir;
        double skullRem;
        double skullDmg;
        long skullUntil;
    }
    private static final Map<UUID, WitherState> WITHERS = new HashMap<>();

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
            case "blaze_orbit_salvo" -> castBlazeQ(owner, id, rank, center, now);
            case "blaze_fire_tripwire" -> castBlazeW(owner, id, rank, center, now);
            case "blaze_ember_siphon" -> castBlazeE(owner, id, rank, now);
            case "blaze_inferno_line" -> castBlazeR(owner, id, rank, center, now);
            case "creaking_heart_plant" -> castCreakingHeart(owner, center, now);
            case "creaking_gaze_strike" -> castCreakingGaze(owner, id, e, rank, center, now);
            case "wither_blue_skull" -> castWitherQ(owner, id, rank, center, now);
            case "wither_soul_eclipse" -> castWitherR(owner, id, rank, now);
            default -> false;
        };
    }

    // =========================================================================
    // 1. SHULKER: Remote Amethyst Shell Core
    // =========================================================================
    private static ShulkerShell shell(ServerPlayer owner, long now) {
        return SHELLS.computeIfAbsent(owner.getUUID(), k -> {
            var s = new ShulkerShell();
            s.pos = owner.position().add(0, 0.9, 0);
            s.lastOwnerPos = owner.position();
            s.stillSince = now;
            return s;
        });
    }

    static Vec3 shulkerCorePos(ServerPlayer owner, long now) {
        ShulkerShell s = SHELLS.get(owner.getUUID());
        if (s == null) return owner.position().add(0, 0.9, 0);
        if (s.attachedAlly != null && available(s.attachedAlly) && s.attachUntil > now) {
            return s.attachedAlly.position().add(0, 1.1, 0);
        }
        return s.pos;
    }

    private static boolean castShulkerQ(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        ShulkerShell s = shell(owner, now);
        Vec3 from = shulkerCorePos(owner, now);
        s.attachedAlly = null;
        s.attachUntil = 0;
        Vec3 dest = center != null ? clampReach(owner.position(), center, 11.0)
                : owner.position().add(aimDir(owner, null).scale(9.0));
        dest = findFloorSpot(owner, dest, dest).add(0, 0.9, 0);
        double lineDmg = 50 + (rank - 1) * 22 + ap(owner) * 0.45;
        for (LivingEntity enemy : enemiesOnLine(owner, from, dest, 1.35)) {
            ArenaServer.damage(owner, enemy, lineDmg, "magic", false, id);
        }
        s.pos = dest;
        EngineV2VisualEvents.beam(owner, "shulker_move", from, dest, 10);
        EngineV2VisualEvents.area(owner, "shulker_core", dest, 1.1, 100);
        // Homing missile from shell arrival
        LivingEntity homing = nearestEnemy(owner, dest, 4.5);
        if (homing != null) {
            double boltDmg = 34 + (rank - 1) * 14 + ap(owner) * 0.30;
            EngineV2VisualEvents.beam(owner, "shulker_bolt", dest, homing.getBoundingBox().getCenter(), 8);
            if (!ArenaStatuses.interceptProjectile(owner, homing, dest)) {
                ArenaServer.damage(owner, homing, boltDmg, "magic_projectile", false, id);
                ArenaStatuses.apply(owner, homing, "exposed", 0.12, 60, 1, "", 1, false, now);
            }
        }
        return true;
    }

    private static boolean castShulkerW(ServerPlayer owner, String id, int rank, long now) {
        ShulkerShell s = shell(owner, now);
        Vec3 at = shulkerCorePos(owner, now);
        s.pendingWPos = at;
        s.pendingWDmg = 70 + (rank - 1) * 28 + ap(owner) * 0.58;
        s.pendingWAt = now + sec(0.40);
        EngineV2VisualEvents.area(owner, "shulker_levitate_warn", at, 2.4, 8);
        return true;
    }

    private static boolean castShulkerE(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        ShulkerShell s = shell(owner, now);
        // Recast while attached to an ally teleports ally directly to Shulker!
        if (s.attachedAlly != null && s.attachedAlly != owner && s.attachUntil > now && available(s.attachedAlly)) {
            ServerPlayer ally = s.attachedAlly;
            s.attachedAlly = null;
            s.attachUntil = 0;
            s.pos = owner.position().add(0, 0.9, 0);
            Vec3 landing = findFloorSpot(ally, owner.position().add(0.8, 0, 0.8), owner.position());
            if (ServerMotion.canPlace(ally, landing)) {
                ServerMotion.commitWallBlink(ally, landing, 0);
                ArenaStatuses.clearSlows(ally);
                EngineV2VisualEvents.beam(owner, "shulker_tp", ally.position(), landing, 12);
                return true;
            }
            return false;
        }
        Vec3 pick = center != null ? center : owner.position();
        ServerPlayer chosen = alliesInRadius(owner, owner.position(), 11.0, false).stream()
                .min(Comparator.comparingDouble(a -> distSqr(owner, a.position(), pick)))
                .orElse(owner);
        Vec3 from = shulkerCorePos(owner, now);
        s.attachedAlly = chosen;
        s.attachUntil = now + sec(3.0);
        s.pos = chosen.position().add(0, 1.1, 0);
        double shieldAmt = 75 + (rank - 1) * 30 + ap(owner) * 0.45;
        ArenaStatuses.shield(owner, chosen, shieldAmt, 60, "timed", 0, 1, now, id, "", "universal", "replace", false, false);
        EngineV2VisualEvents.beam(owner, "shulker_move", from, s.pos, 10);
        EngineV2VisualEvents.on(owner, chosen, "shulker_box", s.pos, Vec3.ZERO, 60);
        return true;
    }

    private static boolean castShulkerR(ServerPlayer owner, String id, int rank, long now) {
        ShulkerShell s = shell(owner, now);
        Vec3 at = shulkerCorePos(owner, now);
        s.pendingRPos = at;
        s.pendingRDmg = 145 + (rank - 1) * 70 + ap(owner) * 0.70;
        s.pendingRAt = now + sec(0.55);
        EngineV2VisualEvents.area(owner, "shulker_singularity_warn", at, 3.6, 11);
        return true;
    }

    // =========================================================================
    // 2. GUARDIAN: Refractive Prisms & Sweeping Fusion Beam
    // =========================================================================
    private static void applyPrismBrand(ServerPlayer owner, LivingEntity target, String skillId, long now) {
        if (ArenaStatuses.has(owner, "break_passive") || !ArenaFields.recipient(owner, target, "enemy")) return;
        ArenaStatuses.apply(owner, target, STATUS_PRISM_BRAND, 1, 90, 1, "", 1, true, now);
        if (ArenaStatuses.stacksFrom(owner, target, STATUS_PRISM_BRAND) >= 3) {
            ArenaStatuses.consumeStacksFrom(owner, target, STATUS_PRISM_BRAND, 3);
            double trueDmg = 32 + 8.0 * lv(owner) + ap(owner) * 0.35;
            ArenaServer.damage(owner, target, trueDmg, "true", false, skillId);
            EngineV2VisualEvents.area(owner, "guardian_brand_pop", target.getBoundingBox().getCenter(), 1.6, 8);
            CombatSounds.heroAt(owner, "passive_proc", target.position());
        }
    }

    private static boolean castGuardianW(ServerPlayer owner, String id, Vec3 center, long now) {
        Vec3 dest = center != null ? clampReach(owner.position(), center, 12.0)
                : owner.position().add(aimDir(owner, null).scale(7.5));
        dest = findFloorSpot(owner, dest, dest).add(0, 1.1, 0);
        var list = PRISMS.computeIfAbsent(owner.getUUID(), k -> new ArrayList<>());
        list.removeIf(p -> p.until <= now);
        while (list.size() >= 2) {
            PrismNode old = list.remove(0);
            EngineV2VisualEvents.end(owner, "guardian_prism", old.pos);
        }
        list.add(new PrismNode(dest, now + sec(14.0)));
        EngineV2VisualEvents.area(owner, "guardian_prism", dest, 0.9, 280);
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
            return true;
        }
        LivingEntity victim = (target != null && ArenaFields.recipient(owner, target, "enemy")
                && distSqr(owner, owner.position(), target.position()) <= 10.5 * 10.5)
                ? target : nearestEnemy(owner, aimPoint, 4.0);
        if (victim == null) victim = nearestEnemy(owner, owner.position(), 10.0);
        if (victim == null) return false;
        TETHERS.put(owner.getUUID(), new LaserTether(victim, null, tickDmg, id, now, 4));
        return true;
    }

    private static boolean castGuardianE(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        Vec3 start = center != null ? clampReach(owner.position(), center, 11.0) : owner.position().add(dir.scale(2.5));
        Vec3 end = start.add(dir.scale(8.5));
        double dmg = 78 + (rank - 1) * 30 + ap(owner) * 0.68;
        PENDING_SLICES.computeIfAbsent(owner.getUUID(), k -> new ArrayList<>())
                .add(new PendingSlice(start, end, dmg, id, now + sec(0.45)));
        EngineV2VisualEvents.beam(owner, "guardian_slice_warn", start.add(0, 0.4, 0), end.add(0, 0.4, 0), 9);
        return true;
    }

    private static boolean castGuardianR(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        double tickDmg = 26 + (rank - 1) * 12 + ap(owner) * 0.16;
        Vec3 dir = aimDir(owner, center);
        FUSION_BEAMS.put(owner.getUUID(), new FusionBeam(dir, tickDmg, id, now, 10));
        return true;
    }

    // =========================================================================
    // 3. BLAZE: 12-Rod Rotating Orbit, White-Hot/Overheat & Fire Tripwire
    // =========================================================================
    private static BlazeState blaze(ServerPlayer owner) {
        return BLAZES.computeIfAbsent(owner.getUUID(), k -> new BlazeState());
    }

    private static double blazeHeat(ServerPlayer owner) {
        var c = ArenaServer.combat(owner);
        return c == null ? 0 : c.resource();
    }

    private static boolean blazeWhiteHot(ServerPlayer owner) {
        double h = blazeHeat(owner);
        return h >= 50 && h < 100;
    }

    private static void addBlazeHeat(ServerPlayer owner, double delta, long now) {
        ArenaServer.resource(owner, delta);
        if (blazeHeat(owner) >= 100) {
            BlazeState b = blaze(owner);
            if (b.overheatUntil <= now) {
                b.overheatUntil = now + sec(3.5);
                ArenaStatuses.apply(owner, owner, STATUS_BLAZE_OVERHEAT, 1, 70, 1, "", 1, true, now);
                ArenaStatuses.apply(owner, owner, "silence", 1, 70, 1, "", 1, true, now);
                EngineV2VisualEvents.area(owner, "blaze_overheat", owner.position(), 4.2, 70);
                CombatSounds.heroAt(owner, "passive_proc", owner.position());
            }
        }
    }

    private static boolean castBlazeQ(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        BlazeState b = blaze(owner);
        boolean hot = blazeWhiteHot(owner);
        Vec3 dir = aimDir(owner, center);
        Vec3 start = owner.getEyePosition().add(0, -0.2, 0);
        Vec3 end = start.add(dir.scale(10.5));
        var wall = ArenaFields.clip(owner, start, end);
        if (wall.getType() != HitResult.Type.MISS) end = wall.getLocation();
        double dmg = (78 + (rank - 1) * 28 + ap(owner) * 0.68) * (hot ? 1.20 : 1.0);
        List<LivingEntity> hits = enemiesOnLine(owner, start, end, 0.85);
        if (!hits.isEmpty()) {
            LivingEntity first = hits.get(0);
            end = first.getBoundingBox().getCenter();
            if (!ArenaStatuses.interceptProjectile(owner, first, start)) {
                ArenaServer.damage(owner, first, dmg, "magic_projectile", false, id);
                ArenaStatuses.apply(owner, first, "ignite", 12 + lv(owner) * 2.0, 50, 1, "", 1, false, now);
            }
        }
        b.expandUntil = Math.max(b.expandUntil, now + sec(2.0));
        addBlazeHeat(owner, 20, now);
        EngineV2VisualEvents.beam(owner, "blaze_salvo", start, end, 8);
        EngineV2VisualEvents.area(owner, "blaze_orbit_expand", owner.position(), 3.2, 40);
        return true;
    }

    private static boolean castBlazeW(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        BlazeState b = blaze(owner);
        boolean hot = blazeWhiteHot(owner);
        Vec3 dir = aimDir(owner, center);
        Vec3 perp = new Vec3(-dir.z, 0, dir.x).normalize();
        Vec3 mid = center != null ? clampReach(owner.position(), center, 9.0) : owner.position().add(dir.scale(5.5));
        Vec3 a = mid.add(perp.scale(-2.75));
        Vec3 c = mid.add(perp.scale(2.75));
        double dmg = (65 + (rank - 1) * 25 + ap(owner) * 0.55) * (hot ? 1.20 : 1.0);
        b.wires.add(new FireWire(a, c, dmg, id, now + sec(3.5), new HashSet<>()));
        addBlazeHeat(owner, 20, now);
        EngineV2VisualEvents.beam(owner, "blaze_wire", a.add(0, 0.5, 0), c.add(0, 0.5, 0), 70);
        return true;
    }

    private static boolean castBlazeE(ServerPlayer owner, String id, int rank, long now) {
        ArenaServer.resource(owner, -30);
        double dmg = 60 + (rank - 1) * 25 + ap(owner) * 0.50;
        int heroHits = 0;
        for (LivingEntity enemy : enemiesInRadius(owner, owner.position(), 6.5)) {
            if (!ArenaStatuses.has(enemy, "ignite")) continue;
            ArenaServer.damage(owner, enemy, dmg, "magic", false, id);
            EngineV2VisualEvents.beam(owner, "blaze_siphon", enemy.getBoundingBox().getCenter(), owner.getBoundingBox().getCenter(), 10);
            if (enemy instanceof ServerPlayer) heroHits++;
        }
        double shield = (65 + (rank - 1) * 22 + ap(owner) * 0.45) * (1 + Math.min(3, heroHits) * 0.35);
        ArenaStatuses.shield(owner, owner, shield, 60, "timed", 0, 1, now, id, "", "universal", "replace", false, false);
        EngineV2VisualEvents.area(owner, "blaze_siphon_ring", owner.position(), 6.5, 12);
        return true;
    }

    private static boolean castBlazeR(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        BlazeState b = blaze(owner);
        Vec3 dir = aimDir(owner, center);
        Vec3 start = center != null ? clampReach(owner.position(), center, 13.0) : owner.position().add(dir.scale(1.5));
        Vec3 end = start.add(dir.scale(13.5));
        double tickDmg = 34 + (rank - 1) * 16 + ap(owner) * 0.24;
        b.carpets.add(new InfernoCarpet(start, end, tickDmg, id, now, now + sec(4.5)));
        if (blazeHeat(owner) < 50) ArenaServer.resource(owner, 50 - blazeHeat(owner));
        addBlazeHeat(owner, 30, now);
        EngineV2VisualEvents.beam(owner, "blaze_carpet", start.add(0, 0.15, 0), end.add(0, 0.15, 0), 90);
        return true;
    }

    // =========================================================================
    // 4. CREAKING: Hidden Heart Respawn & Gaze-Check Control
    // =========================================================================
    private static boolean castCreakingHeart(ServerPlayer owner, Vec3 center, long now) {
        CreakingHeart h = HEARTS.computeIfAbsent(owner.getUUID(), k -> new CreakingHeart());
        Vec3 spot = center != null ? clampReach(owner.position(), center, 5.0) : owner.position();
        h.pos = findFloorSpot(owner, spot, owner.position());
        h.hp = 3;
        EngineV2VisualEvents.area(owner, "creaking_heart", h.pos, 0.8, 120);
        return true;
    }

    private static boolean castCreakingGaze(ServerPlayer owner, String id, JsonObject e, int rank, Vec3 center, long now) {
        String mode = str(e, "mode", "root");
        if (mode.equals("fear_ring")) {
            double dmg = 140 + (rank - 1) * 65 + bonusAd(owner) * 0.65;
            EngineV2VisualEvents.area(owner, "creaking_nightmare", owner.position(), 4.8, 16);
            for (LivingEntity enemy : enemiesInRadius(owner, owner.position(), 4.8)) {
                ArenaServer.damage(owner, enemy, dmg, "magic", false, id);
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
            ArenaServer.damage(owner, enemy, dmg, "physical", false, id);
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
        w.skullRem = 12.5;
        w.skullDmg = 95 + (rank - 1) * 35 + ap(owner) * 0.82;
        w.skullUntil = now + sec(1.6);
        EngineV2VisualEvents.beam(owner, "wither_blue_skull", w.skullPos, w.skullPos.add(dir.scale(12.5)), 16);
        return true;
    }

    private static void detonateBlueSkull(ServerPlayer owner, WitherState w, String id, long now) {
        Vec3 at = w.skullPos;
        double dmg = w.skullDmg;
        w.skullPos = null;
        w.skullUntil = 0;
        if (at == null) return;
        ArenaFields.breakWall(owner);
        EngineV2VisualEvents.area(owner, "wither_blue_boom", at, 2.2, 12);
        for (LivingEntity enemy : enemiesInRadius(owner, at, 2.2)) {
            if (ArenaStatuses.shieldAmount(enemy) > 0) ArenaStatuses.breakShield(enemy, dmg);
            ArenaServer.damage(owner, enemy, dmg, "magic", false, id);
            ArenaStatuses.apply(owner, enemy, "wither", 12 + lv(owner) * 1.8, 80, 1, "", 1, false, now);
        }
    }

    private static boolean castWitherR(ServerPlayer owner, String id, int rank, long now) {
        WitherState w = wither(owner);
        if (w.eclipseUntil > now) {
            // Recast Soul Eclipse Nova
            w.eclipseUntil = 0;
            EngineV2VisualEvents.area(owner, "wither_eclipse_nova", owner.position(), 5.2, 16);
            for (LivingEntity enemy : enemiesInRadius(owner, owner.position(), 5.2)) {
                ArenaServer.damage(owner, enemy, w.eclipseRecastDmg, "magic", false, id);
                ArenaStatuses.apply(owner, enemy, "slow", 0.45, 36, 1, "", 1, false, now);
            }
            return true;
        }
        double burst = 110 + (rank - 1) * 50 + ap(owner) * 0.55;
        w.eclipseTickDmg = 34 + (rank - 1) * 16 + ap(owner) * 0.22;
        w.eclipseRecastDmg = 135 + (rank - 1) * 65 + ap(owner) * 0.65;
        w.eclipseUntil = now + sec(6.5);
        w.nextEclipseTick = now + sec(1.0);
        EngineV2VisualEvents.area(owner, "wither_eclipse", owner.position(), 5.2, 130);
        for (LivingEntity enemy : enemiesInRadius(owner, owner.position(), 5.2)) {
            ArenaServer.damage(owner, enemy, burst, "magic", false, id);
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
        if (s.attachedAlly != null && (s.attachUntil <= now || !available(s.attachedAlly))) {
            s.attachedAlly = null;
            s.attachUntil = 0;
        }
        if (s.attachedAlly != null) {
            s.pos = s.attachedAlly.position().add(0, 1.1, 0);
        } else if (distSqr(owner, owner.position(), s.pos) > 15.0 * 15.0) {
            s.pos = owner.position().add(0, 0.9, 0);
        }
        if (s.pendingWAt > 0 && now >= s.pendingWAt) {
            Vec3 at = s.pendingWPos;
            double dmg = s.pendingWDmg;
            s.pendingWAt = -1;
            EngineV2VisualEvents.area(owner, "shulker_levitate", at, 2.4, 21);
            for (LivingEntity enemy : enemiesInRadius(owner, at, 2.4)) {
                ArenaServer.damage(owner, enemy, dmg, "magic", false, "w");
                ArenaStatuses.apply(owner, enemy, "airborne", 0.55, 21, 1, "", 1, false, now);
            }
        }
        if (s.pendingRAt > 0 && now >= s.pendingRAt) {
            Vec3 at = s.pendingRPos;
            double dmg = s.pendingRDmg;
            s.pendingRAt = -1;
            EngineV2VisualEvents.area(owner, "shulker_singularity", at, 3.6, 20);
            for (LivingEntity enemy : enemiesInRadius(owner, at, 3.6)) {
                ArenaServer.damage(owner, enemy, dmg, "magic", false, "r");
                ServerMotion.grab(owner, enemy, at, 10);
                ArenaStatuses.apply(owner, enemy, "grounded", 0.30, 32, 1, "", 1, false, now);
            }
        }
    }

    private static void tickGuardian(ServerPlayer owner, long now) {
        var prisms = PRISMS.get(owner.getUUID());
        if (prisms != null) prisms.removeIf(p -> p.until <= now);
        // Q tether
        LaserTether tether = TETHERS.get(owner.getUUID());
        if (tether != null && now >= tether.nextTick) {
            if (tether.ticksLeft <= 0) {
                TETHERS.remove(owner.getUUID());
            } else if (tether.prism != null) {
                if (tether.prism.until <= now || distSqr(owner, owner.position(), tether.prism.pos) > 12.5 * 12.5) {
                    TETHERS.remove(owner.getUUID());
                } else {
                    EngineV2VisualEvents.beam(owner, "guardian_laser", owner.getEyePosition(), tether.prism.pos, 10);
                    List<LivingEntity> split = enemiesInRadius(owner, tether.prism.pos, 7.0);
                    int count = 0;
                    for (LivingEntity enemy : split) {
                        if (count++ >= 3) break;
                        ArenaServer.damage(owner, enemy, tether.tickDmg * 0.85, "magic", false, tether.skillId);
                        applyPrismBrand(owner, enemy, tether.skillId, now);
                        EngineV2VisualEvents.beam(owner, "guardian_refract", tether.prism.pos, enemy.getBoundingBox().getCenter(), 10);
                        if (tether.ticksLeft == 1) ArenaStatuses.apply(owner, enemy, "stun", 1, 16, 1, "", 1, false, now);
                    }
                    if (tether.ticksLeft > 1) {
                        TETHERS.put(owner.getUUID(), new LaserTether(null, tether.prism, tether.tickDmg, tether.skillId,
                                now + sec(0.5), tether.ticksLeft - 1));
                    } else TETHERS.remove(owner.getUUID());
                }
            } else if (tether.target != null && tether.target.isAlive()
                    && distSqr(owner, owner.position(), tether.target.position()) <= 12.0 * 12.0) {
                ArenaServer.damage(owner, tether.target, tether.tickDmg, "magic", false, tether.skillId);
                applyPrismBrand(owner, tether.target, tether.skillId, now);
                EngineV2VisualEvents.beam(owner, "guardian_laser", owner.getEyePosition(), tether.target.getBoundingBox().getCenter(), 10);
                if (tether.ticksLeft == 1) ArenaStatuses.apply(owner, tether.target, "stun", 1, 16, 1, "", 1, false, now);
                if (tether.ticksLeft > 1) {
                    TETHERS.put(owner.getUUID(), new LaserTether(tether.target, null, tether.tickDmg, tether.skillId,
                            now + sec(0.5), tether.ticksLeft - 1));
                } else TETHERS.remove(owner.getUUID());
            } else {
                TETHERS.remove(owner.getUUID());
            }
        }
        // E delayed slices
        var slices = PENDING_SLICES.get(owner.getUUID());
        if (slices != null && !slices.isEmpty()) {
            for (var it = slices.iterator(); it.hasNext();) {
                PendingSlice slice = it.next();
                if (now < slice.triggerAt) continue;
                it.remove();
                EngineV2VisualEvents.beam(owner, "guardian_slice", slice.start.add(0, 0.4, 0), slice.end.add(0, 0.4, 0), 12);
                CombatSounds.skillById(owner, slice.skillId, "impact", slice.end);
                for (LivingEntity enemy : enemiesOnLine(owner, slice.start, slice.end, 1.25)) {
                    ArenaServer.damage(owner, enemy, slice.dmg, "magic", false, slice.skillId);
                    ArenaStatuses.apply(owner, enemy, "slow", 0.32, 30, 1, "", 1, false, now);
                    applyPrismBrand(owner, enemy, slice.skillId, now);
                }
                if (prisms != null) {
                    for (PrismNode p : prisms) {
                        if (pointSegmentDistSqr(p.pos, slice.start, slice.end) <= 1.8 * 1.8) {
                            EngineV2VisualEvents.area(owner, "guardian_prism_flash", p.pos, 3.2, 14);
                            for (LivingEntity enemy : enemiesInRadius(owner, p.pos, 3.2)) {
                                ArenaServer.damage(owner, enemy, slice.dmg * 0.55, "magic", false, slice.skillId);
                                ArenaStatuses.apply(owner, enemy, "blind", 1, 22, 1, "", 1, false, now);
                                applyPrismBrand(owner, enemy, slice.skillId, now);
                            }
                        }
                    }
                }
            }
        }
        // R sweeping fusion beam
        FusionBeam beam = FUSION_BEAMS.get(owner.getUUID());
        if (beam != null && now >= beam.nextTick) {
            if (beam.ticksLeft <= 0 || !ArenaStatuses.canChannel(owner, true)) {
                FUSION_BEAMS.remove(owner.getUUID());
            } else {
                Vec3 desired = aimDir(owner, null);
                Vec3 dir = beam.dir.scale(0.65).add(desired.scale(0.35)).normalize();
                Vec3 start = owner.getEyePosition().add(0, -0.2, 0);
                Vec3 end = start.add(dir.scale(15.5));
                EngineV2VisualEvents.beam(owner, "guardian_fusion", start, end, 6);
                CombatSounds.skillById(owner, beam.skillId, "loop", owner.position());
                Set<UUID> mainHits = new HashSet<>();
                for (LivingEntity enemy : enemiesOnLine(owner, start, end, 1.35)) {
                    mainHits.add(enemy.getUUID());
                    ArenaServer.damage(owner, enemy, beam.tickDmg, "magic", false, beam.skillId);
                    ArenaStatuses.apply(owner, enemy, "slow", 0.25, 16, 1, "", 1, false, now);
                    applyPrismBrand(owner, enemy, beam.skillId, now);
                }
                if (prisms != null) {
                    for (PrismNode p : prisms) {
                        if (pointSegmentDistSqr(p.pos, start, end) <= 1.8 * 1.8) {
                            LivingEntity focus = nearestEnemy(owner, p.pos, 10.5);
                            Vec3 refDir = focus != null ? focus.position().subtract(p.pos).multiply(1, 0, 1).normalize() : dir;
                            Vec3 refEnd = p.pos.add(refDir.scale(10.0));
                            EngineV2VisualEvents.beam(owner, "guardian_refract", p.pos, refEnd, 6);
                            for (LivingEntity enemy : enemiesOnLine(owner, p.pos, refEnd, 1.25)) {
                                if (mainHits.contains(enemy.getUUID())) {
                                    ArenaServer.damage(owner, enemy, beam.tickDmg * 0.35, "true", false, beam.skillId);
                                } else {
                                    ArenaServer.damage(owner, enemy, beam.tickDmg * 0.85, "magic", false, beam.skillId);
                                    applyPrismBrand(owner, enemy, beam.skillId, now);
                                }
                            }
                        }
                    }
                }
                if (beam.ticksLeft > 1) {
                    FUSION_BEAMS.put(owner.getUUID(), new FusionBeam(dir, beam.tickDmg, beam.skillId,
                            now + sec(0.25), beam.ticksLeft - 1));
                } else FUSION_BEAMS.remove(owner.getUUID());
            }
        }
    }

    private static void tickBlaze(ServerPlayer owner, long now) {
        BlazeState b = blaze(owner);
        boolean overheat = b.overheatUntil > now;
        double radius = overheat ? 4.2 : (b.expandUntil > now ? 3.2 : 1.8);
        b.orbitAngle = (b.orbitAngle + (overheat ? 0.22 : 0.12)) % (Math.PI * 2);
        // Passive 12-rod orbit damage every ~0.2s check (per-target ICD 1.2s, or 0.5s in Overheat)
        if (!ArenaStatuses.has(owner, "break_passive") && now % toEngine(4) == 0) {
            long icd = overheat ? sec(0.5) : sec(1.2);
            double rodDmg = (16 + 4.0 * lv(owner) + ap(owner) * 0.16) * (overheat ? 1.35 : 1.0);
            for (LivingEntity enemy : enemiesInRadius(owner, owner.position(), radius + 0.5)) {
                double d = Math.sqrt(distSqr(owner, owner.position(), enemy.position()));
                if (d < Math.max(0.4, radius - 0.85) && !overheat) continue;
                if (b.rodHitIcd.getOrDefault(enemy.getUUID(), 0L) > now) continue;
                b.rodHitIcd.put(enemy.getUUID(), now + icd);
                ArenaServer.damage(owner, enemy, rodDmg, "magic", false, "cage");
                ArenaStatuses.apply(owner, enemy, "ignite", 10 + lv(owner) * 1.5, 40, 1, "", 1, true, now);
            }
        }
        // W fire tripwires
        b.wires.removeIf(w -> w.until <= now);
        for (FireWire w : b.wires) {
            for (LivingEntity enemy : enemiesOnLine(owner, w.a, w.b, 0.75)) {
                if (w.hit.add(enemy.getUUID())) {
                    ArenaServer.damage(owner, enemy, w.dmg, "magic", false, w.skillId);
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
            if (now >= c.nextTick) {
                for (LivingEntity enemy : enemiesOnLine(owner, c.start, c.end, 1.45)) {
                    ArenaServer.damage(owner, enemy, c.tickDmg, "magic", false, c.skillId);
                    ArenaStatuses.apply(owner, enemy, "slow", 0.35, 16, 1, "", 1, false, now);
                    ArenaStatuses.apply(owner, enemy, "ignite", 12 + lv(owner) * 2.0, 40, 1, "", 1, false, now);
                }
                int idx = b.carpets.indexOf(c);
                if (idx >= 0) b.carpets.set(idx, new InfernoCarpet(c.start, c.end, c.tickDmg, c.skillId, now + sec(0.5), c.until));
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
        if (h.reformAt > 0) {
            owner.setHealth(1.0f);
            if (now >= h.reformAt) {
                h.reformAt = -1;
                ArenaStatuses.remove(owner, "invulnerable");
                Vec3 dest = findFloorSpot(owner, h.pos, owner.position());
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
                for (int i = 0; i < shots; i++) {
                    LivingEntity t = withered.get(i);
                    EngineV2VisualEvents.beam(owner, "wither_side_skull", owner.getEyePosition(), t.getBoundingBox().getCenter(), 6);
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
                if (ArenaServer.damage(owner, enemy, w.eclipseTickDmg, "magic", false, "storm")) {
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
            if (b != null && b.overheatUntil > now) {
                ArenaServer.damage(source, target, 24 + 5.0 * lv(source) + ap(source) * 0.25, "magic", false, "cage");
            }
        }
        // Skeleton Q boomerang catch synergy + distant shot passive
        if ("skeleton".equals(hero) && basic && distSqr(source, source.position(), target.position()) >= 5.5 * 5.5) {
            ArenaServer.resource(source, 6 + lv(source) / 5.0);
            ArenaStatuses.apply(source, source, "haste", 0.24, 24, 1, "", 1, true, now);
            var c = ArenaServer.combat(source);
            if (c != null) c.skills().reduceCooldown("shaft", 0.5, 0, now);
        }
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
        if ("wither".equals(ArenaServer.heroId(killer))) {
            WitherState w = wither(killer);
            w.soulShards = Math.min(30, w.soulShards + 1);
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
            if (p != null && room.side(p) == side && entry.getValue().pos != null
                    && entry.getValue().pos.subtract(point).horizontalDistanceSqr() <= 4.5 * 4.5) return true;
        }
        return false;
    }

    static boolean recastAvailable(ServerPlayer owner, String skillId, long now) {
        if ("shulker".equals(ArenaServer.heroId(owner)) && "e".equals(skillId)) {
            ShulkerShell s = SHELLS.get(owner.getUUID());
            return s != null && s.attachedAlly != null && s.attachedAlly != owner && s.attachUntil > now;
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
                boolean closed = s != null && now - s.stillSince >= sec(1.2);
                resources.add(hudItem("shulker_shell", closed ? "紫晶壳核（合壳）" : "紫晶壳核", "bar",
                        closed ? 1 : 0, 1, closed, "#B673FF", "EngineV2.shulker",
                        "离体紫晶壳核提供视野并作为技能锚点。", "原地静止1.2秒合拢外壳，护甲与魔抗提高22%。"));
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
        PENDING_SLICES.remove(id);
        BLAZES.remove(id);
        HEARTS.remove(id);
        WITHERS.remove(id);
    }

    static void reset() {
        SHELLS.clear();
        PRISMS.clear();
        TETHERS.clear();
        FUSION_BEAMS.clear();
        PENDING_SLICES.clear();
        BLAZES.clear();
        HEARTS.clear();
        WITHERS.clear();
    }
}
