package dev.mobarena.fullmod.client.rig;

import net.minecraft.client.model.geom.ModelPart;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Unified, game-mode-agnostic hierarchical skeleton topology descriptor and pose applicator.
 *
 * <p>Defines the standard 17-bone articulated humanoid hierarchy and non-humanoid articulated
 * topologies (such as arachnid 8-leg + abdomen/spinnerets) and applies evaluated
 * {@link BoneTransform} maps cleanly onto any baked {@link ModelPart} tree.</p>
 */
public final class RigSkeleton {
    public enum Archetype {
        HUMANOID,
        ARACHNID,
        QUADRUPED,
        WINGED,
        SOFT_BODY
    }

    /** Resolve both display forms of a hero to the same actor timeline. */
    public static Archetype archetypeFor(String style) {
        if (style == null) return null;
        if (MultiJointHumanoidRig.enabled(style)) return Archetype.HUMANOID;
        return switch (style) {
            case "spider", "cave_spider" -> Archetype.ARACHNID;
            case "ravager", "killer_rabbit", "panda", "silverfish",
                 "hoglin", "zoglin", "zombie_horse", "camel_husk", "endermite" -> Archetype.QUADRUPED;
            case "ender_dragon", "ender_dragon_grounded", "wither", "bee", "blaze", "phantom", "ghast",
                 "breeze", "zombie_nautilus" -> Archetype.WINGED;
            case "slime", "magma_cube", "creeper", "charged_creeper", "guardian", "elder_guardian",
                 "shulker" -> Archetype.SOFT_BODY;
            default -> null;
        };
    }

    // Standard 17-bone articulated humanoid bone names
    public static final String ROOT = "root";
    public static final String PELVIS = "pelvis";
    public static final String SPINE = "spine";
    public static final String CHEST = "chest";
    public static final String HEAD = "head";
    public static final String UPPER_ARM_R = "upper_arm_r";
    public static final String FOREARM_R = "forearm_r";
    public static final String HAND_R = "hand_r";
    public static final String UPPER_ARM_L = "upper_arm_l";
    public static final String FOREARM_L = "forearm_l";
    public static final String HAND_L = "hand_l";
    public static final String THIGH_R = "thigh_r";
    public static final String SHIN_R = "shin_r";
    public static final String FOOT_R = "foot_r";
    public static final String THIGH_L = "thigh_l";
    public static final String SHIN_L = "shin_l";
    public static final String FOOT_L = "foot_l";

    // Arachnid (Spider) articulated bone names
    public static final String BODY = "body";
    public static final String ABDOMEN = "abdomen";
    public static final String SPINNERETS = "spinnerets";
    public static final String JAW_R = "jaw_right";
    public static final String JAW_L = "jaw_left";

    public static final List<String> HUMANOID_BONES = List.of(
            ROOT, PELVIS, SPINE, CHEST, HEAD,
            UPPER_ARM_R, FOREARM_R, HAND_R,
            UPPER_ARM_L, FOREARM_L, HAND_L,
            THIGH_R, SHIN_R, FOOT_R,
            THIGH_L, SHIN_L, FOOT_L
    );

    public static final RigSkeleton HUMANOID = buildHumanoid();
    public static final RigSkeleton ARACHNID = buildArachnid();

    private final Archetype archetype;
    private final Map<String, String> parents;
    private final List<String> order;

    private RigSkeleton(Archetype archetype, Map<String, String> parents) {
        this.archetype = archetype;
        this.parents = Collections.unmodifiableMap(new LinkedHashMap<>(parents));
        this.order = List.copyOf(this.parents.keySet());
    }

    public Archetype archetype() { return archetype; }
    public Map<String, String> parents() { return parents; }
    public List<String> boneOrder() { return order; }

    public String parentOf(String bone) {
        return parents.get(bone);
    }

    /**
     * Applies an evaluated pose map directly onto a reset {@link ModelPart} tree.
     * Any bone present in {@code pose} but absent in the model is safely ignored.
     */
    public static void applyPose(Function<String, ModelPart> lookup, Map<String, BoneTransform> pose) {
        if (lookup == null || pose == null || pose.isEmpty()) return;
        for (var entry : pose.entrySet()) {
            BoneTransform tr = entry.getValue();
            if (tr == null || tr.isIdentity()) continue;
            ModelPart part = lookup.apply(entry.getKey());
            if (part != null) tr.applyTo(part);
        }
    }

    /** Applies an evaluated pose map scaled by {@code weight} additively onto a {@link ModelPart} tree. */
    public static void applyPose(Function<String, ModelPart> lookup, Map<String, BoneTransform> pose, float weight) {
        if (lookup == null || pose == null || pose.isEmpty() || Math.abs(weight) < 1.0e-5F) return;
        for (var entry : pose.entrySet()) {
            BoneTransform tr = entry.getValue();
            if (tr == null || tr.isIdentity()) continue;
            ModelPart part = lookup.apply(entry.getKey());
            if (part != null) tr.applyTo(part, weight);
        }
    }

    private static RigSkeleton buildHumanoid() {
        Map<String, String> p = new LinkedHashMap<>();
        p.put(ROOT, null);
        p.put(PELVIS, ROOT);
        p.put(SPINE, PELVIS);
        p.put(CHEST, SPINE);
        p.put(HEAD, CHEST);
        p.put(UPPER_ARM_R, CHEST);
        p.put(FOREARM_R, UPPER_ARM_R);
        p.put(HAND_R, FOREARM_R);
        p.put(UPPER_ARM_L, CHEST);
        p.put(FOREARM_L, UPPER_ARM_L);
        p.put(HAND_L, FOREARM_L);
        p.put(THIGH_R, PELVIS);
        p.put(SHIN_R, THIGH_R);
        p.put(FOOT_R, SHIN_R);
        p.put(THIGH_L, PELVIS);
        p.put(SHIN_L, THIGH_L);
        p.put(FOOT_L, SHIN_L);
        return new RigSkeleton(Archetype.HUMANOID, p);
    }

    private static RigSkeleton buildArachnid() {
        Map<String, String> p = new LinkedHashMap<>();
        p.put(BODY, null);
        p.put(ABDOMEN, BODY);
        p.put(SPINNERETS, ABDOMEN);
        p.put(HEAD, BODY);
        p.put(JAW_R, HEAD);
        p.put(JAW_L, HEAD);
        for (int i = 0; i < 4; i++) {
            p.put("leg_right_" + i, BODY);
            p.put("upper_right_" + i, "leg_right_" + i);
            p.put("knee_right_" + i, "leg_right_" + i);
            p.put("lower_right_" + i, "knee_right_" + i);
            p.put("claw_right_" + i, "knee_right_" + i);
            p.put("leg_left_" + i, BODY);
            p.put("upper_left_" + i, "leg_left_" + i);
            p.put("knee_left_" + i, "leg_left_" + i);
            p.put("lower_left_" + i, "knee_left_" + i);
            p.put("claw_left_" + i, "knee_left_" + i);
        }
        return new RigSkeleton(Archetype.ARACHNID, p);
    }
}
