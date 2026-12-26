package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Random;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class SkillVfxGeometryTest {
    private static final Vec3 AT = new Vec3(11, 64, -5);
    private static final Vec3 AIM = new Vec3(.6, 0, .8);

    private static JsonObject area(String id) throws IOException {
        String[] parts = id.split("/");
        String file = "/data/mobarena/mobarena/professions/" + parts[0] + ".json";
        try (var input = SkillVfxGeometryTest.class.getResourceAsStream(file)) {
            assertNotNull(file, input);
            return JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject()
                    .getAsJsonObject("skills").getAsJsonObject(parts[1]).getAsJsonObject("area");
        }
    }

    @Test public void fieldUsesResolvedDimensionsButEachVictimGetsOnlyLocalSparks() throws IOException {
        Random rng = new Random(17);
        for (String id : List.of("magma_cube/vent", "magma_cube/splash", "magma_cube/spring",
                "mutant_zombie/lunge", "iron_golem/uppercut", "killer_rabbit/roll",
                "cave_spider/pinch", "charged_creeper/sky_splitter", "bogged/mire_flask", "bee/dust", "blaze/salvo",
                "vex/e", "evoker/e", "hoglin/r", "skeleton_horse_rider/edge", "wither_skeleton/edge")) {
            JsonObject area = area(id);
            Vec3 forward = SkillShapeGeometry.footprintHeading(area, AIM);
            Vec3 side = new Vec3(-forward.z, 0, forward.x);
            boolean hasDistantSample = false;
            for (int i = 0; i < 80; i++) {
                Vec3 point = HeroVfxParticles.Footprint.point(area, Wire.CUE_FIELD_START, AT, forward, side, rng);
                assertTrue(id, PlanarGeometry.inside(area, AT, AT, AIM, point, 0));
                hasDistantSample |= point.distanceTo(AT) > 1;
                Vec3 spark = HeroVfxParticles.Footprint.point(area, Wire.CUE_IMPACT, point, forward, side, rng);
                assertTrue(id, spark.distanceTo(point) <= .38);
                Vec3 socket = HeroVfxParticles.Footprint.point(area, Wire.CUE_CAST, AT, forward, side, rng);
                assertTrue(id, socket.distanceTo(AT) <= .38);
            }
            assertTrue(id, hasDistantSample);
        }
    }

    @Test public void magmaSplashMarksTheCastersFeetBehindTheForwardOval() throws IOException {
        var area = area("magma_cube/splash");
        double reach = area.get("startSweepRadius").getAsDouble();
        Vec3 center = SkillShapeGeometry.fixedCenter(area, AT, AIM);
        var g = new GpuSkillFx.Geometry(AT.add(0, 10, 0));
        Page2HeroVisuals.draw(g, "magma_cube", "splash", area, Wire.CUE_FIELD_START, false,
                center, AIM, null, 4, .1, 1, null, 0, 0);
        assertTrue(g.quads.stream().anyMatch(q -> Math.abs(q.b().x() * AIM.x + q.b().z() * AIM.z + reach) < .01));
        var rng = new Random(17);
        boolean behind = false;
        for (int i = 0; i < 128; i++) {
            var p = HeroVfxParticles.Footprint.point(area, Wire.CUE_FIELD_START, center, AIM,
                    HeroVfxPrimitives.rightOf(AIM), rng);
            assertTrue(PlanarGeometry.inside(area, center, center, AIM, p, 0));
            behind |= p.subtract(AT).dot(AIM) < -.25;
        }
        assertTrue(behind);
    }

    @Test public void ventKeepsItsBoundaryFromTheWarningThroughTheLastContactTick() throws IOException {
        JsonObject live = area("magma_cube/vent");
        JsonObject shortCast = live.deepCopy();
        shortCast.addProperty("length", 2.25);
        shortCast.addProperty("radius", .55);
        shortCast.addProperty("width", 1.1);
        assertTrue(Page2HeroVisuals.ownsGround("magma_cube", "vent"));
        assertTrue(SkillEnvironmentFx.waitsForField("magma_cube", "vent"));
        for (JsonObject area : List.of(live, shortCast)) {
            double length = area.get("length").getAsDouble(), halfWidth = area.get("radius").getAsDouble();
            double lifetime = area.get("duration").getAsDouble() - area.get("delay").getAsDouble();
            for (double age : new double[]{-1, 0, lifetime / 2, lifetime - .1}) {
                var g = new GpuSkillFx.Geometry(AT.add(0, 10, 0));
                Page2HeroVisuals.draw(g, "magma_cube", "vent", area, Wire.CUE_FIELD_START, age < 0,
                        AT, AIM, null, Math.max(0, age), Math.max(0, age / lifetime), 1, null, 0, 0);
                // Organic lava filaments stay bounded inside the corridor without flat 4-edge rectangular border highlights.
                assertFalse("vent should render organic lava geometry", g.quads.isEmpty());
                Vec3 right = new Vec3(AIM.z, 0, -AIM.x);
                double maxAlong = 0;
                for (var q : g.quads) {
                    Vec3 m = midpoint(g, q.a(), q.c()).subtract(AT);
                    double along = m.dot(AIM), across = Math.abs(m.dot(right));
                    maxAlong = Math.max(maxAlong, along);
                    assertTrue("vent vertex out of corridor width: " + across, across <= halfWidth + 0.35);
                    assertTrue("vent vertex out of corridor length: " + along, along >= -0.35 && along <= length + 0.35);
                }
                assertTrue("vent should span directional corridor length", maxAlong > length * 0.55);
                boolean risingHeat = g.quads.stream().anyMatch(q ->
                        midpoint(g, q.a(), q.b()).y > AT.y + .7 && (q.a().color() >>> 24) > 20);
                assertEquals(age >= 0, risingHeat);
            }
        }
    }

    @Test public void ventCastDoesNotDuplicateTheFieldAndItsTailLeavesOnlyDimEmbers() throws IOException {
        JsonObject area = area("magma_cube/vent");
        var g = new GpuSkillFx.Geometry(AT.add(0, 10, 0));
        Page2HeroVisuals.draw(g, "magma_cube", "vent", area, Wire.CUE_CAST, false,
                AT, AIM, null, 0, 0, 1, null, 0, 0);
        assertTrue(g.quads.isEmpty());
        double lifetime = area.get("duration").getAsDouble() - area.get("delay").getAsDouble();
        Page2HeroVisuals.residue(g, "magma_cube", "vent", area, AT, AIM, null, lifetime + 1, 1, 1, 0, 0);
        assertFalse(g.quads.isEmpty());
        for (var q : g.quads) {
            assertTrue((q.a().color() >>> 24) < 100);
            assertTrue(midpoint(g, q.a(), q.b()).distanceTo(midpoint(g, q.c(), q.d())) < 1);
        }
    }

    private static boolean hasLine(GpuSkillFx.Geometry g, Vec3 start, Vec3 end) {
        return g.quads.stream().anyMatch(q -> (q.a().color() >>> 24) > 128
                && midpoint(g, q.a(), q.b()).subtract(start).horizontalDistance() < 1e-5
                && midpoint(g, q.c(), q.d()).subtract(end).horizontalDistance() < 1e-5);
    }

    @Test public void mainSlimeSlamHighlightsTheCenterWithoutAnExtraDamageRing() throws IOException {
        JsonObject area = area("slime/quiver");
        double radius = area.get("radius").getAsDouble();
        for (boolean warning : new boolean[]{false, true}) {
            var g = new GpuSkillFx.Geometry(AT.add(0, 10, 0));
            Page4HeroVisuals.draw(g, "slime", "quiver", area, warning ? Wire.CUE_WINDUP : Wire.CUE_FIELD_START,
                    warning, AT, AIM, null, 1, .5, 1, null, 0, -1, 1, 0);
            assertTrue(g.quads.stream().anyMatch(q ->
                    midpoint(g, q.a(), q.d()).subtract(AT).horizontalDistance() < 1e-5
                            && Math.abs(Math.hypot(q.b().x(), q.b().z()) - radius) < 1e-5
                            && (q.a().color() >>> 24) > 0 && (q.b().color() >>> 24) == 0));
        }
    }

    private static Vec3 midpoint(GpuSkillFx.Geometry g, GpuSkillFx.Vertex a, GpuSkillFx.Vertex b) {
        return g.eye.add((a.x() + b.x()) * .5, (a.y() + b.y()) * .5, (a.z() + b.z()) * .5);
    }

    @Test public void witherDashLeavesItsShockRingAtTheLandingOnly() throws IOException {
        JsonObject area = area("wither_skeleton/scabbard");
        assertTrue(SkillEnvironmentFx.waitsForField("magma_cube", "spring"));
        assertEquals(5, Page4HeroVisuals.landingTail("wither_skeleton", "scabbard"));
        dev.mobarena.fullmod.vfx.core.VfxManager.getInstance().clear();
        dev.mobarena.fullmod.vfx.presets.WitherSkeletonVfx.clear();
        var g = new GpuSkillFx.Geometry(AT.add(0, 9, 0));
        Page4HeroVisuals.draw(g, "wither_skeleton", "scabbard", area, Wire.CUE_CAST, false, AT,
                AIM, null, 2, 0.4, 1, null, 0, -1, 1, 0);
        assertTrue(g.quads.isEmpty());
        assertEquals(0, dev.mobarena.fullmod.vfx.core.VfxManager.getInstance().activeCount());
        Vec3 landing = AT.add(AIM.scale(1.3));
        Page4HeroVisuals.draw(g, "wither_skeleton", "scabbard", area, Wire.CUE_FIELD_START, false, landing,
                AIM, null, 2, 0.4, 1, null, 0, -1, 1, 0);
        assertFalse("Landing ember sparks must emit within 0.25s", g.quads.isEmpty());
        assertEquals("Landing sharp molten shockwave ring must spawn in VfxManager",
                1, dev.mobarena.fullmod.vfx.core.VfxManager.getInstance().activeCount());
        for (var q : g.quads) {
            Vec3 p = midpoint(g, q.a(), q.b()).subtract(landing);
            assertTrue("Landing ember sparks must stay near landing spot", p.horizontalDistance() <= area.get("radius").getAsDouble() * 2.1);
            assertTrue("Landing ember sparks must be above ground", p.y > 0.0);
        }
    }
}
