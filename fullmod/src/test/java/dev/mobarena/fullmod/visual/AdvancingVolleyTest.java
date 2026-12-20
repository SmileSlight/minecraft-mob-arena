package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class AdvancingVolleyTest {
    private static final Vec3 AT = new Vec3(-335.2, 91, 120.7);
    private static final Vec3 AIM = new Vec3(.6, 0, .8);

    private static JsonObject field(String hero, String id) throws IOException {
        try (var in = AdvancingVolleyTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/professions/" + hero + ".json")) {
            assertNotNull(in);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject()
                    .getAsJsonObject("skills").getAsJsonObject(id).getAsJsonObject("area");
        }
    }

    private static GpuSkillFx.Geometry draw(String hero, String id, JsonObject area, int phase, int budget,
                                            Vec3 origin, Vec3 heading, double age, boolean warning) {
        var g = new GpuSkillFx.Geometry(AT.add(0, 12, 0));
        g.limit = budget;
        if (hero.equals("skeleton")) Page3HeroVisuals.draw(g, hero, id, area, phase, warning,
                origin, heading, null, age, .65, 1, null, 0, 0);
        else Page4HeroVisuals.draw(g, hero, id, area, phase, warning,
                origin, heading, null, age, .65, 1, null, 0, -1, 0, 0);
        return g;
    }

    @Test public void volleyFollowsTheLiveBoxExactlyOnceAtEachPulseAndFallsFromAbove() throws IOException {
        var area = field("skeleton", "palisade");
        assertEquals("box", area.get("shape").getAsString());
        double length = area.get("length").getAsDouble(), width = area.get("width").getAsDouble();
        double delay = area.get("delay").getAsDouble(), ticks = area.get("every").getAsDouble();
        for (Vec3 heading : List.of(AIM, new Vec3(-1, 0, 0), new Vec3(0, 0, 1))) {
            for (int pulse = 0; pulse < 4; pulse++) {
                double elapsed = pulse * ticks;
                Vec3 rear = SkillShapeGeometry.advanceCenter(area, AT, heading, delay + elapsed);
                var field = draw("skeleton", "palisade", area, Wire.CUE_FIELD_START, 512, rear, heading, elapsed, false);
                assertTrue(field.quads.size() > 80);
                assertTrue(field.quads.size() < 320);
                double front = 0;
                for (var q : field.quads) for (var p : List.of(q.a(), q.b(), q.c(), q.d())) {
                    Vec3 delta = new Vec3(p.x(), p.y(), p.z()).add(field.eye).subtract(rear);
                    assertTrue(Math.abs(delta.dot(HeroVfxPrimitives.rightOf(heading))) <= width * .5 + .05);
                    assertTrue(delta.dot(heading) >= -.05 && delta.dot(heading) <= length + .05);
                    assertTrue(delta.y() < 1.8);
                    front = Math.max(front, delta.dot(heading));
                }
                assertEquals(length, front, .05);
            }
        }
        for (boolean warmup : List.of(true, false)) {
            var airborne = draw("skeleton", "palisade", area, Wire.CUE_FIELD_START, 512, AT, AIM,
                    warmup ? 4 : ticks * .7, warmup);
            assertTrue(airborne.quads.stream().anyMatch(q -> q.b().y() + 12 > 2.1));
        }
        var retired = draw("skeleton", "palisade", area, Wire.CUE_FIELD_START, 512, AT, AIM, 4 * ticks, false);
        assertTrue(retired.quads.size() < 10);
    }

    private static double radius(GpuSkillFx.Geometry field) {
        double r = 0;
        for (var q : field.quads) for (var p : List.of(q.a(), q.b(), q.c(), q.d())) {
            r = Math.max(r, Math.hypot(p.x(), p.z()));
            assertTrue(Float.isFinite(p.y()));
        }
        return r;
    }

    @Test public void groundPullsRemainVisibleOnMissAndConvergeAfterRelease() throws IOException {
        for (String hero : List.of("slime", "wither")) {
            String id = hero.equals("slime") ? "body_slam" : "brand";
            var area = field(hero, id);
            double r = area.get("radius").getAsDouble();
            double warning = radius(draw(hero, id, area, Wire.CUE_FIELD_START, 600, AT, AIM, 3, true));
            double first = radius(draw(hero, id, area, Wire.CUE_FIELD_START, 600, AT, AIM, 0, false));
            double last = radius(draw(hero, id, area, Wire.CUE_FIELD_START, 600, AT, AIM, 7, false));
            assertEquals(r, warning, .11);
            assertTrue(first >= r * .9 && first <= r + .12);
            assertTrue(last > .15 && last < r * .5);
            assertTrue(Page4HeroVisuals.landingTail(hero, id) >= 7);
        }
    }

    @Test public void fieldOwnsReleaseAndAllGeometryRespectsLocalBudgets() throws IOException {
        for (String hero : List.of("skeleton", "wither", "slime")) {
            String id = hero.equals("skeleton") ? "palisade" : hero.equals("slime") ? "body_slam" : "brand";
            var area = field(hero, id);
            assertTrue(draw(hero, id, area, Wire.CUE_CAST, 512, AT, AIM, 0, false).quads.isEmpty());
            for (int n : new int[]{0, 1, 16, 50, 110, 174}) {
                assertTrue(draw(hero, id, area, Wire.CUE_FIELD_START, n, AT, AIM, .4, false).quads.size() <= n);
            }
        }
    }
}
