package dev.mobarena.fullmod.client.rig;

import java.util.HashMap;
import java.util.Map;

import static dev.mobarena.fullmod.client.rig.BoneTransform.*;
import static dev.mobarena.fullmod.client.rig.RigSkeleton.*;

/** Visual-only, evaluated from the channel clock for the mesh, held items and distant actors alike. */
public final class RecallPose {
    private RecallPose() {}

    /** Cover the rising body and raised weapons without passing each breathing bob to the HUD. */
    public static double barLift(float progress) {
        if (!(progress > 0 && progress <= 1)) return 0;
        return .33 * smooth(progress, .08F, .30F)
                + .96 * smooth(progress, .72F, .92F) + .41 * smooth(progress, .88F, 1);
    }

    public static Map<String, BoneTransform> layer(Map<String, BoneTransform> base, String hero,
                                                    boolean mounted, float progress) {
        // The animator caches idle poses across material passes. Never write channel offsets into it.
        if (!(progress > 0 && progress <= 1)) return base;
        var pose = new HashMap<>(base);
        float enter = smooth(progress, 0, .10F);
        float open = smooth(progress, .09F, .30F);
        float dip = enter * (1 - open);
        float gather = smooth(progress, .78F, .93F);
        float lift = smooth(progress, .88F, 1);
        float breath = (float) Math.sin(progress * 8 * Math.PI) * open * (1 - gather);
        float rise = 2.7F * open + .62F * breath + 6.8F * lift;
        if (MultiJointHumanoidRig.enabled(hero)) {
            offset(pose, ROOT, ofTranslation(0, -rise / MultiJointHumanoidRig.costumeScale(hero), 0));
            target(pose, SPINE, .25F * dip - .09F * open, 0, 0, enter);
            target(pose, CHEST, .08F * dip - .045F * breath, 0, 0, enter);
            target(pose, HEAD, .29F * dip - .18F * open - .22F * lift, 0, 0, enter);
            if (mounted) {
                // World displacement must match after the horse and rider's different costume scales.
                float scale = "skeleton_horse_rider".equals(hero) ? 1.26F : 1;
                offset(pose, "mount_body", ofTranslation(0, -rise / scale, 0));
                offset(pose, "mount_head", ofRotation(.31F * dip - .16F * open, 0, 0));
            } else {
                offset(pose, PELVIS, ofTranslation(0, 1.8F * dip, 0));
            }
            for (int sign = -1; sign <= 1; sign += 2) {
                boolean left = sign > 0;
                // Cup the hands close, spread the elbows, then draw both arms up through the beam.
                target(pose, left ? UPPER_ARM_L : UPPER_ARM_R,
                        -.52F - .28F * open - 1.55F * gather, sign * (.35F - .24F * open),
                        -sign * (.20F + .92F * open + .07F * breath - .83F * gather), enter);
                target(pose, left ? FOREARM_L : FOREARM_R,
                        -1.07F + .63F * open, sign * (.37F - .29F * open), 0, enter);
                target(pose, left ? HAND_L : HAND_R, -.12F + .2F * open, 0, -sign * .15F, enter);
                if (!mounted) {
                    float bend = .55F * dip + (left ? .38F : .10F) * open * (1 - lift);
                    target(pose, left ? THIGH_L : THIGH_R, -bend, 0, -sign * .09F, enter);
                    target(pose, left ? SHIN_L : SHIN_R, 2 * bend, 0, 0, enter);
                    target(pose, left ? FOOT_L : FOOT_R, -bend + .25F * open, 0, 0, enter);
                }
            }
            return pose;
        }
        // Keep the authored wingbeats, tail motion and breathing underneath the gesture.
        offset(pose, BODY, of(0, .65F * dip - rise, 0, .09F * dip - .08F * open, 0, 0));
        if ("slime".equals(hero) || "magma_cube".equals(hero)) {
            float stretch = -.16F * dip + .10F * open + .06F * breath + .24F * lift;
            float width = (float) (1 / Math.sqrt(1 + stretch));
            offset(pose, BODY, ofScale(width, 1 + stretch, width));
            return pose;
        }
        offset(pose, hero.equals("elder_guardian") ? "eye" : HEAD,
                ofRotation(.28F * dip - .15F * open - .15F * lift, 0, 0));
        float tuck = .42F * open + .21F * gather;
        switch (hero) {
            case "shulker" -> offset(pose, "lid", ofTranslation(0, -2.9F * (open - gather), 0));
            case "guardian", "elder_guardian" -> {
                for (int i = 0; i < 3; i++) offset(pose, "tail_" + i, ofRotation(.41F * tuck, 0, 0));
            }
            case "zombie_nautilus", "ghast" -> {
                int count = hero.equals("ghast") ? 9 : 6;
                for (int i = 0; i < count; i++) {
                    offset(pose, "tentacle_" + i + "_mid", ofRotation(.65F * tuck, 0, 0));
                    offset(pose, "tentacle_" + i + "_tip", ofRotation(.9F * tuck, 0, 0));
                }
            }
            case "blaze" -> {
                for (int ring = 0; ring < 3; ring++) for (int i = 0; i < 4; i++) {
                    offset(pose, "rod_" + ring + "_" + i, ofTranslation(0, (ring - 1) * 2.4F * (open - gather), 0));
                }
            }
        }
        for (int sign = -1; sign <= 1; sign += 2) {
            String side = sign > 0 ? "left" : "right";
            switch (hero) {
                case "spider", "cave_spider", "silverfish", "endermite" -> {
                    int count = hero.endsWith("spider") ? 4 : 5;
                    for (int i = 0; i < count; i++) {
                        offset(pose, "leg_" + side + "_" + i, ofRotation((i < 2 ? -1 : 1) * .42F * tuck,
                                0, sign * (.52F * tuck - .23F * dip)));
                        offset(pose, "knee_" + side + "_" + i, ofRotation(0, 0, -sign * .58F * tuck));
                    }
                }
                case "ender_dragon", "ender_dragon_grounded", "phantom", "bee" -> {
                    float flare = .33F * open + .05F * breath - .46F * gather;
                    offset(pose, "wing_" + side, ofRotation(0, sign * .18F * gather, sign * flare));
                    if (hero.startsWith("ender_dragon")) {
                        offset(pose, "wing_elbow_" + side, ofRotation(0, 0, sign * .55F * flare));
                    }
                    String tip = hero.equals("bee") ? "wing_rear_" : "wingtip_";
                    offset(pose, tip + side, ofRotation(0, 0, sign * .62F * flare));
                }
                case "wither" -> offset(pose, "head_" + side, ofRotation(-.21F * open, sign * .23F * open, 0));
                case "breeze" -> offset(pose, "arm_" + side, ofRotation(-1.25F * tuck, 0, -sign * .6F * open));
                case "panda", "killer_rabbit", "creeper", "charged_creeper", "ravager",
                        "camel_husk", "hoglin", "zoglin", "zombie_horse" -> {
                    String fore = switch (hero) {
                        case "panda" -> "front_" + side + "_leg";
                        case "killer_rabbit" -> "front_leg_" + side;
                        case "creeper" -> "leg_front_" + side;
                        default -> side + "_front_leg";
                    };
                    offset(pose, fore, ofRotation(-tuck, 0, 0));
                    if (hero.equals("camel_husk") || hero.equals("hoglin") || hero.equals("zoglin")
                            || hero.equals("zombie_horse")) {
                        offset(pose, side + "_front_knee", ofRotation(tuck * 1.5F, 0, 0));
                    }
                }
            }
        }
        return pose;
    }

    private static float smooth(float p, float from, float to) {
        float t = Math.clamp((p - from) / (to - from), 0F, 1F);
        return t * t * (3 - 2 * t);
    }

    private static void target(Map<String, BoneTransform> pose, String bone, float x, float y, float z, float weight) {
        pose.put(bone, lerp(pose.get(bone), ofRotation(x, y, z), weight));
    }

    private static void offset(Map<String, BoneTransform> pose, String bone, BoneTransform delta) {
        pose.put(bone, add(pose.get(bone), delta, 1));
    }
}
