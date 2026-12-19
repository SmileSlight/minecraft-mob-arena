package dev.mobarena.fullmod.client;

/** The one entity the player clicked. Only the server schedules the next attack. */
final class BasicTargetOrder {
    private int target = -1;

    int target() { return target; }
    boolean active() { return target >= 0; }

    void select(int entity, boolean inRange) { target = inRange ? entity : -1; }

    /** True only on the edge, so holding a movement key sends one cancellation. */
    boolean clear() {
        boolean hadTarget = active();
        target = -1;
        return hadTarget;
    }

    boolean cancelForSkill(boolean overhead) { return !overhead && clear(); }

    static boolean walking(boolean forward, boolean back, boolean left, boolean right, boolean jump) {
        return forward != back || left != right || jump;
    }

    /** A strike already winding up can finish if the victim takes one small step. */
    static double allowance(boolean overhead, boolean melee, boolean windingUp) {
        return !overhead ? .90 : melee && windingUp ? .75 : 0;
    }
}
