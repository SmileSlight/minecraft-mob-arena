package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.BeeStingAudio;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.client.DefaultCostumes;
import dev.mobarena.fullmod.engine.EngineClock;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Server-timed Wardsting. One pinned tail release and one independently timed ground wave. */
final class BeeStingVisuals {
    static final String WARD = "shield_style:universal:bee_sting";
    private static final double TICK = 50_000_000.0;
    private static final Vec3 UP = new Vec3(0,1,0);
    private static final Map<Integer, WardPulse> PULSES = new LinkedHashMap<>();
    private static final int GOLD = 0xFFD447, IVORY = 0xFFF8DC, EMERALD = 0x4DFF73;

    private BeeStingVisuals() {}

    static boolean matches(String hero, String skill) { return hero.equals("bee") && skill.equals("sting"); }
    private static int tint(int rgb,double opacity) { return rgb & 0xffffff | (int)(255*Math.clamp(opacity,0,1)) << 24; }
    private static double unit(double value) { return Math.clamp(value,0,1); }
    private static double ease(double value) { double p = unit(value); return p*p*(3-2*p); }
    private static Vec3 sweep(Vec3 forward,Vec3 side,double angle) {
        return forward.scale(Math.cos(angle)).add(side.scale(Math.sin(angle)));
    }

    static final class Cast {
        final boolean released;
        private final int actorId;
        private final double missingWindup;
        private final Vec3 origin, floor, heading, right, tail;
        private final double wardRadius, reach, halfAngle;
        private final Vec3[] tips = new Vec3[5];
        private final List<Drop> drops = new ArrayList<>(12);

        Cast(Wire.Cue cue, JsonObject definition) {
            actorId = cue.actor(); released = cue.phase() == Wire.CUE_CAST;
            var client = Minecraft.getInstance();
            missingWindup = Math.clamp(5 - EngineClock.engineTicksToLegacy(cue.duration(), client.level), 0, 4);
            origin = new Vec3(cue.x(),cue.y(),cue.z());
            JsonObject art = ClientRoster.object(NativeSkillScenes.profile("bee","sting"),"sting");
            JsonObject area = ClientRoster.object(definition,"area");
            wardRadius = shieldRadius(definition);
            reach = Math.clamp(ClientRoster.number(area,"length",5.5),.2,32);
            halfAngle = Math.toRadians(Math.clamp(ClientRoster.number(area,"angle",75),1,179)*.5);
            floor = origin.add(0,.04-ClientRoster.number(area,"originHeight",.55),0);
            Vec3 flat = new Vec3(cue.dx(),0,cue.dz()).normalize();
            heading = flat.lengthSqr() < .5 ? new Vec3(0,0,1) : flat;
            right = new Vec3(heading.z,0,-heading.x);
            Entity actor = client.level == null ? null : client.level.getEntity(actorId);
            float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            tail = released ? socket(actor,partial) : origin;
            if (!released) return;
            // The authored sheet supplies the five-needle silhouette. The live cast owns the scale.
            double[] angles = {-.94,-.49,0,.49,.94}, lengths = {.63,.82,1,.82,.63};
            if (art.has("angles") && art.has("lengths") && art.getAsJsonArray("angles").size()==5 && art.getAsJsonArray("lengths").size()==5) {
                double artReach = Math.max(.2, art.getAsJsonArray("lengths").get(2).getAsDouble());
                double artHalf = Math.max(1, ClientRoster.number(art,"coneAngle",75) * .5);
                for (int i=0; i<5; i++) {
                    angles[i] = Math.clamp(art.getAsJsonArray("angles").get(i).getAsDouble() / artHalf,-1,1);
                    lengths[i] = Math.clamp(art.getAsJsonArray("lengths").get(i).getAsDouble() / artReach,.1,1);
                }
            }
            for (int i=0;i<tips.length;i++)
                tips[i]=origin.add(sweep(heading,right,angles[i]*halfAngle).scale(lengths[i]*reach)).add(0,.14,0);
            if (actor != null && client.player != null && client.player.distanceToSqr(origin)<64*64
                    && CombatVisibility.region(client,origin)) {
                for (int i=0;i<12;i++) {
                    double fraction = (i+.35)/12;
                    Vec3 dir = sweep(heading,right,(fraction*2-1)*halfAngle);
                    double speed=.21+.15*(.5+.5*Math.sin(i*4.11+cue.serial()*.7));
                    drops.add(new Drop(actor,tail,dir.scale(speed).add(0,.08+.13*((i*7)%11)/10.,0),.08+.012*(i%6)));
                }
            }
        }

        private Vec3 socket(Entity actor,float partial) {
            if (actor == null) return origin;
            Vec3 offset = DefaultCostumes.anatomyOffset(actor.getId(),true,true,partial);
            return offset == null ? origin : actor.getPosition(partial).add(offset);
        }

        boolean near(Vec3 eye) { return floor.distanceToSqr(eye)<96*96; }

        void draw(GpuSkillFx.Geometry g,Entity actor,double age,float partial) {
            var client=Minecraft.getInstance();
            if (!CombatVisibility.region(client,floor)) return;
            if (!released) {
                if (actor instanceof LivingEntity living && !CombatVisibility.entity(client,living)) return;
                double p=unit((age+missingWindup)/5);
                decal(g,floor,wardRadius,p,.13+.38*p,true);
                warning(g,p);
                NativeSkillScenes.stingSocket(g,"windup",socket(actor,partial),heading,age,p,.90f,partial);
                return;
            }
            double wave=unit(age/12), dissolve=1-ease((age-9)/4);
            decal(g,floor,wardRadius,wave,dissolve,false);
            double needleAlpha=1-ease((age-3.1)/5.6);
            if (needleAlpha>.005) {
                double extension=.12+.88*ease(age/1.9);
                for (Vec3 point:tips) spear(g,tail,tail.lerp(point,extension),needleAlpha);
                double arcRadius=.8+(reach-.8)*ease(age/2.4);
                arc(g,origin.add(0,.12,0),arcRadius,halfAngle,IVORY,.030,needleAlpha);
                arc(g,origin.add(0,.12,0),arcRadius-.065,halfAngle,GOLD,.015,needleAlpha*.84);
                NativeSkillScenes.stingSocket(g,"cast",tail,heading,age,unit(age/9),(float)needleAlpha,partial);
            }
            for (Drop drop:drops) drop.draw(g,age);
            // Keep the fan fixed at release. The wing wakes follow only actual, visible retreat
            // distance, including a short retreat against a wall or an early rescue dash.
            if (age < 7 && actor instanceof LivingEntity living && CombatVisibility.entity(client,living)) {
                Vec3 back = actor.getPosition(partial).subtract(floor).multiply(1,0,1);
                double distance = Math.clamp(-back.dot(heading),0,3);
                if (distance < .08 || Math.abs(back.dot(right)) > .72) return;
                double fade = 1 - ease((age-3)/4);
                for (int sign=-1; sign<=1; sign+=2) {
                    Vec3 prev = origin.add(right.scale(sign*.3));
                    for (int i=1; i<=6; i++) {
                        double t = i/6.;
                        Vec3 next = origin.add(back.scale(t)).add(right.scale(sign*(.3+.54*Math.sin(t*2.6))))
                                .add(0,.42*Math.sin(t*Math.PI)+.17*t,0);
                        g.line(prev,next,.018+.03*t,tint(GOLD,fade*t*.82));
                        if (i%2==0) blob(g,next,.033,.043,tint(IVORY,fade*.94),2);
                        prev=next;
                    }
                }
            }
        }

        private void warning(GpuSkillFx.Geometry g,double p) {
            Vec3 center=floor.add(0,.006,0), last=center.add(sweep(heading,right,-halfAngle).scale(reach));
            for(int i=1;i<=24;i++) {
                Vec3 ray=sweep(heading,right,-halfAngle+2*halfAngle*i/24);
                Vec3 next=center.add(ray.scale(reach));
                Vec3 a=center.lerp(last,p), b=center.lerp(next,p);
                g.surface(center,a,b,b,tint(GOLD,.045+.055*p),2);
                g.line(last,next,.012,tint(IVORY,.28+.47*p));
                if(i==1) g.line(center,last,.012,tint(GOLD,.66));
                if(i==24) g.line(center,next,.012,tint(GOLD,.66));
                last=next;
            }
        }
        private void arc(GpuSkillFx.Geometry g,Vec3 center,double radius,double angle,int color,double width,double opacity) {
            for(int i=0;i<28;i++) {
                Vec3 a=sweep(heading,right,-angle+2*angle*i/28), b=sweep(heading,right,-angle+2*angle*(i+1)/28);
                g.surface(center.add(a.scale(radius-width)),center.add(a.scale(radius+width)),
                          center.add(b.scale(radius+width)),center.add(b.scale(radius-width)),tint(color,opacity),2);
            }
        }
    }

    private static void decal(GpuSkillFx.Geometry g,Vec3 at,double radius,double progress,double opacity,boolean warning) {
        if (opacity<.005 || g.quads.size()>=g.limit) return;
        float v=warning?34:32;
        int encoded=tint(((int)(unit(progress)*255))<<16,opacity);
        g.quads.add(new GpuSkillFx.Quad(g.vertex(at.add(-radius,0,-radius),0,v,encoded),g.vertex(at.add(radius,0,-radius),1,v,encoded),
                g.vertex(at.add(radius,0,radius),1,v+1,encoded),g.vertex(at.add(-radius,0,radius),0,v+1,encoded)));
    }

    private static final double[] LENGTH = {0,.29,.55,.74,1}, WIDTH = {.006,.054,.077,.052,.0005};
    private static final int[] LIGHT = {GOLD,GOLD,IVORY,EMERALD,0x9AFFAA};
    private static void spear(GpuSkillFx.Geometry g,Vec3 root,Vec3 tip,double alpha) {
        Vec3 forward=tip.subtract(root).normalize(), side=forward.cross(UP).normalize(), up=side.cross(forward).normalize();
        Vec3[] axes={side,up,side.scale(-1),up.scale(-1)};
        for(int i=1;i<LENGTH.length;i++) {
            Vec3 a=root.lerp(tip,LENGTH[i-1]), b=root.lerp(tip,LENGTH[i]);
            for (int f=0; f<4 && g.quads.size()<g.limit; f++) {
                Vec3 x=axes[f], y=axes[(f+1)%4];
                double w0=WIDTH[i-1], w1=WIDTH[i];
                g.surface(a.add(x.scale(w0*.15)),a.add(y.scale(w0*.15)),b.add(y.scale(w1*.15)),b.add(x.scale(w1*.15)),
                        tint(0x141218,alpha*.84),0);
                if (g.quads.size()>=g.limit) return;
                int c0=tint(LIGHT[i-1],alpha*(.38+.11*(f%3))),c1=tint(LIGHT[i],alpha*(.50+.11*(f%3)));
                float v0=18+(float)LENGTH[i-1],v1=18+(float)LENGTH[i];
                g.quads.add(new GpuSkillFx.Quad(g.vertex(a.add(x.scale(w0)),0,v0,c0),g.vertex(a.add(y.scale(w0)),1,v0,c0),
                    g.vertex(b.add(y.scale(w1)),1,v1,c1),g.vertex(b.add(x.scale(w1)),0,v1,c1)));
            }
        }
        // Fine edge filaments frame the open air between the five main needles.
        for(int sign : new int[]{-1,1}) {
            Vec3 from=root.lerp(tip,.18).add(side.scale(sign*.064));
            Vec3 mid=root.lerp(tip,.61).add(side.scale(sign*.086));
            g.line(from,mid,.009,tint(IVORY,alpha*.87));
            g.line(mid,tip,.012,tint(EMERALD,alpha*.96));
        }
    }

    private record Drop(Vec3 start,Vec3 speed,Vec3 landed,double hit,double size) {
        Drop(Entity actor,Vec3 start,Vec3 speed,double size) { this(start,speed,landing(actor,start,speed),size); }
        private Drop(Vec3 start,Vec3 speed,Landing contact,double size) { this(start,speed,contact.point,contact.age,size); }
        private record Landing(Vec3 point,double age) {}
        private static Vec3 position(Vec3 start,Vec3 velocity,double t) {
            return start.add(velocity.scale(t)).add(0,-.025*t*t,0);
        }
        private static Landing landing(Entity actor,Vec3 start,Vec3 velocity) {
            Vec3 last=start;
            for(int i=1;i<=6;i++) {
                Vec3 end=position(start,velocity,i*2.);
                if (!actor.level().hasChunkAt(BlockPos.containing(end))) break;
                var hit=actor.level().clip(new ClipContext(last,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,actor));
                if(hit.getType()!=HitResult.Type.MISS) {
                    double age=(i-1)*2+2*last.distanceTo(hit.getLocation())/Math.max(.001,last.distanceTo(end));
                    return new Landing(hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getUnitVec3i()).scale(.012)),age);
                }
                last=end;
            }
            return new Landing(null,Double.POSITIVE_INFINITY);
        }
        void draw(GpuSkillFx.Geometry g,double age) {
            if (age >= hit) {
                double fade=1-unit((age-hit)/4);
                if (fade>.005) blob(g,landed,size*.66,.012,tint(0x47D75F,fade*.72),2);
            } else {
                Vec3 p=position(start,speed,age);
                blob(g,p,size*.5,size*.5,tint(EMERALD,1-ease((age-10)/3)),2);
            }
        }
    }

    private static void blob(GpuSkillFx.Geometry g,Vec3 p,double w,double h,int color,int material) {
        Vec3[] top=new Vec3[4],base=new Vec3[4];
        for(int i=0;i<4;i++) {
            double x=(i==0||i==3)?-w:w, z=i<2?-w:w;
            base[i]=p.add(x,-h,z); top[i]=p.add(x,h,z);
        }
        g.surface(top[0],top[1],top[2],top[3],color,material);
        g.surface(base[3],base[2],base[1],base[0],color,material);
        for(int i=0;i<4;i++) g.surface(top[i],base[i],base[(i+1)%4],top[(i+1)%4],color,material);
    }

    private static double shieldRadius(JsonObject definition) {
        if (definition.has("effects")) for (var raw : definition.getAsJsonArray("effects")) {
            var effect = raw.getAsJsonObject();
            if ("shield".equals(ClientRoster.string(effect,"type","")))
                return Math.clamp(ClientRoster.number(effect,"allyRadius",6),.1,32);
        }
        return 6;
    }

    /** Gold pollen separates from the pale-green barb along the server-tracked basic projectile. */
    static void flight(GpuSkillFx.Geometry g, Vec3 at, Vec3 direction, double age) {
        Vec3 motion = direction.normalize();
        Vec3 side = motion.cross(UP).normalize();
        double span = Math.clamp(age * 2.5, .16, 1.08);
        g.line(at.subtract(motion.scale(span)),at,.028,tint(GOLD,.74));
        for (int sign=-1; sign<=1; sign+=2) {
            Vec3 root=at.add(side.scale(.06*sign));
            Vec3 tip=at.subtract(motion.scale(span*.8)).add(side.scale(.13*sign)).add(0,.04*sign,0);
            g.line(root,tip,.012,tint(sign>0?IVORY:EMERALD,.84));
            blob(g,tip,.024,.024,tint(GOLD,.92),2);
        }
    }

    private static final class WardPulse {
        final long arrival; boolean chimed;
        WardPulse(long arrival) { this.arrival=arrival; }
    }
    static void ward(Wire.Fx fx) {
        var mc=Minecraft.getInstance();
        Entity recipient=mc.level==null?null:mc.level.getEntity(fx.owner());
        if (!(recipient instanceof LivingEntity living) || !CombatVisibility.feedback(mc,living)) return;
        Vec3 at=new Vec3(fx.x(),fx.y(),fx.z());
        double distance=recipient.position().subtract(at).horizontalDistance();
        if(PULSES.size()>=128 && !PULSES.containsKey(fx.owner())) PULSES.remove(PULSES.keySet().iterator().next());
        double radius = shieldRadius(ClientRoster.skill("bee","sting"));
        PULSES.put(fx.owner(),new WardPulse(GpuSkillFx.visualTimeNanos()+(long)(unit(distance/radius)*3*TICK)));
    }
    static void endWard(int actor){ PULSES.remove(actor); }
    static void clear(){ PULSES.clear(); }
    static void tick(long now) {
        var mc=Minecraft.getInstance();
        PULSES.entrySet().removeIf(entry -> {
            WardPulse pulse=entry.getValue();
            if(!pulse.chimed && now>=pulse.arrival) {
                pulse.chimed=true;
                Entity recipient=mc.level==null?null:mc.level.getEntity(entry.getKey());
                if(recipient instanceof LivingEntity living && CombatVisibility.feedback(mc,living)) BeeStingAudio.ward(entry.getKey());
            }
            return now-pulse.arrival>10*TICK;
        });
    }
    static void shield(GpuSkillFx.Geometry g,LivingEntity target, Vec3 foot,long now,double leaseAlpha) {
        WardPulse pulse=PULSES.get(target.getId());
        double t=pulse==null?12:(now-pulse.arrival)/TICK;
        if(t<0) return;
        double burst=(1-ease(t/6))*ease((t+.25)/1.5);
        int edge=tint(t<6 ? IVORY : 0xECEFE8,(.21+.62*burst)*leaseAlpha);
        double spread=Math.clamp(target.getBbWidth()*.62,.4,1.0), h=target.getBbHeight();
        for(int i=0;i<4;i++) {
            double a=i*Math.PI*.5+.49;
            Vec3 radial=new Vec3(Math.cos(a),0,Math.sin(a)), tangent=radial.cross(UP);
            Vec3 center=foot.add(radial.scale(spread+.09*burst)).add(0,h*(i%2==0?.52:.41),0);
            double size=.14+.14*burst;
            Vec3[] rim=new Vec3[6];
            for(int j=0;j<6;j++) {
                double angle=j*Math.PI/3+Math.PI/6;
                rim[j]=center.add(tangent.scale(size*Math.cos(angle))).add(0,size*Math.sin(angle),0);
            }
            for(int j=0;j<6;j++) {
                Vec3 next=rim[(j+1)%6];
                g.surface(center,rim[j],next,next,tint(IVORY,(.065+.27*burst)*leaseAlpha),1);
                g.line(rim[j],next,.010+.005*burst,edge);
            }
        }
        if(t>=8) return;
        double fade=1-ease(t/8);
        for(int i=0;i<7;i++) {
            double a=i*2.39996;
            Vec3 p=foot.add(Math.cos(a)*(spread+.02*t),h*.38+t*.077+i%3*.075,Math.sin(a)*(spread+.02*t));
            blob(g,p,.014,.014,tint(0xFFDE77,fade),2);
        }
        for(int i=0;i<3;i++){
            double a=.8+i*2.0944;
            Vec3 side=new Vec3(-Math.sin(a),0,Math.cos(a)).scale(.059);
            Vec3 p=foot.add(Math.cos(a)*(spread+.055),h*.53+.048*t,Math.sin(a)*(spread+.055));
            g.line(p.subtract(side),p.add(side),.012,tint(0xA9FFB4,fade));
            g.line(p.add(0,-.058,0),p.add(0,.058,0),.012,tint(0xA9FFB4,fade));
        }
    }
}
