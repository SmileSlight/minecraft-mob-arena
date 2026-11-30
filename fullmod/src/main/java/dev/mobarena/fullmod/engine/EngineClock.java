package dev.mobarena.fullmod.engine;

import net.minecraft.world.level.Level;

/**
 * Game-mode-agnostic 60Hz engine clock and time-unit conversion helpers.
 *
 * <p>Target TPS defaults to {@code 60} and can be overridden via {@code -Dmobarena.tps=20}
 * (clamped to {@code [20, 120]}) for clean A/B benchmarking. All future modes
 * (MobArena, For Honor, OW, FPS, DBD) share this single timebase.</p>
 */
public final class EngineClock {
    public static final int DEFAULT_TARGET_TPS = 60;
    public static final int LEGACY_TPS = 20;
    public static final double LEGACY_MS_PER_TICK = 1000.0 / LEGACY_TPS;
    public static final long LEGACY_NANOS_PER_TICK = 50_000_000L;
    private static final float HIGH_HZ_THRESHOLD = 55.0F;
    private static final int TARGET_TPS = resolveTargetTps();

    private EngineClock() {}

    private static int resolveTargetTps() {
        String raw = System.getProperty("mobarena.tps");
        if (raw == null || raw.isBlank()) return DEFAULT_TARGET_TPS;
        try {
            int parsed = Integer.parseInt(raw.trim());
            return Math.clamp(parsed, LEGACY_TPS, 120);
        } catch (NumberFormatException ignored) {
            return DEFAULT_TARGET_TPS;
        }
    }

    /** Configured target server tick rate (default 60). */
    public static int targetTps() {
        return TARGET_TPS;
    }

    /** Configured target server tick rate as float (default 60.0F). */
    public static float targetTickRate() {
        return (float) TARGET_TPS;
    }

    /** Active tick rate for the given level, falling back to {@link #targetTickRate()}. */
    public static float tickRate(Level level) {
        if (level == null) return targetTickRate();
        float rate = level.tickRateManager().tickrate();
        return Float.isFinite(rate) && rate >= 1.0F ? rate : targetTickRate();
    }

    /** Milliseconds per engine tick at the configured target TPS (16.6667ms at 60Hz). */
    public static double msPerTick() {
        return 1000.0 / TARGET_TPS;
    }

    /** Milliseconds per engine tick for the given level. */
    public static double msPerTick(Level level) {
        return level == null ? msPerTick() : 1000.0 / tickRate(level);
    }

    /** Nanoseconds per engine tick at the configured target TPS (16_666_667ns at 60Hz). */
    public static long nanosPerTick() {
        return Math.round(1_000_000_000.0 / TARGET_TPS);
    }

    /** Nanoseconds per engine tick for the given level. */
    public static long nanosPerTick(Level level) {
        return level == null ? nanosPerTick() : Math.round(1_000_000_000.0 / tickRate(level));
    }

    /** Integer tick-rate multiplier relative to vanilla 20Hz ({@code 3} at 60Hz, {@code 1} at 20Hz). */
    public static int scale() {
        return TARGET_TPS >= HIGH_HZ_THRESHOLD ? Math.max(1, Math.round(TARGET_TPS / (float) LEGACY_TPS)) : 1;
    }

    /** Integer tick-rate multiplier relative to vanilla 20Hz for a live level. */
    public static int scale(Level level) {
        if (level == null) return scale();
        float rate = level.tickRateManager().tickrate();
        return rate >= HIGH_HZ_THRESHOLD ? Math.max(1, Math.round(rate / (float) LEGACY_TPS)) : 1;
    }

    /** True when the configured target clock runs at 60Hz (or higher). */
    public static boolean is60Hz() {
        return TARGET_TPS >= HIGH_HZ_THRESHOLD;
    }

    /** True when the given level's tick-rate manager runs at 60Hz (tickrate >= 55). */
    public static boolean is60Hz(Level level) {
        return level != null && level.tickRateManager().tickrate() >= HIGH_HZ_THRESHOLD;
    }

    /**
     * True on ticks where 20Hz world-maintenance tasks (daylight, weather, spawners, random ticks)
     * should execute. Always true at 20Hz; true every 3rd tick at 60Hz.
     */
    public static boolean isWorldShellTick(long gameTime) {
        int s = scale();
        return s <= 1 || Math.floorMod(gameTime, s) == 0L;
    }

    /** Level-aware overload of {@link #isWorldShellTick(long)}. */
    public static boolean isWorldShellTick(Level level) {
        if (!is60Hz(level)) return true;
        int s = scale(level);
        return s <= 1 || Math.floorMod(level.getGameTime(), s) == 0L;
    }

    /** Converts milliseconds to engine ticks at the active target TPS (0 if ms <= 0). */
    public static int msToTicks(double ms) {
        if (!Double.isFinite(ms) || ms <= 0.0) return 0;
        return Math.max(1, (int) Math.round(ms / msPerTick()));
    }

    /** Level-aware millisecond-to-tick conversion. */
    public static int msToTicks(double ms, Level level) {
        if (!Double.isFinite(ms) || ms <= 0.0) return 0;
        return Math.max(1, (int) Math.round(ms / msPerTick(level)));
    }

    /** Converts real seconds to engine ticks (ceiling, 0 if seconds <= 0). */
    public static int secondsToTicks(double seconds) {
        if (!Double.isFinite(seconds) || seconds <= 0.0) return 0;
        return Math.max(1, (int) Math.ceil(seconds * TARGET_TPS));
    }

    /** Level-aware seconds-to-engine-ticks conversion. */
    public static int secondsToTicks(double seconds, Level level) {
        if (!Double.isFinite(seconds) || seconds <= 0.0) return 0;
        return Math.max(1, (int) Math.ceil(seconds * tickRate(level)));
    }

    /** Converts legacy 20Hz ticks into engine ticks ({@code legacy * scale()}). */
    public static int legacyTicksToEngine(int legacy20HzTicks) {
        if (legacy20HzTicks <= 0) return 0;
        return (int) Math.min(Integer.MAX_VALUE, (long) legacy20HzTicks * scale());
    }

    /** Long overload for legacy 20Hz ticks to engine ticks. */
    public static long legacyTicksToEngine(long legacy20HzTicks) {
        if (legacy20HzTicks <= 0L) return 0L;
        return legacy20HzTicks * scale();
    }

    /** Level-aware legacy 20Hz ticks to engine ticks conversion. */
    public static int legacyTicksToEngine(int legacy20HzTicks, Level level) {
        if (legacy20HzTicks <= 0) return 0;
        return (int) Math.min(Integer.MAX_VALUE, (long) legacy20HzTicks * scale(level));
    }

    /** Converts engine ticks into legacy 20Hz-equivalent continuous ticks. */
    public static double engineTicksToLegacy(double engineTicks) {
        return engineTicks / scale();
    }

    /** Level-aware conversion from engine ticks into legacy 20Hz-equivalent continuous ticks. */
    public static double engineTicksToLegacy(double engineTicks, Level level) {
        return engineTicks / scale(level);
    }

    /** Scales a per-20Hz-tick velocity, displacement, or regen rate into a per-engine-tick step. */
    public static double perLegacyTickToEngine(double amountPer20HzTick) {
        return amountPer20HzTick / scale();
    }

    /** Level-aware overload of {@link #perLegacyTickToEngine(double)}. */
    public static double perLegacyTickToEngine(double amountPer20HzTick, Level level) {
        return amountPer20HzTick / scale(level);
    }

    /** Converts engine ticks to milliseconds. */
    public static double ticksToMs(double engineTicks) {
        return engineTicks * msPerTick();
    }

    /** Level-aware conversion from engine ticks to milliseconds. */
    public static double ticksToMs(double engineTicks, Level level) {
        return engineTicks * msPerTick(level);
    }

    /** Converts engine ticks to real seconds. */
    public static double ticksToSeconds(double engineTicks) {
        return engineTicks / TARGET_TPS;
    }

    /** Level-aware conversion from engine ticks to real seconds. */
    public static double ticksToSeconds(double engineTicks, Level level) {
        return engineTicks / tickRate(level);
    }
}
