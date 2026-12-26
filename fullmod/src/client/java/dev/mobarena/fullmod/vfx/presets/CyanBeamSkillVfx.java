package dev.mobarena.fullmod.vfx.presets;

import dev.mobarena.fullmod.vfx.core.VfxBlendMode;
import dev.mobarena.fullmod.vfx.core.VfxInstance;
import dev.mobarena.fullmod.vfx.core.VfxLayer;
import dev.mobarena.fullmod.vfx.math.ColorGradient;
import dev.mobarena.fullmod.vfx.math.Easing;
import dev.mobarena.fullmod.vfx.math.FloatCurve;
import dev.mobarena.fullmod.vfx.mesh.VfxMeshLibrary;
import dev.mobarena.fullmod.vfx.render.VfxTextures;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Pilot LoL-grade 4-layer stylized VFX skill preset ({@code 1.2s} total duration):
 * <ol>
 *   <li>Layer 1 ({@code 0.0s - 0.8s}): Ground Path Indicator — Dark Indigo underlay + scrolling Bright Cyan chevrons with dissolve</li>
 *   <li>Layer 2 ({@code 0.0s - 0.6s}): Center Orb (Warm White -> Cyan hue shift, EaseOutBack) + Expanding Dissolving Ring</li>
 *   <li>Layer 3 ({@code 0.15s - 0.9s}): Dual-Layer Energy Beam — HDR Warm White inner core + Perlin-scrolling Cyan->Blue outer aura</li>
 *   <li>Layer 4 ({@code 0.15s - 0.25s}): 2-3 frame Camera-Facing Impact Star Flash at beam origin</li>
 * </ol>
 */
public final class CyanBeamSkillVfx {
    private CyanBeamSkillVfx() {}

    public static VfxInstance create(Vec3 origin, float yawRad, float pitchRad) {
        return create(origin, yawRad, pitchRad, 8.0F, 0x38F2FF, 0x00B8FF, 0x1A45FF, 0x12204A);
    }

    /** Parameterized multi-layer stylized beam factory reusable across all beam/laser heroes. */
    public static VfxInstance create(Vec3 origin, float yawRad, float pitchRad, float length,
                                     int brightRgb, int midRgb, int deepRgb, int underlayRgb) {
        float beamLen = Math.max(2.0F, length);
        float halfLen = beamLen * 0.5F;

        // Layer 1A: Ground Path Dark Underlay (0.0s - 0.8s)
        VfxLayer groundUnderlay = VfxLayer.builder(VfxMeshLibrary.QUAD_XZ)
                .blend(VfxBlendMode.ALPHA_BLEND)
                .mainTexture(VfxTextures.RADIAL_GLOW)
                .timing(0.0F, 0.80F)
                .offset(0.0, 0.04, halfLen)
                .scale(1.4F, 1.0F, beamLen)
                .edgeFade(0.15F, 0.10F)
                .color(ColorGradient.of(false,
                        ColorGradient.stop(0.0F, underlayRgb, 0.0F),
                        ColorGradient.stop(0.12F, underlayRgb, 0.65F),
                        ColorGradient.stop(0.75F, underlayRgb, 0.60F),
                        ColorGradient.stop(1.0F, underlayRgb, 0.0F)))
                .dissolve(FloatCurve.of(
                        FloatCurve.key(0.0F, 0.0F),
                        FloatCurve.key(0.68F, 0.0F, Easing.EASE_IN_QUAD),
                        FloatCurve.key(1.0F, 1.0F)))
                .hdr(1.0F)
                .build();

        // Layer 1B: Ground Path Scrolling Chevrons (0.0s - 0.8s, dissolves out 0.55s -> 0.8s)
        VfxLayer groundChevrons = VfxLayer.builder(VfxMeshLibrary.QUAD_XZ)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.CHEVRON_ARROW)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, 0.80F)
                .offset(0.0, 0.055, halfLen)
                .scale(1.35F, 1.0F, beamLen)
                .uvTiling(1.0F, Math.max(2.0F, beamLen * 0.5F))
                .uvScroll(0.0F, -2.5F, 0.25F, -1.8F)
                .edgeFade(0.10F, 0.20F)
                .color(ColorGradient.of(true,
                        ColorGradient.stop(0.0F, brightRgb, 0.0F),
                        ColorGradient.stop(0.10F, brightRgb, 0.95F),
                        ColorGradient.stop(0.70F, midRgb, 0.85F),
                        ColorGradient.stop(1.0F, deepRgb, 0.0F)))
                .dissolve(FloatCurve.of(
                        FloatCurve.key(0.0F, 0.0F),
                        FloatCurve.key(0.6875F, 0.0F, Easing.EASE_IN_CUBIC),
                        FloatCurve.key(1.0F, 1.0F)))
                .hdr(1.5F)
                .build();

        // Layer 2A: Center Charge Orb (0.0s - 0.6s, Warm White -> Cyan Hue Shift, EaseOutBack)
        VfxLayer centerOrb = VfxLayer.builder(VfxMeshLibrary.SPHERE)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.RADIAL_GLOW)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, 0.60F)
                .offset(0.0, 0.95, 0.0)
                .uniformScale(FloatCurve.of(
                        FloatCurve.key(0.0F, 0.15F, Easing.EASE_OUT_BACK),
                        FloatCurve.key(0.30F, 1.15F, Easing.EASE_OUT_CUBIC),
                        FloatCurve.key(1.0F, 0.35F)))
                .uvScroll(0.6F, 0.35F, -0.8F, 0.6F)
                .color(ColorGradient.of(true,
                        ColorGradient.stop(0.0F, 0xFFFBE6, 0.95F),
                        ColorGradient.stop(0.45F, brightRgb, 0.90F),
                        ColorGradient.stop(1.0F, midRgb, 0.0F)))
                .dissolve(FloatCurve.of(
                        FloatCurve.key(0.0F, 0.0F),
                        FloatCurve.key(0.40F, 0.0F, Easing.EASE_IN_QUAD),
                        FloatCurve.key(1.0F, 1.0F)))
                .hdr(2.0F)
                .build();

        // Layer 2B: Expanding Ground Shockwave Ring (0.0s - 0.6s, scales 0.5 -> 3.5 EaseOutCubic, dissolve 0 -> 1)
        VfxLayer groundRing = VfxLayer.builder(VfxMeshLibrary.RING_XZ)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.SHOCK_RING)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, 0.60F)
                .offset(0.0, 0.05, 0.0)
                .scaleCurves(
                        FloatCurve.ramp(0.5F, 3.5F, Easing.EASE_OUT_CUBIC),
                        FloatCurve.constant(1.0F),
                        FloatCurve.ramp(0.5F, 3.5F, Easing.EASE_OUT_CUBIC))
                .uvTiling(3.0F, 1.0F)
                .uvScroll(0.5F, 0.0F, 0.8F, -0.6F)
                .color(ColorGradient.of(true,
                        ColorGradient.stop(0.0F, 0xFFFBE6, 0.95F),
                        ColorGradient.stop(0.40F, brightRgb, 0.85F),
                        ColorGradient.stop(1.0F, deepRgb, 0.0F)))
                .dissolve(FloatCurve.ramp(0.0F, 1.0F, Easing.EASE_IN_QUAD))
                .hdr(1.8F)
                .build();

        // Layer 3A: Dual-Layer Energy Beam — Inner Core (0.15s - 0.90s, radius 0.15 -> diameter 0.30, length 8.0)
        VfxLayer beamInner = VfxLayer.builder(VfxMeshLibrary.CYLINDER_OPEN)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.BEAM_STREAK)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.15F, 0.75F)
                .offset(0.0, 0.95, 0.0)
                .scaleCurves(
                        FloatCurve.of(
                                FloatCurve.key(0.0F, 0.06F, Easing.EASE_OUT_EXPO),
                                FloatCurve.key(0.12F, 0.32F, Easing.LINEAR),
                                FloatCurve.key(0.70F, 0.28F, Easing.EASE_IN_CUBIC),
                                FloatCurve.key(1.0F, 0.04F)),
                        FloatCurve.of(
                                FloatCurve.key(0.0F, 0.06F, Easing.EASE_OUT_EXPO),
                                FloatCurve.key(0.12F, 0.32F, Easing.LINEAR),
                                FloatCurve.key(0.70F, 0.28F, Easing.EASE_IN_CUBIC),
                                FloatCurve.key(1.0F, 0.04F)),
                        FloatCurve.of(
                                FloatCurve.key(0.0F, beamLen * 0.25F, Easing.EASE_OUT_EXPO),
                                FloatCurve.key(0.10F, beamLen, Easing.LINEAR),
                                FloatCurve.key(1.0F, beamLen)))
                .uvTiling(1.0F, Math.max(2.0F, beamLen * 0.5F))
                .uvScroll(0.0F, -4.5F, 0.3F, -3.0F)
                .edgeFade(0.0F, 0.08F)
                .color(ColorGradient.of(false,
                        ColorGradient.stop(0.0F, 0xFFFDE8, 1.0F),
                        ColorGradient.stop(0.70F, 0xFFFDE8, 0.95F),
                        ColorGradient.stop(1.0F, brightRgb, 0.0F)))
                .dissolve(FloatCurve.of(
                        FloatCurve.key(0.0F, 0.0F),
                        FloatCurve.key(0.65F, 0.0F, Easing.EASE_IN_QUAD),
                        FloatCurve.key(1.0F, 1.0F)))
                .hdr(2.0F)
                .build();

        // Layer 3B: Dual-Layer Energy Beam — Outer Swirling Aura (0.15s - 0.90s, radius 0.45 -> diameter 0.90, length 8.0)
        VfxLayer beamOuter = VfxLayer.builder(VfxMeshLibrary.CYLINDER_OPEN)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.NOISE_PERLIN)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.15F, 0.75F)
                .offset(0.0, 0.95, 0.0)
                .scaleCurves(
                        FloatCurve.of(
                                FloatCurve.key(0.0F, 0.25F, Easing.EASE_OUT_EXPO),
                                FloatCurve.key(0.15F, 0.90F, Easing.EASE_OUT_CUBIC),
                                FloatCurve.key(0.75F, 1.05F, Easing.EASE_IN_QUAD),
                                FloatCurve.key(1.0F, 0.35F)),
                        FloatCurve.of(
                                FloatCurve.key(0.0F, 0.25F, Easing.EASE_OUT_EXPO),
                                FloatCurve.key(0.15F, 0.90F, Easing.EASE_OUT_CUBIC),
                                FloatCurve.key(0.75F, 1.05F, Easing.EASE_IN_QUAD),
                                FloatCurve.key(1.0F, 0.35F)),
                        FloatCurve.of(
                                FloatCurve.key(0.0F, beamLen * 0.25F, Easing.EASE_OUT_EXPO),
                                FloatCurve.key(0.10F, beamLen, Easing.LINEAR),
                                FloatCurve.key(1.0F, beamLen)))
                .uvTiling(2.0F, Math.max(2.0F, beamLen * 0.5F))
                .uvScroll(0.8F, -3.5F, -0.5F, -4.2F)
                .edgeFade(0.0F, 0.15F)
                .color(ColorGradient.of(true,
                        ColorGradient.stop(0.0F, midRgb, 0.92F),
                        ColorGradient.stop(0.65F, deepRgb, 0.80F),
                        ColorGradient.stop(1.0F, deepRgb, 0.0F)))
                .dissolve(FloatCurve.of(
                        FloatCurve.key(0.0F, 0.05F),
                        FloatCurve.key(0.50F, 0.15F, Easing.EASE_IN_CUBIC),
                        FloatCurve.key(1.0F, 1.0F)))
                .hdr(1.65F)
                .build();

        // Layer 4: 2-3 Frame Impact Flash Billboard (0.15s - 0.25s, scales 0.2 -> 2.8 in 0.06s, HDR 2.5)
        VfxLayer impactFlash = VfxLayer.builder(VfxMeshLibrary.QUAD_XY)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.IMPACT_STAR)
                .timing(0.15F, 0.10F)
                .offset(0.0, 0.95, 0.10)
                .billboard(true)
                .uniformScale(FloatCurve.of(
                        FloatCurve.key(0.0F, 0.20F, Easing.EASE_OUT_EXPO),
                        FloatCurve.key(0.60F, 2.80F, Easing.EASE_IN_QUAD),
                        FloatCurve.key(1.0F, 0.50F)))
                .color(ColorGradient.of(false,
                        ColorGradient.stop(0.0F, 0xFFFDF0, 1.0F),
                        ColorGradient.stop(0.60F, brightRgb, 0.95F),
                        ColorGradient.stop(1.0F, midRgb, 0.0F)))
                .hdr(2.5F)
                .build();

        // Subtle dissipation glow lingering until 1.2s at impact muzzle
        VfxLayer dissipateRing = VfxLayer.builder(VfxMeshLibrary.RING_XZ)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.SHOCK_RING)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.75F, 0.45F)
                .offset(0.0, 0.06, 0.0)
                .scaleCurves(
                        FloatCurve.ramp(1.1F, 2.6F, Easing.EASE_OUT_QUAD),
                        FloatCurve.constant(1.0F),
                        FloatCurve.ramp(1.1F, 2.6F, Easing.EASE_OUT_QUAD))
                .color(ColorGradient.twoStop(midRgb, 0.55F, deepRgb, 0.0F, true))
                .dissolve(FloatCurve.ramp(0.25F, 1.0F, Easing.LINEAR))
                .hdr(1.3F)
                .build();

        return new VfxInstance("cyan_beam", origin, yawRad, pitchRad, List.of(
                groundUnderlay, groundChevrons, centerOrb, groundRing, beamInner, beamOuter, impactFlash, dissipateRing
        ));
    }

    /** Spawns a beam directly from an explicit muzzle origin (without extra +0.95 Y lift), for bone-locator triggers. */
    public static VfxInstance createFromLocator(Vec3 muzzlePos, Vec3 groundPos, float yawRad, float pitchRad) {
        Vec3 base = groundPos != null ? groundPos : muzzlePos.add(0, -0.95, 0);
        double dy = muzzlePos.y - base.y;
        VfxInstance baseInst = create(base, yawRad, 0.0F);
        // Re-anchor beam/orb/flash Y offset to exact locator height
        List<VfxLayer> adjusted = baseInst.layers().stream().map(l -> {
            if (l.localOffset().y > 0.5) {
                return VfxLayer.builder(l.mesh())
                        .blend(l.blendMode())
                        .mainTexture(l.mainTexture())
                        .noiseTexture(l.noiseTexture())
                        .timing(l.startDelay(), l.duration())
                        .offset(l.localOffset().x, dy, l.localOffset().z)
                        .rotationDeg(Math.toDegrees(pitchRad), l.localRotationDeg().y, l.localRotationDeg().z)
                        .billboard(l.billboard())
                        .scaleCurves(l.scaleX(), l.scaleY(), l.scaleZ())
                        .color(l.colorGradient())
                        .dissolve(l.dissolveCurve())
                        .dissolveSoftness(l.dissolveSoftness())
                        .uvTiling(l.uvTileU(), l.uvTileV())
                        .uvScroll(l.mainScrollU(), l.mainScrollV(), l.noiseScrollU(), l.noiseScrollV())
                        .edgeFade(l.edgeFadeU(), l.edgeFadeV())
                        .hdr(l.hdrMultiplier())
                        .build();
            }
            return l;
        }).toList();
        return new VfxInstance("cyan_beam_locator", base, yawRad, 0.0F, adjusted);
    }
}
