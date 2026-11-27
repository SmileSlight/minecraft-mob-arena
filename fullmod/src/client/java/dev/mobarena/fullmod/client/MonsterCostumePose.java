package dev.mobarena.fullmod.client;

import java.util.Set;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;
import dev.mobarena.fullmod.visual.SkeletonVisuals;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.Entity;

/** Frame-clock creature animation. All changes are visual; no entity bounds or motion are written. */
final class MonsterCostumePose {
    private static final Set<String> FLOATING = Set.of("bee", "blaze", "wither", "elder_guardian",
            "guardian", "ghast", "phantom", "ender_dragon");
    private static final Map<Entity, OrbitClock> ORBITS = new WeakHashMap<>();
    private static final Map<Entity, GaitClock> GAITS = new WeakHashMap<>();
    private static final class OrbitClock {
        float age, time;
        OrbitClock(float age) { this.age = age; this.time = age; }
    }
    private static final class GaitClock {
        float age, effective, rawStride, stride;
        GaitClock(float age, float effective, float stride) {
            this.age = age; this.effective = effective; this.rawStride = this.stride = stride;
        }
    }

    private MonsterCostumePose() {}

    static void animate(Function<String, ModelPart> p, String style, int actor, float age, float stride, float speed,
                        float headPitch, float headYaw, BonePose action) {
        if (actor >= 0) {
            float effective = (float)ClientHitFeedback.animationTicks(actor, age);
            stride = gaitTime(actor, age, effective, stride);
            age = effective;
        }
        var body = p.apply("body");
        var head = p.apply("head");
        if (body == null) return;
        speed = Math.clamp(speed, 0, 1);
        float weight = action.weight();
        float receiveScale = actor >= 0 ? FeedbackActionAdapters.receiveScaleY(actor) : 1;
        if (head != null) {
            head.xRot += radians(headPitch) * .45F + action.head().pitch() * weight * .4F;
            head.yRot += radians(headYaw) * .65F + action.head().yaw() * weight * .4F;
        }
        body.xRot += action.body().pitch() * weight * .16F;
        body.yRot += action.body().yaw() * weight * .20F;
        body.zRot += action.body().roll() * weight * .16F;
        if (FLOATING.contains(style)) {
            body.zRot += sin(age * .055F) * .018F;
        }
        float gait = stride * .78F;
        float swing = sin(gait) * speed * .65F;
        quadruped(p, swing);
        for (int i = 0; i < 4; i++) {
            for (String side : new String[]{"left", "right"}) {
                int sign = side.equals("left") ? 1 : -1;
                ModelPart leg = p.apply("leg_" + side + "_" + i);
                if (leg != null) {
                    float phase = gait + i * 1.6F + (sign < 0 ? (float)Math.PI : 0);
                    leg.yRot += sin(phase) * speed * .28F;
                    leg.zRot += -sign * Math.max(0, sin(phase + 1.57F)) * speed * .24F;
                }
            }
        }
        for (int i = 0; i < 7; i++) {
            turn(p, "tail_" + i, sin(age * .10F - i * .65F) * .09F + swing * .08F);
            turn(p, "segment_" + i, sin(age * .10F - i * .7F) * (.035F + speed * .075F));
        }
        wing(p, "wing_left", "wing_right", sin(age * (style.equals("bee") ? 2.4F : .21F))
                * (style.equals("bee") ? .77F : style.endsWith("grounded") ? .025F : .23F));
        wing(p, "wing_rear_left", "wing_rear_right", sin(age * 2.4F + .8F) * .64F);
        wing(p, "wingtip_left", "wingtip_right", sin(age * .21F - .7F) * .14F);
        for (int i = 0; i < 9; i++) {
            ModelPart tentacle = p.apply("tentacle_" + i);
            if (tentacle != null) {
                tentacle.xRot += sin(age * .075F + i * .65F) * .16F;
                tentacle.zRot += sin(age * .06F + i) * .12F;
            }
            pitch(p, "tentacle_" + i + "_mid", sin(age * .075F + i * .65F - .6F) * .15F);
            pitch(p, "tentacle_" + i + "_tip", sin(age * .075F + i * .65F - 1.2F) * .15F);
        }
        if (style.equals("blaze")) orbitRods(p, orbitTime(actor, age), weight);
        if (style.equals("wither")) {
            turn(p, "head_left", sin(age * .053F) * .12F);
            turn(p, "head_right", sin(age * .047F + 2) * .14F);
            pitch(p, "head_left", sin(age * .061F + 1) * .045F);
            pitch(p, "head_right", sin(age * .058F + 3) * .045F);
        }
        if (style.equals("guardian") || style.equals("elder_guardian")) {
            for (int i = 0; i < 12; i++) {
                var spike = p.apply("spike_" + (i < 10 ? "0" : "") + i);
                if (spike != null) spike.yScale *= 1 + sin(age * .065F + i * .27F) * .045F;
            }
        }
        if (style.equals("bee")) {
            for (int i = 0; i < 3; i++) {
                pitch(p, "leg_left_" + i, sin(age * .13F + i) * .09F);
                pitch(p, "leg_right_" + i, -sin(age * .13F + i) * .09F);
            }
        }
        if (style.equals("chicken_jockey")) {
            pitch(p, "leg_left", swing); pitch(p, "leg_right", -swing);
            pitch(p, "head", Math.abs(swing) * .16F);
        }
        if (style.equals("slime")) squash(body, (1 + sin(age * .12F) * .035F) * receiveScale);
        else if (style.equals("magma_cube")) squash(body, receiveScale);
        var clip = PlayerActions.actionView(actor);
        if (clip == null || !clip.hero().equals(style.replace("_grounded", ""))) return;
        float phase = clip.phase();
        float pulse = (float)Math.sin(phase * Math.PI) * clip.weight();
        float charge = clip.windup() ? clip.weight() : pulse;
        String skill = clip.skill();
        switch (style) {
            case "ender_dragon", "ender_dragon_grounded" -> {
                if (skill.equals("breath") || skill.equals("landed_jaws") || skill.equals("cloud")) {
                    pitch(p, "jaw", .78F * charge);
                    pitch(p, "neck_base", -.16F * charge);
                    pitch(p, "neck_upper", .12F * charge);
                }
                if (skill.equals("sweep") || skill.equals("seam")) {
                    wing(p, "wing_left", "wing_right", .8F * pulse);
                }
            }
            case "magma_cube" -> {
                float extension = skill.equals("spring") ? (clip.windup() ? -.16F : pulse) : 0;
                for (int i = 0; i < 8; i++) {
                    var layer = p.apply("layer_" + i);
                    if (layer != null) {
                        layer.y -= i * 2.3F * extension;
                        if (skill.equals("vent")) {
                            if (i >= 4) { layer.y -= 2.1F * charge; layer.xRot -= .13F * charge; }
                            else if (i == 3) layer.xRot += .20F * charge;
                        }
                    }
                }
                var core = p.apply("core");
                if (core != null) {
                    core.yScale *= 1 + .64F * Math.max(0, extension);
                    core.y -= 13.075F * (core.yScale - 1);
                }
            }
            case "slime" -> {
                float sy = 1;
                if (skill.equals("quiver")) sy = 1 + sin(phase * (float)Math.PI * 6) * .40F * clip.weight();
                if (skill.equals("springboard") || skill.equals("body_slam"))
                    sy = clip.windup() ? .67F : 1 + (.35F - phase * .70F) * clip.weight();
                squash(body, Math.clamp(sy, .667F, 1.407F) * receiveScale);
            }
            case "panda" -> {
                if (skill.equals("roll")) {
                    body.xRot += phase * (float)Math.PI * 4;
                    tuck(p, charge);
                } else if (skill.equals("nap")) {
                    body.xRot -= 1.42F * clip.weight();
                    body.y += 3 * clip.weight();
                    tuck(p, clip.weight());
                } else if (skill.equals("sneeze")) pitch(p, "head", -.45F * pulse);
            }
            case "killer_rabbit" -> {
                if (skill.equals("sneeze")) body.xRot -= phase * (float)Math.PI * 2 * clip.weight();
                if (skill.equals("grove")) {
                    pitch(p, "ear_left", -.8F * pulse); pitch(p, "ear_right", -.8F * pulse);
                    pitch(p, "front_leg_left", -1.0F * pulse); pitch(p, "front_leg_right", -1.0F * pulse);
                }
                pitch(p, "jaw", .4F * pulse);
            }
            case "ravager" -> {
                pitch(p, "neck", (skill.equals("uppercut") ? -.55F : .17F) * pulse);
                pitch(p, "jaw", (skill.equals("poppy") ? .85F : .35F) * charge);
            }
            case "blaze" -> {
                var core = p.apply("core");
                if (core != null && skill.equals("furnace")) {
                    core.xScale = core.zScale = 1 + .20F * charge;
                    core.yScale = 1 + .12F * charge;
                }
                if (skill.equals("salvo") || skill.equals("furnace")) pitch(p, "head", -.17F * pulse);
            }
            case "creeper", "charged_creeper" -> {
                float swell = skill.equals("overload") || skill.equals("defuse") ? charge : pulse * .25F;
                body.xScale = body.zScale = 1 + swell * .10F;
                pitch(p, "head", -.10F * charge);
            }
            case "guardian", "elder_guardian" -> {
                pitch(p, "tail_0", -.25F * pulse);
                var eye = p.apply("eye");
                if (eye != null) { eye.xScale = 1 + .12F * charge; eye.z -= .22F * charge; }
                for (int i = 0; i < 12; i++) {
                    var spike = p.apply("spike_" + (i < 10 ? "0" : "") + i);
                    if (spike != null) spike.yScale = 1 + .18F * charge;
                }
            }
            case "wither" -> {
                pitch(p, "jaw", .48F * charge);
                pitch(p, "jaw_left", .48F * charge); pitch(p, "jaw_right", .48F * charge);
                turn(p, "head_left", -.20F * charge); turn(p, "head_right", .20F * charge);
                if (skill.equals("storm")) {
                    var left = p.apply("head_left"); var right = p.apply("head_right");
                    if (left != null) { left.x -= 3 * charge; left.y -= 3 * charge; }
                    if (right != null) { right.x += 3 * charge; right.y -= 3 * charge; }
                }
            }
            case "ghast" -> {
                var mouth = p.apply("mouth");
                if (mouth != null) mouth.yScale = 1 + charge * .9F;
                pitch(p, "lid_left", .85F * charge); pitch(p, "lid_right", .85F * charge);
                var cover = p.apply("mouth_cover");
                if (cover != null) cover.y += 6 * charge;
            }
            case "phantom", "bee" -> {
                wing(p, "wing_left", "wing_right", .38F * pulse);
                if (style.equals("bee")) wing(p, "wing_rear_left", "wing_rear_right", .33F * pulse);
                if (style.equals("phantom") && skill.equals("dive")) body.xRot += .32F * pulse;
                if (style.equals("bee") && skill.equals("sting")) {
                    pitch(p, "abdomen", -.35F * charge);
                    var stinger = p.apply("stinger");
                    if (stinger != null) stinger.z += 1.8F * charge;
                }
            }
            case "chicken_jockey" -> {
                pitch(p, "head", -.65F * pulse);
                pitch(p, "jaw", .45F * pulse);
                var rider = p.apply("rider");
                if (rider != null && skill.equals("ironhide")) {
                    // The E cue briefly jumps the rider off and back onto its
                    // cosmetic mount; no persistent second actor is invented.
                    rider.x += 8 * pulse; rider.y += 8 * pulse;
                    rider.z += 3 * pulse; rider.xRot -= .3F * pulse;
                }
            }
            case "silverfish", "cave_spider", "spider" -> {
                pitch(p, "jaw_left", .35F * pulse); pitch(p, "jaw_right", .35F * pulse);
                if (style.equals("silverfish") && skill.equals("fault")) {
                    for (int i = 0; i < 7; i++) pitch(p, "segment_" + i, sin(i * .65F) * .19F * pulse);
                }
            }
            default -> { }
        }
    }

    private static void orbitRods(Function<String, ModelPart> p, float age, float action) {
        for (int layer = 0; layer < 3; layer++) for (int i = 0; i < 4; i++) {
            var rod = p.apply("rod_" + layer + "_" + i);
            if (rod == null) continue;
            var bind = rod.getInitialPose();
            float angle = age * (layer == 1 ? -.012F : .009F + layer * .002F);
            float c = (float)Math.cos(angle), s = sin(angle);
            float radius = 1 + action * .09F;
            rod.x = (bind.x() * c - bind.z() * s) * radius;
            rod.z = (bind.x() * s + bind.z() * c) * radius;
            rod.y += sin(age * .10F + i + layer * 1.1F) * .35F;
            rod.yRot += angle;
        }
    }

    private static float orbitTime(int actor, float age) {
        var level = Minecraft.getInstance().level;
        Entity entity = actor < 0 || level == null ? null : level.getEntity(actor);
        if (entity == null) return age;
        if (ORBITS.size() > 1024) ORBITS.clear();
        var clock = ORBITS.computeIfAbsent(entity, ignored -> new OrbitClock(age));
        float elapsed = Math.clamp(age - clock.age, 0, 40);
        // This observer-visible status is projected from the actual 50–89 heat
        // gate, so other players see the same acceleration without guessed heat.
        clock.time += elapsed * (SkeletonVisuals.hasStatus(actor, "blaze_hot_v6") ? 2 : 1);
        clock.age = age;
        return clock.time;
    }

    private static float gaitTime(int actor, float age, float effective, float stride) {
        var level = Minecraft.getInstance().level;
        Entity entity = level == null ? null : level.getEntity(actor);
        if (entity == null) return stride;
        if (GAITS.size() > 1024) GAITS.clear();
        var clock = GAITS.computeIfAbsent(entity, ignored -> new GaitClock(age, effective, stride));
        float elapsed = age - clock.age;
        if (elapsed < 0) { clock.stride = stride; clock.rawStride = stride; }
        else if (elapsed > .00001F) clock.stride += (stride - clock.rawStride)
                * Math.clamp((effective - clock.effective) / elapsed, 0, 1);
        clock.age = age; clock.effective = effective; clock.rawStride = stride;
        return clock.stride;
    }

    private static void squash(ModelPart body, float sy) {
        body.yScale = sy;
        body.xScale = body.zScale = 1 / (float)Math.sqrt(sy);
        body.y = 24 - (24 - body.getInitialPose().y()) * sy;
    }

    private static void tuck(Function<String, ModelPart> p, float amount) {
        pitch(p, "front_left_leg", 1.15F * amount); pitch(p, "front_right_leg", 1.15F * amount);
        pitch(p, "hind_left_leg", -1.15F * amount); pitch(p, "hind_right_leg", -1.15F * amount);
        pitch(p, "head", .18F * amount);
    }

    private static void quadruped(Function<String, ModelPart> p, float swing) {
        for (String name : new String[]{"left_front_leg", "front_left_leg", "leg_front_left", "front_leg_left",
                "right_hind_leg", "hind_right_leg", "leg_rear_right", "hind_leg_right"}) pitch(p, name, swing);
        for (String name : new String[]{"right_front_leg", "front_right_leg", "leg_front_right", "front_leg_right",
                "left_hind_leg", "hind_left_leg", "leg_rear_left", "hind_leg_left"}) pitch(p, name, -swing);
    }

    private static void wing(Function<String, ModelPart> p, String left, String right, float amount) {
        roll(p, left, amount); roll(p, right, -amount);
    }
    private static void pitch(Function<String, ModelPart> p, String name, float amount) {
        var part = p.apply(name); if (part != null) part.xRot += amount;
    }
    private static void turn(Function<String, ModelPart> p, String name, float amount) {
        var part = p.apply(name); if (part != null) part.yRot += amount;
    }
    private static void roll(Function<String, ModelPart> p, String name, float amount) {
        var part = p.apply(name); if (part != null) part.zRot += amount;
    }
    private static float sin(float angle) { return (float)Math.sin(angle); }
    private static float radians(float degrees) { return (float)Math.toRadians(degrees); }
}
