package dev.mobarena.fullmod;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.FrameProfile;

/** One accepted ordinary-attack cycle. Contact consumes this cycle rather than adding another cooldown. */
public record BasicAttackTiming(int periodTicks, int windupTicks, int recoveryTicks, int visualRecoveryTicks) {
    public BasicAttackTiming {
        periodTicks = Math.clamp(periodTicks, 1, 1200);
        windupTicks = Math.clamp(windupTicks, 1, periodTicks);
        recoveryTicks = periodTicks - windupTicks;
        visualRecoveryTicks = Math.max(2, visualRecoveryTicks);
    }

    public static BasicAttackTiming of(int periodTicks, boolean ranged) {
        int period = Math.clamp(periodTicks, 1, 1200);
        // Preserve the server's existing .45 melee / .66 ranged contact points; only zero-tick windups become one tick.
        int windup = ranged ? period * 33 / 50 : period * 9 / 20;
        return new BasicAttackTiming(period, Math.max(1, windup), period - Math.max(1, windup));
    }

    public BasicAttackTiming(int period, int windup, int recovery) {
        this(period, windup, recovery, recovery);
    }

    public static BasicAttackTiming of(int periodTicks, boolean ranged, JsonObject weapon, boolean empowered) {
        FrameProfile profile = FrameProfile.of(weapon);
        if (profile == null) return of(periodTicks, ranged);
        int period = Math.clamp(periodTicks, 1, 1200);
        boolean heavy = empowered || profile.feedbackTier().equals("heavy");
        int windup = Math.min(period, heavy ? Math.clamp(profile.windupTicks(), 4, 5)
                : Math.clamp(profile.windupTicks(), 2, 3));
        // Attack speed still owns the entire attack interval. Only the visible recoil settles early on slow attacks.
        int contactAndRecoil = profile.activeTicks() + profile.recoveryTicks();
        if (empowered) contactAndRecoil = Math.max(5, contactAndRecoil);
        int visible = Math.min(period - windup, contactAndRecoil + profile.cancelableTicks());
        return new BasicAttackTiming(period, windup, period - windup, visible);
    }
}
