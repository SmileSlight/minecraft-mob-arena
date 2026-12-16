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

public class SpiderJockeyWebGeometryTest {
    private static final Vec3 START = new Vec3(24, 65, 14);

    private static GpuSkillFx.Geometry draw(JsonObject area, int phase, double age) {
        var g = new GpuSkillFx.Geometry(START.add(0, 9, 0));
        Page4HeroVisuals.draw(g, "spider_jockey", "draw", area, phase, phase == Wire.CUE_WINDUP,
                START, new Vec3(.6, 0, .8), null, age, .5, 1, null, 0, -1, 27, 0);
        return g;
    }

    @Test public void onlyTheTakeoffRegionOwnsTheWebWhileImpactsStaySmall() throws IOException {
        JsonObject area;
        try (var file = getClass().getResourceAsStream("/data/mobarena/mobarena/professions/spider_jockey.json")) {
            assertNotNull(file);
            area = JsonParser.parseReader(new InputStreamReader(file, StandardCharsets.UTF_8)).getAsJsonObject()
                    .getAsJsonObject("skills").getAsJsonObject("draw").getAsJsonObject("area");
        }
        assertEquals("radial_web", area.get("previewPattern").getAsString());
        assertFalse(draw(area, Wire.CUE_WINDUP, 1).quads.isEmpty());
        assertTrue(draw(area, Wire.CUE_CAST, 0).quads.isEmpty());
        double radius = area.get("radius").getAsDouble();
        double duration = area.get("duration").getAsDouble();
        for (double age : new double[]{0, 4, 9, 20, duration - 1}) {
            var field = draw(area, Wire.CUE_FIELD_START, age);
            assertTrue(field.quads.size() < 150);
            double farthest = extent(field);
            assertEquals(radius, farthest, .06);
        }
        assertTrue(draw(area, Wire.CUE_FIELD_START, duration).quads.isEmpty());
        double impact = extent(draw(area, Wire.CUE_IMPACT, 1));
        assertTrue(impact > 0 && impact < 1);
    }

    private static double extent(GpuSkillFx.Geometry g) {
        double radius = 0;
        for (var quad : g.quads) for (var p : List.of(quad.a(), quad.b(), quad.c(), quad.d()))
            radius = Math.max(radius, Math.hypot(p.x(), p.z()));
        return radius;
    }
}
