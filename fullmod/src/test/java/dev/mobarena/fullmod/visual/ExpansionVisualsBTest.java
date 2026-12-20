package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.visual.GpuSkillFx.Geometry;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.data.DataJson.*;
import static org.junit.Assert.*;

public final class ExpansionVisualsBTest {
    private static final List<String> HEROES = List.of("vindicator","husk","hoglin","zoglin","giant",
            "zombie_villager","camel_husk","zombie_horse","zombie_nautilus");
    private static final Vec3 EYE = new Vec3(4,18,-12);
    private static final Vec3 F = new Vec3(.6,0,.8);

    private static JsonObject skills(String id) throws IOException {
        String file = "/data/mobarena/mobarena/professions/" + id + ".json";
        try (var source = getResource(file)) {
            return JsonParser.parseReader(source).getAsJsonObject().getAsJsonObject("skills");
        }
    }

    private static InputStreamReader getResource(String file) {
        var stream = ExpansionVisualsBTest.class.getResourceAsStream(file);
        assertNotNull(file,stream);
        return new InputStreamReader(stream, StandardCharsets.UTF_8);
    }

    private static Geometry draw(String hero, String skill, JsonObject area, int phase, Vec3 center,
                                 double age, double progress, boolean warning, int limit) {
        var g = new Geometry(EYE);
        g.limit = limit;
        ExpansionVisualsB.draw(g,hero,skill,area,phase,warning,center,F,null,
                age,progress,1,null,0,-1,9,0);
        return g;
    }

    private record Bounds(double radius, double front, double height, double low, int solid) {}
    private static Bounds check(String id, Geometry g, Vec3 origin) {
        assertFalse(id,g.quads.isEmpty());
        assertTrue(id,g.quads.size() <= g.limit);
        double radius=0, front=0, top=-100, low=100;
        int solid=0;
        for (var q : g.quads) for (var v : List.of(q.a(),q.b(),q.c(),q.d())) {
            assertTrue(id,Float.isFinite(v.x()) && Float.isFinite(v.y()) && Float.isFinite(v.z()));
            Vec3 local = EYE.add(v.x(),v.y(),v.z()).subtract(origin);
            front=Math.max(front,local.dot(F));
            radius=Math.max(radius,local.horizontalDistance());
            top=Math.max(top,local.y);
            low=Math.min(low,local.y);
            if (v.v() >= 8 && v.v() <= 9) solid++;
        }
        return new Bounds(radius,front,top,low,solid);
    }

    @Test public void allFortyFiveSlotsHaveBoundedSolidGeometryAndSeparateWindups() throws IOException {
        int checked=0;
        for (String hero : HEROES) {
            assertTrue(ExpansionVisualsB.handles(hero));
            var skills = skills(hero);
            for (String skill : List.of("passive","q","w","e","r")) {
                String id=hero+'/'+skill;
                var area=obj(skills.getAsJsonObject(skill),"area");
                boolean passive=skill.equals("passive");
                boolean dart=str(area,"anchor","").equals("projectile");
                int phase=passive ? Wire.CUE_IMPACT : dart ? Wire.CUE_PROJECTILE
                        : area.isEmpty() ? Wire.CUE_CAST : Wire.CUE_FIELD_START;
                Vec3 at=new Vec3(0,num(area,"originHeight",0),0);
                Geometry g=draw(hero,skill,area,phase,at,2,.37,false,8192);
                Bounds b=check(id,g,Vec3.ZERO);
                assertTrue(id,b.solid>0);
                assertTrue(id,g.quads.size() <= (skill.equals("r") ? 420 : 300));
                if (!passive) {
                    assertTrue(id,b.low>-.09 && b.height<3.4);
                    check(id,draw(hero,skill,area,Wire.CUE_WINDUP,Vec3.ZERO,1,.24,true,256),Vec3.ZERO);
                }
                Geometry busy=draw(hero,skill,area,phase,at,2,.37,false,19);
                assertTrue(id,busy.quads.size()<=19);
                assertTrue(id,draw(hero,skill,area,Wire.CUE_CANCEL,at,2,.3,false,128).quads.isEmpty());
                checked++;
            }
        }
        assertEquals(45,checked);
        assertFalse(ExpansionVisualsB.handles("skeleton"));
    }

    @Test public void hitCuesAreSmallAndCentredOnTheirBeneficiaryEvenDuringAnUltimate() throws IOException {
        Vec3 victim=new Vec3(-8,.91,5);
        for (String hero : HEROES) {
            var skills=skills(hero);
            for (String key : List.of("passive","r")) {
                var area=obj(skills.getAsJsonObject(key),"area");
                for (int i=0; i<8; i++) {
                    Bounds b=check(hero,draw(hero,key,area,Wire.CUE_IMPACT,victim,i,i/8.0,false,256),victim);
                    assertTrue(hero,b.radius<.72 && b.height<.57 && b.low>-.55);
                }
            }
        }
    }

    @Test public void rescueBellsAreLiftedFromFeetAndStrongerOnAProtectedAlly() {
        Vec3 feet = new Vec3(3,12,-6);
        double previousHeight = 0;
        for (int kind : List.of(0,Wire.CUE_EMPOWERED)) {
            var g = new Geometry(EYE);
            g.limit = 256;
            ExpansionVisualsB.draw(g,"camel_husk","passive",new JsonObject(),Wire.CUE_IMPACT,false,
                    feet,F,null,3,.25,1,null,Wire.CUE_TERMINAL | kind,-1,1,0);
            Bounds b=check("rescue",g,feet);
            assertTrue(b.low>.47 && b.height<1.53 && b.radius<.72 && b.solid>0);
            assertTrue(b.height>previousHeight);
            previousHeight=b.height;
        }
    }

    @Test public void delayedReleaseKeepsOneStationaryFootprintEvenOnAnEmptyCast() throws IOException {
        for (String pair : List.of("vindicator/w","vindicator/r","husk/w","hoglin/r","zoglin/e","giant/e",
                "giant/r","zombie_villager/w","zombie_villager/r","camel_husk/r","zombie_nautilus/r")) {
            String[] keys=pair.split("/");
            var area=skills(keys[0]).getAsJsonObject(keys[1]).getAsJsonObject("area");
            double delay=num(area,"delay",0);
            assertTrue(pair,delay>0);
            Vec3 center=new Vec3(12,3,9), sample=center.add(0,num(area,"originHeight",0),0);
            Geometry before=draw(keys[0],keys[1],area,Wire.CUE_FIELD_START,sample,delay-.1,.99,true,1024);
            Geometry after=draw(keys[0],keys[1],area,Wire.CUE_FIELD_END,sample,4,.28,false,1024);
            check(pair,before,center);
            Bounds b=check(pair,after,center);
            assertTrue(pair,b.solid>0 && b.low>-.08);
            assertNotEquals(pair,before.quads.size(),after.quads.size());
            double extent=num(area,"length",num(area,"radius",1)) + num(area,"endLength",0);
            assertTrue(pair,b.front<=extent+.14 && b.radius>=.65*extent);
            assertTrue(pair,b.radius<extent+.28);
        }
    }

    @Test public void nautilusAnchorHasTwoFlukesBehindTheHeadAndRetiresOnContact() throws IOException {
        var area=skills("zombie_nautilus").getAsJsonObject("q").getAsJsonObject("area");
        assertEquals("projectile",str(area,"anchor",""));
        for (Vec3 head : List.of(new Vec3(0,1.1,0),new Vec3(8,2,-9))) {
            Geometry hook=draw("zombie_nautilus","q",area,Wire.CUE_PROJECTILE,head,5,.65,false,400);
            Bounds b=check("anchor",hook,head);
            assertTrue(b.front<.025 && b.radius<1.24 && b.radius>1);
            assertTrue(hasVertex(hook,head,-.54,+.74*num(area,"radius",0),.01));
            assertTrue(hasVertex(hook,head,-.54,-.74*num(area,"radius",0),.01));
            assertTrue(b.solid>=80);
            assertTrue(draw("zombie_nautilus","q",area,Wire.CUE_FIELD_END,head,6,.06,false,400).quads.isEmpty());
        }
    }

    private static boolean hasVertex(Geometry g, Vec3 origin, double front, double across, double tolerance) {
        Vec3 side = new Vec3(F.z,0,-F.x);
        for (var q : g.quads) for (var v : List.of(q.a(),q.b(),q.c(),q.d())) {
            Vec3 offset=EYE.add(v.x(),v.y(),v.z()).subtract(origin);
            if (Math.abs(offset.dot(F)-front) < tolerance && Math.abs(offset.dot(side)-across)<tolerance)
                return true;
        }
        return false;
    }

    @Test public void hoglinWarningAndEruptionShareTheConfiguredTerminalSector() throws IOException {
        JsonObject area=skills("hoglin").getAsJsonObject("r").getAsJsonObject("area");
        assertEquals("line_fan",str(area,"shape",""));
        Vec3 start=new Vec3(7,3,-10);
        for (double angle : new double[]{num(area,"endAngle",0),76}) {
            area.addProperty("endAngle",angle);
            double half=Math.toRadians(angle*.5), length=num(area,"length",0), end=num(area,"endLength",0);
            for (boolean warning:List.of(true,false)) {
                Geometry g=draw("hoglin","r",area,Wire.CUE_FIELD_START,start,warning?9:3,.7,warning,1024);
                Bounds bounds=check("fan",g,start);
                assertTrue(g.quads.size()<=420);
                assertEquals(length+end,bounds.front,.05);
                for (int sign:new int[]{-1,1})
                    assertTrue(hasVertex(g,start,length+end*Math.cos(half),sign*end*Math.sin(half),.05));
            }
        }
    }

    @Test public void huskSandPitTelegraphsEachUpcomingCollapseButNoPhantomFourth() throws IOException {
        JsonObject area=skills("husk").getAsJsonObject("w").getAsJsonObject("area");
        double interval=num(area,"every",1);
        int count=draw("husk","w",area,Wire.CUE_FIELD_START,Vec3.ZERO,1,.02,false,512).quads.size();
        for (int n=0; n<3; n++) {
            var g=draw("husk","w",area,Wire.CUE_FIELD_START,Vec3.ZERO,interval*(n+.75),.5,false,512);
            assertEquals(n<2,g.quads.size()>count);
        }
        assertEquals(count,draw("husk","w",area,Wire.CUE_FIELD_END,Vec3.ZERO,3*interval+1,.24,false,512).quads.size());
    }

    @Test public void camelWIsAnInwardSlingInsteadOfALingeringArea() throws IOException {
        var spell=skills("camel_husk").getAsJsonObject("w");
        var area=obj(spell,"area");
        var rule=array(spell,"effects").get(0).getAsJsonObject();
        assertEquals("caravan_mount",str(rule,"type",""));
        assertTrue(area.isEmpty());
        Vec3 start=new Vec3(-2,4,8);
        var raised=draw("camel_husk","w",area,Wire.CUE_CAST,start,5.5,.89,false,512);
        Bounds early=check("call",draw("camel_husk","w",area,Wire.CUE_CAST,start,0,0,false,512),start);
        Bounds late=check("sling",raised,start);
        assertTrue(early.radius>=num(rule,"radius",0));
        assertTrue(late.radius<1.4 && late.height>1.35 && late.height>early.height+.5);
        assertTrue(hasVertex(raised,start,0,.53,.02));
        assertTrue(hasVertex(raised,start,0,-.53,.02));
        assertTrue(raised.quads.size()<=300 && late.solid>0);
    }

    @Test public void tusksLowerThenTossUpAndOverTheShoulders() throws IOException {
        var spell=skills("hoglin").getAsJsonObject("w");
        var area=obj(spell,"area");
        var rule=array(spell,"effects").get(0).getAsJsonObject();
        assertEquals("skewer_toss",str(rule,"type",""));
        Vec3 start=new Vec3(2,1,4);
        double ticks=num(rule,"duration",10), reach=num(rule,"throwDistance",2.5);
        Bounds warning=check("dig",draw("hoglin","w",area,Wire.CUE_FIELD_START,start,5,.96,true,512),start);
        assertTrue(warning.height<1 && warning.front>num(area,"radius",3)*.8);
        var high=draw("hoglin","w",area,Wire.CUE_FIELD_END,start,ticks*.5,.23,false,512);
        Bounds lift=check("rise",high,start);
        assertTrue(lift.height>2.6 && lift.solid>0);
        var back=draw("hoglin","w",area,Wire.CUE_FIELD_END,start,ticks,.66,false,512);
        assertTrue(hasVertex(back,start,-reach,.39,.02));
        assertTrue(hasVertex(back,start,-reach,-.39,.02));
        assertFalse(hasVertex(high,start,-reach,.39,.02));
        assertTrue(back.quads.size()<=300);
    }

    @Test public void giantRaisesThenLowersPalmBeforeCrackingTheGround() throws IOException {
        var area=skills("giant").getAsJsonObject("q").getAsJsonObject("area");
        assertTrue(num(area,"delay",0)>0);
        double width=num(area,"width",0)*.5;
        double length=num(area,"length",0);
        Vec3 point=new Vec3(0,num(area,"originHeight",0),0);
        Geometry early=draw("giant","q",area,Wire.CUE_FIELD_START,point,0,0,true,512);
        Geometry late=draw("giant","q",area,Wire.CUE_FIELD_START,point,7,.98,true,512);
        Bounds raised=check("raised",early,Vec3.ZERO), lowered=check("lowered",late,Vec3.ZERO);
        assertTrue(raised.height>lowered.height+.5);
        assertTrue(hasVertex(late,Vec3.ZERO,length,width,.05));
        assertTrue(hasVertex(late,Vec3.ZERO,length,-width,.05));
    }

    @Test public void horseFearHasARearCrestAndMeleeBonusesExposeTheirDistanceThresholds() throws IOException {
        var area=skills("zombie_horse").getAsJsonObject("r").getAsJsonObject("area");
        Geometry fear=draw("zombie_horse","r",area,Wire.CUE_FIELD_START,Vec3.ZERO,3,.8,false,512);
        assertTrue(hasVertex(fear,Vec3.ZERO,-.95*num(area,"radius",0),0,.02));
        for (String pair:List.of("vindicator/q","camel_husk/e")) {
            String[] id=pair.split("/");
            JsonObject spell=skills(id[0]).getAsJsonObject(id[1]);
            area=obj(spell,"area");
            Geometry g=draw(id[0],id[1],area,Wire.CUE_FIELD_START,Vec3.ZERO,2,.7,false,512);
            double cutoff=0;
            for (var raw:array(spell,"effects")) {
                var condition=obj(raw.getAsJsonObject(),"condition");
                if (str(condition,"type","").startsWith("distance_at_")) cutoff=num(condition,"value",0);
            }
            assertTrue(pair,cutoff>0 && hasVertex(g,Vec3.ZERO,cutoff,0,.03));
        }
    }

    @Test public void interruptedChargesLeaveOnlyAFadingHoofprintAtTheRealStop() throws IOException {
        Vec3 hit=new Vec3(1.8,1.0,2.4);
        for (String hero : List.of("camel_husk","zombie_horse")) {
            String skill=hero.equals("camel_husk")?"q":"w";
            JsonObject area=skills(hero).getAsJsonObject(skill).getAsJsonObject("area");
            assertTrue(num(area,"length",0)>5);
            Bounds b=check(hero,draw(hero,skill,area,Wire.CUE_FIELD_END,hit,6,.43,false,256),hit);
            assertTrue(hero,b.radius<.78 && b.height<.65 && b.solid>0);
        }
    }

    @Test public void alteredCombatRangeDrivesTheMeshExtent() throws IOException {
        for (String pair : List.of("vindicator/w","hoglin/r","giant/r","zombie_villager/q")) {
            String[] keys=pair.split("/");
            JsonObject area=skills(keys[0]).getAsJsonObject(keys[1]).getAsJsonObject("area");
            for (double length : new double[]{5.5,9.3}) {
                area.addProperty("length",length);
                Geometry tail=draw(keys[0],keys[1],area,Wire.CUE_FIELD_END,Vec3.ZERO,3,.23,false,1024);
                assertEquals(pair,length+num(area,"endLength",0),check(pair,tail,Vec3.ZERO).front,.105);
            }
        }
    }
}
