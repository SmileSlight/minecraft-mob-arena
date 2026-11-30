package dev.mobarena.fullmod.engine;

import net.minecraft.world.level.Level;

/**
 * Game-mode-agnostic dimensional rescaling for discrete Euler physics at 60Hz.
 *
 * <p>Verified against vanilla MC 1.21.11 {@code LivingEntity.travelInAir}:
 * <ul>
 *   <li>Gravity: {@code g_60 = g_20 / scale^2}</li>
 *   <li>Jump impulse: calibrated {@code 0.3566F} at 60Hz so discrete Euler apex matches vanilla 1.252 blocks</li>
 *   <li>Per-tick drag: {@code d_60 = d_20^(1/scale)} (both horizontal {@code friction * 0.91} and vertical {@code 0.98})</li>
 *   <li>Acceleration: {@code a_60 = a_20 * (1 - d_60) / (scale * (1 - d_20))} so steady-state walk/sprint/ice/air speeds match 20Hz to 100.00%</li>
 * </ul>
 * </p>
 */
public final class EnginePhysics {
    /**
     * Calibrated 60Hz jump impulse multiplier (scale = 3) producing exact 1.252-block
     * vanilla discrete Euler jump apex under {@code g/9} and {@code 0.98^(1/3)} vertical drag.
     */
    private static final float JUMP_MULT_60HZ = 0.3566F;

    private EnginePhysics() {}

    /** Rescales per-tick gravity ({@code g / scale^2}) when running at 60Hz. */
    public static double scaleGravity(Level level, double gravity20Hz) {
        if (!EngineClock.is60Hz(level)) return gravity20Hz;
        int s = EngineClock.scale(level);
        return gravity20Hz / (double) (s * s);
    }

    /** Rescales jump upward impulse so jump apex matches vanilla 1.25 blocks. */
    public static float scaleJumpPower(Level level, float jumpPower20Hz) {
        if (!EngineClock.is60Hz(level)) return jumpPower20Hz;
        int s = EngineClock.scale(level);
        if (s == 3) return jumpPower20Hz * JUMP_MULT_60HZ;
        // Generalized discrete-Euler compensation for arbitrary scale factors.
        return (float) (jumpPower20Hz / s * (1.0 + 0.0698 * (1.0 - 1.0 / s) / (2.0 / 3.0)));
    }

    /** Rescales per-tick exponential drag ({@code drag^(1/scale)}). */
    public static float scaleDrag(Level level, float drag20Hz) {
        if (!EngineClock.is60Hz(level) || drag20Hz <= 0.0F || drag20Hz >= 1.0F) return drag20Hz;
        int s = EngineClock.scale(level);
        return (float) Math.pow(drag20Hz, 1.0 / s);
    }

    /**
     * Crisp MOBA ground damping for responsive player juking/stopping (~55ms stop/reverse vs 210ms vanilla slide)
     * on normal non-ice ground while preserving 100.00% identical top movement speed via {@link #scaleAcceleration}.
     */
    private static final double CRISP_GROUND_DRAG_60HZ = 0.54;

    public static boolean useCrispGroundResponse(net.minecraft.world.entity.LivingEntity entity, float blockFriction) {
        return entity instanceof net.minecraft.world.entity.player.Player
                && EngineClock.is60Hz(entity.level())
                && entity.onGround()
                && entity.hurtTime <= 0
                && blockFriction <= 0.65F;
    }

    public static float scaleEntityHorizontalDrag(net.minecraft.world.entity.LivingEntity entity, float drag20Hz) {
        if (entity != null && drag20Hz > 0.0F && drag20Hz <= 0.60F
                && useCrispGroundResponse(entity, drag20Hz / 0.91F)) {
            return (float) CRISP_GROUND_DRAG_60HZ;
        }
        return scaleDrag(entity != null ? entity.level() : null, drag20Hz);
    }

    /**
     * Rescales horizontal movement acceleration from {@code getFrictionInfluencedSpeed(friction)}
     * so steady-state velocity {@code TPS * a / (1 - d)} matches 20Hz identically across all
     * surfaces (normal ground, ice, slime, and air).
     */
    public static float scaleAcceleration(Level level, float accel20Hz, float blockFriction) {
        return scaleEntityAcceleration(null, level, accel20Hz, blockFriction);
    }

    public static float scaleEntityAcceleration(net.minecraft.world.entity.LivingEntity entity, Level level,
                                                float accel20Hz, float blockFriction) {
        if (!EngineClock.is60Hz(level)) return accel20Hz;
        int s = EngineClock.scale(level);
        double d20 = Math.clamp(blockFriction * 0.91, 0.01, 0.999);
        double dScaled = (entity != null && useCrispGroundResponse(entity, blockFriction))
                ? CRISP_GROUND_DRAG_60HZ
                : Math.pow(d20, 1.0 / s);
        double factor = (1.0 - dScaled) / (s * (1.0 - d20));
        return (float) (accel20Hz * factor);
    }

    /** Rescales an exponential blend rate {@code r} per 20Hz tick into {@code 1 - (1 - r)^(1/scale)}. */
    public static double scaleBlendRate(Level level, double rate20Hz) {
        if (!EngineClock.is60Hz(level) || rate20Hz <= 0.0 || rate20Hz >= 1.0) return rate20Hz;
        int s = EngineClock.scale(level);
        return 1.0 - Math.pow(1.0 - rate20Hz, 1.0 / s);
    }
}
