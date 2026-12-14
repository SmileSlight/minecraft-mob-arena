package dev.mobarena.fullmod.client.rig;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Reusable per-bone blend weight masks for layered skeletal animation (L1-L5).
 *
 * <p>Allows upper-body skills (bow draws, throws, casts) to blend seamlessly over
 * lower-body locomotion without sliding feet, and lets non-humanoid rigs (e.g. spiders)
 * animate specialized appendages like the abdomen/spinnerets while scurrying.</p>
 */
public final class BoneMask {
    public static final BoneMask FULL_BODY = new BoneMask("FULL_BODY", Map.of(), 1.0F);

    public static final BoneMask UPPER_BODY = builder("UPPER_BODY", 0.0F)
            .set("spine", 1.0F)
            .set("chest", 1.0F)
            .set("body", 1.0F)
            .set("neck", 1.0F)
            .set("head", 1.0F)
            .set("hat", 1.0F)
            .set("upper_arm_l", 1.0F)
            .set("upper_arm_r", 1.0F)
            .set("forearm_l", 1.0F)
            .set("forearm_r", 1.0F)
            .set("hand_l", 1.0F)
            .set("hand_r", 1.0F)
            .set("right_arm", 1.0F)
            .set("left_arm", 1.0F)
            .set("ear_left", 1.0F)
            .set("ear_right", 1.0F)
            .set("pendant", 1.0F)
            .set("poppy", 1.0F)
            .set("insignia", 1.0F)
            .set("feeler_left_1", 1.0F)
            .set("feeler_right_1", 1.0F)
            .set("horn_base_left", 1.0F)
            .set("horn_base_right", 1.0F)
            .set("rib_left_0", 1.0F)
            .set("rib_left_1", 1.0F)
            .set("rib_left_2", 1.0F)
            .set("rib_right_0", 1.0F)
            .set("rib_right_1", 1.0F)
            .set("rib_right_2", 1.0F)
            .set("pelvis", 0.0F)
            .set("thigh_l", 0.0F)
            .set("thigh_r", 0.0F)
            .set("shin_l", 0.0F)
            .set("shin_r", 0.0F)
            .set("foot_l", 0.0F)
            .set("foot_r", 0.0F)
            .set("right_leg", 0.0F)
            .set("left_leg", 0.0F)
            .build();

    public static final BoneMask LOWER_BODY = builder("LOWER_BODY", 0.0F)
            .set("root", 1.0F)
            .set("pelvis", 1.0F)
            .set("thigh_l", 1.0F)
            .set("thigh_r", 1.0F)
            .set("shin_l", 1.0F)
            .set("shin_r", 1.0F)
            .set("foot_l", 1.0F)
            .set("foot_r", 1.0F)
            .set("right_leg", 1.0F)
            .set("left_leg", 1.0F)
            .set("spine", 0.0F)
            .set("chest", 0.0F)
            .set("head", 0.0F)
            .set("upper_arm_l", 0.0F)
            .set("upper_arm_r", 0.0F)
            .set("forearm_l", 0.0F)
            .set("forearm_r", 0.0F)
            .set("hand_l", 0.0F)
            .set("hand_r", 0.0F)
            .build();

    public static final BoneMask HEAD_AND_AIM = builder("HEAD_AND_AIM", 0.0F)
            .set("head", 1.0F)
            .set("chest", 0.45F)
            .set("spine", 0.25F)
            .set("upper_arm_r", 0.35F)
            .set("upper_arm_l", 0.35F)
            .build();

    public static final BoneMask ARACHNID_ABDOMEN = builder("ARACHNID_ABDOMEN", 0.0F)
            .set("abdomen", 1.0F)
            .set("spinnerets", 1.0F)
            .set("spinneret_-1", 1.0F)
            .set("spinneret_1", 1.0F)
            .set("body", 0.25F)
            .build();

    public static final BoneMask ARACHNID_HEAD_BITE = builder("ARACHNID_HEAD_BITE", 0.0F)
            .set("head", 1.0F)
            .set("jaw_right", 1.0F)
            .set("jaw_left", 1.0F)
            .set("fang_base_right", 1.0F)
            .set("fang_base_left", 1.0F)
            .set("leg_right_0", 1.0F)
            .set("knee_right_0", 1.0F)
            .set("leg_left_0", 1.0F)
            .set("knee_left_0", 1.0F)
            .set("body", 0.35F)
            .set("abdomen", 0.20F)
            .build();

    private final String name;
    private final Map<String, Float> weights;
    private final float defaultWeight;

    private BoneMask(String name, Map<String, Float> weights, float defaultWeight) {
        this.name = name;
        this.weights = Map.copyOf(weights);
        this.defaultWeight = Math.clamp(defaultWeight, 0.0F, 1.0F);
    }

    public String name() {
        return name;
    }

    /** Returns the normalized weight in {@code [0, 1]} for {@code boneName}. */
    public float weight(String boneName) {
        if (boneName == null) return 0.0F;
        Float explicit = weights.get(boneName);
        return explicit != null ? explicit : defaultWeight;
    }

    public boolean affects(String boneName) {
        return weight(boneName) > 1.0e-4F;
    }

    /** Resolves a standard mask by name (case-insensitive); defaults to {@link #FULL_BODY}. */
    public static BoneMask byName(String name) {
        if (name == null || name.isBlank()) return FULL_BODY;
        return switch (name.trim().toUpperCase(Locale.ROOT)) {
            case "UPPER_BODY", "UPPER" -> UPPER_BODY;
            case "LOWER_BODY", "LOWER" -> LOWER_BODY;
            case "HEAD_AND_AIM", "AIM", "HEAD" -> HEAD_AND_AIM;
            case "ARACHNID_ABDOMEN", "ABDOMEN", "SPINNERETS" -> ARACHNID_ABDOMEN;
            case "ARACHNID_HEAD_BITE", "ARACHNID_BITE", "BITE" -> ARACHNID_HEAD_BITE;
            default -> FULL_BODY;
        };
    }

    public static Builder builder(String name, float defaultWeight) {
        return new Builder(name, defaultWeight);
    }

    public static final class Builder {
        private final String name;
        private final float defaultWeight;
        private final Map<String, Float> map = new HashMap<>();

        private Builder(String name, float defaultWeight) {
            this.name = name;
            this.defaultWeight = defaultWeight;
        }

        public Builder set(String bone, float weight) {
            map.put(bone, Math.clamp(weight, 0.0F, 1.0F));
            return this;
        }

        public BoneMask build() {
            return new BoneMask(name, map, defaultWeight);
        }
    }
}
