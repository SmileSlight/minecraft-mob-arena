package dev.mobarena.combat.engine.geometry;

import dev.mobarena.combat.api.geometry.Aabb;
import dev.mobarena.combat.api.geometry.Vec3;
import java.util.OptionalDouble;

public final class SweptAabb {
    private SweptAabb() {}

    /** Expanding an AABB is a conservative box sweep, not an exact swept sphere at its corners. */
    public static OptionalDouble intersectionFraction(Vec3 from, Vec3 to, Aabb bounds, double radius) {
        if (!Double.isFinite(radius) || radius < 0) throw new IllegalArgumentException("Invalid sweep radius");
        double entry = 0, exit = 1;
        for (int axis = 0; axis < 3; axis++) {
            double start = from.component(axis), delta = to.component(axis) - start;
            double low = bounds.minimum().component(axis) - radius, high = bounds.maximum().component(axis) + radius;
            if (delta == 0) {
                if (start < low || start > high) return OptionalDouble.empty();
                continue;
            }
            double a = (low - start) / delta, b = (high - start) / delta;
            entry = Math.max(entry, Math.min(a, b));
            exit = Math.min(exit, Math.max(a, b));
            if (entry > exit) return OptionalDouble.empty();
        }
        return OptionalDouble.of(entry);
    }
}
