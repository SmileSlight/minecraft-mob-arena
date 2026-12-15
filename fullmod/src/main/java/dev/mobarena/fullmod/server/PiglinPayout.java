package dev.mobarena.fullmod.server;

/** One locked volley. The common cast commit pays round one and snapshots the opening balance. */
final class PiglinPayout {
    private static final int MAX_ROUNDS = 5;
    private final double price;
    private final int rounds;
    private int fired;

    PiglinPayout(double opening, double price, boolean free) {
        this.price = price;
        this.rounds = free ? MAX_ROUNDS : price > 0 ? Math.clamp((int)(opening / price), 0, MAX_ROUNDS) : 0;
    }

    boolean finished() { return fired >= rounds; }

    /** Returns the additional debit for this shot. A negative result ends the volley without firing. */
    double release(double balance, boolean free) {
        if (finished()) return -1;
        double debit = fired == 0 || free ? 0 : price;
        if (balance < debit) return -1;
        fired++;
        return debit;
    }
}
