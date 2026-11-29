package dev.mobarena.fullmod.client;

import net.minecraft.client.model.geom.ModelPart;

import java.util.function.Function;

/** Layer motion in model pixels, relative to the resting basalt stack and its fixed sole. */
final class MagmaCubePose {
    private static final String[] TIERS = {
            "layer_0", "layer_1", "layer_2", "layer_3", "layer_4", "layer_5", "layer_6", "layer_7"
    };
    // Both authored stacks span about 24 model pixels between base and crown.
    private static final float ARTICULATED_HEIGHT = 24;

    private MagmaCubePose() {}

    static void locomotion(Function<String, ModelPart> parts, float gait, float moving) {
        if (moving <= .001F) return;
        // Slower, weightier basalt hop rhythm instead of rapid jittery bouncing.
        float raw = Math.abs((float) Math.sin(gait * .46F));
        float lift = raw * (float) Math.sqrt(raw);
        // The body already supplies foot clearance. The stone seams follow
        // through at take-off and settle together at ground contact.
        articulate(parts, (.082F * lift - .024F * (1 - lift)) * moving,
                -.015F * lift * moving, 0, 0);
    }

    static void cast(Function<String, ModelPart> parts, String skill, boolean windup,
                     float charge, float pulse) {
        switch (skill) {
            case "spring" -> articulate(parts, windup ? -.06F * charge : .49F * pulse,
                    -.025F * pulse, 0, 0);
            case "vent" -> articulate(parts, .09F * charge, -.14F * charge, 0, 0);
            case "splash" -> articulate(parts, -.023F * charge, -.045F * pulse,
                    -1.45F * pulse, 0);
            case "caldera" -> articulate(parts, windup ? -.045F * charge : .16F * pulse,
                    0, 0, .045F * charge);
            default -> { }
        }
    }

    static void strike(Function<String, ModelPart> parts, float load, float hit, float follow) {
        articulate(parts, -.037F * load + .060F * hit, .040F * load - .085F * hit,
                .55F * load - 1.7F * hit - .35F * follow, 0);
    }

    private static void articulate(Function<String, ModelPart> parts, float extension,
                                   float pitch, float thrust, float twist) {
        // Passes retain different bones. Each tier uses only its own bind
        // height relative to the two-pixel sole, also in a core-only pass.
        for (int i = 1; i < TIERS.length; i++) {
            ModelPart part = parts.apply(TIERS[i]);
            if (part == null) continue;
            float height = Math.max(0, -part.getInitialPose().y() - 2);
            float t = Math.clamp(height / ARTICULATED_HEIGHT, 0, 1);
            part.y -= extension * height;
            part.xRot += pitch * t * t;
            part.z += thrust * t;
            part.yRot += twist * t;
        }
        ModelPart core = parts.apply("core");
        if (core != null) {
            // The central magma column remains anchored to the planted base,
            // including when a hit and a locomotion pose are layered.
            float halfHeight = Math.abs(core.getInitialPose().y());
            if (halfHeight > 1) {
                float stretch = extension * ARTICULATED_HEIGHT / (2 * halfHeight);
                core.yScale += stretch;
                core.y -= halfHeight * stretch;
            }
            core.z += thrust * .35F;
        }
    }
}
