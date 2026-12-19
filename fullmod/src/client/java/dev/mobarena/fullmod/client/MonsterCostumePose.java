package dev.mobarena.fullmod.client;

import java.util.Set;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.lang.ref.WeakReference;
import dev.mobarena.fullmod.visual.SkeletonVisuals;
import dev.mobarena.fullmod.visual.SilverfishVisuals;
import dev.mobarena.fullmod.client.rig.ActorAnimatorStore;
import dev.mobarena.fullmod.client.rig.BoneTransform;
import dev.mobarena.fullmod.client.rig.LayeredAnimator;
import dev.mobarena.fullmod.client.rig.RecallPose;
import dev.mobarena.fullmod.client.rig.RigSkeleton;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.data.WitherCastOrigins;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.effect.MobEffects;
import dev.mobarena.fullmod.movement.ClimbSurface;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Frame-clock creature animation. All changes are visual; no entity bounds or motion are written. */
final class MonsterCostumePose {
    private static final Set<String> FLOATING = Set.of("bee", "blaze", "wither", "elder_guardian",
            "guardian", "ghast", "phantom", "ender_dragon");
    private static final Map<Entity, OrbitClock> ORBITS = new WeakHashMap<>();
    private static final Map<Entity, GaitClock> GAITS = new WeakHashMap<>();
    private static final Set<String> ARTHROPODS = Set.of("spider", "cave_spider", "silverfish");
    private static final String[] SIDES = {"left", "right"};
    private static final String[] ARC_ROOTS = {"storm_arc_upper", "storm_arc_middle", "storm_arc_lower"};
    private static final String[] ARC_CHAINS = {"storm_arc_upper", "storm_arc_middle", "storm_arc_lower_left",
            "storm_arc_lower_right", "skin_fissure_0", "skin_fissure_1", "skin_fissure_2", "skin_fissure_3", "skin_fissure_4"};
    private static final String[][] ARC_SEGMENTS = new String[ARC_CHAINS.length][16];
    static {
        for (int i = 0; i < ARC_CHAINS.length; i++) {
            for (int j = 0; j < ARC_SEGMENTS[i].length; j++) ARC_SEGMENTS[i][j] = ARC_CHAINS[i] + "_segment_" + j;
        }
    }
    private static final Map<Entity, WallClock> WALLS = new WeakHashMap<>();
    private static final Map<Entity, ChorusClock> CHORUS = new WeakHashMap<>();
    private record SlimeSplit(int serial, long landedNanos) {}
    private static final Map<Integer, SlimeSplit> SLIME_SPLITS = new java.util.HashMap<>();
    private static final class ChorusClock {
        final WeakReference<Entity> owner;
        float age, amount, frame = Float.NaN;
        ChorusClock(Entity owner,float age) { this.owner=new WeakReference<>(owner); this.age=age; }
    }
    private record WallContact(Vec3 normal, Vec3 point, double distance) {}
    private static final class WallClock {
        final WeakReference<Entity> owner;
        final String style;
        final Quaternionf lean = new Quaternionf();
        float age;
        float probeAge = Float.NaN;
        float poseAge = Float.NaN;
        List<WallContact> contacts = List.of();
        PartPose input, output;
        Vec3 normal = Vec3.ZERO, offset = Vec3.ZERO;
        WallClock(Entity owner, String style, float age) { this.owner = new WeakReference<>(owner); this.style = style; this.age = age; }
    }
    private static final class OrbitClock {
        final WeakReference<Entity> owner;
        float age, time, rawFrame = Float.NaN;
        OrbitClock(Entity owner, float age) { this.owner = new WeakReference<>(owner); this.age = age; this.time = age; }
    }
    private static final class GaitClock {
        final WeakReference<Entity> owner;
        float age, effective, rawStride, stride;
        GaitClock(Entity owner, float age, float effective, float stride) {
            this.owner = new WeakReference<>(owner);
            this.age = age; this.effective = effective; this.rawStride = this.stride = stride;
        }
    }

    private MonsterCostumePose() {}

    static void clear() { ORBITS.clear(); GAITS.clear(); WALLS.clear(); CHORUS.clear(); SLIME_SPLITS.clear(); }
    static void clear(int actor) {
        ORBITS.keySet().removeIf(entity -> entity.getId()==actor);
        GAITS.keySet().removeIf(entity -> entity.getId()==actor);
        WALLS.keySet().removeIf(entity -> entity.getId()==actor);
        CHORUS.keySet().removeIf(entity -> entity.getId()==actor);
        SLIME_SPLITS.remove(actor);
    }

    static void animate(Function<String, ModelPart> p, String style, int actor, float age, float stride, float speed,
                        float headPitch, float headYaw, BonePose action) {
        float riderFrame = age; // Raw extraction token, shared by normal/flash/scratch submissions.
        float renderPartial = Math.clamp(age - (float)Math.floor(age), 0, 1);
        headPitch = PlayerActions.renderPitch(actor,headPitch);
        headYaw = PlayerActions.renderHeadYaw(actor,headYaw);
        if (actor >= 0) {
            // Action hitstop and every procedural frequency below use legacy (50 ms) ticks.
            age *= (float) (EngineClock.msPerTick(Minecraft.getInstance().level) / EngineClock.LEGACY_MS_PER_TICK);
            float effective = (float)ClientHitFeedback.animationTicks(actor, age);
            stride = gaitTime(actor, age, effective, stride);
            age = effective;
        }
        var body = p.apply("body");
        if (body == null) return;
        RigSkeleton.Archetype type = RigSkeleton.archetypeFor(style);
        Map<String, BoneTransform> pose = Map.of();
        LayeredAnimator anim = null;
        if (actor >= 0 && type != null && type != RigSkeleton.Archetype.HUMANOID) {
            var level = Minecraft.getInstance().level;
            boolean airborne = false, crouching = false, dead = false, aiming = false;
            float fwdRatio = 1.0F, strafeRatio = 0.0F;
            if (level != null && level.getEntity(actor) instanceof LivingEntity living) {
                airborne = !living.onGround() && !living.isInWater() && !living.isPassenger();
                crouching = living.isCrouching();
                if ("spider".equals(style) && climbingSpider(living)) {
                    // Vertical motion alone gives Minecraft no walking stride.
                    stride = age * .58F;
                    speed = Math.max(speed, .78F);
                }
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
                if (Minecraft.getInstance().player != null && actor == Minecraft.getInstance().player.getId()) {
                    aiming = SkeletonClient.lockedBasicTarget() >= 0;
                }
            }
            anim = ActorAnimatorStore.getOrCreate(actor, type);
            anim.setHero(style);
            var loco = new LayeredAnimator.LocomotionInput(
                    age * EngineClock.LEGACY_MS_PER_TICK, stride, Math.clamp(speed, 0, 1),
                    fwdRatio, strafeRatio,
                    radians(headPitch), radians(headYaw), airborne, crouching, dead, aiming);
            pose = anim.evaluate(ActorAnimatorStore.nowMs(actor), loco);
        }
        if (!"spider".equals(style) || anim == null) {
            var clip = PlayerActions.actionView(actor);
            boolean authored = clip != null && anim != null && anim.handlesAction(clip.serial());
            // Fade the ambient flap with the sampled action, even when the gameplay
            // windup is instant or the same pose is submitted for several render passes.
            float wingMotion = anim == null ? 1F : switch (style) {
                case "bee" -> 1F - anim.fullBodyWeight("bee/wingbeat");
                case "phantom" -> 1F - anim.fullBodyWeight("phantom/climb");
                case "ender_dragon" -> 1F - anim.fullBodyWeight("ender_dragon/sweep");
                default -> 1F;
            };
            animateBase(p, style, actor, age, stride, speed, headPitch, headYaw, action,
                    riderFrame, renderPartial, body, clip, authored, wingMotion);
        }
        if ("silverfish".equals(style) && anim != null) {
            float fold = SilverfishVisuals.localCloakWeight(actor, renderPartial);
            if (fold > 0) tuckSilverfish(p, body, fold * (1 - anim.fullBodyWeight("silverfish/gnaw_charge")));
        }
        // Apply clips after the base so body compression, wing folds and material passes agree.
        RigSkeleton.applyPose(p, actor < 0 ? pose : RecallPose.layer(pose, style, false, RecallVisuals.progress(actor)));
        if (ARTHROPODS.contains(style)) wallPose(body, style, actor, age, renderPartial);
    }

    /** Crouch by folding the crest and opening the knees, leaving the ten-foot gait intact. */
    private static void tuckSilverfish(Function<String, ModelPart> p, ModelPart body, float fold) {
        if (fold <= .001F) return;
        body.y += .84F * fold;
        pitch(p, "head", -.072F * fold);
        for (int i = 0; i < 7; i++) pitch(p, "crest_" + i, -.52F * fold);
        for (var side : SIDES) {
            float signed = side.equals("left") ? fold : -fold;
            pitch(p, "antenna_" + side, -.61F * fold);
            turn(p, "jaw_" + side, -.12F * signed);
            turn(p, "tail_" + side, -.13F * signed);
            for (int i = 0; i < 5; i++) {
                roll(p, "leg_" + side + "_" + i, -.22F * signed);
                roll(p, "knee_" + side + "_" + i, .17F * signed);
            }
        }
    }

    private static void animateBase(Function<String, ModelPart> p, String style, int actor, float age,
                                    float stride, float speed, float headPitch, float headYaw,
                                    BonePose action, float riderFrame, float renderPartial, ModelPart body,
                                    PlayerActions.ActionView clip, boolean authored, float wingMotion) {
        var head = p.apply("head");
        boolean dragon = style.equals("ender_dragon") || style.equals("ender_dragon_grounded");
        speed = Math.clamp(speed, 0, 1);
        // These rigs have individual knee, fin or vortex chains. Do not double up their
        // procedural gait with the generic quadruped swing or the ghast's tentacle wave.
        if (CreatureGaits.animate(p, style, age, stride, speed, headPitch, headYaw)) return;
        float weight = authored ? 0F : action.weight();
        float receiveScale = actor >= 0 ? FeedbackActionAdapters.receiveScaleY(actor) : 1;
        if (head != null && !style.equals("wither")) {
            head.xRot += radians(headPitch) * .45F + action.head().pitch() * weight * .4F;
            head.yRot += radians(headYaw) * .65F + action.head().yaw() * weight * .4F;
        }
        if (!style.equals("wither")) {
            body.xRot += action.body().pitch() * weight * .16F;
            body.yRot += action.body().yaw() * weight * .20F;
            body.zRot += action.body().roll() * weight * .16F;
        }
        if (FLOATING.contains(style) && !style.equals("wither")) {
            body.zRot += sin(age * .055F) * .018F;
        }
        float gait = stride * .78F;
        float swing = sin(gait) * speed * .65F;
        // Organic breathing & subtle weight-shift polish for non-humanoid rigs.
        if (!dragon && !style.equals("wither") && !style.equals("slime") && !style.equals("magma_cube")) {
            float breath = sin(age * .085F);
            body.xRot += breath * .022F * (1 - speed * .5F) + speed * .045F;
            body.zRot += sin(gait) * speed * .042F + sin(age * .045F) * .014F * (1 - speed);
            if (!FLOATING.contains(style)) body.y -= Math.abs(sin(gait)) * speed * .36F;
            if (head != null) {
                head.xRot += breath * .018F * (1 - speed) - Math.abs(sin(gait)) * speed * .05F;
                head.yRot += sin(age * .042F) * .026F * (1 - speed) - sin(gait) * speed * .045F;
            }
        }
        if (!dragon) quadruped(p, swing, gait, speed);
        boolean silverfish = style.equals("silverfish");
        for (int i = 0; i < (silverfish ? 5 : 4); i++) {
            for (String side : SIDES) {
                int sign = side.equals("left") ? 1 : -1;
                ModelPart leg = p.apply("leg_" + side + "_" + i);
                if (leg != null) {
                    float phase = gait + i * 1.6F + (sign < 0 ? (float)Math.PI : 0);
                    float lift = Math.max(0, sin(phase + 1.57F)) * speed;
                    leg.yRot += sin(phase) * speed * .28F * (silverfish ? sign : 1);
                    leg.zRot -= sign * lift * .24F;
                    if (silverfish) roll(p, "knee_" + side + "_" + i, -sign * lift * .16F);
                }
            }
        }
        for (int i = 0; i < 7; i++) {
            if (!dragon) turn(p, "tail_" + i, sin(age * .10F - i * .65F) * .09F + swing * .08F);
            turn(p, "segment_" + i, sin(age * .10F - i * .7F) * (.035F + speed * .075F));
        }
        if (!dragon) wing(p, "wing_left", "wing_right", sin(age * (style.equals("bee") ? 2.4F : .21F))
                * (style.equals("bee") ? .77F : style.endsWith("grounded") ? .025F : .23F) * wingMotion);
        wing(p, "wing_rear_left", "wing_rear_right", sin(age * 2.4F + .8F) * .64F * wingMotion);
        if (!dragon) wing(p, "wingtip_left", "wingtip_right", sin(age * .21F - .7F) * .14F * wingMotion);
        if (dragon) dragonLocomotion(p, style.endsWith("grounded"), age, gait, speed, wingMotion);
        for (int i = 0; i < 9; i++) {
            ModelPart tentacle = p.apply("tentacle_" + i);
            if (tentacle != null) {
                tentacle.xRot += sin(age * .075F + i * .65F) * .16F;
                tentacle.zRot += sin(age * .06F + i) * .12F;
            }
            pitch(p, "tentacle_" + i + "_mid", sin(age * .075F + i * .65F - .6F) * .15F);
            pitch(p, "tentacle_" + i + "_tip", sin(age * .075F + i * .65F - 1.2F) * .15F);
        }
        if (style.equals("creeper")) {
            creeperFuse(p, age);
            // After the tank opens, keep a low running silhouette. Subsequent
            // attacks/charges still own their pose. Relax over the last 0.2 s.
            if (actor >= 0 && !authored && speed > .01F) {
                int left = SkeletonVisuals.statusRemainingTicks(actor, "creeper_burning_run_v8");
                if (left > 0) {
                    float lean = speed * Math.min(1F, left / (float)EngineClock.legacyTicksToEngine(4));
                    body.xRot += .112F * lean;
                    body.z -= 1.65F * lean;
                    pitch(p, "head", -.085F * lean);
                    pitch(p, "powder_tank", (.19F + sin(gait * 2) * .042F) * lean);
                    pitch(p, "fuse", -.29F * lean);
                    pitch(p, "brush", -.22F * lean);
                }
            }
        }
        if (style.equals("charged_creeper")) chargedArcs(p, actor, orbitTime(actor, age, riderFrame));
        if (style.equals("blaze")) {
            float fireTime = orbitTime(actor, age, riderFrame);
            orbitRods(p, fireTime, Math.max(action.weight(), Math.min(1F, speed * 2.2F)));
            riseBlazeSmoke(p, fireTime);
        }
        if (style.equals("wither")) {
            witherVortex(p, age);
            witherFormation(p,actor,age,riderFrame,renderPartial);
        }
        if (style.equals("ghast")) ghastTipSmoke(p, age);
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
        float gelScale = 1, gelHop = 0;
        if (style.equals("slime") || style.equals("magma_cube")) {
            boolean grounded = true;
            var level = Minecraft.getInstance().level;
            if (actor>=0 && level!=null && level.getEntity(actor) instanceof LivingEntity living)
                grounded = living.onGround() && !living.isInWater() && !living.isInLava();
            float moving = grounded ? Math.clamp(speed*2.5F,0,1) : 0;
            boolean magma = style.equals("magma_cube");
            float rawFlight = Math.abs(sin(gait * (magma ? .46F : 1.1F)));
            float flight = magma ? rawFlight * (float)Math.sqrt(rawFlight) : rawFlight;
            float elastic = magma ? .42F : 1;
            gelScale = 1+(-.18F*(1-flight)+.10F*flight)*moving*elastic;
            if (style.equals("slime")) gelScale += sin(age*.12F)*.025F*(1-moving);
            else gelScale += sin(age*.07F)*.016F*(1-moving);
            gelHop = (magma ? 2.15F : 3.5F)*flight*moving;
            if (style.equals("slime")) scaleSlime(body, slimePostSplitScale(actor), gelScale * receiveScale);
            else squash(body, gelScale * receiveScale);
            body.y -= gelHop;
            if (style.equals("magma_cube")) MagmaCubePose.locomotion(p, gait, moving);
            else {
                // Internal mass lags the rising shell, then settles through the landing.
                float recoil = sin(gait * 2.2F) * moving;
                var core = p.apply("core");
                if (core != null) {
                    core.y += .3F * recoil;
                    core.zRot += .025F * sin(gait) * moving;
                }
                var bubbles = p.apply("bubbles");
                if (bubbles != null) {
                    bubbles.y += .15F * sin(age * .085F) + .26F * recoil;
                    bubbles.x += .10F * sin(age * .067F);
                }
                var pebbles = p.apply("pebbles");
                if (pebbles != null) pebbles.y -= .20F * flight * flight * moving;
                if (style.equals("slime") && actor >= 0 && SkeletonVisuals.hasStatus(actor, "slime_bank_shot_knockback_v9")) {
                    float empowerPulse = 1.0F + 0.055F * sin(age * 0.34F);
                    var shell = p.apply("shell");
                    if (shell != null) {
                        shell.xScale *= 1.08F * empowerPulse;
                        shell.yScale *= 1.08F / (float) Math.sqrt(empowerPulse);
                        shell.zScale *= 1.08F * empowerPulse;
                    }
                    if (bubbles != null) {
                        bubbles.y += sin(age * 0.42F) * 0.28F;
                        bubbles.yRot += age * 0.09F;
                    }
                }
            }
        }
        if (style.equals("chicken_jockey")) MountedRiderMotion.chicken(p, actor, riderFrame, stride, speed);
        if (style.equals("bee")) {
            var needle = p.apply("stinger");
            if (needle != null) {
                boolean striking = clip != null && clip.hero().equals("bee") && clip.skill().equals("sting")
                        && (clip.windup() || clip.phase() * 18 < 8);
                needle.visible = actor < 0 || striking || !SkeletonVisuals.hasStatus(actor, "bee_stingless");
            }
        }
        if (clip == null || !clip.hero().equals(style.replace("_grounded", ""))) return;
        var basic = PlayerActions.basicView(actor);
        if (basic != null && basic.serial() == clip.serial() && clip.skill().isEmpty()) {
            if (!authored) basicAttack(p, style, basic);
            if (clip.frames() != null && style.equals("bee") && clip.frames().origin().equals("tail")) {
                float turn = basic.released() ? 1 - smooth(basic.recoveryProgress()) : smooth(basic.windupProgress());
                body.yRot += (float)Math.PI * turn;
            }
            return;
        }
        float phase = clip.phase();
        float pulse = (float)Math.sin(phase * Math.PI) * clip.weight();
        float charge = clip.windup() ? clip.weight() : pulse;
        String skill = clip.skill();
        // Continuous movement and shape changes need the real simulation phase, including early release.
        // Other authored skills own all joint rotations without the old generic cast pose underneath.
        boolean procedural = switch (style) {
            case "slime", "magma_cube", "creeper", "charged_creeper" -> true;
            // The prone channel and the forward kick have complete authored body tracks.
            // Layering the old pitch/backflip on top twists them through the terrain.
            case "panda" -> skill.equals("roll");
            case "bee" -> skill.equals("sting");
            default -> false;
        };
        if (authored && !procedural) return;
        if (!authored && clip.frames() != null) {
            float drive = CastFrames.stroke(phase) * clip.exitWeight();
            body.xRot += .075F * drive;
            switch (clip.frames().origin()) {
                case "mouth" -> {
                    pitch(p, "head", -.12F * drive); pitch(p, "neck_upper", .10F * drive);
                    pitch(p, "jaw", .23F * drive); pitch(p, "jaw_right", .15F * drive); pitch(p, "jaw_left", .15F * drive);
                }
                case "eye" -> {
                    turn(p, "tail_0", -.20F * drive); pitch(p, "head", -.065F * drive);
                    var eye = p.apply("eye");
                    if (eye != null) eye.z -= .60F * drive;
                }
                case "wing" -> {
                    wing(p, "wing_left", "wing_right", -.24F * drive);
                    wing(p, "wing_rear_left", "wing_rear_right", -.16F * drive);
                }
                case "claw", "forelimb", "hand", "weapon" -> {
                    pitch(p, "right_front_leg", -.30F * drive); pitch(p, "front_right_leg", -.30F * drive);
                    pitch(p, "front_leg_right", -.30F * drive); pitch(p, "leg_right_0", -.25F * drive);
                    pitch(p, "right_front_knee", .15F * drive); pitch(p, "front_paw_right", -.13F * drive);
                }
                case "tail" -> {
                    pitch(p, "abdomen", -.19F * drive); pitch(p, "tail_0", -.18F * drive);
                    turn(p, "tail_1", .24F * drive);
                    float turn = clip.windup() ? smooth(Math.clamp(phase / .40F, 0, 1))
                            : 1 - smooth(Math.clamp((phase - .57F) / .43F, 0, 1));
                    body.yRot += (float)Math.PI * turn * clip.exitWeight();
                }
                case "core" -> {
                    var core = p.apply("core");
                    if (core != null) core.y -= .42F * drive;
                }
                default -> {}
            }
        }
        switch (style) {
            case "ender_dragon", "ender_dragon_grounded" -> {
                dragonAction(p, style.endsWith("grounded"), skill, phase, charge, pulse);
            }
            case "magma_cube" -> MagmaCubePose.cast(p, skill, clip.windup(), charge, pulse);
            case "slime" -> {
                float sy = 1.0F;
                float uniformScale = slimePostSplitScale(actor);
                var core = p.apply("core");
                switch (skill) {
                    case "bank_shot" -> {
                        // Elastic repulsion puff-out wave
                        float wave = (float) Math.sin(phase * Math.PI * 2.0);
                        sy = 1.0F - 0.22F * wave * clip.weight();
                        uniformScale *= 1.0F + 0.14F * pulse;
                        if (core != null) core.z -= 0.75F * pulse;
                    }
                    case "body_slam" -> {
                        // Compress (squash) -> stretch tall in flight -> heavy pancake squash on landing -> elastic settle
                        if (clip.windup() || phase < 0.16F) {
                            float t = clip.windup() ? smooth(phase) : smooth(phase / 0.16F);
                            sy = 1.0F - 0.44F * t; // deep squash 0.56
                            body.xRot += 0.14F * t;
                        } else if (phase < 0.62F) {
                            float airT = (phase - 0.16F) / 0.46F;
                            float stretch = (float) Math.sin(airT * Math.PI);
                            sy = 0.72F + 0.76F * stretch; // tall vertical stretch up to 1.48 in flight
                            body.xRot += 0.24F * (float) Math.cos(airT * Math.PI);
                        } else if (phase < 0.84F) {
                            float landT = (phase - 0.62F) / 0.22F;
                            float slam = (float) Math.sin(landT * Math.PI);
                            sy = 1.0F - 0.48F * slam; // heavy landing impact squash down to 0.52
                        } else {
                            float recT = (phase - 0.84F) / 0.16F;
                            sy = 1.0F + 0.18F * (float) Math.sin(recT * Math.PI * 2.0) * (1.0F - recT);
                        }
                    }
                    case "springboard" -> {
                        // Inhale/tilt back -> snap forward to spit out the slime ball
                        if (clip.windup()) {
                            float t = smooth(phase);
                            sy = 1.0F - 0.24F * t;
                            uniformScale *= 1.0F + 0.10F * t;
                            body.xRot -= 0.28F * t;
                            if (core != null) core.z += 0.55F * t;
                        } else {
                            float spit = (float) Math.sin(Math.min(1.0F, phase * 2.2F) * Math.PI);
                            sy = 1.0F + 0.26F * spit;
                            body.xRot += 0.30F * spit;
                            if (core != null) core.z -= 1.15F * spit;
                        }
                    }
                    case "quiver" -> {
                        // Same squash windup as body_slam PLUS visibly growing bigger (1.44x) -> stretched leap ->
                        // on landing splits into 5 chunks and visibly becomes smaller (0.62x)!
                        if (clip.windup() || phase < 0.16F) {
                            float t = clip.windup() ? smooth(phase) : smooth(phase / 0.16F);
                            sy = 1.0F - 0.44F * t;
                            uniformScale = 1.0F + 0.44F * t;
                            body.xRot += 0.14F * t;
                        } else if (phase < 0.56F) {
                            float airT = (phase - 0.16F) / 0.40F;
                            float stretch = (float) Math.sin(airT * Math.PI);
                            sy = 0.72F + 0.72F * stretch;
                            uniformScale = 1.44F;
                            body.xRot += 0.22F * (float) Math.cos(airT * Math.PI);
                        } else {
                            // Landing & split! Latch smaller post-split size so it stays visibly smaller while fragments slam
                            long nowNs = MatchClient.visualNanos(System.nanoTime());
                            SlimeSplit prev = SLIME_SPLITS.get(actor);
                            if (prev == null || prev.serial != clip.serial()) {
                                SLIME_SPLITS.put(actor, new SlimeSplit(clip.serial(), nowNs));
                            }
                            float landT = Math.clamp((phase - 0.56F) / 0.24F, 0, 1);
                            float slam = (float) Math.sin(landT * Math.PI);
                            sy = 1.0F - 0.46F * slam;
                            uniformScale = 1.44F - 0.82F * smooth(Math.clamp((phase - 0.56F) / 0.12F, 0, 1));
                        }
                    }
                }
                scaleSlime(body, uniformScale, Math.clamp(sy, 0.50F, 1.50F) * receiveScale * gelScale);
                body.y -= gelHop;
            }
            case "panda" -> {
                if (skill.equals("roll")) {
                    float spin = phase * (float)Math.PI * 4;
                    if (clip.frames() != null) {
                        // Charging folds the paws underneath. The two forward rolls begin when travel actually releases.
                        float travel = smooth(Math.clamp((phase - .45F) / .55F, 0, 1));
                        spin = clip.windup() ? -.13F * charge : travel * (float)Math.PI * 4;
                    }
                    body.xRot += clip.exitWeight() < 1
                            ? (float)Math.IEEEremainder(spin, Math.PI * 2) * clip.exitWeight() : spin;
                    tuck(p, charge);
                } else if (skill.equals("nap")) {
                    body.xRot -= 1.42F * clip.weight();
                    body.y += 3 * clip.weight();
                    tuck(p, clip.weight());
                } else if (skill.equals("sneeze")) {
                    pitch(p, "head", -.45F * pulse);
                    pitch(p, "jaw", .22F * pulse);
                }
            }
            case "killer_rabbit" -> {
                if (skill.equals("sneeze")) {
                    if (clip.frames() == null) body.xRot -= phase * (float)Math.PI * 2 * clip.weight();
                    else if (clip.windup()) body.xRot += .16F * charge;
                    else {
                        float turn = smooth(Math.clamp((phase - .45F) / .55F, 0, 1)) * (float)Math.PI * 2;
                        body.xRot -= (float)Math.IEEEremainder(turn, Math.PI * 2) * clip.exitWeight();
                    }
                }
                if (skill.equals("grove")) {
                    pitch(p, "ear_left", -.8F * pulse); pitch(p, "ear_right", -.8F * pulse);
                    pitch(p, "front_leg_left", -1.0F * pulse); pitch(p, "front_leg_right", -1.0F * pulse);
                }
                pitch(p, "jaw", .4F * pulse);
            }
            case "ravager" -> {
                switch (skill) {
                    case "uppercut" -> {
                        pitch(p, "neck", -.55F * pulse);
                        pitch(p, "jaw", .25F * charge);
                    }
                    case "poppy" -> {
                        pitch(p, "neck", -.30F * pulse);
                        pitch(p, "jaw", .92F * charge);
                    }
                    case "repair" -> {
                        // Accelerating battering ram: head lowered, horns pointed forward, legs pumping progressively faster!
                        float w = clip.weight();
                        float lean = clip.windup() ? smooth(phase) * 0.65F * w : w;
                        pitch(p, "neck", 0.44F * lean);
                        pitch(p, "head", 0.28F * lean);
                        pitch(p, "jaw", -0.08F * lean);
                        body.xRot += 0.14F * lean;
                        if (!clip.windup()) {
                            // Smooth monotonic quadratic phase: starts slow and accelerates cleanly with zero jitter
                            float legCycle = (phase * 0.45F + phase * phase * 1.45F) * (float) (Math.PI * 2.0);
                            float ramSwing = sin(legCycle) * (0.45F + 0.45F * phase) * w;
                            pitch(p, "left_front_leg", ramSwing);
                            pitch(p, "right_front_leg", -ramSwing);
                            pitch(p, "left_hind_leg", -ramSwing * 0.92F);
                            pitch(p, "right_hind_leg", ramSwing * 0.92F);
                        }
                    }
                    case "watch" -> {
                        // Call of the Stampede: summoning roar on windup, then full-speed head-down siege charge!
                        float w = clip.weight();
                        if (clip.windup()) {
                            pitch(p, "neck", -0.35F * charge);
                            pitch(p, "jaw", 0.88F * charge);
                            body.xRot -= 0.12F * charge;
                        } else {
                            pitch(p, "neck", 0.38F * w);
                            pitch(p, "head", 0.22F * w);
                            body.xRot += 0.12F * w;
                            float gallop = sin(phase * (float) Math.PI * 7.0F) * 0.72F * w;
                            pitch(p, "left_front_leg", gallop);
                            pitch(p, "right_front_leg", -gallop * 0.85F);
                            pitch(p, "left_hind_leg", -gallop);
                            pitch(p, "right_hind_leg", gallop * 0.85F);
                        }
                    }
                    default -> {
                        pitch(p, "neck", .17F * pulse);
                        pitch(p, "jaw", .35F * charge);
                    }
                }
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
            }
            case "ghast" -> {
                var mouth = p.apply("mouth");
                if (mouth != null) mouth.yScale = 1 + charge * .9F;
                pitch(p, "lid_left", .85F * charge); pitch(p, "lid_right", .85F * charge);
                var cover = p.apply("mouth_cover");
                if (cover != null) cover.y += 6 * charge;
            }
            case "phantom", "bee" -> {
                if (style.equals("phantom")) {
                    switch (skill) {
                        case "bank" -> {
                            // Skill 2 (催眠星尘): rear up and rapidly flap/shake wings 3 times to release sleep dust
                            float env = sin(phase * (float) Math.PI);
                            float shake = sin(phase * (float) Math.PI * 6.0F) * env;
                            body.y -= 1.8F * env;
                            body.xRot -= 0.24F * env;
                            body.zRot += 0.14F * shake;
                            pitch(p, "head", 0.22F * env);
                            wing(p, "wing_left", "wing_right", 0.85F * shake);
                            wing(p, "wingtip_left", "wingtip_right", 0.65F * sin(phase * (float) Math.PI * 6.0F - 0.6F) * env);
                            pitch(p, "tail_0", 0.24F * env);
                            pitch(p, "tail_1", 0.18F * shake);
                        }
                        case "climb" -> {
                            // Skill 1 (掠影穿云): tuck wings tight then snap-spread forward into glide
                            float snap = sin(phase * (float) Math.PI);
                            body.xRot += 0.18F * snap;
                            wing(p, "wing_left", "wing_right", -0.55F * snap);
                            wing(p, "wingtip_left", "wingtip_right", -0.45F * snap);
                            pitch(p, "tail_0", -0.22F * snap);
                        }
                        case "dive" -> {
                            // Skill 3 (破梦俯冲): nose-down predatory stoop with swept-back wings
                            body.xRot += 0.42F * pulse;
                            wing(p, "wing_left", "wing_right", -0.42F * pulse);
                            wing(p, "wingtip_left", "wingtip_right", -0.35F * pulse);
                            pitch(p, "tail_0", -0.26F * pulse);
                        }
                        case "flyby" -> {
                            // Skill 4 (夜幕空袭): sleek delta-wing high-speed banking pass
                            body.xRot += 0.24F * pulse;
                            body.zRot += 0.28F * sin(phase * (float) Math.PI * 2.0F);
                            wing(p, "wing_left", "wing_right", -0.50F * pulse);
                            wing(p, "wingtip_left", "wingtip_right", -0.30F * pulse);
                        }
                        default -> {
                            wing(p, "wing_left", "wing_right", .38F * pulse);
                            wing(p, "wingtip_left", "wingtip_right", .24F * pulse);
                        }
                    }
                } else if (!authored) {
                    wing(p, "wing_left", "wing_right", .38F * pulse);
                    wing(p, "wing_rear_left", "wing_rear_right", .33F * pulse);
                }
                if (style.equals("bee") && skill.equals("sting")) {
                    float tick = phase * 18;
                    float coil = clip.windup() ? smooth(Math.clamp(tick / 4, 0, 1)) : 0;
                    float thrust = clip.windup() ? 0 : 1 - smooth(Math.clamp((tick - 5) / 4, 0, 1));
                    pitch(p, "abdomen", .26F * coil - .16F * thrust);
                    turn(p, "needle_sheath_left", .20F * coil + .32F * thrust);
                    turn(p, "needle_sheath_right", -.20F * coil - .32F * thrust);
                    var stinger = p.apply("stinger");
                    if (stinger != null) stinger.z += 2.0F * thrust - .75F * coil;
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
            case "silverfish" -> {
                switch (skill) {
                    case "gnaw" -> {
                        // Clip fallback: left jaw pivots about +X and extends along -Z.
                        float coil = clip.windup() ? smooth(phase) : 1F - smooth(Math.clamp(phase * 4F, 0F, 1F));
                        float snap = clip.windup() ? 0F : sin(Math.min(1F, phase * 2.25F) * (float) Math.PI);
                        turn(p, "jaw_left", -.60F * coil + .21F * snap);
                        turn(p, "jaw_right", .60F * coil - .21F * snap);
                        pitch(p, "jaw_left", -.15F * coil + .04F * snap);
                        pitch(p, "jaw_right", -.15F * coil + .04F * snap);
                        body.z += 1.4F * coil - 2.8F * snap;
                        body.y -= .52F * coil;
                        for (int i = 0; i < 7; i++) {
                            pitch(p, "segment_" + i, (i % 2 == 0 ? -.04F : .04F) * coil);
                            turn(p, "segment_" + i, sin(phase * 9F - i * .8F) * .08F * snap);
                        }
                        pitch(p, "leg_left_0", -.45F * coil); pitch(p, "leg_right_0", -.45F * coil);
                    }
                    case "sidetrack" -> {
                        // Burrow-call screech: digs front claws down then rears head & ripples segments tail-to-head
                        float dig = clip.windup() ? smooth(phase) : 0F;
                        float call = clip.windup() ? 0F : sin(Math.min(1F, phase * 1.35F) * (float) Math.PI);
                        body.xRot += .32F * dig - .36F * call;
                        body.y -= .55F * call;
                        float chitter = sin(phase * 22F) * .22F * call;
                        turn(p, "jaw_left", .38F * call + chitter);
                        turn(p, "jaw_right", -.38F * call - chitter);
                        for (int i = 0; i < 7; i++) {
                            pitch(p, "segment_" + i, sin(phase * 10F + i * .7F) * .18F * (dig + call));
                        }
                        for (int i = 0; i < 3; i++) {
                            pitch(p, "leg_left_" + i, (.45F * dig - .35F * call) * (i % 2 == 0 ? 1F : -1F));
                            pitch(p, "leg_right_" + i, (.45F * dig - .35F * call) * (i % 2 == 0 ? -1F : 1F));
                        }
                    }
                    case "masonry" -> {
                        // Seismic floor-heave: flattens & drums legs in windup, then violently arches upward to heave tiles
                        float drum = clip.windup() ? smooth(phase) : 0F;
                        float heave = clip.windup() ? 0F : sin(Math.min(1F, phase * 1.8F) * (float) Math.PI);
                        body.xRot += .16F * drum - .44F * heave;
                        body.y -= 1.15F * heave;
                        for (int i = 0; i < 7; i++) {
                            pitch(p, "segment_" + i, sin(phase * 24F + i) * .08F * drum - .15F * heave * (1F - i * .12F));
                        }
                        for (int i = 0; i < 5; i++) {
                            float tap = sin(phase * 28F + i * 1.3F) * .32F * drum;
                            pitch(p, "leg_left_" + i, tap + .28F * heave);
                            pitch(p, "leg_right_" + i, -tap + .28F * heave);
                        }
                    }
                    case "fault" -> {
                        // Tectonic fault slam: rears entire segmented spine high, then slams nose-to-tail into the earth
                        float rear = clip.windup() ? smooth(phase) : (1F - smooth(Math.clamp(phase * 2.2F, 0F, 1F)));
                        float slam = clip.windup() ? 0F : sin(Math.min(1F, phase * 2.0F) * (float) Math.PI);
                        body.xRot -= .42F * rear - .34F * slam;
                        body.y -= 1.25F * rear;
                        turn(p, "jaw_left", .50F * rear); turn(p, "jaw_right", -.50F * rear);
                        for (int i = 0; i < 7; i++) {
                            float wave = sin(i * .75F - phase * 12F);
                            pitch(p, "segment_" + i, -.16F * rear + wave * .26F * slam);
                        }
                    }
                    default -> {
                        pitch(p, "jaw_left", .35F * pulse); pitch(p, "jaw_right", .35F * pulse);
                    }
                }
            }
            case "cave_spider", "spider" -> {
                switch (skill) {
                    case "sac" -> {
                        // Curl spider abdomen downward & forward to launch the venom sac toward the target center!
                        pitch(p, "jaw_left", .35F * pulse); pitch(p, "jaw_right", .35F * pulse);
                        float aimBend = clip.windup() ? smooth(phase) : (1F - smooth(Math.clamp((phase - 0.18F) / 0.82F, 0F, 1F)));
                        float recoil = clip.windup() ? 0F : (float) Math.sin(Math.min(1F, phase * 3.5F) * Math.PI);
                        pitch(p, "abdomen", 0.56F * aimBend - 0.24F * recoil);
                        body.xRot -= 0.18F * aimBend;
                        body.y -= 0.45F * aimBend;
                    }
                    case "pounce" -> {
                        // Skill 1: Predator crouch windup -> airborne forward leap -> fang-bite landing slam!
                        if (clip.windup()) {
                            float crouch = smooth(phase);
                            body.xRot += 0.20F * crouch;
                            pitch(p, "abdomen", 0.30F * crouch);
                            pitch(p, "head", -0.22F * crouch);
                            turn(p, "jaw_left", 0.46F * crouch); turn(p, "jaw_right", -0.46F * crouch);
                            for (int i = 0; i < 4; i++) {
                                roll(p, "leg_left_" + i, -0.34F * crouch);
                                roll(p, "leg_right_" + i, 0.34F * crouch);
                                pitch(p, "leg_left_" + i, (i < 2 ? -0.28F : 0.24F) * crouch);
                                pitch(p, "leg_right_" + i, (i < 2 ? -0.28F : 0.24F) * crouch);
                            }
                        } else {
                            // First ~55% of clip: airborne pounce arc; final ~45%: landing bite impact & settle
                            float leap = sin(Math.clamp(phase / 0.58F, 0F, 1F) * (float) Math.PI);
                            float land = sin(Math.clamp((phase - 0.52F) / 0.38F, 0F, 1F) * (float) Math.PI);
                            body.xRot += -0.40F * leap + 0.24F * land;
                            body.y -= 1.55F * leap;
                            pitch(p, "abdomen", -0.26F * leap + 0.18F * land);
                            turn(p, "jaw_left", 0.52F * leap - 0.30F * land);
                            turn(p, "jaw_right", -0.52F * leap + 0.30F * land);
                            pitch(p, "leg_left_0", -0.78F * leap + 0.28F * land);
                            pitch(p, "leg_right_0", -0.78F * leap + 0.28F * land);
                            pitch(p, "leg_left_1", -0.52F * leap);
                            pitch(p, "leg_right_1", -0.52F * leap);
                            pitch(p, "leg_left_2", 0.48F * leap);
                            pitch(p, "leg_right_2", 0.48F * leap);
                            pitch(p, "leg_left_3", 0.65F * leap);
                            pitch(p, "leg_right_3", 0.65F * leap);
                        }
                    }
                    case "spool" -> {
                        // Skill 2: Abdomen curls forward-under aiming spinneret -> snappy silk launch -> braced tug-back!
                        if (clip.windup()) {
                            float curl = smooth(phase);
                            body.xRot -= 0.24F * curl;
                            body.y -= 0.72F * curl;
                            pitch(p, "abdomen", 0.72F * curl);
                            pitch(p, "spinnerets", 0.35F * curl);
                            pitch(p, "head", 0.20F * curl);
                            for (int i = 0; i < 4; i++) {
                                pitch(p, "leg_left_" + i, (i < 2 ? -0.18F : 0.26F) * curl);
                                pitch(p, "leg_right_" + i, (i < 2 ? -0.18F : 0.26F) * curl);
                            }
                        } else {
                            float snap = sin(Math.min(1F, phase * 2.8F) * (float) Math.PI);
                            float tug = 1F - smooth(Math.clamp((phase - 0.25F) / 0.75F, 0F, 1F));
                            body.xRot += 0.14F * snap - 0.16F * tug;
                            pitch(p, "abdomen", 0.46F * tug - 0.34F * snap);
                            turn(p, "jaw_left", 0.28F * snap); turn(p, "jaw_right", -0.28F * snap);
                            for (int i = 0; i < 2; i++) {
                                pitch(p, "leg_left_" + i, 0.24F * tug);
                                pitch(p, "leg_right_" + i, 0.24F * tug);
                            }
                        }
                    }
                    case "molt" -> {
                        // Skill 3: Crisp arched vault-back while shedding husk
                        float vault = sin(Math.min(1F, phase * 1.4F) * (float) Math.PI);
                        body.xRot -= 0.36F * vault;
                        body.y -= 1.20F * vault;
                        pitch(p, "abdomen", -0.32F * vault);
                        for (int i = 0; i < 4; i++) {
                            roll(p, "leg_left_" + i, 0.30F * vault);
                            roll(p, "leg_right_" + i, -0.30F * vault);
                        }
                    }
                    case "snare" -> {
                        // Skill 4: High rearing spin-weave during windup -> violent slam releasing giant orb-weaver web!
                        if (clip.windup()) {
                            float rear = smooth(phase);
                            body.xRot -= 0.32F * rear;
                            body.y -= 1.15F * rear;
                            pitch(p, "abdomen", -0.38F * rear);
                            turn(p, "jaw_left", 0.44F * rear); turn(p, "jaw_right", -0.44F * rear);
                            for (int i = 0; i < 4; i++) {
                                float drum = sin(phase * 22F + i * 1.4F) * 0.26F * rear;
                                pitch(p, "leg_left_" + i, drum + (i == 0 ? -0.48F * rear : 0F));
                                pitch(p, "leg_right_" + i, -drum + (i == 0 ? -0.48F * rear : 0F));
                            }
                        } else {
                            float slam = sin(Math.min(1F, phase * 2.2F) * (float) Math.PI);
                            body.xRot += 0.28F * slam;
                            pitch(p, "abdomen", 0.34F * slam);
                            for (int i = 0; i < 4; i++) {
                                roll(p, "leg_left_" + i, -0.38F * slam);
                                roll(p, "leg_right_" + i, 0.38F * slam);
                            }
                        }
                    }
                    default -> {
                        pitch(p, "jaw_left", .35F * pulse); pitch(p, "jaw_right", .35F * pulse);
                    }
                }
            }
            default -> { }
        }
    }

    /** Actual authored attack parts share the server-confirmed ordinary attack's three stages. */
    private static void basicAttack(Function<String, ModelPart> p, String style, PlayerActions.BasicView basic) {
        float load = basic.released() ? 0 : smooth(basic.windupProgress()) * basic.weight();
        float hit = basic.impulse() * basic.weight();
        if (basic.authoredPhase() >= 0) {
            float drive = CastFrames.stroke(basic.authoredPhase());
            load = Math.max(0, -drive) / .63F;
            hit = Math.max(0, drive);
            if (style.startsWith("ender_dragon")) {
                pitch(p, "right_front_leg", -.37F * drive);
                pitch(p, "right_front_knee", .22F * drive);
                pitch(p, "right_front_ankle", -.16F * drive);
            }
        }
        float follow = basic.released() ? (1-smooth(basic.recoveryProgress())) * basic.weight() : 0;
        float bite = .58F*load+.06F*follow; // Open during preparation; close on the confirmed contact.
        switch (style) {
            case "ender_dragon", "ender_dragon_grounded" -> {
                pitch(p,"jaw",bite - (style.endsWith("grounded") ? .11F : .15F)*hit);
                pitch(p,"neck_base",-.09F*load+.15F*hit);
                pitch(p,"neck_upper",.07F*load-.12F*hit); pitch(p,"head",-.06F*load+.14F*hit);
                if (!style.endsWith("grounded")) wing(p,"wing_left","wing_right",.08F*load-.16F*hit);
            }
            case "killer_rabbit", "ravager" -> {
                pitch(p,"jaw",bite); pitch(p,"head",-.14F*load+.18F*hit);
                if (style.equals("killer_rabbit")) {
                    pitch(p,"front_leg_left",-.35F*load-.65F*hit); pitch(p,"front_leg_right",-.35F*load-.65F*hit);
                    pitch(p,"front_paw_left",-.18F*hit); pitch(p,"front_paw_right",-.18F*hit);
                } else pitch(p,"neck",-.10F*load+.20F*hit);
            }
            case "panda" -> {
                pitch(p,"head",-.12F*load+.18F*hit);
                pitch(p,"jaw",.10F*load+.16F*hit);
                pitch(p,"front_right_leg",-.45F*load-.85F*hit); pitch(p,"front_left_leg",-.35F*load-.55F*hit);
            }
            case "creeper", "charged_creeper" -> {
                pitch(p,"head",-.18F*load+.24F*hit);
                var head = p.apply("head");
                if (head != null) head.z += .4F*load-1.4F*hit;
                String right = style.equals("creeper") ? "leg_front_right" : "right_front_leg";
                String left = style.equals("creeper") ? "leg_front_left" : "left_front_leg";
                pitch(p,right,-.22F*load-.16F*hit); pitch(p,left,-.22F*load-.16F*hit);
            }
            case "chicken_jockey" -> {
                pitch(p,"jaw",.30F*load+.04F*follow); pitch(p,"neck",-.08F*load+.20F*hit);
                // The visible blade is a child of this rider's left arm, not an invisible player hand.
                pitch(p,"rider_arm_left",-1.10F*load-.60F*follow);
                turn(p,"rider_arm_left",-.35F*load+.45F*hit); roll(p,"rider_blade",.30F*load-.60F*hit);
            }
            case "silverfish", "spider", "cave_spider" -> {
                float spread = .38F*load+.025F*follow;
                turn(p,"jaw_left",spread); turn(p,"jaw_right",-spread);
                pitch(p,"head",-.08F*load+.15F*hit);
                if (!style.equals("silverfish")) {
                    pitch(p,"leg_left_0",-.22F*load-.35F*hit); pitch(p,"leg_right_0",-.22F*load-.35F*hit);
                }
            }
            case "phantom", "bee" -> {
                pitch(p,"head",-.14F*load+.20F*hit);
                wing(p,"wing_left","wing_right",.18F*load-.36F*hit);
                if (style.equals("phantom")) wing(p,"wingtip_left","wingtip_right",.10F*load-.20F*hit);
                else {
                    wing(p,"wing_rear_left","wing_rear_right",.14F*load-.28F*hit);
                    turn(p,"mandible_left",.22F*load+.02F*follow); turn(p,"mandible_right",-.22F*load-.02F*follow);
                    pitch(p,"abdomen",-.15F*load+.20F*hit);
                    var stinger = p.apply("stinger"); if (stinger != null) stinger.z += .60F*hit;
                }
            }
            case "blaze" -> {
                pitch(p,"head",.05F*load-.12F*hit);
                var core = p.apply("core");
                if (core != null) { core.xScale *= 1+.12F*load+.20F*hit; core.zScale *= 1+.12F*load+.20F*hit; }
                for (int ring=0;ring<3;ring++) for (int rod=0;rod<4;rod++) {
                    var part = p.apply("rod_"+ring+"_"+rod);
                    if (part != null && !centredRod(part.getInitialPose())) {
                        part.xRot += .12F*load-.22F*hit;
                        part.z -= .60F*hit;
                    }
                }
            }
            case "wither" -> {
                pitch(p,"jaw",.32F*load+.18F*follow); pitch(p,"head",.05F*load-.14F*hit);
                pitch(p,"jaw_left",.12F*load+.06F*follow); pitch(p,"jaw_right",.12F*load+.06F*follow);
                turn(p,"head_left",-.12F*load-.05F*follow); turn(p,"head_right",.12F*load+.05F*follow);
                var core = p.apply("star_core");
                if (core != null) { core.xScale *= 1+.06F*load+.10F*hit; core.yScale *= 1+.06F*load+.10F*hit; }
            }
            case "guardian", "elder_guardian" -> {
                turn(p,"tail_0",-.18F*load+.30F*hit); turn(p,"tail_1",.12F*load-.22F*hit);
                var eye = p.apply(style.equals("guardian") ? "head" : "eye");
                if (eye != null) { eye.z += .25F*load-.65F*hit; eye.xScale *= 1+.12F*load+.08F*hit; }
                for (int i=0;i<12;i++) {
                    var spike = p.apply("spike_"+(i<10?"0":"")+i);
                    if (spike != null) spike.yScale *= 1+.12F*load+.20F*hit;
                }
            }
            case "ghast" -> {
                ModelPart mouth = p.apply("mouth"), cover = p.apply("mouth_cover");
                if (mouth != null) { mouth.yScale *= 1+.65F*load+.35F*follow; mouth.z -= .50F*hit; }
                if (cover != null) cover.y += 4*load+1.8F*follow;
                pitch(p,"head",.035F*load-.08F*hit);
            }
            case "magma_cube" -> MagmaCubePose.strike(p, load, hit, follow);
            case "slime" -> {
                var core = p.apply("core");
                if (core != null) { core.z -= .70F*hit; core.yScale *= 1+.12F*load+.18F*hit; core.xRot += .15F*load-.22F*hit; }
            }
            default -> { }
        }
    }

    /** Cosmetic smoke rises through the authored column; no particles/entities or alpha state are invented. */
    private static void riseBlazeSmoke(Function<String, ModelPart> p, float age) {
        final float top = 5.4F, tail = 1.15F, span = 16.5F * tail;
        float rise = age * (.042F * tail) % span;
        for (int i = 0; i < 25; i++) {
            ModelPart smoke = p.apply("smoke_" + i);
            if (smoke == null) continue;
            float phase = (smoke.getInitialPose().y() - top - rise + span) % span;
            smoke.y = top + phase;
            // Wider billows taper earlier instead of dragging a full-size
            // block through the extended tip. Its bounds include the longer
            // tail; the separate existing hover still lifts it in world space.
            float end = Math.clamp(Math.min(phase / (1.4F * tail), (span - phase) / (2.2F * tail)), 0, 1);
            float size = .08F + .92F * end * end * (3 - 2 * end);
            // Geometric contraction hides the wrap; transparency comes only
            // from the explicit smoke materials and their normal-light pass.
            smoke.xScale = smoke.yScale = smoke.zScale = size;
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
            if (!centredRod(bind)) rod.y += sin(age * .10F + i + layer * 1.1F) * .35F;
            rod.yRot -= angle;
        }
    }

    private static boolean centredRod(PartPose bind) {
        return bind.x() == 0 && bind.z() == 0;
    }

    private static float orbitTime(int actor, float age, float rawFrame) {
        var level = Minecraft.getInstance().level;
        Entity entity = actor < 0 || level == null ? null : level.getEntity(actor);
        if (entity == null) return age;
        if (ORBITS.size() > 1024) ORBITS.clear();
        var clock = ORBITS.get(entity);
        if (clock == null || clock.owner.get() != entity) {
            ORBITS.remove(entity); clock = new OrbitClock(entity, age); ORBITS.put(entity, clock);
        }
        // All opaque/transparent/emissive submissions of this extracted frame
        // share one sample. Re-accounting nano time in a later pass must not
        // advance the rods or smoke during actor-local hitstop.
        if (clock.rawFrame == rawFrame) return clock.time;
        if (rawFrame < clock.rawFrame) { clock.age = age; clock.time = age; }
        float elapsed = Math.clamp(age - clock.age, 0, 40);
        // This observer-visible status is projected from the actual 50–89 heat
        // gate, so other players see the same acceleration without guessed heat.
        clock.time += elapsed * (SkeletonVisuals.hasStatus(actor, "blaze_hot_v6") ? 2 : 1);
        // A tiny correction in animationTicks must not move this baseline
        // backwards and then count the same elapsed interval a second time.
        clock.age = Math.max(clock.age, age);
        clock.rawFrame = rawFrame;
        return clock.time;
    }

    private static float gaitTime(int actor, float age, float effective, float stride) {
        var level = Minecraft.getInstance().level;
        Entity entity = level == null ? null : level.getEntity(actor);
        if (entity == null) return stride;
        if (GAITS.size() > 1024) GAITS.clear();
        var clock = GAITS.get(entity);
        if (clock == null || clock.owner.get() != entity) {
            GAITS.remove(entity); clock = new GaitClock(entity, age, effective, stride); GAITS.put(entity, clock);
        }
        float elapsed = age - clock.age;
        if (elapsed < 0) { clock.stride = stride; clock.rawStride = stride; }
        else if (elapsed > .00001F) clock.stride += (stride - clock.rawStride)
                * Math.clamp((effective - clock.effective) / elapsed, 0, 1);
        clock.age = age; clock.effective = effective; clock.rawStride = stride;
        return clock.stride;
    }

    /** Visual-only envelope shared with frustum culling, never a collision radius.
     * Silverfish's approved 2.5x author rig needs the same 2.5x outward allowance. */
    static float wallCorrectionLimit(String style) {
        return style.equals("silverfish") ? 2.125F : .85F;
    }

    static boolean climbingSpider(LivingEntity living) {
        if (living == null || !living.isShiftKeyDown() || living.onGround() || living.isPassenger()
                || living.isInWater() || living.isInLava() || living.isFallFlying()) return false;
        // Remote observers may not receive a hidden vanilla effect. Animate only a rising,
        // sneaking actor with physical support in that case, never the lingering ambush buff.
        if (living.hasEffect(MobEffects.LEVITATION)) return true;
        return living != Minecraft.getInstance().player && living.getY() - living.yo > .002
                && ClimbSurface.touching(living);
    }

    /** Physical wall contacts drive this cosmetic tilt; it grants no climbing or movement. */
    private static void wallPose(ModelPart body, String style, int actor, float age, float partial) {
        var client = Minecraft.getInstance();
        if (actor < 0 || client.level == null || !(client.level.getEntity(actor) instanceof LivingEntity entity)) return;
        if (WALLS.size() > 1024) WALLS.clear();
        WallClock clock = WALLS.get(entity);
        if (clock == null || clock.owner.get() != entity || !clock.style.equals(style)) {
            WALLS.remove(entity); clock = new WallClock(entity, style, age); WALLS.put(entity, clock);
        }
        float frameAge = ClientHitFeedback.modelAge(entity.getId(), entity.tickCount + partial);
        if (frameAge < clock.poseAge) {
            clock = new WallClock(entity, style, age); WALLS.put(entity, clock);
        }
        PartPose input = body.storePose();
        if (clock.poseAge == frameAge && samePose(input, clock.input)) {
            body.loadPose(clock.output);
            return;
        }
        float elapsed = Math.clamp(age - clock.age, 0, 4);
        clock.age = age;
        boolean eligible = entity.isAlive() && !entity.isSpectator() && !entity.isPassenger()
                && !entity.isSleeping() && !entity.isFallFlying() && !entity.isInWater() && !entity.isInLava()
                && !ClientHover.active(actor);
        double vertical = Math.max(entity.getDeltaMovement().y, entity.getY() - entity.yo);
        boolean spiderClimb = style.equals("spider") && climbingSpider(entity) && vertical > -.035;
        boolean nativeClimb = entity.onClimbable()
                && (Math.abs(vertical) > .006 || entity.horizontalCollision);
        boolean climbing = eligible && !entity.onGround() && (spiderClimb || nativeClimb);
        AABB bounds = HumanoidCostumes.visualBounds(style).inflate(.045);
        double supportReach = ClimbSurface.reach(entity.getBbWidth());
        double correctionLimit = wallCorrectionLimit(style);
        double probeLimit = style.equals("silverfish") ? Math.max(1.6, correctionLimit + .12) : 1.6;
        double clearanceReach = Math.min(probeLimit, Math.max(supportReach, .12 + Math.hypot(
                Math.max(Math.abs(bounds.minX), Math.abs(bounds.maxX)), Math.max(Math.abs(bounds.minZ), Math.abs(bounds.maxZ)))));
        Vec3 renderPosition = entity.getPosition(partial);
        var prediction = ClientMotion.visualOffset(actor);
        renderPosition = renderPosition.add(prediction.x, prediction.y, prediction.z);
        boolean recovering = Math.abs(clock.lean.w) < .99999F || clock.offset.lengthSqr() > .000001;
        List<WallContact> contacts = List.of();
        if (eligible && (climbing || recovering)) {
            if (clock.probeAge != frameAge) {
                clock.contacts = wallContacts(entity, renderPosition, clearanceReach); clock.probeAge = frameAge;
            }
            contacts = clock.contacts;
        }
        WallContact support = null;
        double best = Double.POSITIVE_INFINITY;
        for (WallContact contact : contacts) {
            double actualDistance = entity.position().subtract(contact.point).dot(contact.normal);
            if (actualDistance < 0 || actualDistance > supportReach) continue;
            double continuity = contact.normal.dot(clock.normal) > .99 ? .045 : 0;
            if (contact.distance - continuity < best) { best = contact.distance - continuity; support = contact; }
        }
        Quaternionf target = new Quaternionf();
        if (climbing && support != null) {
            clock.normal = support.normal;
            target.rotationTo(new Vector3f(0, 1, 0), new Vector3f((float)clock.normal.x, 0, (float)clock.normal.z));
        }
        float follow = 1 - (float)Math.exp(-elapsed * (climbing && support != null ? .48F : .36F));
        clock.lean.slerp(target, follow).normalize();
        float yaw = Mth.rotLerp(partial, entity.yBodyRotO, entity.yBodyRot);
        // Avatar model space flips X/Y, then turns by body yaw. Conjugating the
        // world lean keeps wall attachment correct while the player's view turns.
        Quaternionf modelToWorld = new Quaternionf().rotationY(radians(180 - yaw)).rotateZ((float)Math.PI);
        Quaternionf localLean = new Quaternionf(modelToWorld).conjugate().mul(clock.lean).mul(modelToWorld);
        Vector3f center = new Vector3f((float)((bounds.minX + bounds.maxX) * 8),
                (float)(24 - (bounds.minY + bounds.maxY) * 8), (float)((bounds.minZ + bounds.maxZ) * 8));
        Vector3f position = new Vector3f(body.x, body.y, body.z).sub(center);
        localLean.transform(position).add(center);
        Quaternionf rotation = new Quaternionf(localLean)
                .mul(new Quaternionf().rotationZYX(body.zRot, body.yRot, body.xRot));
        Vector3f euler = rotation.getEulerAnglesZYX(new Vector3f());
        body.setRotation(euler.x, euler.y, euler.z);
        body.setPos(position.x, position.y, position.z);
        var bind = body.getInitialPose();
        Quaternionf inverseBind = new Quaternionf().rotationZYX(bind.zRot(), bind.yRot(), bind.xRot()).conjugate();
        BonePose receive = FeedbackActionAdapters.receive(actor);
        Quaternionf receiveRoot = new Quaternionf().rotationXYZ(receive.pitch() * receive.weight(),
                receive.yaw() * receive.weight(), receive.roll() * receive.weight());
        // All support planes, including the second face at a corner, constrain
        // the rotated visual bounds. Only the mesh moves out; the player does not.
        Vec3 correction = Vec3.ZERO;
        if (!contacts.isEmpty()) {
            for (WallContact contact : contacts) {
                double nearest = Double.POSITIVE_INFINITY;
                for (int x = 0; x < 2; x++) for (int y = 0; y < 2; y++) for (int z = 0; z < 2; z++) {
                    Vector3f corner = new Vector3f((float)((x == 0 ? bounds.minX : bounds.maxX) * 16),
                            (float)(24 - (y == 0 ? bounds.minY : bounds.maxY) * 16),
                            (float)((z == 0 ? bounds.minZ : bounds.maxZ) * 16)).sub(bind.x(), bind.y(), bind.z());
                    inverseBind.transform(corner);
                    rotation.transform(corner).add(position);
                    corner.set(-corner.x / 16, 1.5F - corner.y / 16, corner.z / 16);
                    corner.y -= .9F;
                    receiveRoot.transform(corner);
                    corner.y += .9F + receive.y() * receive.weight();
                    corner.x += receive.x() * receive.weight(); corner.z += receive.z() * receive.weight();
                    new Quaternionf().rotationY(radians(180 - yaw)).transform(corner);
                    Vec3 world = renderPosition.add(corner.x, corner.y, corner.z).add(correction);
                    nearest = Math.min(nearest, world.subtract(contact.point).dot(contact.normal));
                }
                if (nearest < .025) correction = correction.add(contact.normal.scale(Math.min(correctionLimit, .025 - nearest)));
            }
        }
        float release = 1 - (float)Math.exp(-elapsed * .36F);
        clock.offset = clock.offset.lerp(correction, release);
        // Do not interpolate into a supporting face while rotation is catching up.
        for (WallContact contact : contacts) {
            double missing = correction.subtract(clock.offset).dot(contact.normal);
            if (missing > 0) clock.offset = clock.offset.add(contact.normal.scale(missing));
        }
        Vector3f shift = new Vector3f((float)clock.offset.x, (float)clock.offset.y, (float)clock.offset.z);
        new Quaternionf().rotationY(-radians(180 - yaw)).transform(shift);
        new Quaternionf(receiveRoot).conjugate().transform(shift);
        body.x -= shift.x * 16; body.y -= shift.y * 16; body.z += shift.z * 16;
        clock.input = input; clock.output = body.storePose(); clock.poseAge = frameAge;
    }

    private static boolean samePose(PartPose a, PartPose b) {
        return b != null && a.x() == b.x() && a.y() == b.y() && a.z() == b.z()
                && a.xRot() == b.xRot() && a.yRot() == b.yRot() && a.zRot() == b.zRot();
    }

    private static List<WallContact> wallContacts(LivingEntity entity, Vec3 origin, double reach) {
        List<WallContact> contacts = new ArrayList<>(4);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockHitResult hit = ClimbSurface.probe(entity, origin, side, reach);
            if (hit == null) continue;
            Vec3 normal = hit.getDirection().getUnitVec3();
            Vec3 point = hit.getLocation();
            contacts.add(new WallContact(normal, point, origin.subtract(point).dot(normal)));
        }
        return contacts;
    }

    private static void squash(ModelPart body, float sy) {
        body.yScale = sy;
        body.xScale = body.zScale = 1 / (float)Math.sqrt(sy);
        body.y = 24 - (24 - body.getInitialPose().y()) * sy;
    }

    private static void scaleSlime(ModelPart body, float uniformScale, float sy) {
        float yScale = uniformScale * sy;
        float xzScale = uniformScale / (float) Math.sqrt(Math.max(0.35F, sy));
        body.yScale = yScale;
        body.xScale = xzScale;
        body.zScale = xzScale;
        body.y = 24 - (24 - body.getInitialPose().y()) * yScale;
    }

    private static float slimePostSplitScale(int actor) {
        SlimeSplit split = SLIME_SPLITS.get(actor);
        if (split == null) return 1.0F;
        double elapsedSec = (MatchClient.visualNanos(System.nanoTime()) - split.landedNanos) / 1_000_000_000.0;
        if (elapsedSec < 0 || elapsedSec > 3.0) {
            SLIME_SPLITS.remove(actor);
            return 1.0F;
        }
        // Stay visibly smaller (0.62x) for 2.1s while split fragments slam, then smoothly regrow over 0.9s
        if (elapsedSec < 2.1) return 0.62F;
        float regrow = smooth((float) ((elapsedSec - 2.1) / 0.9));
        return 0.62F + 0.38F * regrow;
    }

    /** Gentle local-clock plasma motion, compact when idle and hidden during active Q/W/E/R casts. */
    private static void chargedArcs(Function<String, ModelPart> p, int actor, float age) {
        boolean hide = actor >= 0 && dev.mobarena.fullmod.visual.GpuSkillFx.hasActiveSkill(actor);
        for (int i = 0; i < ARC_ROOTS.length; i++) {
            ModelPart arc = p.apply(ARC_ROOTS[i]);
            if (arc == null) continue;
            arc.visible = !hide;
            if (hide) continue;
            float phase = age * (.075F + .009F * i) + i * 2.17F;
            arc.yRot += sin(phase) * .07F;
            arc.y += sin(phase * 1.43F) * .13F;
            float breathe = .78F * (1 + sin(phase * 1.71F) * .018F);
            arc.xScale *= breathe;
            arc.zScale *= breathe;
        }
        for (int chain = 0; chain < ARC_CHAINS.length; chain++) {
            if (p.apply(ARC_CHAINS[chain]) == null) continue;
            for (int segment = 0; segment < ARC_SEGMENTS[chain].length; segment++) {
                ModelPart spark = p.apply(ARC_SEGMENTS[chain][segment]);
                if (spark == null) continue;
                if (hide && ARC_CHAINS[chain].startsWith("storm_arc_")) {
                    spark.visible = false;
                    continue;
                }
                float phase = age * .92F + chain * 1.71F + segment * 2.13F;
                // The translucent band and white core share this segment in both material passes.
                spark.visible = sin(phase) > -.68F;
                spark.x += sin(phase * 1.17F) * .09F;
                spark.y += sin(phase * 1.53F) * .12F;
                spark.z += sin(phase * .83F) * .08F;
                spark.zRot += sin(phase * 1.31F) * .018F;
            }
        }
    }

    private static void tuck(Function<String, ModelPart> p, float amount) {
        pitch(p, "front_left_leg", 1.15F * amount); pitch(p, "front_right_leg", 1.15F * amount);
        pitch(p, "hind_left_leg", -1.15F * amount); pitch(p, "hind_right_leg", -1.15F * amount);
        pitch(p, "head", .18F * amount);
    }

    /** Tip mist inherits each tentacle pose; only its local drift/size changes. */
    private static void ghastTipSmoke(Function<String, ModelPart> p, float age) {
        for (int i = 0; i < 9; i++) {
            ModelPart smoke = p.apply("tentacle_" + i + "_smoke");
            if (smoke == null) continue;
            float phase = age * .008F + i / 9F;
            phase -= (float)Math.floor(phase);
            float fade = Math.clamp(Math.min(phase / .14F, (1 - phase) / .22F), 0, 1);
            float size = fade * fade * (3 - 2 * fade);
            smoke.y = smoke.getInitialPose().y() - .35F * phase;
            smoke.xScale = smoke.yScale = smoke.zScale = size;
        }
    }

    /** Formation follows the real status intro; exit smoothing uses actor time. Mouth motion shares world time with release origins. */
    private static void witherFormation(Function<String,ModelPart> p,int actor,float age,float frame,float partial) {
        var level = Minecraft.getInstance().level;
        Entity entity = actor<0 || level==null ? null : level.getEntity(actor);
        int remaining = actor<0 ? 0 : SkeletonVisuals.statusRemainingTicks(actor,WitherCastOrigins.CHORUS);
        float desired = remaining>0 ? WitherCastOrigins.intro(WitherCastOrigins.CHORUS_TICKS-remaining+partial) : 0;
        float amount = desired;
        if (entity!=null) {
            if (CHORUS.size()>1024) CHORUS.clear();
            ChorusClock clock = CHORUS.get(entity);
            if (clock==null || clock.owner.get()!=entity || age<clock.age) {
                CHORUS.remove(entity); clock=new ChorusClock(entity,age); clock.amount=desired; CHORUS.put(entity,clock);
            }
            if (clock.frame!=frame) {
                float elapsed = Math.clamp(age-clock.age,0,4);
                clock.amount = remaining>0 ? desired : Math.max(0,clock.amount-elapsed/WitherCastOrigins.INTRO_TICKS);
                clock.age=age; clock.frame=frame;
            }
            amount=clock.amount;
        }
        ModelPart body = p.apply("body");
        if (body!=null) body.y-=WitherCastOrigins.BODY_LIFT_PIXELS*amount;
        float drift = sin(age * .066F);
        pitch(p, "tabard_front", -.032F * drift - .055F * amount);
        pitch(p, "tabard_back", .046F * sin(age * .066F - .9F) + .06F * amount);
        roll(p, "chain_left", .038F * sin(age * .09F));
        roll(p, "chain_right", .039F * sin(age * .09F - .75F));
        roll(p, "mantle_left", -.12F * amount);
        roll(p, "mantle_right", .12F * amount);
        double worldTicks = level==null ? age : MatchClient.gameTime(level.getGameTime())+partial;
        String[] heads = {"head_left","head","head_right"};
        for (int i=0;i<heads.length;i++) {
            ModelPart head = p.apply(heads[i]);
            if (head==null) continue;
            if (i!=1) {
                head.x+=(i==0?1:-1)*WitherCastOrigins.SIDE_SPREAD_PIXELS*amount;
                head.y-=WitherCastOrigins.SIDE_RISE_PIXELS*amount;
            }
            head.xRot+=WitherCastOrigins.headPitch(i,worldTicks);
            head.yRot+=WitherCastOrigins.headYaw(i,worldTicks);
        }
    }

    private static void witherVortex(Function<String, ModelPart> p, float age) {
        ModelPart ring = p.apply("smoke_vortex");
        if (ring != null) {
            ring.y = ring.getInitialPose().y() - .08F * (1 + sin(age * .035F));
        }
        for (int i = 0; i < 6; i++) {
            ModelPart wisp = p.apply("smoke_wisp_" + i);
            if (wisp == null) continue;
            var bind = wisp.getInitialPose();
            float phase = age * .006F + i / 6F;
            phase -= (float)Math.floor(phase);
            float fade = Math.clamp(Math.min(phase / .16F, (1 - phase) / .20F), 0, 1);
            float size = fade * fade * (3 - 2 * fade);
            wisp.y = bind.y() - .42F * phase;
            // Only the small wisps contract at wrap; the lower smoke ring remains.
            wisp.xScale = wisp.yScale = wisp.zScale = size;
        }
        float orbit = age * .008F % ((float)Math.PI * 2);
        float c = (float)Math.cos(orbit), s = sin(orbit);
        for (int i = 0; i < 8; i++) {
            ModelPart fragment = p.apply("bone_fragment_" + i);
            if (fragment == null) continue;
            var bind = fragment.getInitialPose();
            float radiusX = (i & 1) == 0 ? 11.6F : 13.6F;
            float x = bind.x() / radiusX, z = bind.z() / 7.8F;
            fragment.x = radiusX * (x * c - z * s);
            fragment.z = 7.8F * (x * s + z * c);
            fragment.y = bind.y() - .18F * (1 + sin(age * .045F + i * .7F));
            fragment.yRot = bind.yRot() + orbit;
        }
    }

    /** The neutral lit wick flickers and sheds authored smoke, without world particles or fire. */
    private static void creeperFuse(Function<String, ModelPart> p, float age) {
        ModelPart flame = p.apply("fuse_flame");
        if (flame != null) {
            flame.xScale = flame.zScale = 1 + sin(age * .73F) * .08F;
            flame.yScale = 1 + sin(age * .91F + .7F) * .12F;
            flame.zRot += sin(age * .47F) * .055F;
        }
        final float span = 4.25F;
        float rise = age * .045F % span;
        for (int i = 0; i < 6; i++) {
            ModelPart smoke = p.apply("fuse_smoke_" + i);
            if (smoke == null) continue;
            var bind = smoke.getInitialPose();
            float phase = (i * span / 6 + rise) % span;
            smoke.y = -2.55F - phase;
            smoke.x = bind.x() + sin(age * .061F + i * .9F) * .08F;
            smoke.z = bind.z() + sin(age * .047F + i * 1.3F) * .06F;
            float fade = Math.clamp(Math.min(phase / .55F, (span - phase) / .70F), 0, 1);
            float size = .06F + .94F * fade * fade * (3 - 2 * fade);
            // Contract near each wrap; smoke alpha is declared on its subtree.
            smoke.xScale = smoke.yScale = smoke.zScale = size;
        }
    }

    /**
     * 1:1 Shyvana-geometry Ender Dragon locomotion:
     * - Preserves EXACT 1:1 proportions from shyvana.glb (ZERO artificial head/torso/leg scaling!).
     * - Grounded: feet rest cleanly at Y=24.0 ground plane (body.y NEVER pushed below 0 so limbs NEVER sink into earth!),
     *   subtle predatory breathing, smooth quadruped prowl gait, and graceful tail sway.
     * - Airborne: elevated flight posture with fluid constant-frequency wingbeats (ZERO jitter!),
     *   aerodynamically swept legs, and sinuous aerial tail wave.
     */
    private static void dragonLocomotion(Function<String, ModelPart> p, boolean grounded,
                                         float age, float gait, float speed, float wingMotion) {
        float move = Math.clamp(speed, 0F, 1F);
        float beat = age * 0.115F;
        float serpWave = age * 0.095F;
        float idle = 1F - move;

        var body = p.apply("body");
        if (body != null) {
            if (grounded) {
                // Keep exact ground plane contact: body.y only lifts UP (-Y) slightly on stride, NEVER sinks (+Y) into ground!
                body.xRot += sin(age * .068F) * .018F * idle + move * .028F;
                body.zRot += sin(gait) * move * .045F;
                body.yRot += sin(gait) * move * .038F;
                body.y -= Math.abs(sin(gait)) * move * .38F + (0.5F + 0.5F * sin(age * .068F)) * .08F * idle;
            } else {
                // Airborne hover/glide: gently lifted chest & rhythmic wingbeat bob
                body.xRot += -.08F - move * .045F + sin(beat) * .035F;
                body.yRot += sin(serpWave) * (.042F + move * .058F);
                body.zRot += sin(serpWave - .5F) * (.032F + move * .055F);
                body.y -= 2.2F + sin(beat - .25F) * .75F;
            }
        }

        // Expressive natural neck & head motion (preserving Shyvana's exact 1:1 head/neck silhouette!)
        if (grounded) {
            pitch(p, "neck_base", sin(age * .068F - .3F) * .032F * idle + sin(gait * 2) * move * .036F);
            pitch(p, "neck_upper", -sin(age * .068F - .8F) * .028F * idle - sin(gait * 2 - .4F) * move * .030F);
            pitch(p, "head", sin(age * .068F - 1.2F) * .024F * idle + Math.abs(sin(gait)) * move * .028F);
            turn(p, "neck_base", sin(age * .045F) * .055F * idle - sin(gait) * move * .058F);
            turn(p, "neck_upper", sin(age * .045F - .55F) * .048F * idle - sin(gait - .4F) * move * .050F);
            turn(p, "head", sin(age * .045F - 1.0F) * .040F * idle + sin(gait) * move * .062F);
            pitch(p, "jaw", (.5F + .5F * sin(age * .092F - .6F)) * (.048F + move * .035F));
        } else {
            pitch(p, "neck_base", -.10F + sin(beat - .4F) * .044F);
            pitch(p, "neck_upper", .11F - sin(beat - .9F) * .040F);
            pitch(p, "head", -.03F + sin(beat - 1.3F) * .036F);
            turn(p, "neck_base", sin(serpWave - .55F) * (.052F + move * .068F));
            turn(p, "neck_upper", sin(serpWave - 1.05F) * (.046F + move * .060F));
            turn(p, "head", -sin(serpWave - .85F) * (.038F + move * .050F));
            pitch(p, "jaw", (.5F + .5F * sin(age * .095F - .5F)) * (.055F + move * .040F));
        }

        // Articulated Shyvana bat-dragon wings & grounded/airborne quadruped limbs
        for (String side : new String[]{"left", "right"}) {
            int sign = side.equals("left") ? 1 : -1;
            if (grounded) {
                // Grounded wyvern stance: fold both wings flat & backward along flanks (no stiff T-pose spread!),
                // with subtle organic breathing & stride sway!
                float breathing = age * .068F;
                float breatheSway = sin(breathing) * .032F;
                float strideSway = sin(gait) * move * .045F;
                pitch(p, "wing_" + side, -.06F + sin(breathing - .25F) * .018F);
                turn(p, "wing_" + side, -sign * (.74F - breatheSway - strideSway));
                roll(p, "wing_" + side, sign * (.38F + breatheSway * .6F));
                turn(p, "wing_elbow_" + side, -sign * (.18F - sin(breathing - .45F) * .025F));
                roll(p, "wing_elbow_" + side, sign * (.14F + sin(gait - .3F) * move * .028F));
                turn(p, "wing_wrist_" + side, -sign * (.08F - sin(breathing - .70F) * .020F));
                roll(p, "wingtip_" + side, sign * (sin(breathing - .95F) * .022F));
            } else {
                // Sweeping rhythmic aerial wingbeats (strictly constant-frequency beat -> ZERO jitter!)
                roll(p, "wing_" + side, sign * (.18F + sin(beat) * (.36F + move * .07F) * wingMotion));
                roll(p, "wing_elbow_" + side, sign * (sin(beat - .48F) * .24F) * wingMotion);
                roll(p, "wing_wrist_" + side, sign * (sin(beat - .84F) * .18F) * wingMotion);
                roll(p, "wingtip_" + side, sign * (sin(beat - 1.12F) * .12F) * wingMotion);
            }
            for (String kind : new String[]{"front", "hind"}) {
                String stem = side + "_" + kind;
                boolean fore = kind.equals("front");
                float phase = gait + ((sign > 0) == fore ? 0 : (float)Math.PI);
                if (grounded) {
                    // Clean ground-preserving gait: at idle (move==0), exact 0 rotation so feet sit flush on Y=24.0!
                    // When walking, lift leg UP during swing phase so claws never dip below ground plane!
                    float lift = Math.max(0F, sin(phase + .45F)) * move;
                    float swing = sin(phase) * move * .34F;
                    pitch(p, stem + "_leg", swing);
                    pitch(p, stem + "_knee", -lift * .42F);
                    pitch(p, stem + "_ankle", -(swing - lift * .42F) * .85F);
                } else {
                    // Airborne: gracefully tuck fore-arms forward-up & sweep hind-legs aerodynamically back!
                    phase = beat - (fore ? .3F : .95F) + sign * .10F;
                    pitch(p, stem + "_leg", (fore ? -.28F : .38F) + sin(phase) * .10F);
                    pitch(p, stem + "_knee", (fore ? .36F : -.22F) + sin(phase - .55F) * .14F);
                    pitch(p, stem + "_ankle", (fore ? -.15F : .18F) + sin(phase - 1.0F) * .10F);
                }
            }
        }
        // Smooth traveling wave down tail_0..tail_5 (preserves Shyvana's exact curled tail!)
        for (int i = 0; i < 6; i++) {
            float tailYaw = grounded
                    ? sin(age * .072F - i * .58F) * (.048F + i * .012F) - sin(gait - i * .45F) * move * (.058F + i * .012F)
                    : sin(serpWave - 0.85F - i * .68F) * (.078F + move * .060F + i * .016F);
            float tailPitch = grounded
                    ? sin(age * .055F - i * .5F) * .022F
                    : sin(beat - 0.65F - i * .52F) * (.036F + i * .007F);
            turn(p, "tail_" + i, tailYaw);
            pitch(p, "tail_" + i, tailPitch);
        }
    }

    private static void scalePart(Function<String, ModelPart> p, String name, float sx, float sy, float sz) {
        var part = p.apply(name);
        if (part != null) {
            part.xScale *= sx;
            part.yScale *= sy;
            part.zScale *= sz;
        }
    }

    private static void foldedWing(Function<String, ModelPart> parts, String name, float angle) {
        var joint = parts.apply(name);
        // The grounded fold maps the flight seam (0,0,1) to (0,.36,.73).
        if (joint != null) joint.rotateBy(new Quaternionf().rotationAxis(angle, 0, .44229F, .89687F));
    }

    private static void dragonAction(Function<String, ModelPart> p, boolean grounded,
                                     String skill, float phase, float charge, float pulse) {
        if (skill.equals("breath") || skill.equals("landed_jaws") || skill.equals("cloud")) {
            // Shyvana Dragon-Form ferocious jaw lunge & roaring neck snap!
            float snap = skill.equals("landed_jaws") ? (float)Math.sin(Math.min(1, phase * 1.4F) * Math.PI) : charge;
            pitch(p, "jaw", (skill.equals("landed_jaws") ? 1.15F : .96F) * snap);
            pitch(p, "neck_base", (skill.equals("cloud") ? -.24F : (skill.equals("landed_jaws") ? .28F : -.16F)) * charge);
            pitch(p, "neck_upper", (skill.equals("landed_jaws") ? -.22F : .18F) * charge);
            pitch(p, "head", (skill.equals("landed_jaws") ? .20F : -.12F) * charge);
            turn(p, "neck_upper", sin(phase * (float)Math.PI * 2) * .15F * pulse);
        }
        if (skill.equals("landed_jaws")) {
            // Shyvana Twin Bite explosive forward pounce + slashing fore-claws!
            var body = p.apply("body");
            if (body != null) { body.z -= 1.85F * pulse; body.xRot += .12F * pulse; }
            for (String side : new String[]{"left", "right"}) {
                int sign = side.equals("left") ? 1 : -1;
                pitch(p, side + "_front_leg", -.55F * pulse);
                pitch(p, side + "_front_knee", .42F * pulse);
                // Flare wings slightly outward during Twin Bite lunge!
                turn(p, "wing_" + side, sign * .32F * pulse);
                roll(p, "wing_" + side, -sign * .18F * pulse);
            }
        }
        for (String side : new String[]{"left", "right"}) {
            int sign = side.equals("left") ? 1 : -1;
            if (skill.equals("sweep") && !grounded) {
                float flap = sin(phase * (float)Math.PI * 2.2F);
                roll(p, "wing_" + side, sign * (.48F * pulse + .26F * flap * pulse));
                roll(p, "wing_elbow_" + side, sign * (.30F * pulse + .18F * flap * pulse));
                roll(p, "wing_wrist_" + side, sign * .22F * pulse);
                roll(p, "wingtip_" + side, sign * .18F * pulse);
                pitch(p, side + "_front_leg", -.35F * pulse);
                pitch(p, side + "_hind_leg", .28F * pulse);
            } else if (skill.equals("seam") && grounded) {
                // Whip folded wings wide open forward-outward to unleash the seam gust!
                turn(p, "wing_" + side, sign * .82F * pulse);
                roll(p, "wing_" + side, -sign * .42F * pulse);
                turn(p, "wing_elbow_" + side, sign * .24F * pulse);
                roll(p, "wingtip_" + side, -sign * .18F * pulse);
            } else if (skill.equals("cloud")) {
                if (grounded) {
                    turn(p, "wing_" + side, sign * .68F * pulse);
                    roll(p, "wing_" + side, -sign * .36F * pulse);
                    turn(p, "wing_elbow_" + side, sign * .20F * pulse);
                } else {
                    roll(p, "wing_" + side, sign * .36F * pulse);
                    roll(p, "wing_elbow_" + side, sign * .24F * pulse);
                }
                pitch(p, side + "_front_leg", -.38F * pulse);
                pitch(p, side + "_front_knee", .32F * pulse);
            } else if (skill.equals("glide")) {
                // Dramatic Shyvana Dragon's Descent takeoff wingbeat & skyward roar!
                float flapWave = sin(phase * (float)Math.PI * 3.0F);
                float liftArc = (float)Math.sin(Math.min(1, phase) * Math.PI);
                if (grounded) {
                    // Unfurl wings completely from flat-swept resting pose into powerful takeoff strokes!
                    turn(p, "wing_" + side, sign * .78F * liftArc);
                    roll(p, "wing_" + side, -sign * (.48F * liftArc - .36F * flapWave * liftArc));
                    turn(p, "wing_elbow_" + side, sign * .20F * liftArc);
                    roll(p, "wing_elbow_" + side, -sign * (.18F * liftArc - .24F * flapWave * liftArc));
                } else {
                    roll(p, "wing_" + side, sign * (.58F * flapWave * liftArc - .24F * liftArc));
                    roll(p, "wing_elbow_" + side, sign * (.38F * sin(phase * (float)Math.PI * 3.0F - .55F) * liftArc));
                    roll(p, "wing_wrist_" + side, sign * (.26F * sin(phase * (float)Math.PI * 3.0F - .95F) * liftArc));
                    roll(p, "wingtip_" + side, sign * (.20F * sin(phase * (float)Math.PI * 3.0F - 1.25F) * liftArc));
                }
                pitch(p, side + "_front_leg", -.46F * liftArc);
                pitch(p, side + "_hind_leg", .38F * liftArc);
            }
        }
        var body = p.apply("body");
        if (body != null) {
            if (skill.equals("sweep")) {
                body.xRot -= .16F * pulse;
                pitch(p, "neck_base", -.15F * pulse);
                pitch(p, "head", .12F * pulse);
            } else if (skill.equals("seam")) {
                body.xRot -= .14F * pulse;
                pitch(p, "neck_base", -.18F * pulse);
                pitch(p, "jaw", .60F * pulse);
            } else if (skill.equals("cloud")) {
                body.xRot -= .22F * charge;
                body.y -= 1.2F * charge;
            } else if (skill.equals("glide")) {
                // Rear chest skyward & launch upward during E form switch!
                body.xRot -= .32F * pulse;
                body.y -= 2.6F * pulse;
                pitch(p, "neck_base", -.28F * pulse);
                pitch(p, "neck_upper", .14F * pulse);
                pitch(p, "head", -.16F * pulse);
                pitch(p, "jaw", .76F * pulse);
            }
        }
    }

    private static void quadruped(Function<String, ModelPart> p, float swing, float gait, float speed) {
        float liftA = Math.max(0, sin(gait + .55F)) * speed;
        float liftB = Math.max(0, -sin(gait + .55F)) * speed;
        for (String name : new String[]{"left_front_leg", "front_left_leg", "leg_front_left", "front_leg_left",
                "right_hind_leg", "hind_right_leg", "leg_rear_right", "hind_leg_right"}) {
            ModelPart leg = p.apply(name);
            if (leg != null) { leg.xRot += swing; leg.y -= liftA * .42F; }
        }
        for (String name : new String[]{"right_front_leg", "front_right_leg", "leg_front_right", "front_leg_right",
                "left_hind_leg", "hind_left_leg", "leg_rear_left", "hind_leg_left"}) {
            ModelPart leg = p.apply(name);
            if (leg != null) { leg.xRot -= swing; leg.y -= liftB * .42F; }
        }
        // Secondary knee / paw follow-through for quadrupeds that expose knees/paws
        pitch(p, "front_paw_left", -liftA * .28F); pitch(p, "front_paw_right", -liftB * .28F);
        pitch(p, "hind_paw_left", -liftB * .24F); pitch(p, "hind_paw_right", -liftA * .24F);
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
    private static float smooth(float value) { return value*value*(3-2*value); }
    private static float sin(float angle) { return (float)Math.sin(angle); }
    private static float radians(float degrees) { return (float)Math.toRadians(degrees); }
}
