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
            boolean aiming,
            boolean specialA,
            boolean specialB,
            float specialProgress,
            float moveRatio
    ) {
        public LocomotionInput(double ageMs, float walkPhase, float walkSpeed,
                               float forwardRatio, float strafeRatio,
                               float headPitchRad, float headYawRad,
                               boolean airborne, boolean crouching, boolean dead, boolean aiming,
                               boolean specialA, boolean specialB, float specialProgress) {
            this(ageMs, walkPhase, walkSpeed, forwardRatio, strafeRatio, headPitchRad, headYawRad,
                    airborne, crouching, dead, aiming, specialA, specialB, specialProgress, 1F);
        }

        public LocomotionInput(double ageMs, float walkPhase, float walkSpeed,
                               float forwardRatio, float strafeRatio,
                               float headPitchRad, float headYawRad,
                               boolean airborne, boolean crouching, boolean dead, boolean aiming) {
            this(ageMs, walkPhase, walkSpeed, forwardRatio, strafeRatio, headPitchRad, headYawRad,
                    airborne, crouching, dead, aiming, false, false, 0.0F);
        }

        public LocomotionInput(double ageMs, float walkPhase, float walkSpeed,
                               float headPitchRad, float headYawRad,
                               boolean airborne, boolean crouching, boolean dead) {
            this(ageMs, walkPhase, walkSpeed, 1.0F, 0.0F, headPitchRad, headYawRad, airborne, crouching, dead, false, false, false, 0.0F);
        }

        public static final LocomotionInput REST = new LocomotionInput(0, 0, 0, 1.0F, 0.0F, 0, 0, false, false, false, false, false, false, 0.0F);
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
        BOUND_HANDS,
        DEATH
    }

    private static final class ClipSlot {
        AnimationClip clip;
        BoneMask maskOverride;
        double startMs;
        double logicFreeAtMs;
        double timeScale = 1.0;
        double strikeElapsedMs, strikeClipMs;

        double clipTime(double elapsed) {
            if (strikeElapsedMs <= 0) return elapsed * timeScale;
            return ActionProfile.mapTime(elapsed, strikeElapsedMs, clip.durationMs() / timeScale,
                    strikeClipMs, clip.durationMs());
        }
        double fadeInMs;
        double fadeOutMs;
        double cancelAtMs = -1.0;
        double lastEvalClipMs = -1.0;
        float sampledWeight;
        int serial;
        int defaultCoreRgb = 0xFFF3C4;
        int defaultRimRgb = 0xFF6A1A;
        boolean trailArmed;
        boolean holdLastFrame;
        final Map<String, BoneTransform> fromPoseSnapshot = new HashMap<>();

        boolean active() { return clip != null; }

        void clear() {
            clip = null;
            maskOverride = null;
            logicFreeAtMs = 0.0;
            cancelAtMs = -1.0;
            lastEvalClipMs = -1.0;
            sampledWeight = 0F;
            trailArmed = false;
            holdLastFrame = false;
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
    private float archerStep;
    private float frameSteps;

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
    private LocomotionInput lastInput;
    private final HeroGait gait = new HeroGait();

    /** Used by the native creature mesh layer, which shares this actor's motion clock. */
    public float gaitAmplitude(float speed) { return gait.amplitude(speed); }
    private boolean evaluating;
    private BoneTransform saddleMotion;
    private int lastActionSerial;
    private int deployedSerial;

    public LayeredAnimator(RigSkeleton.Archetype archetype) {
        this.archetype = archetype != null ? archetype : RigSkeleton.Archetype.HUMANOID;
    }

    public RigSkeleton.Archetype archetype() { return archetype; }
    public void setHero(String hero) {
        if (hero == null || hero.isEmpty() || hero.equals(heroId)) return;
        // Switching dragon form keeps its action playing. A new hero owns a fresh timeline.
        if (!heroId.isEmpty() && !(heroId.startsWith("ender_dragon") && hero.startsWith("ender_dragon"))) {
            resetAll();
        }
        lastInput = null;
        heroId = hero;
    }
    public void setSaddleMotion(BoneTransform motion) {
        if (!java.util.Objects.equals(saddleMotion, motion)) lastInput = null;
        saddleMotion = motion;
    }
    public String hero() { return heroId; }
    /** Remains true through blend-out so legacy recovery cannot suddenly replace the authored pose. */
    public boolean handlesAction(int serial) {
        return serial != 0 && (lastActionSerial == serial || isPlayingSerial(serial));
    }
    void markDeployed(int serial) { deployedSerial = serial; }
    boolean alreadyDeployed(int serial) { return serial != 0 && serial == deployedSerial; }
    void endChannel(int serial, double nowMs) {
        // Leave a completed channel's authored recovery intact, but interrupt it if its field ended early.
        if (l3Slot.active() && l3Slot.serial == serial && l3Slot.logicFreeAtMs > nowMs + 100.0)
            beginCancel(l3Slot, nowMs, DEFAULT_L3_FADE_OUT_MS);
        if (l4Slot.active() && l4Slot.serial == serial && l4Slot.logicFreeAtMs > nowMs + 100.0)
            beginCancel(l4Slot, nowMs, DEFAULT_L4_FADE_OUT_MS);
    }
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
        lastInput = null;
        int targetLayer = clip.layer() == L3_UPPER_SKILL ? L3_UPPER_SKILL : L4_FULL_SKILL;
        ClipSlot slot = targetLayer == L3_UPPER_SKILL ? l3Slot : l4Slot;
        // If replacing an active action clip (AA -> Skill, Skill -> AA, Combo 1 -> Combo 2),
        // snapshot the live blended pose so fade-in bridges directly without snapping to idle!
        slot.fromPoseSnapshot.clear();
        if ((slot.active() || l3Slot.active() || l4Slot.active()) && !finalPose.isEmpty()) {
            slot.fromPoseSnapshot.putAll(finalPose);
        }
        // A new action on the other layer can also replace a cancellable tail.
        var other = slot == l3Slot ? l4Slot : l3Slot;
        if (canMovementCancel(other, startMs)) beginCancel(other, startMs, 75);
        if (slot.trailArmed) weaponTrail.reset();
        lastCombatMs = Math.max(lastCombatMs, startMs + Math.max(clip.durationMs(), targetDurationMs));
        slot.clip = clip;
        slot.strikeElapsedMs = slot.strikeClipMs = 0;
        slot.sampledWeight = 0F;
        slot.holdLastFrame = clip.id().endsWith("_charge") && Double.isInfinite(logicFreeAtMs);
        slot.maskOverride = maskOverride;
        slot.startMs = startMs;
        slot.logicFreeAtMs = Math.max(startMs, logicFreeAtMs);
        slot.timeScale = targetDurationMs > 1.0 ? (clip.durationMs() / targetDurationMs) : 1.0;
        slot.fadeInMs = targetLayer == L3_UPPER_SKILL ? DEFAULT_L3_FADE_IN_MS : DEFAULT_L4_FADE_IN_MS;
        // Even a short cast needs to reach its pose before its contact notify fires.
        if (clip.profile() != null && !clip.profile().eventDriven())
            slot.fadeInMs = Math.min(slot.fadeInMs, clip.profile().contactMs() / slot.timeScale * .8);
        slot.fadeOutMs = targetLayer == L3_UPPER_SKILL ? DEFAULT_L3_FADE_OUT_MS : DEFAULT_L4_FADE_OUT_MS;
        slot.cancelAtMs = -1.0;
        slot.lastEvalClipMs = -1.0;
        slot.serial = serial;
        lastActionSerial = serial;
        slot.defaultCoreRgb = defaultCoreRgb & 0x00FFFFFF;
        slot.defaultRimRgb = defaultRimRgb & 0x00FFFFFF;
        slot.trailArmed = false;
    }

    /** Attack speed can compress recovery without dragging the draw or thrust forward. */
    void playBasic(AnimationClip clip, BoneMask mask, double start, double strike, double duration,
                   double logicFreeAt, int serial, int core, int rim) {
        playClip(clip, mask, start, duration, logicFreeAt, serial, core, rim);
        ClipSlot slot = clip.layer() == L3_UPPER_SKILL ? l3Slot : l4Slot;
        if (strike > 0 && duration > strike) {
            slot.strikeElapsedMs = strike;
            slot.strikeClipMs = clip.profile() == null ? clip.durationMs() * .34 : clip.profile().contactMs();
            slot.fadeInMs = Math.min(slot.fadeInMs, strike * .8);
        }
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

    /** Strength of this full-body action in the last evaluated pose, including its cancel fade. */
    public float fullBodyWeight(String clipId) {
        return l4Slot.active() && l4Slot.clip.id().equals(clipId) ? l4Slot.sampledWeight : 0F;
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
        if (expectedClipMs - currentClipMs > 65.0) {
            slot.startMs = nowMs - (expectedClipMs / Math.max(1.0e-4, slot.timeScale));
        }
    }

    /** Correct an early release once. A late projectile confirmation must never rewind the swing. */
    public void resyncBasicStrike(int serial, double nowMs) {
        if (serial == 0) return;
        ClipSlot slot = (l4Slot.active() && l4Slot.serial == serial) ? l4Slot
                : (l3Slot.active() && l3Slot.serial == serial) ? l3Slot : null;
        if (slot == null || slot.cancelAtMs >= 0.0 || slot.clip.loop()) return;
        double expected = slot.strikeElapsedMs > 0 ? slot.strikeElapsedMs : slot.clip.durationMs() * .34 / slot.timeScale;
        double ahead = expected - Math.max(0, nowMs - slot.startMs);
        if (ahead > 16) {
            slot.startMs -= ahead;
            slot.logicFreeAtMs -= ahead;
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
        lastInput = null;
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
        lastInput = null;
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
        lastInput = null;
        this.forcedState = state != null ? state : ForcedState.NONE;
        this.forcedStartMs = nowMs;
        this.forcedUntilMs = durationMs > 0.0 ? nowMs + durationMs : Double.POSITIVE_INFINITY;
        if (this.forcedState != ForcedState.NONE) {
            weaponTrail.reset();
        }
    }

    public void clearForcedState() {
        lastInput = null;
        this.forcedState = ForcedState.NONE;
        this.forcedUntilMs = -10_000.0;
    }

    public boolean hasActiveSkillClip() {
        return l4Slot.active() || l3Slot.active();
    }

    public String activeClipId() {
        AnimationClip clip = activeClip();
        return clip == null ? "" : clip.id();
    }

    public AnimationClip activeClip() { return l4Slot.active() ? l4Slot.clip : l3Slot.clip; }

    /** Authored timeline of the visible clip for accessories that share its release marker. */
    public double activeClipMs(double nowMs) {
        ClipSlot slot = l4Slot.active() ? l4Slot : l3Slot;
        if (!slot.active() || slot.cancelAtMs >= 0) return -1;
        return slot.clipTime(Math.max(0, nowMs - slot.startMs));
    }

    public double lastEvaluatedMs() { return lastEvaluatedMs; }

    public void resetAll() {
        l3Slot.clear();
        l4Slot.clear();
        weaponTrail.reset();
        recoilStartMs = -10_000.0;
        landedAtMs = lastCombatMs = -10_000.0;
        wasAirborne = false;
        smoothedSpeed = startStopLean = archerStep = 0;
        gait.reset();
        saddleMotion = null;
        lastActionSerial = deployedSerial = 0;
        clearForcedState();
        accum.clear();
        finalPose.clear();
    }

    /**
     * Evaluates all 5 priority layers at {@code nowMs} and returns the final per-bone local TRS map.
     */
    public Map<String, BoneTransform> evaluate(double nowMs, LocomotionInput loco) {
        LocomotionInput in = loco != null ? loco : LocomotionInput.REST;
        // Mesh, glowing trims, held item and mount can submit multiple passes of one actor.
        if (evaluating || nowMs >= lastEvaluatedMs && nowMs - lastEvaluatedMs < 6.0 && in.equals(lastInput)) return finalPoseView;
        // A particle notify can ask for the same actor's off-screen hand before this frame is baked.
        evaluating = true;
        try {
            return evaluateLayers(nowMs, in);
        } finally {
            evaluating = false;
        }
    }

    private Map<String, BoneTransform> evaluateLayers(double nowMs, LocomotionInput in) {
        lastInput = in;
        frameSteps = lastEvaluatedMs < 0 ? 1F : (float) Math.clamp((nowMs - lastEvaluatedMs) * .06, 0, 5);
        lastEvaluatedMs = nowMs;

        // Track landing transitions for knee-absorbing L1 cushion.
        if (wasAirborne && !in.airborne()) {
            landedAtMs = nowMs;
        }
        wasAirborne = in.airborne();

        for (var m : accum.values()) m.reset();

        // A blink or a change in raw movement magnitude cannot by itself change tiers.
        gait.advance(nowMs, in.moveRatio(), in.dead() ? 0 : in.walkSpeed());

        // === L1: Procedural Multi-Joint Locomotion ===
        if ("spider".equals(heroId)) {
            evaluateArachnidL1(nowMs, in);
        } else if ("vex".equals(heroId)) {
            evaluateFlightL1(nowMs, in);
        } else if (archetype == RigSkeleton.Archetype.HUMANOID) {
            if (saddleMotion != null) evaluateSeatedL1(nowMs, in);
            else evaluateHumanoidL1(nowMs, in);
        }
        if (!heroId.isEmpty()) {
            evaluateLocomotionTracks(nowMs, in);
            applyHeroGait(in);
        }

        // === L2: Aim, Breathing & Directional Hit-Recoil Additive ===
        evaluateL2Additive(nowMs, in);

        // === L3: Upper-Body / Masked Skill Layer ===
        evaluateClipLayer(l3Slot, nowMs);

        // === L4: Full-Body Skill Layer (80ms in / 120ms out) ===
        evaluateClipLayer(l4Slot, nowMs);

        // === L5: Forced State Overrides (Stun / Knockup / Death) ===
        evaluateL5Forced(nowMs, in);
        if (saddleMotion != null) {
            // Authored mount_body turns already pivot around the seat. Only gait needs a follower.
            bone(RigSkeleton.ROOT).add(saddleMotion, 1.0F);
        }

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

    private float readiness(double nowMs, LocomotionInput in) {
        if (in.aiming()) lastCombatMs = Math.max(lastCombatMs, nowMs - (COMBAT_READY_WINDOW_MS - 600.0));
        return 1F - RigEasing.EASE_IN.evaluate((float) Math.clamp(
                (nowMs - lastCombatMs - COMBAT_READY_WINDOW_MS + 500.0) / 500.0, 0.0, 1.0));
    }

    private void evaluateLocomotionTracks(double nowMs, LocomotionInput in) {
        var clips = AnimationClipLibrary.locomotion(heroId);
        float ready = clips.ready() == null ? 0F : readiness(nowMs, in);
        float move = clips.move() == null ? 0F : Math.clamp(in.walkSpeed() * 1.35F, 0F, 1F);
        addCycle(clips.idle(), in.ageMs(), (1F - move) * (1F - ready));
        addCycle(clips.ready(), in.ageMs(), (1F - move) * ready);
        if (move <= .001F) return;
        // Anchor feet to distance travelled. Fins and wings beat at their own authored frequency.
        double phase = saddleMotion != null ? .76 : archetype == RigSkeleton.Archetype.HUMANOID ? .68 : .78;
        double t = archetype == RigSkeleton.Archetype.WINGED && !heroId.endsWith("_grounded")
                || "guardian".equals(heroId) || "elder_guardian".equals(heroId) || "vex".equals(heroId)
                ? in.ageMs() : in.walkPhase() * phase * clips.move().durationMs() / (2 * Math.PI);
        addCycle(clips.move(), t, move);
    }

    private void applyHeroGait(LocomotionInput in) {
        if (in.dead() || in.walkSpeed() <= .01F) return;
        // The vanilla walk envelope is smaller at 60 TPS. Use it only to fade
        // out idle, never as a substitute for the server's speed multiplier.
        float moving = Math.clamp((in.walkSpeed() - .01F) * 4.4F, 0F, 1F);
        if ("skeleton".equals(heroId) && !in.airborne() && saddleMotion == null) {
            SkeletonGaits.apply(accum, gait.cycle(), gait.slow(), gait.fast(), moving);
            // Keep the long-range passive's push-off without disturbing either hand.
            float drive = archerStep * Math.clamp(in.walkSpeed(), 0, 1);
            bone(RigSkeleton.PELVIS).ty += .48F * drive;
            bone(RigSkeleton.SPINE).rx += .10F * drive * in.forwardRatio();
            bone(RigSkeleton.PELVIS).rz += .10F * drive * in.strafeRatio();
            bone(RigSkeleton.SHIN_L).rx += .18F * drive;
            bone(RigSkeleton.SHIN_R).rx += .18F * drive;
            return;
        }
        float drive = moving * gait.drive();
        if (Math.abs(drive) < .001F) return;
        // Creature-specific stride, fins, wings and mounts retain their own
        // foot phase. Only change the weight shift underneath attack and skill layers.
        if (archetype == RigSkeleton.Archetype.HUMANOID) {
            if (in.airborne() && !"vex".equals(heroId)) return;
            bone(RigSkeleton.SPINE).rx += .105F * drive;
            bone(RigSkeleton.CHEST).rx += .045F * drive;
            bone(RigSkeleton.HEAD).rx -= .08F * drive;
            if (saddleMotion == null && !"vex".equals(heroId)) {
                bone(RigSkeleton.PELVIS).ty += .22F * drive;
                bone(RigSkeleton.THIGH_L).rx -= .055F * drive;
                bone(RigSkeleton.THIGH_R).rx -= .055F * drive;
                bone(RigSkeleton.SHIN_L).rx += .11F * drive;
                bone(RigSkeleton.SHIN_R).rx += .11F * drive;
            }
        } else {
            float lean = archetype == RigSkeleton.Archetype.WINGED ? .14F
                    : archetype == RigSkeleton.Archetype.SOFT_BODY ? .055F : .08F;
            bone(RigSkeleton.BODY).rx += lean * drive;
        }
    }

    private void addCycle(AnimationClip clip, double timeMs, float weight) {
        if (clip == null || weight <= .001F) return;
        double phase = timeMs % clip.durationMs();
        if (phase < 0) phase += clip.durationMs();
        for (String key : clip.tracks().keySet()) {
            bone(key).add(clip.sampleBone(key, phase), weight);
        }
    }

    private void evaluateSeatedL1(double nowMs, LocomotionInput in) {
        boolean cavalry = "skeleton_horse_rider".equals(heroId);
        float speed = Math.clamp(in.walkSpeed(), 0F, 1F);
        float ready = readiness(nowMs, in);
        float stride = in.walkPhase() * .76F;
        float seat = (float) Math.sin(stride * 2 - .36F) * speed;
        float bank = (float) Math.sin(stride - .35F) * speed + in.strafeRatio() * speed;
        float pitch = cavalry ? -.78F : -1.4137F;
        float spread = cavalry ? .35F : .29F;
        float bend = cavalry ? .88F : 1.117F;
        bone(RigSkeleton.THIGH_R).set(BoneTransform.ofRotation(pitch, spread, spread * .4F));
        bone(RigSkeleton.THIGH_L).set(BoneTransform.ofRotation(pitch, -spread, -spread * .4F));
        bone(RigSkeleton.SHIN_R).rx = bend - .05F * seat;
        bone(RigSkeleton.SHIN_L).rx = bend - .05F * seat;
        bone(RigSkeleton.SPINE).rx = .08F + .20F * speed + seat * .045F;
        bone(RigSkeleton.CHEST).rz = -.07F * bank;
        bone(RigSkeleton.HEAD).rx = -.15F * speed - seat * .046F;
        if (cavalry) {
            // Two-handed long war-halberd grip across the saddle (Hecarim-style forward-diagonal polearm brace)
            bone(RigSkeleton.CHEST).ry = -.20F;
            bone(RigSkeleton.UPPER_ARM_R).set(BoneTransform.ofRotation(-.74F - .18F * speed, -.22F, .22F));
            bone(RigSkeleton.FOREARM_R).rx = -.48F - .14F * ready;
            bone(RigSkeleton.HAND_R).set(BoneTransform.ofRotation(.22F - .24F * speed, .44F, -.14F));
            bone(RigSkeleton.UPPER_ARM_L).set(BoneTransform.ofRotation(-.82F - .16F * speed, -.48F, -.14F));
            bone(RigSkeleton.FOREARM_L).rx = -.56F + .04F * seat;
        } else {
            bone(RigSkeleton.CHEST).ry = -.18F - .21F * ready;
            bone(RigSkeleton.UPPER_ARM_R).set(BoneTransform.ofRotation(-.55F - .46F * ready, -.22F, .16F));
            bone(RigSkeleton.FOREARM_R).rx = -.46F - .12F * ready;
            bone(RigSkeleton.UPPER_ARM_L).set(BoneTransform.ofRotation(-.78F - .41F * ready, .42F, -.10F));
            bone(RigSkeleton.FOREARM_L).rx = -.36F - .04F * seat;
        }
    }

    // Constant wing clock through acceleration, with delayed distal flex on each downstroke.
    // Keep the airborne feet tucked even when the underlying player walks on solid ground.
    private void evaluateFlightL1(double nowMs, LocomotionInput in) {
        float speed = Math.clamp(in.walkSpeed(), 0F, 1F);
        float ready = readiness(nowMs, in);
        double phase = in.ageMs() * .019;
        float stroke = (float) Math.sin(phase);
        float tip = (float) Math.sin(phase - .72);
        float roll = Math.clamp(in.strafeRatio(), -1F, 1F) * speed;
        bone("wing_left").ry -= .42F + stroke * (.22F + .08F * speed);
        bone("wing_right").ry += .42F + stroke * (.22F + .08F * speed);
        bone("wing_left").rz += tip * .17F;
        bone("wing_right").rz -= tip * .17F;
        bone("wingtip_left").ry -= tip * .29F;
        bone("wingtip_right").ry += tip * .29F;
        bone(RigSkeleton.ROOT).ty += .31F * tip;
        bone(RigSkeleton.PELVIS).rx += .08F + .27F * speed;
        bone(RigSkeleton.PELVIS).rz -= .21F * roll;
        bone(RigSkeleton.HEAD).rx -= .20F * speed;
        bone(RigSkeleton.THIGH_R).rx += .19F + .26F * speed;
        bone(RigSkeleton.THIGH_L).rx -= .36F - .29F * speed;
        bone(RigSkeleton.SHIN_R).rx += .38F;
        bone(RigSkeleton.SHIN_L).rx += .66F;
        bone(RigSkeleton.UPPER_ARM_L).rz -= .29F + .36F * speed;
        bone(RigSkeleton.UPPER_ARM_R).rz += .38F;
        bone(RigSkeleton.UPPER_ARM_R).rx += .1F + .52F * speed - .51F * ready;
        bone(RigSkeleton.FOREARM_R).rx -= .24F + .28F * ready;
    }

    private void evaluateHumanoidL1(double nowMs, LocomotionInput in) {
        float speed = gait.amplitude(in.walkSpeed());
        float fwd = Math.clamp(in.forwardRatio(), -1.0F, 1.0F);
        float strafe = Math.clamp(in.strafeRatio(), -1.0F, 1.0F);
        float backpedal = Math.max(0.0F, -fwd) * speed;
        // Backpedaling uses quicker, shorter steps; forward/strafe uses full athletic stride
        float phase = in.walkPhase() * (0.68F + backpedal * 0.22F);
        float tSec = (float) (in.ageMs() * 0.001);

        // Smooth start/stop acceleration lean (60~100ms start lean & stop inertia settle)
        float accelDelta = speed - smoothedSpeed;
        float response = 1F - (float) Math.pow(.72, frameSteps);
        smoothedSpeed += accelDelta * response;
        startStopLean = Math.clamp(startStopLean * (float) Math.pow(.82, frameSteps)
                + accelDelta * .85F * response / .28F, -.22F, .24F);

        // 4-State Idle blend: Combat Ready (0..2.6s after action/hit or while aiming) <-> Relaxed Idle
        float combatReady = readiness(nowMs, in);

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
        boolean lance = "stray".equals(heroId);
        boolean blowpipe = "bogged".equals(heroId);
        boolean twinGuns = "parched".equals(heroId);
        boolean prism = "illusioner".equals(heroId);
        boolean skirmisher = lance || blowpipe || twinGuns || prism;
        boolean varusStyle = "skeleton".equals(heroId);
        boolean warwickStyle = "zombie".equals(heroId) || "husk".equals(heroId);
        boolean pantheonStyle = "drowned".equals(heroId);
        boolean dariusStyle = "zombified_piglin".equals(heroId);
        boolean zedStyle = "enderman".equals(heroId);
        boolean gravesStyle = "pillager".equals(heroId);

        boolean tideGlide = pantheonStyle && in.specialA() && speed > 0.08F;
        boolean pursuitRun = dariusStyle && in.specialA() && speed > 0.08F;
        boolean carryBlock = zedStyle && in.specialA();
        boolean pillagerReload = gravesStyle && in.specialA();
        boolean pillagerSalvo = gravesStyle && in.specialB();

        // Pelvis: authentic contact drop + pass-through rise + lateral weight shift + strafe hip-open!
        float vertAmp = aatroxStyle ? 0.92F
                : (warwickStyle || dariusStyle) ? 0.86F
                : zedStyle ? 0.78F
                : (skirmisher || varusStyle || gravesStyle || pantheonStyle) ? 0.68F
                : 0.60F;
        if (tideGlide) vertAmp *= 0.38F; // Glide while the caster's tide is ready.
        float runSink = speed * (aatroxStyle ? 0.95F : zedStyle ? 1.35F : warwickStyle ? 1.05F
                : pantheonStyle ? (tideGlide ? 1.62F : 1.35F)
                : pursuitRun ? 1.12F : gravesStyle ? 0.72F : 0.62F) + backpedal * 0.55F;
        float idleSink = idleWeight * (aatroxStyle ? (0.55F + 0.55F * combatReady)
                : zedStyle ? (0.35F + 1.45F * combatReady)
                : warwickStyle ? (0.52F + 0.75F * combatReady)
                : pillagerSalvo ? 1.65F
                : pantheonStyle ? (0.42F + 0.92F * combatReady)
                : dariusStyle ? (0.38F + 0.62F * combatReady)
                : (0.24F + 0.48F * combatReady));
        BoneTransform.Mutable pelvis = bone(RigSkeleton.PELVIS);
        pelvis.ty += (in.crouching() ? 1.85F : 0.0F) + idleSink + runSink + landPulse * 1.65F - stepDoubleWave * speed * vertAmp;
        pelvis.tx += sinR * speed * (aatroxStyle || dariusStyle ? 0.52F : 0.38F) + strafe * speed * 0.45F;
        pelvis.ry += sinR * speed * (aatroxStyle || warwickStyle ? 0.28F : 0.20F) - strafe * speed * 0.32F;
        pelvis.rz += sinR * speed * (aatroxStyle || warwickStyle ? 0.095F : 0.055F) + strafe * speed * 0.08F;

        // Spine & Chest: lagged counter-twist, forward athletic lean (or upright/guarded on backpedal) & start/stop inertia
        float fwdLean = (fwd >= -0.1F ? 1.0F : 0.30F) * speed;
        float leanSpineFactor = pantheonStyle ? (tideGlide ? 0.32F : 0.28F)
                : zedStyle ? 0.26F : warwickStyle ? 0.24F : pursuitRun ? 0.25F
                : aatroxStyle ? 0.22F : dariusStyle ? 0.19F
                : (skirmisher || varusStyle) ? 0.17F : gravesStyle ? 0.15F : 0.16F;
        BoneTransform.Mutable spine = bone(RigSkeleton.SPINE);
        spine.rx += fwdLean * leanSpineFactor
                + startStopLean * 0.45F
                + idleWeight * (warwickStyle ? 0.16F + 0.10F * combatReady
                : pantheonStyle ? 0.08F + 0.20F * combatReady
                : zedStyle ? 0.12F + 0.18F * combatReady
                : aatroxStyle ? 0.09F + 0.06F * combatReady
                : dariusStyle ? 0.08F + 0.08F * combatReady
                : pillagerSalvo ? 0.14F
                : (skirmisher || varusStyle) ? 0.05F + 0.07F * combatReady : 0.04F)
                + (in.crouching() ? 0.24F : 0.0F) + landPulse * 0.14F + breath * 0.018F * idleWeight;
        spine.ry += -sinR * speed * (aatroxStyle || warwickStyle ? 0.20F : 0.14F) + strafe * speed * 0.16F;
        spine.rz += -strafe * speed * 0.06F;

        BoneTransform.Mutable chest = bone(RigSkeleton.CHEST);
        chest.rx += fwdLean * (pantheonStyle ? (tideGlide ? 0.22F : 0.18F)
                : zedStyle ? 0.16F : warwickStyle ? 0.15F : aatroxStyle ? 0.14F : 0.11F)
                + (pantheonStyle ? 0.12F * idleWeight * combatReady : 0.0F)
                + startStopLean * 0.35F + breath * 0.026F * idleWeight * (1.0F - 0.35F * combatReady);
        if (aatroxStyle || dariusStyle) {
            float idleChestYaw = -0.24F * (1.0F - combatReady) - 0.14F * combatReady;
            chest.ry += idleChestYaw * idleWeight + (-0.20F - sinR * 0.24F + strafe * 0.16F) * speed;
            chest.rz += -sinR * speed * 0.08F;
        } else if (skirmisher) {
            float shoulder = lance ? .32F : prism ? .25F : blowpipe ? -.12F : 0;
            chest.ry += shoulder * (.6F + .4F * combatReady) + (-sinR * .09F + strafe * .13F) * speed;
            chest.rz += (.035F * idleWeight - sinR * .05F * speed) * (twinGuns ? 0 : 1);
        } else if (varusStyle) {
            float lead = -1F;
            float archerTurn = lead * (0.24F * (1.0F - combatReady) + 0.50F * combatReady);
            chest.ry += archerTurn * idleWeight + (lead * 0.26F - sinR * 0.14F + strafe * 0.18F) * speed;
            chest.rz += -sinR * speed * 0.05F;
        } else if (pantheonStyle) {
            // Pantheon spearman stance: right trident shoulder coiled slightly back in guard, surging forward on stride
            float spearTurn = -0.16F * (1.0F - combatReady) - 0.32F * combatReady;
            chest.ry += spearTurn * idleWeight + (-0.18F - sinR * 0.18F + strafe * 0.16F) * speed;
            chest.rz += -sinR * speed * 0.055F;
        } else if (gravesStyle) {
            // Graves / Jhin tactical gunfighter cant: left support shoulder slightly forward when aiming
            float gunTurn = pillagerSalvo ? 0.0F : (-0.14F * (1.0F - combatReady) - 0.30F * combatReady);
            chest.ry += gunTurn * idleWeight + (-0.16F - sinR * 0.12F + strafe * 0.16F) * speed;
            chest.rz += -sinR * speed * 0.045F;
        } else {
            chest.ry += -sinR * speed * 0.16F + strafe * speed * 0.14F;
            chest.rz += -sinR * speed * 0.04F;
        }

        // Legs: full 60Hz stride swing (40~55 deg knee flexion!), plant cushion, and lateral strafe step!
        float strideScale = (tideGlide ? 0.72F : 1.0F) - backpedal * 0.32F - Math.abs(strafe) * speed * 0.18F;
        float thighAmp = (aatroxStyle || zedStyle || pantheonStyle ? 1.06F
                : (warwickStyle || dariusStyle) ? 1.00F
                : (skirmisher || varusStyle || gravesStyle) ? 0.96F : 0.88F) * strideScale;
        float shinAmp = zedStyle ? 1.32F : pantheonStyle ? 1.30F : (aatroxStyle || warwickStyle) ? 1.24F : 1.16F;
        float spearCrouchHip = pantheonStyle ? -0.22F * speed : 0.0F;
        float spearCrouchKnee = pantheonStyle ? 0.32F * speed : 0.0F;

        // Idle staggered combat-ready footwork (front-left lead foot, bent knees!)
        float idleSplit = idleWeight * (pillagerSalvo ? 0.34F : pantheonStyle ? (0.08F + 0.34F * combatReady) : (0.06F + 0.22F * combatReady));
        float idleKnee = idleWeight * (zedStyle ? (0.18F + 0.42F * combatReady)
                : pantheonStyle ? (0.16F + 0.36F * combatReady)
                : pillagerSalvo ? 0.46F
                : (aatroxStyle || warwickStyle) ? (0.18F + 0.22F * combatReady)
                : (0.14F + 0.20F * combatReady));

        BoneTransform.Mutable thighR = bone(RigSkeleton.THIGH_R);
        thighR.rx += sinR * speed * thighAmp + crouchHip + spearCrouchHip - landKnee * 0.55F + idleSplit - idleKnee * 0.45F;
        thighR.rz += idleWeight * (warwickStyle || pillagerSalvo ? 0.14F : aatroxStyle || dariusStyle || pantheonStyle ? 0.11F : 0.06F)
                + Math.max(0.0F, strafe) * rightPassLift * speed * 0.42F + strafe * speed * 0.14F;
        BoneTransform.Mutable shinR = bone(RigSkeleton.SHIN_R);
        shinR.rx += (rightPassLift * shinAmp + rightPlant * 0.28F) * speed + crouchKnee + spearCrouchKnee + landKnee + idleKnee;
        BoneTransform.Mutable footR = bone(RigSkeleton.FOOT_R);
        footR.rx += (-rightPassLift * 0.38F + rightPlant * 0.14F) * speed - landKnee * 0.35F - idleKnee * 0.35F - spearCrouchKnee * 0.45F;

        BoneTransform.Mutable thighL = bone(RigSkeleton.THIGH_L);
        thighL.rx += sinL * speed * thighAmp + crouchHip + spearCrouchHip - landKnee * 0.55F - idleSplit - idleKnee * 0.55F;
        thighL.rz += -idleWeight * (warwickStyle || pillagerSalvo ? 0.14F : aatroxStyle || dariusStyle || pantheonStyle ? 0.11F : 0.06F)
                - Math.max(0.0F, -strafe) * leftPassLift * speed * 0.42F + strafe * speed * 0.14F;
        BoneTransform.Mutable shinL = bone(RigSkeleton.SHIN_L);
        shinL.rx += (leftPassLift * shinAmp + leftPlant * 0.28F) * speed + crouchKnee + spearCrouchKnee + landKnee + idleKnee;
        BoneTransform.Mutable footL = bone(RigSkeleton.FOOT_L);
        footL.rx += (-leftPassLift * 0.38F + leftPlant * 0.14F) * speed - landKnee * 0.35F - idleKnee * 0.35F - spearCrouchKnee * 0.45F;

        if (varusStyle) {
            float pushing = in.specialA() && !in.crouching() ? 1F : 0F;
            archerStep += (pushing - archerStep) * response;
        }

        // Hero-specific Weapon & Arm Carriage (4-State Idle + 60Hz Stride)
        BoneTransform.Mutable uArmR = bone(RigSkeleton.UPPER_ARM_R);
        BoneTransform.Mutable fArmR = bone(RigSkeleton.FOREARM_R);
        BoneTransform.Mutable handR = bone(RigSkeleton.HAND_R);
        BoneTransform.Mutable uArmL = bone(RigSkeleton.UPPER_ARM_L);
        BoneTransform.Mutable fArmL = bone(RigSkeleton.FOREARM_L);
        BoneTransform.Mutable handL = bone(RigSkeleton.HAND_L);

        float relaxIdle = idleWeight * (1.0F - combatReady);
        float guardIdle = idleWeight * combatReady;

        if (aatroxStyle) {
            uArmR.rx += 0.52F * relaxIdle + (-0.44F) * guardIdle + (0.64F + sinR * 0.22F - startStopLean * 0.35F) * speed;
            uArmR.ry += 0.18F * relaxIdle + (-0.28F) * guardIdle + 0.22F * speed;
            uArmR.rz += 0.30F * relaxIdle + 0.18F * guardIdle + (0.38F + 0.06F * Math.abs(sinR)) * speed + breath * 0.03F * idleWeight;
            fArmR.rx += 0.08F * relaxIdle + (-0.36F) * guardIdle + (0.12F - 0.08F * Math.max(0.0F, -sinR)) * speed;
            handR.rx += 0.54F * relaxIdle + 0.18F * guardIdle + 0.60F * speed;
            handR.rz += 0.14F * relaxIdle + (-0.16F) * guardIdle + 0.16F * speed;

            uArmL.rx += (-0.22F) * relaxIdle + (-0.66F) * guardIdle + (-0.28F - sinL * 0.84F) * speed;
            uArmL.ry += 0.08F * relaxIdle + 0.56F * guardIdle + 0.16F * speed;
            uArmL.rz += (-0.20F) * relaxIdle + 0.10F * guardIdle + (-0.22F) * speed - breath * 0.03F * idleWeight;
            fArmL.rx += (-0.42F) * relaxIdle + (-0.48F) * guardIdle - (0.68F + Math.max(0.0F, -sinL) * 0.42F) * speed - landPulse * 0.22F;
        } else if (skirmisher) {
            // The weapon axis follows palm +Y. Keep both pistols forward, the lance
            // outboard, the pipe cradled and the prism hand loose for wrist throws.
            float swing = speed * sinR;
            uArmR.rx += -(lance ? .35F : twinGuns ? .24F : blowpipe ? .50F : .16F)
                    - guardIdle * (twinGuns ? .69F : .33F) - swing * (prism ? .44F : .13F);
            uArmR.ry += blowpipe ? -.28F : lance ? -.12F : .05F;
            uArmR.rz += (lance ? .30F : .19F) + breath * .025F * idleWeight;
            fArmR.rx -= (lance ? .74F : blowpipe ? .83F : .48F) + .16F * guardIdle + .20F * speed;
            handR.rx -= lance ? .58F : blowpipe ? .20F : .10F;
            handR.ry += lance ? -.14F : blowpipe ? .35F : 0;
            handR.rz -= prism ? .45F : .08F;
            uArmL.rx += -(twinGuns ? .24F : blowpipe ? .67F : .18F)
                    - guardIdle * (twinGuns ? .69F : .28F) + swing * (twinGuns || blowpipe ? .13F : .60F);
            uArmL.ry += blowpipe ? .34F : prism ? .12F : -.05F;
            uArmL.rz -= (prism ? .38F : .19F) + breath * .025F * idleWeight;
            fArmL.rx -= (blowpipe ? .62F : .48F) + .16F * guardIdle + .20F * speed;
            handL.rx -= twinGuns ? .10F : .01F;
            handL.rz += prism ? .35F : .08F;
        } else if (varusStyle) {
            float cantZ = -.68F;
            uArmL.rx += (-0.50F) * relaxIdle + (-0.92F) * guardIdle + (-0.62F + sinL * 0.20F) * speed;
            uArmL.ry += 0.16F * relaxIdle + 0.24F * guardIdle + 0.18F * speed;
            uArmL.rz += (-0.24F) * relaxIdle + (-0.10F) * guardIdle + (-0.24F) * speed - breath * 0.025F * idleWeight;
            fArmL.rx += (-0.42F) * relaxIdle + (-0.26F) * guardIdle + (-0.46F - 0.10F * Math.abs(sinL)) * speed;
            fArmL.ry += 0.12F * relaxIdle + 0.08F * guardIdle + 0.14F * speed;
            handL.rx += (-0.16F) * relaxIdle + (-0.04F) * guardIdle + (-0.20F) * speed;
            handL.rz += cantZ * relaxIdle + (-0.28F) * guardIdle + cantZ * speed;

            uArmR.rx += (-0.14F) * relaxIdle + (-0.76F) * guardIdle + (-0.12F - sinR * 0.82F) * speed;
            uArmR.ry += (-0.10F) * relaxIdle + (-0.36F) * guardIdle + (-0.08F) * speed;
            uArmR.rz += 0.16F * relaxIdle + 0.16F * guardIdle + 0.18F * speed + breath * 0.025F * idleWeight;
            fArmR.rx += (-0.38F) * relaxIdle + (-0.88F) * guardIdle - (0.68F + Math.max(0.0F, -sinR) * 0.42F) * speed - landPulse * 0.20F;
        } else if (warwickStyle) {
            // 02. Zombie (LOL Warwick / Mundo — ZERO stiff outstretched vanilla zombie arms!):
            // - Relaxed: hunched shoulders, bent elbows flared outward at hips, heavy claws hanging menacingly!
            // - Combat Guard: wide low predator crouch, claws raised & spread by ribs ready to lunge!
            // - Stride: aggressive 18-deg lean with powerful alternating bent-elbow claw pumping!
            uArmR.rx += (-0.16F) * relaxIdle + (-0.68F) * guardIdle + (-0.32F - sinR * 0.92F) * speed;
            uArmR.ry += (-0.14F) * relaxIdle + (-0.24F) * guardIdle + (-0.12F) * speed;
            uArmR.rz += 0.34F * relaxIdle + 0.42F * guardIdle + (0.30F + 0.08F * Math.abs(sinR)) * speed + breath * 0.04F * idleWeight;
            fArmR.rx += (-0.52F) * relaxIdle + (-0.86F) * guardIdle - (0.76F + Math.max(0.0F, -sinR) * 0.48F) * speed - landPulse * 0.25F;
            handR.rx += 0.22F * idleWeight + 0.18F * speed;

            uArmL.rx += (-0.18F) * relaxIdle + (-0.64F) * guardIdle + (-0.32F - sinL * 0.92F) * speed;
            uArmL.ry += 0.14F * relaxIdle + 0.24F * guardIdle + 0.12F * speed;
            uArmL.rz += (-0.34F) * relaxIdle + (-0.42F) * guardIdle - (0.30F + 0.08F * Math.abs(sinL)) * speed - breath * 0.04F * idleWeight;
            fArmL.rx += (-0.54F) * relaxIdle + (-0.82F) * guardIdle - (0.76F + Math.max(0.0F, -sinL) * 0.48F) * speed - landPulse * 0.25F;
            handL.rx += 0.22F * idleWeight + 0.18F * speed;
        } else if (pantheonStyle) {
            // 03. Drowned (LOL Pantheon / Pyke — Ref Fig 3-2 F1..F6 & 2A/2B, ZERO upright vanilla zombie pose!):
            // - Relaxed (2A): upright sentinel holding trident vertically beside right shoulder!
            // - Combat Guard (2B) & 60Hz Stride (F1..F6): low crouched forward-leaning spearman stance;
            //   right arm dropped low at hip couching the long trident forward-downward (~18°), left arm trailing back for balance!
            uArmR.rx += (-0.58F) * relaxIdle + 0.22F * guardIdle + ((tideGlide ? 0.34F : 0.24F) + sinR * 0.18F) * speed;
            uArmR.ry += (-0.08F) * relaxIdle + (-0.16F) * guardIdle + (-0.14F) * speed;
            uArmR.rz += 0.22F * relaxIdle + 0.26F * guardIdle + 0.28F * speed + breath * 0.025F * idleWeight;
            fArmR.rx += (-0.54F) * relaxIdle + (-0.42F) * guardIdle + (-0.38F) * speed;
            // Pitch handR so in 2B & F1..F6 the trident shaft points forward across the hip with glowing tines aimed ahead!
            handR.rx += 0.38F * relaxIdle + (-1.08F) * guardIdle + (tideGlide ? -1.18F : -1.04F) * speed;

            uArmL.rx += (-0.12F) * relaxIdle + 0.32F * guardIdle + ((tideGlide ? 0.56F : 0.38F) - sinL * (tideGlide ? 0.22F : 0.64F)) * speed;
            uArmL.ry += 0.10F * relaxIdle + 0.22F * guardIdle + 0.18F * speed;
            uArmL.rz += (-0.18F) * relaxIdle + (-0.30F) * guardIdle + (-0.32F) * speed - breath * 0.03F * idleWeight;
            fArmL.rx += (-0.28F) * relaxIdle + (-0.52F) * guardIdle - (0.48F + Math.max(0.0F, -sinL) * 0.28F) * speed;
            // Brace the free forearm against the incoming tide even while stationary.
            if (in.specialA()) {
                chest.ry -= .14F * idleWeight;
                uArmL.rx -= .31F * idleWeight;
                fArmL.rx -= .48F * idleWeight;
                handL.rz -= .21F * idleWeight;
                handR.rx -= .24F * idleWeight;
            }
            // Counter-pitch head upward during low forward spearman crouch so eyes lock straight ahead!
            bone(RigSkeleton.HEAD).rx += -0.20F * guardIdle - (tideGlide ? 0.30F : 0.25F) * speed;
        } else if (dariusStyle) {
            // 04. Zombified Piglin (LOL Darius / Sylas):
            // - RIGHT ARM drags heavy notched golden broadsword low-back in relaxed/stride, diagonal across chest in guard!
            // - LEFT ARM wrapped in heavy chains: coiled & ready to whip out E hook!
            uArmR.rx += 0.44F * relaxIdle + (-0.52F) * guardIdle + ((pursuitRun ? 0.72F : 0.54F) + sinR * 0.24F) * speed;
            uArmR.ry += 0.16F * relaxIdle + (-0.32F) * guardIdle + 0.20F * speed;
            uArmR.rz += 0.28F * relaxIdle + 0.22F * guardIdle + 0.34F * speed + breath * 0.03F * idleWeight;
            fArmR.rx += 0.06F * relaxIdle + (-0.42F) * guardIdle + 0.10F * speed;
            handR.rx += 0.46F * relaxIdle + 0.14F * guardIdle + 0.52F * speed;

            uArmL.rx += (-0.24F) * relaxIdle + (-0.62F) * guardIdle + ((pursuitRun ? -0.58F : -0.28F) - sinL * 0.82F) * speed;
            uArmL.ry += 0.12F * relaxIdle + 0.26F * guardIdle + 0.16F * speed;
            uArmL.rz += (-0.26F) * relaxIdle + (-0.30F) * guardIdle + (-0.26F) * speed - breath * 0.03F * idleWeight;
            fArmL.rx += (-0.46F) * relaxIdle + (-0.74F) * guardIdle - (0.68F + Math.max(0.0F, -sinL) * 0.40F) * speed;
        } else if (zedStyle) {
            // 05. Enderman (LOL Zed / Kassadin):
            // - When carrying W1 Shadow Block: both long arms cradle the glowing obsidian block steady in front of chest!
            // - Otherwise: mantis-like low stalk in combat guard & 22-deg forward lean stealth run with trailing bent-elbow claws!
            if (carryBlock) {
                uArmR.rx += -0.82F + sinR * speed * 0.08F;
                uArmR.ry += -0.26F;
                uArmR.rz += 0.12F;
                fArmR.rx += -0.62F;
                uArmL.rx += -0.82F + sinL * speed * 0.08F;
                uArmL.ry += 0.26F;
                uArmL.rz += -0.12F;
                fArmL.rx += -0.62F;
            } else {
                uArmR.rx += (-0.18F) * relaxIdle + (-0.82F) * guardIdle + (0.58F + sinR * 0.28F) * speed;
                uArmR.ry += (-0.10F) * relaxIdle + (-0.22F) * guardIdle + 0.16F * speed;
                uArmR.rz += 0.24F * relaxIdle + 0.34F * guardIdle + 0.32F * speed + breath * 0.03F * idleWeight;
                fArmR.rx += (-0.48F) * relaxIdle + (-0.72F) * guardIdle - (0.64F + Math.max(0.0F, -sinR) * 0.25F) * speed;

                uArmL.rx += (-0.22F) * relaxIdle + 0.36F * guardIdle + (0.58F + sinL * 0.28F) * speed;
                uArmL.ry += 0.10F * relaxIdle + 0.22F * guardIdle - 0.16F * speed;
                uArmL.rz += (-0.24F) * relaxIdle + (-0.36F) * guardIdle - 0.32F * speed - breath * 0.03F * idleWeight;
                fArmL.rx += (-0.52F) * relaxIdle + (-0.64F) * guardIdle - (0.64F + Math.max(0.0F, -sinL) * 0.25F) * speed;
                // Subtle eerie head tilt in relaxed Enderman idle
                bone(RigSkeleton.HEAD).rz += 0.09F * relaxIdle * (float) Math.sin(tSec * 1.1F);
            }
        } else if (gravesStyle) {
            // 06. Pillager (LOL Graves / Jhin — ZERO vanilla zombie-like stiff two-arm raise!):
            // - R Salvo Braced: crouched behind deployed tripod mortar cannon, both hands gripping breech controls!
            // - Relaxed: 35-deg Low-Ready tactical two-handed crossbow carry across abdomen!
            // - Combat Guard & Stride: shouldered tactical aim, right hand on trigger grip, left hand cradling foregrip!
            // - Empty-Chamber Reload (2.0s while moving): left hand cranks/slaps revolving cylinder on L1/L3 without locking legs!
            if (pillagerSalvo) {
                uArmR.rx += -0.78F; uArmR.ry += -0.18F; uArmR.rz += 0.12F; fArmR.rx += -0.48F;
                uArmL.rx += -0.78F; uArmL.ry += 0.18F;  uArmL.rz += -0.12F; fArmL.rx += -0.48F;
            } else {
                uArmR.rx += (-0.56F) * relaxIdle + (-1.08F) * guardIdle + (-0.78F + sinR * 0.12F) * speed;
                uArmR.ry += (-0.18F) * relaxIdle + (-0.14F) * guardIdle + (-0.16F) * speed;
                uArmR.rz += 0.14F * relaxIdle + 0.10F * guardIdle + 0.12F * speed;
                fArmR.rx += (-0.42F) * relaxIdle + (-0.38F) * guardIdle + (-0.44F) * speed;
                handR.rx += 0.24F * relaxIdle + (-0.22F) * guardIdle + 0.02F * speed;

                if (pillagerReload) {
                    float crank = (float) Math.sin(in.specialProgress() * Math.PI * 4.0F);
                    uArmL.rx += -0.92F + crank * 0.22F;
                    uArmL.ry += 0.52F - crank * 0.18F;
                    uArmL.rz += -0.16F;
                    fArmL.rx += -0.76F - Math.abs(crank) * 0.28F;
                } else {
                    uArmL.rx += (-0.68F) * relaxIdle + (-1.12F) * guardIdle + (-0.88F + sinR * 0.12F) * speed;
                    uArmL.ry += 0.52F * relaxIdle + 0.48F * guardIdle + 0.50F * speed;
                    uArmL.rz += (-0.10F) * relaxIdle + (-0.08F) * guardIdle + (-0.10F) * speed;
                    fArmL.rx += (-0.48F) * relaxIdle + (-0.36F) * guardIdle + (-0.42F) * speed;
                }
            }
        } else if ("piglin".equals(heroId)) {
            // Offset the stock toward the firing shoulder and brace the barrel with the other hand.
            float bob = sinR * speed * .085F;
            chest.ry -= .20F + .15F * combatReady;
            uArmR.rx += -.48F - .47F * combatReady - .18F * speed + bob;
            uArmR.ry -= .19F;
            uArmR.rz += .18F;
            fArmR.rx -= .48F + .05F * speed;
            handR.rx += .15F - .32F * combatReady;
            uArmL.rx += -.68F - .45F * combatReady - .13F * speed + bob;
            uArmL.ry += .51F;
            uArmL.rz -= .13F;
            fArmL.rx -= .44F;
            handL.ry += .18F;
        } else if ("skeleton_horse_rider".equals(heroId)) {
            // Dismounted two-handed long-halberd guard: right hand forward on shaft, left hand gripping rear haft across torso!
            spine.rx += .12F * combatReady + .10F * speed;
            chest.ry -= .24F + .10F * sinR * speed;
            uArmR.rx += -.72F - .24F * guardIdle - .14F * speed + sinR * .12F * speed;
            uArmR.ry -= .22F;
            uArmR.rz += .22F + .025F * breath;
            fArmR.rx -= .48F + .18F * combatReady;
            handR.rx += .18F;
            handR.ry += .42F;
            uArmL.rx += -.80F - .22F * combatReady - .12F * speed + sinR * .10F * speed;
            uArmL.ry -= .46F;
            uArmL.rz -= .12F;
            fArmL.rx -= .54F + .16F * combatReady;
        } else if ("piglin_brute".equals(heroId)) {
            // Right hand controls the heavy weapon. The free arm counterbalances its smaller swing.
            boolean axe = true;
            spine.rx += .09F * combatReady + .07F * speed;
            chest.ry -= .18F + .12F * sinR * speed;
            uArmR.rx += (axe ? .21F : -.26F) * relaxIdle - .53F * guardIdle
                    + ((axe ? .36F : -.11F) + sinR * .20F) * speed;
            uArmR.ry -= .18F * combatReady;
            uArmR.rz += .28F + .028F * breath;
            fArmR.rx -= .26F + .30F * combatReady;
            handR.rx += axe ? .25F * relaxIdle - .16F * guardIdle : -.56F;
            uArmL.rx += -.14F - .51F * combatReady - sinL * speed * .72F;
            uArmL.ry += .17F;
            uArmL.rz -= .20F + .07F * breath;
            fArmL.rx -= .31F + .28F * combatReady + .36F * speed;
        } else if ("warden".equals(heroId) || "mutant_zombie".equals(heroId) || "iron_golem".equals(heroId)
                || "giant".equals(heroId) || "creaking".equals(heroId)) {
            boolean iron = "iron_golem".equals(heroId);
            boolean mutant = "mutant_zombie".equals(heroId);
            float reach = mutant ? .74F : iron ? .46F : .56F;
            float guard = mutant ? .57F : iron ? .26F : .38F;
            float spread = (mutant ? .41F : iron ? .17F : .32F) + .07F * combatReady + .02F * breath;
            float lean = (mutant ? .20F : iron ? .015F : .09F) + combatReady * .085F;
            spine.rx += lean;
            bone(RigSkeleton.HEAD).rx -= lean * .85F;
            pelvis.ty += (.40F + .35F * combatReady) * (iron ? .4F : 1F);
            chest.ry -= sinR * speed * (iron ? .08F : .17F);
            chest.rz -= sinR * speed * .055F;
            uArmR.rx += -.08F - guard * combatReady - sinR * speed * reach;
            uArmL.rx += -.08F - guard * combatReady - sinL * speed * reach;
            uArmR.rz += spread;
            uArmL.rz -= spread;
            float curl = (iron ? .06F : mutant ? .50F : .28F) + .29F * combatReady + .21F * landPulse;
            fArmR.rx -= curl + .24F * speed * Math.max(0F, -sinR);
            fArmL.rx -= curl + .24F * speed * Math.max(0F, -sinL);
            handR.rx += curl * .35F;
            handL.rx += curl * .35F;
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
        float speed = gait.amplitude(in.walkSpeed());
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

        if ("spider".equals(heroId)) {
            BoneTransform.Mutable head = bone(RigSkeleton.HEAD);
            head.rx += pitch * 0.45F;
            head.ry += yaw * 0.65F;
        } else if (archetype == RigSkeleton.Archetype.HUMANOID) {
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
            if (archetype != RigSkeleton.Archetype.HUMANOID) {
                BoneTransform.Mutable body = bone(RigSkeleton.BODY);
                float weight = heroId.startsWith("ender_dragon") ? .42F : 1F;
                body.rx -= recoilDz * .18F * amp * weight;
                body.rz += recoilDx * .22F * amp * weight;
                if (archetype == RigSkeleton.Archetype.ARACHNID) {
                    bone(RigSkeleton.ABDOMEN).rx += recoilDz * .15F * amp;
                } else {
                    body.tz += recoilDz * .48F * amp;
                    bone(RigSkeleton.HEAD).rx -= recoilDz * .12F * amp;
                    if (archetype == RigSkeleton.Archetype.WINGED) {
                        bone("wing_left").rz += .13F * amp;
                        bone("wing_right").rz -= .13F * amp;
                    }
                }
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
        double clipMs = slot.clipTime(elapsedRealMs);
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
            clipMs = slot.clipTime(Math.max(0.0, slot.cancelAtMs - slot.startMs));
        } else if (slot.holdLastFrame) {
            // The server owns release. Reaching full charge must not blend back to idle.
            clipMs = Math.min(clipMs, clip.durationMs());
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

        slot.sampledWeight = bridgingFromAction ? weight * fadeInAlpha : weight;
        if (weight <= 1.0e-4F) return;

        layerSample.clear();
        clip.sample(clipMs, layerSample);
        BoneMask mask = slot.maskOverride != null ? slot.maskOverride : clip.mask();

        // Keep the spear braced while allowing a strafe to replace the planted legs.
        float kneel = clip.id().startsWith("stray/pierce_lance")
                ? 1F - Math.clamp(lastInput.walkSpeed() * 2.5F, 0F, 1F) : 1F;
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
            if (kneel < 1F && BoneMask.LOWER_BODY.affects(boneName)) boneWeight *= kneel;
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

        if (archetype != RigSkeleton.Archetype.HUMANOID) {
            switch (state) {
                case STUN -> {
                    bone(RigSkeleton.BODY).blendWith(BoneTransform.of(0, 1.2F, 0, 0.16F, wobble, wobble * 0.6F), w);
                    bone(RigSkeleton.HEAD).blendWith(BoneTransform.ofRotation(0.28F, -wobble * 1.4F, 0), w);
                }
                case KNOCKUP -> {
                    bone(RigSkeleton.BODY).blendWith(BoneTransform.of(0, -1.5F, 0, -0.45F, 0, wobble), w);
                    if (archetype == RigSkeleton.Archetype.ARACHNID) for (int i = 0; i < 4; i++) {
                        bone("leg_left_" + i).blendWith(BoneTransform.ofRotation(0, 0, 0.55F + wobble), w);
                        bone("leg_right_" + i).blendWith(BoneTransform.ofRotation(0, 0, -0.55F - wobble), w);
                    }
                }
                case DEATH -> {
                    float collapse = archetype == RigSkeleton.Archetype.ARACHNID ? (float) Math.PI : .52F;
                    bone(RigSkeleton.BODY).blendWith(BoneTransform.of(0, 3.0F, 0, 0.15F, 0, collapse), w);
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
            case BOUND_HANDS -> {
                // Zombified Piglin E (索命金链): both arms pulled forward with wrists pressed together in front of chest!
                bone(RigSkeleton.PELVIS).blendWith(BoneTransform.of(0, 1.1F, 0, 0.14F, 0, 0), w);
                bone(RigSkeleton.SPINE).blendWith(BoneTransform.ofRotation(0.28F, wobble * 0.35F, 0), w);
                bone(RigSkeleton.CHEST).blendWith(BoneTransform.ofRotation(0.18F, 0, 0), w);
                bone(RigSkeleton.UPPER_ARM_R).blendWith(BoneTransform.ofRotation(-1.42F, -0.44F, -0.12F), w);
                bone(RigSkeleton.FOREARM_R).blendWith(BoneTransform.ofRotation(-0.24F, -0.26F, 0), w);
                bone(RigSkeleton.HAND_R).blendWith(BoneTransform.ofRotation(0, 0, 0.18F), w);
                bone(RigSkeleton.UPPER_ARM_L).blendWith(BoneTransform.ofRotation(-1.42F, 0.44F, 0.12F), w);
                bone(RigSkeleton.FOREARM_L).blendWith(BoneTransform.ofRotation(-0.24F, 0.26F, 0), w);
                bone(RigSkeleton.HAND_L).blendWith(BoneTransform.ofRotation(0, 0, -0.18F), w);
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
