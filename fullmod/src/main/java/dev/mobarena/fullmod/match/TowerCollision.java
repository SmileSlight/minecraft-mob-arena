package dev.mobarena.fullmod.match;

import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Solid footprints for movement only. Neither attack reach nor projectile targeting uses the skirt. */
public final class TowerCollision {
    public static final double PLINTH = 1.37;
    public static final double RADIUS = PLINTH + .08;
    private static final double EPS = 1e-8;

    private TowerCollision() {}

    public static boolean clear(List<Vec3> towers, Vec3 at, double body) {
        double r = RADIUS + body;
        for (int i = 0; i < towers.size(); i++) {
            Vec3 c = towers.get(i);
            double x = at.x - c.x, z = at.z - c.z;
            if (x * x + z * z < r * r - EPS) return false;
        }
        return true;
    }

    /** First contact distance on a horizontal unit ray. A body already overlapping may move out. */
    public static double entry(double x, double z, double dx, double dz, double radius) {
        double along = x * dx + z * dz;
        if (along <= 0) return Double.POSITIVE_INFINITY;
        double cross = x * dz - z * dx;
        double chord = radius * radius - cross * cross;
        return chord <= EPS ? Double.POSITIVE_INFINITY : Math.max(0, along - Math.sqrt(chord));
    }

    /** A displacement never gains a sideways component. The caller controls the vertical arc. */
    public static Vec3 clip(List<Vec3> towers, Vec3 from, Vec3 to, double body) {
        return sweep(towers, from, to, body, false);
    }

    /** Walk to first contact, then project the remainder along the tangent. */
    public static Vec3 walk(List<Vec3> towers, Vec3 from, Vec3 to, double body) {
        return sweep(towers, from, to, body, true);
    }

    /** Apply the same native physics step to local prediction, bots, pushes and lane units. */
    public static Vec3 movement(List<Vec3> towers, Vec3 from, Vec3 delta, double body) {
        if (towers.isEmpty()) return delta;
        Vec3 wanted = from.add(delta), end = walk(towers, from, wanted, body);
        return end == wanted ? delta : new Vec3(end.x - from.x, delta.y, end.z - from.z);
    }

    /** A tangent may add sideways motion after vanilla resolved a nearby ice wall. In that case
     * shorten the original step instead, never slide the actor into the adjacent block. */
    public static Vec3 nativeStep(List<Vec3> towers, LivingEntity actor, Vec3 delta) {
        if (towers.isEmpty()) return delta;
        Vec3 from = actor.position();
        double body = actor.getBbWidth() * .5;
        Vec3 adjusted = movement(towers, from, delta, body);
        if (adjusted == delta || adjusted.horizontalDistanceSqr() < EPS) return adjusted;
        var box = actor.getBoundingBox().move(adjusted).deflate(1.0e-6);
        if (!actor.level().getBlockCollisions(actor, box).iterator().hasNext()) return adjusted;
        Vec3 end = clip(towers, from, from.add(delta), body);
        return new Vec3(end.x - from.x, delta.y, end.z - from.z);
    }

    private static Vec3 sweep(List<Vec3> towers, Vec3 from, Vec3 to, double body, boolean slide) {
        if (towers.isEmpty()) return to;
        double dx = to.x - from.x, dz = to.z - from.z;
        double length = Math.sqrt(dx * dx + dz * dz);
        if (length < EPS) return to;
        double vx = dx / length, vz = dz / length;
        double limit = length, r = RADIUS + body;
        Vec3 hit = null;
        for (int i = 0; i < towers.size(); i++) {
            Vec3 c = towers.get(i);
            double x = c.x - from.x, z = c.z - from.z;
            if (Math.abs(x) > Math.abs(dx) + r || Math.abs(z) > Math.abs(dz) + r) continue;
            double d = entry(x, z, vx, vz, r);
            if (d + EPS < limit) {
                limit = d;
                hit = c;
            }
        }
        if (hit == null) return to;
        double x = from.x + vx * limit, z = from.z + vz * limit;
        if (!slide) return new Vec3(x, to.y, z);
        double nx = x - hit.x, nz = z - hit.z;
        double normal = (nx * vx + nz * vz) / (nx * nx + nz * nz);
        var adjusted = new Vec3(x + (vx - nx * normal) * (length - limit), to.y,
                z + (vz - nz * normal) * (length - limit));
        // A long movement packet could meet a second tower after sliding along the first.
        return clip(towers, from, adjusted, body);
    }
}
