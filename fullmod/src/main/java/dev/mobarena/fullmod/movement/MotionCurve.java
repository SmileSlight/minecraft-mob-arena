package dev.mobarena.fullmod.movement;

import net.minecraft.world.phys.Vec3;

/** A shared, bounded curve. It predicts presentation, never grants a server-side hit or destination. */
public final class MotionCurve {
    public static final int DASH_TICKS = 6;
    public static final float DASH_ARC = .45f;
    private MotionCurve() {}

    public static double dashDistance(double impulse) { return Math.clamp(impulse, 0, 3.5) * 4.8; }

    public static Vec3 sample(Vec3 from, Vec3 to, double phase, double arc) {
        double t = Math.clamp(phase, 0, 1);
        return from.lerp(to, t).add(0, 4 * Math.max(0, arc) * t * (1 - t), 0);
    }

    public static boolean finite(Vec3 position) {
        return Double.isFinite(position.x) && Double.isFinite(position.y) && Double.isFinite(position.z);
    }
}
