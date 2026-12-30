package dev.mobarena.fullmod.vfx.presets;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.CueIds;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.vfx.core.*;
import dev.mobarena.fullmod.vfx.render.VfxRenderer.LayerSnapshot;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import static dev.mobarena.fullmod.vfx.presets.RosterLibrary.*;

/** Client presentation only. One-shot cues own contacts; the replicated field or signature
 * owns all positions, dimensions and the lifetime of an effect that remains in the world. */
public final class RosterVfx {
    public record Route(String hero,String skill,String mode,float size) {}
    private record Variant(Look look,String shape,float radius,float length,float angle,float hole,
                           boolean persistent,boolean moving) {}
    private record Impact(int actor,int serial,int skill,long tick,Vec3 at) {}
    private static final LinkedHashMap<Variant,List<VfxLayer>> CACHE=new LinkedHashMap<>(256,.75f,true);
    private static final LinkedHashSet<Impact> SEEN=new LinkedHashSet<>();
    private static volatile RosterLibrary current;
    private RosterVfx() {}
    private static RosterLibrary lib() {
        var data=current;
        if (data==null) current=data=RosterLibrary.load();
        return data;
    }
    static Timing timing() { return lib().time; }
    private static String canonical(String hero) {
        return "ender_dragon_grounded".equals(hero) ? "ender_dragon" : hero;
    }
    public static boolean enabled(String hero) {
        return hero!=null && !hero.isEmpty() && !"wither_skeleton".equals(hero) && lib().heroes.containsKey(canonical(hero));
    }
    public static Route route(String kind) {
        if (kind == null) return null;
        Route custom = HeroRecipeVfx.route(kind);
        if (custom != null) return custom;
        return lib().routes.get(kind.startsWith("visual:") ? kind.substring(7):kind);
    }
    static Look look(String hero,String skill) {
        var table=lib().heroes.get(canonical(hero));
        return table==null ? null:table.get(skill==null || skill.isEmpty() ? "basic":skill);
    }
    public static int body(String hero) {
        if (HeroRecipeVfx.owns(hero)) {
            int c = HeroRecipeVfx.bodyColor(hero);
            if (c != 0) return c;
        }
        Look l=look(hero,"basic");
        return l==null ? 0:l.palette().body();
    }
    public static void invalidate() { current=null; HeroRecipeVfx.invalidate(); clear(); }
    public static void warmup() { lib(); HeroRecipeVfx.owns("skeleton"); }
    public static void clear() { CACHE.clear(); SEEN.clear(); HeroRecipeVfx.clear(); RosterSignatures.clear(); }
    public static void endActor(int actor) {
        SEEN.removeIf(i->i.actor()==actor);
        HeroRecipeVfx.endActor(actor);
        RosterSignatures.endActor(actor);
    }
    public static void frame() { RosterSignatures.frame(); }

    private static void spawn(String id,int owner,Vec3 at,Vec3 direction,List<VfxLayer> parts) {
        VfxManager.getInstance().spawn(new VfxInstance(id,at,VfxInstance.yawFromDirection(direction),0,parts).withOwner(owner));
    }
    private static void submit(List<VfxLayer> layers,Vec3 at,float yaw,float pitch,float age,float phase) {
        for (var layer:layers) VfxManager.getInstance().submitFrame(new LayerSnapshot(layer,at,yaw,pitch,age,phase));
    }
    // This maps the server clock to the rise, hold and release sections. The painter then
    // applies Expo / Cubic curves. Duration changes during refresh never restart the rise.
    static float phase(double age,double remaining,boolean persistent) {
        if (remaining<=0) return 1;
        if (!persistent) return (float)Math.clamp(age/Math.max(.001,age+remaining),0,1);
        return remaining<timing().collapse() ? 1-.4f*(float)(remaining/timing().collapse())
                : (float)Math.clamp(age/.12,0,1)*.5f;
    }
    private static List<VfxLayer> layers(Variant v) {
        List<VfxLayer> cached=CACHE.get(v);
        if (cached!=null) return cached;
        var parts=switch (v.shape()) {
            case "@aura" -> RosterPainter.aura(v.look(),v.radius(),1);
            case "@bolt" -> RosterPainter.bolt(v.look(),v.radius(),v.length());
            case "@sky" -> RosterPainter.lightning(v.look());
            case "@rod" -> List.of(RosterPainter.rod(v.look()));
            default -> RosterPainter.surface(v.look(),v.shape(),v.radius(),v.length(),v.angle(),v.hole(),v.persistent(),v.moving());
        };
        if (CACHE.size()>=384) CACHE.pollFirstEntry();
        CACHE.put(v,parts);
        return parts;
    }
    public static void field(String hero,String skill,int actor,CombatFootprint part,double age,double remaining,
                             boolean persistent,boolean moving) {
        if (HeroRecipeVfx.owns(hero)) {
            if (part != null && remaining > 0 && part.radius() > 0 && part.length() > 0)
                HeroRecipeVfx.field(hero, skill, actor, part, age, remaining, persistent, moving);
            return;
        }
        var l=look(hero,skill);
        if (l==null || part==null || remaining<=0 || !(part.radius()>0 && part.length()>0)) return;
        // $radius and $length are resolved from this particular field sample. Never use
        // uncharged catalogue dimensions or avatar bounds here.
        var key=new Variant(l,part.shape(),part.radius(),part.length(),part.angle(),part.innerRatio(),persistent,moving);
        submit(layers(key),part.origin(),VfxInstance.yawFromDirection(part.direction()),
                "line".equals(part.shape())?VfxInstance.pitchFromDirection(part.direction()):0,(float)age,phase(age,remaining,persistent));
    }
    public static void swing(String hero,int actor,Vec3 at,Vec3 dir,float radius) {
        if (HeroRecipeVfx.owns(hero)) {
            HeroRecipeVfx.swing(hero, actor, at, dir, radius);
            return;
        }
        var l=look(hero,"basic");
        if (l!=null && radius>0) spawn(hero+"/swing",actor,at,dir,RosterPainter.attack(l,radius));
    }
    public static void eyeBeam(int actor,Vec3 eye,Vec3 tip,float age) {
        Vec3 segment=tip.subtract(eye);
        if (segment.lengthSqr()<1e-6) return;
        if (HeroRecipeVfx.owns("guardian")) {
            HeroRecipeVfx.eyeBeam("guardian", actor, eye, tip, age);
            return;
        }
        field("guardian","basic",actor,new CombatFootprint("line",eye,segment.normalize(),.42f,
                (float)segment.length(),0,0),age,1,true,true);
    }
    public static void missile(String hero,int actor,Vec3 at,Vec3 dir,float flown,float age) {
        if (HeroRecipeVfx.owns(hero)) {
            HeroRecipeVfx.missile(hero, actor, at, dir, flown, age);
            return;
        }
        var l=look(hero,"basic");
        if (l!=null) bolt(hero,"basic",actor,at,dir,Math.max(.75f, flown),age,Math.clamp(l.height()*.50f, .56f, .80f));
    }
    public static void bolt(String hero,String skill,int actor,Vec3 at,Vec3 dir,float flown,float age,float radius) {
        if (HeroRecipeVfx.owns(hero)) {
            HeroRecipeVfx.bolt(hero, skill, actor, at, dir, flown, age, radius);
            return;
        }
        var l=look(hero,skill);
        if (l==null || radius<=0) return;
        float tail=Math.min(Math.max(.65f,flown),Math.max(1.8f, l.height()*1.85f));
        var key=new Variant(l,"@bolt",radius,tail,0,0,false,true);
        Vec3 back=dir.scale(-1);
        submit(layers(key),at,VfxInstance.yawFromDirection(back),VfxInstance.pitchFromDirection(back),age,.42f);
    }
    public static void aura(String hero,String skill,int actor,Vec3 at,float size,double age,double remaining,boolean persistent) {
        if (HeroRecipeVfx.owns(hero)) {
            HeroRecipeVfx.aura(hero, skill, actor, at, size, age, remaining, persistent);
            return;
        }
        var l=look(hero,skill);
        if (l!=null && size>0) submit(layers(new Variant(l,"@aura",size,0,0,0,false,false)),at,0,0,
                (float)age,phase(age,remaining,persistent));
    }
    static void lightning(Vec3 at,double age,double remaining) {
        var storm=look("charged_creeper","sky_splitter");
        if (storm==null) return;
        submit(layers(new Variant(storm,"@sky",0,0,0,0,false,false)),at.add(0,3,0),0,0,
                (float)age,phase(age,remaining,false));
    }
    public static void rod(Vec3 at,float seconds) {
        Look l=look("blaze","cage");
        if (l!=null) submit(layers(new Variant(l,"@rod",0,0,0,0,false,false)),at,0,0,seconds,.43f);
    }
    public static void terrain(dev.mobarena.fullmod.client.ClientTerrain.Sample sample) {
        // The moving front is already painted by its advancing combat region. Never create
        // a second disc or a footprint for each old web cell left behind it.
        if (sample.web()) return;
        Look l=look(sample.hero(),sample.skill());
        if (l==null || sample.cells().isEmpty()) return;
        double age=sample.age()/20, left=sample.remaining()/20;
        var tiles=layers(new Variant(l,"box",.5f,.5f,0,0,true,false));
        // Use only the highest server-confirmed cell in each column. The physical blocks
        // already supply the side faces, while two clipped atlas masks cap the top.
        Map<Long,Vec3> columns=new LinkedHashMap<>();
        for (var pos:sample.cells()) {
            long column=net.minecraft.core.BlockPos.asLong((int)Math.floor(pos.x),0,(int)Math.floor(pos.z));
            columns.merge(column,pos,(a,b)->a.y>b.y?a:b);
        }
        var cap=tiles.subList(1,3);
        for (var pos:columns.values()) if (CombatVisibility.region(Minecraft.getInstance(),pos))
            submit(cap,pos.add(0,.46,0),0,0,(float)age,phase(age,left,true));
    }
    public static void object(String hero,String skill,int actor,Vec3 at,Vec3 direction,float radius,double age,double remaining) {
        if (radius>0) field(hero,skill,actor,new CombatFootprint("round",at,direction,radius,radius,360,0),age,remaining,true,false);
        else aura(hero,skill,actor,at,.8f,age,remaining,true);
    }
    public static boolean signature(String kind,int actor,Vec3 at,Vec3 data,double age,double remaining,
                                    boolean beam,boolean travels,boolean persistent) {
        return RosterSignatures.signature(kind,actor,at,data,age,remaining,beam,travels,persistent);
    }
    public static void signatureEnd(String kind,int actor,Vec3 at) {
        RosterSignatures.signatureEnd(kind,actor,at);
    }
    public static void passive(Wire.Cue cue) {
        var snapshot=ArenaCatalog.clientSnapshot();
        String hero=CueIds.hero(snapshot,cue.hero());
        String skill=CueIds.skill(snapshot,hero,cue.skill());
        var at=new Vec3(cue.x(),cue.y(),cue.z());
        if (HeroRecipeVfx.owns(hero)) {
            // Restrained body/weapon passive proc glint — never a giant 3m ground halo ring under feet!
            if (CombatVisibility.region(Minecraft.getInstance(), at))
                HeroRecipeVfx.aura(hero, skill, cue.actor(), at.add(0, .78, 0), 0.56f, 0, timing().burst() * 0.72f, false);
            return;
        }
        var look=look(hero,skill);
        if (look!=null && CombatVisibility.region(Minecraft.getInstance(),at))
            spawn(hero+"/passive",cue.actor(),at.add(0,.61,0),new Vec3(cue.dx(),0,cue.dz()),
                    RosterPainter.aura(look,1.48f,timing().burst()));
    }
    static boolean dedicatedGuard(String hero,String skill) {
        return ("skeleton".equals(hero) && "shove".equals(skill)) || ("wither".equals(hero) && "ward".equals(skill));
    }
    static void onCue(Wire.Cue cue,String hero,String skill,JsonObject definition) {
        if (HeroRecipeVfx.owns(hero)) {
            if (cue.phase()==Wire.CUE_IMPACT) {
                Vec3 at=new Vec3(cue.x(),cue.y(),cue.z());
                if (!SEEN.add(new Impact(cue.actor(),cue.serial(),cue.skill(),cue.serverTick(),at))) return;
                if (SEEN.size()>512) SEEN.removeFirst();
            }
            HeroRecipeVfx.onCue(cue, hero, skill, definition);
            return;
        }
        Look l=look(hero,skill);
        if (l==null) return;
        Vec3 at=new Vec3(cue.x(),cue.y(),cue.z()),dir=new Vec3(cue.dx(),cue.dy(),cue.dz());
        Minecraft client=Minecraft.getInstance();
        if (cue.phase()==Wire.CUE_IMPACT) {
            if (!CombatVisibility.region(client,at) || !SEEN.add(new Impact(cue.actor(),cue.serial(),cue.skill(),cue.serverTick(),at))) return;
            if (SEEN.size()>512) SEEN.removeFirst();
            spawn(hero+"/contact",cue.actor(),at,dir,RosterPainter.hit(l,(cue.flags()&Wire.CUE_CRITICAL)!=0));
            return;
        }
        if (cue.skill()<0 || client.level==null) return;
        // Their shield packets own both the fitted mesh and its lifetime, even on early break.
        if (dedicatedGuard(hero,skill)) return;
        if ((cue.flags()&Wire.CUE_TERMINAL)!=0 && cue.phase()==Wire.CUE_CAST) {
            if (hero.equals("pillager") && skill.equals("curtain_salvo") && CombatVisibility.region(client,at)) {
                boolean finale=(cue.flags()&Wire.CUE_CRITICAL)!=0;
                float radius=(float)ClientRoster.number(ClientRoster.object(definition,"salvo"),finale?"finaleRadius":"radius",finale?2.25:1.5);
                var layers=RosterPainter.surface(l,"round",radius,radius,360,0,false,false);
                spawn(hero+"/salvo",cue.actor(),at,dir,layers);
            }
            return;
        }
        // Charge glints live on the weapon, never the predicted target. A cast without
        // a field still has an individual gesture, but cannot manufacture a hit ring.
        boolean windup=cue.phase()==Wire.CUE_WINDUP;
        if (!windup && cue.phase()!=Wire.CUE_CAST) return;
        if (!(client.level.getEntity(cue.actor()) instanceof LivingEntity entity) || !CombatVisibility.entity(client,entity)) return;
        var socket=HeroVfxBridge.resolveLocator(cue.actor(),hero,skill,entity.getBoundingBox().getCenter());
        float duration=windup ? (float)Math.clamp(EngineClock.ticksToSeconds(cue.duration(),client.level),.06,1.6)
                : l.style()==Style.GUARD ? timing().burst():.23f;
        float yaw=VfxInstance.yawFromDirection(dir);
        VfxInstance accent=new VfxInstance(hero+(windup?"/prime/":"/cast/")+cue.serial(),socket,yaw,0,
                RosterPainter.aura(l,windup?.79f:1.08f,duration)).withOwner(cue.actor());
        accent.withDynamicAnchor(()-> {
            if (!entity.isAlive() || !CombatVisibility.entity(client,entity)) { accent.cancel(); return null; }
            return new VfxInstance.AnchorPose(HeroVfxBridge.resolveLocator(cue.actor(),hero,skill,
                    entity.getBoundingBox().getCenter()),yaw,0);
        });
        VfxManager.getInstance().spawn(accent);
    }
}
