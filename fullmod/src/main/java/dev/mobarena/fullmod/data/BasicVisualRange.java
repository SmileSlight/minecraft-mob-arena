package dev.mobarena.fullmod.data;

import dev.mobarena.fullmod.Wire;

/** Release-only visual reach. Keep the low 14 cue bits for attack and status flags. */
public final class BasicVisualRange {
    /** A speed-field transition corrects one existing shot, never a new attack or pose. */
    public static final String RATE_CHANGE = "basic_rate:";
    private static final int SHIFT = 14;
    private static final int SCALE = 1000;
    private BasicVisualRange() {}

    /** The 17 positive high bits cover 131.071 blocks, well beyond the 64-block weapon cap plus body. */
    public static int encode(int flags, double blocks) {
        int units = Math.clamp(Math.round(blocks * SCALE), 0, Integer.MAX_VALUE >>> SHIFT);
        return (flags & ((1 << SHIFT) - 1)) | (units << SHIFT);
    }

    public static double blocks(Wire.Cue cue) {
        if (cue.skill() != -1 || (cue.phase() != Wire.CUE_CAST && cue.phase() != Wire.CUE_PROJECTILE)) return 0;
        return (cue.flags() >>> SHIFT) / (double) SCALE;
    }
}
