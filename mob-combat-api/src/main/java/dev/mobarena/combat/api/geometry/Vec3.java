package dev.mobarena.combat.api.geometry;

public record Vec3(double x, double y, double z) {
    public static final Vec3 ZERO = new Vec3(0, 0, 0);

    public Vec3 {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) throw new IllegalArgumentException("Nonfinite vector");
    }

    public Vec3 add(Vec3 other) { return new Vec3(x + other.x, y + other.y, z + other.z); }
    public Vec3 subtract(Vec3 other) { return new Vec3(x - other.x, y - other.y, z - other.z); }
    public Vec3 multiply(double value) { return new Vec3(x * value, y * value, z * value); }
    public double lengthSquared() { return x * x + y * y + z * z; }
    public double length() { return Math.hypot(Math.hypot(x, y), z); }
    public Vec3 normalized() { double length = length(); return length == 0 ? ZERO : multiply(1 / length); }
    public Vec3 lerp(Vec3 other, double fraction) { return add(other.subtract(this).multiply(fraction)); }
    public double component(int axis) {
        return switch (axis) { case 0 -> x; case 1 -> y; case 2 -> z; default -> throw new IllegalArgumentException("Invalid axis"); };
    }
}
