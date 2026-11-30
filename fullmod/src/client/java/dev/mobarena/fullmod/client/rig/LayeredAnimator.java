package dev.mobarena.fullmod.client.rig;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Per-actor 5-layer priority skeletal animation controller evaluated at Render FPS (60-240Hz)
 * on an exact millisecond timeline.
 *
 * <h3>Priority Layers (bottom to top)</h3>
 * <ol>
 *   <li><b>L1_LOCOMOTION</b>: Procedural multi-joint idle, walk, run, airborne, and landing
 *       (real knee bends, elbow swing, pelvis bob, spine counter-twist; or 8-leg arachnid gait).</li>
 *   <li><b>L2_AIM_ADDITIVE</b>: Smooth head/chest aim offset, breathing, and directional
 *       hit-recoil additive flinch.</li>
 *   <li><b>L3_UPPER_SKILL</b>: Upper-body or masked skill clips ({@link BoneMask#UPPER_BODY},
 *       {@link BoneMask#ARACHNID_ABDOMEN}, etc.) blended cleanly over L1 locomotion.</li>
 *   <li><b>L4_FULL_SKILL</b>: Full-body skill clips ({@link BoneMask#FULL_BODY}) with smooth
 *       {@code 80ms} cross-fade in and {@code 120ms} cross-fade out (including movement cancel
 *       after {@code logicRecoveryMs}).</li>
 *   <li><b>L5_FORCED_STATE</b>: Stun, knockup/airborne, or death overrides.</li>
 * </ol>
 */
public final class LayeredAnimator {
    public static final int L1_LOCOMOTION = 1;
    public static final int L2_AIM_ADDITIVE = 2;
    public static final int L3_UPPER_SKILL = 3;
    public static final int L4_FULL_SKILL = 4;
    public static final int L5_FORCED_STATE = 5;

    public static final double DEFAULT_L3_FADE_IN_MS = 60.0;
    public static final double DEFAULT_L3_FADE_OUT_MS = 100.0;
    public static final double DEFAULT_L4_FADE_IN_MS = 80.0;
    public static final double DEFAULT_L4_FADE_OUT_MS = 140.0;
    private static final double HIT_RECOIL_DURATION_MS = 220.0;
    private static final double LANDING_ABSORB_MS = 180.0;
    private static final double COMBAT_READY_WINDOW_MS = 2600.0;

    /** Per-frame kinematic inputs supplied by the renderer or gameplay adapter. */
    public record LocomotionInput(
            double ageMs,
            float walkPhase,
            float walkSpeed,
            float forwardRatio,
            float strafeRatio,
            float headPitchRad,
            float headYawRad,
            boolean airborne,
            boolean crouching,
            boolean dead,
            boolean aiming
    ) {
        public LocomotionInput(double ageMs, float walkPhase, float walkSpeed,
                               float headPitchRad, float headYawRad,
                               boolean airborne, boolean crouching, boolean dead) {
            this(ageMs, walkPhase, walkSpeed, 1.0F, 0.0F, headPitchRad, headYawRad, airborne, crouching, dead, false);
        }

        public static final LocomotionInput REST = new LocomotionInput(0, 0, 0, 1.0F, 0.0F, 0, 0, false, false, false, false);
    }

    /** Active dynamic weapon trail presentation state driven by {@code TRAIL_ON} / {@code TRAIL_OFF} notifies. */
    public static final class WeaponTrailState {
        public boolean active;
        public int coreRgb = 0xFFF3C4;
        public int rimRgb = 0xFF6A1A;
        public float width = 1.0F;
        public double startedMs = -1.0;

        public void reset() {
            active = false;
            startedMs = -1.0;
        }
    }

    /** Optional observer invoked once per {@link AnimationNotify} edge trigger during clip playback. */
    @FunctionalInterface
    public interface NotifyListener {
        void onNotify(AnimationClip clip, AnimationNotify notify, double nowMs);
    }

    /** Forced state categories evaluated on L5. */
    public enum ForcedState {
        NONE,
        STUN,
        KNOCKUP,
        DEATH
    }

    private static final class ClipSlot {
        AnimationClip clip;
        BoneMask maskOverride;
        double startMs;
        double logicFreeAtMs;
        double timeScale = 1.0;
        double fadeInMs;
        double fadeOutMs;
        double cancelAtMs = -1.0;
        double lastEvalClipMs = -1.0;
        int serial;
        int defaultCoreRgb = 0xFFF3C4;
        int defaultRimRgb = 0xFF6A1A;
        boolean trailArmed;
        final Map<String, BoneTransform> fromPoseSnapshot = new HashMap<>();

        boolean active() { return clip != null; }

        void clear() {
            clip = null;
            maskOverride = null;
            logicFreeAtMs = 0.0;
            cancelAtMs = -1.0;
            lastEvalClipMs = -1.0;
            trailArmed = false;
            fromPoseSnapshot.clear();
        }
    }

    private final RigSkeleton.Archetype archetype;
    private String heroId = "";
    private final ClipSlot l3Slot = new ClipSlot();
    private final ClipSlot l4Slot = new ClipSlot();
    private final WeaponTrailState weaponTrail = new WeaponTrailState();
    private double lastCombatMs = -10_000.0;
    private float smoothedSpeed;
    private float startStopLean;

    // L2 directional hit-recoil additive state
    private double recoilStartMs = -10_000.0;
    private float recoilDx;
    private float recoilDz;
    private float recoilStrength;

    // L1 landing knee-absorption detector
    private boolean wasAirborne;
    private double landedAtMs = -10_000.0;

    // L5 forced state
    private ForcedState forcedState = ForcedState.NONE;
    private double forcedStartMs = -10_000.0;
    private double forcedUntilMs = -10_000.0;

    // Reusable per-frame evaluation scratch buffers (zero steady-state garbage)
    private final Map<String, BoneTransform.Mutable> accum = new LinkedHashMap<>();
    private final Map<String, BoneTransform> layerSample = new HashMap<>();
    private final Map<String, BoneTransform> finalPose = new LinkedHashMap<>();
    private final Map<String, BoneTransform> finalPoseView = Collections.unmodifiableMap(finalPose);

    private NotifyListener notifyListener;
    private double lastEvaluatedMs = -1.0;

    public LayeredAnimator(RigSkeleton.Archetype archetype) {
        this.archetype = archetype != null ? archetype : RigSkeleton.Archetype.HUMANOID;
    }

    public RigSkeleton.Archetype archetype() { return archetype; }
    public void setHero(String hero) { if (hero != null && !hero.isEmpty()) this.heroId = hero; }
    public String hero() { return heroId; }
    public WeaponTrailState weaponTrail() { return weaponTrail; }
    public void setNotifyListener(NotifyListener listener) { this.notifyListener = listener; }

    /**
     * Starts playing {@code clip} on its authored layer (L3 or L4) synchronized to {@code startMs}.
     *
     * @param clip            loaded animation clip
     * @param startMs         playback origin in the actor's millisecond timeline
     * @param targetDurationMs desired playback duration in ms (if &gt; 0, scales clip playback speed to fit; &lt;= 0 uses authored duration)
     * @param serial          action serial identifier for clean cancel matching
     * @param defaultCoreRgb  fallback inner core trail RGB color if a TRAIL_ON notify omits one
     * @param defaultRimRgb   fallback outer rim trail RGB color if a TRAIL_ON notify omits one
     */
    public void playClip(AnimationClip clip, double startMs, double targetDurationMs, int serial,
                         int defaultCoreRgb, int defaultRimRgb) {
        playClip(clip, null, startMs, targetDurationMs, serial, defaultCoreRgb, defaultRimRgb);
    }

    public void playClip(AnimationClip clip, BoneMask maskOverride, double startMs, double targetDurationMs,
                         int serial, int defaultCoreRgb, int defaultRimRgb) {
        playClip(clip, maskOverride, startMs, targetDurationMs, startMs, serial, defaultCoreRgb, defaultRimRgb);
    }

    public void playClip(AnimationClip clip, BoneMask maskOverride, double startMs, double targetDurationMs,
                         double logicFreeAtMs, int serial, int defaultCoreRgb, int defaultRimRgb) {
        if (clip == null) return;
        int targetLayer = clip.layer() == L3_UPPER_SKILL ? L3_UPPER_SKILL : L4_FULL_SKILL;
        ClipSlot slot = targetLayer == L3_UPPER_SKILL ? l3Slot : l4Slot;
        // If replacing an active action clip (AA -> Skill, Skill -> AA, Combo 1 -> Combo 2),
        // snapshot the live blended pose so fade-in bridges directly without snapping to idle!
        slot.fromPoseSnapshot.clear();
        if ((slot.active() || l3Slot.active() || l4Slot.active()) && !finalPose.isEmpty()) {
            slot.fromPoseSnapshot.putAll(finalPose);
        }
        if (slot.trailArmed) weaponTrail.reset();
        lastCombatMs = Math.max(lastCombatMs, startMs + Math.max(clip.durationMs(), targetDurationMs));
        slot.clip = clip;
        slot.maskOverride = maskOverride;
        slot.startMs = startMs;
        slot.logicFreeAtMs = Math.max(startMs, logicFreeAtMs);
        slot.timeScale = targetDurationMs > 1.0 ? (clip.durationMs() / targetDurationMs) : 1.0;
        slot.fadeInMs = targetLayer == L3_UPPER_SKILL ? DEFAULT_L3_FADE_IN_MS : DEFAULT_L4_FADE_IN_MS;
        slot.fadeOutMs = targetLayer == L3_UPPER_SKILL ? DEFAULT_L3_FADE_OUT_MS : DEFAULT_L4_FADE_OUT_MS;
        slot.cancelAtMs = -1.0;
        slot.lastEvalClipMs = -1.0;
        slot.serial = serial;
        slot.defaultCoreRgb = defaultCoreRgb & 0x00FFFFFF;
        slot.defaultRimRgb = defaultRimRgb & 0x00FFFFFF;
        slot.trailArmed = false;
    }

    /**
     * Smoothly cancels any active non-looping skill clip whose hard {@code logicRecoveryMs} lock
     * has finished (blending back to L1 over {@code 120ms} on L4 or {@code 100ms} on L3).
     */
    public void cancelForMovement(double nowMs) {
        if (canMovementCancel(l4Slot, nowMs)) beginCancel(l4Slot, nowMs, DEFAULT_L4_FADE_OUT_MS);
        if (canMovementCancel(l3Slot, nowMs)) beginCancel(l3Slot, nowMs, DEFAULT_L3_FADE_OUT_MS);
    }

    private static boolean canMovementCancel(ClipSlot slot, double nowMs) {
        return slot.active() && !slot.clip.loop() && slot.cancelAtMs < 0.0 && nowMs >= slot.logicFreeAtMs;
    }

    /** Returns true if an active (uncancelled) L3 or L4 clip is currently running for {@code serial}. */
    public boolean isPlayingSerial(int serial) {
        if (serial == 0) return false;
        return (l4Slot.active() && l4Slot.cancelAtMs < 0.0 && l4Slot.serial == serial)
                || (l3Slot.active() && l3Slot.cancelAtMs < 0.0 && l3Slot.serial == serial);
    }

    /** Returns true if an active (uncancelled) L3 or L4 clip matches {@code clipId}. */
    public boolean isPlayingClip(String clipId) {
        if (clipId == null || clipId.isEmpty()) return false;
        return (l4Slot.active() && l4Slot.cancelAtMs < 0.0 && clipId.equals(l4Slot.clip.id()))
                || (l3Slot.active() && l3Slot.cancelAtMs < 0.0 && clipId.equals(l3Slot.clip.id()));
    }

    /**
     * Gently aligns an active clip for {@code serial} toward {@code expectedClipMs} on server
     * release ({@code CUE_CAST}) if network jitter caused significant drift.
     */
    public void resyncSerial(int serial, double nowMs, double expectedClipMs) {
        if (serial == 0) return;
        ClipSlot slot = (l4Slot.active() && l4Slot.serial == serial) ? l4Slot
                : (l3Slot.active() && l3Slot.serial == serial) ? l3Slot : null;
        if (slot == null || slot.cancelAtMs >= 0.0 || slot.clip.loop()) return;
        double currentClipMs = Math.max(0.0, (nowMs - slot.startMs) * slot.timeScale);
        if (Math.abs(currentClipMs - expectedClipMs) > 65.0) {
            slot.startMs = nowMs - (expectedClipMs / Math.max(1.0e-4, slot.timeScale));
        }
    }

    /** Smoothly fades out a specific clip (e.g. sustained parry guard) by its ID. */
    public void stopClip(String clipId, double nowMs, double fadeOutMs) {
        if (clipId == null || clipId.isEmpty()) return;
        if (l4Slot.active() && clipId.equals(l4Slot.clip.id())) beginCancel(l4Slot, nowMs, fadeOutMs);
        if (l3Slot.active() && clipId.equals(l3Slot.clip.id())) beginCancel(l3Slot, nowMs, fadeOutMs);
    }

    /** Cancels matching serial (or all if {@code serial == 0}) with smooth fade-out. */
    public void cancelSerial(int serial, double nowMs) {
        if (l4Slot.active() && (serial == 0 || l4Slot.serial == serial)) {
            beginCancel(l4Slot, nowMs, DEFAULT_L4_FADE_OUT_MS);
        }
        if (l3Slot.active() && (serial == 0 || l3Slot.serial == serial)) {
            beginCancel(l3Slot, nowMs, DEFAULT_L3_FADE_OUT_MS);
        }
    }

    private void beginCancel(ClipSlot slot, double nowMs, double fadeOutMs) {
        if (!slot.active()) return;
        if (slot.cancelAtMs < 0.0) {
            slot.cancelAtMs = nowMs;
            slot.fadeOutMs = fadeOutMs;
        }
        if (slot.trailArmed) {
            weaponTrail.reset();
            slot.trailArmed = false;
        }
    }

    /** Triggers a directional L2 additive hit-recoil flinch away from the hit vector {@code (localDx, localDz)}. */
    public void triggerHitRecoil(float localDx, float localDz, float strength, double nowMs) {
        this.lastCombatMs = Math.max(this.lastCombatMs, nowMs);
        float len = (float) Math.hypot(localDx, localDz);
        if (len > 1.0e-4F) {
            this.recoilDx = localDx / len;
            this.recoilDz = localDz / len;
        } else {
            this.recoilDx = 0.0F;
            this.recoilDz = 1.0F;
        }
        this.recoilStrength = Math.clamp(strength, 0.25F, 1.5F);
        this.recoilStartMs = nowMs;
    }

    /** Sets an L5 forced override state (stun, knockup, death) for {@code durationMs}. */
    public void setForcedState(ForcedState state, double nowMs, double durationMs) {
        this.forcedState = state != null ? state : ForcedState.NONE;
        this.forcedStartMs = nowMs;
        this.forcedUntilMs = durationMs > 0.0 ? nowMs + durationMs : Double.POSITIVE_INFINITY;
        if (this.forcedState != ForcedState.NONE) {
            weaponTrail.reset();
        }
    }

    public void clearForcedState() {
        this.forcedState = ForcedState.NONE;
        this.forcedUntilMs = -10_000.0;
    }

    public boolean hasActiveSkillClip() {
        return l4Slot.active() || l3Slot.active();
    }

    public String activeClipId() {
        if (l4Slot.active()) return l4Slot.clip.id();
        if (l3Slot.active()) return l3Slot.clip.id();
        return "";
    }

    public double lastEvaluatedMs() { return lastEvaluatedMs; }

    public void resetAll() {
        l3Slot.clear();
        l4Slot.clear();
        weaponTrail.reset();
        recoilStartMs = -10_000.0;
        clearForcedState();
        accum.clear();
        finalPose.clear();
    }

    /**
     * Evaluates all 5 priority layers at {@code nowMs} and returns the final per-bone local TRS map.
     */
    public Map<String, BoneTransform> evaluate(double nowMs, LocomotionInput loco) {
        LocomotionInput in = loco != null ? loco : LocomotionInput.REST;
        lastEvaluatedMs = nowMs;

        // Track landing transitions for knee-absorbing L1 cushion.
        if (wasAirborne && !in.airborne()) {
            landedAtMs = nowMs;
        }
        wasAirborne = in.airborne();

        for (var m : accum.values()) m.reset();

        // === L1: Procedural Multi-Joint Locomotion ===
        if (archetype == RigSkeleton.Archetype.ARACHNID) {
            evaluateArachnidL1(nowMs, in);
        } else {
            evaluateHumanoidL1(nowMs, in);
        }

        // === L2: Aim, Breathing & Directional Hit-Recoil Additive ===
        evaluateL2Additive(nowMs, in);

        // === L3: Upper-Body / Masked Skill Layer ===
        evaluateClipLayer(l3Slot, nowMs);

        // === L4: Full-Body Skill Layer (80ms in / 120ms out) ===
        evaluateClipLayer(l4Slot, nowMs);

        // === L5: Forced State Overrides (Stun / Knockup / Death) ===
        evaluateL5Forced(nowMs, in);

        // Freeze into immutable output map
        finalPose.clear();
        for (var entry : accum.entrySet()) {
            BoneTransform frozen = entry.getValue().freeze();
            if (!frozen.isIdentity()) {
                finalPose.put(entry.getKey(), frozen);
            }
        }
        return finalPoseView;
    }

    private BoneTransform.Mutable bone(String name) {
        return accum.computeIfAbsent(name, ignored -> new BoneTransform.Mutable());
    }

    private void evaluateHumanoidL1(double nowMs, LocomotionInput in) {
        float speed = Math.clamp(in.walkSpeed(), 0.0F, 1.0F);
        float fwd = Math.clamp(in.forwardRatio(), -1.0F, 1.0F);
        float strafe = Math.clamp(in.strafeRatio(), -1.0F, 1.0F);
        float backpedal = Math.max(0.0F, -fwd) * speed;
        // Backpedaling uses quicker, shorter steps; forward/strafe uses full athletic stride
        float phase = in.walkPhase() * (0.68F + backpedal * 0.22F);
        float tSec = (float) (in.ageMs() * 0.001);

        // Smooth start/stop acceleration lean (60~100ms start lean & stop inertia settle)
        float accelDelta = speed - smoothedSpeed;
        smoothedSpeed += accelDelta * 0.28F;
        startStopLean = Math.clamp(startStopLean * 0.82F + accelDelta * 0.85F, -0.22F, 0.24F);

        // 4-State Idle blend: Combat Ready (0..2.6s after action/hit or while aiming) <-> Relaxed Idle
        if (in.aiming()) lastCombatMs = Math.max(lastCombatMs, nowMs - (COMBAT_READY_WINDOW_MS - 600.0));
        double sinceCombat = nowMs - lastCombatMs;
        float combatReady = in.aiming() ? 1.0F
                : (sinceCombat >= 0.0 && sinceCombat < COMBAT_READY_WINDOW_MS)
                ? 1.0F - RigEasing.EASE_IN.evaluate((float) Math.clamp((sinceCombat - (COMBAT_READY_WINDOW_MS - 500.0)) / 500.0, 0.0, 1.0))
                : 0.0F;

        // Subtle breathing (~3.2s cycle, suppressed slightly in combat guard for silhouette clarity)
        float breath = (float) Math.sin(tSec * 1.96F);
        float idleWeight = Math.clamp(1.0F - speed * 1.05F, 0.0F, 1.0F);

        // Landing knee absorption cushion (0..1 bell curve over 180ms after touchdown)
        double landElapsed = nowMs - landedAtMs;
        float landPulse = (landElapsed >= 0.0 && landElapsed < LANDING_ABSORB_MS)
                ? (float) Math.sin((landElapsed / LANDING_ABSORB_MS) * Math.PI)
                : 0.0F;

        if (in.airborne()) {
            bone(RigSkeleton.PELVIS).ty -= 0.45F;
            bone(RigSkeleton.SPINE).rx += 0.14F;
            bone(RigSkeleton.THIGH_R).rx -= 0.52F;
            bone(RigSkeleton.SHIN_R).rx += 0.78F;
            bone(RigSkeleton.THIGH_L).rx += 0.28F;
            bone(RigSkeleton.SHIN_L).rx += 0.42F;
            bone(RigSkeleton.UPPER_ARM_R).rx -= 0.42F;
            bone(RigSkeleton.UPPER_ARM_R).rz += 0.22F;
            bone(RigSkeleton.FOREARM_R).rx -= 0.52F;
            bone(RigSkeleton.UPPER_ARM_L).rx -= 0.38F;
            bone(RigSkeleton.UPPER_ARM_L).rz -= 0.22F;
            bone(RigSkeleton.FOREARM_L).rx -= 0.58F;
            return;
        }

        // Gait cycle (Diagram 2): sin(phase) = ±1 is wide contact/plant (pelvis LOWEST),
        // cos(phase) = ±1 is mid-stance pass-through (swing knee HIGHEST, pelvis HIGHEST)!
        float strideDir = fwd < -0.25F ? -1.0F : 1.0F;
        float sinR = (float) Math.sin(phase) * strideDir;
        float cosR = (float) Math.cos(phase);
        float sinL = -sinR;
        float cosL = -cosR;
        float stepDoubleWave = (float) Math.cos(phase * 2.0F); // +1 at pass-through, -1 at wide contact!

        float rightPassLift = Math.max(0.0F, -cosR);
        float leftPassLift = Math.max(0.0F, -cosL);
        float rightPlant = Math.max(0.0F, sinR);
        float leftPlant = Math.max(0.0F, sinL);

        float crouchKnee = (in.crouching() ? 0.48F : 0.0F) + backpedal * 0.26F;
        float crouchHip = (in.crouching() ? -0.34F : 0.0F) - backpedal * 0.18F;
        float landKnee = landPulse * 0.54F;

        boolean aatroxStyle = "wither_skeleton".equals(heroId);
        boolean asheStyle = "stray".equals(heroId);

        // Pelvis: authentic contact drop + pass-through rise + lateral weight shift + strafe hip-open!
        float vertAmp = aatroxStyle ? 0.92F : (asheStyle ? 0.68F : 0.60F);
        float runSink = speed * (aatroxStyle ? 0.95F : 0.58F) + backpedal * 0.55F;
        float idleSink = idleWeight * (aatroxStyle ? (0.55F + 0.55F * combatReady) : (0.22F + 0.48F * combatReady));
        BoneTransform.Mutable pelvis = bone(RigSkeleton.PELVIS);
        pelvis.ty += (in.crouching() ? 1.85F : 0.0F) + idleSink + runSink + landPulse * 1.65F - stepDoubleWave * speed * vertAmp;
        pelvis.tx += sinR * speed * (aatroxStyle ? 0.55F : 0.38F) + strafe * speed * 0.45F;
        pelvis.ry += sinR * speed * (aatroxStyle ? 0.28F : asheStyle ? 0.20F : 0.16F) - strafe * speed * 0.32F;
        pelvis.rz += sinR * speed * (aatroxStyle ? 0.095F : 0.055F) + strafe * speed * 0.08F;

        // Spine & Chest: lagged counter-twist, forward athletic lean (or upright/guarded on backpedal) & start/stop inertia
        float fwdLean = (fwd >= -0.1F ? 1.0F : 0.35F) * speed;
        BoneTransform.Mutable spine = bone(RigSkeleton.SPINE);
        spine.rx += fwdLean * (aatroxStyle ? 0.22F : asheStyle ? 0.17F : 0.14F)
                + startStopLean * 0.45F
                + idleWeight * (aatroxStyle ? 0.09F + 0.06F * combatReady : asheStyle ? 0.05F + 0.07F * combatReady : 0.02F)
                + (in.crouching() ? 0.24F : 0.0F) + landPulse * 0.14F + breath * 0.018F * idleWeight;
        spine.ry += -sinR * speed * (aatroxStyle ? 0.20F : 0.14F) + strafe * speed * 0.16F;
        spine.rz += -strafe * speed * 0.06F;

        BoneTransform.Mutable chest = bone(RigSkeleton.CHEST);
        chest.rx += fwdLean * (aatroxStyle ? 0.14F : asheStyle ? 0.11F : 0.08F)
                + startStopLean * 0.35F + breath * 0.026F * idleWeight * (1.0F - 0.35F * combatReady);
        if (aatroxStyle) {
            // Warlord chest: right shoulder angled back in relaxed/stride, squared-open in 2H combat guard
            float idleChestYaw = -0.24F * (1.0F - combatReady) - 0.14F * combatReady;
            chest.ry += idleChestYaw * idleWeight + (-0.20F - sinR * 0.26F + strafe * 0.16F) * speed;
            chest.rz += -sinR * speed * 0.085F;
        } else if (asheStyle) {
            // Real-world / LOL Ashe archer chest: left bow-shoulder leads forward (-ry turns left shoulder forward!)
            float archerTurn = -0.26F * (1.0F - combatReady) - 0.42F * combatReady;
            chest.ry += archerTurn * idleWeight + (-0.28F - sinR * 0.15F + strafe * 0.18F) * speed;
            chest.rz += -sinR * speed * 0.05F;
        } else {
            chest.ry += -sinR * speed * 0.14F + strafe * speed * 0.14F;
            chest.rz += -sinR * speed * 0.03F;
        }

        // Legs: full 60Hz stride swing, real multi-joint knee flexion, plant cushion, and lateral strafe step!
        float strideScale = 1.0F - backpedal * 0.32F - Math.abs(strafe) * speed * 0.18F;
        float thighAmp = (aatroxStyle ? 1.04F : asheStyle ? 0.96F : 0.88F) * strideScale;
        float shinAmp = aatroxStyle ? 1.24F : (asheStyle ? 1.18F : 0.96F);

        // Idle staggered combat-ready footwork (front-left lead foot, bent knees!)
        float idleSplit = idleWeight * (0.06F + 0.20F * combatReady);
        float idleKnee = idleWeight * (aatroxStyle ? (0.18F + 0.16F * combatReady) : (0.14F + 0.18F * combatReady));

        BoneTransform.Mutable thighR = bone(RigSkeleton.THIGH_R);
        thighR.rx += sinR * speed * thighAmp + crouchHip - landKnee * 0.55F + idleSplit - idleKnee * 0.45F;
        thighR.rz += idleWeight * (aatroxStyle ? 0.10F : 0.05F) + Math.max(0.0F, strafe) * rightPassLift * speed * 0.42F + strafe * speed * 0.14F;
        BoneTransform.Mutable shinR = bone(RigSkeleton.SHIN_R);
        shinR.rx += (rightPassLift * shinAmp + rightPlant * 0.28F) * speed + crouchKnee + landKnee + idleKnee;
        BoneTransform.Mutable footR = bone(RigSkeleton.FOOT_R);
        footR.rx += (-rightPassLift * 0.38F + rightPlant * 0.14F) * speed - landKnee * 0.35F - idleKnee * 0.35F;

        BoneTransform.Mutable thighL = bone(RigSkeleton.THIGH_L);
        thighL.rx += sinL * speed * thighAmp + crouchHip - landKnee * 0.55F - idleSplit - idleKnee * 0.55F;
        thighL.rz += -idleWeight * (aatroxStyle ? 0.10F : 0.05F) - Math.max(0.0F, -strafe) * leftPassLift * speed * 0.42F + strafe * speed * 0.14F;
        BoneTransform.Mutable shinL = bone(RigSkeleton.SHIN_L);
        shinL.rx += (leftPassLift * shinAmp + leftPlant * 0.28F) * speed + crouchKnee + landKnee + idleKnee;
        BoneTransform.Mutable footL = bone(RigSkeleton.FOOT_L);
        footL.rx += (-leftPassLift * 0.38F + leftPlant * 0.14F) * speed - landKnee * 0.35F - idleKnee * 0.35F;

        // Hero-specific Weapon & Arm Carriage (4-State Idle + Stride)
        BoneTransform.Mutable uArmR = bone(RigSkeleton.UPPER_ARM_R);
        BoneTransform.Mutable fArmR = bone(RigSkeleton.FOREARM_R);
        BoneTransform.Mutable handR = bone(RigSkeleton.HAND_R);
        BoneTransform.Mutable uArmL = bone(RigSkeleton.UPPER_ARM_L);
        BoneTransform.Mutable fArmL = bone(RigSkeleton.FOREARM_L);
        BoneTransform.Mutable handL = bone(RigSkeleton.HAND_L);

        if (aatroxStyle) {
            // Wither Skeleton:
            // - Relaxed Idle: greatsword angled low & trailing backward behind right hip (totalRx ≈ +1.15 rad = +66 deg back-down!)
            // - Combat Ready Guard (Diagram 10 Mid-Left): diagonal 2H guard across right chest/shoulder (totalRx ≈ -0.62 rad = 35 deg up-forward, never blocking face!)
            // - Walk/Stride (LOL Aatrox): greatsword swept back-and-outward trailing behind right hip (totalRx ≈ +1.36 rad = +78 deg trailing!) while left arm pumps!
            float relaxIdle = idleWeight * (1.0F - combatReady);
            float guardIdle = idleWeight * combatReady;

            uArmR.rx += 0.52F * relaxIdle + (-0.44F) * guardIdle + (0.64F + sinR * 0.22F - startStopLean * 0.35F) * speed;
            uArmR.ry += 0.18F * relaxIdle + (-0.28F) * guardIdle + 0.22F * speed;
            uArmR.rz += 0.30F * relaxIdle + 0.18F * guardIdle + (0.38F + 0.06F * Math.abs(sinR)) * speed + breath * 0.03F * idleWeight;
            fArmR.rx += 0.08F * relaxIdle + (-0.36F) * guardIdle + (0.12F - 0.08F * Math.max(0.0F, -sinR)) * speed;
            handR.rx += 0.54F * relaxIdle + 0.18F * guardIdle + 0.60F * speed;
            handR.rz += 0.14F * relaxIdle + (-0.16F) * guardIdle + 0.16F * speed;

            // Left arm: grips greatsword hilt across chest in 2H Combat Guard; pumps powerfully with bent elbow while striding!
            uArmL.rx += (-0.22F) * relaxIdle + (-0.66F) * guardIdle + (-0.28F - sinL * 0.84F) * speed;
            uArmL.ry += 0.08F * relaxIdle + 0.56F * guardIdle + 0.16F * speed;
            uArmL.rz += (-0.20F) * relaxIdle + 0.10F * guardIdle + (-0.22F) * speed - breath * 0.03F * idleWeight;
            fArmL.rx += (-0.42F) * relaxIdle + (-0.48F) * guardIdle - (0.68F + Math.max(0.0F, -sinL) * 0.42F) * speed - landPulse * 0.22F;
        } else if (asheStyle) {
            // Stray (Real-World Archery & LOL Ashe):
            // - LEFT ARM holds the frost bow! Held forward-side with bent elbow & ~36 deg outward diagonal archer cant while walking & relaxed,
            //   so the full curved frost bow silhouette reads clearly outside her body!
            // - RIGHT ARM is the free drawing hand: poised near bowstring in Combat Guard, swinging dynamically with bent elbow while running!
            float relaxIdle = idleWeight * (1.0F - combatReady);
            float guardIdle = idleWeight * combatReady;

            uArmL.rx += (-0.48F) * relaxIdle + (-0.86F) * guardIdle + (-0.58F + sinL * 0.24F) * speed;
            uArmL.ry += 0.14F * relaxIdle + 0.20F * guardIdle + 0.16F * speed;
            uArmL.rz += (-0.22F) * relaxIdle + (-0.12F) * guardIdle + (-0.24F) * speed - breath * 0.025F * idleWeight;
            fArmL.rx += (-0.44F) * relaxIdle + (-0.28F) * guardIdle + (-0.48F - 0.12F * Math.abs(sinL)) * speed;
            fArmL.ry += 0.12F * relaxIdle + 0.08F * guardIdle + 0.14F * speed;
            handL.rx += (-0.18F) * relaxIdle + (-0.06F) * guardIdle + (-0.22F) * speed;
            handL.rz += (-0.56F) * relaxIdle + (-0.32F) * guardIdle + (-0.58F) * speed;

            // Right (string-drawing) arm: poised by string in Combat Guard, athletic bent-elbow counterbalance swing while running!
            uArmR.rx += (-0.12F) * relaxIdle + (-0.72F) * guardIdle + (-0.10F - sinR * 0.84F) * speed;
            uArmR.ry += (-0.08F) * relaxIdle + (-0.34F) * guardIdle + (-0.08F) * speed;
            uArmR.rz += 0.14F * relaxIdle + 0.14F * guardIdle + 0.16F * speed + breath * 0.025F * idleWeight;
            fArmR.rx += (-0.36F) * relaxIdle + (-0.84F) * guardIdle - (0.66F + Math.max(0.0F, -sinR) * 0.42F) * speed - landPulse * 0.20F;
        } else {
            uArmR.rx += -sinR * speed * 0.72F - 0.06F * idleWeight;
            uArmR.rz += (0.05F + breath * 0.028F) * idleWeight + speed * 0.06F;
            fArmR.rx += -(0.14F + (0.48F + Math.max(0.0F, -sinR) * 0.45F) * speed + landPulse * 0.22F);

            uArmL.rx += -sinL * speed * 0.72F - 0.06F * idleWeight;
            uArmL.rz += -(0.05F + breath * 0.028F) * idleWeight - speed * 0.06F;
            fArmL.rx += -(0.14F + (0.48F + Math.max(0.0F, -sinL) * 0.45F) * speed + landPulse * 0.22F);
        }
    }

    private void evaluateArachnidL1(double nowMs, LocomotionInput in) {
        float speed = Math.clamp(in.walkSpeed(), 0.0F, 1.0F);
        float strafe = Math.clamp(in.strafeRatio(), -1.0F, 1.0F);
        float gait = in.walkPhase() * 0.86F;
        float tSec = (float) (in.ageMs() * 0.001);
        float breath = (float) Math.sin(tSec * 2.4F);
        float idleWeight = Math.clamp(1.0F - speed * 0.85F, 0.0F, 1.0F);

        // Low-slung arachnid stalk (Diagram 13 Row 1): thorax kept low, alternating tetrapod footsteps & poised abdomen
        BoneTransform.Mutable body = bone(RigSkeleton.BODY);
        body.ty += 0.45F * idleWeight + 0.25F * speed - (float) Math.cos(gait * 2.0F) * speed * 0.48F;
        body.tx += strafe * speed * 0.35F;
        body.rx += 0.12F * idleWeight + breath * 0.04F * idleWeight + (0.14F + (float) Math.sin(gait * 2.0F) * 0.065F) * speed;
        body.rz += (float) Math.sin(gait) * speed * 0.11F + strafe * speed * 0.08F;

        BoneTransform.Mutable abdomen = bone(RigSkeleton.ABDOMEN);
        abdomen.rx += 0.06F * idleWeight + breath * 0.065F + (float) Math.sin(gait * 2.0F - 0.6F) * speed * 0.10F;
        abdomen.ry += (float) Math.sin(gait - 0.5F) * speed * 0.16F - strafe * speed * 0.14F;

        BoneTransform.Mutable jawR = bone(RigSkeleton.JAW_R);
        jawR.ry -= 0.10F + Math.abs(breath) * 0.10F + speed * 0.06F;
        BoneTransform.Mutable jawL = bone(RigSkeleton.JAW_L);
        jawL.ry += 0.10F + Math.abs(breath) * 0.10F + speed * 0.06F;

        // 8-leg alternating tetrapod gait (legs 0,2 paired opposite 1,3) with crisp 2-segment lift & lateral strafe reach
        for (int i = 0; i < 4; i++) {
            float phaseL = gait + (i % 2) * (float) Math.PI + i * 0.32F;
            float phaseR = phaseL + (float) Math.PI;
            float liftL = Math.max(0.0F, (float) Math.sin(phaseL + 1.5707964F)) * speed;
            float liftR = Math.max(0.0F, (float) Math.sin(phaseR + 1.5707964F)) * speed;

            BoneTransform.Mutable legL = bone("leg_left_" + i);
            legL.ry += (float) Math.sin(phaseL) * speed * 0.44F;
            legL.rz -= liftL * 0.46F + 0.06F * idleWeight + Math.max(0.0F, -strafe) * liftL * 0.22F;
            BoneTransform.Mutable kneeL = bone("knee_left_" + i);
            kneeL.rz += liftL * 0.40F + 0.08F * idleWeight;

            BoneTransform.Mutable legR = bone("leg_right_" + i);
            legR.ry += (float) Math.sin(phaseR) * speed * 0.44F;
            legR.rz += liftR * 0.46F + 0.06F * idleWeight + Math.max(0.0F, strafe) * liftR * 0.22F;
            BoneTransform.Mutable kneeR = bone("knee_right_" + i);
            kneeR.rz -= liftR * 0.40F + 0.08F * idleWeight;
        }
    }

    private void evaluateL2Additive(double nowMs, LocomotionInput in) {
        // Head & chest smooth aim tracking
        float pitch = Math.clamp(in.headPitchRad(), -1.15F, 1.15F);
        float yaw = Math.clamp(in.headYawRad(), -1.35F, 1.35F);

        if (archetype == RigSkeleton.Archetype.ARACHNID) {
            BoneTransform.Mutable head = bone(RigSkeleton.HEAD);
            head.rx += pitch * 0.45F;
            head.ry += yaw * 0.65F;
        } else {
            BoneTransform.Mutable head = bone(RigSkeleton.HEAD);
            head.rx += pitch * 0.78F;
            head.ry += yaw * 0.72F;
            BoneTransform.Mutable chest = bone(RigSkeleton.CHEST);
            chest.rx += pitch * 0.16F;
            chest.ry += yaw * 0.20F;
        }

        // Directional hit-recoil additive flinch!
        double recoilAge = nowMs - recoilStartMs;
        if (recoilAge >= 0.0 && recoilAge < HIT_RECOIL_DURATION_MS) {
            float p = (float) (recoilAge / HIT_RECOIL_DURATION_MS);
            // Sharp punch-in over first 22%, damped spring recovery over remaining 78%
            float impulse = p < 0.22F
                    ? RigEasing.SNAP_OUT.evaluate(p / 0.22F)
                    : (1.0F - RigEasing.EASE_OUT.evaluate((p - 0.22F) / 0.78F));
            float amp = impulse * recoilStrength;
            if (archetype == RigSkeleton.Archetype.ARACHNID) {
                BoneTransform.Mutable body = bone(RigSkeleton.BODY);
                body.rx += -recoilDz * 0.18F * amp;
                body.rz += recoilDx * 0.22F * amp;
                BoneTransform.Mutable abdomen = bone(RigSkeleton.ABDOMEN);
                abdomen.rx += recoilDz * 0.15F * amp;
            } else {
                BoneTransform.Mutable spine = bone(RigSkeleton.SPINE);
                spine.rx += -recoilDz * 0.22F * amp;
                spine.rz += recoilDx * 0.18F * amp;
                BoneTransform.Mutable chest = bone(RigSkeleton.CHEST);
                chest.rx += -recoilDz * 0.24F * amp;
                chest.ry += recoilDx * 0.28F * amp;
                BoneTransform.Mutable head = bone(RigSkeleton.HEAD);
                head.rx += -recoilDz * 0.30F * amp;
                head.rz += recoilDx * 0.20F * amp;
                BoneTransform.Mutable uArmR = bone(RigSkeleton.UPPER_ARM_R);
                uArmR.rz += 0.18F * amp;
                BoneTransform.Mutable uArmL = bone(RigSkeleton.UPPER_ARM_L);
                uArmL.rz -= 0.18F * amp;
            }
        }
    }

    private void evaluateClipLayer(ClipSlot slot, double nowMs) {
        if (!slot.active()) return;
        AnimationClip clip = slot.clip;
        double elapsedRealMs = Math.max(0.0, nowMs - slot.startMs);
        double clipMs = elapsedRealMs * slot.timeScale;
        double scaledDurationMs = clip.durationMs() / Math.max(1.0e-4, slot.timeScale);

        // Fade-in progress (0..1)
        boolean bridgingFromAction = !slot.fromPoseSnapshot.isEmpty() && slot.fadeInMs > 1.0 && elapsedRealMs < slot.fadeInMs;
        float fadeInAlpha = (slot.fadeInMs > 1.0 && elapsedRealMs < slot.fadeInMs)
                ? RigEasing.EASE_OUT.evaluate((float) (elapsedRealMs / slot.fadeInMs))
                : 1.0F;
        // When bridging directly from a prior active clip (AA -> Skill / Skill -> AA), keep full layer weight
        // and interpolate fromPoseSnapshot -> target so the weapon NEVER dips back to L1 idle for a single frame!
        float weight = bridgingFromAction ? 1.0F : fadeInAlpha;

        double cancelElapsed = -1.0;
        if (slot.cancelAtMs >= 0.0) {
            cancelElapsed = nowMs - slot.cancelAtMs;
            if (cancelElapsed >= slot.fadeOutMs) {
                slot.clear();
                return;
            }
            float fadeOut = 1.0F - RigEasing.EASE_OUT.evaluate((float) (cancelElapsed / Math.max(1.0, slot.fadeOutMs)));
            weight *= fadeOut;
            // Freeze clip sampling time at the cancel point so blend-out is rock-steady.
            clipMs = Math.max(0.0, (slot.cancelAtMs - slot.startMs) * slot.timeScale);
        } else if (!clip.loop()) {
            double remainingReal = scaledDurationMs - elapsedRealMs;
            if (remainingReal <= 0.0) {
                fireNotifies(slot, clip.durationMs(), nowMs);
                if (slot.trailArmed) {
                    weaponTrail.reset();
                    slot.trailArmed = false;
                }
                slot.clear();
                return;
            }
            double naturalOut = Math.min(slot.fadeOutMs, scaledDurationMs * 0.28);
            if (naturalOut > 1.0 && remainingReal < naturalOut) {
                weight *= RigEasing.EASE_OUT.evaluate((float) (remainingReal / naturalOut));
            }
        }

        if (slot.cancelAtMs < 0.0) {
            fireNotifies(slot, clip.normalizeTime(clipMs), nowMs);
        }

        if (weight <= 1.0e-4F) return;

        layerSample.clear();
        clip.sample(clipMs, layerSample);
        BoneMask mask = slot.maskOverride != null ? slot.maskOverride : clip.mask();

        for (var entry : layerSample.entrySet()) {
            String boneName = entry.getKey();
            float boneWeight = weight * mask.weight(boneName);
            // Split-Exit Leg Hand-Off (Diagram 5 & §6): on L4 movement cancel, release lower-body legs 2x faster (~70ms)
            // so the support foot immediately pushes into L1 stride while upper body & weapon decelerate smoothly!
            if (cancelElapsed >= 0.0 && slot == l4Slot && BoneMask.LOWER_BODY.affects(boneName)) {
                double legOutMs = Math.max(45.0, slot.fadeOutMs * 0.50);
                float legFade = cancelElapsed >= legOutMs ? 0.0F
                        : (1.0F - RigEasing.EASE_OUT.evaluate((float) (cancelElapsed / legOutMs)));
                boneWeight = mask.weight(boneName) * fadeInAlpha * legFade;
            }
            if (boneWeight <= 1.0e-4F) continue;
            BoneTransform target = entry.getValue();
            if (bridgingFromAction) {
                BoneTransform prior = slot.fromPoseSnapshot.get(boneName);
                if (prior != null) {
                    target = BoneTransform.lerp(prior, target, fadeInAlpha);
                }
            }
            bone(boneName).blendWith(target, boneWeight);
        }
    }

    private void fireNotifies(ClipSlot slot, double currentClipMs, double nowMs) {
        AnimationClip clip = slot.clip;
        if (clip == null || clip.notifies().isEmpty()) {
            slot.lastEvalClipMs = currentClipMs;
            return;
        }
        double prevMs = slot.lastEvalClipMs;
        // Handle looping wraparound cleanly
        if (clip.loop() && prevMs > currentClipMs) {
            prevMs = -1.0;
        }
        // Advance watermark BEFORE invoking listeners to prevent re-entrant notify loops!
        slot.lastEvalClipMs = currentClipMs;
        for (AnimationNotify notify : clip.notifies()) {
            double t = notify.timeMs();
            if (t > prevMs && t <= currentClipMs) {
                handleNotify(slot, clip, notify, nowMs);
            }
        }
    }

    private void handleNotify(ClipSlot slot, AnimationClip clip, AnimationNotify notify, double nowMs) {
        switch (notify.type()) {
            case AnimationNotify.TRAIL_ON -> {
                weaponTrail.active = true;
                weaponTrail.coreRgb = notify.colorParam("core", slot.defaultCoreRgb);
                weaponTrail.rimRgb = notify.colorParam("rim", slot.defaultRimRgb);
                weaponTrail.width = notify.floatParam("width", 1.0F, 0.25F, 3.0F);
                weaponTrail.startedMs = nowMs;
                slot.trailArmed = true;
            }
            case AnimationNotify.TRAIL_OFF -> {
                weaponTrail.active = false;
                slot.trailArmed = false;
            }
            default -> { }
        }
        if (notifyListener != null) {
            notifyListener.onNotify(clip, notify, nowMs);
        }
    }

    private void evaluateL5Forced(double nowMs, LocomotionInput in) {
        ForcedState state = in.dead() ? ForcedState.DEATH : forcedState;
        if (state == ForcedState.NONE) return;
        if (state != ForcedState.DEATH && nowMs >= forcedUntilMs) {
            forcedState = ForcedState.NONE;
            return;
        }
        double elapsed = Math.max(0.0, nowMs - forcedStartMs);
        float w = RigEasing.EASE_OUT.evaluate((float) Math.min(1.0, elapsed / 90.0));
        float wobble = (float) Math.sin(nowMs * 0.018) * 0.14F;

        if (archetype == RigSkeleton.Archetype.ARACHNID) {
            switch (state) {
                case STUN -> {
                    bone(RigSkeleton.BODY).blendWith(BoneTransform.of(0, 1.2F, 0, 0.16F, wobble, wobble * 0.6F), w);
                    bone(RigSkeleton.HEAD).blendWith(BoneTransform.ofRotation(0.28F, -wobble * 1.4F, 0), w);
                }
                case KNOCKUP -> {
                    bone(RigSkeleton.BODY).blendWith(BoneTransform.of(0, -1.5F, 0, -0.45F, 0, wobble), w);
                    for (int i = 0; i < 4; i++) {
                        bone("leg_left_" + i).blendWith(BoneTransform.ofRotation(0, 0, 0.55F + wobble), w);
                        bone("leg_right_" + i).blendWith(BoneTransform.ofRotation(0, 0, -0.55F - wobble), w);
                    }
                }
                case DEATH -> {
                    bone(RigSkeleton.BODY).blendWith(BoneTransform.of(0, 3.0F, 0, 0.15F, 0, (float) Math.PI), w);
                }
                default -> { }
            }
            return;
        }

        switch (state) {
            case STUN -> {
                bone(RigSkeleton.PELVIS).blendWith(BoneTransform.of(0, 1.2F, 0, 0.08F, 0, 0), w);
                bone(RigSkeleton.SPINE).blendWith(BoneTransform.ofRotation(0.32F, wobble, wobble * 0.5F), w);
                bone(RigSkeleton.HEAD).blendWith(BoneTransform.ofRotation(0.38F, -wobble * 1.5F, wobble), w);
                bone(RigSkeleton.UPPER_ARM_R).blendWith(BoneTransform.ofRotation(-0.22F, 0, 0.35F), w);
                bone(RigSkeleton.FOREARM_R).blendWith(BoneTransform.ofRotation(-0.45F, 0, 0), w);
                bone(RigSkeleton.UPPER_ARM_L).blendWith(BoneTransform.ofRotation(-0.22F, 0, -0.35F), w);
                bone(RigSkeleton.FOREARM_L).blendWith(BoneTransform.ofRotation(-0.45F, 0, 0), w);
                bone(RigSkeleton.THIGH_R).blendWith(BoneTransform.ofRotation(-0.22F, 0, 0.08F), w);
                bone(RigSkeleton.SHIN_R).blendWith(BoneTransform.ofRotation(0.36F, 0, 0), w);
                bone(RigSkeleton.THIGH_L).blendWith(BoneTransform.ofRotation(-0.22F, 0, -0.08F), w);
                bone(RigSkeleton.SHIN_L).blendWith(BoneTransform.ofRotation(0.36F, 0, 0), w);
            }
            case KNOCKUP -> {
                bone(RigSkeleton.PELVIS).blendWith(BoneTransform.of(0, -1.0F, 0, -0.38F, 0, wobble * 0.8F), w);
                bone(RigSkeleton.SPINE).blendWith(BoneTransform.ofRotation(-0.26F, 0, 0), w);
                bone(RigSkeleton.UPPER_ARM_R).blendWith(BoneTransform.ofRotation(-2.2F, 0, 0.45F + wobble), w);
                bone(RigSkeleton.UPPER_ARM_L).blendWith(BoneTransform.ofRotation(-2.2F, 0, -0.45F - wobble), w);
                bone(RigSkeleton.THIGH_R).blendWith(BoneTransform.ofRotation(-0.55F, 0, 0.15F), w);
                bone(RigSkeleton.SHIN_R).blendWith(BoneTransform.ofRotation(0.85F, 0, 0), w);
                bone(RigSkeleton.THIGH_L).blendWith(BoneTransform.ofRotation(0.25F, 0, -0.15F), w);
                bone(RigSkeleton.SHIN_L).blendWith(BoneTransform.ofRotation(0.45F, 0, 0), w);
            }
            case DEATH -> {
                bone(RigSkeleton.PELVIS).blendWith(BoneTransform.of(0, 6.0F, 0, -1.42F, 0, 0), w);
                bone(RigSkeleton.UPPER_ARM_R).blendWith(BoneTransform.ofRotation(-0.4F, 0, 0.65F), w);
                bone(RigSkeleton.UPPER_ARM_L).blendWith(BoneTransform.ofRotation(-0.4F, 0, -0.65F), w);
            }
            default -> { }
        }
    }
}
