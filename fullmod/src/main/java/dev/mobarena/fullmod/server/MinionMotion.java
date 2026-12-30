package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.movement.MotionCurve;
import net.minecraft.world.phys.Vec3;

/** Forced motion for a single gravity-free lane unit. Durations here are 20 Hz room ticks.
 * The room owns the body and resolves each swept step against its live towers and terrain. */
final class MinionMotion {
    interface Body {
        Vec3 position();
        void moveTo(Vec3 desired);
    }

    private final Body body;
    private final double floor;
    private Vec3 step = Vec3.ZERO;
    private int horizontalTicks, arcTicks, elapsed;
    private double startY, height;
    private boolean steered;

    MinionMotion(Body body, double floor) {
        this.body = body;
        this.floor = floor;
    }

    boolean impulse(Vec3 direction, double power, double arc) {
        return impulse(direction, power, arc, Double.POSITIVE_INFINITY);
    }

    boolean impulse(Vec3 direction, double power, double arc, double limit) {
        Vec3 heading = direction.multiply(1, 0, 1).normalize();
        double distance = Math.min(limit, MotionCurve.dashDistance(power));
        if (heading.lengthSqr() < .0001 || distance <= 0) return false;
        return travel(heading.scale(distance), MotionCurve.DASH_TICKS, arc);
    }

    boolean launch(Vec3 offset, double power, int ticks) {
        if (!Double.isFinite(power) || power <= 0) return false;
        return travel(offset, ticks, Math.clamp(power * ticks / 4, 0, 3));
    }

    // A sweep may both knock a unit away and launch it. Keep the horizontal and
    // vertical clocks independent so the order of the two effects cannot erase either.
    boolean travel(Vec3 offset, int ticks, double arc) {
        if (!MotionCurve.finite(offset) || !Double.isFinite(arc) || ticks < 1) return false;
        boolean horizontal = offset.horizontalDistanceSqr() > 1e-8;
        if (!horizontal && arc <= 0) return false;
        ticks = Math.min(ticks, 40);
        if (horizontal) {
            step = offset.multiply(1, 0, 1).scale(1.0 / ticks);
            horizontalTicks = ticks;
        }
        if (arc > 0 && (elapsed >= arcTicks || arc >= height)) {
            startY = body.position().y;
            height = arc;
            arcTicks = ticks;
            elapsed = 0;
        }
        return true;
    }

    /** True while a knockback, launch, pull, or wall carry owns this minion's body. */
    boolean displacing() {
        return horizontalTicks > 0 || elapsed < arcTicks || steered;
    }

    /** Continuous controls are updated by the status clock, which may run faster than the room. */
    void steer(Vec3 delta) {
        if (horizontalTicks > 0 || elapsed < arcTicks || !MotionCurve.finite(delta)) return;
        steered = true;
        body.moveTo(body.position().add(delta.x, 0, delta.z));
    }

    /** A mounted charge or a newly placed wall takes control of the body immediately. */
    void carry(Vec3 destination) {
        if (!MotionCurve.finite(destination)) return;
        horizontalTicks = arcTicks = elapsed = 0;
        steered = true;
        body.moveTo(new Vec3(destination.x, floor, destination.z));
    }

    /** Returning true consumes this entire room tick, including the landing frame. */
    boolean tick() {
        boolean active = steered;
        steered = false;
        if (horizontalTicks == 0 && elapsed >= arcTicks) return active;
        Vec3 from = body.position();
        Vec3 next = horizontalTicks > 0 ? from.add(step) : from;
        double y = floor;
        if (elapsed < arcTicks) {
            double t = ++elapsed / (double)arcTicks;
            y += (startY - floor) * (1 - t) + 4 * height * t * (1 - t);
        }
        body.moveTo(new Vec3(next.x, y, next.z));
        if (horizontalTicks > 0) {
            horizontalTicks--;
            // Once a tower or wall stops a push, never catch up the lost distance on a later tick.
            if (body.position().subtract(next).horizontalDistanceSqr() > 1e-8) horizontalTicks = 0;
        }
        return true;
    }
}
