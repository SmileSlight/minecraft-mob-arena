package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class MagmaSplashGeometryTest {
    private static JsonObject skill(String hero, String id) throws IOException {
        String path = "/data/mobarena/mobarena/professions/" + hero + ".json";
        try (var stream = MagmaSplashGeometryTest.class.getResourceAsStream(path)) {
            assertNotNull(path, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("skills").getAsJsonObject(id);
        }
    }

    @Test public void bothPulsesUseOneCenterFromFeetToFivePointTwo() throws IOException {
        JsonObject splash = skill("magma_cube", "splash");
        JsonObject area = SkillShapeGeometry.resolveArea(splash, 1);
        Vec3 base = new Vec3(7, 64.35, -12);
        for (Vec3 heading : new Vec3[]{new Vec3(0, 0, 1), new Vec3(-1, 0, 0), new Vec3(3, -12, 4)}) {
            Vec3 flat = heading.multiply(1, 0, 1).normalize();
            Vec3 side = new Vec3(flat.z, 0, -flat.x);
            Vec3 center = SkillShapeGeometry.fixedCenter(area, base, heading);
            assertEquals(0, center.distanceTo(base.add(flat.scale(2.6))), 1e-8);
            for (double along : new double[]{0, 2.6, 5.2})
                assertTrue(PlanarGeometry.inside(area, center, center, heading, base.add(flat.scale(along)), 0));
            assertTrue(PlanarGeometry.inside(area, center, center, heading, base.add(flat.scale(-1.7)), .8));
            for (double along : new double[]{-1.71, 5.21})
                assertFalse(PlanarGeometry.inside(area, center, center, heading, base.add(flat.scale(along)), .8));
            for (double sign : new double[]{-1, 1}) {
                assertTrue(PlanarGeometry.inside(area, center, center, heading, center.add(side.scale(sign * 1.5)), 0));
                assertFalse(PlanarGeometry.inside(area, center, center, heading, center.add(side.scale(sign * 1.51)), .8));
            }
            var passive = skill("magma_cube", splash.get("linkedPassive").getAsString()).getAsJsonObject("area");
            assertEquals(center, SkillShapeGeometry.fixedCenter(passive, center, heading));
        }
        assertEquals(5.2, MatchBotCombat.reach(splash, 9), 1e-8);
        splash.getAsJsonObject("area").addProperty("forwardOffset", 1.4);
        assertEquals(4, MatchBotCombat.reach(splash, 9), 1e-8);
    }

    @Test public void lockedSilverfishEllipseKeepsItsTargetCenter() throws IOException {
        JsonObject fault = skill("silverfish", "fault");
        JsonObject area = SkillShapeGeometry.resolveArea(fault, 1);
        Vec3 target = new Vec3(3, 64, 5), heading = new Vec3(1, 0, 0);
        assertEquals(target, SkillShapeGeometry.fixedCenter(area, target, heading));
        assertTrue(PlanarGeometry.inside(area, target, target, heading, target.add(-6, 0, 0), 0));
        assertTrue(PlanarGeometry.inside(area, target, target, heading, target.add(6, 0, 0), 0));
        assertEquals(9, MatchBotCombat.reach(fault, 3), 1e-8);
    }
}
