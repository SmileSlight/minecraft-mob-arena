package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.Wire;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Random;
import net.minecraft.world.phys.Vec3;
import org.junit.After;
import org.junit.Test;

import static org.junit.Assert.*;

public class EdgeSweepGeometryTest {
    private static final String CAVALRY = "skeleton_horse_rider", COAL = "wither_skeleton";
    private static final Vec3 AT = new Vec3(56.4, 71, -21.2);
    private static final Vec3 AIM = new Vec3(.6, 0, .8);

    @After public void clearFrame() { TexturedVfxRenderer.clear(); }

    private static JsonObject area(String hero) throws IOException {
        return area(hero, "edge");
    }

    private static JsonObject area(String hero, String id) throws IOException {
        try (var in = EdgeSweepGeometryTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/professions/" + hero + ".json")) {
            assertNotNull(in);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject()
                    .getAsJsonObject("skills").getAsJsonObject(id).getAsJsonObject("area");
        }
    }

    @Test public void cavalryTerminalSlashShowsTheCloseSweepBehindTheRider() throws IOException {
        var area = area(CAVALRY, "sentence");
        var g = new GpuSkillFx.Geometry(AT.add(0, 12, 0));
        g.limit = 512;
        Page3HeroVisuals.draw(g, CAVALRY, "sentence", area, Wire.CUE_CAST, false,
                AT, AIM, null, 1, .5, 1, null, Wire.CUE_TERMINAL, 0);
        double rear = 0, front = 0;
        for (var q : g.quads) for (var p : List.of(q.a(), q.b(), q.c(), q.d())) {
            double along = p.x() * AIM.x + p.z() * AIM.z;
            rear = Math.max(rear, -along);
            front = Math.max(front, along);
        }
        assertEquals(area.get("endSweepRadius").getAsDouble(), rear, .025);
        assertTrue(front >= area.get("endLength").getAsDouble());
    }

    private static GpuSkillFx.Geometry draw(String hero, JsonObject area, int phase, boolean warning,
                                             double age, int budget) {
        var g = new GpuSkillFx.Geometry(AT.add(0, 12, 0));
        g.limit = budget;
        if (hero.equals(CAVALRY)) Page3HeroVisuals.draw(g, hero, "edge", area, phase, warning,
                AT, AIM, null, age, .53, 1, null, 0, 0);
        else Page4HeroVisuals.draw(g, hero, "edge", area, phase, warning,
                AT, AIM, null, age, .53, 1, null, 0, -1, 7, 0);
        return g;
    }

    @Test public void warningAndReleaseFillBothSweepsAndRespectCustomInnerRadius() throws IOException {
        JsonObject area = area(CAVALRY);
        assertEquals(CAVALRY, 0, area.get("innerRadius").getAsDouble(), 0);
        for (boolean resized : List.of(false, true)) {
            if (resized) {
                area.addProperty("innerRadius", 2.5);
                area.addProperty("radius", 4.1);
            }
            double inner = area.get("innerRadius").getAsDouble(), outer = area.get("radius").getAsDouble();
            for (double age : new double[]{-1, 0, .25, 1.5, 3.7, 5.2, 7.5}) {
                var g = draw(CAVALRY, area, Wire.CUE_FIELD_START, age < 0, Math.abs(age), 512);
                assertFalse(CAVALRY, g.quads.isEmpty());
                assertTrue(CAVALRY, g.quads.size() < 350);
                double min = 100, max = 0;
                for (var q : g.quads) for (var p : List.of(q.a(), q.b(), q.c(), q.d())) {
                    assertTrue(CAVALRY, Float.isFinite(p.y()));
                    // The mounted rider also draws a spark in his hand, above the ground indicator.
                    if (age < 0 && p.y() + 12 > 1) continue;
                    double d = Math.hypot(p.x(), p.z());
                    min = Math.min(min, d);
                    max = Math.max(max, d);
                }
                assertEquals(CAVALRY, inner, min, .025);
                assertEquals(CAVALRY, outer, max, .025);
            }
        }
        // Wither Skeleton Q (残月炭斩) now renders its 0.24s 360° spinning crescent slash via VfxManager (zero flat disk!).
        dev.mobarena.fullmod.vfx.core.VfxManager.getInstance().clear();
        dev.mobarena.fullmod.vfx.presets.WitherSkeletonVfx.clear();
        var coalArea = area(COAL);
        assertEquals(0, coalArea.get("innerRadius").getAsDouble(), 0);
        var coalGeo = draw(COAL, coalArea, Wire.CUE_FIELD_START, false, 0.5, 512);
        assertTrue("Wither Skeleton Q must not emit a legacy flat disk in Page4HeroVisuals", coalGeo.quads.isEmpty());
        assertEquals("The region alone is not a confirmed strike",
                0, dev.mobarena.fullmod.vfx.core.VfxManager.getInstance().activeCount());
        Page4HeroVisuals.witherContact("edge", coalArea, 31, 7, AT, AIM);
        assertEquals("Wither Skeleton Q must spawn its 360° crescent slash in VfxManager",
                1, dev.mobarena.fullmod.vfx.core.VfxManager.getInstance().activeCount());
    }

    @Test public void oneTickHitsHaveOneTailAndNoDuplicateCast() throws IOException {
        assertTrue(Page3HeroVisuals.releaseTail(CAVALRY, "edge") >= 8);
        assertEquals("Wither Skeleton Q must have zero slow fading tail", 0, Page4HeroVisuals.landingTail(COAL, "edge"));
        for (String hero : List.of(CAVALRY, COAL)) {
            assertTrue(draw(hero, area(hero), Wire.CUE_CAST, false, 1, 512).quads.isEmpty());
            for (int budget : new int[]{0, 1, 24, 64, 111, 153, 238})
                assertTrue(draw(hero, area(hero), Wire.CUE_FIELD_START, false, 2, budget).quads.size() <= budget);
        }
    }

    @Test public void coalDebrisReachesContactRangeWithoutPassingTheOuterEdge() throws IOException {
        var geometry = area(COAL);
        double r = geometry.get("radius").getAsDouble();
        boolean close = false;
        var rng = new Random(1818);
        for (int i = 0; i < 256; i++) {
            var point = HeroVfxParticles.Footprint.point(geometry, Wire.CUE_FIELD_START, AT, AIM,
                    HeroVfxPrimitives.rightOf(AIM), rng);
            double distance = point.distanceTo(AT);
            assertTrue(distance <= r);
            close |= distance < 1;
        }
        assertTrue(close);
    }
}
