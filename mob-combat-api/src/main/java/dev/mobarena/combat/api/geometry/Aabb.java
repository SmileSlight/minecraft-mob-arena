package dev.mobarena.combat.api.geometry;

import java.util.Objects;

public record Aabb(Vec3 minimum, Vec3 maximum) {
    public Aabb {
        Objects.requireNonNull(minimum, "minimum");
        Objects.requireNonNull(maximum, "maximum");
        if (minimum.x() > maximum.x() || minimum.y() > maximum.y() || minimum.z() > maximum.z()) throw new IllegalArgumentException("Inverted AABB");
    }

    public Aabb expanded(double radius) {
        if (!Double.isFinite(radius) || radius < 0) throw new IllegalArgumentException("Invalid radius");
        var delta = new Vec3(radius, radius, radius);
        return new Aabb(minimum.subtract(delta), maximum.add(delta));
    }

    public static Aabb aroundSegment(Vec3 from, Vec3 to, double radius) {
        return new Aabb(new Vec3(Math.min(from.x(), to.x()), Math.min(from.y(), to.y()), Math.min(from.z(), to.z())),
                new Vec3(Math.max(from.x(), to.x()), Math.max(from.y(), to.y()), Math.max(from.z(), to.z()))).expanded(radius);
    }
}
