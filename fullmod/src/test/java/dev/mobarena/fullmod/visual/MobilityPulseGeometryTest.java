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

public class MobilityPulseGeometryTest {
    private static final Vec3 AT = new Vec3(17.25, 64, -3.5);
    private static final Vec3 AIM = new Vec3(.6, 0, .8);
    private static final String PHANTOM = "phantom/climb", PEARL = "piglin/bargain_pearl", BRUTE = "piglin_brute/stride";

    private static JsonObject effect(String id) throws IOException {
        String[] parts = id.split("/");
        String path = "/data/mobarena/mobarena/professions/" + parts[0] + ".json";
        try (var input = MobilityPulseGeometryTest.class.getResourceAsStream(path)) {
            assertNotNull(path, input);
            return JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject()
                    .getAsJsonObject("skills").getAsJsonObject(parts[1]).getAsJsonObject("motionEffect");
        }
    }

    private static GpuSkillFx.Geometry draw(String id, JsonObject spec, double age, int flags) {
        String[] parts = id.split("/");
        var g = new GpuSkillFx.Geometry(AT.add(0, 12, 0));
        // A visible pulse must be drawable even with the caster out of sight.
        Page3HeroVisuals.draw(g, parts[0], parts[1], spec, Wire.CUE_IMPACT, false, AT, AIM, null,
                age, .5, 1, null, flags, 0);
        return g;
    }

    private static double radius(GpuSkillFx.Geometry g) {
        double max = 0;
        for (var q : g.quads) for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
            assertTrue(Float.isFinite(v.y()));
            max = Math.max(max, Math.hypot(v.x(), v.z()));
        }
        return max;
    }

    @Test public void terminalCueUsesTheConfiguredCenterAndPerimeterButVictimSparksStayLocal() throws IOException {
        for (String id : List.of(PHANTOM, PEARL, BRUTE)) {
            var spec = effect(id);
            double r = spec.get("radius").getAsDouble();
            assertEquals(id, r, radius(draw(id, spec, 0, Wire.CUE_TERMINAL)), .08);
            assertTrue(id, radius(draw(id, spec, 2, 0)) < .85);
            spec.addProperty("radius", r + .6);
            assertEquals(id, r + .6, radius(draw(id, spec, 0, Wire.CUE_TERMINAL)), .08);
        }
    }

    @Test public void pearlAndNightPlumesStayTelegraphedUntilTheirOwnReleaseTick() throws IOException {
        for (String id : List.of(PHANTOM, PEARL)) {
            var spec = effect(id);
            double release = spec.get("delay").getAsDouble();
            assertEquals(id.equals(PEARL) ? 10 : 4, release, 0);
            var warning = draw(id, spec, release - .01, Wire.CUE_TERMINAL);
            var released = draw(id, spec, release, Wire.CUE_TERMINAL);
            assertEquals(spec.get("radius").getAsDouble(), radius(warning), .08);
            assertNotEquals(warning.quads.size(), released.quads.size());
            spec.addProperty("delay", release + 2);
            assertEquals(warning.quads.size(), draw(id, spec, release, Wire.CUE_TERMINAL).quads.size());
        }
    }

    @Test public void everyStageIsFiniteAndBoundedAndRetiresAfterItsTail() throws IOException {
        for (String id : List.of(PHANTOM, PEARL, BRUTE)) {
            var spec = effect(id);
            double end = spec.get("delay").getAsDouble() + spec.get("tail").getAsDouble();
            double r = spec.get("radius").getAsDouble();
            for (double age = 0; age < end; age += .25) {
                var g = draw(id, spec, age, Wire.CUE_TERMINAL);
                assertFalse(id, g.quads.isEmpty());
                assertTrue(id, g.quads.size() <= 120);
                assertTrue(id, radius(g) < r + .12);
            }
            assertTrue(draw(id, spec, end, Wire.CUE_TERMINAL).quads.isEmpty());
        }
    }
}
