package dev.mobarena.fullmod.movement;

import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.function.DoubleFunction;
import java.util.function.DoublePredicate;

/** A shared, bounded curve. It predicts presentation, never grants a server-side hit or destination. */
public final class MotionCurve {
    public static final int DASH_TICKS = 6;
    public static final float DASH_ARC = .45f;
    private MotionCurve() {}

    public static double dashDistance(double impulse) { return Math.clamp(impulse, 0, 3.5) * 4.8; }

    /** Cross a thin obstruction only when the requested point is past its midpoint. */
    public static Vec3 wallBlink(double distance, DoublePredicate clear, DoubleFunction<Vec3> landing) {
        double aim = Math.clamp(distance, 0, 32);
        double limit = Math.min(32, aim + 1.25);
        double blockedFrom = Double.NaN;
        var candidates = new ArrayList<Double>();
        for (double reach = 0; reach < limit;) {
            reach = Math.min(reach < aim ? aim : limit, reach + .25);
            if (!clear.test(reach)) {
                if (Double.isNaN(blockedFrom)) blockedFrom = reach;
                if (reach - blockedFrom > 2.5) break;
                continue;
            }
            if (!Double.isNaN(blockedFrom)) {
                if (reach - blockedFrom > 2.75 || aim < (blockedFrom + reach) * .5) break;
                blockedFrom = Double.NaN;
            } else if (reach > aim) break;
            if (reach < 1) continue;
            candidates.add(reach);
            if (reach >= aim) break;
        }
        for (int i = candidates.size() - 1; i >= 0; i--) {
            Vec3 destination = landing.apply(candidates.get(i));
            if (destination != null) return destination;
        }
        return null;
    }

    public static Vec3 sample(Vec3 from, Vec3 to, double phase, double arc) {
        double t = Math.clamp(phase, 0, 1);
        return from.lerp(to, t).add(0, 4 * Math.max(0, arc) * t * (1 - t), 0);
    }

    public static boolean finite(Vec3 position) {
        return Double.isFinite(position.x) && Double.isFinite(position.y) && Double.isFinite(position.z);
    }
}
