package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.movement.MotionCurve;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class ArcherRedesignTest {
    private static final Vec3 AT = new Vec3(289, 93, -16);
    private static final Vec3 EYE = AT.add(0, 17, 7);
    private static final Vec3 DIR = new Vec3(.6, 0, -.8);
    private static final Vec3 SIDE = HeroVfxPrimitives.rightOf(DIR);

    private static JsonObject skill(String hero, String key) throws IOException {
        try (var in = ArcherRedesignTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/professions/" + hero + ".json")) {
            assertNotNull(in);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject()
                    .getAsJsonObject("skills").getAsJsonObject(key);
        }
    }

    private static GpuSkillFx.Geometry field(String hero, String key, JsonObject area, double age, boolean warning) {
        var g = new GpuSkillFx.Geometry(EYE);
        if (hero.equals("stray")) Page4HeroVisuals.draw(g, hero, key, area, Wire.CUE_FIELD_START, warning, AT,
                DIR, null, age, .5, 1, null, 0, -1, 1, 0);
        else ExpansionVisualsA.draw(g, hero, key, area, Wire.CUE_FIELD_START, warning, AT,
                DIR, null, age, .5, 1, null, 0, -1, 1, 0);
        return g;
    }

    private static GpuSkillFx.Geometry event(String id, double data, double age, int budget) {
        var g = new GpuSkillFx.Geometry(EYE);
        g.limit = budget;
        SignatureVisuals.draw(g, "visual:v19_" + id, AT, new Vec3(data, 0, 0), age, .35);
        return g;
    }

    private static double extent(GpuSkillFx.Geometry g, Vec3 axis) {
        double extent = 0;
        for (var q : g.quads) for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
            var point = EYE.add(v.x(), v.y(), v.z()).subtract(AT);
            assertTrue(Double.isFinite(point.lengthSqr()));
            extent = Math.max(extent, axis == null ? point.horizontalDistance() : point.dot(axis));
        }
        return extent;
    }

    @Test public void clippedSkateDoesNotProjectTheOldConeThroughWalls() throws IOException {
        var ability = skill("stray", "snowshoe");
        double radius = ability.getAsJsonObject("motionEffect").get("radius").getAsDouble();
        double full = MotionCurve.dashDistance(ability.getAsJsonArray("effects").get(0)
                .getAsJsonObject().get("amount").getAsDouble());
        for (double allowed : new double[]{.8, 1.97, full}) {
            var g = new GpuSkillFx.Geometry(EYE);
            Page4HeroVisuals.iceSkate(g, AT, AT.add(DIR.scale(allowed)), DIR, radius, full, 5, 1);
            assertEquals(allowed, extent(g, DIR), .09);
            assertEquals(radius, extent(g, SIDE), .04);
            assertEquals(radius, extent(g, SIDE.scale(-1)), .04);
            assertTrue(extent(g, new Vec3(0, 1, 0)) < .46);
        }
    }

    @Test public void snowstormKeepsCentreReadableAndPulsesOnAllFiveDamageBeats() throws IOException {
        var area = skill("stray", "thaw").getAsJsonObject("area");
        int every = area.get("every").getAsInt();
        int active = area.get("duration").getAsInt() - area.get("delay").getAsInt();
        int hits = 0;
        for (int i = 0; i < active; i += every) {
            var peak = field("stray", "thaw", area, i, false);
            var ebb = field("stray", "thaw", area, i + every * .5, false);
            assertTrue(peak.quads.size() >= ebb.quads.size() + 60);
            assertEquals(area.get("radius").getAsDouble(), extent(peak, null), .05);
            assertTrue(extent(peak, new Vec3(0, 1, 0)) < 2.5);
            ++hits;
        }
        assertEquals(5, hits);
    }

    @Test public void boggedSporeConeStartsAtTheEndOfTheLinearChannel() throws IOException {
        var area = skill("bogged", "q").getAsJsonObject("area");
        assertEquals("line_fan", area.get("shape").getAsString());
        for (double fan : new double[]{area.get("endLength").getAsDouble(), 2.5}) {
            area.addProperty("endLength", fan);
            double width = Math.sin(Math.toRadians(area.get("endAngle").getAsDouble() * .5)) * fan;
            for (boolean warning : List.of(true, false)) {
                var g = field("bogged", "q", area, 1, warning);
                assertEquals(area.get("length").getAsDouble() + fan, extent(g, DIR), .075);
                assertEquals(width, extent(g, SIDE), .085);
                assertEquals(width, extent(g, SIDE.scale(-1)), .085);
            }
        }
    }

    @Test public void trapIsOnlyVisibleViaPrivateEventThenExpandsToDamageRadius() throws IOException {
        var ability = skill("bogged", "w");
        assertTrue(field("bogged", "w", ability.getAsJsonObject("area"), 1, false).quads.isEmpty());
        assertEquals(1.8, extent(event("spore", 1.8, 140, 512), null), .03);
        double radius = ability.getAsJsonArray("effects").get(0).getAsJsonObject().get("radius").getAsDouble();
        assertEquals(radius, extent(event("spore_blast", radius, 5, 512), null), .04);
        assertTrue(event("expunge", 4, 2, 512).quads.size() > event("expunge", 3, 2, 512).quads.size() + 36);
    }

    @Test public void sunlightFollowsResolvedChargeAndQuicksandRemainsAroundTakeoff() throws IOException {
        var area = skill("parched", "q").getAsJsonObject("area");
        for (String param : List.of("minLength", "maxLength")) {
            double length = area.getAsJsonObject("chargeGeometry").get(param).getAsDouble();
            area.addProperty("length", length);
            var g = field("parched", "q", area, 2.2, false);
            assertEquals(length, extent(g, DIR), .04);
            assertEquals(area.get("radius").getAsDouble(), extent(g, SIDE), .05);
        }
        var pit = skill("parched", "e").getAsJsonObject("area");
        assertEquals(pit.get("radius").getAsDouble(), extent(field("parched", "e", pit, 2, false), null), .05);
    }

    @Test public void signatureMeshesAreFiniteAndRespectSharedFrameBudget() {
        var ids = Map.of("spore", 1.8, "spore_blast", 2.8, "expunge", 4., "miasma", 4.4,
                "lens", 3., "flare", 3., "shatter", 0.);
        for (var e : ids.entrySet()) {
            var retired = new GpuSkillFx.Geometry(EYE);
            SignatureVisuals.draw(retired, "visual:v19_" + e.getKey(), AT, new Vec3(e.getValue(), 0, 0), 12, 1);
            assertTrue(retired.quads.isEmpty());
            for (double age : new double[]{0, 3.5, 10}) {
                var g = event(e.getKey(), e.getValue(), age, 512);
                assertTrue(e.getKey(), g.quads.size() >= 18 && g.quads.size() < 300);
                assertTrue(extent(g, null) < 4.5);
                for (int budget : new int[]{0, 1, 11, 29})
                    assertTrue(event(e.getKey(), e.getValue(), age, budget).quads.size() <= budget);
            }
        }
    }
}
