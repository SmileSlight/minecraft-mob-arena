package dev.mobarena.fullmod.server;

/** Combat deadlines use the world's tick domain minus this room's stopped intervals. */
final class MatchPauseClock {
    private long stoppedTicks, stoppedAt;
    private boolean paused;

    boolean paused() { return paused; }

    long localTime(long raw) { return (paused ? stoppedAt : raw) - stoppedTicks; }

    long offset(long raw) { return raw - localTime(raw); }

    void setPaused(boolean next, long raw) {
        if (paused == next) return;
        if (next) stoppedAt = raw;
        else stoppedTicks += Math.max(0, raw - stoppedAt);
        paused = next;
    }
}
