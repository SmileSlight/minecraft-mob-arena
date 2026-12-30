package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.MobArena;
import dev.mobarena.fullmod.data.CombatRadii;
import dev.mobarena.fullmod.match.UnitCollision;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.golem.SnowGolem;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Authoritative server-side unit body-blocking across heroes, bots, minions,
 * training dummies, summons, and jungle monsters, with skill-driven ghosting exemptions.
 */
public final class ArenaUnitCollision {
    private static final double DUMMY_RADIUS = 0.475;
    private static final double HOVER_GROUND_EXTEND = 0.95;
    private static final Set<String> GHOST_STATUSES = Set.of(
            "silverfish_burrowed_v23",
            "skeleton_horse_rider_slow_immunity_v8",
            "volicreeper_stormform_v20",
            "vex_wall_phase_v23",
            "ghast_ethereal_v8",
            "ethereal",
            "void_phase_v18"
    );

    private ArenaUnitCollision() {}

    public static double radius(LivingEntity entity) {
        if (Boolean.TRUE.equals(entity.getAttached(MobArena.TRAINING_DUMMY)) || entity instanceof SnowGolem) {
            return DUMMY_RADIUS;
        }
        CombatRadii profile = ArenaRadii.configured(entity);
        return profile != null ? profile.push() : ArenaRadii.nativeRadius(entity);
    }

    public static double minY(LivingEntity entity) {
        double y = entity.getY();
        // Hovering heroes (Wither 0.50m, Ender Dragon 0.75m, Phantom, Blaze) still occupy the
        // ground combat plane and must body-block low-profile units (Cave Spider, Silverfish, etc.)
        // unless genuinely airborne/leaping.
        if (!ArenaStatuses.has(entity, "airborne")
                && !(entity instanceof ServerPlayer p && ServerMotion.active(p))) {
            double surface = ArenaCombatLayers.surface(entity);
            if (Double.isFinite(surface) && y - surface <= HOVER_GROUND_EXTEND) {
                return Math.min(y, surface);
            }
        }
        return y;
    }

    public static double maxY(LivingEntity entity) {
        return entity.getBoundingBox().maxY;
    }

    /** True when {@code unit} currently phases through other units due to a skill, item, or state. */
    public static boolean ignoresUnitCollision(LivingEntity unit) {
        if (unit == null || !unit.isAlive() || unit.isRemoved() || unit.isSpectator() || unit.noPhysics) return true;
        if (unit instanceof ArmorStand || MatchVision.isWard(unit) || MatchRooms.paused(unit)) return true;
        if (MatchUnits.phasedMatchUnit(unit)) return true;
        if (SunPrismRework.boxed(unit) || EngineV2Mechanics.wallPhasing(unit)) return true;
        if (ArenaStatuses.has(unit, "unit_phase")
                || ArenaStatuses.has(unit, "wall_phase")
                || ArenaStatuses.has(unit, "ethereal")
                || ArenaStatuses.has(unit, "invisible")
                || ArenaStatuses.has(unit, "camouflage")
                || ArenaStatuses.has(unit, "airborne")
                || ArenaStatuses.has(unit, "grab")
                || ArenaStatuses.has(unit, "invulnerable")) {
            return true;
        }
        for (String status : GHOST_STATUSES) {
            if (ArenaStatuses.stacks(unit, status) > 0) return true;
        }
        if (SeasonGear.has(unit, "phantom_dancer")) return true;
        if (unit instanceof ServerPlayer player) {
            if (!ArenaServer.active(player) || MatchParticipant.waiting(player)) return true;
            if (ServerMotion.active(player) || SeasonGear.stasis(player) || MatchEconomy.ghosting(player)) return true;
            if (EngineV2SpatialAnchors.isWitherStorm(player)) return true;
            if (RuneEffects.selected(player, "nimbus") && ArenaServer.stat(player, "ghost") > 0) return true;
            if (V19SignatureMechanics.splitting(player)
                    || V19SignatureMechanics.carryingAlly(player)
                    || V19SignatureMechanics.beingCarried(player)) {
                return true;
            }
        }
        return false;
    }

    private static boolean alliedDecoyPair(LivingEntity first, LivingEntity second) {
        return isDecoyAlliedWith(first, second) || isDecoyAlliedWith(second, first);
    }

    private static boolean isDecoyAlliedWith(LivingEntity candidateDecoy, LivingEntity other) {
        if (!ArenaSummons.decoy(candidateDecoy)) return false;
        ServerPlayer decoyOwner = ArenaSummons.owner(candidateDecoy);
        if (decoyOwner == null) return false;
        if (other == decoyOwner || decoyOwner.isAlliedTo(other) || ArenaSummons.allied(decoyOwner, other)) return true;
        ServerPlayer otherOwner = ArenaSummons.owner(other);
        return otherOwner != null && (otherOwner == decoyOwner || decoyOwner.isAlliedTo(otherOwner));
    }

    public static List<UnitCollision.Blocker> blockers(LivingEntity actor) {
        return blockers(actor, Vec3.ZERO);
    }

    public static List<UnitCollision.Blocker> blockers(LivingEntity actor, Vec3 movementHint) {
        if (ignoresUnitCollision(actor)) return List.of();
        double selfRadius = radius(actor);
        double reach = selfRadius + CombatRadii.MAX_RADIUS + Math.max(0.75, movementHint.horizontalDistance());
        AABB box = actor.getBoundingBox();
        double yLow = Math.min(box.minY, minY(actor)) - 1.0;
        double yHigh = box.maxY + 1.5;
        AABB query = new AABB(box.minX - reach, yLow, box.minZ - reach,
                box.maxX + reach, yHigh, box.maxZ + reach);
        List<LivingEntity> candidates = actor.level().getEntitiesOfClass(LivingEntity.class, query,
                other -> other != actor
                        && !other.isPassengerOfSameVehicle(actor)
                        && !ignoresUnitCollision(other)
                        && !alliedDecoyPair(actor, other));
        if (candidates.isEmpty()) return List.of();
        List<UnitCollision.Blocker> out = new ArrayList<>(candidates.size());
        for (LivingEntity other : candidates) {
            out.add(new UnitCollision.Blocker(other.getX(), other.getZ(),
                    minY(other), maxY(other), radius(other)));
        }
        return out;
    }

    public static Vec3 nativeStep(LivingEntity actor, Vec3 delta) {
        if (delta.x == 0 && delta.z == 0) return delta;
        List<UnitCollision.Blocker> list = blockers(actor, delta);
        if (list.isEmpty()) return delta;
        return UnitCollision.nativeStep(list, actor, radius(actor), minY(actor), maxY(actor), delta);
    }
}
