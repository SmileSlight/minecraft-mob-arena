package dev.mobarena.fullmod.client;

import java.util.function.Function;
import net.minecraft.client.model.geom.ModelPart;

/** Body motion underneath the authored attacks, casts, and secondary ornament tracks.
 *  Each material pass evaluates the same age and stride, even if it only contains a few bones. */
final class CreatureGaits {
    private static final float PI = (float) Math.PI;
    private static final String[] HIP = {"left_front_leg", "right_front_leg", "left_hind_leg", "right_hind_leg"};
    private static final String[] KNEE = {"left_front_knee", "right_front_knee", "left_hind_knee", "right_hind_knee"};
    private static final String[] VORTEX = {"vortex_0", "vortex_1", "vortex_2"};
    private static final String[] SEGMENTS = new String[7];
    private static final String[] FEET = new String[10], HOCKS = new String[10];
    static {
        for (int i = 0; i < SEGMENTS.length; i++) SEGMENTS[i] = "segment_" + i;
        for (int i = 0; i < FEET.length; i++) {
            String side = (i < 5 ? "left_" : "right_") + i % 5;
            FEET[i] = "leg_" + side;
            HOCKS[i] = "knee_" + side;
        }
    }

    private CreatureGaits() {}

    static boolean animate(Function<String, ModelPart> parts, String hero, float age, float stride,
                           float speed, float pitch, float yaw) {
        float gait = stride * .78F;
        float moving = Math.min(1, speed * 1.35F);
        switch (hero) {
            case "camel_husk", "zombie_horse", "zoglin", "hoglin" -> hooves(parts, hero, age, gait, moving);
            case "endermite" -> crawl(parts, age, gait, moving);
            case "breeze" -> cyclone(parts, age, moving);
            case "shulker" -> {
                // Keep the eye and the two halves together as they bob. The cast owns lid travel.
                var body = parts.apply("body");
                body.y += .34F * sin(age * .093F) - .38F * moving;
                body.zRot += .018F * sin(age * .092F + .9F);
                body.xRot += .010F * sin(age * .084F) + .049F * moving;
            }
            case "zombie_nautilus" -> swim(parts, age, moving);
            default -> { return false; }
        }
        var head = parts.apply("head");
        if (head != null) {
            // A shell constrains the gaze; it must not twist through the lid or the mantle.
            boolean shell = hero.equals("shulker") || hero.equals("zombie_nautilus");
            float limit = shell ? .13F : .40F;
            head.xRot += Math.clamp(pitch * .006F, -limit, limit);
            head.yRot += Math.clamp(yaw * .010F, -limit * 1.7F, limit * 1.7F);
        }
        return true;
    }

    private static void hooves(Function<String, ModelPart> parts, String hero, float age, float phase, float moving) {
        boolean camel = hero.equals("camel_husk");
        boolean horse = hero.equals("zombie_horse");
        boolean tall = camel || horse;
        float sway = sin(phase) * moving;
        float footfall = sin(phase * 2 - .36F) * moving;
        float breath = sin(age * (tall ? .077F : .101F)) * (1 - moving);
        float bob = (footfall - moving) * (horse ? .41F : .22F);
        var body = parts.apply("body");
        body.y += bob - .085F * breath;
        body.zRot += sway * (camel ? .027F : .013F);
        body.xRot += .006F * breath + (horse ? .016F : .011F) * footfall;
        var neck = parts.apply("neck");
        if (neck != null) {
            neck.xRot += .034F * breath + .063F * footfall;
            neck.yRot -= sway * (camel ? .068F : .030F);
        }
        var head = parts.apply("head");
        if (head != null) head.xRot -= footfall * .041F + .012F * breath;
        // The camel paces on the same side. The horse trots in diagonal pairs; boars
        // land the rear foot slightly late. Lift only on the forward return stroke.
        float span = horse ? .48F : camel ? .36F : hero.equals("zoglin") ? .42F : .38F;
        for (int i = 0; i < HIP.length; i++) {
            var leg = parts.apply(HIP[i]);
            if (leg == null) continue;
            boolean front = i < 2;
            float step = phase + (i % 2) * PI + (front ? 0 : camel ? -.38F : tall ? PI : PI - .29F);
            float swing = span * sin(step) * moving;
            float lift = Math.max(0, -cos(step)) * moving;
            float bend = lift * (front ? .65F : -.47F);
            leg.xRot += swing - .5F * bend;
            var knee = parts.apply(KNEE[i]);
            if (knee != null) knee.xRot += bend;
            // The sole pivots on its toe, then on its heel. Include the chain's
            // fore/aft offset and torso tilt so a wide hoof doesn't cut through the floor.
            float length = 24 - leg.getInitialPose().y();
            float arc = sin(swing);
            float toe = tall ? 1.96F : front ? 3.2F : 2.48F;
            float heel = tall ? front ? 1.29F : 1.94F : 2.15F;
            float contact = arc >= 0 ? toe * arc : -heel * arc;
            float tilt = (leg.z + length * arc) * body.xRot - leg.x * body.zRot;
            leg.y += length * (1 - cos(swing)) - contact - body.y + tilt - lift * (tall ? 1.42F : 1.10F);
        }
    }

    private static void crawl(Function<String, ModelPart> parts, float age, float gait, float moving) {
        float phase = 1.65F * gait;
        var body = parts.apply("body");
        body.y -= .045F * moving * Math.abs(sin(phase));
        float parentLift = 0;
        for (int i = 0; i < SEGMENTS.length; i++) {
            var ring = parts.apply(SEGMENTS[i]);
            if (ring == null) continue;
            float wave = phase - .77F * i;
            ring.yRot += .019F * sin(.085F * age - .45F * i) + .075F * moving * sin(wave);
            // These rings are nested. Use a relative displacement so one wave passes
            // down the carapace without adding every preceding crest to the last foot.
            float rise = .12F * moving * (1 + sin(wave - .84F));
            ring.y += parentLift - rise;
            parentLift = rise;
        }
        for (int i = 0; i < FEET.length; i++) {
            var leg = parts.apply(FEET[i]);
            if (leg == null) continue;
            int side = i < 5 ? 1 : -1;
            float beat = phase - 1.45F * (i % 5) + (side < 0 ? PI : 0);
            float lift = Math.max(0, cos(beat)) * moving;
            leg.yRot += side * sin(beat) * .365F * moving;
            leg.zRot -= side * lift * .24F;
            var knee = parts.apply(HOCKS[i]);
            if (knee != null) knee.zRot -= side * lift * .18F;
        }
    }

    private static void cyclone(Function<String, ModelPart> parts, float age, float moving) {
        var body = parts.apply("body");
        body.y += sin(age * .139F) * .58F - .27F * moving;
        body.xRot += .099F * moving;
        for (int i = 0; i < VORTEX.length; i++) {
            var ring = parts.apply(VORTEX[i]);
            if (ring == null) continue;
            // Velocity never multiplies absolute time, so acceleration cannot teleport the blades.
            ring.yRot += age * (i == 0 ? .091F : i == 1 ? -.139F : .183F);
            ring.y += .23F * sin(age * .21F - 1.1F * i);
            ring.zRot += .029F * sin(age * .14F + 2.1F * i);
        }
    }

    private static void swim(Function<String, ModelPart> parts, float age, float moving) {
        float beat = sin(age * .22F);
        var body = parts.apply("body");
        body.y += .63F * sin(age * .106F) + moving * .5F * beat;
        body.xRot += .026F * sin(age * .105F - .6F) + .072F * moving;
        body.zRot += .036F * sin(age * .079F);
        var spiral = parts.apply("spiral");
        if (spiral != null) spiral.xRot += .046F * sin(age * .097F - .75F) + .055F * moving * beat;
        float sweep = sin(age * .22F + 1.1F) * (.22F + .31F * moving);
        var left = parts.apply("wing_left");
        var right = parts.apply("wing_right");
        if (left != null) left.zRot += sweep;
        if (right != null) right.zRot -= sweep;
    }

    private static float sin(float value) { return (float) Math.sin(value); }
    private static float cos(float value) { return (float) Math.cos(value); }
}
