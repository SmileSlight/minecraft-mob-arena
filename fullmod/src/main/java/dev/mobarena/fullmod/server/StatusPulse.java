package dev.mobarena.fullmod.server;

/** Periodic effects are active on [born, until). Consume each full interval on its last live tick. */
final class StatusPulse {
    private final int interval;
    private long next;

    StatusPulse(long born, int interval) {
        this(born, interval, false);
    }

    StatusPulse(long born, int interval, boolean immediate) {
        this.interval = Math.max(1, interval);
        next = immediate ? born : born + this.interval - 1;
    }

    boolean claim(long now, long until) {
        if (now < next || now >= until) return false;
        // Advance before applying effects. Refreshes inside damage callbacks cannot pay twice,
        // and suppressed effects never accumulate a burst of missed pulses.
        next = now + interval;
        return true;
    }
}
