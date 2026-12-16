package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ShieldFit;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class WingMobilityVisualTest {
    private static final Vec3 ORIGIN = new Vec3(11, 65, -4);
    private static final Vec3 EYE = ORIGIN.add(4, 13, 0);
    private static final Vec3 FWD = new Vec3(.6, 0, .8);
    private static final Vec3 SIDE = HeroVfxPrimitives.rightOf(FWD);

    private static JsonObject definition(String hero, String skill) throws IOException {
        try (var stream = WingMobilityVisualTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/professions/" + hero + ".json")) {
            assertNotNull(stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("skills").getAsJsonObject(skill);
        }
    }

    private static Vec3 vertex(GpuSkillFx.Vertex v) {
        return EYE.add(v.x(), v.y(), v.z());
    }

    @Test public void shieldsFitLongAndTiltedBodiesWithoutFillingTheFirstPersonView() {
        var fit = new ShieldFit.Envelope(ORIGIN, new Vec3(.83, 0, 0), new Vec3(0, .8, .6), new Vec3(0, -1.8, 2.4));
        for (double progress : new double[]{.02, .33, .67, .94}) {
            var self = new GpuSkillFx.Geometry(EYE);
            var ally = new GpuSkillFx.Geometry(EYE);
            var inside = new GpuSkillFx.Geometry(ORIGIN);
            WingMobilityVisuals.waxWard(self, fit, false, progress, 1);
            WingMobilityVisuals.waxWard(ally, fit, true, progress, 1);
            WingMobilityVisuals.waxWard(inside, fit, true, progress, 1);
            assertTrue(inside.quads.isEmpty());
            assertFalse(self.quads.isEmpty());
            assertTrue(ally.quads.size() > self.quads.size());
            for (var q : ally.quads) for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
                double depth = ShieldSurface.local(fit, vertex(v).subtract(ORIGIN)).length();
                assertTrue(depth >= 1 && depth <= 1.26);
            }
        }
    }

    @Test public void wingbeatStartsWithTheTrueLandingRadiusAndOnlyScattersWaxOnArrival() throws IOException {
        JsonObject area = definition("bee", "wingbeat").getAsJsonObject("area");
        double radius = area.get("radius").getAsDouble();
        var warning = new GpuSkillFx.Geometry(EYE);
        var landed = new GpuSkillFx.Geometry(EYE);
        Page1HeroVisuals.draw(warning, "bee", "wingbeat", area, Wire.CUE_FIELD_START, true,
                ORIGIN, FWD, null, 2, .33, 1, null, 0, 0);
        Page1HeroVisuals.draw(landed, "bee", "wingbeat", area, Wire.CUE_FIELD_START, false,
                ORIGIN, FWD, null, 2, .2, 1, null, 0, 0);
        assertFalse(warning.quads.isEmpty());
        assertTrue(landed.quads.size() > warning.quads.size());
        for (var g : List.of(warning, landed)) {
            double farthest = 0;
            for (var q : g.quads) for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
                farthest = Math.max(farthest, vertex(v).subtract(ORIGIN).horizontalDistance());
            }
            assertEquals(radius, farthest, .001);
        }
        var hidden = new GpuSkillFx.Geometry(EYE);
        Page1HeroVisuals.draw(hidden, "bee", "wingbeat", area, Wire.CUE_IMPACT, false,
                ORIGIN, FWD, null, 1, .1, 1, null, Wire.CUE_TERMINAL, 0);
        assertTrue(hidden.quads.isEmpty());
    }

    @Test public void crystalSeamsStopAtTheWallAndStayInsideThePhysicalDashWidth() throws IOException {
        JsonObject skill = definition("ender_dragon", "sweep");
        double range = WingMobilityVisuals.sweepRange(skill);
        double radius = skill.getAsJsonObject("motionEffect").get("radius").getAsDouble();
        assertEquals(4.5, range, .001);
        for (double distance : new double[]{0, .26, 1.1, range}) {
            var g = new GpuSkillFx.Geometry(EYE);
            WingMobilityVisuals.sweepWake(g, ORIGIN, FWD, SIDE, distance, radius, 3, 1);
            assertEquals(distance == 0, g.quads.isEmpty());
            double end = 0;
            for (var q : g.quads) for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
                Vec3 delta = vertex(v).subtract(ORIGIN);
                assertTrue(delta.dot(FWD) >= -.001);
                assertTrue(Math.abs(delta.dot(SIDE)) <= radius + .001);
                end = Math.max(end, delta.dot(FWD));
            }
            assertEquals(distance, end, .001);
        }
    }

    @Test public void markAndFractureHaveDistinctConfirmedFeedbackWithinTheDrawBudget() {
        int last = 0;
        for (int flags : new int[]{Wire.CUE_EMPOWERED, Wire.CUE_TERMINAL, Wire.CUE_TERMINAL | Wire.CUE_EMPOWERED}) {
            var g = new GpuSkillFx.Geometry(EYE);
            Page1HeroVisuals.draw(g, "ender_dragon", "sweep", new JsonObject(), Wire.CUE_IMPACT,
                    false, ORIGIN, FWD, null, 1, .1, 1, null, flags, 0);
            if ((flags & Wire.CUE_TERMINAL) == 0) assertTrue(g.quads.isEmpty());
            else assertTrue(g.quads.size() > last);
            last = g.quads.size();
        }
        var budget = new GpuSkillFx.Geometry(EYE);
        budget.limit = 3;
        WingMobilityVisuals.sweepWake(budget, ORIGIN, FWD, SIDE, 2, 1.3, 3, 1);
        assertEquals(3, budget.quads.size());
    }
}
