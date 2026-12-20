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
        try (var in = EdgeSweepGeometryTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/professions/" + hero + ".json")) {
            assertNotNull(in);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject()
                    .getAsJsonObject("skills").getAsJsonObject("edge").getAsJsonObject("area");
        }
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

    @Test public void warningAndReleaseLeaveCentralRefugeClearAndFollowCatalog() throws IOException {
        for (String hero : List.of(CAVALRY, COAL)) {
            JsonObject area = area(hero);
            for (boolean resized : List.of(false, true)) {
                if (resized) {
                    area.addProperty("innerRadius", 2.5);
                    area.addProperty("radius", 4.1);
                }
                double inner = area.get("innerRadius").getAsDouble(), outer = area.get("radius").getAsDouble();
                for (double age : new double[]{-1, 0, .25, 1.5, 3.7, 5.2, 7.5}) {
                    var g = draw(hero, area, Wire.CUE_FIELD_START, age < 0, Math.abs(age), 512);
                    assertFalse(hero, g.quads.isEmpty());
                    assertTrue(hero, g.quads.size() < 350);
                    double min = 100, max = 0;
                    for (var q : g.quads) for (var p : List.of(q.a(), q.b(), q.c(), q.d())) {
                        assertTrue(hero, Float.isFinite(p.y()));
                        // The mounted rider also draws a spark in his hand, above the ground indicator.
                        if (age < 0 && hero.equals(CAVALRY) && p.y() + 12 > 1) continue;
                        double d = Math.hypot(p.x(), p.z());
                        min = Math.min(min, d);
                        max = Math.max(max, d);
                    }
                    assertEquals(hero, inner, min, .025);
                    assertEquals(hero, outer, max, .025);
                }
            }
        }
    }

    @Test public void oneTickHitsHaveOneTailAndNoDuplicateCast() throws IOException {
        for (String hero : List.of(CAVALRY, COAL)) {
            int tail = hero.equals(CAVALRY) ? Page3HeroVisuals.releaseTail(hero, "edge")
                    : Page4HeroVisuals.landingTail(hero, "edge");
            assertTrue(tail >= 8);
            assertTrue(draw(hero, area(hero), Wire.CUE_CAST, false, 1, 512).quads.isEmpty());
            for (int budget : new int[]{0, 1, 24, 64, 111, 153, 238})
                assertTrue(draw(hero, area(hero), Wire.CUE_FIELD_START, false, 2, budget).quads.size() <= budget);
        }
    }

    @Test public void coalDebrisDoesNotSpillIntoTheSafeCenter() throws IOException {
        var geometry = area(COAL);
        double r = geometry.get("radius").getAsDouble();
        double inner = geometry.get("innerRadius").getAsDouble();
        var rng = new Random(1818);
        for (int i = 0; i < 256; i++) {
            var point = HeroVfxParticles.Footprint.point(geometry, Wire.CUE_FIELD_START, AT, AIM,
                    HeroVfxPrimitives.rightOf(AIM), rng);
            assertTrue(point.distanceTo(AT) >= inner && point.distanceTo(AT) <= r);
        }
    }
}
