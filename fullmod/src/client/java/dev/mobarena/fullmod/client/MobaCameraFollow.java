package dev.mobarena.fullmod.client;

import net.minecraft.world.phys.Vec3;

/** Presentation-only pivot. Never move or turn the player to smooth a camera correction. */
final class MobaCameraFollow {
    // A five-block blink closes 95% of the gap in 170 ms at any normal render rate.
    private static final double RATE = 28;
    private Vec3 previousEye, center;
    private Vec3 velocity = Vec3.ZERO;
    private long lastFrame;
    private boolean free;

    void clear() {
        previousEye = center = null;
        velocity = Vec3.ZERO;
        free = false;
    }

    Vec3 hold(Vec3 at) {
        velocity = Vec3.ZERO;
        return center = at;
    }

    /** A vault can clear a tall decorative wall, but the target plane stays on the lane. */
    static Vec3 lanePivot(Vec3 eye, int groundY) {
        return new Vec3(eye.x, groundY + 1.5, eye.z);
    }

    Vec3 sample(Vec3 eye, boolean unlocked, boolean displacing, long now) {
        Vec3 previous = previousEye;
        boolean wasFree = free;
        double seconds = (now - lastFrame) * 1e-9;
        lastFrame = now;
        previousEye = eye;
        free = unlocked;
        if (previous == null) return hold(eye);
        // An unlocked camera stays at a world point, even before the first edge pan.
        if (unlocked) return hold(center);
        // A fresh lock, room change, respawn or loading hitch must not fly across the map.
        if (wasFree || seconds < 0 || seconds > .25 || previous.distanceToSqr(eye) > 20 * 20)
            return hold(eye);
        Vec3 step = eye.subtract(previous);
        // Preserve ordinary WASD camera response, including walking immediately after a blink.
        double stride = Math.max(.18, seconds * 12);
        if (!displacing && step.lengthSqr() <= stride * stride) center = center.add(step);
        Vec3 delta = eye.subtract(center);
        double gap = delta.lengthSqr();
        if (gap < .0001) return hold(eye);
        if (seconds == 0) return center;

        // Exact critically damped step. Keep only velocity toward the new target so that
        // a second blink or a server rejection cannot pull the lens past the landing.
        double dt = Math.min(.05, seconds);
        double speed = Math.clamp(velocity.dot(delta) / gap, 0, RATE);
        double decay = Math.exp(-RATE * dt);
        double t = (RATE - speed) * dt;
        double remaining = (1 + t) * decay;
        if (gap * remaining * remaining < .0001) return hold(eye);
        velocity = delta.scale((speed + RATE * t) * decay);
        return center = eye.subtract(delta.scale(remaining));
    }
}
