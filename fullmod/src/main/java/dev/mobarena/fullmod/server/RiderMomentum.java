package dev.mobarena.fullmod.server;

/** One rider's momentum. A continuous loss of control is a single penalty, even at 60 TPS. */
final class RiderMomentum {
    static final int ENERGY_REFUND = 15;
    static final int ARMOR_BREAK_TICKS = 60;
    private double points;
    private boolean controlled;
    private boolean strikeReady;

    void reset() {
        points = 0;
        strikeReady = controlled = false;
    }

    void control(boolean active) {
        if (active && !controlled) {
            points *= .5;
            strikeReady = false;
        }
        controlled = active;
    }

    void run(double seconds) {
        if (!controlled && seconds > 0 && points < 60) points = Math.min(60, points + 10 * seconds);
    }

    /** Called once per distinct victim of a confirmed hit, before granting that hit's momentum. */
    boolean hit(String id) {
        if (controlled) return false;
        int gain = switch (id) {
            case "edge", "scabbard" -> 25;
            case "sidestep" -> 30;
            case "sentence", "attack" -> 0;
            default -> -1;
        };
        if (gain < 0) return false;
        boolean consume = strikeReady;
        boolean wasFull = points >= 100;
        points += gain;
        // At 60 TPS, five full seconds of travel can accumulate to 49.99999999999983.
        if (points >= 100 - 1e-9) points = 100;
        strikeReady = !wasFull && points >= 100;
        return consume;
    }

    double fraction() { return points / 100; }
    double attackMultiplier() { return 1 + .35 * fraction(); }
    double chargeMultiplier() { return 1 + .4 * fraction(); }
}
