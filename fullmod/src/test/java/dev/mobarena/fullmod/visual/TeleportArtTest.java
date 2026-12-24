package dev.mobarena.fullmod.visual;

import com.google.gson.JsonParser;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;
import static org.junit.Assert.*;

public class TeleportArtTest {
    @Test public void relativeColorsComeFromVisibleTargetsAndNeverFromLandmarks() {
        var state = JsonParser.parseString("""
            {"side":1,"groundY":217,"units":{
              "points":[
                {"id":1,"side":0,"k":"tower","x":11,"z":12,"tpRemaining":180,"tpTotal":240},
                {"id":2,"side":1,"k":"minion","x":13,"z":14,"tpRemaining":100,"tpTotal":240},
                {"id":3,"side":1,"k":"hero","x":1,"z":2,"tpRemaining":10,"tpTotal":240},
                {"id":4,"side":1,"k":"minion","x":9,"z":3,"herald":true,"tpRemaining":10,"tpTotal":240},
                {"id":5,"side":0,"k":"tower","x":3,"z":7,"tpRemaining":0,"tpTotal":240}],
              "landmarks":[{"id":6,"side":0,"k":"tower","x":1,"z":4,"tpRemaining":10,"tpTotal":240}]},
             "fog":{"mask":"abc","wards":[
               {"id":7,"ally":true,"x":2,"z":3,"hp":1,"tpRemaining":10,"tpTotal":240},
               {"id":8,"ally":false,"x":1,"z":2,"hp":2,"tpRemaining":15,"tpTotal":240},
               {"id":9,"ally":true,"x":4,"z":3,"hp":0,"tpRemaining":10,"tpTotal":240}]}}
            """).getAsJsonObject();
        var samples = TeleportArt.read(state);
        assertEquals(List.of(1, 2, 7, 8), samples.stream().map(TeleportArt.Sample::id).toList());
        assertEquals(List.of(false, true, true, false), samples.stream().map(TeleportArt.Sample::ally).toList());
        assertEquals(new Vec3(13, 217, 14), samples.get(1).foot());
        state.addProperty("side", 0);
        assertTrue(TeleportArt.read(state).getFirst().ally());
        assertFalse(TeleportArt.read(state).get(1).ally());
        state.remove("fog");
        assertTrue(TeleportArt.read(state).isEmpty());
    }

    @Test public void channelStopsAtDeadlineOrImmediatelyOnRemoval() {
        var sample = new TeleportArt.Sample(14, "minion", true, Vec3.ZERO, 180, 240);
        assertEquals(.25, sample.progress(0), 1e-7);
        assertEquals(.25, sample.progress(-.5), 1e-7);
        assertEquals(.50, sample.progress(60), 1e-7);
        assertTrue(sample.progress(179.5) < 1);
        assertEquals(-1, sample.progress(180), 0);
        var empty = JsonParser.parseString("""
            {"side":0,"groundY":12,"fog":{"mask":"abc"},"units":{"points":[
             {"id":14,"k":"minion","side":0,"x":7,"z":18}]}}
            """).getAsJsonObject();
        assertTrue(TeleportArt.read(empty).isEmpty());
    }

    @Test public void everyTargetHasACompactRingAndVisibleTeamColoredBeamEvenAtLowDetail() {
        SkinEffects.clear();
        for (String kind : List.of("tower", "minion", "ward"))
            for (boolean ally : new boolean[]{true, false})
                for (boolean detail : new boolean[]{true, false})
                    for (double progress : new double[]{0, .2, .75, .999}) {
                        Vec3 eye = new Vec3(0, 12, 8);
                        var g = new GpuSkillFx.Geometry(eye);
                        TeleportArt.draw(g, Vec3.ZERO, kind, ally, progress, detail);
                        assertTrue(g.quads.size() <= (detail ? 128 : 48));
                        boolean ring = false, shaft = false;
                        for (var q : g.quads) for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
                            double h = eye.y + v.y();
                            assertTrue(Float.isFinite(v.x() + v.y() + v.z()));
                            if (v.color() >>> 24 < 70) continue;
                            int r = v.color() >> 16 & 255, b = v.color() & 255;
                            assertTrue(ally ? b > r : r > b);
                            if (h < .05 && Math.hypot(v.x(), v.z() + eye.z) > .6) ring = true;
                            if (h > (kind.equals("tower") ? 7.1 : 3)) shaft = true;
                        }
                        assertTrue(ring && shaft);
                    }
    }
}
