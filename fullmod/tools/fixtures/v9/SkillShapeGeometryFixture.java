import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.data.TargetCastRules;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/** Public-API checks; source prepared only. Root may compile/run after the coordinated build. */
public final class SkillShapeGeometryFixture {
    private static int checks;
    private static JsonObject json(String value) { return JsonParser.parseString(value).getAsJsonObject(); }
    private static void check(boolean value, String name) { checks++; if (!value) throw new AssertionError(name); }
    private static void close(double actual, double expected, String name) { check(Math.abs(actual-expected)<1e-7,name+": "+actual); }
    private static boolean inside(JsonObject area,double x,double z,double hitRadius) {
        return PlanarGeometry.inside(area,Vec3.ZERO,Vec3.ZERO,new Vec3(0,0,1),new Vec3(x,0,z),hitRadius);
    }

    private static void creeperCrosses() {
        JsonObject axial = json("{\"shape\":\"cross\",\"anchor\":\"follow\",\"radius\":0.9,\"length\":5}");
        JsonObject diagonal = axial.deepCopy();
        diagonal.addProperty("diagonalCross", true);
        double k = Math.sqrt(.5);
        for (int sign : List.of(-1, 1)) {
            for (Vec3 axis : List.of(new Vec3(0, 0, sign), new Vec3(sign, 0, 0))) {
                Vec3 endpoint = axis.scale(5);
                check(inside(axial, endpoint.x, endpoint.z, 0), "ordinary + reaches axial endpoint");
                check(!inside(diagonal, endpoint.x, endpoint.z, 0), "charged X misses axial endpoint");
            }
            for (int zSign : List.of(-1, 1)) {
                Vec3 arm = new Vec3(sign * k, 0, zSign * k);
                Vec3 side = new Vec3(arm.z, 0, -arm.x), tip = arm.scale(5);
                check(inside(diagonal, tip.x, tip.z, 0), "charged X reaches diagonal endpoint");
                check(!inside(axial, tip.x, tip.z, 0), "ordinary + misses diagonal endpoint");
                Vec3 edge = tip.add(side.scale(.9)), outside = tip.add(side.scale(.91));
                check(inside(diagonal, edge.x, edge.z, 0), "charged diagonal full width");
                check(!inside(diagonal, outside.x, outside.z, 0), "charged diagonal width is bounded");
            }
        }
        check(inside(axial, 0, 0, 0) && inside(diagonal, 0, 0, 0), "both centers hit");
        Vec3 follow = new Vec3(k, 0, k), axialTip = new Vec3(5, 0, 0);
        check(PlanarGeometry.inside(diagonal,Vec3.ZERO,Vec3.ZERO,follow,axialTip,0), "X turns with caster");
        check(!PlanarGeometry.inside(axial,Vec3.ZERO,Vec3.ZERO,follow,axialTip,0), "+ turns with caster");
        Vec3 desired = new Vec3(3, -.8, 4);
        Vec3 facing = SkillShapeGeometry.facingForArm(diagonal,desired);
        close(SkillShapeGeometry.footprintHeading(diagonal,facing).distanceTo(desired),0,"quick aim undoes X turn");
        close(facing.y,desired.y,"quick aim preserves elevation");
        check(PlanarGeometry.inside(diagonal,Vec3.ZERO,Vec3.ZERO,facing,desired,0),"quick aim reaches chosen unit");
    }

    public static void main(String[] args) {
        creeperCrosses();
        // A ray through the chest of a tall mob crosses the ground behind its selection circle.
        Vec3 camera = new Vec3(-4, 7.6, 0), cursorFloor = new Vec3(1.0666667, 0, 0);
        double bodyTime = PlanarGeometry.cursorBodyTime(camera,cursorFloor,0,0,0,1.95);
        close(camera.lerp(cursorFloor,bodyTime).x,0,"oblique cursor hits chest");
        double footTime = PlanarGeometry.cursorBodyTime(camera,cursorFloor,0,0,0,0);
        check(camera.lerp(cursorFloor,footTime).x > .45,"same ray misses native mob foot circle");
        check(!Double.isFinite(PlanarGeometry.cursorBodyTime(camera,camera.lerp(cursorFloor,.6),0,0,0,1.95)),
                "wall before body limits selection ray");
        close(PlanarGeometry.cursorBodyTime(new Vec3(0,5,0),Vec3.ZERO,0,0,0,2),.6,"vertical ray uses nearest body cap");
        check(!Double.isFinite(PlanarGeometry.cursorBodyTime(new Vec3(-3,3,0),new Vec3(3,3,0),0,0,0,2)),
                "horizontal ray above a body misses it");
        JsonObject ellipse=json("{\"shape\":\"ellipse\",\"anchor\":\"lock\",\"length\":12,\"width\":1.5}");
        check(inside(ellipse,0,6,0),"ellipse major closed boundary");
        check(!inside(ellipse,0,6.001,100),"ellipse uses feet, never huge collider");
        check(inside(ellipse,.75,0,0),"ellipse minor closed boundary");
        check(!inside(ellipse,.751,0,0),"ellipse outside minor");
        check(!inside(ellipse,.7,5,0),"ellipse excludes bounding-box corner");
        check(PlanarGeometry.inside(ellipse,Vec3.ZERO,Vec3.ZERO,new Vec3(1,0,0),new Vec3(6,0,0),0),"ellipse orientation");
        check(TargetCastRules.pointTarget(json("{\"area\":{\"shape\":\"ellipse\",\"anchor\":\"lock\"}}")),"ellipse preserves selected-entity intent");
        check(!TargetCastRules.pointTarget(json("{\"area\":{\"anchor\":\"fixed\",\"ricochet\":{}}}")),"self-origin ricochet is aimed");
        check(TargetCastRules.pointTarget(json("{\"effects\":[],\"requireInitialTarget\":true,\"v9\":{\"targetRetreat\":{\"distance\":3.2}}}")),"retreat preserves exact selected unit despite no hostile effect");
        JsonObject fan=json("{\"shape\":\"line_fan\",\"length\":3,\"width\":1.8,\"endLength\":4,\"endAngle\":110}");
        check(inside(fan,.9,1,0),"line closed side");
        check(inside(fan,2,5,0),"fan wing outside straight strip");
        check(inside(fan,0,7,0),"fan far closed boundary");
        check(!inside(fan,0,7.001,0),"fan outside far edge");
        check(!inside(fan,1.1,2.9,0),"no invented disc around line/fan join");
        check(inside(fan,1.1,1,.2),"line collider tangency retained");
        JsonObject panda=json("{\"charge\":{\"minMultiplier\":1,\"maxMultiplier\":1.8,\"scaleRadius\":false},\"area\":{\"shape\":\"line\",\"length\":3.5,\"width\":3,\"radius\":1.5,\"chargeGeometry\":{\"minLength\":3.5,\"maxLength\":8,\"minWidth\":3,\"maxWidth\":1.2,\"minTravelTicks\":12,\"maxTravelTicks\":7}}}");
        var low=SkillShapeGeometry.resolveArea(panda,1);
        var middle=SkillShapeGeometry.resolveArea(panda,1.4);
        var high=SkillShapeGeometry.resolveArea(panda,1.8);
        close(low.get("length").getAsDouble(),3.5,"panda short length");
        close(high.get("length").getAsDouble(),8,"panda full length");
        close(high.get("radius").getAsDouble(),.6,"panda narrower collision");
        close(middle.get("length").getAsDouble(),5.75,"panda linear midpoint");
        close(middle.get("width").getAsDouble(),2.1,"panda midpoint width");
        check(SkillShapeGeometry.travelTicks(panda,1.4,99)==10,"same rounded travel midpoint");
        close(panda.getAsJsonObject("area").get("length").getAsDouble(),3.5,"catalog remains detached");
        JsonObject horse=json("{\"charge\":{\"minMultiplier\":1,\"maxMultiplier\":2,\"scaleRadius\":false},\"area\":{\"shape\":\"line_fan\",\"length\":3,\"width\":1.8,\"endLength\":4,\"chargeGeometry\":{\"minLength\":3,\"maxLength\":15,\"minWidth\":1.8,\"maxWidth\":1.8,\"minTravelTicks\":4,\"maxTravelTicks\":18}}}");
        close(SkillShapeGeometry.resolveArea(horse,1.5).get("length").getAsDouble(),9,"horse held midpoint");
        close(SkillShapeGeometry.resolveArea(horse,2).get("endLength").getAsDouble(),4,"horse fan not multiplied");
        check(SkillShapeGeometry.travelTicks(horse,2,99)==18,"horse travel cap");
        close(SkillShapeGeometry.resolveArea(json("{\"area\":{\"radius\":2}}"),2).get("radius").getAsDouble(),4,"legacy accepted area scaling");
        var miss=(SkillShapeGeometry.Clipper)(from,to)->SkillShapeGeometry.Clip.miss(to);
        var straight=SkillShapeGeometry.ricochet(Vec3.ZERO,new Vec3(0,0,1),14,3,.7,List.of(),miss);
        check(straight.segments().size()==1,"empty scene one aimed segment");
        close(straight.length(),14,"one shared optical budget");
        var a=new SkillShapeGeometry.Candidate(20,new Vec3(0,0,4),.2);
        var b=new SkillShapeGeometry.Candidate(2,new Vec3(3,0,4),.2);
        var c=new SkillShapeGeometry.Candidate(3,new Vec3(0,0,9),.2);
        var path=SkillShapeGeometry.ricochet(Vec3.ZERO,new Vec3(0,0,1),14,3,0,List.of(a,b,c),miss);
        check(path.segments().getFirst().target()==20,"first segment follows aim");
        check(path.segments().get(1).target()==2,"contact chooses nearest unvisited enemy");
        check(path.equals(SkillShapeGeometry.ricochet(Vec3.ZERO,new Vec3(0,0,1),14,3,0,List.of(c,a,b),miss)),"input order cannot change chain");
        check(path.segments().size()<=4 && path.length()<=14.000001,"redirect and shared length bounded");
        check(path.segments().stream().filter(s->s.target()>0).map(SkillShapeGeometry.Segment::target).distinct().count()==
                path.segments().stream().filter(s->s.target()>0).count(),"chain never reselects same unit");
        SkillShapeGeometry.Clipper wall=(from,to)-> {
            if(from.z<5 && to.z>=5) {
                double time=(5-from.z)/(to.z-from.z);
                return new SkillShapeGeometry.Clip(from.lerp(to,time),new Vec3(0,0,-1),true);
            }
            return SkillShapeGeometry.Clip.miss(to);
        };
        var reflected=SkillShapeGeometry.ricochet(Vec3.ZERO,new Vec3(0,0,1),14,3,0,List.of(),wall);
        check(reflected.segments().size()==2,"native wall creates one reflection");
        close(reflected.segments().getFirst().to().z,5,"first segment ends at real wall");
        check(reflected.segments().get(1).to().z<0 && reflected.length()<=14,"reflected distance consumes same budget");
        var blocked=SkillShapeGeometry.ricochet(Vec3.ZERO,new Vec3(0,0,1),14,3,0,
                List.of(new SkillShapeGeometry.Candidate(99,new Vec3(0,0,8),.3)),wall);
        check(blocked.segments().stream().noneMatch(s->s.target()==99),"cannot choose target through native wall");
        check(SkillShapeGeometry.ricochet(Vec3.ZERO,Vec3.ZERO,14,3,0,List.of(),miss).segments().isEmpty(),"zero direction bounded");
        JsonObject web=json("{\"delay\":2,\"advance\":{\"distance\":10,\"ticks\":80}}");
        Vec3 origin=new Vec3(-7.5,42,12.25), aim=new Vec3(-3,5,4);
        check(SkillShapeGeometry.advanceCenter(web,origin,aim,0).equals(origin),"web remains at origin before activation");
        check(SkillShapeGeometry.advanceCenter(web,origin,aim,2).equals(origin),"web starts at actual release origin");
        Vec3 middleWeb=SkillShapeGeometry.advanceCenter(web,origin,aim,42);
        close(middleWeb.x,origin.x-3,"web advances in selected negative X heading");
        close(middleWeb.z,origin.z+4,"web advances in selected positive Z heading");
        close(middleWeb.y,origin.y,"pitched aim does not move a ground field upward");
        close(SkillShapeGeometry.advanceCenter(web,origin,aim,42.5).distanceTo(middleWeb),.0625,"frame interpolation");
        close(SkillShapeGeometry.advanceCenter(web,origin,aim,200).distanceTo(origin),10,"replay clamps to authored path");
        var liveWeb=json("{\"duration\":80,\"every\":16,\"radius\":5,\"advance\":{\"distance\":10,\"ticks\":80}}");
        Vec3 foot=new Vec3(.5,12,.5);
        close(SkillShapeGeometry.advancePulseReach(liveWeb),13,"quick aim reaches final actual damage pulse");
        check(SkillShapeGeometry.advanceCanHit(liveWeb,foot,foot.add(-12,0,0)),"quick aim turns toward remote web target");
        check(SkillShapeGeometry.advanceCanHit(liveWeb,foot,foot.add(0,0,13)),"closed final pulse edge");
        check(!SkillShapeGeometry.advanceCanHit(liveWeb,foot,foot.add(0,0,14)),"no claimed damage in visual-only tail");
        var sparse=json("{\"duration\":21,\"every\":20,\"radius\":1,\"advance\":{\"distance\":10,\"ticks\":20}}");
        check(!SkillShapeGeometry.advanceCanHit(sparse,foot,foot.add(5,0,0)),"no imaginary hit between pulses");
        JsonObject ground=json("{\"area\":{\"anchor\":\"ground\",\"shape\":\"sphere\",\"range\":8}}");
        check(TargetCastRules.groundPoint(ground),"Bee Q consumes the actual cursor point");
        check(!TargetCastRules.pointTarget(ground),"ground cast is not an entity lock");
        ground.add("drag",json("{\"maxLength\":12}"));
        check(TargetCastRules.groundPoint(ground),"ground/drag hybrid tap also accepts a point");
        check(!TargetCastRules.groundPoint(json("{\"area\":{\"anchor\":\"lock\"}}")),"locked skill keeps its own intent");
        Vec3 hovered=foot.add(2.75,.5,-1.25);
        check(TargetCastRules.clampGroundPoint(foot,hovered,8).equals(hovered),"near hovered support retains exact XYZ");
        check(TargetCastRules.clampGroundPoint(foot,foot,8).equals(foot),"can plant at caster feet");
        Vec3 clipped=TargetCastRules.clampGroundPoint(foot,foot.add(-6,2,8),5);
        close(clipped.x,foot.x-3,"out-of-range clamp preserves selected azimuth X");
        close(clipped.z,foot.z+4,"out-of-range clamp preserves selected azimuth Z");
        close(clipped.y,foot.y+1,"clamped floor probe estimates sloping ground");
        check(TargetCastRules.clampGroundPoint(foot,clipped,5).equals(clipped),"exact range boundary is stable");
        check(TargetCastRules.clampGroundPoint(foot,new Vec3(Double.NaN,0,0),8)==null,"nonfinite cursor rejected");
        check(TargetCastRules.clampGroundPoint(foot,new Vec3(30_000_001,0,0),8)==null,"invalid world coordinate rejected before clamping");
        Vec3 platform=new Vec3(0,64,0), ledge=new Vec3(20,74,0);
        check(TargetCastRules.groundProbe(platform,ledge,8,64,false).equals(new Vec3(8,64,0)),"distant high ledge cannot leave a same-layer floor probe in midair");
        check(TargetCastRules.groundProbe(platform,ledge,8,64,true).equals(new Vec3(8,68,0)),"cross-layer probe retains chosen elevation");
        check(TargetCastRules.groundProbe(platform,new Vec3(4,64.5,0),8,64,false).equals(new Vec3(4,64.5,0)),"nearby slab remains the selected support");
        Vec3 start=TargetCastRules.groundProbe(platform,new Vec3(9,64,0),9,64,false);
        close(start.x,9,"Phantom drag may start at its full horizontal nine-block range");
        close(TargetCastRules.groundProbe(start,new Vec3(36,64,0),14,64,false).x,23,"drag endpoint is capped from accepted start");
        Vec3 dragonStart=TargetCastRules.groundProbe(platform,ledge,13,64,false);
        check(dragonStart.equals(new Vec3(13,64,0)),"Dragon drag origin clamps at thirteen blocks on caster layer");
        check(TargetCastRules.groundProbe(dragonStart,new Vec3(13,64,7),13,64,false).equals(new Vec3(13,64,7)),"drag keeps the selected world endpoint after the start was clipped");
        System.out.println("SkillShapeGeometryFixture checks="+checks+" PASS");
    }
}
