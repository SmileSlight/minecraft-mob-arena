package dev.mobarena.fullmod.vfx.presets;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.rig.RigSocketRegistry;
import dev.mobarena.fullmod.vfx.core.VfxBlendMode;
import dev.mobarena.fullmod.vfx.core.VfxInstance;
import dev.mobarena.fullmod.vfx.core.VfxLayer;
import dev.mobarena.fullmod.vfx.core.VfxManager;
import dev.mobarena.fullmod.vfx.math.ColorGradient;
import dev.mobarena.fullmod.vfx.math.Easing;
import dev.mobarena.fullmod.vfx.math.FloatCurve;
import dev.mobarena.fullmod.vfx.mesh.VfxMeshLibrary;
import dev.mobarena.fullmod.vfx.render.VfxTextures;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Unified "Charred Bone & Molten Lava (焦骨熔岩风)" stylized 3D VFX suite for Wither Skeleton.
 *
 * <p>Round 2 combat-feel & volume polish:
 * <ul>
 *   <li>Skill 1 (残月炭斩): Full 360° high-speed crescent sweep aligned 1:1 to 3.4m outer radius + 0.35s ground ring scratch decal</li>
 *   <li>Skill 2 (卸刃回斩): 1.5x larger clear curved Parry Arc with breathing orange-gold rim; high-speed flowing conical sword-qi
 *       wrapped in twin counter-twisted wind ribbons + bright leading tip star</li>
 *   <li>Skill 3 (烬锋突刺): Thick inward-gradient molten->charred shockwave ring aligned to 2.25m outer radius</li>
 *   <li>Basic Attack Hit: Crisp 0.12s (2-3 frame) diagonal molten orange-red X-cross spark</li>
 * </ul></p>
 */
public final class WitherSkeletonVfx {
    public static final int CHARCOAL = 0x1A0E0E;
    public static final int CHARRED_RED = 0x5C1108;
    public static final int MOLTEN_RED = 0xFF4500;
    public static final int MOLTEN_ORANGE = 0xFF7B00;
    public static final int WARM_GOLD_WHITE = 0xFFF3CC;

    private static final int MAX_DEDUP = 128;
    private static final Map<String, Long> SEEN = new LinkedHashMap<>();
    private static final Map<Integer, VfxInstance> ACTIVE_PARRY = new LinkedHashMap<>();
    private static final Map<Integer, VfxInstance> ACTIVE_DASH = new LinkedHashMap<>();

    private WitherSkeletonVfx() {}

    public static void clear() {
        SEEN.clear();
        ACTIVE_PARRY.clear();
        ACTIVE_DASH.clear();
    }

    public static void endActor(int actorId) {
        endParryArc(actorId);
        VfxInstance dash = ACTIVE_DASH.remove(actorId);
        if (dash != null) dash.cancel();
    }

    private static boolean claimOnce(String key, long windowMs) {
        long now = System.currentTimeMillis();
        Long prev = SEEN.get(key);
        if (prev != null && now - prev < windowMs) return false;
        if (SEEN.size() >= MAX_DEDUP) {
            SEEN.remove(SEEN.keySet().iterator().next());
        }
        SEEN.put(key, now);
        return true;
    }

    /** Dedicated cue dispatcher for Wither Skeleton (completely replaces generic HeroVfxBridge fallbacks). */
    public static void onCue(Wire.Cue cue, String skillId, JsonObject skill) {
        if (cue == null) return;
        int actorId = cue.actor();
        if (cue.phase() == Wire.CUE_CANCEL) {
            if (cue.serial() == 0) {
                endActor(actorId);
                VfxManager.getInstance().cancelByOwner(actorId);
            }
            return;
        }
        Vec3 cuePos = new Vec3(cue.x(), cue.y(), cue.z());
        Vec3 dir = new Vec3(cue.dx(), cue.dy(), cue.dz());
        float yawRad = VfxInstance.yawFromDirection(dir);

        // Basic attack & skill contact sparks (2-3 crisp frames, diagonal molten orange-red X-cross, zero white puff)
        if (cue.phase() == Wire.CUE_IMPACT) {
            boolean critical = (cue.flags() & Wire.CUE_CRITICAL) != 0;
            if (cue.skill() < 0) {
                spawnBasicSlashSpark(actorId, cuePos, cue.serial(), critical);
            } else if ("sidestep".equals(skillId) || "parry_counter".equals(skillId)) {
                spawnRiposteCrossSpark("cue:" + actorId + ":" + cue.serial() + ":" + Math.round(cuePos.x * 4) + ":" + Math.round(cuePos.z * 4),
                        actorId, cuePos);
            } else {
                spawnBasicSlashSpark(actorId, cuePos, cue.serial(), true);
            }
            return;
        }

        if (skillId == null || skillId.isEmpty() || cue.skill() < 0) return;

        switch (skillId) {
            case "sidestep" -> {
                if (cue.phase() == Wire.CUE_CAST || cue.phase() == Wire.CUE_WINDUP) {
                    startParryArc(actorId, cuePos, yawRad, 0.85F);
                }
            }
            case "scabbard" -> {
                if (cue.phase() == Wire.CUE_CAST || cue.phase() == Wire.CUE_WINDUP) {
                    JsonObject travel = ClientRoster.object(skill, "travel");
                    float dashSec = Math.clamp((float) ClientRoster.number(travel, "ticks", 8) / 20.0F, 0.25F, 0.55F);
                    startDashWindCone(actorId, cue.serial(), cuePos, yawRad, dashSec);
                }
            }
            default -> {}
        }
    }

    /**
     * Skill 1 (残月炭斩): Full 360° high-speed crescent slash strictly aligned to 3.4m outer radius (0.20s sweep)
     * + faint dark-red / charcoal ground ring scratch decal dissolving cleanly in 0.35s.
     */
    public static void spawnCleaveCrescent(int actorId, int serial, Vec3 groundPos, float yawRad, float radius) {
        if (!claimOnce("cleave:" + actorId + ":" + serial, 260L)) return;
        float r = Math.clamp(radius, 1.8F, 4.5F);
        float slashDur = 0.20F;
        float scratchDur = 0.35F;

        // Layer 1 (ALPHA_BLEND): Full 360° charcoal-black -> charred-red inner smoke transition (0.20s)
        // NOTE: mainScroll=(0,0) keeps crescent tip/tail locked cleanly to mesh UVs; only noise scrolls!
        VfxLayer charcoalSmoke = VfxLayer.builder(VfxMeshLibrary.SLASH_CRESCENT_360)
                .blend(VfxBlendMode.ALPHA_BLEND)
                .mainTexture(VfxTextures.MOLTEN_CRESCENT)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, slashDur)
                .offset(0.0, 0.88, 0.0)
                .scaleCurves(
                        FloatCurve.ramp(r * 0.94F, r, Easing.EASE_OUT_EXPO),
                        FloatCurve.constant(1.0F),
                        FloatCurve.ramp(r * 0.94F, r, Easing.EASE_OUT_EXPO))
                .uvScroll(0.0F, 0.0F, -2.4F, 0.55F)
                .edgeFade(0.03F, 0.04F)
                .color(ColorGradient.of(false,
                        ColorGradient.stop(0.0F, CHARCOAL, 0.90F),
                        ColorGradient.stop(0.55F, CHARRED_RED, 0.76F),
                        ColorGradient.stop(1.0F, CHARCOAL, 0.0F)))
                .dissolve(FloatCurve.of(
                        FloatCurve.key(0.0F, 0.02F),
                        FloatCurve.key(0.45F, 0.20F, Easing.EASE_IN_QUAD),
                        FloatCurve.key(1.0F, 1.0F)))
                .dissolveSoftness(0.14F)
                .erodeRimGlow(0.0F)
                .spinDegPerSec(-1800.0F)
                .hdr(1.0F)
                .build();

        // Layer 2 (ADDITIVE): High-saturation molten orange-red main crescent sweeping full 360° at exact radius r
        VfxLayer moltenBody = VfxLayer.builder(VfxMeshLibrary.SLASH_CRESCENT_360)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.MOLTEN_CRESCENT)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, slashDur * 0.96F)
                .offset(0.0, 0.92, 0.0)
                .scaleCurves(
                        FloatCurve.ramp(r * 0.94F, r, Easing.EASE_OUT_EXPO),
                        FloatCurve.constant(1.0F),
                        FloatCurve.ramp(r * 0.94F, r, Easing.EASE_OUT_EXPO))
                .uvScroll(0.0F, 0.0F, -3.0F, 0.45F)
                .edgeFade(0.03F, 0.04F)
                .color(ColorGradient.of(false,
                        ColorGradient.stop(0.0F, MOLTEN_ORANGE, 0.96F),
                        ColorGradient.stop(0.50F, MOLTEN_RED, 0.88F),
                        ColorGradient.stop(1.0F, CHARRED_RED, 0.0F)))
                .dissolve(FloatCurve.of(
                        FloatCurve.key(0.0F, 0.0F),
                        FloatCurve.key(0.40F, 0.16F, Easing.EASE_IN_CUBIC),
                        FloatCurve.key(1.0F, 1.0F)))
                .dissolveSoftness(0.12F)
                .erodeRimGlow(0.20F)
                .spinDegPerSec(-1840.0F)
                .hdr(1.30F)
                .build();

        // Layer 3 (ADDITIVE): Ultra-thin (<9% area) outer razor edge in warm gold-white #FFF3CC at exact 3.4m outer edge
        VfxLayer razorRim = VfxLayer.builder(VfxMeshLibrary.SLASH_CRESCENT_RIM)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.SLASH_ARC)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, slashDur * 0.85F)
                .offset(0.0, 0.94, 0.0)
                .scaleCurves(
                        FloatCurve.ramp(r * 0.96F, r, Easing.EASE_OUT_EXPO),
                        FloatCurve.constant(1.0F),
                        FloatCurve.ramp(r * 0.96F, r, Easing.EASE_OUT_EXPO))
                .uvScroll(0.0F, 0.0F, -3.2F, 0.35F)
                .edgeFade(0.03F, 0.03F)
                .color(ColorGradient.of(false,
                        ColorGradient.stop(0.0F, WARM_GOLD_WHITE, 0.96F),
                        ColorGradient.stop(0.55F, MOLTEN_ORANGE, 0.82F),
                        ColorGradient.stop(1.0F, MOLTEN_RED, 0.0F)))
                .dissolve(FloatCurve.ramp(0.0F, 1.0F, Easing.EASE_IN_QUAD))
                .dissolveSoftness(0.10F)
                .erodeRimGlow(0.08F)
                .spinDegPerSec(-1840.0F)
                .hdr(1.42F)
                .build();

        // Layer 4 (ALPHA_BLEND, 0.35s): Subtle dark charred-red / charcoal ground ring scratch decal at exact radius r
        VfxLayer groundScratchDark = VfxLayer.builder(VfxMeshLibrary.RING_SCRATCH_XZ)
                .blend(VfxBlendMode.ALPHA_BLEND)
                .mainTexture(VfxTextures.RING_SCRATCH)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.02F, scratchDur)
                .offset(0.0, 0.045, 0.0)
                .scale(r, 1.0F, r)
                .uvTiling(3.0F, 1.0F)
                .color(ColorGradient.of(false,
                        ColorGradient.stop(0.0F, CHARCOAL, 0.52F),
                        ColorGradient.stop(0.45F, CHARRED_RED, 0.42F),
                        ColorGradient.stop(1.0F, CHARCOAL, 0.0F)))
                .dissolve(FloatCurve.of(
                        FloatCurve.key(0.0F, 0.04F),
                        FloatCurve.key(0.40F, 0.18F, Easing.EASE_IN_QUAD),
                        FloatCurve.key(1.0F, 1.0F)))
                .dissolveSoftness(0.16F)
                .erodeRimGlow(0.0F)
                .hdr(1.0F)
                .build();

        // Layer 5 (ADDITIVE, 0.28s): Faint glowing scrape glint along the 3.4m outer perimeter for instant reach readability
        VfxLayer groundScratchEmber = VfxLayer.builder(VfxMeshLibrary.RING_SCRATCH_XZ)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.RING_SCRATCH)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.02F, scratchDur * 0.80F)
                .offset(0.0, 0.055, 0.0)
                .scale(r, 1.0F, r)
                .uvTiling(3.0F, 1.0F)
                .color(ColorGradient.twoStop(MOLTEN_RED, 0.34F, CHARRED_RED, 0.0F, false))
                .dissolve(FloatCurve.ramp(0.12F, 1.0F, Easing.EASE_IN_QUAD))
                .dissolveSoftness(0.15F)
                .erodeRimGlow(0.12F)
                .hdr(1.12F)
                .build();

        VfxInstance inst = new VfxInstance("wither_cleave_crescent", groundPos, yawRad, 0.0F,
                List.of(charcoalSmoke, groundScratchDark, moltenBody, razorRim, groundScratchEmber)).withOwner(actorId);
        VfxManager.getInstance().spawn(inst);
    }

    /**
     * Skill 2 Parry Stance (架剑期): 1.5x larger, clearly visible curved dark-gold / molten orange-red Parry Arc
     * directly in front of the swordsman + subtle breathing orange-gold rim shimmer.
     */
    public static void startParryArc(int actorId, Vec3 fallbackPos, float fallbackYaw, float durationSec) {
        endParryArc(actorId);
        float dur = Math.clamp(durationSec, 0.35F, 1.25F);

        // Layer 1 (ALPHA_BLEND): 1.5x enlarged charcoal / charred-red curved shield backing (clear readability!)
        VfxLayer darkBack = VfxLayer.builder(VfxMeshLibrary.PARRY_ARC_WALL)
                .blend(VfxBlendMode.ALPHA_BLEND)
                .mainTexture(VfxTextures.RADIAL_GLOW)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, dur)
                .scaleCurves(
                        FloatCurve.of(
                                FloatCurve.key(0.0F, 0.85F, Easing.EASE_OUT_BACK),
                                FloatCurve.key(0.14F, 1.48F, Easing.LINEAR),
                                FloatCurve.key(1.0F, 1.52F)),
                        FloatCurve.of(
                                FloatCurve.key(0.0F, 0.65F, Easing.EASE_OUT_EXPO),
                                FloatCurve.key(0.14F, 1.32F, Easing.LINEAR),
                                FloatCurve.key(1.0F, 1.34F)),
                        FloatCurve.of(
                                FloatCurve.key(0.0F, 0.90F, Easing.EASE_OUT_BACK),
                                FloatCurve.key(0.14F, 1.48F, Easing.LINEAR),
                                FloatCurve.key(1.0F, 1.52F)))
                .uvScroll(0.0F, 0.0F, 0.30F, -1.05F)
                .edgeFade(0.14F, 0.14F)
                .color(ColorGradient.of(false,
                        ColorGradient.stop(0.0F, CHARCOAL, 0.0F),
                        ColorGradient.stop(0.10F, CHARRED_RED, 0.66F),
                        ColorGradient.stop(0.84F, CHARCOAL, 0.60F),
                        ColorGradient.stop(1.0F, CHARCOAL, 0.0F)))
                .dissolve(FloatCurve.of(
                        FloatCurve.key(0.0F, 0.0F),
                        FloatCurve.key(0.82F, 0.05F, Easing.EASE_IN_QUAD),
                        FloatCurve.key(1.0F, 1.0F)))
                .erodeRimGlow(0.0F)
                .hdr(1.0F)
                .build();

        // Layer 2 (ADDITIVE): Clearly visible dark-gold / molten orange-red energy light-screen (1.5x scale)
        VfxLayer parryVeil = VfxLayer.builder(VfxMeshLibrary.PARRY_ARC_WALL)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.FLOW_STREAKS)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, dur)
                .scaleCurves(
                        FloatCurve.of(
                                FloatCurve.key(0.0F, 0.88F, Easing.EASE_OUT_BACK),
                                FloatCurve.key(0.14F, 1.50F, Easing.LINEAR),
                                FloatCurve.key(1.0F, 1.54F)),
                        FloatCurve.of(
                                FloatCurve.key(0.0F, 0.68F, Easing.EASE_OUT_EXPO),
                                FloatCurve.key(0.14F, 1.34F, Easing.LINEAR),
                                FloatCurve.key(1.0F, 1.36F)),
                        FloatCurve.of(
                                FloatCurve.key(0.0F, 0.92F, Easing.EASE_OUT_BACK),
                                FloatCurve.key(0.14F, 1.50F, Easing.LINEAR),
                                FloatCurve.key(1.0F, 1.54F)))
                .uvTiling(2.2F, 1.4F)
                .uvScroll(0.0F, -1.85F, -0.35F, -1.45F)
                .edgeFade(0.12F, 0.14F)
                .color(ColorGradient.of(false,
                        ColorGradient.stop(0.0F, MOLTEN_ORANGE, 0.0F),
                        ColorGradient.stop(0.10F, MOLTEN_ORANGE, 0.80F),
                        ColorGradient.stop(0.50F, MOLTEN_RED, 0.72F),
                        ColorGradient.stop(0.84F, MOLTEN_ORANGE, 0.76F),
                        ColorGradient.stop(1.0F, CHARRED_RED, 0.0F)))
                .dissolve(FloatCurve.of(
                        FloatCurve.key(0.0F, 0.02F),
                        FloatCurve.key(0.82F, 0.08F, Easing.EASE_IN_QUAD),
                        FloatCurve.key(1.0F, 1.0F)))
                .erodeRimGlow(0.16F)
                .hdr(1.26F)
                .build();

        // Layer 3 (ADDITIVE): Breathing orange-gold top rim shimmer (pulses visibly across parry duration)
        VfxLayer breathingRim = VfxLayer.builder(VfxMeshLibrary.PARRY_ARC_WALL)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.SHOCK_RING)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, dur)
                .offset(0.0, 1.88, 0.02)
                .scale(1.52F, 0.14F, 1.52F)
                .edgeFade(0.10F, 0.10F)
                .color(ColorGradient.of(false,
                        ColorGradient.stop(0.0F, WARM_GOLD_WHITE, 0.0F),
                        ColorGradient.stop(0.12F, WARM_GOLD_WHITE, 0.94F),
                        ColorGradient.stop(0.32F, MOLTEN_ORANGE, 0.56F),
                        ColorGradient.stop(0.55F, WARM_GOLD_WHITE, 0.96F),
                        ColorGradient.stop(0.76F, MOLTEN_ORANGE, 0.58F),
                        ColorGradient.stop(0.90F, WARM_GOLD_WHITE, 0.88F),
                        ColorGradient.stop(1.0F, MOLTEN_RED, 0.0F)))
                .erodeRimGlow(0.08F)
                .hdr(1.42F)
                .build();

        // Layer 4 (ADDITIVE): Breathing front-facing ground edge arc directly beneath the Parry Wall (high MOBA top-down clarity!)
        VfxLayer frontGroundRim = VfxLayer.builder(VfxMeshLibrary.PARRY_ARC_WALL)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.SHOCK_RING)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, dur)
                .offset(0.0, 0.06, 0.02)
                .scale(1.52F, 0.16F, 1.52F)
                .edgeFade(0.12F, 0.10F)
                .color(ColorGradient.of(false,
                        ColorGradient.stop(0.0F, MOLTEN_ORANGE, 0.0F),
                        ColorGradient.stop(0.12F, MOLTEN_ORANGE, 0.88F),
                        ColorGradient.stop(0.34F, MOLTEN_RED, 0.54F),
                        ColorGradient.stop(0.56F, WARM_GOLD_WHITE, 0.92F),
                        ColorGradient.stop(0.78F, MOLTEN_RED, 0.56F),
                        ColorGradient.stop(1.0F, CHARRED_RED, 0.0F)))
                .erodeRimGlow(0.10F)
                .hdr(1.32F)
                .build();

        VfxInstance inst = new VfxInstance("wither_parry_arc", fallbackPos, fallbackYaw, 0.0F,
                List.of(darkBack, parryVeil, breathingRim, frontGroundRim))
                .withOwner(actorId)
                .withDynamicAnchor(() -> actorGroundAnchor(actorId, fallbackPos, fallbackYaw));
        ACTIVE_PARRY.put(actorId, inst);
        VfxManager.getInstance().spawn(inst);
    }

    public static void endParryArc(int actorId) {
        VfxInstance inst = ACTIVE_PARRY.remove(actorId);
        if (inst != null) inst.cancel();
    }

    /**
     * Skill 2 Counter Riposte (反刺期): High-speed forward UV-flowing conical molten sword-qi
     * + 2 slender counter-twisted helical wind-pressure ribbons + bright mini star at the front tip.
     */
    public static void spawnRiposteLance(String dedupKey, int actorId, Vec3 start, Vec3 dir, float length) {
        if (!claimOnce("riposte:" + dedupKey, 220L)) return;
        endParryArc(actorId);
        Vec3 norm = dir != null && dir.horizontalDistanceSqr() > 1e-6
                ? new Vec3(dir.x, 0.0, dir.z).normalize() : new Vec3(0, 0, 1);
        float yaw = VfxInstance.yawFromDirection(norm);
        float len = Math.clamp(length, 2.6F, 5.2F);
        float dur = 0.28F;

        // Layer 1 (ALPHA_BLEND): Fast-flowing charred-black / dark-red conical wake (NOT a static solid triangle!)
        VfxLayer darkShroud = VfxLayer.builder(VfxMeshLibrary.TAPERED_SWORD_QI)
                .blend(VfxBlendMode.ALPHA_BLEND)
                .mainTexture(VfxTextures.FLOW_STREAKS)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, dur)
                .scaleCurves(
                        FloatCurve.of(
                                FloatCurve.key(0.0F, 0.24F, Easing.EASE_OUT_EXPO),
                                FloatCurve.key(0.22F, 0.90F, Easing.LINEAR),
                                FloatCurve.key(1.0F, 0.30F)),
                        FloatCurve.of(
                                FloatCurve.key(0.0F, 0.24F, Easing.EASE_OUT_EXPO),
                                FloatCurve.key(0.22F, 0.78F, Easing.LINEAR),
                                FloatCurve.key(1.0F, 0.26F)),
                        FloatCurve.ramp(len * 0.28F, len * 1.02F, Easing.EASE_OUT_EXPO))
                .uvTiling(2.4F, 2.6F)
                .uvScroll(0.35F, -7.2F, -0.45F, -9.2F)
                .edgeFade(0.0F, 0.08F)
                .color(ColorGradient.of(false,
                        ColorGradient.stop(0.0F, CHARCOAL, 0.84F),
                        ColorGradient.stop(0.45F, CHARRED_RED, 0.72F),
                        ColorGradient.stop(1.0F, CHARCOAL, 0.0F)))
                .dissolve(FloatCurve.ramp(0.16F, 1.0F, Easing.EASE_IN_QUAD))
                .erodeRimGlow(0.0F)
                .hdr(1.0F)
                .build();

        // Layer 2 (ADDITIVE): Racing molten orange-red plasma filaments along the tapered sword-qi cone
        VfxLayer moltenQi = VfxLayer.builder(VfxMeshLibrary.TAPERED_SWORD_QI)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.FLOW_STREAKS)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, dur * 0.92F)
                .scaleCurves(
                        FloatCurve.of(
                                FloatCurve.key(0.0F, 0.18F, Easing.EASE_OUT_EXPO),
                                FloatCurve.key(0.20F, 0.72F, Easing.LINEAR),
                                FloatCurve.key(1.0F, 0.15F)),
                        FloatCurve.of(
                                FloatCurve.key(0.0F, 0.18F, Easing.EASE_OUT_EXPO),
                                FloatCurve.key(0.20F, 0.66F, Easing.LINEAR),
                                FloatCurve.key(1.0F, 0.15F)),
                        FloatCurve.ramp(len * 0.32F, len, Easing.EASE_OUT_EXPO))
                .uvTiling(2.6F, 3.2F)
                .uvScroll(-0.45F, -9.8F, 0.55F, -11.5F)
                .edgeFade(0.0F, 0.07F)
                .color(ColorGradient.of(false,
                        ColorGradient.stop(0.0F, MOLTEN_ORANGE, 0.96F),
                        ColorGradient.stop(0.45F, MOLTEN_RED, 0.88F),
                        ColorGradient.stop(1.0F, CHARRED_RED, 0.0F)))
                .dissolve(FloatCurve.of(
                        FloatCurve.key(0.0F, 0.06F),
                        FloatCurve.key(0.36F, 0.14F, Easing.EASE_IN_CUBIC),
                        FloatCurve.key(1.0F, 1.0F)))
                .erodeRimGlow(0.22F)
                .hdr(1.38F)
                .build();

        // Layer 3 (ADDITIVE): Ultra-thin warm gold-white #FFF3CC core needle (<10% cross-section area)
        VfxLayer coreNeedle = VfxLayer.builder(VfxMeshLibrary.TAPERED_SWORD_QI)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.FLOW_STREAKS)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, dur * 0.72F)
                .scaleCurves(
                        FloatCurve.of(
                                FloatCurve.key(0.0F, 0.05F, Easing.EASE_OUT_EXPO),
                                FloatCurve.key(0.20F, 0.13F, Easing.LINEAR),
                                FloatCurve.key(1.0F, 0.03F)),
                        FloatCurve.of(
                                FloatCurve.key(0.0F, 0.05F, Easing.EASE_OUT_EXPO),
                                FloatCurve.key(0.20F, 0.13F, Easing.LINEAR),
                                FloatCurve.key(1.0F, 0.03F)),
                        FloatCurve.ramp(len * 0.36F, len * 1.01F, Easing.EASE_OUT_EXPO))
                .uvTiling(1.5F, 2.5F)
                .uvScroll(0.0F, -12.0F, 0.0F, -9.5F)
                .color(ColorGradient.of(false,
                        ColorGradient.stop(0.0F, WARM_GOLD_WHITE, 0.96F),
                        ColorGradient.stop(0.60F, MOLTEN_ORANGE, 0.80F),
                        ColorGradient.stop(1.0F, MOLTEN_RED, 0.0F)))
                .erodeRimGlow(0.05F)
                .hdr(1.46F)
                .build();

        // Layer 4 (ADDITIVE): Slender Helical Wind-Pressure Ribbon A
        VfxLayer helicalWindA = VfxLayer.builder(VfxMeshLibrary.HELICAL_RIBBON_Z)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.FLOW_STREAKS)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, dur * 0.95F)
                .scaleCurves(
                        FloatCurve.ramp(0.82F, 1.38F, Easing.EASE_OUT_CUBIC),
                        FloatCurve.ramp(0.82F, 1.32F, Easing.EASE_OUT_CUBIC),
                        FloatCurve.ramp(len * 0.30F, len * 0.99F, Easing.EASE_OUT_EXPO))
                .uvTiling(2.4F, 1.0F)
                .uvScroll(-7.8F, 0.0F, -5.2F, 0.35F)
                .edgeFade(0.06F, 0.12F)
                .color(ColorGradient.of(false,
                        ColorGradient.stop(0.0F, MOLTEN_ORANGE, 0.92F),
                        ColorGradient.stop(0.50F, MOLTEN_RED, 0.78F),
                        ColorGradient.stop(1.0F, CHARRED_RED, 0.0F)))
                .dissolve(FloatCurve.ramp(0.10F, 1.0F, Easing.EASE_IN_QUAD))
                .erodeRimGlow(0.18F)
                .hdr(1.30F)
                .build();

        // Layer 5 (ADDITIVE): Counter-phase Slender Helical Wind-Pressure Ribbon B (180° roll offset)
        VfxLayer helicalWindB = VfxLayer.builder(VfxMeshLibrary.HELICAL_RIBBON_Z)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.FLOW_STREAKS)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, dur * 0.90F)
                .rotationDeg(0.0, 0.0, 180.0)
                .scaleCurves(
                        FloatCurve.ramp(0.68F, 1.15F, Easing.EASE_OUT_CUBIC),
                        FloatCurve.ramp(0.68F, 1.12F, Easing.EASE_OUT_CUBIC),
                        FloatCurve.ramp(len * 0.26F, len * 0.96F, Easing.EASE_OUT_EXPO))
                .uvTiling(2.6F, 1.0F)
                .uvScroll(-8.6F, 0.0F, -5.8F, -0.35F)
                .edgeFade(0.06F, 0.12F)
                .color(ColorGradient.of(false,
                        ColorGradient.stop(0.0F, WARM_GOLD_WHITE, 0.82F),
                        ColorGradient.stop(0.35F, MOLTEN_ORANGE, 0.80F),
                        ColorGradient.stop(1.0F, MOLTEN_RED, 0.0F)))
                .dissolve(FloatCurve.ramp(0.12F, 1.0F, Easing.EASE_IN_QUAD))
                .erodeRimGlow(0.12F)
                .hdr(1.32F)
                .build();

        // Layer 6 (ADDITIVE): Bright piercing mini star glint right at the front tip of the lance (0.16s)
        VfxLayer frontTipStar = VfxLayer.builder(VfxMeshLibrary.QUAD_XY)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.IMPACT_STAR)
                .timing(0.02F, 0.15F)
                .offset(0.0, 0.0, len * 0.95)
                .billboard(true)
                .uniformScale(FloatCurve.of(
                        FloatCurve.key(0.0F, 0.18F, Easing.EASE_OUT_EXPO),
                        FloatCurve.key(0.38F, 0.78F, Easing.EASE_IN_QUAD),
                        FloatCurve.key(1.0F, 0.12F)))
                .spinDegPerSec(140.0F)
                .color(ColorGradient.of(false,
                        ColorGradient.stop(0.0F, WARM_GOLD_WHITE, 0.98F),
                        ColorGradient.stop(0.45F, MOLTEN_ORANGE, 0.90F),
                        ColorGradient.stop(1.0F, MOLTEN_RED, 0.0F)))
                .erodeRimGlow(0.0F)
                .hdr(1.75F)
                .build();

        VfxManager.getInstance().spawn(new VfxInstance("wither_riposte_lance", start, yaw, 0.0F,
                List.of(darkShroud, moltenQi, coreNeedle, helicalWindA, helicalWindB, frontTipStar)).withOwner(actorId));
    }

    /** Skill 2 Riposte Hit: crisp horizontal cross-slash spark burst at the struck target (0.16s). */
    public static void spawnRiposteCrossSpark(String dedupKey, int actorId, Vec3 hitPos) {
        if (!claimOnce("riposte_hit:" + dedupKey, 120L)) return;
        float dur = 0.16F;

        VfxLayer hBack = VfxLayer.builder(VfxMeshLibrary.QUAD_XY)
                .blend(VfxBlendMode.ALPHA_BLEND)
                .mainTexture(VfxTextures.BEAM_STREAK)
                .timing(0.0F, dur)
                .billboard(true)
                .rotationDeg(0.0, 0.0, 90.0)
                .scaleCurves(
                        FloatCurve.ramp(0.18F, 0.36F, Easing.EASE_OUT_EXPO),
                        FloatCurve.ramp(0.60F, 2.65F, Easing.EASE_OUT_EXPO),
                        FloatCurve.constant(1.0F))
                .edgeFade(0.12F, 0.14F)
                .color(ColorGradient.twoStop(CHARRED_RED, 0.75F, CHARCOAL, 0.0F, false))
                .erodeRimGlow(0.0F)
                .hdr(1.0F)
                .build();

        VfxLayer hSlash = VfxLayer.builder(VfxMeshLibrary.QUAD_XY)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.BEAM_STREAK)
                .timing(0.0F, dur * 0.90F)
                .billboard(true)
                .rotationDeg(0.0, 0.0, 90.0)
                .scaleCurves(
                        FloatCurve.of(
                                FloatCurve.key(0.0F, 0.08F, Easing.EASE_OUT_EXPO),
                                FloatCurve.key(0.35F, 0.24F, Easing.EASE_IN_QUAD),
                                FloatCurve.key(1.0F, 0.04F)),
                        FloatCurve.ramp(0.70F, 2.75F, Easing.EASE_OUT_EXPO),
                        FloatCurve.constant(1.0F))
                .edgeFade(0.08F, 0.10F)
                .color(ColorGradient.of(false,
                        ColorGradient.stop(0.0F, MOLTEN_ORANGE, 0.96F),
                        ColorGradient.stop(0.55F, MOLTEN_RED, 0.85F),
                        ColorGradient.stop(1.0F, CHARRED_RED, 0.0F)))
                .erodeRimGlow(0.10F)
                .hdr(1.32F)
                .build();

        VfxLayer hCore = VfxLayer.builder(VfxMeshLibrary.QUAD_XY)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.BEAM_STREAK)
                .timing(0.0F, 0.10F)
                .billboard(true)
                .rotationDeg(0.0, 0.0, 90.0)
                .scaleCurves(
                        FloatCurve.constant(0.065F),
                        FloatCurve.ramp(0.55F, 2.15F, Easing.EASE_OUT_EXPO),
                        FloatCurve.constant(1.0F))
                .edgeFade(0.06F, 0.10F)
                .color(ColorGradient.twoStop(WARM_GOLD_WHITE, 0.96F, MOLTEN_ORANGE, 0.0F, false))
                .erodeRimGlow(0.0F)
                .hdr(1.42F)
                .build();

        VfxLayer vSlash = VfxLayer.builder(VfxMeshLibrary.QUAD_XY)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.BEAM_STREAK)
                .timing(0.0F, dur * 0.85F)
                .billboard(true)
                .scaleCurves(
                        FloatCurve.of(
                                FloatCurve.key(0.0F, 0.06F, Easing.EASE_OUT_EXPO),
                                FloatCurve.key(0.35F, 0.18F, Easing.EASE_IN_QUAD),
                                FloatCurve.key(1.0F, 0.03F)),
                        FloatCurve.ramp(0.35F, 1.25F, Easing.EASE_OUT_EXPO),
                        FloatCurve.constant(1.0F))
                .edgeFade(0.10F, 0.12F)
                .color(ColorGradient.twoStop(MOLTEN_ORANGE, 0.90F, MOLTEN_RED, 0.0F, false))
                .erodeRimGlow(0.08F)
                .hdr(1.28F)
                .build();

        VfxManager.getInstance().spawn(new VfxInstance("wither_riposte_cross_spark", hitPos, 0.0F, 0.0F,
                List.of(hBack, hSlash, hCore, vSlash)).withOwner(actorId));
    }

    /**
     * Skill 3 Dash Phase (烬锋突刺 · 突进过程): High-speed flowing conical wind-piercing molten streak
     * projecting forward from the sword tip while dashing.
     */
    public static void startDashWindCone(int actorId, int serial, Vec3 fallbackPos, float fallbackYaw, float durationSec) {
        if (!claimOnce("dash_cone:" + actorId + ":" + serial, 250L)) return;
        VfxInstance prev = ACTIVE_DASH.remove(actorId);
        if (prev != null) prev.cancel();
        float dur = Math.clamp(durationSec, 0.25F, 0.55F);

        VfxLayer darkCone = VfxLayer.builder(VfxMeshLibrary.TAPERED_SWORD_QI)
                .blend(VfxBlendMode.ALPHA_BLEND)
                .mainTexture(VfxTextures.FLOW_STREAKS)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, dur)
                .offset(0.0, 0.0, -0.35)
                .scale(0.68F, 0.62F, 2.35F)
                .uvTiling(2.2F, 2.4F)
                .uvScroll(0.35F, -6.5F, -0.35F, -8.0F)
                .edgeFade(0.0F, 0.08F)
                .color(ColorGradient.of(false,
                        ColorGradient.stop(0.0F, CHARCOAL, 0.76F),
                        ColorGradient.stop(0.75F, CHARRED_RED, 0.62F),
                        ColorGradient.stop(1.0F, CHARCOAL, 0.0F)))
                .erodeRimGlow(0.0F)
                .hdr(1.0F)
                .build();

        VfxLayer windCone = VfxLayer.builder(VfxMeshLibrary.TAPERED_SWORD_QI)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.FLOW_STREAKS)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, dur)
                .offset(0.0, 0.0, -0.30)
                .scale(0.56F, 0.52F, 2.42F)
                .uvTiling(2.4F, 2.8F)
                .uvScroll(-0.4F, -8.8F, 0.4F, -10.5F)
                .edgeFade(0.0F, 0.08F)
                .color(ColorGradient.of(false,
                        ColorGradient.stop(0.0F, MOLTEN_ORANGE, 0.92F),
                        ColorGradient.stop(0.70F, MOLTEN_RED, 0.80F),
                        ColorGradient.stop(1.0F, CHARRED_RED, 0.0F)))
                .erodeRimGlow(0.16F)
                .hdr(1.32F)
                .build();

        VfxLayer tipNeedle = VfxLayer.builder(VfxMeshLibrary.TAPERED_SWORD_QI)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.FLOW_STREAKS)
                .timing(0.0F, dur * 0.90F)
                .offset(0.0, 0.0, -0.20)
                .scale(0.11F, 0.11F, 2.40F)
                .uvScroll(0.0F, -11.0F, 0.0F, -8.5F)
                .color(ColorGradient.twoStop(WARM_GOLD_WHITE, 0.94F, MOLTEN_ORANGE, 0.0F, false))
                .erodeRimGlow(0.0F)
                .hdr(1.40F)
                .build();

        VfxLayer spiralWind = VfxLayer.builder(VfxMeshLibrary.HELICAL_RIBBON_Z)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.FLOW_STREAKS)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, dur)
                .offset(0.0, 0.0, -0.45)
                .scale(0.92F, 0.92F, 2.28F)
                .uvTiling(2.2F, 1.0F)
                .uvScroll(-7.2F, 0.0F, -4.8F, 0.3F)
                .edgeFade(0.06F, 0.12F)
                .color(ColorGradient.twoStop(MOLTEN_ORANGE, 0.86F, MOLTEN_RED, 0.0F, false))
                .erodeRimGlow(0.14F)
                .hdr(1.28F)
                .build();

        VfxInstance inst = new VfxInstance("wither_dash_wind_cone", fallbackPos.add(0, 1.0, 0), fallbackYaw, 0.0F,
                List.of(darkCone, windCone, tipNeedle, spiralWind))
                .withOwner(actorId)
                .withDynamicAnchor(() -> actorWeaponAnchor(actorId, fallbackPos.add(0, 1.0, 0), fallbackYaw));
        ACTIVE_DASH.put(actorId, inst);
        VfxManager.getInstance().spawn(inst);
    }

    /**
     * Skill 3 Landing Burst (烬锋突刺 · 落地爆发): Thick inward-gradient molten shockwave ring
     * (sharp bright-orange outer edge fading smoothly inward into charred dark-red scorch, exact 2.25m outer radius, 0.28s).
     */
    public static void spawnDashLandingRing(int actorId, int serial, Vec3 floorPos, float radius) {
        if (!claimOnce("dash_land:" + actorId + ":" + serial, 260L)) return;
        VfxInstance dash = ACTIVE_DASH.remove(actorId);
        if (dash != null) dash.cancel();
        float r = Math.clamp(radius, 1.4F, 3.6F);
        float dur = 0.25F;

        // Layer 1 (ALPHA_BLEND): Thick inward-gradient charred-red / charcoal scorched earth ring (outer radius = exact r)
        VfxLayer charredGradient = VfxLayer.builder(VfxMeshLibrary.GRADIENT_RING_XZ)
                .blend(VfxBlendMode.ALPHA_BLEND)
                .mainTexture(VfxTextures.INWARD_SHOCK_RING)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, dur)
                .offset(0.0, 0.045, 0.0)
                .scaleCurves(
                        FloatCurve.ramp(r * 0.36F, r * 1.02F, Easing.EASE_OUT_EXPO),
                        FloatCurve.constant(1.0F),
                        FloatCurve.ramp(r * 0.36F, r * 1.02F, Easing.EASE_OUT_EXPO))
                .uvTiling(2.0F, 1.0F)
                .uvScroll(0.0F, 0.0F, 0.5F, -0.6F)
                .color(ColorGradient.of(false,
                        ColorGradient.stop(0.0F, CHARRED_RED, 0.88F),
                        ColorGradient.stop(0.55F, CHARCOAL, 0.72F),
                        ColorGradient.stop(1.0F, CHARCOAL, 0.0F)))
                .dissolve(FloatCurve.of(
                        FloatCurve.key(0.0F, 0.04F),
                        FloatCurve.key(0.45F, 0.20F, Easing.EASE_IN_QUAD),
                        FloatCurve.key(1.0F, 1.0F)))
                .dissolveSoftness(0.15F)
                .erodeRimGlow(0.0F)
                .hdr(1.0F)
                .build();

        // Layer 2 (ADDITIVE): Thick inward-gradient bright-orange -> molten-red shockwave ring (exact 2.25m outer radius!)
        VfxLayer moltenGradient = VfxLayer.builder(VfxMeshLibrary.GRADIENT_RING_XZ)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.INWARD_SHOCK_RING)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, dur * 0.96F)
                .offset(0.0, 0.062, 0.0)
                .scaleCurves(
                        FloatCurve.ramp(r * 0.38F, r, Easing.EASE_OUT_EXPO),
                        FloatCurve.constant(1.0F),
                        FloatCurve.ramp(r * 0.38F, r, Easing.EASE_OUT_EXPO))
                .uvTiling(2.0F, 1.0F)
                .uvScroll(0.0F, 0.0F, -0.65F, -0.85F)
                .color(ColorGradient.of(false,
                        ColorGradient.stop(0.0F, MOLTEN_ORANGE, 0.96F),
                        ColorGradient.stop(0.45F, MOLTEN_RED, 0.88F),
                        ColorGradient.stop(1.0F, CHARRED_RED, 0.0F)))
                .dissolve(FloatCurve.of(
                        FloatCurve.key(0.0F, 0.02F),
                        FloatCurve.key(0.42F, 0.20F, Easing.EASE_IN_CUBIC),
                        FloatCurve.key(1.0F, 1.0F)))
                .dissolveSoftness(0.14F)
                .erodeRimGlow(0.18F)
                .hdr(1.32F)
                .build();

        // Layer 3 (ADDITIVE): Sharp leading outer crest (<10% width) in warm gold-white #FFF3CC at exact radius r
        VfxLayer sharpOuterCrest = VfxLayer.builder(VfxMeshLibrary.SHARP_RING_XZ)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.SHOCK_RING)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, 0.16F)
                .offset(0.0, 0.072, 0.0)
                .scaleCurves(
                        FloatCurve.ramp(r * 0.78F, r * 2.00F, Easing.EASE_OUT_EXPO),
                        FloatCurve.constant(1.0F),
                        FloatCurve.ramp(r * 0.78F, r * 2.00F, Easing.EASE_OUT_EXPO))
                .color(ColorGradient.twoStop(WARM_GOLD_WHITE, 0.90F, MOLTEN_ORANGE, 0.0F, false))
                .dissolve(FloatCurve.ramp(0.15F, 1.0F, Easing.EASE_IN_QUAD))
                .erodeRimGlow(0.0F)
                .hdr(1.42F)
                .build();

        VfxManager.getInstance().spawn(new VfxInstance("wither_dash_landing_ring", floorPos, 0.0F, 0.0F,
                List.of(charredGradient, moltenGradient, sharpOuterCrest)).withOwner(actorId));
    }

    /**
     * Basic Attack Hit (普攻命中): Crisp 0.12s (2-3 frame) diagonal molten orange-red X-cross spark
     * at the target's hit coordinate for punchy blade-on-flesh impact feel.
     */
    public static void spawnBasicSlashSpark(int actorId, Vec3 hitPos, int serial, boolean emphasized) {
        float dur = 0.12F;
        float mainTilt = ((serial & 1) == 0) ? 40.0F : -40.0F;
        float crossTilt = mainTilt + 88.0F;
        float scale = emphasized ? 1.24F : 1.05F;

        // Primary diagonal charred backing
        VfxLayer darkCut = VfxLayer.builder(VfxMeshLibrary.QUAD_XY)
                .blend(VfxBlendMode.ALPHA_BLEND)
                .mainTexture(VfxTextures.BEAM_STREAK)
                .timing(0.0F, dur)
                .billboard(true)
                .rotationDeg(0.0, 0.0, mainTilt)
                .scaleCurves(
                        FloatCurve.constant(0.20F * scale),
                        FloatCurve.ramp(0.40F * scale, 1.52F * scale, Easing.EASE_OUT_EXPO),
                        FloatCurve.constant(1.0F))
                .edgeFade(0.10F, 0.12F)
                .color(ColorGradient.twoStop(CHARRED_RED, 0.82F, CHARCOAL, 0.0F, false))
                .erodeRimGlow(0.0F)
                .hdr(1.0F)
                .build();

        // Primary diagonal bright molten orange-red slash
        VfxLayer primarySlash = VfxLayer.builder(VfxMeshLibrary.QUAD_XY)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.BEAM_STREAK)
                .timing(0.0F, dur)
                .billboard(true)
                .rotationDeg(0.0, 0.0, mainTilt)
                .scaleCurves(
                        FloatCurve.of(
                                FloatCurve.key(0.0F, 0.07F * scale, Easing.EASE_OUT_EXPO),
                                FloatCurve.key(0.38F, 0.15F * scale, Easing.EASE_IN_QUAD),
                                FloatCurve.key(1.0F, 0.03F * scale)),
                        FloatCurve.ramp(0.45F * scale, 1.62F * scale, Easing.EASE_OUT_EXPO),
                        FloatCurve.constant(1.0F))
                .edgeFade(0.08F, 0.10F)
                .color(ColorGradient.of(false,
                        ColorGradient.stop(0.0F, MOLTEN_ORANGE, 0.98F),
                        ColorGradient.stop(0.55F, MOLTEN_RED, 0.88F),
                        ColorGradient.stop(1.0F, CHARRED_RED, 0.0F)))
                .erodeRimGlow(0.08F)
                .hdr(1.36F)
                .build();

        // Secondary diagonal cross bar (forms crisp diagonal X-cross spark!)
        VfxLayer crossSlash = VfxLayer.builder(VfxMeshLibrary.QUAD_XY)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.BEAM_STREAK)
                .timing(0.0F, dur * 0.90F)
                .billboard(true)
                .rotationDeg(0.0, 0.0, crossTilt)
                .scaleCurves(
                        FloatCurve.of(
                                FloatCurve.key(0.0F, 0.05F * scale, Easing.EASE_OUT_EXPO),
                                FloatCurve.key(0.38F, 0.11F * scale, Easing.EASE_IN_QUAD),
                                FloatCurve.key(1.0F, 0.02F * scale)),
                        FloatCurve.ramp(0.30F * scale, 1.04F * scale, Easing.EASE_OUT_EXPO),
                        FloatCurve.constant(1.0F))
                .edgeFade(0.08F, 0.10F)
                .color(ColorGradient.of(false,
                        ColorGradient.stop(0.0F, MOLTEN_ORANGE, 0.94F),
                        ColorGradient.stop(0.55F, MOLTEN_RED, 0.82F),
                        ColorGradient.stop(1.0F, CHARRED_RED, 0.0F)))
                .erodeRimGlow(0.06F)
                .hdr(1.32F)
                .build();

        // Ultra-thin diagonal warm gold-white #FFF3CC center glint (<10% area)
        VfxLayer thinCore = VfxLayer.builder(VfxMeshLibrary.QUAD_XY)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.BEAM_STREAK)
                .timing(0.0F, 0.085F)
                .billboard(true)
                .rotationDeg(0.0, 0.0, mainTilt)
                .scaleCurves(
                        FloatCurve.constant(0.044F * scale),
                        FloatCurve.ramp(0.34F * scale, 1.15F * scale, Easing.EASE_OUT_EXPO),
                        FloatCurve.constant(1.0F))
                .edgeFade(0.06F, 0.10F)
                .color(ColorGradient.twoStop(WARM_GOLD_WHITE, 0.96F, MOLTEN_ORANGE, 0.0F, false))
                .erodeRimGlow(0.0F)
                .hdr(1.44F)
                .build();

        VfxManager.getInstance().spawn(new VfxInstance("wither_basic_spark", hitPos, 0.0F, 0.0F,
                List.of(darkCut, primarySlash, crossSlash, thinCore)).withOwner(actorId));
    }

    private static VfxInstance.AnchorPose actorGroundAnchor(int actorId, Vec3 fallbackPos, float fallbackYaw) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.level != null && actorId >= 0) {
            Entity e = mc.level.getEntity(actorId);
            if (e != null && e.isAlive()) {
                Vec3 look = e.getLookAngle();
                float yaw = look.horizontalDistanceSqr() > 1e-5 ? VfxInstance.yawFromDirection(look) : fallbackYaw;
                return new VfxInstance.AnchorPose(e.position(), yaw, 0.0F);
            }
        }
        return new VfxInstance.AnchorPose(fallbackPos, fallbackYaw, 0.0F);
    }

    private static VfxInstance.AnchorPose actorWeaponAnchor(int actorId, Vec3 fallbackPos, float fallbackYaw) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.level != null && actorId >= 0) {
            Entity e = mc.level.getEntity(actorId);
            if (e != null && e.isAlive()) {
                Vec3 look = e.getLookAngle();
                float yaw = look.horizontalDistanceSqr() > 1e-5 ? VfxInstance.yawFromDirection(look) : fallbackYaw;
                Vec3 tip = RigSocketRegistry.position(actorId, RigSocketRegistry.WEAPON_TIP, 1.0F);
                Vec3 pos = tip != null ? tip : e.position().add(0, 1.05, 0);
                return new VfxInstance.AnchorPose(pos, yaw, 0.0F);
            }
        }
        return new VfxInstance.AnchorPose(fallbackPos, fallbackYaw, 0.0F);
    }
}
