package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.client.rig.ActorAnimatorStore;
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
        var local = new Quaternionf();
        var delta = new Quaternionf();
        var angles = new Vector3f();
        float[] a = new float[10], b = new float[10];
        // The magazine and both hands must stay in the same local space while
        // the walking hips carry the entire upper body through the reload.
        float gait = cast != null && style.equals("pillager") && cast.clip().id().equals("reload")
                ? walkingWeight(base, layer, mix) : 0;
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
                float weight = gait > 0 && followsHips(bone.name()) ? cast.weight() * (1 - gait) : cast.weight();
                if (weight > 0) blend(a,b,weight,local,delta);
                // Check the authored frame before the fade back to idle can pull a released prop back to the hand.
                if (live && MotionProjectileProps.detached(style, bone.name(), cast.clip(), cast.time(), b))
                    a[7]=a[8]=a[9]=0;
            }
            var r=bone.rotation();
            local.rotationZYX(r[2]*RAD,r[1]*RAD,r[0]*RAD)
                    .mul(delta.set(a[3],a[4],a[5],a[6])).normalize().getEulerAnglesZYX(angles);
            for (int j=0;j<3;j++) {
                values[n+j]=bone.offset()[j]+a[j];
                values[n+6+j]=a[7+j];
            }
            values[n+3]=angles.x;
            values[n+4]=angles.y;
            values[n+5]=angles.z;
        }
        // The review root is at ground Y=24. The native dragon has no editor
        // root; its two form clips encode lift directly. Cancel the extra
        // network hover already applied by the avatar layer, only for this rig.
        values[1] += switch (style) {
            case "killer_rabbit" -> 3.41F;
            case "shulker" -> 3F;
            case "magma_cube" -> -1.46F;
            case "camel_husk", "zombie_horse" -> -.56F;
            case "spider_jockey" -> .5F;
            default -> 0F;
        };
        if (dragon && actor >= 0) values[1] += (float)(ClientHover.offset(actor)*16.);
    }

    private static boolean followsHips(String name) {
        return switch (name) {
            case "root", "hips", "left_leg", "right_leg", "left_shin", "right_shin", "left_foot", "right_foot",
                    "coat_right", "coat_left", "powder_pouch", "smoke_tin" -> true;
            default -> false;
        };
    }

    private static float walkingWeight(MotionLocomotion.Sample base, MotionLocomotion.Sample layer, float mix) {
        float from = gaitClip(base) ? 1 : 0;
        return layer == null ? from : from + ((gaitClip(layer) ? 1 : 0) - from) * mix;
    }

    private static boolean gaitClip(MotionLocomotion.Sample sample) {
        return switch (sample.clip().id()) {
            case "walk", "move", "sprint", "strafe_l", "strafe_r" -> true;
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
