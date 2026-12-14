package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.CombatRadii;
import dev.mobarena.fullmod.data.PlanarGeometry;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Arena contact, reach and picking use independent XZ circles. World blocks still use native voxel clips. */
final class ArenaGeometry {
    private static final double EPSILON = 1.0e-9;

    private ArenaGeometry() {}

    static boolean usePlanar(ServerPlayer owner) { return ArenaRadii.configured(owner) != null; }

    static double radius(LivingEntity target, boolean selection) {
        return selection ? ArenaRadii.selection(target) : ArenaRadii.hit(target);
    }

    static Vec3 actorCenter(ServerPlayer owner, LivingEntity actor) {
        Vec3 center = actor.getBoundingBox().getCenter();
        if (!usePlanar(owner)) return center;
        return new Vec3(center.x, ArenaCombatLayers.surface(actor) + actor.getBbHeight() / 2, center.z);
    }

    static double centerDistanceSqr(ServerPlayer owner, LivingEntity target) {
        return usePlanar(owner) ? owner.position().subtract(target.position()).horizontalDistanceSqr() : owner.distanceToSqr(target);
    }

    static boolean centerInRange(ServerPlayer owner, LivingEntity target, double range, boolean crossLayers) {
        return target != null && target.level() == owner.level() && centerDistanceSqr(owner, target) <= range * range
                && (!usePlanar(owner) || crossLayers || ArenaCombatLayers.same(owner, target));
    }

    static boolean basicInRange(ServerPlayer owner, LivingEntity target, double range) {
        if (!usePlanar(owner)) return true;
        double limit = MatchUnits.siegeRange(target, range) + radius(owner, false) + radius(target, false);
        return centerInRange(owner, target, limit, false);
    }

    static boolean edgeInRange(ServerPlayer owner, Vec3 from, LivingEntity target, double reach) {
        // A free-aimed projectile carries basicTravel (including the shooter's radius).
        // Enforce the same siege limit at the launch point, even without a clicked target.
        if (MatchUnits.tower(target)) {
            double body = ArenaRadii.hit(owner);
            reach = MatchUnits.siegeRange(target, reach - body) + body;
        }
        double limit = reach + ArenaRadii.hit(target);
        return target.position().subtract(from).horizontalDistanceSqr() <= limit * limit + EPSILON;
    }

    static double basicTravel(ServerPlayer owner, double range) {
        return usePlanar(owner) ? range + radius(owner, false) : range;
    }

    static Vec3 basicHeading(ServerPlayer owner, Vec3 direction) {
        if (!usePlanar(owner)) return direction;
        Vec3 flat = direction.multiply(1, 0, 1).normalize();
        if (flat.horizontalDistanceSqr() > EPSILON) return flat;
        double yaw = Math.toRadians(owner.getYRot());
        return new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
    }

    static Vec3 beforeWall(Vec3 from, Vec3 wall) {
        Vec3 travel = wall.subtract(from);
        double distance = travel.length();
        return distance <= .002 ? from : from.add(travel.scale(1 - .002 / distance));
    }

    static AABB searchBox(ServerPlayer owner, Vec3 from, Vec3 to, double padding) {
        var box = new AABB(from, to);
        if (!usePlanar(owner)) return box.inflate(padding);
        double h = padding + CombatRadii.MAX_RADIUS;
        return new AABB(box.minX - h, owner.level().getMinY(), box.minZ - h,
                box.maxX + h, owner.level().getMinY() + owner.level().getHeight(), box.maxZ + h);
    }

    static double contactFraction(ServerPlayer owner, LivingEntity target, Vec3 from, Vec3 to, double thickness, boolean selection) {
        if (usePlanar(owner)) {
            Vec3 center = target.position();
            return PlanarGeometry.segmentContact(from.x, from.z, to.x, to.z, center.x, center.z, radius(target, selection) + thickness);
        }
        double hPad = Math.max(thickness, .45);
        var raw = target.getBoundingBox();
        var box = new AABB(raw.minX - hPad, target.getY() - .35, raw.minZ - hPad,
                raw.maxX + hPad, target.getY() + target.getBbHeight() + .45, raw.maxZ + hPad);
        if (box.contains(from)) return 0;
        return box.clip(from, to).map(point -> from.distanceTo(point) / from.distanceTo(to)).orElse(Double.POSITIVE_INFINITY);
    }

    static Vec3 contact(ServerPlayer owner, LivingEntity target, Vec3 from, Vec3 to, double thickness) {
        double fraction = contactFraction(owner, target, from, to, thickness, false);
        return Double.isFinite(fraction) ? from.lerp(to, fraction) : to;
    }

    static boolean inside(JsonObject area, Vec3 center, Vec3 previous, Vec3 direction, LivingEntity target) {
        return PlanarGeometry.inside(area, center, previous, direction, target.position(), radius(target, false));
    }
}
