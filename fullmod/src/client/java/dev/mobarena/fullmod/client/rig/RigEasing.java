package dev.mobarena.fullmod.client.rig;

import java.util.Locale;

/**
 * Non-linear easing curves for keyframe skeletal interpolation.
 *
 * <p>Covers slow windup anticipation ({@link #EASE_IN}), explosive strike snap ({@link #SNAP_OUT}),
 * follow-through inertia ({@link #OVERSHOOT}), and smooth settle ({@link #EASE_OUT}, {@link #EASE_IN_OUT}).</p>
 */
public enum RigEasing {
    LINEAR,
    EASE_IN,
    EASE_OUT,
    EASE_IN_OUT,
    /** Explosive release snap: accelerates almost instantaneously out of the windup pose. */
    SNAP_OUT,
    /** Follow-through inertia: overshoots the target pose slightly before settling back. */
    OVERSHOOT,
    STEP;

    private static final float OVERSHOOT_C1 = 1.70158F;
    private static final float OVERSHOOT_C3 = OVERSHOOT_C1 + 1.0F;

    /** Evaluates this curve for normalized time {@code t} clamped to {@code [0, 1]}. */
    public float evaluate(float rawT) {
        float t = Math.clamp(rawT, 0.0F, 1.0F);
        return switch (this) {
            case LINEAR -> t;
            case EASE_IN -> t * t * t;
            case EASE_OUT -> {
                float inv = 1.0F - t;
                yield 1.0F - inv * inv * inv;
            }
            case EASE_IN_OUT -> t < 0.5F
                    ? 4.0F * t * t * t
                    : 1.0F - (float) Math.pow(-2.0F * t + 2.0F, 3.0) * 0.5F;
            case SNAP_OUT -> {
                float inv = 1.0F - t;
                float inv2 = inv * inv;
                yield 1.0F - inv2 * inv2 * inv;
            }
            case OVERSHOOT -> {
                float p = t - 1.0F;
                yield 1.0F + OVERSHOOT_C3 * p * p * p + OVERSHOOT_C1 * p * p;
            }
            case STEP -> t >= 1.0F ? 1.0F : 0.0F;
        };
    }

    /** Parses an easing identifier (case-insensitive, supports Blockbench names like "catmullrom" / "easeInOut"). */
    public static RigEasing parse(String raw) {
        if (raw == null || raw.isBlank()) return EASE_IN_OUT;
        String norm = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_');
        return switch (norm) {
            case "LINEAR" -> LINEAR;
            case "EASE_IN", "EASEIN", "IN" -> EASE_IN;
            case "EASE_OUT", "EASEOUT", "OUT" -> EASE_OUT;
            case "EASE_IN_OUT", "EASEINOUT", "SMOOTH", "SMOOTHSTEP", "CATMULLROM" -> EASE_IN_OUT;
            case "SNAP_OUT", "SNAPOUT", "SNAP", "EXP_OUT" -> SNAP_OUT;
            case "OVERSHOOT", "BACK_OUT", "BACKOUT" -> OVERSHOOT;
            case "STEP", "HOLD" -> STEP;
            default -> EASE_IN_OUT;
        };
    }
}
