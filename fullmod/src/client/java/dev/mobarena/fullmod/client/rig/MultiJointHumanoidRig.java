package dev.mobarena.fullmod.client.rig;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mobarena.fullmod.client.ClientHitFeedback;
import dev.mobarena.fullmod.client.MountedRiderMotion;
import dev.mobarena.fullmod.client.RecallVisuals;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.visual.SkeletonVisuals;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Automatic multi-joint articulated humanoid rig baker & animator.
 *
 * <p>Converts any existing flat 6-bone humanoid entry in {@code costume_meshes.json} into a true
 * 17-bone hierarchical {@link ModelPart} tree:
 * {@code root -> pelvis -> spine -> chest -> head / (upper_arm -> forearm -> hand)} and
 * {@code pelvis -> (thigh -> shin -> foot)}.</p>
 *
 * <p>Long limb boxes straddling the 6px elbow or knee pivot are cleanly split with a {@code 0.5px}
 * overlap ({@code ±0.25px}) and shifted V-coordinates so bending elbows and knees stays crisp and
 * blocky with zero gaps.</p>
 */
public final class MultiJointHumanoidRig {
    /** Upright heroes and the humanoid half of each joint rider/mount rig. */
    private static final Set<String> ENABLED = new HashSet<>(Set.of(
            "wither_skeleton", "stray",
            "skeleton", "zombie", "drowned", "zombified_piglin", "enderman", "pillager",
            "piglin", "piglin_brute", "iron_golem", "mutant_zombie", "warden",
            "skeleton_horse_rider", "spider_jockey",
            "evoker", "witch", "illusioner", "bogged", "parched", "vindicator",
            "husk", "zombie_villager", "giant", "creaking", "vex"
    ));

    // Standard bind-pose pixel offsets (Y points downward in MC ModelPart space)
    public static final float PELVIS_Y = 12.0F;
    public static final float SPINE_OFFSET_Y = -4.0F;
    public static final float CHEST_OFFSET_Y = -8.0F;
    public static final float SHOULDER_X = 5.0F;
    public static final float SHOULDER_Y = 2.0F;
    public static final float ELBOW_Y = 6.0F;
    public static final float WRIST_Y = 4.0F;     // 6 + 4 = 10px down from shoulder
    public static final float HIP_X = 1.9F;
    public static final float KNEE_Y = 6.0F;
    public static final float ANKLE_Y = 4.5F;     // 6 + 4.5 = 10.5px down from hip
    private static final float JOINT_OVERLAP_HALF = 0.25F; // 0.5px total overlap across elbow/knee split

    private MultiJointHumanoidRig() {}

    /** Returns true if {@code style} uses the articulated 17-bone multi-joint humanoid rig. */
    public static boolean enabled(String style) {
        return style != null && ENABLED.contains(style);
    }

    public static boolean leftHandBow(String hero) {
        return "stray".equals(hero) || "skeleton".equals(hero) || "spider_jockey".equals(hero)
                || "illusioner".equals(hero) || "bogged".equals(hero) || "parched".equals(hero);
    }

    public static float costumeScale(String hero) {
        if ("giant".equals(hero)) return 1.25F;
        if ("vex".equals(hero)) return .68F;
        return "skeleton_horse_rider".equals(hero) ? .94F : "enderman".equals(hero) ? 1.14F : 1F;
    }

    public static float costumeLift(String hero) {
        if ("vex".equals(hero)) return .45F;
        return "skeleton_horse_rider".equals(hero) ? .22F : 0F;
    }

    /** Opts an additional humanoid costume style into multi-joint baking (1-line P1 migration hook). */
    public static void register(String style) {
        if (style != null && !style.isBlank()) ENABLED.add(style);
    }

    /** Returns true if {@code hero} is one of the P1+ heroes whose root pose is fully owned by {@link LayeredAnimator}. */
    public static boolean ownsFullRootPose(String hero) {
        return hero != null && ENABLED.contains(hero)
                && !"wither_skeleton".equals(hero) && !"stray".equals(hero);
    }

    /**
     * Converts {@code skeleton_archer.json} into a normalized {@code costume_meshes.json}-compatible
     * structure (asymmetric left bone pauldron + angled back bone-fletched quiver) and bakes it into
     * the exact 17-bone articulated humanoid rig!
     */
    public static ModelPart bakeSkeletonArcher(JsonObject archer) {
        JsonObject normalized = new JsonObject();
        normalized.addProperty("width", archer.get("width").getAsInt());
        normalized.addProperty("height", archer.get("height").getAsInt());
        JsonObject srcBones = archer.getAsJsonObject("bones");
        JsonObject dstBones = new JsonObject();

        for (String core : new String[]{"head", "body", "right_leg", "left_leg"}) {
            if (srcBones.has(core)) {
                JsonObject b = srcBones.getAsJsonObject(core);
                JsonObject copy = new JsonObject();
                copy.add("parent", b.get("parent"));
                copy.add("offset", b.getAsJsonArray("pivot"));
                copy.add("rotation", b.getAsJsonArray("rotation"));
                copy.add("boxes", b.getAsJsonArray("boxes").deepCopy());
                dstBones.add(core, copy);
            }
        }
        // Merge upper arm + forearm boxes into full arm space so standard ELBOW_Y=6 / WRIST_Y=4 split aligns 1:1 with Stray!
        for (String side : new String[]{"right", "left"}) {
            JsonObject arm = srcBones.getAsJsonObject(side + "_arm");
            JsonObject forearm = srcBones.getAsJsonObject(side + "_forearm");
            float fy = forearm.getAsJsonArray("pivot").get(1).getAsFloat();
            JsonArray combined = arm.getAsJsonArray("boxes").deepCopy();
            for (var elem : forearm.getAsJsonArray("boxes")) {
                JsonArray row = elem.getAsJsonArray().deepCopy();
                row.set(3, new com.google.gson.JsonPrimitive(row.get(3).getAsFloat() + fy));
                combined.add(row);
            }
            JsonObject dstArm = new JsonObject();
            dstArm.add("parent", arm.get("parent"));
            dstArm.add("offset", arm.getAsJsonArray("pivot"));
            dstArm.add("rotation", arm.getAsJsonArray("rotation"));
            dstArm.add("boxes", combined);
            dstBones.add(side + "_arm", dstArm);
        }
        // Reference Fig 1-1: Asymmetric left bone pauldron + diagonal sawtooth bone-fletched back quiver!
        if (srcBones.has("left_pauldron")) {
            JsonObject lp = srcBones.getAsJsonObject("left_pauldron");
            JsonObject copy = new JsonObject();
            copy.addProperty("parent", "left_arm");
            copy.add("offset", lp.getAsJsonArray("pivot"));
            copy.add("rotation", lp.getAsJsonArray("rotation"));
            copy.add("boxes", lp.getAsJsonArray("boxes").deepCopy());
            dstBones.add("left_pauldron", copy);
        }
        if (srcBones.has("quiver")) {
            JsonObject qv = srcBones.getAsJsonObject("quiver");
            JsonObject copy = new JsonObject();
            copy.addProperty("parent", "body");
            copy.add("offset", qv.getAsJsonArray("pivot"));
            JsonArray rot = qv.getAsJsonArray("rotation").deepCopy();
            // Angled ranger quiver cant across back
            if (Math.abs(rot.get(2).getAsFloat()) < 5.0F) {
                rot.set(2, new com.google.gson.JsonPrimitive(-18.0F));
            }
            copy.add("rotation", rot);
            copy.add("boxes", qv.getAsJsonArray("boxes").deepCopy());
            dstBones.add("quiver", copy);
        }
        normalized.add("bones", dstBones);
        return bake(normalized, "skeleton");
    }

    /**
     * Bakes a 17-bone articulated {@link ModelPart} tree from a {@code costume_meshes.json} humanoid entry.
     */
    public static ModelPart bake(JsonObject shape, String style) {
        if (shape == null || !shape.has("bones")) {
            throw new IllegalArgumentException("Missing bones for multi-joint costume: " + style);
        }
        int texW = shape.get("width").getAsInt();
        int texH = shape.get("height").getAsInt();
        JsonObject bones = shape.getAsJsonObject("bones");

        MeshDefinition mesh = new MeshDefinition();
        Map<String, PartDefinition> parts = new HashMap<>();
        Map<String, Map<Integer, JsonArray>> shaped = new HashMap<>();
        Map<String, CubeListBuilder> builders = new HashMap<>();
        Map<String, Integer> cubeCounts = new HashMap<>();

        // Prepare builders for every standard articulated bone
        for (String name : RigSkeleton.HUMANOID_BONES) {
            builders.put(name, CubeListBuilder.create());
            cubeCounts.put(name, 0);
        }

        // 1. Partition boxes from body, head, right_arm, left_arm, right_leg, left_leg into articulated segments
        if (bones.has("body")) {
            partitionBody(bones.getAsJsonObject("body"), builders, cubeCounts, shaped);
        }
        if (bones.has("head")) {
            copyBoxesWithOffset(bones.getAsJsonObject("head"), RigSkeleton.HEAD, 0.0F, 0.0F, 0.0F, builders, cubeCounts, shaped);
        }
        if (bones.has("right_arm")) {
            partitionLimb(bones.getAsJsonObject("right_arm"),
                    RigSkeleton.UPPER_ARM_R, RigSkeleton.FOREARM_R, RigSkeleton.HAND_R,
                    ELBOW_Y, ELBOW_Y + WRIST_Y, 9.3F, texH, builders, cubeCounts, shaped);
        }
        if (bones.has("left_arm")) {
            partitionLimb(bones.getAsJsonObject("left_arm"),
                    RigSkeleton.UPPER_ARM_L, RigSkeleton.FOREARM_L, RigSkeleton.HAND_L,
                    ELBOW_Y, ELBOW_Y + WRIST_Y, 9.3F, texH, builders, cubeCounts, shaped);
        }
        if (bones.has("right_leg")) {
            partitionLimb(bones.getAsJsonObject("right_leg"),
                    RigSkeleton.THIGH_R, RigSkeleton.SHIN_R, RigSkeleton.FOOT_R,
                    KNEE_Y, KNEE_Y + ANKLE_Y, 10.2F, texH, builders, cubeCounts, shaped);
        }
        if (bones.has("left_leg")) {
            partitionLimb(bones.getAsJsonObject("left_leg"),
                    RigSkeleton.THIGH_L, RigSkeleton.SHIN_L, RigSkeleton.FOOT_L,
                    KNEE_Y, KNEE_Y + ANKLE_Y, 10.2F, texH, builders, cubeCounts, shaped);
        }

        // 2. Construct the 17-bone hierarchical tree
        PartDefinition rootDef = mesh.getRoot().addOrReplaceChild(
                RigSkeleton.ROOT, builders.get(RigSkeleton.ROOT), PartPose.ZERO);
        PartDefinition pelvis = rootDef.addOrReplaceChild(
                RigSkeleton.PELVIS, builders.get(RigSkeleton.PELVIS), PartPose.offset(0.0F, PELVIS_Y, 0.0F));
        PartDefinition spine = pelvis.addOrReplaceChild(
                RigSkeleton.SPINE, builders.get(RigSkeleton.SPINE), PartPose.offset(0.0F, SPINE_OFFSET_Y, 0.0F));
        PartDefinition chest = spine.addOrReplaceChild(
                RigSkeleton.CHEST, builders.get(RigSkeleton.CHEST), PartPose.offset(0.0F, CHEST_OFFSET_Y, 0.0F));
        PartDefinition head = chest.addOrReplaceChild(
                RigSkeleton.HEAD, builders.get(RigSkeleton.HEAD), PartPose.ZERO);

        PartDefinition uArmR = chest.addOrReplaceChild(
                RigSkeleton.UPPER_ARM_R, builders.get(RigSkeleton.UPPER_ARM_R), PartPose.offset(-SHOULDER_X, SHOULDER_Y, 0.0F));
        PartDefinition fArmR = uArmR.addOrReplaceChild(
                RigSkeleton.FOREARM_R, builders.get(RigSkeleton.FOREARM_R), PartPose.offset(0.0F, ELBOW_Y, 0.0F));
        PartDefinition handR = fArmR.addOrReplaceChild(
                RigSkeleton.HAND_R, builders.get(RigSkeleton.HAND_R), PartPose.offset(0.0F, WRIST_Y, 0.0F));

        PartDefinition uArmL = chest.addOrReplaceChild(
                RigSkeleton.UPPER_ARM_L, builders.get(RigSkeleton.UPPER_ARM_L), PartPose.offset(SHOULDER_X, SHOULDER_Y, 0.0F));
        PartDefinition fArmL = uArmL.addOrReplaceChild(
                RigSkeleton.FOREARM_L, builders.get(RigSkeleton.FOREARM_L), PartPose.offset(0.0F, ELBOW_Y, 0.0F));
        PartDefinition handL = fArmL.addOrReplaceChild(
                RigSkeleton.HAND_L, builders.get(RigSkeleton.HAND_L), PartPose.offset(0.0F, WRIST_Y, 0.0F));

        PartDefinition thighR = pelvis.addOrReplaceChild(
                RigSkeleton.THIGH_R, builders.get(RigSkeleton.THIGH_R), PartPose.offset(-HIP_X, 0.0F, 0.0F));
        PartDefinition shinR = thighR.addOrReplaceChild(
                RigSkeleton.SHIN_R, builders.get(RigSkeleton.SHIN_R), PartPose.offset(0.0F, KNEE_Y, 0.0F));
        PartDefinition footR = shinR.addOrReplaceChild(
                RigSkeleton.FOOT_R, builders.get(RigSkeleton.FOOT_R), PartPose.offset(0.0F, ANKLE_Y, 0.0F));

        PartDefinition thighL = pelvis.addOrReplaceChild(
                RigSkeleton.THIGH_L, builders.get(RigSkeleton.THIGH_L), PartPose.offset(HIP_X, 0.0F, 0.0F));
        PartDefinition shinL = thighL.addOrReplaceChild(
                RigSkeleton.SHIN_L, builders.get(RigSkeleton.SHIN_L), PartPose.offset(0.0F, KNEE_Y, 0.0F));
        PartDefinition footL = shinL.addOrReplaceChild(
                RigSkeleton.FOOT_L, builders.get(RigSkeleton.FOOT_L), PartPose.offset(0.0F, ANKLE_Y, 0.0F));

        // Map legacy parent bone names onto their exact articulated equivalents so all costume ornaments attach cleanly!
        parts.put("body", chest);
        parts.put("head", head);
        parts.put("right_arm", uArmR);
        parts.put("left_arm", uArmL);
        parts.put("right_leg", thighR);
        parts.put("left_leg", thighL);
        parts.put(RigSkeleton.ROOT, rootDef);
        parts.put(RigSkeleton.PELVIS, pelvis);
        parts.put(RigSkeleton.SPINE, spine);
        parts.put(RigSkeleton.CHEST, chest);
        parts.put(RigSkeleton.UPPER_ARM_R, uArmR);
        parts.put(RigSkeleton.FOREARM_R, fArmR);
        parts.put(RigSkeleton.HAND_R, handR);
        parts.put(RigSkeleton.UPPER_ARM_L, uArmL);
        parts.put(RigSkeleton.FOREARM_L, fArmL);
        parts.put(RigSkeleton.HAND_L, handL);
        parts.put(RigSkeleton.THIGH_R, thighR);
        parts.put(RigSkeleton.SHIN_R, shinR);
        parts.put(RigSkeleton.FOOT_R, footR);
        parts.put(RigSkeleton.THIGH_L, thighL);
        parts.put(RigSkeleton.SHIN_L, shinL);
        parts.put(RigSkeleton.FOOT_L, footL);

        // 3. Re-parent all remaining ornament/accessory bones (ribs, cape, hood, scarf, quiver, tassets, spikes...)
        Set<String> coreReplaced = Set.of("body", "head", "right_arm", "left_arm", "right_leg", "left_leg");
        for (var entry : bones.entrySet()) {
            String name = entry.getKey();
            if (coreReplaced.contains(name)) continue;
            JsonObject bone = entry.getValue().getAsJsonObject();
            var parentElem = bone.get("parent");
            String parentKey = (parentElem == null || parentElem.isJsonNull()) ? RigSkeleton.CHEST : parentElem.getAsString();
            // Rebase accessory pivots into the joint that actually carries them.
            // The older authoring format attached even toes and fingertips to the shoulder/hip.
            float rebaseY = 0;
            boolean left = parentKey.startsWith("left_");
            if (name.equals("trade_purse") || name.equals("pelvis_left") || name.equals("pelvis_right")) {
                parentKey = RigSkeleton.PELVIS;
                rebaseY = PELVIS_Y;
            } else if (name.startsWith("mutant_finger_") || name.startsWith("mutant_thumb_")) {
                parentKey = left ? RigSkeleton.HAND_L : RigSkeleton.HAND_R;
                rebaseY = ELBOW_Y + WRIST_Y;
            } else if (name.equals("left_boot") || name.equals("right_boot")) {
                parentKey = left ? RigSkeleton.FOOT_L : RigSkeleton.FOOT_R;
                rebaseY = KNEE_Y + ANKLE_Y;
            } else if (name.startsWith("knee_trim_") || name.equals("left_shin") || name.equals("right_shin")) {
                parentKey = left ? RigSkeleton.SHIN_L : RigSkeleton.SHIN_R;
                rebaseY = KNEE_Y;
            }
            PartDefinition parent = parts.get(parentKey);
            if (parent == null) parent = chest;

            CubeListBuilder cubes = CubeListBuilder.create();
            JsonArray boxes = bone.getAsJsonArray("boxes");
            JsonObject corners = bone.has("corners") && bone.get("corners").isJsonObject()
                    ? bone.getAsJsonObject("corners") : null;
            for (int i = 0; i < boxes.size(); i++) {
                JsonArray row = boxes.get(i).getAsJsonArray();
                cubes.texOffs(row.get(0).getAsInt(), row.get(1).getAsInt())
                        .addBox(row.get(2).getAsFloat(), row.get(3).getAsFloat(), row.get(4).getAsFloat(),
                                row.get(5).getAsFloat(), row.get(6).getAsFloat(), row.get(7).getAsFloat());
                if (corners != null && corners.has(Integer.toString(i))) {
                    shaped.computeIfAbsent(name, ignored -> new HashMap<>())
                            .put(i, corners.getAsJsonArray(Integer.toString(i)));
                }
            }
            JsonArray offset = bone.getAsJsonArray("offset");
            JsonArray rot = bone.getAsJsonArray("rotation");
            PartPose pose = PartPose.offsetAndRotation(
                    offset.get(0).getAsFloat(), offset.get(1).getAsFloat() - rebaseY, offset.get(2).getAsFloat(),
                    (float) Math.toRadians(rot.get(0).getAsFloat()),
                    (float) Math.toRadians(rot.get(1).getAsFloat()),
                    (float) Math.toRadians(rot.get(2).getAsFloat()));
            parts.put(name, parent.addOrReplaceChild(name, cubes, pose));
        }

        ModelPart baked = LayerDefinition.create(mesh, texW, texH).bakeRoot();
        if (!shaped.isEmpty()) {
            baked.visit(new PoseStack(), (pose, path, index, cube) -> {
                String boneName = path.substring(path.lastIndexOf('/') + 1);
                Map<Integer, JsonArray> boneCorners = shaped.get(boneName);
                if (boneCorners != null && boneCorners.containsKey(index)) {
                    shapeFaces(cube, boneCorners.get(index));
                }
            });
        }
        return baked;
    }

    /**
     * Evaluates the actor's {@link LayeredAnimator} and applies the 17-bone pose directly onto the baked rig.
     */
    public static Map<String, BoneTransform> animate(ModelPart root, Function<String, ModelPart> lookup,
                                                     String style, int actorId, float ageTicks,
                                                     float walkPos, float walkSpeed,
                                                     float headPitchDeg, float headYawDeg, boolean preview, boolean seated) {
        root.getAllParts().forEach(ModelPart::resetPose);
        if (preview || actorId < 0) {
            if (!seated) return Map.of();
            LayeredAnimator rider = new LayeredAnimator(RigSkeleton.Archetype.HUMANOID);
            rider.setHero(style);
            rider.setSaddleMotion(BoneTransform.IDENTITY);
            var rest = rider.evaluate(0, LayeredAnimator.LocomotionInput.REST);
            RigSkeleton.applyPose(lookup, rest);
            return rest;
        }
        Map<String, BoneTransform> pose = evaluatePose(actorId, style, ageTicks, walkPos, walkSpeed, headPitchDeg, headYawDeg);
        RigSkeleton.applyPose(lookup, pose);

        // Preserve smooth cape/ornament/scarf/tasset secondary lagged motion
        ModelPart chest = lookup.apply(RigSkeleton.CHEST);
        if (chest != null) {
            float flex = Math.clamp(Math.abs(chest.xRot) + Math.abs(chest.yRot) * 0.4F + walkSpeed * 0.45F, 0.0F, 0.85F);
            float age = (float) (ageTicks * EngineClock.msPerTick(Minecraft.getInstance().level) / EngineClock.LEGACY_MS_PER_TICK);
            animateOrnament(chest, "ornament_left", 1, age, flex);
            animateOrnament(chest, "ornament_right", -1, age, flex);
            animateSecondaryCloth(lookup, style, walkPos, walkSpeed, age);
        }
        return pose;
    }

    /**
     * Evaluates (or reuses cached same-frame) L1-L5 pose for {@code actorId}.
     */
    public static Map<String, BoneTransform> evaluatePose(int actorId, float ageTicks,
                                                          float walkPos, float walkSpeed,
                                                          float headPitchDeg, float headYawDeg) {
        return evaluatePose(actorId, "", ageTicks, walkPos, walkSpeed, headPitchDeg, headYawDeg);
    }

    public static Map<String, BoneTransform> evaluatePose(int actorId, String style, float ageTicks,
                                                          float walkPos, float walkSpeed,
                                                          float headPitchDeg, float headYawDeg) {
        LayeredAnimator animator = ActorAnimatorStore.getOrCreate(actorId, RigSkeleton.Archetype.HUMANOID);
        if (style != null && !style.isEmpty()) animator.setHero(style);
        String rider = animator.hero();
        boolean seated = false;
        if ("skeleton_horse_rider".equals(rider) || "spider_jockey".equals(rider)) {
            seated = !"skeleton_horse_rider".equals(rider) || !SkeletonVisuals.hasStatus(actorId, "horse_dismounted_v6");
            var motion = MountedRiderMotion.prepare(actorId, rider, ageTicks, walkPos, walkSpeed, seated);
            var support = motion.rider();
            float ratio = "skeleton_horse_rider".equals(rider) ? 1.26F / costumeScale(rider) : 1F;
            animator.setSaddleMotion(seated ? BoneTransform.of(support.x() * ratio, support.y() * ratio,
                    support.z() * ratio, support.pitch(), support.yaw(), support.roll()) : null);
            if (Float.isFinite(motion.stride())) walkPos = motion.stride();
        }
        double nowMs = ActorAnimatorStore.nowMs(actorId);
        boolean airborne = false;
        boolean crouching = false;
        boolean dead = false;
        boolean aiming = false;
        boolean specialA = false;
        boolean specialB = false;
        float specialProgress = 0.0F;
        float fwdRatio = 1.0F;
        float strafeRatio = 0.0F;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            Entity entity = mc.level.getEntity(actorId);
            if (entity instanceof LivingEntity living) {
                airborne = !living.onGround() && !living.isInWater() && !living.isPassenger();
                crouching = living.isCrouching();
                dead = !living.isAlive() || living.deathTime > 0;
                double vx = living.getX() - living.xo;
                double vz = living.getZ() - living.zo;
                double hLen = Math.hypot(vx, vz);
                if (hLen > 1.0e-4) {
                    double rad = Math.toRadians(living.yBodyRot);
                    double fx = -Math.sin(rad), fz = Math.cos(rad);
                    double rx = -fz, rz = fx;
                    fwdRatio = (float) Math.clamp((vx * fx + vz * fz) / hLen, -1.0, 1.0);
                    strafeRatio = (float) Math.clamp((vx * rx + vz * rz) / hLen, -1.0, 1.0);
                }
                if (mc.player != null && actorId == mc.player.getId()) {
                    aiming = dev.mobarena.fullmod.client.SkeletonClient.lockedBasicTarget() >= 0;
                }
                String resolvedHero = (style != null && !style.isEmpty()) ? style : animator.hero();
                switch (resolvedHero) {
                    case "drowned" -> specialA = dev.mobarena.fullmod.visual.DrownedTide.active(living);
                    case "skeleton" -> specialA = SkeletonVisuals.hasStatus(actorId, "skeleton_stride_040");
                    case "zombified_piglin" -> specialA = dev.mobarena.fullmod.visual.SkeletonVisuals.hasStatus(actorId, "haste");
                    case "enderman" -> specialA = dev.mobarena.fullmod.visual.SkeletonVisuals.hasStatus(actorId, "enderman_cargo_060");
                    case "pillager" -> {
                        var ammo = dev.mobarena.fullmod.client.PillagerClient.ammoView(actorId);
                        if (ammo != null) {
                            specialA = ammo.reloading();
                            specialB = ammo.salvo();
                            specialProgress = ammo.reloadProgress();
                        } else {
                            specialB = dev.mobarena.fullmod.visual.SkeletonVisuals.hasStatus(actorId, "pillager_curtain_salvo");
                        }
                    }
                    default -> { }
                }
            }
        }
        double msPerTick = dev.mobarena.fullmod.engine.EngineClock.msPerTick(mc.level);
        var input = new LayeredAnimator.LocomotionInput(
                ageTicks * msPerTick,
                walkPos,
                walkSpeed,
                fwdRatio,
                strafeRatio,
                (float) Math.toRadians(headPitchDeg),
                (float) Math.toRadians(headYawDeg),
                airborne,
                crouching,
                dead,
                aiming,
                specialA,
                specialB,
                specialProgress
        );
        return RecallPose.layer(animator.evaluate(nowMs, input), rider, seated,
                dead || actorId < 0 ? -1 : RecallVisuals.progress(actorId));
    }

    /**
     * Transforms {@code pose} through the exact articulated hierarchy
     * {@code root -> pelvis -> spine -> chest -> upper_arm -> forearm -> hand}
     * so held weapons in {@code ItemInHandLayer} move 100% locked to the bending forearm/hand!
     *
     * <p>Returns true if the multi-joint hand chain was applied.</p>
     */
    public static boolean applyHeldWeaponChain(int actorId, String hero, HumanoidArm arm,
                                               PoseStack pose, float ageTicks, float walkPos,
                                               float walkSpeed, float headPitchDeg, float headYawDeg) {
        if (actorId < 0 || !enabled(hero)) return false;
        Map<String, BoneTransform> evaluated = evaluatePose(actorId, hero, ageTicks, walkPos, walkSpeed, headPitchDeg, headYawDeg);
        boolean left = arm == HumanoidArm.LEFT;
        float sideSign = left ? 1.0F : -1.0F;

        // Match the exact feet pivot used by the costume and its socket graph.
        float scale = costumeScale(hero) * ClientHitFeedback.flashScale(actorId);
        pose.translate(0F, 1.5F - costumeLift(hero), 0F);
        pose.scale(scale, scale, scale);
        pose.translate(0F, -1.5F, 0F);

        applyJointToPoseStack(pose, 0.0F, 0.0F, 0.0F, evaluated.get(RigSkeleton.ROOT));
        applyJointToPoseStack(pose, 0.0F, PELVIS_Y, 0.0F, evaluated.get(RigSkeleton.PELVIS));
        applyJointToPoseStack(pose, 0.0F, SPINE_OFFSET_Y, 0.0F, evaluated.get(RigSkeleton.SPINE));
        applyJointToPoseStack(pose, 0.0F, CHEST_OFFSET_Y, 0.0F, evaluated.get(RigSkeleton.CHEST));
        applyJointToPoseStack(pose, sideSign * SHOULDER_X, SHOULDER_Y, 0.0F,
                evaluated.get(left ? RigSkeleton.UPPER_ARM_L : RigSkeleton.UPPER_ARM_R));
        applyJointToPoseStack(pose, 0.0F, ELBOW_Y, 0.0F,
                evaluated.get(left ? RigSkeleton.FOREARM_L : RigSkeleton.FOREARM_R));
        applyJointToPoseStack(pose, 0.0F, WRIST_Y, 0.0F,
                evaluated.get(left ? RigSkeleton.HAND_L : RigSkeleton.HAND_R));

        // Standard ItemInHandLayer wrist-to-item basis (z=0 because we already walked 6+4=10px down the arm!)
        pose.mulPose(Axis.XP.rotationDegrees(-90.0F));
        pose.mulPose(Axis.YP.rotationDegrees(180.0F));
        pose.translate((left ? -1.0F : 1.0F) / 16.0F, 0.125F, 0.0F);
        return true;
    }

    private static void applyJointToPoseStack(PoseStack pose, float bindX, float bindY, float bindZ, BoneTransform tr) {
        float tx = bindX + (tr != null ? tr.tx() : 0.0F);
        float ty = bindY + (tr != null ? tr.ty() : 0.0F);
        float tz = bindZ + (tr != null ? tr.tz() : 0.0F);
        pose.translate(tx / 16.0F, ty / 16.0F, tz / 16.0F);
        if (tr != null) {
            if (tr.rx() != 0.0F || tr.ry() != 0.0F || tr.rz() != 0.0F) {
                pose.mulPose(new Quaternionf().rotationZYX(tr.rz(), tr.ry(), tr.rx()));
            }
            if (tr.sx() != 1.0F || tr.sy() != 1.0F || tr.sz() != 1.0F) {
                pose.scale(tr.sx(), tr.sy(), tr.sz());
            }
        }
    }

    private static void partitionBody(JsonObject bodyBone, Map<String, CubeListBuilder> builders,
                                      Map<String, Integer> counts, Map<String, Map<Integer, JsonArray>> shaped) {
        JsonArray boxes = bodyBone.getAsJsonArray("boxes");
        JsonObject corners = bodyBone.has("corners") && bodyBone.get("corners").isJsonObject()
                ? bodyBone.getAsJsonObject("corners") : null;
        for (int i = 0; i < boxes.size(); i++) {
            JsonArray row = boxes.get(i).getAsJsonArray();
            float y = row.get(3).getAsFloat();
            float h = row.get(6).getAsFloat();
            float yMid = y + h * 0.5F;
            // Lower hip/pelvis boxes (yMid >= 7.4px) anchor onto pelvis; ribcage/upper torso anchor onto chest!
            boolean isPelvis = yMid >= 7.4F;
            String target = isPelvis ? RigSkeleton.PELVIS : RigSkeleton.CHEST;
            float shiftY = isPelvis ? -PELVIS_Y : 0.0F;
            addBox(target, row.get(0).getAsInt(), row.get(1).getAsInt(),
                    row.get(2).getAsFloat(), y + shiftY, row.get(4).getAsFloat(),
                    row.get(5).getAsFloat(), h, row.get(7).getAsFloat(),
                    corners != null && corners.has(Integer.toString(i))
                            ? shiftCorners(corners.getAsJsonArray(Integer.toString(i)), 0.0F, shiftY, 0.0F) : null,
                    builders, counts, shaped);
        }
    }

    private static void copyBoxesWithOffset(JsonObject bone, String target, float dx, float dy, float dz,
                                            Map<String, CubeListBuilder> builders, Map<String, Integer> counts,
                                            Map<String, Map<Integer, JsonArray>> shaped) {
        JsonArray boxes = bone.getAsJsonArray("boxes");
        JsonObject corners = bone.has("corners") && bone.get("corners").isJsonObject()
                ? bone.getAsJsonObject("corners") : null;
        for (int i = 0; i < boxes.size(); i++) {
            JsonArray row = boxes.get(i).getAsJsonArray();
            addBox(target, row.get(0).getAsInt(), row.get(1).getAsInt(),
                    row.get(2).getAsFloat() + dx, row.get(3).getAsFloat() + dy, row.get(4).getAsFloat() + dz,
                    row.get(5).getAsFloat(), row.get(6).getAsFloat(), row.get(7).getAsFloat(),
                    corners != null && corners.has(Integer.toString(i))
                            ? shiftCorners(corners.getAsJsonArray(Integer.toString(i)), dx, dy, dz) : null,
                    builders, counts, shaped);
        }
    }

    /**
     * Partitions a 12px arm or leg bone cleanly across upper / lower / distal joints,
     * splitting any long cuboid straddling {@code splitY} (6px) with {@code 0.5px} overlap and split UVs!
     */
    private static void partitionLimb(JsonObject limbBone, String upperName, String lowerName, String distalName,
                                      float splitY, float distalPivotY, float distalThresholdY, int texH,
                                      Map<String, CubeListBuilder> builders, Map<String, Integer> counts,
                                      Map<String, Map<Integer, JsonArray>> shaped) {
        JsonArray boxes = limbBone.getAsJsonArray("boxes");
        JsonObject corners = limbBone.has("corners") && limbBone.get("corners").isJsonObject()
                ? limbBone.getAsJsonObject("corners") : null;
        for (int i = 0; i < boxes.size(); i++) {
            JsonArray row = boxes.get(i).getAsJsonArray();
            int u = row.get(0).getAsInt();
            int v = row.get(1).getAsInt();
            float x = row.get(2).getAsFloat();
            float y = row.get(3).getAsFloat();
            float z = row.get(4).getAsFloat();
            float w = row.get(5).getAsFloat();
            float h = row.get(6).getAsFloat();
            float d = row.get(7).getAsFloat();
            float yEnd = y + h;
            float yMid = y + h * 0.5F;
            boolean hasCustomCorners = corners != null && corners.has(Integer.toString(i));

            // Split long non-custom boxes that clearly span across the 6px elbow/knee joint!
            if (!hasCustomCorners && y < splitY - 0.5F && yEnd > splitY + 0.5F) {
                float upperEnd = Math.min(yEnd, splitY + JOINT_OVERLAP_HALF);
                float upperH = Math.max(0.25F, upperEnd - y);
                addBox(upperName, u, v, x, y, z, w, upperH, d, null, builders, counts, shaped);

                float lowerStart = Math.max(y, splitY - JOINT_OVERLAP_HALF);
                float lowerH = Math.max(0.25F, yEnd - lowerStart);
                int vShift = Math.max(0, Math.round(lowerStart - y));
                int maxV = Math.max(0, texH - Math.max(1, (int) Math.ceil(d + lowerH)));
                int lowerV = Math.min(v + vShift, maxV);
                addBox(lowerName, u, lowerV, x, lowerStart - splitY, z, w, lowerH, d, null, builders, counts, shaped);
                continue;
            }

            // Assign unsplit box to upper, lower, or distal (hand/foot) segment based on its center Y
            String target;
            float shiftY;
            if (yMid >= distalThresholdY) {
                target = distalName;
                shiftY = -distalPivotY;
            } else if (yMid >= splitY - 0.25F) {
                target = lowerName;
                shiftY = -splitY;
            } else {
                target = upperName;
                shiftY = 0.0F;
            }
            JsonArray shiftedCorners = hasCustomCorners
                    ? shiftCorners(corners.getAsJsonArray(Integer.toString(i)), 0.0F, shiftY, 0.0F) : null;
            addBox(target, u, v, x, y + shiftY, z, w, h, d, shiftedCorners, builders, counts, shaped);
        }
    }

    private static void addBox(String target, int u, int v, float x, float y, float z,
                               float w, float h, float d, JsonArray customCorners,
                               Map<String, CubeListBuilder> builders, Map<String, Integer> counts,
                               Map<String, Map<Integer, JsonArray>> shaped) {
        int idx = counts.get(target);
        builders.get(target).texOffs(u, v).addBox(x, y, z, w, h, d);
        if (customCorners != null) {
            shaped.computeIfAbsent(target, ignored -> new HashMap<>()).put(idx, customCorners);
        }
        counts.put(target, idx + 1);
    }

    private static JsonArray shiftCorners(JsonArray corners, float dx, float dy, float dz) {
        if (dx == 0.0F && dy == 0.0F && dz == 0.0F) return corners;
        JsonArray out = new JsonArray();
        for (int i = 0; i < corners.size(); i++) {
            JsonArray p = corners.get(i).getAsJsonArray();
            JsonArray copy = new JsonArray();
            copy.add(p.get(0).getAsFloat() + dx);
            copy.add(p.get(1).getAsFloat() + dy);
            copy.add(p.get(2).getAsFloat() + dz);
            out.add(copy);
        }
        return out;
    }

    private static void shapeFaces(ModelPart.Cube cube, JsonArray corners) {
        if (corners == null || corners.size() != 8) return;
        Vector3f[] points = new Vector3f[8];
        for (int i = 0; i < 8; i++) {
            JsonArray p = corners.get(i).getAsJsonArray();
            points[i] = new Vector3f(p.get(0).getAsFloat(), p.get(1).getAsFloat(), p.get(2).getAsFloat());
            if (!points[i].isFinite()) return;
        }
        for (int faceIndex = 0; faceIndex < cube.polygons.length; faceIndex++) {
            var face = cube.polygons[faceIndex];
            var vertices = face.vertices();
            for (int j = 0; j < vertices.length; j++) {
                var v = vertices[j];
                int corner = (v.x() == cube.maxX ? 4 : 0) | (v.y() == cube.maxY ? 2 : 0)
                        | (v.z() == cube.maxZ ? 1 : 0);
                Vector3f p = points[corner];
                vertices[j] = new ModelPart.Vertex(p.x, p.y, p.z, v.u(), v.v());
            }
            Vector3f d1 = new Vector3f(vertices[2].x() - vertices[0].x(), vertices[2].y() - vertices[0].y(), vertices[2].z() - vertices[0].z());
            Vector3f d2 = new Vector3f(vertices[3].x() - vertices[1].x(), vertices[3].y() - vertices[1].y(), vertices[3].z() - vertices[1].z());
            Vector3f normal = d1.cross(d2);
            if (normal.lengthSquared() > 0.0F) normal.normalize();
            else normal.set(face.normal());
            cube.polygons[faceIndex] = new ModelPart.Polygon(vertices, normal);
        }
    }

    private static void animateOrnament(ModelPart chest, String name, int side, float age, float flex) {
        if (!chest.hasChild(name)) return;
        ModelPart part = chest.getChild(name);
        part.yRot += side * (flex * 0.32F + (float) Math.sin(age * 0.17F) * 0.045F);
        part.xRot -= flex * 0.25F;
    }

    private static final String[] PLUMES = {
            "rider_plume_2_fall", "rider_plume_3_fall", "rider_plume_4_fall", "rider_plume_5_fall",
            "rider_plume_6_fall", "rider_plume_7_fall", "rider_plume_8_fall", "rider_plume_9_fall", "rider_plume_10_fall"};
    private static final String[] SCUTES = {
            "scale_right_0", "scale_left_0", "scale_right_1", "scale_left_1", "scale_right_2", "scale_left_2",
            "scale_right_3", "scale_left_3", "scale_right_4", "scale_left_4", "scale_right_5", "scale_left_5",
            "scale_right_6", "scale_left_6"};

    private static void trail(Function<String, ModelPart> lookup, String name, float pitch) {
        ModelPart piece = lookup.apply(name);
        if (piece != null) piece.xRot += pitch;
    }

    /** Secondary movement is local to each material and never moves a gameplay socket. */
    private static void animateSecondaryCloth(Function<String, ModelPart> lookup, String style, float walkPos, float walkSpeed, float age) {
        float spd = Math.clamp(walkSpeed, 0.0F, 1.0F);
        float phase = walkPos * 0.6662F;
        float sway = (float) Math.sin(age * .13F) * .025F + (float) Math.sin(phase * 2 - .45F) * spd * .055F;
        switch (style) {
            case "piglin" -> {
                trail(lookup, "quiver_bolt_0", sway);
                trail(lookup, "quiver_bolt_1", sway * .68F);
                trail(lookup, "quiver_bolt_2", sway * .45F);
                return;
            }
            case "piglin_brute" -> {
                // Move the sheets as units so embroidered hems cannot tear off.
                trail(lookup, "cape_right_sheet", spd * .22F + sway);
                trail(lookup, "cape_left_sheet", spd * .22F + sway * .85F);
                return;
            }
            case "iron_golem" -> {
                trail(lookup, "vine_0_tip", sway * 1.6F);
                trail(lookup, "vine_1_tip", -sway * 1.3F);
                trail(lookup, "vine_2_tip", sway);
                return;
            }
            case "warden" -> {
                trail(lookup, "feeler_left_4", sway);
                trail(lookup, "feeler_right_4", -sway);
                return;
            }
            case "mutant_zombie" -> {
                for (int i = 0; i < SCUTES.length; i++) {
                    trail(lookup, SCUTES[i], sway * .35F + (float) Math.sin(phase - i * .29F) * spd * .06F);
                }
                return;
            }
            case "skeleton_horse_rider" -> {
                for (int i = 0; i < PLUMES.length; i++) {
                    trail(lookup, PLUMES[i], spd * .19F + sway + (float) Math.sin(phase * 2 - i * .33F) * spd * .05F);
                }
                return;
            }
            case "spider_jockey" -> {
                trail(lookup, "rider_quiver_left", sway * .75F);
                trail(lookup, "rider_quiver_right", -sway * .75F);
                return;
            }
            default -> { }
        }
        // Hip tassets flare outward/upward when the corresponding thigh swings forward so legs never clip armor skirts!
        ModelPart thighR = lookup.apply(RigSkeleton.THIGH_R);
        ModelPart thighL = lookup.apply(RigSkeleton.THIGH_L);
        float flareR = thighR != null ? Math.max(0.0F, -thighR.xRot) * 0.55F : 0.0F;
        float flareL = thighL != null ? Math.max(0.0F, -thighL.xRot) * 0.55F : 0.0F;
        for (int i = 0; i < 3; i++) {
            ModelPart tR = lookup.apply("tasset_right_" + i);
            if (tR != null) {
                tR.zRot += 0.08F * spd + flareR * 0.35F;
                tR.xRot -= flareR * 0.55F;
            }
            ModelPart tL = lookup.apply("tasset_left_" + i);
            if (tL != null) {
                tL.zRot -= 0.08F * spd + flareL * 0.35F;
                tL.xRot -= flareL * 0.55F;
            }
        }
        // Lagged cape & scarf billowing behind while running
        for (int col = 0; col < 5; col++) {
            for (int seg = 0; seg < 4; seg++) {
                float lag = phase - seg * 0.55F - col * 0.18F;
                float billow = spd * (0.18F + seg * 0.09F) + (float) Math.sin(lag) * spd * (0.06F + seg * 0.035F)
                        + (float) Math.sin(age * 0.09F - seg * 0.4F) * 0.025F;
                ModelPart cR = lookup.apply("cape_right_" + col + "_" + seg);
                if (cR != null) cR.xRot += billow;
                ModelPart cL = lookup.apply("cape_left_" + col + "_" + seg);
                if (cL != null) cL.xRot += billow;
            }
        }
        for (int s = 0; s < 3; s++) {
            float scarfWave = spd * (0.22F + s * 0.10F) + (float) Math.sin(phase - s * 0.65F) * spd * 0.09F
                    + (float) Math.sin(age * 0.11F - s * 0.5F) * 0.035F;
            ModelPart sL = lookup.apply("scarf_" + s + "_-1");
            if (sL != null) sL.xRot += scarfWave;
            ModelPart sR = lookup.apply("scarf_" + s + "_1");
            if (sR != null) sR.xRot += scarfWave;
            // Zombified Piglin ragged legion skirt & Drowned hip kelp
            ModelPart zSkirtR = lookup.apply("ragged_skirt_right_" + s);
            if (zSkirtR != null) zSkirtR.xRot += scarfWave * 0.65F - flareR * 0.45F;
            ModelPart zSkirtL = lookup.apply("ragged_skirt_left_" + s);
            if (zSkirtL != null) zSkirtL.xRot += scarfWave * 0.65F - flareL * 0.45F;
            ModelPart hKelpR = lookup.apply("hip_kelp_-1_" + s);
            if (hKelpR != null) hKelpR.xRot += scarfWave * 0.72F - flareR * 0.35F;
            ModelPart hKelpL = lookup.apply("hip_kelp_1_" + s);
            if (hKelpL != null) hKelpL.xRot += scarfWave * 0.72F - flareL * 0.35F;
            // Enderman void coat tails
            ModelPart eCoatR = lookup.apply("void_coat_back_right_" + s + "_1");
            if (eCoatR != null) eCoatR.xRot += scarfWave * 0.85F;
            ModelPart eCoatL = lookup.apply("void_coat_back_left_" + s + "_1");
            if (eCoatL != null) eCoatL.xRot += scarfWave * 0.85F;
        }
        // Drowned wet back kelp strands & Pillager heavy trenchcoat flaps
        for (int col = 0; col < 13; col += 2) {
            for (int seg = 0; seg < 4; seg++) {
                ModelPart bk = lookup.apply("back_kelp_" + col + "_" + seg);
                if (bk != null) {
                    bk.xRot += spd * (0.12F + seg * 0.06F) + (float) Math.sin(age * 0.10F - seg * 0.45F + col * 0.2F) * 0.03F;
                }
            }
        }
        ModelPart pCoatR = lookup.apply("coat_right");
        if (pCoatR != null) pCoatR.xRot += spd * 0.16F - flareR * 0.30F;
        ModelPart pCoatL = lookup.apply("coat_left");
        if (pCoatL != null) pCoatL.xRot += spd * 0.16F - flareL * 0.30F;
    }
}
