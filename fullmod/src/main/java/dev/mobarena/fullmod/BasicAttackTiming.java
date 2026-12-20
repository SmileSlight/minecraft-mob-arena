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
        if (profile.windupSource().equals("basic")) {
            return authored(period, Math.round(profile.windupMs() / 50f),
                    Math.round(profile.activeMs() / 50f) + Math.round(profile.animRecoveryMs() / 50f));
        }
        boolean heavy = empowered || profile.feedbackTier().equals("heavy");
        int baseWindup = heavy ? Math.clamp(profile.windupTicks(), 4, 5) : Math.clamp(profile.windupTicks(), 2, 3);
        int scaledWindup = Math.round(period * (ranged ? 0.26F : 0.32F));
        int maxWindup = ranged ? 8 : (heavy ? 11 : 10);
        int windup = Math.min(Math.max(1, period * 2 / 3), Math.clamp(Math.max(baseWindup, scaledWindup), baseWindup, maxWindup));
        // Stretch visible follow-through & recovery across 100% of the remaining attack interval (zero motionless idle gap).
        int visible = Math.max(2, period - windup);
        return new BasicAttackTiming(period, windup, period - windup, visible);
    }

    /** Engine-tick (60Hz-aware) timing factory driven by millisecond {@link FrameProfile} windows. */
    public static BasicAttackTiming ofEngine(int enginePeriodTicks, boolean ranged, JsonObject weapon, boolean empowered) {
        FrameProfile profile = FrameProfile.of(weapon);
        if (profile == null) return of(enginePeriodTicks, ranged);
        int cap = 1200 * Math.max(1, EngineClock.scale());
        int period = Math.clamp(enginePeriodTicks, 1, cap);
        if (profile.windupSource().equals("basic")) {
            return authored(period, profile.windupEngineTicks(), profile.totalAnimEngineTicks());
        }
        boolean heavy = empowered || profile.feedbackTier().equals("heavy");
        int minWindup = EngineClock.msToTicks(heavy ? 200 : (ranged ? 110 : 150));
        int maxWindup = EngineClock.msToTicks(ranged ? 400 : (heavy ? 560 : 500));
        int proportionalWindup = Math.round(period * (ranged ? 0.26F : 0.32F));
        int desiredWindup = Math.max(profile.windupEngineTicks(), proportionalWindup);
        int windup = Math.min(Math.max(1, period * 2 / 3), Math.clamp(desiredWindup, minWindup, maxWindup));
        // Stretch visible follow-through & recovery across the full remaining period so slow attacks never freeze idle.
        int visible = Math.max(2 * EngineClock.scale(), period - windup);
        return new BasicAttackTiming(period, windup, period - windup, visible);
    }

    /** Attack speed controls the next allowed swing. The clip itself may end earlier.
     * Extremely fast swings leave at least a third of the period for the strike and recovery. */
    private static BasicAttackTiming authored(int period, int contact, int followThrough) {
        int windup = Math.clamp(contact, 1, Math.max(1, period * 2 / 3));
        int remaining = period - windup;
        return new BasicAttackTiming(period, windup, remaining, Math.min(remaining, followThrough));
    }
}
