package dev.mobarena.fullmod.movement;

import java.util.function.BiPredicate;
import net.minecraft.world.phys.Vec3;

/** A bounded takeoff, crossing and descent for paths that would clip a wall on a normal arc. */
public final class WallFlight {
    private WallFlight() {}
    private static final double LIFT = 1.0 / 6;
    public static final int MAX_RISE = 8;
    /** Imported valley canopies and bridge towers reach 15 blocks above the playable floor. */
    public static final int MAP_RISE = 15;

    public static Vec3 sample(Vec3 from, Vec3 to, double progress, float clearance) {
        double t = Math.clamp(progress, 0, 1);
        double ceiling = Math.max(from.y, to.y) + clearance;
        if (t < LIFT) return from.add(0, (ceiling - from.y) * rise(t / LIFT), 0);
        if (t > 1 - LIFT) return to.add(0, (ceiling - to.y) * rise((1 - t) / LIFT), 0);
        double xz = (t - LIFT) / (1 - 2 * LIFT);
        return new Vec3(from.x + (to.x - from.x) * xz, ceiling, from.z + (to.z - from.z) * xz);
    }

    private static double rise(double t) { return t * (2 - t); }

    /** Check the actual corners even if one network update spans a turn at the top of a wall. */
    public static boolean clear(Vec3 from, Vec3 to, float clearance, Vec3 current, Vec3 next,
                                BiPredicate<Vec3, Vec3> clearSegment) {
        if (current.subtract(next).horizontalDistanceSqr() < 1e-12) return clearSegment.test(current, next);
        double ceiling = Math.max(from.y, to.y) + clearance;
        Vec3 up = new Vec3(current.x, ceiling, current.z), across = new Vec3(next.x, ceiling, next.z);
        return (current.y == ceiling || clearSegment.test(current, up))
                && clearSegment.test(up, across)
                && (next.y == ceiling || clearSegment.test(across, next));
    }
}
