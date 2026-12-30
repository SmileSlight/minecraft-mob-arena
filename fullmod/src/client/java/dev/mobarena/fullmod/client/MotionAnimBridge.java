package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.vfx.presets.AuthoredVfx;
import dev.mobarena.fullmod.anim.clip.AnimEvent;
import dev.mobarena.fullmod.anim.clip.AnimationClip;
import dev.mobarena.fullmod.anim.clip.BedrockAnimLoader;
import dev.mobarena.fullmod.anim.clip.BoneChannel;
import dev.mobarena.fullmod.anim.clip.Keyframe;
import dev.mobarena.fullmod.client.rig.RigSocketRegistry;
import dev.mobarena.fullmod.vfx.presets.HeroVfxBridge;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Unifies all 53 MobArena {@code .mtn} hero rigs (1,269 clips) with the MOBA Skeletal Animation Engine:
 * <ul>
 *   <li><b>Pose-Snapshot SLERP Cross-Fading</b> across ALL transitions (Locomotion A->B->C, Action->Action, Action->Idle)</li>
 *   <li><b>Data-Driven Subtree Bone Masking</b> derived from actual bone parent hierarchies across humanoids, arachnids, quadrupeds, mounts & flyers</li>
 *   <li><b>Deterministic Timeline Events</b> ({@code trail:on}, {@code vfx:contact}, {@code trail:off}) replacing hardcoded phase windows</li>
 *   <li><b>{@link AnimationClip} Adapter</b> converting any {@code .mtn} clip into the standard {@code dev.mobarena.fullmod.anim} IR</li>
 * </ul>
 */
public final class MotionAnimBridge {
    private static final int MAX_ACTORS = 512;
    private static final float RAD_TO_DEG = (float) (180.0 / Math.PI);
    private static final Map<String, float[]> MASK_CACHE = new ConcurrentHashMap<>();
    private static final Map<Integer, ActorBlendState> ACTORS = new HashMap<>();

    private static final class ActorBlendState {
        String style = "";
        int boneCount = 0;
        String lastStateKey = "";
        double lastNowMs = Double.NaN;
        float[] lastPose;       // boneCount * 10 bind-relative [tx,ty,tz, qx,qy,qz,qw, sx,sy,sz]
        float[] fadeFromPose;   // frozen pose snapshot on transition
        double fadeStartMs = 0.0;
        double fadeDurationMs = 0.0;

        // Deterministic timeline event watermark for active action clip
        String activeActionClip = "";
        float prevActionNorm = -1.0F;
        boolean weaponTrailActive = false;
        float weaponTrailWidth = 1.0F;
    }

    private MotionAnimBridge() {}

    public static void clear() {
        ACTORS.clear();
    }

    public static void clearActor(int actorId) {
        ACTORS.remove(actorId);
    }

    /** Returns true when the actor's active clip timeline currently has weapon swing trails enabled. */
    public static boolean isWeaponTrailActive(int actorId) {
        ActorBlendState st = ACTORS.get(actorId);
        return st != null && st.weaponTrailActive;
    }

    public static float weaponTrailWidth(int actorId) {
        ActorBlendState st = ACTORS.get(actorId);
        return st != null ? st.weaponTrailWidth : 1.0F;
    }

    /**
     * Computes data-driven upper/action bone mask weights in {@code [0.0, 1.0]} for every bone
     * in {@code rig} by walking the actual bone hierarchy:
     * <ul>
     *   <li>{@code 0.0}: locomotion-owned lower legs / hooves / hips / arachnid legs</li>
     *   <li>{@code 0.65}: spine / waist transition bones for natural twist blending</li>
     *   <li>{@code 1.0}: upper torso, head, arms, hands, weapons, jaws, fangs, wings, rider upper body</li>
     * </ul>
     */
    public static float[] actionMaskWeights(String style, MotionLibrary.Rig rig) {
        if (rig == null) return new float[0];
        return MASK_CACHE.computeIfAbsent(style + "#" + rig.bones().size(), ignored -> computeMaskWeights(rig));
    }

    private static float[] computeMaskWeights(MotionLibrary.Rig rig) {
        var bones = rig.bones();
        int n = bones.size();
        Map<String, Integer> indexByName = new HashMap<>(n * 2);
        for (int i = 0; i < n; i++) {
            indexByName.put(bones.get(i).name(), i);
        }
        float[] weights = new float[n];
        for (int i = 0; i < n; i++) {
            weights[i] = classifyBoneWeight(bones, indexByName, i);
        }
        return weights;
    }

    private static float classifyBoneWeight(List<MotionLibrary.Bone> bones, Map<String, Integer> indexByName, int index) {
        // Walk upward to inspect ancestry: if a bone is under a lower-leg/hoof/hip locomotion root,
        // keep it driven by Base Locomotion unless it is explicitly inside an upper/chest/head/arm/rider subtree.
        int cur = index;
        boolean seenUpper = false;
        boolean seenSpine = false;
        boolean seenLower = false;
        int guard = 0;
        while (cur >= 0 && cur < bones.size() && guard++ < 64) {
            String name = bones.get(cur).name().toLowerCase();
            if (isExplicitUpperBone(name)) {
                seenUpper = true;
                break;
            }
            if (isLowerLocomotionBone(name)) {
                seenLower = true;
                break;
            }
            if (name.equals("spine") || name.equals("torso") || name.equals("body")) {
                seenSpine = true;
            }
            String parentName = bones.get(cur).parent();
            Integer nextIdx = (parentName == null || parentName.isEmpty()) ? null : indexByName.get(parentName);
            cur = nextIdx == null ? -1 : nextIdx;
        }
        if (seenUpper) return 1.0F;
        if (seenLower) return 0.0F;
        if (seenSpine) return 0.68F;
        String self = bones.get(index).name().toLowerCase();
        if (self.equals("root") || self.equals("hips") || self.equals("pelvis") || self.equals("waist")) return 0.0F;
        return 1.0F;
    }

    private static boolean isExplicitUpperBone(String name) {
        return name.equals("chest") || name.equals("head") || name.equals("neck") || name.equals("jaw")
                || name.startsWith("neck_") || name.startsWith("jaw_") || name.startsWith("fang_")
                || name.startsWith("left_arm") || name.startsWith("right_arm")
                || name.startsWith("arm_l") || name.startsWith("arm_r")
                || name.contains("forearm") || name.contains("hand") || name.contains("shoulder")
                || name.contains("pauldron") || name.contains("weapon") || name.contains("bow")
                || name.contains("sword") || name.contains("axe") || name.contains("trident")
                || name.contains("crossbow") || name.contains("staff") || name.contains("shield")
                || name.contains("arrow") || name.contains("bolt") || name.contains("drum")
                || name.contains("chamber") || name.contains("sleeve") || name.contains("wing")
                || name.contains("rider") || name.contains("spinneret") || name.contains("abdomen")
                || name.contains("stinger") || name.contains("tusk") || name.contains("horn")
                || name.contains("eye") || name.contains("ear") || name.contains("turret")
                || name.contains("lid") || name.contains("quiver") || name.contains("hat");
    }

    private static boolean isLowerLocomotionBone(String name) {
        return name.equals("hips") || name.equals("pelvis") || name.equals("waist")
                || name.contains("left_leg") || name.contains("right_leg")
                || name.contains("thigh") || name.contains("shin") || name.contains("calf")
                || name.contains("foot") || name.contains("hoof") || name.contains("ankle")
                || name.startsWith("leg_") || name.startsWith("knee_")
                || name.contains("front_leg") || name.contains("hind_leg")
                || name.startsWith("coat_") || name.equals("skirt") || name.equals("tunic")
                || name.equals("powder_pouch") || name.equals("smoke_tin");
    }

    /**
     * Applies full-body pose-snapshot SLERP cross-fading across ALL state transitions
     * (locomotion switches, action-to-action switches, and action-to-idle returns)
     * and fires deterministic keyframe timeline events for the active clip.
     *
     * @param pose10 array of length {@code rig.bones().size() * 10} holding current evaluated
     *               bind-relative TRS+Quaternion pose, modified in-place with smooth snapshot blending.
     */
    static void applySnapshotCrossFadeAndEvents(int actor, String style, MotionLibrary.Rig rig,
                                                String locoClipId, MotionActions.Selection cast,
                                                double nowMs, float[] pose10,
                                                Quaternionf tmpA, Quaternionf tmpB) {
        if (actor < 0 || rig == null || pose10 == null) return;
        int boneCount = rig.bones().size();
        int expectedLen = boneCount * 10;
        if (pose10.length < expectedLen) return;

        if (ACTORS.size() >= MAX_ACTORS && !ACTORS.containsKey(actor)) {
            ACTORS.clear();
        }
        ActorBlendState st = ACTORS.computeIfAbsent(actor, ignored -> new ActorBlendState());
        boolean styleChanged = !style.equals(st.style) || st.boneCount != boneCount || st.lastPose == null;
        if (styleChanged) {
            st.style = style;
            st.boneCount = boneCount;
            st.lastPose = Arrays.copyOf(pose10, expectedLen);
            st.fadeFromPose = null;
            st.lastStateKey = stateKey(locoClipId, cast);
            st.lastNowMs = nowMs;
            st.activeActionClip = "";
            st.prevActionNorm = -1.0F;
            st.weaponTrailActive = false;
            return;
        }

        // Same timestamp idempotency: do not re-trigger fades or events twice within one frame
        boolean sameTime = !Double.isNaN(st.lastNowMs) && Math.abs(nowMs - st.lastNowMs) < 0.01;
        String key = stateKey(locoClipId, cast);

        if (!sameTime && !key.equals(st.lastStateKey)) {
            boolean enteringAction = cast != null && cast.weight() > 0.05F;
            boolean leavingAction = st.lastStateKey.contains("|act:") && !enteringAction;
            // Capture exact current evaluated pose as cross-fade source (seamless A -> B -> C!)
            st.fadeFromPose = Arrays.copyOf(st.lastPose, expectedLen);
            st.fadeStartMs = nowMs;
            // Snappy 80ms cross-fade entering combat actions; fluid 150ms fade on locomotion & recovery
            st.fadeDurationMs = enteringAction ? 80.0 : (leavingAction ? 150.0 : 140.0);
            st.lastStateKey = key;
        }

        // Apply smoothstep SLERP cross-fade from frozen snapshot into target pose10
        if (st.fadeFromPose != null && st.fadeDurationMs > 1.0) {
            double u = Math.clamp((nowMs - st.fadeStartMs) / st.fadeDurationMs, 0.0, 1.0);
            if (u >= 1.0) {
                st.fadeFromPose = null;
            } else {
                float w = (float) (u * u * (3.0 - 2.0 * u));
                blendPoseArrays(st.fadeFromPose, pose10, w, boneCount, tmpA, tmpB);
            }
        }

        // Save final blended pose as snapshot for any future interruption
        System.arraycopy(pose10, 0, st.lastPose, 0, expectedLen);
        st.lastNowMs = nowMs;

        // Deterministic keyframe timeline events for active action clip
        if (!sameTime) {
            updateTimelineEvents(actor, style, cast, st);
        }
    }

    private static String stateKey(String locoClipId, MotionActions.Selection cast) {
        String loco = locoClipId == null ? "" : locoClipId;
        if (cast == null || cast.weight() <= 0.02F) return loco;
        return loco + "|act:" + cast.clip().id();
    }

    private static void blendPoseArrays(float[] from, float[] toInPlace, float w, int boneCount,
                                        Quaternionf qa, Quaternionf qb) {
        for (int i = 0; i < boneCount; i++) {
            int o = i * 10;
            // Position & Scale linear interpolation
            toInPlace[o]     = from[o]     + (toInPlace[o]     - from[o])     * w;
            toInPlace[o + 1] = from[o + 1] + (toInPlace[o + 1] - from[o + 1]) * w;
            toInPlace[o + 2] = from[o + 2] + (toInPlace[o + 2] - from[o + 2]) * w;
            toInPlace[o + 7] = from[o + 7] + (toInPlace[o + 7] - from[o + 7]) * w;
            toInPlace[o + 8] = from[o + 8] + (toInPlace[o + 8] - from[o + 8]) * w;
            toInPlace[o + 9] = from[o + 9] + (toInPlace[o + 9] - from[o + 9]) * w;
            // Shortest-arc Quaternion SLERP (explicit antipodal check)
            qa.set(from[o + 3], from[o + 4], from[o + 5], from[o + 6]);
            qb.set(toInPlace[o + 3], toInPlace[o + 4], toInPlace[o + 5], toInPlace[o + 6]);
            if (qa.dot(qb) < 0.0F) qb.set(-qb.x, -qb.y, -qb.z, -qb.w);
            qa.slerp(qb, w).normalize();
            toInPlace[o + 3] = qa.x;
            toInPlace[o + 4] = qa.y;
            toInPlace[o + 5] = qa.z;
            toInPlace[o + 6] = qa.w;
        }
    }

    private static void updateTimelineEvents(int actor, String style, MotionActions.Selection cast, ActorBlendState st) {
        if (cast == null || cast.weight() < 0.15F) {
            st.activeActionClip = "";
            st.prevActionNorm = -1.0F;
            st.weaponTrailActive = false;
            return;
        }
        MotionLibrary.Clip clip = cast.clip();
        String clipId = clip.id();
        float curr = Math.clamp(cast.time(), 0.0F, 1.0F);
        if (!clipId.equals(st.activeActionClip) || curr < st.prevActionNorm - 0.35F) {
            st.activeActionClip = clipId;
            st.prevActionNorm = -0.01F;
            st.weaponTrailActive = false;
        }

        float contactNorm = clip.contact() > 0 && clip.frames() > 1
                ? Math.clamp((float) clip.contact() / (clip.frames() - 1), 0.10F, 0.85F)
                : 0.36F;
        boolean isSkill = !clipId.startsWith("attack") && !clipId.equals("crit");
        float trailStart = Math.max(0.08F, contactNorm - 0.22F);
        float trailEnd = Math.min(0.86F, contactNorm + 0.30F);

        st.weaponTrailActive = curr >= trailStart && curr <= trailEnd;
        st.weaponTrailWidth = isSkill ? 1.32F : 1.0F;

        // A swing crossing the contact frame can still miss. Authored hit flashes need a server cue.
        boolean dedicatedVfx = AuthoredVfx.owns(style);
        if (!dedicatedVfx && st.prevActionNorm < contactNorm && curr >= contactNorm) {
            var tip = RigSocketRegistry.get(actor, RigSocketRegistry.WEAPON_TIP, 1.0F);
            if (tip == null) tip = RigSocketRegistry.get(actor, RigSocketRegistry.RIGHT_HAND, 1.0F);
            if (tip != null) {
                String hero = style.endsWith("_grounded") ? "ender_dragon" : style;
                HeroVfxBridge.onAnimEvent(actor, hero, "vfx:contact", tip.position(), tip.forward(), tip.position());
            }
        }

        // Also dispatch any authored Bedrock .animation.json timeline events for this hero/clip
        Map<String, AnimationClip> overrides = BedrockAnimLoader.loadResource(style);
        if (!overrides.isEmpty()) {
            AnimationClip extra = overrides.get(clipId);
            if (extra != null && !extra.events().isEmpty()) {
                float prevSec = Math.max(0.0F, st.prevActionNorm) * extra.length();
                float currSec = curr * extra.length();
                for (AnimEvent ev : extra.events()) {
                    if (dedicatedVfx && ev.eventId().startsWith("vfx:")) continue;
                    if (ev.timestamp() > prevSec && ev.timestamp() <= currSec) {
                        var sock = RigSocketRegistry.get(actor, RigSocketRegistry.WEAPON_TIP, 1.0F);
                        Vec3 pos = sock != null ? sock.position() : null;
                        Vec3 fwd = sock != null ? sock.forward() : new Vec3(0, 0, 1);
                        if (pos != null) {
                            String hero = style.endsWith("_grounded") ? "ender_dragon" : style;
                            HeroVfxBridge.onAnimEvent(actor, hero, ev.eventId(), pos, fwd, pos);
                        }
                    }
                }
            }
        }

        st.prevActionNorm = curr;
    }

    /**
     * Converts any {@code .mtn} {@link MotionLibrary.Clip} into a standard {@link AnimationClip}
     * with per-bone {@link BoneChannel}s, synthesized timeline {@link AnimEvent}s, and data-driven
     * upper-body bone mask so all 53 MobArena hero forms interoperate directly with {@code AnimController}.
     */
    public static AnimationClip toAnimationClip(String style, MotionLibrary.Rig rig, MotionLibrary.Clip clip) {
        if (rig == null || clip == null) return null;
        float fps = Math.max(1.0F, clip.fps());
        int frames = Math.max(2, clip.frames());
        float lengthSec = (frames - 1) / fps;
        // Sample at balanced resolution (every 2 frames + endpoints) for fast, exact IR conversion
        int step = frames > 60 ? 3 : (frames > 24 ? 2 : 1);
        List<Integer> sampleFrames = new ArrayList<>();
        for (int f = 0; f < frames; f += step) sampleFrames.add(f);
        if (sampleFrames.getLast() != frames - 1) sampleFrames.add(frames - 1);

        Map<String, BoneChannel> channels = new LinkedHashMap<>();
        float[] raw = new float[10];
        Quaternionf q = new Quaternionf();
        Vector3f euler = new Vector3f();
        var bones = rig.bones();
        for (int b = 0; b < bones.size(); b++) {
            String boneName = bones.get(b).name();
            List<Keyframe> posKeys = new ArrayList<>(sampleFrames.size());
            List<Keyframe> rotKeys = new ArrayList<>(sampleFrames.size());
            List<Keyframe> sclKeys = new ArrayList<>(sampleFrames.size());
            boolean anyPos = false, anyRot = false, anyScl = false;
            for (int f : sampleFrames) {
                float norm = (float) f / (frames - 1);
                float ts = norm * lengthSec;
                clip.sample(b, norm, raw);
                if (Math.abs(raw[0]) > 1e-4F || Math.abs(raw[1]) > 1e-4F || Math.abs(raw[2]) > 1e-4F) anyPos = true;
                if (Math.abs(raw[3]) > 1e-4F || Math.abs(raw[4]) > 1e-4F || Math.abs(raw[5]) > 1e-4F) anyRot = true;
                if (Math.abs(raw[7] - 1F) > 1e-4F || Math.abs(raw[8] - 1F) > 1e-4F || Math.abs(raw[9] - 1F) > 1e-4F) anyScl = true;
                posKeys.add(Keyframe.of(ts, raw[0], raw[1], raw[2]));
                q.set(raw[3], raw[4], raw[5], raw[6]).normalize().getEulerAnglesZYX(euler);
                rotKeys.add(Keyframe.of(ts, euler.x * RAD_TO_DEG, euler.y * RAD_TO_DEG, euler.z * RAD_TO_DEG));
                sclKeys.add(Keyframe.of(ts, raw[7], raw[8], raw[9]));
            }
            if (anyPos || anyRot || anyScl) {
                channels.put(boneName, new BoneChannel(
                        anyPos ? posKeys : List.of(),
                        anyRot ? rotKeys : List.of(),
                        anyScl ? sclKeys : List.of()));
            }
        }

        List<AnimEvent> events = new ArrayList<>();
        if (clip.contact() > 0 && clip.contact() < frames) {
            float contactSec = clip.contact() / fps;
            float trailStart = Math.max(0.02F, contactSec - 0.18F);
            float trailEnd = Math.min(lengthSec, contactSec + 0.24F);
            events.add(new AnimEvent(trailStart, "trail:on", "weapon_tip"));
            events.add(new AnimEvent(contactSec, "vfx:contact", "weapon_tip"));
            events.add(new AnimEvent(trailEnd, "trail:off", "weapon_tip"));
        }

        float[] maskWeights = actionMaskWeights(style, rig);
        Set<String> upperMask = new HashSet<>();
        for (int i = 0; i < bones.size(); i++) {
            if (maskWeights[i] >= 0.5F) upperMask.add(bones.get(i).name());
        }

        return new AnimationClip(
                clip.id(),
                lengthSec,
                clip.loop() ? AnimationClip.LoopMode.LOOP : AnimationClip.LoopMode.ONCE,
                channels,
                events,
                upperMask);
    }
}
