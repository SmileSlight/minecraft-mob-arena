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

public final class VexPhaseCutVisualTest {
    private static JsonObject cross() throws IOException {
        try (var in = VexPhaseCutVisualTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/professions/vex.json")) {
            assertNotNull(in);
            var hero = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            return hero.getAsJsonObject("skills").getAsJsonObject("e").getAsJsonObject("area");
        }
    }

    private static int quadCount(JsonObject area, int phase, int flags, int budget) {
        var geometry = new GpuSkillFx.Geometry(new Vec3(0, 12, 8));
        geometry.limit = budget;
        ExpansionVisualsA.draw(geometry, "vex", "e", area, phase, false, Vec3.ZERO, new Vec3(0, 0, 1), null,
                2.25, .22, 1, null, flags, -1, 10, 0);
        assertTrue(geometry.quads.size() <= budget);
        for (var q : geometry.quads) for (var v : List.of(q.a(), q.b(), q.c(), q.d()))
            assertTrue(Float.isFinite(v.x()) && Float.isFinite(v.y()) && Float.isFinite(v.z()));
        return geometry.quads.size();
    }

    @Test public void secondBladeRequiresTheConfirmedCostAndSurvivesAnUnseenReleaseFrame() throws IOException {
        var area = cross();
        var paid = area.deepCopy();
        paid.addProperty("_consumedBuff", "ethereal");
        for (int phase : List.of(Wire.CUE_FIELD_START, Wire.CUE_FIELD_END)) {
            int steel = quadCount(area, phase, 0, 512);
            int both = quadCount(area, phase, Wire.CUE_CONSUMED, 512);
            assertTrue(steel > 0 && both > steel && both < 512);
            assertEquals(both, quadCount(paid, phase, 0, 512));
            for (int limit : List.of(0, 1, 10, 27)) quadCount(paid, phase, 0, limit);
        }
    }

    @Test public void bothStatesCoverAllFourDiagonalArmsAndLeaveCardinalGaps() throws IOException {
        var area = cross();
        assertTrue(area.get("diagonalCross").getAsBoolean());
        var eye = new Vec3(0, 12, 8);
        for (int flags : List.of(0, Wire.CUE_CONSUMED)) {
            var geometry = new GpuSkillFx.Geometry(eye);
            ExpansionVisualsA.draw(geometry, "vex", "e", area, Wire.CUE_FIELD_START, false, Vec3.ZERO,
                    new Vec3(0, 0, 1), null, 3.9, .45, 1, null, flags, -1, 10, 0);
            boolean[] tips = new boolean[4];
            for (var q : geometry.quads) for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
                Vec3 p = eye.add(v.x(), v.y(), v.z());
                assertTrue(Math.abs(Math.abs(p.x) - Math.abs(p.z)) < 1);
                if (p.horizontalDistance() > area.get("length").getAsDouble() - .1)
                    tips[(p.x > 0 ? 1 : 0) + (p.z > 0 ? 2 : 0)] = true;
            }
            for (boolean tip : tips) assertTrue(tip);
        }
    }
}
