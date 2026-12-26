package dev.mobarena.fullmod.anim.state;

import dev.mobarena.fullmod.anim.clip.AnimEvent;
import dev.mobarena.fullmod.anim.clip.AnimationClip;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * MOBA Skeletal Animation State Machine combining:
 * <ul>
 *   <li><b>Layer 0 ({@code BASE_LOCOMOTION})</b>: full-body idle/walk/run/sprint/stun/death with smooth cross-fading & velocity speed scaling</li>
 *   <li><b>Layer 1 ({@code UPPER_ACTION})</b>: bone-masked move-while-casting attacks/skills ({@code 0.08s} fade-in, {@code 0.15s} fade-out) with attack-speed scaling</li>
 *   <li><b>Layer 2 ({@code OVERRIDE_FULL})</b>: optional full-body priority overrides (death, stun, knockup, dash leap)</li>
 *   <li><b>Event Bus</b>: deterministic keyframe {@link AnimEvent} callbacks triggering VFX & SFX</li>
 *   <li><b>Bone World-Space Locator Cache</b>: captures live bone transforms from hierarchical rendering for exact VFX spawning</li>
 * </ul>
 */
public final class AnimController {
    public static final float DEFAULT_CROSS_FADE_SEC = 0.15F;
    public static final float DEFAULT_ACTION_FADE_IN_SEC = 0.08F;
    public static final float DEFAULT_ACTION_FADE_OUT_SEC = 0.15F;

    private final AnimLayer baseLocomotion = new AnimLayer("BASE_LOCOMOTION");
    private final AnimLayer upperAction = new AnimLayer("UPPER_ACTION");
    private final AnimLayer overrideFull = new AnimLayer("OVERRIDE_FULL");

    private final List<BiConsumer<String, AnimController>> eventListeners = new ArrayList<>();
    private final List<BiConsumer<AnimEvent, AnimController>> richEventListeners = new ArrayList<>();
    private final Map<String, Matrix4f> boneWorldMatrices = new HashMap<>();

    private SkeletonPose lastBasePose = new SkeletonPose();
    private SkeletonPose lastUpperPose = new SkeletonPose();
    private SkeletonPose lastOverridePose = new SkeletonPose();
    private SkeletonPose finalPose = new SkeletonPose();

    public AnimController() {
        baseLocomotion.setWeightImmediate(1.0F);
    }

    public AnimLayer baseLayer() { return baseLocomotion; }
    public AnimLayer upperActionLayer() { return upperAction; }
    public AnimLayer overrideLayer() { return overrideFull; }

    public void addEventListener(BiConsumer<String, AnimController> listener) {
        if (listener != null) eventListeners.add(listener);
    }

    public void addRichEventListener(BiConsumer<AnimEvent, AnimController> listener) {
        if (listener != null) richEventListeners.add(listener);
    }

    /** Transitions Layer 0 (Base Locomotion) smoothly with pose-snapshot cross-fading. */
    public void playBase(AnimationClip clip, float fadeDurationSec) {
        playBase(clip, fadeDurationSec, true);
    }

    public void playBase(AnimationClip clip, float fadeDurationSec, boolean preserveGaitPhase) {
        if (clip == null) return;
        if (baseLocomotion.clip() == clip && !baseLocomotion.isFinished()) return;
        baseLocomotion.play(clip, fadeDurationSec, 0.0F, lastBasePose, preserveGaitPhase);
        baseLocomotion.setWeightImmediate(1.0F);
    }

    /** Plays an upper-body (or custom bone-masked) action clip on Layer 1 over running legs. */
    public void playUpperAction(AnimationClip clip, Set<String> boneMask, float speedMultiplier) {
        playUpperAction(clip, boneMask, speedMultiplier, DEFAULT_ACTION_FADE_IN_SEC, DEFAULT_ACTION_FADE_OUT_SEC);
    }

    public void playUpperAction(AnimationClip clip, Set<String> boneMask, float speedMultiplier,
                                float fadeInSec, float crossFadeSec) {
        if (clip == null) return;
        Set<String> effectiveMask = (boneMask != null && !boneMask.isEmpty()) ? boneMask : clip.defaultBoneMask();
        upperAction.setBoneMask(effectiveMask);
        upperAction.setSpeedMultiplier(speedMultiplier);
        upperAction.play(clip, crossFadeSec, fadeInSec, lastUpperPose, false);
    }

    public void stopUpperAction(float fadeOutSec) {
        upperAction.fadeOut(fadeOutSec);
    }

    /** Plays a full-body priority override (e.g. stun, death, recall, leap) on Layer 2. */
    public void playOverride(AnimationClip clip, float fadeInSec) {
        if (clip == null) return;
        overrideFull.setBoneMask(Set.of());
        overrideFull.play(clip, fadeInSec, fadeInSec, lastOverridePose, false);
    }

    public void stopOverride(float fadeOutSec) {
        overrideFull.fadeOut(fadeOutSec);
    }

    /** Sets continuous locomotion playback speed multiplier (e.g. scaled with horizontal velocity to prevent foot sliding). */
    public void setLocomotionSpeed(float speedMultiplier) {
        baseLocomotion.setSpeedMultiplier(speedMultiplier);
    }

    /** Advances all layers, fires timeline events, and evaluates the composite {@link SkeletonPose}. */
    public SkeletonPose tick(float deltaSeconds) {
        baseLocomotion.tick(deltaSeconds, 0.0F, this::dispatchEvent);
        upperAction.tick(deltaSeconds, DEFAULT_ACTION_FADE_OUT_SEC, this::dispatchEvent);
        overrideFull.tick(deltaSeconds, 0.0F, this::dispatchEvent);
        return evaluate();
    }

    /** Evaluates Layer 0 -> Layer 1 (masked) -> Layer 2 (priority override) into {@link #currentPose()}. */
    public SkeletonPose evaluate() {
        lastBasePose = baseLocomotion.evaluate();
        SkeletonPose result = lastBasePose.copy();

        if (upperAction.isActive()) {
            lastUpperPose = upperAction.evaluate();
            result.blendLayer(lastUpperPose, upperAction.weight(), upperAction.boneMask());
        } else {
            lastUpperPose.clear();
        }

        if (overrideFull.isActive()) {
            lastOverridePose = overrideFull.evaluate();
            result.blendLayer(lastOverridePose, overrideFull.weight(), overrideFull.boneMask());
        } else {
            lastOverridePose.clear();
        }

        this.finalPose = result;
        return result;
    }

    public SkeletonPose currentPose() {
        return finalPose;
    }

    private void dispatchEvent(AnimEvent ev) {
        for (var listener : richEventListeners) {
            listener.accept(ev, this);
        }
        for (var listener : eventListeners) {
            listener.accept(ev.eventId(), this);
        }
    }

    // ---- Bone World-Space Locator Cache ----

    public void recordBoneWorldMatrix(String boneName, Matrix4f worldMatrix) {
        if (boneName == null || worldMatrix == null) return;
        boneWorldMatrices.computeIfAbsent(boneName, ignored -> new Matrix4f()).set(worldMatrix);
    }

    public Matrix4f getBoneWorldMatrix(String boneName) {
        Matrix4f m = boneWorldMatrices.get(boneName);
        return m == null ? null : new Matrix4f(m);
    }

    public Vec3 getBoneWorldPosition(String boneName) {
        Matrix4f m = boneWorldMatrices.get(boneName);
        if (m == null) return null;
        Vector3f p = m.transformPosition(new Vector3f(0.0F, 0.0F, 0.0F));
        return new Vec3(p.x, p.y, p.z);
    }

    public Vec3 getBoneWorldForward(String boneName) {
        Matrix4f m = boneWorldMatrices.get(boneName);
        if (m == null) return null;
        Vector3f fwd = m.transformDirection(new Vector3f(0.0F, 0.0F, 1.0F)).normalize();
        return new Vec3(fwd.x, fwd.y, fwd.z);
    }

    public Map<String, Matrix4f> boneWorldMatrices() {
        return Collections.unmodifiableMap(boneWorldMatrices);
    }
}
