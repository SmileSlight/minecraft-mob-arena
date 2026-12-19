package dev.mobarena.fullmod.match;

/** All values are in the match's 20 Hz clock, independent of world tick rate. */
public final class RecallTiming {
    public static final int CHANNEL = 8 * 20;
    public static final int ARRIVAL = 14;

    private RecallTiming() {}

    /** Interpolate at most one broadcast interval. Only the server can confirm arrival. */
    public static double remaining(int ticks, double age) {
        return Math.clamp(ticks - Math.clamp(age, 0, 4), .1, CHANNEL);
    }
}
