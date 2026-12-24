package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientRegions;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;
import static org.junit.Assert.*;

public class ProjectilePresentationTest {
    @Test public void meshAndTrailNeverRewindOrMoveTwiceWhenThePartialTickDrops() {
        var east = new Vec3(1, 0, 0);
        for (boolean locked : List.of(false, true)) {
            var flight = new SkeletonVisuals.LockTrail(Vec3.ZERO, east);
            Vec3 target = locked ? east.scale(8) : null;
            assertEquals(3.5, flight.advance(1.75, 2, target).x, 1e-8);
            assertEquals(3.5, flight.advance(1.64, 2, target).x, 1e-8);
            assertEquals(3.5, flight.advance(1.75, 2, target).x, 1e-8);
            assertEquals(4, flight.advance(2, 2, target).x, 1e-8);
            assertEquals(locked ? 8 : 10, flight.advance(5, 2, target).x, 1e-8);
        }
    }

    @Test public void aLateLockSteersFromTheCurrentPositionAndIndependentShotsKeepTheirOwnClock() {
        var east = new Vec3(1, 0, 0);
        var first = new SkeletonVisuals.LockTrail(Vec3.ZERO, east);
        var second = new SkeletonVisuals.LockTrail(Vec3.ZERO, east);
        first.advance(2, 2, null);
        assertEquals(new Vec3(4, 0, 1), first.advance(2.5, 2, new Vec3(4, 0, 6)));
        assertEquals(new Vec3(4, 0, 2), first.advance(3, 2, null));
        assertEquals(new Vec3(.5, 0, 0), second.advance(.25, 2, null));
    }

    private static JsonObject read(String path) throws IOException {
        try (var in = ProjectilePresentationTest.class.getResourceAsStream("/data/mobarena/" + path + ".json")) {
            assertNotNull(path, in);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test public void everyAuthoredMissileNeedsAnActiveFlightEvenIfTheCasterIsStillAnimating() throws IOException {
        int count = 0;
        var roster = read("mobarena/catalog/default").getAsJsonObject("professions");
        assertTrue(roster.size() >= 52);
        for (String hero : roster.keySet()) {
            var skills = read("mobarena/professions/" + hero).getAsJsonObject("skills");
            for (String id : skills.keySet()) {
                var area = skills.getAsJsonObject(id).getAsJsonObject("area");
                if (area == null || !area.has("anchor") ||
                        !List.of("path","projectile").contains(area.get("anchor").getAsString())) continue;
                count++;
                String msg = hero + "/" + id;
                assertTrue(msg, ProjectilePresentation.flight(Wire.CUE_FIELD_START, area, false));
                assertFalse(msg, ProjectilePresentation.flight(Wire.CUE_FIELD_START, area, true));
                for (int phase : new int[]{Wire.CUE_WINDUP, Wire.CUE_CAST, Wire.CUE_IMPACT, Wire.CUE_CANCEL, Wire.CUE_FIELD_END})
                    assertFalse(msg, ProjectilePresentation.flight(phase, area, false));
                // Before tracking, while sampled, after collision, and after a very short lost sample.
                for (boolean live : List.of(false, true)) for (boolean released : List.of(false, true)) {
                    assertTrue(msg, ProjectilePresentation.suppressCast(Wire.CUE_CAST, 1, area, live, released));
                    assertFalse(msg, ProjectilePresentation.suppressCast(Wire.CUE_CAST, Wire.CUE_TERMINAL, area, live, released));
                    assertFalse(msg, ProjectilePresentation.suppressCast(Wire.CUE_IMPACT, 0, area, live, released));
                }
            }
        }
        assertTrue(count >= 13);
    }

    @Test public void runtimePelletsAndShellsKeepTheirSeparateFlightsButNeverRecreateThemFromACast() {
        var area = new JsonObject();
        area.addProperty("anchor", "fixed");
        assertFalse(ProjectilePresentation.flight(Wire.CUE_FIELD_START, area, false));
        assertFalse(ProjectilePresentation.suppressCast(Wire.CUE_CAST, 0, area, false, false));
        assertTrue(ProjectilePresentation.suppressCast(Wire.CUE_CAST, 0, area, false, true));
        area.addProperty("_regionProjectile", true);
        assertTrue(ProjectilePresentation.flight(Wire.CUE_FIELD_START, area, false));
        assertTrue(ProjectilePresentation.flight(Wire.CUE_PROJECTILE, new JsonObject(), false));
        assertFalse(ProjectilePresentation.flight(Wire.CUE_CAST, area, false));
        assertFalse(ProjectilePresentation.flight(Wire.CUE_IMPACT, area, false));
    }

    @Test public void neitherTheWindupNorTheLateRecoveryAddsAGhostRocketOrSmokeCanister() throws IOException {
        var skills = read("mobarena/professions/pillager").getAsJsonObject("skills");
        Vec3 point = new Vec3(100, 65, 200), direction = new Vec3(1, 0, 0);
        for (String id : List.of("powder_bolt", "smokescreen")) {
            var def = skills.getAsJsonObject(id);
            var sample = new ClientRegions.Sample(2, 9, "pillager", id, -1, point, direction, 2, 7, def);
            for (boolean live : List.of(true, false)) for (int phase : new int[]{Wire.CUE_WINDUP, Wire.CUE_CAST}) {
                boolean windup = phase == Wire.CUE_WINDUP;
                var mesh = new GpuSkillFx.Geometry(point.add(0, 14, -7));
                Page3HeroVisuals.draw(mesh, "pillager", id, sample.area(), phase, windup, point, direction,
                        null, windup ? 1 : 8, .8, 1, live ? sample : null, 0, 9, 0);
                assertTrue(id, mesh.quads.isEmpty());
            }
        }
    }
}
