package dev.mobarena.fullmod;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.engine.EngineClock;

/** One accepted ordinary-attack cycle. Contact consumes this cycle rather than adding another cooldown. */
public record BasicAttackTiming(int periodTicks, int windupTicks, int recoveryTicks, int visualRecoveryTicks) {
    public BasicAttackTiming {
        int cap = 1200 * Math.max(1, EngineClock.scale());
        periodTicks = Math.clamp(periodTicks, 1, cap);
        windupTicks = Math.clamp(windupTicks, 1, periodTicks);
        recoveryTicks = periodTicks - windupTicks;
        visualRecoveryTicks = Math.max(2, visualRecoveryTicks);
    }

    public static BasicAttackTiming of(int periodTicks, boolean ranged) {
        int cap = 1200 * Math.max(1, EngineClock.scale());
        int period = Math.clamp(periodTicks, 1, cap);
        // Preserve the server's existing .45 melee / .66 ranged contact points; only zero-tick windups become one tick.
        int windup = ranged ? period * 33 / 50 : period * 9 / 20;
        return new BasicAttackTiming(period, Math.max(1, windup), period - Math.max(1, windup));
    }

    public BasicAttackTiming(int period, int windup, int recovery) {
        this(period, windup, recovery, recovery);
    }

    /** Legacy 20Hz-tick timing factory (used by client 20Hz-normalized animation timelines). */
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

    /** Engine-tick (60Hz-aware) timing factory driven by millisecond {@link FrameProfile} windows. */
    public static BasicAttackTiming ofEngine(int enginePeriodTicks, boolean ranged, JsonObject weapon, boolean empowered) {
        FrameProfile profile = FrameProfile.of(weapon);
        if (profile == null) return of(enginePeriodTicks, ranged);
        int cap = 1200 * Math.max(1, EngineClock.scale());
        int period = Math.clamp(enginePeriodTicks, 1, cap);
        boolean heavy = empowered || profile.feedbackTier().equals("heavy");
        int minWindup = EngineClock.msToTicks(heavy ? 200 : 100);
        int maxWindup = EngineClock.msToTicks(heavy ? 520 : 420);
        int windup = Math.min(Math.max(1, period * 2 / 3), Math.clamp(profile.windupEngineTicks(), minWindup, maxWindup));
        int contactAndRecoil = profile.activeEngineTicks() + profile.animRecoveryEngineTicks();
        if (empowered) contactAndRecoil = Math.max(EngineClock.msToTicks(250), contactAndRecoil);
        int visible = Math.min(period - windup, contactAndRecoil);
        return new BasicAttackTiming(period, windup, period - windup, Math.max(2 * EngineClock.scale(), visible));
    }
}
