package dev.mobarena.fullmod;

/** One accepted ordinary-attack cycle. Contact consumes this cycle rather than adding another cooldown. */
public record BasicAttackTiming(int periodTicks, int windupTicks, int recoveryTicks) {
    public BasicAttackTiming {
        periodTicks = Math.clamp(periodTicks, 1, 1200);
        windupTicks = Math.clamp(windupTicks, 1, periodTicks);
        recoveryTicks = periodTicks - windupTicks;
    }

    public static BasicAttackTiming of(int periodTicks, boolean ranged) {
        int period = Math.clamp(periodTicks, 1, 1200);
        // Preserve the server's existing .45 melee / .66 ranged contact points; only zero-tick windups become one tick.
        int windup = ranged ? period * 33 / 50 : period * 9 / 20;
        return new BasicAttackTiming(period, Math.max(1, windup), period - Math.max(1, windup));
    }

    /** A fast attack may have zero server recovery ticks; its cosmetic recoil may briefly overlap the next cycle. */
    public int visualRecoveryTicks() { return Math.max(2, recoveryTicks); }
}
