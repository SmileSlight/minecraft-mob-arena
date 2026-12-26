package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.client.rig.ActorAnimatorStore;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.model.geom.ModelPart;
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
        boolean constantSpin = style.equals("zombified_piglin")
                && ((live && MotionActions.zombifiedSpinActive(actor, now))
                    || (cast != null && (cast.clip().id().equals("spin")
                        || (cast.clip().id().equals("r") && cast.time() > 0.08F))));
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
        boolean giantBrace = live && style.equals("giant")
                && dev.mobarena.fullmod.visual.NativeSkillScenes.hasActorFx(actor, "visual:v23_giant_door");
        boolean dragonGroundedFold = style.equals("ender_dragon_grounded")
                && (cast == null || (!cast.clip().id().equals("w") && !cast.clip().id().equals("r") && !cast.clip().id().equals("e")));
        boolean boggedSkill = cast != null && style.equals("bogged")
                && (cast.clip().id().equals("q") || cast.clip().id().equals("w") || cast.clip().id().equals("e") || cast.clip().id().equals("r"));
        boolean ghastMove = style.equals("ghast") && walkingWeight(base, layer, mix) > 0.08F;
        boolean silverfishBurrowed = live && style.equals("silverfish")
                && dev.mobarena.fullmod.visual.SkeletonVisuals.hasStatus(actor, "silverfish_burrowed_v23");
        boolean silverfishMoving = style.equals("silverfish") && walkingWeight(base, layer, mix) > 0.08F;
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
                }
                float maskW = maskWeights[i];
                boolean lower = maskW < 0.99F || followsHips(bone.name());
                float boneCastScale = lower
                        ? (maskW > 0.05F ? (maskW + (1.0F - maskW) * (1.0F - gait)) : (1.0F - gait))
                        : 1.0F;
                float weight = gait > 0 && lower
                        && !(constantSpin && bone.name().equals("root"))
                        && !(witherQSpin && (bone.name().equals("root") || bone.name().equals("hips")))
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
            if (dragonGroundedFold) {
                applyDragonGroundedWingFold(bone.name(), a, delta, local);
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
                if (bn.equals("root")) {
                    // Damp idle vertical clip oscillation so standing still burrowed NEVER jitters or clips (#1b)!
                    if (!silverfishMoving) a[1] *= (1.0F - 0.90F * burrowDepth);
                    // Smooth nose-down dive tilt on burrow, upward burst pop on emerge!
                    float divePitch = burrowVel > 0.01F ? 0.58F * burrowVel
                            : (burrowVel < -0.01F ? -0.42F * Math.abs(burrowVel) : 0F);
                    if (Math.abs(divePitch) > 0.005F) {
                        delta.identity().rotationX(divePitch);
                        local.set(a[3], a[4], a[5], a[6]).mul(delta).normalize();
                        a[3]=local.x; a[4]=local.y; a[5]=local.z; a[6]=local.w;
                    }
                } else if (bn.startsWith("leg_") || bn.startsWith("knee_") || bn.startsWith("jaw_")
                        || bn.startsWith("antenna_") || bn.startsWith("tail_") || bn.startsWith("eye_")) {
                    // Shrink lower limbs, antennae, jaws & tail cleanly underground so ZERO appendages clip through stone!
                    float limbVis = Math.max(0F, 1.0F - burrowDepth * 1.45F);
                    a[7] *= limbVis; a[8] *= limbVis; a[9] *= limbVis;
                } else if (bn.startsWith("crest_") || bn.equals("head") || bn.equals("segment_0") || bn.equals("segment_1")) {
                    if (!silverfishMoving) {
                        a[1] *= (1.0F - 0.85F * burrowDepth);
                    } else {
                        // Subtle fixed-amplitude ridge bob ONLY while gliding forward through stone!
                        float bob = (float) Math.sin(now * 0.018 + (bn.equals("head") ? 0.0 : 0.7)) * 0.45F * burrowDepth;
                        a[1] += bob;
                    }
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
            // Calibrated smooth bury depth so ONLY the armored dorsal head/crest rests stably above ground!
            float smoothD = burrowDepth * burrowDepth * (3.0F - 2.0F * burrowDepth);
            values[1] += 8.4F * smoothD;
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
