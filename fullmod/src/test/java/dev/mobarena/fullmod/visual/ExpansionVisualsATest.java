package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.Wire;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public final class ExpansionVisualsATest {
    private static final List<String> HEROES = List.of("shulker", "endermite", "breeze", "creaking", "evoker",
            "vex", "illusioner", "witch", "bogged", "parched");
    private static final Vec3 DIR = new Vec3(.6, 0, -.8);
    private static final Vec3 EYE = new Vec3(0, 17, 8);
    private static final Vec3 ORIGIN = new Vec3(3, 1, 2);

    private static JsonObject skills(String hero) throws IOException {
        String path = "/data/mobarena/mobarena/professions/" + hero + ".json";
        try (var stream = ExpansionVisualsATest.class.getResourceAsStream(path)) {
            assertNotNull(path, stream);
            var reader = new InputStreamReader(stream, StandardCharsets.UTF_8);
            return JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("skills");
        }
    }

    private static GpuSkillFx.Geometry sample(String hero, String skill, JsonObject area, int phase, boolean warn,
                                               double age, double progress, float alpha, Vec3 point, Vec3 dir, int budget) {
        var g = new GpuSkillFx.Geometry(EYE);
        g.limit = budget;
        ExpansionVisualsA.draw(g, hero, skill, area, phase, warn, point, dir, null,
                age, progress, alpha, null, 0, -1, 41, 0);
        return g;
    }

    private static GpuSkillFx.Geometry active(String hero, String skill, JsonObject area, int phase) {
        return sample(hero, skill, area, phase, false, 3.5, .35, 1, ORIGIN, DIR, 1024);
    }

    private static void finiteAndBounded(String id, GpuSkillFx.Geometry g) {
        assertFalse(id, g.quads.isEmpty());
        assertTrue(id, g.quads.size() < 640);
        for (var q : g.quads) {
            for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
                assertTrue(id, Float.isFinite(v.x()) && Float.isFinite(v.y()) && Float.isFinite(v.z()));
                assertTrue(id, Math.abs(v.x()) < 32 && Math.abs(v.y()) < 32 && Math.abs(v.z()) < 32);
            }
        }
    }

    @Test public void allSlotsRenderCorrectPhaseAndRespectGeometryBudget() throws IOException {
        int covered = 0;
        for (String hero : HEROES) {
            assertTrue(ExpansionVisualsA.handles(hero));
            var skills = skills(hero);
            for (String id : skills.keySet()) {
                String key = hero + "/" + id;
                JsonObject skill = skills.getAsJsonObject(id);
                if (SixHeroVisuals.hero(hero)) {
                    assertTrue(key, SixHeroVisuals.handles(hero, id));
                    for (int phase : new int[]{Wire.CUE_CAST, Wire.CUE_WINDUP, Wire.CUE_IMPACT}) {
                        var g = new GpuSkillFx.Geometry(EYE);
                        SixHeroVisuals.action(g, hero, id, phase, ORIGIN, DIR, 3.5, .35, 1);
                        finiteAndBounded(key, g);
                    }
                    covered++;
                    continue;
                }
                var area = skill.has("area") ? skill.getAsJsonObject("area") : new JsonObject();
                int phase = id.equals("passive") ? Wire.CUE_IMPACT : !skill.has("area") ? Wire.CUE_CAST
                        : List.of("path", "projectile").contains(area.get("anchor").getAsString())
                        ? Wire.CUE_PROJECTILE : Wire.CUE_FIELD_START;
                if (SignatureVisuals.placementOnly(hero, id)) {
                    assertEquals(key, 1, area.get("duration").getAsInt());
                    assertTrue(key, active(hero, id, area, Wire.CUE_FIELD_START).quads.isEmpty());
                    assertTrue(key, active(hero, id, area, Wire.CUE_FIELD_END).quads.isEmpty());
                    phase = Wire.CUE_CAST;
                }
                finiteAndBounded(key, active(hero, id, area, phase));
                finiteAndBounded(key, active(hero, id, area, Wire.CUE_IMPACT));
                if (!id.equals("passive")) {
                    finiteAndBounded(key, sample(hero, id, area, Wire.CUE_WINDUP, true, 1.4, .52, .9f, ORIGIN, DIR, 1024));
                }
                if (phase == Wire.CUE_FIELD_START) {
                    finiteAndBounded(key, active(hero, id, area, Wire.CUE_FIELD_END));
                    if (area.has("delay") && area.get("delay").getAsInt() > 0)
                        finiteAndBounded(key, sample(hero, id, area, phase, true, 2, .72, .85f, ORIGIN, DIR, 1024));
                }
                for (int budget : new int[]{0, 1, 6, 17, 43}) {
                    var tiny = sample(hero, id, area, phase, false, 3.5, .52, 1, ORIGIN, DIR, budget);
                    assertTrue(key, tiny.quads.size() <= budget);
                }
                assertTrue(key, sample(hero, id, area, phase, false, 5, .5, 0, ORIGIN, DIR, 512).quads.isEmpty());
                covered++;
            }
        }
        assertEquals(50, covered);
        assertFalse(ExpansionVisualsA.handles("skeleton"));
    }

    private static double maxY(GpuSkillFx.Geometry g) {
        double top = -100;
        for (var q : g.quads)
            for (var v : List.of(q.a(), q.b(), q.c(), q.d())) top = Math.max(top, v.y() + EYE.y);
        return top;
    }

    @Test public void delayedEffectsBloomAfterTheWarningAndRetainTheirLocalFootprint() throws IOException {
        for (String pair : List.of("shulker/w", "breeze/r", "evoker/q", "creaking/r", "bogged/mire_flask")) {
            String[] ids = pair.split("/");
            var area = skills(ids[0]).getAsJsonObject(ids[1]).getAsJsonObject("area");
            double delay = area.get("delay").getAsDouble();
            assertTrue(pair, delay > 0);
            if (pair.equals("bogged/mire_flask")) {
                var before = new GpuSkillFx.Geometry(EYE);
                var after = new GpuSkillFx.Geometry(EYE);
                SixHeroVisuals.field(before, ids[1], area, ORIGIN, DIR, delay - .1, 1, false);
                SixHeroVisuals.field(after, ids[1], area, ORIGIN, DIR, delay + 1, 1, false);
                assertTrue(pair, before.quads.size() < after.quads.size());
                continue;
            }
            var before = sample(ids[0], ids[1], area, Wire.CUE_FIELD_START, true, delay - .1, .99, 1, ORIGIN, DIR, 1024);
            var after = sample(ids[0], ids[1], area, Wire.CUE_FIELD_END, false, 4, .3, 1, ORIGIN, DIR, 1024);
            assertTrue(pair, maxY(before) + .32 < maxY(after));
        }
    }

    @Test public void projectileGeometryFollowsSampleAndLeavesNoStaticMissile() throws IOException {
        for (String hero : List.of("shulker", "breeze")) {
            var area = skills(hero).getAsJsonObject("q").getAsJsonObject("area");
            for (Vec3 dir : List.of(DIR, Vec3.ZERO, new Vec3(0, 1, 0))) {
                Vec3 delta = new Vec3(4, 1, 2);
                var a = sample(hero, "q", area, Wire.CUE_PROJECTILE, false, 2, .5, 1, ORIGIN, dir, 512);
                var b = sample(hero, "q", area, Wire.CUE_PROJECTILE, false, 2, .5, 1, ORIGIN.add(delta), dir, 512);
                finiteAndBounded(hero, a);
                assertEquals(a.quads.size(), b.quads.size());
                int solid = 0;
                for (int i = 0; i < a.quads.size(); ++i) {
                    var x = a.quads.get(i).a();
                    var y = b.quads.get(i).a();
                    // Camera-facing ribbon edges turn as the head moves. The mesh itself translates rigidly.
                    if (x.v() < 8) continue;
                    solid++;
                    assertEquals(hero, delta.x, y.x() - x.x(), .00001);
                    assertEquals(hero, delta.y, y.y() - x.y(), .00001);
                    assertEquals(hero, delta.z, y.z() - x.z(), .00001);
                }
                assertTrue(hero, solid >= 4);
            }
            assertTrue(hero, active(hero, "q", area, Wire.CUE_FIELD_END).quads.isEmpty());
        }
    }

    @Test public void airborneRicochetsUseTheClippedSegmentAndItsActualHeading() throws IOException {
        {
            String hero = "endermite", id = "e";
            var area = skills(hero).getAsJsonObject(id).getAsJsonObject("area");
            assertTrue(area.has("ricochet"));
            assertEquals(2, area.getAsJsonObject("ricochet").get("maxBounces").getAsInt());
            for (double length : new double[]{.19, 2.75, 7.3}) {
                area.addProperty("length", length);
                for (Vec3 d : List.of(DIR, DIR.scale(-1), new Vec3(.8, 0, .6))) {
                    for (int phase : List.of(Wire.CUE_FIELD_START, Wire.CUE_FIELD_END)) {
                        var g = sample(hero, id, area, phase, false, 1, .11, 1, ORIGIN, d, 512);
                        finiteAndBounded(hero, g);
                        double max = 0;
                        for (var q : g.quads) for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
                            Vec3 offset = EYE.add(v.x(), v.y(), v.z()).subtract(ORIGIN);
                            assertTrue(hero, Math.abs(offset.y) < .6);
                            assertTrue(hero, offset.dot(d) >= -.06);
                            max = Math.max(max, offset.dot(d));
                        }
                        assertEquals(hero, length, max, .055);
                    }
                }
            }
        }
    }

    @Test public void biteFieldIncludesTheCoreFromWarningThroughTheTail() throws IOException {
        var area = skills("evoker").getAsJsonObject("e").getAsJsonObject("area");
        assertEquals(0, area.get("innerRadius").getAsDouble(), 0);
        double outer = area.get("radius").getAsDouble();
        for (int i = 0; i < 3; i++) {
            var g = sample("evoker", "e", area, i < 2 ? Wire.CUE_FIELD_START : Wire.CUE_FIELD_END,
                    i == 0, 3.25, .65, 1, ORIGIN, DIR, 640);
            finiteAndBounded("evoker/e", g);
            boolean litCenter = false;
            for (var q : g.quads) for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
                double r = EYE.add(v.x(), v.y(), v.z()).subtract(ORIGIN).horizontalDistance();
                assertTrue(String.valueOf(r), r <= outer + .01);
                litCenter |= r < .01 && (v.color() >>> 24) > 0;
            }
            assertTrue(litCenter);
        }
    }

    @Test public void solarWaveFollowsConfirmedConeAndImpactStaysAtVictim() throws IOException {
        var area = skills("parched").getAsJsonObject("solar_barrage").getAsJsonObject("area");
        assertEquals(11.5, area.get("length").getAsDouble(), 0);
        assertEquals(38, area.get("angle").getAsDouble(), 0);
        for (double length : new double[] {11.5, 6}) {
            var ray = new GpuSkillFx.Geometry(EYE);
            SignatureVisuals.draw(ray, "visual:v20_solar_wave", ORIGIN, DIR.scale(length), 7, .88);
            double front = 0;
            for (var q : ray.quads) {
                for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
                    Vec3 p = EYE.add(v.x(), v.y(), v.z()).subtract(ORIGIN);
                    front = Math.max(front, DIR.dot(p));
                }
            }
            assertEquals(length, front, .22);
        }
        var hit = new GpuSkillFx.Geometry(EYE);
        SixHeroVisuals.action(hit, "parched", "solar_barrage", Wire.CUE_IMPACT, ORIGIN, DIR, 3, .35, 1);
        assertTrue(maxY(hit) < ORIGIN.y + 1.5);
        for (var q : hit.quads)
            assertTrue(EYE.add(q.a().x(), q.a().y(), q.a().z()).distanceTo(ORIGIN) < 1.5);
    }
}
