package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.data.CombatRadii;
import java.util.Comparator;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;

/** Replaces vanilla entity-to-entity pushing for enrolled heroes, independently of block movement. */
public final class ArenaUnitPush {
    private static final int MAX_CONTACTS = 32;
    private static final double MAX_IMPULSE = .075;

    private ArenaUnitPush() {}

    public static boolean overrides(Entity first, Entity second) {
        if (first.level().isClientSide()) return false;
        if (MatchRooms.paused(first) || MatchRooms.paused(second)) return true;
        return first instanceof LivingEntity a && second instanceof LivingEntity b
                && (phased(a) || phased(b)
                || alliedDecoyPair(a, b)
                || eligible(a, b) && (ArenaRadii.configured(a) != null || ArenaRadii.configured(b) != null));
    }

    /** Allied decoys (e.g. Spider molt) have zero collision/push volume with their owner and all allied units. */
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

    private static boolean phased(LivingEntity unit) {
        return ArenaStatuses.has(unit, "unit_phase") || SeasonGear.has(unit, "phantom_dancer")
                || unit instanceof ServerPlayer p && (MatchEconomy.ghosting(p)
                    || RuneEffects.selected(p, "nimbus") && ArenaServer.stat(p,"ghost") > 0);
    }

    private static boolean eligible(LivingEntity first, LivingEntity second) {
        return !(first instanceof ArmorStand) && !(second instanceof ArmorStand)
                && !phased(first) && !phased(second)
                && !alliedDecoyPair(first, second)
                && !first.noPhysics && !second.noPhysics && !first.isPassengerOfSameVehicle(second)
                && EntitySelector.pushableBy(first).test(second) && EntitySelector.pushableBy(second).test(first);
    }

    static void tick(MinecraftServer server) {
        // Both ends of a pair must participate in the entity-id ordering below. Match bots
        // are tracked by their world and do not have a login in the server's PlayerList.
        for (var level : server.getAllLevels()) for (ServerPlayer player : level.players()) {
            if (player.isRemoved() || player.hasDisconnected() || player.level() != level
                    || MatchRooms.paused(player) || MatchRooms.actor(server, player.getUUID()) != player) continue;
            CombatRadii profile = ArenaRadii.configured(player);
            if (profile == null || !player.isAlive() || player.isSpectator()) continue;
            ArenaCombatLayers.surface(player);
            double searchRadius = profile.push() + CombatRadii.MAX_RADIUS;
            var body = player.getBoundingBox();
            // The takeoff layer survives high knockups, so the broad phase must not
            // silently restore a five-block vertical limit to otherwise planar pairs.
            var search = new AABB(body.minX - searchRadius, player.level().getMinY(), body.minZ - searchRadius,
                    body.maxX + searchRadius, player.level().getMinY() + player.level().getHeight(), body.maxZ + searchRadius);
            var nearby = player.level().getEntitiesOfClass(LivingEntity.class,
                    search,
                    other -> other != player && !MatchRooms.paused(other) && eligible(player, other));
            nearby.sort(Comparator.<LivingEntity>comparingDouble(other -> player.position().subtract(other.position()).horizontalDistanceSqr())
                    .thenComparingInt(LivingEntity::getId));
            int contacts = 0;
            for (LivingEntity other : nearby) {
                CombatRadii theirs = ArenaRadii.configured(other);
                if (theirs != null && other.getId() < player.getId()) continue;
                double otherRadius = theirs == null ? ArenaRadii.nativeRadius(other) : theirs.push();
                double dx = other.getX() - player.getX(), dz = other.getZ() - player.getZ();
                double distance = Math.hypot(dx, dz), limit = profile.push() + otherRadius;
                // Hard cylinder collision owns outer contact; only gently separate deep stationary overlaps.
                if (distance >= limit * 0.72 || !ArenaCombatLayers.same(player, other)) continue;
                if (!ArenaFields.sight(player, player.getEyePosition(), other.getEyePosition())) continue;
                push(player, other, dx, dz, distance, limit * 0.72 - distance);
                if (++contacts == MAX_CONTACTS) break;
            }
        }
    }

    private static void push(LivingEntity first, LivingEntity second, double dx, double dz, double distance, double overlap) {
        boolean firstMoves = ArenaStatuses.canMove(first), secondMoves = ArenaStatuses.canMove(second);
        if (!firstMoves && !secondMoves) return;
        double impulse = Math.min(MAX_IMPULSE, overlap * .20) * (firstMoves && secondMoves ? .5 : 1);
        double x = distance < 1.0e-5 ? (first.getId() < second.getId() ? impulse : -impulse) : dx / distance * impulse;
        double z = distance < 1.0e-5 ? 0 : dz / distance * impulse;
        if (firstMoves) { first.push(-x, 0, -z); first.hurtMarked = true; }
        if (secondMoves) { second.push(x, 0, z); second.hurtMarked = true; }
    }
}
