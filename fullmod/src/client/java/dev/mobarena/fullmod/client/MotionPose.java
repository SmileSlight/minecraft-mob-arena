package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.client.rig.ActorAnimatorStore;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * One frozen sample per extraction. A delayed render, its glow mask and the hit
 * overlay must all see the same pose even when another player uses this model.
 */
final class MotionPose {
    private static final float RAD = (float)(Math.PI/180.);
    private static final int STRIDE = 9;
    private static final Map<Integer, double[]> SILVERFISH_BURROW = new HashMap<>();
    final String style;
    final String action;
    final int actor;
    final float age;
    final MotionLibrary.Rig rig;
    private final float[] values;
    private final double nowMs;
    private final boolean dragon;
    private final boolean live;

    static MotionPose sample(int actor, String style, float age, float stride, float speed) {
        var rig = MotionLibrary.get(style);
        if (rig == null) return null;
        if (actor < 0) return samplePreview(style, age * 50., stride, speed, 0);
        double now = ActorAnimatorStore.nowMs(actor);
        var state = MotionLocomotion.select(actor,rig,style,now,age,stride,speed);
        var test = MotionPreviewCommand.sample(actor,style,rig,now,speed);
        if (test != null && !state.priority())
            return new MotionPose(actor,style,age,now,rig,test,null,0,null,true);
        var cast = state.priority() ? null : MotionActions.select(actor,rig,style,now);
        return new MotionPose(actor,style,age,now,rig,state.base(),state.layer(),state.weight(),cast,false);
    }

    static MotionPose sampleDeath(String style, float seconds) {
        var rig = MotionLibrary.get(style);
        if (rig == null) return null;
        return new MotionPose(-1,style,seconds*20,seconds*1000.,rig,MotionLocomotion.death(rig,seconds),null,0,null,false);
    }

    static MotionPose samplePreview(String style, double ageMs, float stride, float speed, float recall) {
        var rig = MotionLibrary.get(style);
        if (rig == null) return null;
        var clip = rig.clips().get(recall > 0 && rig.clips().containsKey("recall") ? "recall" : speed > .02F ? "move" : "idle");
        float time = recall > 0 ? Math.min(1,recall) : (float)((ageMs * clip.fps() / (1000. * (clip.frames()-1))) % 1);
        var sample = new MotionLocomotion.Sample(clip, time);
        return new MotionPose(-1,style,(float)(ageMs/50.),ageMs,rig,sample,null,0,null,false);
    }

    MotionPose(int actor, String style, float age, double now, MotionLibrary.Rig rig,
               MotionLocomotion.Sample base, MotionLocomotion.Sample layer, float mix,
               MotionActions.Selection cast, boolean preview) {
        this.live=actor >= 0 && !preview;
        this.actor=actor;
        this.style=style;
        this.age=age;
        this.nowMs=now;
        this.rig=rig;
        this.dragon=ShyvanaDragonMesh.handles(style);
        action = cast != null && cast.weight() > .001F ? cast.clip().id()
                : layer != null && mix >= .5F ? layer.clip().id() : base.clip().id();
        var bones = rig.bones();
        values = new float[bones.size()*STRIDE];
        float[] evaluated10 = new float[bones.size() * 10];
        float[] maskWeights = MotionAnimBridge.actionMaskWeights(style, rig);
        var local = new Quaternionf();
        var delta = new Quaternionf();
        var angles = new Vector3f();
        float[] a = new float[10], b = new float[10];
        // General upper/lower-body locomotion layering powered by data-driven bone hierarchy masks:
        // keep walking legs/hooves/arachnid legs active underneath upper-body casts, charges & attacks.
        float gait = cast != null && allowsLowerBodyLocomotion(style, cast.clip())
                ? walkingWeight(base, layer, mix) : 0;
        boolean constantSpin = false;
        boolean witherQSpin = cast != null && style.equals("wither_skeleton") && cast.clip().id().equals("q");
        boolean drownedCharging = live && style.equals("drowned")
                && (isChargingSkill(actor) || (cast != null && cast.clip().id().equals("q") && isActionWindup(actor)));
        boolean endermanCarry = cast != null && style.equals("enderman") && cast.clip().id().equals("carry");
        boolean bruteAxeBasic = cast != null && style.equals("piglin_brute") && isBruteAxeAttack(cast.clip().id());
        boolean vindicatorDunk = cast != null && style.equals("vindicator")
                && (cast.clip().id().equals("r") || cast.clip().id().equals("execute"));
        boolean vindicatorPull = cast != null && style.equals("vindicator") && cast.clip().id().equals("e");
        boolean magmaCharge = live && style.equals("magma_cube") && isChargingSkill(actor);
        boolean camelRally = cast != null && style.equals("camel_husk") && cast.clip().id().equals("r");
        boolean horseRiderEdge = cast != null && style.equals("skeleton_horse_rider")
                && (cast.clip().id().equals("q") || cast.clip().id().equals("edge"));
        boolean giantBrace = live && style.equals("giant")
                && dev.mobarena.fullmod.visual.NativeSkillScenes.hasActorFx(actor, "visual:v23_giant_door");
        boolean dragonGroundedFold = style.equals("ender_dragon_grounded")
                && (cast == null || (!cast.clip().id().equals("w") && !cast.clip().id().equals("r") && !cast.clip().id().equals("e")));
        boolean dragonFlying = style.equals("ender_dragon");
        boolean strayThrow = style.equals("stray") && ((live && isChargingSkill(actor))
                || (cast != null && isStrayThrowClip(cast.clip().id())));
        boolean pandaRollingCharge = live && style.equals("panda")
                && (isChargingSkill(actor) || (cast != null && cast.clip().id().equals("q_roll") && isActionWindup(actor)));
        boolean clawEmphasis = cast != null && isClawStrike(style, cast.clip().id());
        boolean animateFineJoints = live || now > 0.0 || age > 0.0F;
        float walkMix = walkingWeight(base, layer, mix);
        boolean boggedSkill = cast != null && style.equals("bogged")
                && (cast.clip().id().equals("q") || cast.clip().id().equals("w") || cast.clip().id().equals("e") || cast.clip().id().equals("r"));
        boolean ghastMove = style.equals("ghast") && walkMix > 0.08F;
        boolean silverfishBurrowed = live && style.equals("silverfish")
                && dev.mobarena.fullmod.visual.SkeletonVisuals.hasStatus(actor, "silverfish_burrowed_v23");
        float burrowDepth = 0F;
        float burrowVel = 0F;
        if (live && style.equals("silverfish")) {
            double[] st = SILVERFISH_BURROW.computeIfAbsent(actor, k -> new double[]{silverfishBurrowed ? 1.0 : 0.0, now});
            double dt = Math.clamp(now - st[1], 0.0, 120.0);
            st[1] = now;
            double prevD = st[0];
            double targetD = silverfishBurrowed ? 1.0 : 0.0;
            double rate = silverfishBurrowed ? dt / 240.0 : dt / 160.0;
            if (targetD > prevD) st[0] = Math.min(1.0, prevD + rate);
            else st[0] = Math.max(0.0, prevD - rate);
            burrowDepth = (float) st[0];
            burrowVel = (float) Math.clamp((st[0] - prevD) * 18.0, -1.0, 1.0);
        }
        for (int i=0; i<bones.size(); i++) {
            var bone = bones.get(i);
            int n=i*STRIDE;
            base.clip().sample(i,base.time(),a);
            if (layer != null && mix > 0) {
                layer.clip().sample(i,layer.time(),b);
                blend(a,b,mix,local,delta);
            }
            if (cast != null && cast.weight() > 0) {
                cast.clip().sample(i,cast.time(),b);
                if (constantSpin && bone.name().equals("root")) {
                    // Replace ease-in/out spin pause with continuous constant-velocity 360° whirlwind (~1.45 rev/s)!
                    float spinYaw = (float)(-(now * 0.0091) % (Math.PI * 2.0));
                    delta.identity().rotationY(spinYaw);
                    b[3]=delta.x; b[4]=delta.y; b[5]=delta.z; b[6]=delta.w;
                } else if (style.equals("charged_creeper") && cast.clip().id().equals("giant") && bone.name().equals("root")) {
                    // Strip baked 1.35x root scale so DefaultCostumes' single uniform scale owns giant form consistently!
                    b[7] = b[8] = b[9] = 1.0F;
                } else if (endermanCarry) {
                    applyEndermanCarryFix(bone.name(), b, delta);
                } else if (bruteAxeBasic) {
                    applyBruteAxeOverlay(bone.name(), cast.clip(), cast.time(), b, delta, local);
                } else if (vindicatorDunk) {
                    applyVindicatorDunkOverlay(bone.name(), cast.clip(), cast.time(), b, delta, local);
                } else if (vindicatorPull) {
                    applyVindicatorPullOverlay(bone.name(), cast.clip(), cast.time(), b, delta, local);
                } else if (camelRally) {
                    applyCamelRallyOverlay(bone.name(), cast.clip(), cast.time(), b, delta, local);
                } else if (boggedSkill) {
                    applyBoggedSkillOverlay(bone.name(), cast.clip(), cast.time(), b, delta, local);
                } else if (strayThrow && cast != null) {
                    applyStraySpearThrowOverlay(bone.name(), cast.clip(), cast.time(),
                            live && (isChargingSkill(actor) || isActionWindup(actor)), now, b, delta, local);
                } else if (clawEmphasis) {
                    applyClawStrikeOverlay(style, bone.name(), cast.clip(), cast.time(), b, delta, local);
                }
                float maskW = maskWeights[i];
                boolean lower = maskW < 0.99F || followsHips(bone.name());
                float boneCastScale = lower
                        ? (maskW > 0.05F ? (maskW + (1.0F - maskW) * (1.0F - gait)) : (1.0F - gait))
                        : 1.0F;
                float weight = gait > 0 && lower
                        && !(constantSpin && bone.name().equals("root"))
                        && !(witherQSpin && (bone.name().equals("root") || bone.name().equals("hips")))
                        && !(horseRiderEdge && bone.name().equals("hips"))
                        ? cast.weight() * boneCastScale : cast.weight();
                if (weight > 0) blend(a,b,weight,local,delta);
                // Check the authored frame before the fade back to idle can pull a released prop back to the hand.
                if (live && MotionProjectileProps.detached(style, bone.name(), cast.clip(), cast.time(), b))
                    a[7]=a[8]=a[9]=0;
            }
            if (constantSpin && bone.name().equals("root")) {
                // Guarantee continuous 360° whirlwind rotation throughout the entire 4s warrant storm
                // even while walking, basic-attacking, or triggering passive feud hits!
                float spinYaw = (float)(-(now * 0.0096) % (Math.PI * 2.0));
                delta.identity().rotationY(spinYaw);
                a[3]=delta.x; a[4]=delta.y; a[5]=delta.z; a[6]=delta.w;
            }
            if (drownedCharging) {
                applyDrownedChargeOverlay(bone.name(), now, a, delta, local);
            }
            if (strayThrow && cast == null) {
                applyStraySpearChargePose(bone.name(), now, a, delta, local);
            }
            if (dragonGroundedFold) {
                applyDragonGroundedWingFold(bone.name(), a, delta, local);
            }
            if (dragonFlying) {
                applyDragonFlyingForelimbs(bone.name(), cast, walkMix, now, a, delta, local);
            }
            if (pandaRollingCharge) {
                applyPandaRollingBall(bone.name(), now, a, delta, local);
            }
            if (animateFineJoints) {
                applyFineJointArticulation(style, bone.name(), cast, walkMix, now, a, delta, local);
            }
            if (giantBrace) {
                applyGiantDoorBrace(bone.name(), a, delta, local);
            }
            if (magmaCharge && bone.name().equals("root")) {
                float pulse = 0.22F + 0.06F * (float) Math.sin(now * 0.016);
                a[7] *= (1.0F + pulse * 1.15F);
                a[8] *= (1.0F - pulse * 1.35F);
                a[9] *= (1.0F + pulse * 1.15F);
                a[1] += pulse * 7.5F;
            }
            if (ghastMove && bone.name().startsWith("tentacle_")) {
                // #4a Ghast: tuck trailing tentacles smoothly backward while floating forward so they never scrape the floor!
                delta.identity().rotationX(0.34F);
                local.set(a[3], a[4], a[5], a[6]).mul(delta).normalize();
                a[3]=local.x; a[4]=local.y; a[5]=local.z; a[6]=local.w;
            }
            if (burrowDepth > 0.01F) {
                String bn = bone.name();
                float moveSmooth = Math.clamp(walkMix * 1.35F, 0.0F, 1.0F);
                if (bn.equals("root")) {
                    // Smoothly damp vertical bob via continuous moveSmooth weight (ZERO boolean step snap / 鬼畜)!
                    a[1] *= (1.0F - 0.90F * burrowDepth * (1.0F - moveSmooth * 0.45F));
                    float divePitch = burrowVel > 0.01F ? 0.58F * burrowVel
                            : (burrowVel < -0.01F ? -0.42F * Math.abs(burrowVel) : 0F);
                    if (Math.abs(divePitch) > 0.005F) {
                        delta.identity().rotationX(divePitch);
                        local.set(a[3], a[4], a[5], a[6]).mul(delta).normalize();
                        a[3]=local.x; a[4]=local.y; a[5]=local.z; a[6]=local.w;
                    }
                } else if (bn.startsWith("eye_")) {
                    // Keep Silverfish's eyes clearly visible & slightly accentuated peeking out of the churned soil!
                    float eyeScale = 1.0F + 0.24F * burrowDepth;
                    a[7] *= eyeScale; a[8] *= eyeScale; a[9] *= eyeScale;
                    a[1] -= 0.85F * burrowDepth;
                } else if (bn.startsWith("leg_") || bn.startsWith("knee_") || bn.startsWith("jaw_")
                        || bn.startsWith("tail_")) {
                    // Shrink lower limbs, jaws & tail cleanly underground while keeping head, eyes & twitching antennae tips!
                    float limbVis = Math.max(0F, 1.0F - burrowDepth * 1.45F);
                    a[7] *= limbVis; a[8] *= limbVis; a[9] *= limbVis;
                } else if (bn.startsWith("antenna_")) {
                    float antVis = 1.0F - 0.35F * burrowDepth;
                    a[7] *= antVis; a[8] *= antVis; a[9] *= antVis;
                } else if (bn.startsWith("crest_") || bn.equals("head") || bn.equals("segment_0") || bn.equals("segment_1")) {
                    float damped = a[1] * (1.0F - 0.85F * burrowDepth);
                    float bob = (float) Math.sin(now * 0.015 + (bn.equals("head") ? 0.0 : 0.7)) * 0.28F * burrowDepth * moveSmooth;
                    a[1] = damped + bob;
                }
            }
            System.arraycopy(a, 0, evaluated10, i * 10, 10);
        }
        // Apply unified full-body pose-snapshot SLERP cross-fading & deterministic keyframe timeline events!
        if (live) {
            String locoId = layer != null && mix >= 0.5F ? layer.clip().id() : base.clip().id();
            MotionAnimBridge.applySnapshotCrossFadeAndEvents(
                    actor, style, rig, locoId, cast, now, evaluated10, local, delta);
        }
        if (style.equals("skeleton_horse_rider")) {
            applyHorseRiderTwoHandedRig(rig, base, layer, mix, cast, now, evaluated10);
        }
        for (int i = 0; i < bones.size(); i++) {
            var bone = bones.get(i);
            int n = i * STRIDE;
            int o = i * 10;
            var r = bone.rotation();
            local.rotationZYX(r[2]*RAD, r[1]*RAD, r[0]*RAD)
                    .mul(delta.set(evaluated10[o+3], evaluated10[o+4], evaluated10[o+5], evaluated10[o+6]))
                    .normalize().getEulerAnglesZYX(angles);
            for (int j = 0; j < 3; j++) {
                values[n+j] = bone.offset()[j] + evaluated10[o+j];
                values[n+6+j] = evaluated10[o+7+j];
            }
            values[n+3] = angles.x;
            values[n+4] = angles.y;
            values[n+5] = angles.z;
        }
        // The review root is at ground Y=24. The native dragon has no editor
        // root; its two form clips encode lift directly. Cancel the extra
        // network hover already applied by the avatar layer, only for this rig.
        values[1] += switch (style) {
            case "killer_rabbit" -> 3.41F;
            case "shulker" -> 3F;
            case "ghast" -> -7.5F;
            case "magma_cube" -> -1.46F;
            case "camel_husk", "zombie_horse" -> -.56F;
            case "spider_jockey" -> .5F;
            default -> 0F;
        };
        if (burrowDepth > 0.005F) {
            // Calibrated smooth bury depth so Silverfish's dorsal ridge & glowing eyes peek clearly out of churned earth!
            float smoothD = burrowDepth * burrowDepth * (3.0F - 2.0F * burrowDepth);
            values[1] += 6.8F * smoothD;
        }
        if (pandaRollingCharge) {
            // Lift ball pivot slightly off floor so spinning spherical Panda never clips underground!
            values[1] -= 3.2F;
        }
        if (live && style.equals("spider_jockey")
                && dev.mobarena.fullmod.visual.NativeSkillScenes.hasActorFx(actor, "visual:v23_jockey_perch_elevated")) {
            // Elevate Spider Jockey +1.35m right atop the 3D Bone-Tripod & Gossamer Silk Watchtower Canopy!
            values[1] -= 21.6F;
        }
        if (vindicatorDunk && cast != null) {
            float hit = cast.clip().contact() > 0 ? cast.clip().contact() / (float)(cast.clip().frames() - 1) : 0.44F;
            float u = Math.clamp(cast.time() / Math.max(0.08F, hit), 0F, 1F);
            if (cast.time() <= hit) {
                // High Darius-style vertical leap ascent into slam
                values[1] -= 13.5F * (float) Math.sin(u * Math.PI);
            }
        }
        if (dragon && actor >= 0) values[1] += (float)(ClientHover.offset(actor)*16.);
    }

    private static boolean isChargingSkill(int actor) {
        var client = net.minecraft.client.Minecraft.getInstance();
        if (client.player == null || client.player.getId() != actor) return false;
        var prog = ClientStats.currentProgress();
        return prog != null && "charge".equals(prog.kind());
    }

    private static boolean isActionWindup(int actor) {
        var action = PlayerActions.actionView(actor);
        return action != null && action.windup();
    }

    private static void applyDrownedChargeOverlay(String bone, double nowMs, float[] a, Quaternionf q, Quaternionf add) {
        // Keep the trident 100% visible & cocked back in a taut overhead throw stance throughout the full charge!
        if (bone.equals("weapon")) {
            a[7] = Math.max(a[7], 1.0F);
            a[8] = Math.max(a[8], 1.0F);
            a[9] = Math.max(a[9], 1.0F);
            return;
        }
        float pulse = (float) Math.sin(nowMs * 0.022) * 0.045F;
        switch (bone) {
            case "right_arm" -> {
                add.identity().rotationX(-1.45F + pulse).rotateY(0.32F).rotateZ(-0.22F);
                q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
            case "right_forearm" -> {
                add.identity().rotationX(-0.35F + pulse * 0.6F);
                q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
            case "left_arm" -> {
                add.identity().rotationX(-0.68F).rotateY(-0.26F);
                q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
            case "chest" -> {
                add.identity().rotationY(0.28F + pulse * 0.5F).rotateX(-0.10F);
                q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
        }
    }

    private static boolean isStrayThrowClip(String id) {
        return switch (id) {
            case "q", "q_short", "q_hold", "e", "r" -> true;
            default -> false;
        };
    }

    /**
     * Stray overhand javelin throw stance modeled directly on user's arm reference photo:
     * Elbow raised & cocked back/out at shoulder level, forearm bent ~85° straight upward holding
     * the spear beside the ear/head, torso twisted back with left arm extended forward as sightline,
     * followed by an explosive hip-shoulder whip and overhand forearm snap!
     */
    private static void applyStraySpearChargePose(String bone, double nowMs, float[] a, Quaternionf q, Quaternionf add) {
        float breath = (float) Math.sin(nowMs * 0.018) * 0.04F;
        switch (bone) {
            case "chest" -> {
                q.identity().rotationY(-0.48F + breath * 0.4F).rotateX(-0.16F);
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
            case "head" -> {
                q.identity().rotationY(0.42F).rotateX(0.08F);
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
            case "right_arm" -> {
                // Upper arm raised & abducted back to shoulder height (elbow out & back, zero chicken-wing droop)
                q.identity().rotationX(-0.42F + breath).rotateY(0.38F).rotateZ(-0.44F);
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
            case "right_forearm" -> {
                // Forearm bent ~85° vertically upward holding fist & spear shaft beside head!
                q.identity().rotationX(-1.48F + breath * 0.5F).rotateZ(0.14F);
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
            case "right_hand" -> {
                q.identity().rotationX(0.22F).rotateY(-0.12F);
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
            case "left_arm" -> {
                // Left arm extended forward-across as javelin aiming sightline & counterweight
                q.identity().rotationX(-0.88F - breath * 0.5F).rotateY(-0.24F).rotateZ(0.16F);
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
            case "left_forearm" -> {
                q.identity().rotationX(-0.34F);
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
            default -> {
                if (bone.startsWith("right_digit_")) {
                    add.identity().rotationX(0.62F);
                    q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
                    a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
                }
            }
        }
    }

    private static void applyStraySpearThrowOverlay(String bone, MotionLibrary.Clip clip, float t,
                                                    boolean holdingCharge, double nowMs,
                                                    float[] b, Quaternionf q, Quaternionf add) {
        if (holdingCharge || "q_hold".equals(clip.id())) {
            applyStraySpearChargePose(bone, nowMs, b, q, add);
            return;
        }
        float hit = clip.contact() > 0 ? clip.contact() / (float) Math.max(1, clip.frames() - 1) : 0.30F;
        boolean skyArc = "e".equals(clip.id());
        if (t <= hit) {
            // Smooth windup into the raised-elbow vertical-forearm cocked javelin pose
            float u = Math.clamp(t / Math.max(0.06F, hit), 0F, 1F);
            float ease = u * u * (3F - 2F * u);
            switch (bone) {
                case "chest" -> {
                    q.identity().rotationY(-0.52F * ease).rotateX((-0.18F - (skyArc ? 0.14F : 0F)) * ease);
                    b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
                }
                case "head" -> {
                    q.identity().rotationY(0.45F * ease).rotateX((skyArc ? -0.22F : 0.06F) * ease);
                    b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
                }
                case "right_arm" -> {
                    q.identity().rotationX(-0.46F * ease).rotateY(0.42F * ease).rotateZ(-0.46F * ease);
                    b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
                }
                case "right_forearm" -> {
                    q.identity().rotationX(-1.52F * ease).rotateZ(0.14F * ease);
                    b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
                }
                case "left_arm" -> {
                    q.identity().rotationX(-0.92F * ease).rotateY(-0.24F * ease).rotateZ(0.16F * ease);
                    b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
                }
                case "left_forearm" -> {
                    q.identity().rotationX(-0.36F * ease);
                    b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
                }
                default -> {
                    if (bone.startsWith("right_digit_")) {
                        add.identity().rotationX(0.65F * ease);
                        q.set(b[3], b[4], b[5], b[6]).mul(add).normalize();
                        b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
                    }
                }
            }
        } else {
            // Explosive overhand shoulder-elbow-forearm whip forward + follow-through recovery
            float post = Math.clamp((t - hit) / Math.max(0.12F, 1F - hit), 0F, 1F);
            float whip = Math.min(1F, post / 0.34F);
            float whipEase = 1F - (1F - whip) * (1F - whip);
            float settle = post > 0.45F ? (post - 0.45F) / 0.55F : 0F;
            float fade = 1F - settle * settle;
            switch (bone) {
                case "chest" -> {
                    float yaw = (-0.52F + 0.94F * whipEase) * fade;
                    float pitch = (-0.18F + 0.48F * whipEase) * fade;
                    q.identity().rotationY(yaw).rotateX(pitch);
                    b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
                }
                case "head" -> {
                    float yaw = (0.45F - 0.72F * whipEase) * fade;
                    q.identity().rotationY(yaw).rotateX(-0.10F * fade);
                    b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
                }
                case "right_arm" -> {
                    float armPitch = (-0.46F - (skyArc ? 1.18F : 0.88F) * whipEase + 0.52F * settle);
                    float armYaw = (0.42F - 0.60F * whipEase) * fade;
                    float armRoll = (-0.46F + 0.36F * whipEase) * fade;
                    q.identity().rotationX(armPitch * fade).rotateY(armYaw).rotateZ(armRoll);
                    b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
                }
                case "right_forearm" -> {
                    // Forearm snaps overhand from -1.52 rad vertical down-forward to -0.18 rad extended release!
                    float fPitch = (-1.52F + 1.34F * whipEase) * fade;
                    q.identity().rotationX(fPitch);
                    b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
                }
                case "left_arm" -> {
                    // Counter-arm pulls back sharply to hip as throwing shoulder whips through
                    float lPitch = (-0.92F + 1.24F * whipEase) * fade;
                    q.identity().rotationX(lPitch).rotateZ(0.28F * whipEase * fade);
                    b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
                }
                default -> {
                    if (bone.startsWith("right_digit_")) {
                        // Fingers uncurl cleanly as the spear leaves the hand
                        float releaseOpen = (0.65F - 0.95F * whipEase) * fade;
                        add.identity().rotationX(releaseOpen);
                        q.set(b[3], b[4], b[5], b[6]).mul(add).normalize();
                        b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
                    }
                }
            }
        }
    }

    private static void applyPandaRollingBall(String bone, double nowMs, float[] a, Quaternionf q, Quaternionf add) {
        // Tuck head & all 4 limbs into a round sphere and spin continuously forward in place!
        float spinAngle = (float) ((nowMs * 0.0145) % (Math.PI * 2.0));
        switch (bone) {
            case "body" -> {
                q.identity().rotationX(spinAngle);
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
            case "head" -> {
                q.identity().rotationX(0.95F);
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
            case "front_left_leg", "front_right_leg" -> {
                q.identity().rotationX(1.18F);
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
            case "hind_left_leg", "hind_right_leg" -> {
                q.identity().rotationX(-1.15F);
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
        }
    }

    /**
     * Articulates Ender Dragon's forelimbs (upper arm -> elbow/knee -> wrist/ankle claws) in Flight Form:
     * - Idle & flight: aerodynamic tucked posture with wingbeat-synced breathing & asymmetric sway (never stiff forks!).
     * - Flying R (cloud / r_sweep_hold): dragon rears chest and spreads both clawed hands forward to channel & tear open the void cataclysm!
     */
    private static void applyDragonFlyingForelimbs(String bone, MotionActions.Selection cast, float walkMix,
                                                   double nowMs, float[] a, Quaternionf q, Quaternionf add) {
        String cid = cast != null ? cast.clip().id() : "";
        boolean cataclysm = "r".equals(cid) || "r_sweep_hold".equals(cid);
        boolean fireball = "q".equals(cid) || "attack".equals(cid);
        float phase = (float) (nowMs * 0.0058);
        float beat = (float) Math.sin(phase);
        float lag = (float) Math.sin(phase - 0.75F);
        float sway = (float) Math.cos(phase * 0.65F) * (0.06F + 0.08F * walkMix);

        if (cataclysm) {
            float w = cast != null ? cast.weight() : 1.0F;
            float surge = (float) Math.sin(nowMs * 0.014) * 0.14F;
            switch (bone) {
                case "chest", "neck_0" -> {
                    add.identity().rotationX(-0.20F * w);
                    q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
                    a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
                }
                case "left_front_leg" -> {
                    add.identity().rotationX((-0.78F + surge) * w).rotateZ(-0.42F * w).rotateY(0.24F * w);
                    q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
                    a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
                }
                case "right_front_leg" -> {
                    add.identity().rotationX((-0.78F - surge) * w).rotateZ(0.42F * w).rotateY(-0.24F * w);
                    q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
                    a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
                }
                case "left_front_knee" -> {
                    add.identity().rotationX((0.64F - surge * 0.8F) * w).rotateY(-0.28F * w);
                    q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
                    a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
                }
                case "right_front_knee" -> {
                    add.identity().rotationX((0.64F + surge * 0.8F) * w).rotateY(0.28F * w);
                    q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
                    a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
                }
                case "left_front_ankle" -> {
                    add.identity().rotationX((-0.52F + surge * 1.1F) * w).rotateZ(0.32F * w);
                    q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
                    a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
                }
                case "right_front_ankle" -> {
                    add.identity().rotationX((-0.52F - surge * 1.1F) * w).rotateZ(-0.32F * w);
                    q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
                    a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
                }
            }
            return;
        }

        float lunge = fireball ? -0.32F : 0.0F;
        float streamTuck = 0.22F * walkMix;
        switch (bone) {
            case "left_front_leg" -> {
                add.identity().rotationX(0.68F + streamTuck + lunge + beat * 0.14F)
                        .rotateZ(-0.18F + sway).rotateY(0.14F);
                q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
            case "right_front_leg" -> {
                add.identity().rotationX(0.68F + streamTuck + lunge + (float) Math.sin(phase + 0.35F) * 0.14F)
                        .rotateZ(0.18F + sway).rotateY(-0.14F);
                q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
            case "left_front_knee" -> {
                add.identity().rotationX(-1.12F - 0.16F * walkMix + lag * 0.18F).rotateZ(0.10F);
                q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
            case "right_front_knee" -> {
                add.identity().rotationX(-1.12F - 0.16F * walkMix + (float) Math.sin(phase - 0.40F) * 0.18F).rotateZ(-0.10F);
                q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
            case "left_front_ankle" -> {
                add.identity().rotationX(0.58F + (float) Math.sin(phase - 1.35F) * 0.22F);
                q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
            case "right_front_ankle" -> {
                add.identity().rotationX(0.58F + (float) Math.sin(phase - 1.00F) * 0.22F);
                q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
        }
    }

    private static boolean isClawStrike(String style, String clipId) {
        return switch (style) {
            case "zombie", "husk", "mutant_zombie" -> "q".equals(clipId) || "attack".equals(clipId) || "attack_alt".equals(clipId);
            case "ender_dragon_grounded" -> "q".equals(clipId) || "attack".equals(clipId);
            case "killer_rabbit" -> "q".equals(clipId) || "q_chain".equals(clipId) || "r".equals(clipId) || "attack".equals(clipId);
            case "spider", "cave_spider" -> "q".equals(clipId) || "q_second".equals(clipId) || "pounce".equals(clipId);
            case "zoglin" -> "q".equals(clipId) || "w".equals(clipId);
            default -> false;
        };
    }

    /** Exaggerates windup recoil & wide sweeping claw follow-through so physical claw force is unmistakable. */
    private static void applyClawStrikeOverlay(String style, String bone, MotionLibrary.Clip clip, float t,
                                               float[] b, Quaternionf q, Quaternionf add) {
        float hit = clip.contact() > 0 ? clip.contact() / (float) Math.max(1, clip.frames() - 1) : 0.36F;
        // Negative windup (-1) -> explosive positive swipe (+1) right across contact -> smooth decay
        float arc = t < hit
                ? -(float) Math.sin((t / Math.max(0.06F, hit)) * (Math.PI * 0.5))
                : (float) Math.sin(Math.min(1F, (t - hit) / Math.max(0.10F, 1F - hit)) * Math.PI);
        if (style.equals("ender_dragon_grounded")) {
            switch (bone) {
                case "chest" -> {
                    add.identity().rotationY(0.38F * arc).rotateX(0.14F * arc);
                    q.set(b[3], b[4], b[5], b[6]).mul(add).normalize();
                    b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
                }
                case "right_front_leg" -> {
                    add.identity().rotationX(-0.72F * Math.abs(arc)).rotateY(0.54F * arc).rotateZ(0.32F * arc);
                    q.set(b[3], b[4], b[5], b[6]).mul(add).normalize();
                    b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
                }
                case "right_front_knee", "right_front_ankle" -> {
                    add.identity().rotationX(0.46F * arc);
                    q.set(b[3], b[4], b[5], b[6]).mul(add).normalize();
                    b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
                }
            }
            return;
        }
        switch (bone) {
            case "chest", "body" -> {
                add.identity().rotationY(0.28F * arc).rotateX(0.16F * arc);
                q.set(b[3], b[4], b[5], b[6]).mul(add).normalize();
                b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
            }
            case "right_arm", "front_paw_right", "fang_base_right" -> {
                add.identity().rotationX(-0.34F * Math.abs(arc)).rotateY(0.44F * arc);
                q.set(b[3], b[4], b[5], b[6]).mul(add).normalize();
                b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
            }
            case "left_arm", "front_paw_left", "fang_base_left" -> {
                add.identity().rotationX(-0.30F * Math.abs(arc)).rotateY(-0.40F * arc);
                q.set(b[3], b[4], b[5], b[6]).mul(add).normalize();
                b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
            }
            case "right_forearm", "left_forearm" -> {
                add.identity().rotationX(0.32F * arc);
                q.set(b[3], b[4], b[5], b[6]).mul(add).normalize();
                b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
            }
        }
    }

    /**
     * Universal #5: Procedural secondary-motion articulation for fine anatomical joints
     * (fingers/digits/claws/thumbs, multi-segment wings, tentacles/antennae/feelers/kelp, and tails)
     * across all 53 hero rigs so extremities breathe, grip, curl, and trail naturally at 60+ FPS.
     */
    private static void applyFineJointArticulation(String style, String bn, MotionActions.Selection cast,
                                                   float walkMix, double nowMs, float[] a,
                                                   Quaternionf q, Quaternionf add) {
        double sec = nowMs * 0.001;
        // 1. Articulated Fingers, Thumbs, Digits, Claws & Knuckles
        if (bn.contains("finger_") || bn.contains("digit_") || bn.contains("_claw_")
                || bn.contains("knuckle_") || bn.contains("ossified_nail_") || bn.contains("twig_")
                || bn.contains("thumb")) {
            int idx = trailingIndex(bn);
            float idleCurl = 0.09F + 0.06F * (float) Math.sin(sec * 2.4 + idx * 0.55);
            float actionFlex = 0.0F;
            if (cast != null && cast.weight() > 0.05F) {
                float hit = cast.clip().contact() > 0
                        ? cast.clip().contact() / (float) Math.max(1, cast.clip().frames() - 1) : 0.38F;
                actionFlex = cast.time() < hit
                        ? 0.38F * (cast.time() / Math.max(0.06F, hit))
                        : -0.26F * (float) Math.sin(Math.min(1F, (cast.time() - hit) / 0.35F) * Math.PI);
                actionFlex *= cast.weight();
            }
            float curl = idleCurl + actionFlex;
            if (bn.contains("thumb")) {
                add.identity().rotationZ((bn.contains("left") ? -0.65F : 0.65F) * curl).rotateX(0.45F * curl);
            } else {
                add.identity().rotationX(curl);
            }
            q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
            a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            return;
        }
        // 2. Multi-Joint Wings (wrist, elbow, wingtip, falx, fin sails)
        if (bn.startsWith("wing_elbow_") || bn.startsWith("wing_wrist_") || bn.startsWith("wingtip_")
                || bn.startsWith("falx_") || bn.startsWith("sail_")) {
            if (style.equals("ender_dragon_grounded")) return;
            boolean left = bn.contains("left");
            float lag = bn.startsWith("wing_elbow_") ? 0.55F : (bn.startsWith("wing_wrist_") ? 1.05F : 1.55F);
            float amp = (0.06F + 0.07F * walkMix) * (bn.startsWith("wingtip_") || bn.startsWith("falx_") ? 1.35F : 1.0F);
            float wave = (float) Math.sin(sec * 5.2 - lag) * amp;
            add.identity().rotationZ(left ? wave : -wave).rotateX(wave * 0.35F);
            q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
            a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            return;
        }
        // 3. Tentacles, Antennae, Feelers, Kelp & Wind Streamers
        if (bn.startsWith("tentacle_") || bn.startsWith("antenna_") || bn.startsWith("feeler_")
                || bn.contains("_kelp_") || bn.startsWith("streamer_")) {
            int idx = trailingIndex(bn);
            float tierLag = bn.endsWith("_tip") || bn.endsWith("_smoke") || bn.contains("_hook_") ? 1.45F
                    : (bn.endsWith("_mid") ? 0.75F : 0.0F);
            float amp = (bn.startsWith("antenna_") || bn.startsWith("feeler_")) ? 0.11F : (0.08F + 0.08F * walkMix);
            if (tierLag > 1.0F) amp *= 1.35F;
            float pitchWave = (float) Math.sin(sec * 3.6 + idx * 0.85 - tierLag) * amp;
            float yawWave = (float) Math.cos(sec * 2.7 + idx * 1.15 - tierLag) * amp * 0.75F;
            add.identity().rotationX(pitchWave).rotateZ(yawWave);
            q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
            a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            return;
        }
        // 4. Multi-Segment Tails
        if (bn.equals("tail") || bn.startsWith("tail_") || bn.startsWith("m_tail_lock_")) {
            int seg = trailingIndex(bn);
            float phaseLag = seg * 0.52F;
            float amp = (0.055F + 0.065F * walkMix) * (1.0F + Math.min(4, seg) * 0.16F);
            float swayY = (float) Math.sin(sec * 3.4 - phaseLag) * amp;
            float swayX = (float) Math.cos(sec * 2.5 - phaseLag * 0.8F) * amp * 0.45F;
            add.identity().rotationY(swayY).rotateX(swayX);
            q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
            a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
        }
    }

    private static int trailingIndex(String name) {
        for (int i = name.length() - 1; i >= 0; i--) {
            char c = name.charAt(i);
            if (c >= '0' && c <= '9') return c - '0';
        }
        return 0;
    }

    private static boolean allowsLowerBodyLocomotion(String style, MotionLibrary.Clip clip) {
        if (clip == null) return false;
        String id = clip.id();
        if (style.equals("vindicator") && (id.equals("r") || id.equals("execute"))) return false;
        // Exclude full-body mobility, airborne, stun/death/recall, or anchored artillery clips.
        return switch (id) {
            case "death", "revive", "respawn", "rise", "recall", "stun", "hurt", "hit", "hit_side",
                    "pounce", "leap", "dash", "roll", "q_roll", "burrow", "burrow_idle", "sleep", "nap",
                    "dive", "charge", "rush", "r_place", "slam", "deploy", "fire", "finale", "aim",
                    "longrush", "shoal", "climb_wall", "w_glide", "e_swap", "q_wall", "q_chain",
                    "r_sweep_hold", "r_altar_loop", "e_phase", "q_phase", "r_choir_loop", "r_brace",
                    "lurk", "q_exit", "tempest", "giant" -> false;
            default -> !style.equals("slime") && !style.equals("magma_cube") && !style.equals("shulker")
                    && !style.equals("ghast") && !style.equals("bee") && !style.equals("phantom")
                    && !style.equals("guardian") && !style.equals("elder_guardian") && !style.equals("wither")
                    && !style.equals("ender_dragon");
        };
    }

    private static boolean isBruteAxeAttack(String id) {
        return switch (id) {
            case "attack", "attack_alt", "step_cut", "crit", "flurry", "q", "rupture", "axe" -> true;
            default -> false;
        };
    }

    private static void applyDragonGroundedWingFold(String bone, float[] a, Quaternionf q, Quaternionf add) {
        // #3a Ender Dragon grounded: fold wings VERTICALLY UPRIGHT ("竖着立着收起来") parallel to flanks with clean daylight gap (ZERO clipping)!
        switch (bone) {
            case "wing_left" -> {
                add.identity().rotationZ(-1.32F).rotateY(-0.22F).rotateX(0.14F);
                q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
            case "wing_right" -> {
                add.identity().rotationZ(1.32F).rotateY(0.22F).rotateX(0.14F);
                q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
            case "wing_elbow_left" -> {
                add.identity().rotationZ(1.92F).rotateY(0.14F);
                q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
            case "wing_elbow_right" -> {
                add.identity().rotationZ(-1.92F).rotateY(-0.14F);
                q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
            case "wing_wrist_left" -> {
                add.identity().rotationZ(-0.48F).rotateY(0.08F);
                q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
            case "wing_wrist_right" -> {
                add.identity().rotationZ(0.48F).rotateY(-0.08F);
                q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
            case "wingtip_left" -> {
                add.identity().rotationZ(-0.18F).rotateY(0.06F);
                q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
            case "wingtip_right" -> {
                add.identity().rotationZ(0.18F).rotateY(-0.06F);
                q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
        }
    }

    private static void applyBoggedSkillOverlay(String bone, MotionLibrary.Clip clip, float t,
                                                float[] b, Quaternionf q, Quaternionf add) {
        // #11a Bogged reworked Mushroom-Planter & Blowgun-Detonator skill animations!
        String id = clip.id();
        float bell = (float) Math.sin(Math.clamp(t, 0F, 1F) * Math.PI);
        if ("q".equals(id)) {
            // Q (Plant Glow-Mushroom): lower blowgun at right side while left hand winds back & lobs mushroom pod in an arc!
            float throwSwing = t < 0.42F ? -1.45F * (t / 0.42F) : -1.45F + 2.35F * Math.clamp((t - 0.42F) / 0.35F, 0F, 1F);
            switch (bone) {
                case "left_arm" -> {
                    q.identity().rotationX(throwSwing - 0.35F).rotateY(-0.22F);
                    b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
                }
                case "right_arm" -> {
                    q.identity().rotationX(0.25F).rotateZ(0.18F);
                    b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
                }
                case "chest" -> {
                    add.identity().rotationY(-0.34F * bell).rotateX(0.16F * bell);
                    q.set(b[3], b[4], b[5], b[6]).mul(add).normalize();
                    b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
                }
            }
        } else if ("w".equals(id)) {
            // W (Spore-Breaker Blowgun Dart): raise blowgun straight to Bogged's mouth gripped by BOTH hands & snap recoil!
            float kick = t > 0.36F ? (float) Math.sin(Math.clamp((t - 0.36F) / 0.35F, 0F, 1F) * Math.PI) * 0.24F : 0F;
            switch (bone) {
                case "right_arm" -> {
                    q.identity().rotationX(-1.42F - kick).rotateY(0.32F);
                    b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
                }
                case "left_arm" -> {
                    q.identity().rotationX(-1.38F - kick).rotateY(-0.36F);
                    b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
                }
                case "weapon" -> {
                    b[7] = Math.max(b[7], 1.15F);
                    b[8] = Math.max(b[8], 1.15F);
                    b[9] = Math.max(b[9], 1.15F);
                }
                case "chest", "head" -> {
                    add.identity().rotationX(-0.14F - kick * 0.65F);
                    q.set(b[3], b[4], b[5], b[6]).mul(add).normalize();
                    b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
                }
            }
        } else if ("e".equals(id)) {
            // E (Shroom-Bounce Leap): acrobatic tucked forward bounce vault!
            switch (bone) {
                case "chest" -> {
                    add.identity().rotationX(0.45F * bell);
                    q.set(b[3], b[4], b[5], b[6]).mul(add).normalize();
                    b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
                }
                case "left_arm", "right_arm" -> {
                    q.identity().rotationX(0.65F * bell).rotateZ(bone.startsWith("left") ? -0.45F * bell : 0.45F * bell);
                    b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
                }
            }
        } else if ("r".equals(id)) {
            // R (Mother-Shroom Bloom): raise both arms & glowing blowgun dramatically skyward to erupt the Giant Canopy!
            switch (bone) {
                case "right_arm" -> {
                    q.identity().rotationX(-2.45F * bell).rotateZ(0.28F * bell);
                    b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
                }
                case "left_arm" -> {
                    q.identity().rotationX(-2.35F * bell).rotateZ(-0.28F * bell);
                    b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
                }
                case "chest" -> {
                    add.identity().rotationX(-0.26F * bell);
                    q.set(b[3], b[4], b[5], b[6]).mul(add).normalize();
                    b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
                }
            }
        }
    }

    private static void applyVindicatorDunkOverlay(String bone, MotionLibrary.Clip clip, float t,
                                                   float[] b, Quaternionf q, Quaternionf add) {
        // Darius-style leaping two-hand overhead guillotine dunk!
        float hit = clip.contact() > 0 ? clip.contact() / (float)(clip.frames() - 1) : 0.44F;
        float lift, chop;
        if (t <= hit) {
            float u = Math.clamp(t / Math.max(0.06F, hit), 0F, 1F);
            lift = (float) Math.sin(Math.min(1F, u * 1.15F) * Math.PI * 0.5);
            chop = u > 0.72F ? ((u - 0.72F) / 0.28F) * ((u - 0.72F) / 0.28F) : 0F;
        } else {
            float u = Math.clamp((t - hit) / Math.max(0.06F, 1F - hit), 0F, 1F);
            float recover = 1F - u * u * (3F - 2F * u);
            lift = 0F;
            chop = recover;
        }
        switch (bone) {
            case "right_arm" -> {
                add.identity().rotationX(-2.35F * lift + 1.55F * chop).rotateZ(-0.18F * lift);
                q.set(b[3], b[4], b[5], b[6]).mul(add).normalize();
                b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
            }
            case "left_arm" -> {
                add.identity().rotationX(-2.15F * lift + 1.35F * chop).rotateY(0.32F * (lift + chop));
                q.set(b[3], b[4], b[5], b[6]).mul(add).normalize();
                b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
            }
            case "chest" -> {
                add.identity().rotationX(-0.34F * lift + 0.56F * chop);
                q.set(b[3], b[4], b[5], b[6]).mul(add).normalize();
                b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
            }
        }
    }

    private static void applyVindicatorPullOverlay(String bone, MotionLibrary.Clip clip, float t,
                                                   float[] b, Quaternionf q, Quaternionf add) {
        // Darius Apprehend: extend axe far forward, then violently wrench torso & arm backward!
        float hit = clip.contact() > 0 ? clip.contact() / (float)(clip.frames() - 1) : 0.32F;
        float reach = t <= hit ? (float) Math.sin((t / Math.max(0.05F, hit)) * Math.PI * 0.5) : 0F;
        float yank = t > hit ? (1F - Math.clamp((t - hit) / Math.max(0.08F, 1F - hit), 0F, 1F)) : 0F;
        switch (bone) {
            case "right_arm" -> {
                add.identity().rotationX(-1.35F * reach + 0.45F * yank).rotateY(-0.38F * reach + 0.92F * yank);
                q.set(b[3], b[4], b[5], b[6]).mul(add).normalize();
                b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
            }
            case "chest" -> {
                add.identity().rotationX(0.28F * reach - 0.32F * yank).rotateY(-0.28F * reach + 0.58F * yank);
                q.set(b[3], b[4], b[5], b[6]).mul(add).normalize();
                b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
            }
        }
    }

    private static void applyGiantDoorBrace(String bone, float[] a, Quaternionf q, Quaternionf add) {
        // One-handed tower-shield grip: ONLY right arm reaches forward to grip the center rear handle;
        // left arm remains 100% untouched so it swings naturally during movement with ZERO clipping!
        switch (bone) {
            case "chest" -> {
                add.identity().rotationY(-0.12F).rotateX(0.06F);
                q.set(a[3], a[4], a[5], a[6]).mul(add).normalize();
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
            case "right_arm" -> {
                q.identity().rotationX(-0.92F).rotateY(-0.24F).rotateZ(-0.10F);
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
            case "right_forearm" -> {
                q.identity().rotationX(-0.34F).rotateY(-0.18F);
                a[3]=q.x; a[4]=q.y; a[5]=q.z; a[6]=q.w;
            }
        }
    }

    /**
     * Full-suite LoL Hecarim Two-Handed Long War-Spear / Halberd Animation System for {@code skeleton_horse_rider}:
     * 1) Overhauls ALL idle, ready, gallop/move/sprint, basic attacks (cleave, thrust, rearing crit), and Q/W/E/R
     *    choreography for a weighty 65px (4.06-block) two-handed polearm.
     * 2) Solves exact analytic 2-bone Law-of-Cosines IK for {@code left_arm} + {@code left_forearm} + {@code left_hand}
     *    in {@code chest} space so the left skeletal hand stays physically locked around the rear polearm haft at all times!
     */
    private static void applyHorseRiderTwoHandedRig(MotionLibrary.Rig rig,
                                                    MotionLocomotion.Sample base, MotionLocomotion.Sample layer,
                                                    float mix, MotionActions.Selection cast, double nowMs,
                                                    float[] eval10) {
        var bones = rig.bones();
        int iHips = -1, iChest = -1, iHead = -1, iBody = -1;
        int iArmR = -1, iForeR = -1, iHandR = -1, iWeapon = -1;
        int iArmL = -1, iForeL = -1, iHandL = -1;
        int iMBody = -1, iMNeck = -1, iMLegLF = -1, iMLegRF = -1;
        for (int i = 0; i < bones.size(); i++) {
            String n = bones.get(i).name();
            switch (n) {
                case "hips" -> iHips = i;
                case "chest" -> iChest = i;
                case "head" -> iHead = i;
                case "body" -> iBody = i;
                case "right_arm" -> iArmR = i;
                case "right_forearm" -> iForeR = i;
                case "right_hand" -> iHandR = i;
                case "weapon" -> iWeapon = i;
                case "left_arm" -> iArmL = i;
                case "left_forearm" -> iForeL = i;
                case "left_hand" -> iHandL = i;
                case "m_body" -> iMBody = i;
                case "m_neck" -> iMNeck = i;
                case "m_left_front_leg" -> iMLegLF = i;
                case "m_right_front_leg" -> iMLegRF = i;
                default -> {
                    if (n.startsWith("fx_")) {
                        int o = i * 10;
                        eval10[o + 7] = eval10[o + 8] = eval10[o + 9] = 0F;
                    }
                }
            }
        }
        if (iChest < 0 || iArmR < 0 || iForeR < 0 || iHandR < 0 || iWeapon < 0
                || iArmL < 0 || iForeL < 0 || iHandL < 0) return;

        // Always keep the 3D long war-halberd 100% visible (prevents legacy W throw track from hiding weapon!)
        int oW = iWeapon * 10;
        eval10[oW] = eval10[oW + 1] = eval10[oW + 2] = 0F;
        eval10[oW + 7] = eval10[oW + 8] = eval10[oW + 9] = 1F;

        String baseId = layer != null && mix >= 0.5F ? layer.clip().id() : base.clip().id();
        String castId = cast != null && cast.weight() > 0.01F ? cast.clip().id() : "";
        if ("death".equals(baseId)) return; // Let authored collapse ragdoll play untouched on death

        float moveW = walkingWeight(base, layer, mix);
        float breath = (float) Math.sin(nowMs * 0.0026);
        float gallop = (float) Math.sin(nowMs * 0.0125);
        float gallopCos = (float) Math.cos(nowMs * 0.0125);

        // 1) Base Two-Handed Hecarim Polearm Locomotion Pose (Idle / Ready / Gallop / Flourish)
        float hipsRx = 0.06F + 0.16F * moveW + 0.035F * gallop * moveW;
        float hipsRy = -0.10F * (1F - 0.5F * moveW);
        float hipsRz = 0F;
        float chestRx = 0.05F + 0.15F * moveW + 0.025F * breath * (1F - moveW);
        float chestRy = -0.22F + 0.06F * moveW + 0.04F * gallopCos * moveW;
        float chestRz = 0.03F * gallopCos * moveW;
        float headRx = -0.08F - 0.16F * moveW;
        float headRy = 0.18F - 0.06F * moveW;

        // Front-hand (right_arm -> right_forearm -> right_hand -> weapon) carries the 65px halberd diagonally across front-right
        // so the gleaming spearhead projects past the warhorse's shoulder and the rear +21.6px haft crosses within left_hand's grip!
        float armRRx = -0.74F - 0.22F * moveW + 0.065F * gallop * moveW + 0.03F * breath;
        float armRRy = -0.16F + 0.06F * moveW;
        float armRRz = 0.24F - 0.05F * moveW;
        float foreRRx = -0.52F + 0.08F * moveW + 0.04F * gallopCos * moveW;
        float foreRRy = 0.14F;
        float foreRRz = -0.06F;
        float handRRx = 0.30F + 0.12F * moveW;
        float handRRy = 0.54F - 0.08F * moveW;
        float handRRz = -0.14F;

        float mountPitchAdd = 0F, mountYawAdd = 0F, neckPitchAdd = 0F, legLiftAdd = 0F;

        if ("inspect".equals(baseId) || "taunt".equals(baseId)) {
            float bt = layer != null && mix >= 0.5F ? layer.time() : base.time();
            float sal = (float) Math.sin(Math.clamp(bt, 0F, 1F) * Math.PI);
            chestRx -= 0.18F * sal;
            chestRy += 0.16F * sal;
            armRRx -= 0.58F * sal;
            handRRx -= 0.25F * sal;
            handRRy -= 0.14F * sal;
            neckPitchAdd -= 0.22F * sal;
        }

        // 2) Blend Active Two-Handed Combat & Skill Choreography (LoL Hecarim style!)
        float cw = cast != null ? Math.clamp(cast.weight(), 0F, 1F) : 0F;
        if (cw > 0.005F && cast != null) {
            float t = Math.clamp(cast.time(), 0F, 1F);
            float bell = (float) Math.sin(t * Math.PI);
            float cHipsRx = hipsRx, cHipsRy = hipsRy, cHipsRz = hipsRz;
            float cChestRx = chestRx, cChestRy = chestRy, cChestRz = chestRz;
            float cHeadRx = headRx, cHeadRy = headRy;
            float cArmRRx = armRRx, cArmRRy = armRRy, cArmRRz = armRRz;
            float cForeRRx = foreRRx, cForeRRy = foreRRy, cForeRRz = foreRRz;
            float cHandRRx = handRRx, cHandRRy = handRRy, cHandRRz = handRRz;

            switch (castId) {
                case "q", "edge" -> {
                    // LoL Hecarim Q (暴走 / 回旋骨戟): Two-handed diagonal cock-back -> full -360° horizontal halberd whirl in saddle!
                    float coil, sweepFrac, env, riderYaw;
                    if (t < 0.17F) {
                        float u = t / 0.17F;
                        coil = u * u * (3F - 2F * u);
                        sweepFrac = 0F;
                        env = coil;
                        riderYaw = 0.58F * coil;
                    } else if (t < 0.80F) {
                        float u = (t - 0.17F) / 0.63F;
                        sweepFrac = u < 0.5F ? 2F * u * u : 1F - (float) Math.pow(-2F * u + 2F, 2) * 0.5F;
                        coil = 1F - Math.min(1F, u * 3.5F);
                        env = 1F;
                        riderYaw = 0.58F - (float) (Math.PI * 2.0 + 0.72) * sweepFrac;
                    } else {
                        float u = (t - 0.80F) / 0.20F;
                        float settle = u * u * (3F - 2F * u);
                        coil = 0F;
                        sweepFrac = 1F;
                        env = 1F - settle;
                        float endYaw = (float) Math.IEEEremainder(0.58 - (Math.PI * 2.0 + 0.72), Math.PI * 2.0);
                        riderYaw = endYaw * (1F - settle);
                    }
                    float whip = (float) Math.sin(Math.clamp((t - 0.14F) / 0.70F, 0F, 1F) * Math.PI);
                    cHipsRx = 0.24F * env;
                    cHipsRy = riderYaw;
                    cHipsRz = -0.13F * whip;
                    cChestRx = 0.18F * env;
                    cChestRy = -0.26F * whip + 0.24F * coil;
                    cChestRz = -0.08F * whip;
                    cHeadRx = -0.16F * env;
                    cHeadRy = -0.28F * whip;
                    // Outstretched two-handed horizontal halberd sweep: spearhead whips out along outer ring while rear haft crosses chest!
                    cArmRRx = -0.92F * env - 0.76F * (1F - env) - 0.28F * coil;
                    cArmRRy = -0.10F * env + 0.35F * coil;
                    cArmRRz = 0.82F * env + 0.22F * (1F - env);
                    cForeRRx = -0.32F * env - 0.52F * (1F - env) - 0.35F * coil;
                    cForeRRy = 0.18F;
                    cForeRRz = 0.08F * whip;
                    cHandRRx = 0.78F * env + 0.30F * (1F - env) - 0.30F * coil;
                    cHandRRy = 0.68F * env + 0.52F * (1F - env);
                    cHandRRz = -0.22F * env;
                    mountPitchAdd = -0.16F * whip;
                    mountYawAdd = -0.20F * (float) Math.sin(sweepFrac * Math.PI * 2.0) * env;
                    neckPitchAdd = -0.22F * whip;
                    legLiftAdd = -0.48F * whip;
                }
                case "attack" -> {
                    // Basic Attack 1: Wide Hecarim two-handed right-to-left diagonal cavalry halberd cleave!
                    float hit = 0.38F;
                    if (t < hit) {
                        float u = t / hit;
                        float s = u * u * (3F - 2F * u);
                        cHipsRy = -0.32F * s;
                        cChestRy = -0.54F * s;
                        cChestRx = -0.08F * s;
                        cArmRRx = -1.18F * s - 0.74F * (1F - s);
                        cArmRRy = -0.42F * s;
                        cArmRRz = 0.58F * s + 0.24F * (1F - s);
                        cForeRRx = -0.68F * s - 0.52F * (1F - s);
                        cHandRRx = 0.08F;
                        cHandRRy = 0.58F;
                    } else {
                        float u = (t - hit) / (1F - hit);
                        float slash = (float) Math.sin(Math.min(1F, u * 2.1F) * Math.PI * 0.5);
                        float rec = 1F - u * u * (3F - 2F * u);
                        cHipsRy = (-0.32F + 0.86F * slash) * rec;
                        cHipsRx = 0.22F * slash * rec;
                        cChestRy = (-0.54F + 1.24F * slash) * rec - 0.22F * (1F - rec);
                        cChestRx = 0.24F * slash * rec;
                        cHeadRy = -0.32F * slash * rec;
                        cArmRRx = (-1.18F + 0.36F * slash) * rec - 0.74F * (1F - rec);
                        cArmRRy = (-0.42F + 0.92F * slash) * rec - 0.16F * (1F - rec);
                        cArmRRz = (0.58F - 0.38F * slash) * rec + 0.24F * (1F - rec);
                        cForeRRx = (-0.68F + 0.42F * slash) * rec - 0.52F * (1F - rec);
                        cHandRRx = (0.15F + 0.58F * slash) * rec + 0.30F * (1F - rec);
                        cHandRRy = (0.58F + 0.16F * slash) * rec + 0.54F * (1F - rec);
                    }
                }
                case "attack2" -> {
                    // Basic Attack 2: Heavy two-handed lunging cavalry long-spear impale thrust!
                    float hit = 0.36F;
                    if (t < hit) {
                        float u = t / hit;
                        float s = u * u * (3F - 2F * u);
                        cHipsRy = -0.26F * s;
                        cChestRy = -0.38F * s;
                        cChestRx = 0.10F * s;
                        cArmRRx = -0.42F * s - 0.74F * (1F - s);
                        cArmRRy = -0.24F * s;
                        cArmRRz = 0.32F;
                        cForeRRx = -0.88F * s - 0.52F * (1F - s);
                        cHandRRx = -0.10F * s + 0.30F * (1F - s);
                        cHandRRy = 0.48F;
                    } else {
                        float u = (t - hit) / (1F - hit);
                        float thrust = (float) Math.sin(Math.min(1F, u * 2.4F) * Math.PI * 0.5);
                        float rec = 1F - u * u * (3F - 2F * u);
                        cHipsRx = 0.26F * thrust * rec;
                        cHipsRy = 0.24F * thrust * rec;
                        cChestRx = 0.28F * thrust * rec;
                        cChestRy = 0.34F * thrust * rec - 0.22F * (1F - rec);
                        cHeadRx = -0.24F * thrust * rec;
                        cArmRRx = (-0.42F - 0.92F * thrust) * rec - 0.74F * (1F - rec);
                        cArmRRy = (-0.24F + 0.32F * thrust) * rec - 0.16F * (1F - rec);
                        cArmRRz = 0.18F;
                        cForeRRx = (-0.88F + 0.74F * thrust) * rec - 0.52F * (1F - rec);
                        cHandRRx = (-0.10F + 0.82F * thrust) * rec + 0.30F * (1F - rec);
                        cHandRRy = (0.48F - 0.12F * thrust) * rec + 0.54F * (1F - rec);
                    }
                }
                case "crit", "passive_momentum" -> {
                    // Empowered E Devastating Charge / Crit: Warhorse rears high while rider slams two-handed halberd down!
                    float hit = 0.42F;
                    if (t < hit) {
                        float u = t / hit;
                        float s = (float) Math.sin(u * Math.PI * 0.5);
                        cHipsRx = -0.18F * s;
                        cChestRx = -0.24F * s;
                        cChestRy = -0.28F * s;
                        cArmRRx = -1.68F * s - 0.74F * (1F - s);
                        cArmRRz = 0.32F;
                        cForeRRx = -0.58F;
                        cHandRRx = -0.18F * s + 0.30F * (1F - s);
                        cHandRRy = 0.52F;
                        mountPitchAdd = -0.32F * s;
                        neckPitchAdd = -0.28F * s;
                        legLiftAdd = -0.78F * s;
                    } else {
                        float u = (t - hit) / (1F - hit);
                        float slam = (float) Math.sin(Math.min(1F, u * 2.3F) * Math.PI * 0.5);
                        float rec = 1F - u * u * (3F - 2F * u);
                        cHipsRx = 0.30F * slam * rec;
                        cChestRx = 0.34F * slam * rec;
                        cChestRy = 0.32F * slam * rec - 0.22F * (1F - rec);
                        cArmRRx = (-1.68F + 0.96F * slam) * rec - 0.74F * (1F - rec);
                        cForeRRx = (-0.58F + 0.38F * slam) * rec - 0.52F * (1F - rec);
                        cHandRRx = (-0.18F + 1.05F * slam) * rec + 0.30F * (1F - rec);
                        cHandRRy = 0.50F;
                        mountPitchAdd = 0.14F * slam * rec;
                    }
                }
                case "w", "scabbard" -> {
                    // W (天雷马阵): Hoist the two-handed long war-spear diagonally skyward to summon thunder onto the warhorse!
                    cHipsRx = -0.10F * bell;
                    cChestRx = -0.24F * bell;
                    cChestRy = -0.12F;
                    cHeadRx = -0.32F * bell;
                    cArmRRx = -0.74F - 0.94F * bell;
                    cArmRRy = -0.10F;
                    cArmRRz = 0.22F;
                    cForeRRx = -0.52F + 0.18F * bell;
                    cHandRRx = 0.30F - 0.55F * bell;
                    cHandRRy = 0.52F;
                    mountPitchAdd = -0.20F * bell;
                    neckPitchAdd = -0.26F * bell;
                    legLiftAdd = -0.45F * bell;
                }
                case "e", "sidestep" -> {
                    // E (毁灭冲锋): Warhorse rears & surges into low predatory sprint, two-handed lance couched straight ahead!
                    cHipsRx = 0.26F * bell + 0.16F * (1F - bell);
                    cChestRx = 0.28F * bell + 0.14F * (1F - bell);
                    cChestRy = -0.12F;
                    cHeadRx = -0.26F * bell;
                    cArmRRx = -1.12F * bell - 0.84F * (1F - bell);
                    cArmRRy = -0.06F;
                    cArmRRz = 0.18F;
                    cForeRRx = -0.26F * bell - 0.46F * (1F - bell);
                    cHandRRx = 0.52F * bell + 0.34F * (1F - bell);
                    cHandRRy = 0.44F;
                    mountPitchAdd = t < 0.35F ? -0.24F * (float) Math.sin((t / 0.35F) * Math.PI) : 0.08F * bell;
                    legLiftAdd = t < 0.35F ? -0.55F * (float) Math.sin((t / 0.35F) * Math.PI) : 0F;
                }
                case "r_charge" -> {
                    // R Charge (幽冥百骑蓄力): Coiled low two-handed cavalry couched-lance stance vibrating with spectral energy!
                    float pulse = (float) Math.sin(nowMs * 0.024) * 0.05F;
                    cHipsRx = 0.24F;
                    cChestRx = 0.26F;
                    cChestRy = -0.28F + pulse;
                    cHeadRx = -0.28F;
                    cArmRRx = -0.96F + pulse;
                    cArmRRy = -0.22F;
                    cArmRRz = 0.26F;
                    cForeRRx = -0.58F;
                    cHandRRx = 0.44F;
                    cHandRRy = 0.52F;
                    mountPitchAdd = -0.10F + pulse;
                }
                case "r", "sentence" -> {
                    // R Release (幽冥百骑冲锋 + 终点横扫): Low unstoppable couched-lance charge -> wide two-handed arrival cleave!
                    if (t < 0.58F) {
                        cHipsRx = 0.28F;
                        cChestRx = 0.30F;
                        cChestRy = -0.10F;
                        cHeadRx = -0.32F;
                        cArmRRx = -1.18F;
                        cArmRRy = -0.06F;
                        cArmRRz = 0.18F;
                        cForeRRx = -0.22F;
                        cHandRRx = 0.58F;
                        cHandRRy = 0.44F;
                    } else {
                        float u = (t - 0.58F) / 0.42F;
                        float sweep = (float) Math.sin(Math.min(1F, u * 1.8F) * Math.PI * 0.5);
                        float rec = 1F - u * u * (3F - 2F * u);
                        cHipsRx = 0.24F * rec;
                        cHipsRy = (-0.35F + 1.15F * sweep) * rec;
                        cChestRx = 0.22F * rec;
                        cChestRy = (-0.42F + 1.35F * sweep) * rec - 0.22F * (1F - rec);
                        cArmRRx = -1.02F * rec - 0.74F * (1F - rec);
                        cArmRRy = (-0.28F + 0.85F * sweep) * rec - 0.16F * (1F - rec);
                        cArmRRz = 0.62F * rec + 0.24F * (1F - rec);
                        cForeRRx = -0.30F * rec - 0.52F * (1F - rec);
                        cHandRRx = (0.58F + 0.25F * sweep) * rec + 0.30F * (1F - rec);
                        cHandRRy = 0.62F * rec + 0.54F * (1F - rec);
                    }
                }
                default -> { }
            }

            hipsRx += (cHipsRx - hipsRx) * cw;
            hipsRy += (cHipsRy - hipsRy) * cw;
            hipsRz += (cHipsRz - hipsRz) * cw;
            chestRx += (cChestRx - chestRx) * cw;
            chestRy += (cChestRy - chestRy) * cw;
            chestRz += (cChestRz - chestRz) * cw;
            headRx += (cHeadRx - headRx) * cw;
            headRy += (cHeadRy - headRy) * cw;
            armRRx += (cArmRRx - armRRx) * cw;
            armRRy += (cArmRRy - armRRy) * cw;
            armRRz += (cArmRRz - armRRz) * cw;
            foreRRx += (cForeRRx - foreRRx) * cw;
            foreRRy += (cForeRRy - foreRRy) * cw;
            foreRRz += (cForeRRz - foreRRz) * cw;
            handRRx += (cHandRRx - handRRx) * cw;
            handRRy += (cHandRRy - handRRy) * cw;
            handRRz += (cHandRRz - handRRz) * cw;
            mountPitchAdd *= cw;
            mountYawAdd *= cw;
            neckPitchAdd *= cw;
            legLiftAdd *= cw;
        }

        Quaternionf qTmp = new Quaternionf();
        Quaternionf qAdd = new Quaternionf();
        if (iHips >= 0) setQuatZYX(eval10, iHips, hipsRx, hipsRy, hipsRz, qTmp);
        setQuatZYX(eval10, iChest, chestRx, chestRy, chestRz, qTmp);
        if (iBody >= 0) setQuatZYX(eval10, iBody, 0F, 0F, 0F, qTmp);
        if (iHead >= 0) setQuatZYX(eval10, iHead, headRx, headRy, 0F, qTmp);

        setQuatZYX(eval10, iArmR, armRRx, armRRy, armRRz, qTmp);
        setQuatZYX(eval10, iForeR, foreRRx, foreRRy, foreRRz, qTmp);
        setQuatZYX(eval10, iHandR, handRRx, handRRy, handRRz, qTmp);
        setQuatZYX(eval10, iWeapon, 0F, 0F, 0F, qTmp);

        // Apply warhorse banking/rearing overlays when active
        if (Math.abs(mountPitchAdd) > 1e-4F || Math.abs(mountYawAdd) > 1e-4F) {
            if (iMBody >= 0) mulQuatXY(eval10, iMBody, mountPitchAdd, mountYawAdd, qTmp, qAdd);
            if (iMNeck >= 0) mulQuatXY(eval10, iMNeck, neckPitchAdd, mountYawAdd * 0.6F, qTmp, qAdd);
            if (iMLegLF >= 0 && Math.abs(legLiftAdd) > 1e-4F) mulQuatXY(eval10, iMLegLF, legLiftAdd, 0F, qTmp, qAdd);
            if (iMLegRF >= 0 && Math.abs(legLiftAdd) > 1e-4F) mulQuatXY(eval10, iMLegRF, legLiftAdd * 0.72F, 0F, qTmp, qAdd);
        }

        // 3) Exact Analytic 2-Bone IK Solver locking left_hand directly onto the rear polearm haft in chest space!
        if (!"stun".equals(baseId)) {
            lockLeftHandToPolearmHaft(eval10, iArmR, iForeR, iHandR, iWeapon, iArmL, iForeL, iHandL);
        }
    }

    private static void setQuatZYX(float[] eval10, int idx, float rx, float ry, float rz, Quaternionf q) {
        int o = idx * 10;
        eval10[o] = eval10[o + 1] = eval10[o + 2] = 0F;
        q.identity().rotationZYX(rz, ry, rx);
        eval10[o + 3] = q.x;
        eval10[o + 4] = q.y;
        eval10[o + 5] = q.z;
        eval10[o + 6] = q.w;
    }

    private static void mulQuatXY(float[] eval10, int idx, float rx, float ry, Quaternionf q, Quaternionf add) {
        int o = idx * 10;
        add.identity().rotationX(rx).rotateY(ry);
        q.set(eval10[o + 3], eval10[o + 4], eval10[o + 5], eval10[o + 6]).mul(add).normalize();
        eval10[o + 3] = q.x;
        eval10[o + 4] = q.y;
        eval10[o + 5] = q.z;
        eval10[o + 6] = q.w;
    }

    private static void lockLeftHandToPolearmHaft(float[] eval10, int iArmR, int iForeR, int iHandR, int iWeapon,
                                                  int iArmL, int iForeL, int iHandL) {
        final float L1 = 4.50F, L2 = 4.56F, MAX_REACH = 8.86F;
        Vector3f sR = new Vector3f(-5.0F, -8.0F, 0.0F);
        Vector3f sL = new Vector3f(5.0F, -8.0F, 0.0F);

        int oAR = iArmR * 10, oFR = iForeR * 10, oHR = iHandR * 10, oW = iWeapon * 10;
        Quaternionf qArmR = new Quaternionf(eval10[oAR + 3], eval10[oAR + 4], eval10[oAR + 5], eval10[oAR + 6]);
        Quaternionf qForeW = new Quaternionf(qArmR).mul(eval10[oFR + 3], eval10[oFR + 4], eval10[oFR + 5], eval10[oFR + 6]);
        Quaternionf qHandW = new Quaternionf(qForeW).mul(eval10[oHR + 3], eval10[oHR + 4], eval10[oHR + 5], eval10[oHR + 6]);
        Quaternionf qWeapW = new Quaternionf(qHandW).mul(eval10[oW + 3], eval10[oW + 4], eval10[oW + 5], eval10[oW + 6]).normalize();

        // Forward kinematics of right_hand (front grip fulcrum) in chest local space
        Vector3f seg1 = qArmR.transform(new Vector3f(0F, L1, 0F));
        Vector3f seg2 = qForeW.transform(new Vector3f(0F, L2, 0F));
        Vector3f pRightHand = new Vector3f(sR).add(seg1).add(seg2);

        // Rear haft direction (+Z of weapon) in chest local space
        Vector3f uRear = qWeapW.transform(new Vector3f(0F, 0F, 1F)).normalize();
        Vector3f toLeftShoulder = new Vector3f(sL).sub(pRightHand);
        float dGrip = Math.clamp(toLeftShoulder.dot(uRear), 7.6F, 13.2F);
        Vector3f pGrip = new Vector3f(pRightHand).fma(dGrip, uRear);

        // If an extreme reach swing pulls the rear haft slightly outside left_arm's 8.86px envelope,
        // pivot weapon about the front-hand fulcrum toward the left hand's reach sphere so both hands NEVER separate!
        Vector3f diff = new Vector3f(pGrip).sub(sL);
        float dist = diff.length();
        if (dist > MAX_REACH && toLeftShoulder.lengthSquared() > 1e-3F) {
            Vector3f dirToShoulder = new Vector3f(toLeftShoulder).normalize();
            Vector3f desiredRear = new Vector3f(uRear);
            for (int iter = 0; iter < 5 && dist > MAX_REACH; iter++) {
                desiredRear.lerp(dirToShoulder, 0.28F).normalize();
                dGrip = Math.clamp(toLeftShoulder.dot(desiredRear), 7.6F, 13.2F);
                pGrip.set(pRightHand).fma(dGrip, desiredRear);
                dist = diff.set(pGrip).sub(sL).length();
            }
            Quaternionf swingInward = new Quaternionf().rotateTo(uRear, desiredRear);
            Quaternionf qWeapNew = new Quaternionf(swingInward).mul(qWeapW).normalize();
            Quaternionf qWeapLocal = new Quaternionf(qHandW).conjugate().mul(qWeapNew).normalize();
            eval10[oW + 3] = qWeapLocal.x;
            eval10[oW + 4] = qWeapLocal.y;
            eval10[oW + 5] = qWeapLocal.z;
            eval10[oW + 6] = qWeapLocal.w;
            qWeapW.set(qWeapNew);
            uRear.set(desiredRear);
        }

        // Exact Law-of-Cosines 2-bone IK from sL -> pGrip
        Vector3f v = new Vector3f(pGrip).sub(sL);
        float d = Math.clamp(v.length(), 1.25F, L1 + L2 - 0.04F);
        Vector3f dir = v.lengthSquared() > 1e-5F ? v.normalize() : new Vector3f(0F, 1F, -0.2F).normalize();

        float cosTheta1 = Math.clamp((L1 * L1 + d * d - L2 * L2) / (2F * L1 * d), -0.998F, 0.998F);
        float theta1 = (float) Math.acos(cosTheta1);
        float sinTheta1 = (float) Math.sqrt(Math.max(0F, 1F - cosTheta1 * cosTheta1));

        float cosAlpha = Math.clamp((L1 * L1 + L2 * L2 - d * d) / (2F * L1 * L2), -0.998F, 0.998F);
        float elbowRx = -((float) Math.PI - (float) Math.acos(cosAlpha));

        // Natural outward-left & downward elbow pole vector so left elbow never clips through chest armor!
        Vector3f pole = new Vector3f(0.75F, 0.55F, 0.36F);
        pole.fma(-pole.dot(dir), dir);
        if (pole.lengthSquared() < 1e-4F) pole.set(1F, 0F, 0.2F).fma(-dir.x, dir);
        pole.normalize();

        Vector3f colY = new Vector3f(dir).mul(cosTheta1).fma(sinTheta1, pole).normalize();
        Vector3f colZ = new Vector3f(dir).mul(-sinTheta1).fma(cosTheta1, pole).normalize();
        Vector3f colX = new Vector3f(colY).cross(colZ).normalize();
        colZ.set(colX).cross(colY).normalize();

        Quaternionf qArmL = new Quaternionf().setFromNormalized(new Matrix3f(colX, colY, colZ)).normalize();
        Quaternionf qForeL = new Quaternionf().rotationX(elbowRx);

        int oAL = iArmL * 10, oFL = iForeL * 10, oHL = iHandL * 10;
        eval10[oAL] = eval10[oAL + 1] = eval10[oAL + 2] = 0F;
        eval10[oAL + 3] = qArmL.x; eval10[oAL + 4] = qArmL.y; eval10[oAL + 5] = qArmL.z; eval10[oAL + 6] = qArmL.w;

        eval10[oFL] = eval10[oFL + 1] = eval10[oFL + 2] = 0F;
        eval10[oFL + 3] = qForeL.x; eval10[oFL + 4] = qForeL.y; eval10[oFL + 5] = qForeL.z; eval10[oFL + 6] = qForeL.w;

        // Orient left_hand cleanly along the polearm shaft
        Quaternionf qForeLW = new Quaternionf(qArmL).mul(qForeL).normalize();
        Quaternionf qHandL = new Quaternionf(qForeLW).conjugate().mul(qWeapW).normalize();
        eval10[oHL] = eval10[oHL + 1] = eval10[oHL + 2] = 0F;
        eval10[oHL + 3] = qHandL.x; eval10[oHL + 4] = qHandL.y; eval10[oHL + 5] = qHandL.z; eval10[oHL + 6] = qHandL.w;
    }

    private static void applyCamelRallyOverlay(String bone, MotionLibrary.Clip clip, float t,
                                               float[] b, Quaternionf q, Quaternionf add) {
        float bell = (float) Math.sin(Math.clamp(t, 0F, 1F) * Math.PI);
        switch (bone) {
            case "head", "neck" -> {
                add.identity().rotationX(-0.55F * bell);
                q.set(b[3], b[4], b[5], b[6]).mul(add).normalize();
                b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
            }
            case "body", "chest" -> {
                add.identity().rotationX(-0.28F * bell);
                q.set(b[3], b[4], b[5], b[6]).mul(add).normalize();
                b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
            }
        }
    }

    private static void applyEndermanCarryFix(String bone, float[] b, Quaternionf q) {
        // Natural Enderman two-hand block cradle: arms raised forward & palms cupping the centered void block.
        switch (bone) {
            case "right_arm" -> {
                q.identity().rotationX(-0.92F).rotateY(0.20F).rotateZ(0.08F);
                b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
            }
            case "left_arm" -> {
                q.identity().rotationX(-0.92F).rotateY(-0.20F).rotateZ(-0.08F);
                b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
            }
            case "right_forearm" -> {
                q.identity().rotationX(-0.34F).rotateY(0.16F);
                b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
            }
            case "left_forearm" -> {
                q.identity().rotationX(-0.34F).rotateY(-0.16F);
                b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
            }
            case "chest" -> {
                q.identity().rotationX(0.06F);
                b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
            }
        }
    }

    private static void applyBruteAxeOverlay(String bone, MotionLibrary.Clip clip, float t,
                                             float[] b, Quaternionf q, Quaternionf add) {
        // Amplify Piglin Brute's tiny axe swing into a heavy, readable overhead-diagonal cleave (even bigger on Q)!
        float hit = clip.contact() > 0 ? clip.contact() / (float)(clip.frames() - 1) : 0.36F;
        boolean heavyQ = clip.id().equals("q") || clip.id().equals("rupture") || clip.id().equals("axe");
        float amp = heavyQ ? 1.32F : 1.0F;
        boolean alt = clip.id().equals("attack_alt");
        float dir = alt ? -1F : 1F;
        float swing;
        if (t <= hit) {
            float u = Math.clamp(t / Math.max(0.05F, hit), 0F, 1F);
            // Smooth backswing raise -> explosive snap right into contact frame
            float u2 = u * u;
            swing = (-1.05F * (float)Math.sin(Math.min(1F, u * 1.15F) * Math.PI * 0.72) + 1.65F * u2 * u2) * amp;
        } else {
            float u = Math.clamp((t - hit) / Math.max(0.05F, 1F - hit), 0F, 1F);
            float follow = (float)Math.sin(Math.min(1F, u * 2.2F) * Math.PI * 0.5);
            float recover = 1F - u * u * (3F - 2F * u);
            swing = (0.58F + 0.78F * follow) * recover * amp;
        }
        switch (bone) {
            case "right_arm" -> {
                add.identity().rotationX(swing * 0.96F - 0.22F).rotateY(-swing * 0.62F * dir).rotateZ(-swing * 0.36F * dir);
                q.set(b[3], b[4], b[5], b[6]).mul(add).normalize();
                b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
            }
            case "right_forearm" -> {
                add.identity().rotationX(swing * 0.38F);
                q.set(b[3], b[4], b[5], b[6]).mul(add).normalize();
                b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
            }
            case "chest" -> {
                add.identity().rotationX(swing * 0.25F).rotateY(-swing * 0.42F * dir);
                q.set(b[3], b[4], b[5], b[6]).mul(add).normalize();
                b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
            }
            case "left_arm" -> {
                add.identity().rotationX(-swing * 0.32F).rotateY(swing * 0.26F * dir);
                q.set(b[3], b[4], b[5], b[6]).mul(add).normalize();
                b[3]=q.x; b[4]=q.y; b[5]=q.z; b[6]=q.w;
            }
        }
    }

    private static boolean followsHips(String name) {
        return switch (name) {
            case "root", "hips", "pelvis", "waist",
                    "left_leg", "right_leg", "left_thigh", "right_thigh",
                    "left_shin", "right_shin", "left_calf", "right_calf",
                    "left_foot", "right_foot", "leg_l", "leg_r",
                    "thigh_l", "thigh_r", "shin_l", "shin_r", "foot_l", "foot_r",
                    "coat_right", "coat_left", "coat_back", "skirt", "tunic",
                    "powder_pouch", "smoke_tin" -> true;
            default -> false;
        };
    }

    private static float walkingWeight(MotionLocomotion.Sample base, MotionLocomotion.Sample layer, float mix) {
        float from = gaitClip(base) ? 1 : 0;
        return layer == null ? from : from + ((gaitClip(layer) ? 1 : 0) - from) * mix;
    }

    private static boolean gaitClip(MotionLocomotion.Sample sample) {
        return switch (sample.clip().id()) {
            case "walk", "glide_slow", "move", "sprint", "sprint_dive", "sprint_prowl",
                    "strafe", "strafe_l", "strafe_r", "strafe_left", "strafe_right",
                    "retreat", "back", "sidestep" -> true;
            default -> false;
        };
    }

    private static void blend(float[] a, float[] b, float k, Quaternionf x, Quaternionf y) {
        if (k>=1) {System.arraycopy(b,0,a,0,10);return;}
        for (int i=0;i<3;i++) {
            a[i]+=k*(b[i]-a[i]);
            a[i+7]+=k*(b[i+7]-a[i+7]);
        }
        x.set(a[3],a[4],a[5],a[6]).slerp(y.set(b[3],b[4],b[5],b[6]),k);
        a[3]=x.x;a[4]=x.y;a[5]=x.z;a[6]=x.w;
    }

    void apply(Map<String,ModelPart> parts) {
        apply(parts::get);
        if (live && style.equals("pillager"))
            MotionActions.adjustPillager(actor,rig,parts,nowMs);
    }

    void apply(Function<String,ModelPart> parts) {
        var bones=rig.bones();
        for (int i=0;i<bones.size();i++) {
            String name=bones.get(i).name();
            if (dragon && i==0) continue;
            ModelPart p=parts.apply(name);
            if (p==null) continue;
            int n=i*STRIDE;
            p.x=values[n];p.y=values[n+1];p.z=values[n+2];
            if (dragon && name.equals("body")) {
                p.x+=values[0];p.y+=values[1];p.z+=values[2];
            }
            p.xRot=values[n+3];p.yRot=values[n+4];p.zRot=values[n+5];
            p.xScale=values[n+6];p.yScale=values[n+7];p.zScale=values[n+8];
            p.visible=Math.max(p.xScale, Math.max(p.yScale,p.zScale)) > .0012F;
        }
        if (live) MonsterCostumePose.alignWall(parts, style, actor, age);
        // MOTION_APPLIED
    }
}
