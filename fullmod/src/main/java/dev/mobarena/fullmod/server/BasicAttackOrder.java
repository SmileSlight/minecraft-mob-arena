package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.engine.EngineClock;

/** One clicked unit, never an instruction to search for a nearby replacement. */
final class BasicAttackOrder<T> {
    enum Step { READY, WAIT, CANCEL }
    private T selected;
    private long settleUntil;
    private double originX, originZ;

    T target() { return selected; }

    /** A melee contact may finish against the same moving victim. Fresh orders get no extra reach. */
    double reachAllowance(T windingTarget, boolean melee) {
        return selected != null && selected == windingTarget && melee ? .75 : 0;
    }

    void select(T target, long now, boolean stepping) {
        selected = target;
        // A click and the vanilla key-up packet can cross a tick boundary. No draw or damage
        // is allowed in this window; a held movement key drops the order when it expires.
        settleUntil = target != null && stepping ? now + EngineClock.msToTicks(100) : 0;
    }

    void clear() { selected = null; settleUntil = 0; }

    void plant(double x, double z) {
        settleUntil = 0;
        originX = x;
        originZ = z;
    }

    Step step(long now, boolean winding, boolean walking, boolean travelling, double x, double z) {
        if (travelling) return Step.WAIT;
        if (walking && !winding && now < settleUntil) return Step.WAIT;
        settleUntil = 0;
        // Test total drift from the accepted windup, not per-tick velocity. Small overlapping
        // unit nudges are harmless, but even a slow walk cannot accumulate through contact.
        double dx = x - originX, dz = z - originZ;
        if (walking || winding && dx * dx + dz * dz > .125 * .125) {
            clear();
            return Step.CANCEL;
        }
        return Step.READY;
    }
}
