package dev.mobarena.fullmod.anim.state;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Full-body skeletal pose snapshot ({@code Map<String, BonePose>}) supporting deep copying,
 * full-body cross-fade interpolation, and selective bone-mask layer blending.
 */
public final class SkeletonPose {
    private final Map<String, BonePose> bones = new LinkedHashMap<>();

    public SkeletonPose() {}

    public BonePose getOrCreate(String boneName) {
        return bones.computeIfAbsent(boneName, ignored -> BonePose.identity());
    }

    public BonePose get(String boneName) {
        return bones.get(boneName);
    }

    public Map<String, BonePose> bones() {
        return Collections.unmodifiableMap(bones);
    }

    public Set<String> boneNames() {
        return bones.keySet();
    }

    public void clear() {
        bones.clear();
    }

    public SkeletonPose copy() {
        SkeletonPose clone = new SkeletonPose();
        for (var entry : bones.entrySet()) {
            clone.bones.put(entry.getKey(), entry.getValue().copy());
        }
        return clone;
    }

    /** Blends {@code this} pose toward {@code target} across all bones present in either pose. */
    public void crossFadeFrom(SkeletonPose from, float weight) {
        if (from == null || weight >= 1.0F) return;
        float w = Math.clamp(weight, 0.0F, 1.0F);
        // Iterate union of bone names so bones leaving or entering smoothly interpolate from/to identity
        for (var entry : from.bones.entrySet()) {
            String name = entry.getKey();
            BonePose current = this.bones.computeIfAbsent(name, ignored -> BonePose.identity());
            BonePose blended = entry.getValue().copy().lerp(current, w);
            current.set(blended);
        }
        for (var entry : this.bones.entrySet()) {
            if (!from.bones.containsKey(entry.getKey())) {
                BonePose blended = BonePose.identity().lerp(entry.getValue(), w);
                entry.getValue().set(blended);
            }
        }
    }

    /**
     * Overlays {@code overlay} onto {@code this} pose with blend factor {@code weight in [0, 1]},
     * restricted to {@code boneMask} when non-empty (full-body when {@code boneMask} is null/empty).
     */
    public void blendLayer(SkeletonPose overlay, float weight, Set<String> boneMask) {
        if (overlay == null || weight <= 0.0F) return;
        float w = Math.clamp(weight, 0.0F, 1.0F);
        boolean masked = boneMask != null && !boneMask.isEmpty();
        if (masked) {
            for (String boneName : boneMask) {
                BonePose target = overlay.bones.get(boneName);
                if (target == null) continue;
                BonePose dst = this.bones.computeIfAbsent(boneName, ignored -> BonePose.identity());
                dst.lerp(target, w);
            }
        } else {
            for (var entry : overlay.bones.entrySet()) {
                BonePose dst = this.bones.computeIfAbsent(entry.getKey(), ignored -> BonePose.identity());
                dst.lerp(entry.getValue(), w);
            }
        }
    }
}
