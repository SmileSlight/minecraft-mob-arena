package dev.mobarena.fullmod.vfx.core;

/** Three 0xRRGGBB tones sampled by mask intensity. A threshold of 1 disables highlights. */
public record VfxRamp(int shadow, int body, int highlight, float threshold) {
    public VfxRamp {
        if (!Float.isFinite(threshold)) throw new IllegalArgumentException("Non-finite ramp threshold");
        threshold = Math.clamp(threshold, 0.91F, 1.0F);
    }
}
