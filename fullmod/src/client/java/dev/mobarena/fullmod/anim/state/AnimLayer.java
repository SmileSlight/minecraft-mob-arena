package dev.mobarena.fullmod.anim.state;

import dev.mobarena.fullmod.anim.clip.AnimEvent;
import dev.mobarena.fullmod.anim.clip.AnimationClip;
import dev.mobarena.fullmod.anim.clip.BoneChannel;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Single playback layer inside {@link AnimController} supporting:
 * <ul>
 *   <li>Pose-snapshot cross-fading ({@code fadeFromPose -> currentClipPose} via smoothstep)</li>
 *   <li>Configurable bone masking (empty = full body; non-empty = upper body / limb subset)</li>
 *   <li>Dynamic playback {@code speedMultiplier} (velocity or attack-speed scaling)</li>
 *   <li>Smooth layer weight fade-in ({@code 0.08s}) and fade-out ({@code 0.15s})</li>
 *   <li>Deterministic monotonic keyframe {@link AnimEvent} firing</li>
 * </ul>
 */
public final class AnimLayer {
    private final String name;
    private AnimationClip clip;
    private float time;
    private float speedMultiplier = 1.0F;
    private float weight = 0.0F;
    private float targetWeight = 0.0F;
    private float weightFadeRate = 10.0F;
    private Set<String> boneMask = Set.of();

    private SkeletonPose fadeFromPose;
    private float fadeElapsed;
    private float fadeDuration;
    private boolean finished;
    private boolean fadingOut;

    public AnimLayer(String name) {
        this.name = name;
    }

    public String name() { return name; }
    public AnimationClip clip() { return clip; }
    public float time() { return time; }
    public float speedMultiplier() { return speedMultiplier; }
    public float weight() { return weight; }
    public Set<String> boneMask() { return boneMask; }
    public boolean isActive() { return clip != null && (weight > 0.001F || targetWeight > 0.001F); }
    public boolean isFinished() { return finished; }

    public void setBoneMask(Set<String> boneMask) {
        this.boneMask = boneMask == null || boneMask.isEmpty() ? Set.of() : Set.copyOf(boneMask);
    }

    public void setSpeedMultiplier(float speedMultiplier) {
        this.speedMultiplier = Math.clamp(speedMultiplier, 0.05F, 8.0F);
    }

    public void setWeightImmediate(float weight) {
        this.weight = Math.clamp(weight, 0.0F, 1.0F);
        this.targetWeight = this.weight;
        this.fadingOut = false;
    }

    /**
     * Plays {@code nextClip} with smooth cross-fading from {@code currentLayerPose} over {@code crossFadeSec}.
     * If {@code preservePhase} is true and both clips loop (e.g. walk -> run), stride phase is preserved seamlessly.
     */
    public void play(AnimationClip nextClip, float crossFadeSec, float layerFadeInSec,
                     SkeletonPose currentLayerPose, boolean preservePhase) {
        if (nextClip == null) return;
        float prevPhase = (preservePhase && this.clip != null && this.clip.isLooping() && nextClip.isLooping() && this.clip.length() > 0.0F)
                ? (this.time / this.clip.length()) % 1.0F : 0.0F;

        if (crossFadeSec > 0.001F && currentLayerPose != null && this.clip != null && this.weight > 0.02F) {
            this.fadeFromPose = currentLayerPose.copy();
            this.fadeElapsed = 0.0F;
            this.fadeDuration = crossFadeSec;
        } else {
            this.fadeFromPose = null;
            this.fadeElapsed = 0.0F;
            this.fadeDuration = 0.0F;
        }

        this.clip = nextClip;
        this.time = prevPhase * nextClip.length();
        this.finished = false;
        this.fadingOut = false;
        this.targetWeight = 1.0F;
        if (layerFadeInSec <= 0.001F) {
            this.weight = 1.0F;
            this.weightFadeRate = 100.0F;
        } else {
            this.weightFadeRate = 1.0F / layerFadeInSec;
        }
    }

    /** Smoothly fades this layer out to weight {@code 0.0} over {@code fadeOutSec}. */
    public void fadeOut(float fadeOutSec) {
        this.targetWeight = 0.0F;
        this.fadingOut = true;
        if (fadeOutSec <= 0.001F) {
            this.weight = 0.0F;
            this.clip = null;
            this.fadeFromPose = null;
            this.finished = true;
        } else {
            this.weightFadeRate = 1.0F / fadeOutSec;
        }
    }

    public void stopImmediate() {
        this.clip = null;
        this.time = 0.0F;
        this.weight = 0.0F;
        this.targetWeight = 0.0F;
        this.fadeFromPose = null;
        this.finished = true;
        this.fadingOut = false;
    }

    /** Advances time, cross-fade, layer weight, and fires keyframe {@link AnimEvent}s deterministically. */
    public void tick(float deltaSeconds, float autoFadeOutOnOnceSec, Consumer<AnimEvent> eventSink) {
        if (deltaSeconds <= 0.0F || clip == null) return;

        // 1. Advance layer weight toward targetWeight
        if (weight < targetWeight) {
            weight = Math.min(targetWeight, weight + weightFadeRate * deltaSeconds);
        } else if (weight > targetWeight) {
            weight = Math.max(targetWeight, weight - weightFadeRate * deltaSeconds);
            if (weight <= 0.001F && targetWeight <= 0.001F) {
                clip = null;
                fadeFromPose = null;
                finished = true;
                return;
            }
        }

        // 2. Advance cross-fade timer
        if (fadeFromPose != null) {
            fadeElapsed += deltaSeconds;
            if (fadeElapsed >= fadeDuration) {
                fadeFromPose = null;
            }
        }

        // 3. Advance clip playback clock scaled by speedMultiplier
        float prevTime = this.time;
        float len = clip.length();
        float nextTime = prevTime + deltaSeconds * speedMultiplier;

        boolean emitEvents = !fadingOut && eventSink != null && !clip.events().isEmpty();

        if (clip.loopMode() == AnimationClip.LoopMode.LOOP) {
            if (nextTime >= len) {
                if (emitEvents) {
                    fireRange(clip.events(), prevTime, len, eventSink);
                }
                float wrapped = nextTime % len;
                if (emitEvents) {
                    fireRange(clip.events(), -1.0e-5F, wrapped, eventSink);
                }
                this.time = wrapped;
            } else {
                if (emitEvents) {
                    fireRange(clip.events(), prevTime, nextTime, eventSink);
                }
                this.time = nextTime;
            }
        } else if (clip.loopMode() == AnimationClip.LoopMode.HOLD_ON_LAST_FRAME) {
            float clamped = Math.min(nextTime, len);
            if (emitEvents && clamped > prevTime) {
                fireRange(clip.events(), prevTime, clamped, eventSink);
            }
            this.time = clamped;
            if (clamped >= len) this.finished = true;
        } else {
            // ONCE
            float clamped = Math.min(nextTime, len);
            if (emitEvents && clamped > prevTime) {
                fireRange(clip.events(), prevTime, clamped, eventSink);
            }
            this.time = clamped;
            if (nextTime >= len) {
                this.finished = true;
                if (autoFadeOutOnOnceSec > 0.0F && !fadingOut) {
                    fadeOut(autoFadeOutOnOnceSec);
                }
            }
        }
    }

    private static void fireRange(List<AnimEvent> events, float fromExclusive, float toInclusive, Consumer<AnimEvent> sink) {
        for (AnimEvent ev : events) {
            float ts = ev.timestamp();
            if (ts > fromExclusive && ts <= toInclusive) {
                sink.accept(ev);
            }
        }
    }

    /** Evaluates this layer's pose at its current time, applying smoothstep cross-fade from {@code fadeFromPose}. */
    public SkeletonPose evaluate() {
        SkeletonPose pose = new SkeletonPose();
        if (clip == null) return pose;
        for (var entry : clip.boneChannels().entrySet()) {
            BoneChannel ch = entry.getValue();
            BonePose bp = pose.getOrCreate(entry.getKey());
            bp.setFromVectors(
                    ch.samplePosition(time),
                    ch.sampleRotationDeg(time),
                    ch.sampleScale(time)
            );
        }
        if (fadeFromPose != null && fadeDuration > 0.001F) {
            float u = Math.clamp(fadeElapsed / fadeDuration, 0.0F, 1.0F);
            float smooth = u * u * (3.0F - 2.0F * u);
            pose.crossFadeFrom(fadeFromPose, smooth);
        }
        return pose;
    }
}
