package dev.mobarena.fullmod.vfx;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.vfx.mesh.CombatSurface;
import dev.mobarena.fullmod.vfx.presets.CombatFootprint;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class CombatFootprintTest {
    private static final double EPS = 1e-5;
    private static final Vec3 FEET = new Vec3(13, 65, -9);
    private static final Vec3 AIM = new Vec3(3, 7, 4);
    private static final Vec3 FORWARD = new Vec3(.6, 0, .8);

    private static JsonObject skill(String hero, String id) throws IOException {
        String path = "/data/mobarena/mobarena/professions/" + hero + ".json";
        try (var stream = CombatFootprintTest.class.getResourceAsStream(path)) {
            assertNotNull(path, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("skills").getAsJsonObject(id);
        }
    }

    private static void check(CombatFootprint part, String shape, Vec3 origin, double radius, double length) {
        assertEquals(shape, part.shape());
        assertEquals(0, origin.distanceTo(part.origin()), EPS);
        assertEquals(radius, part.radius(), EPS);
        assertEquals(length, part.length(), EPS);
    }

    @Test public void fixedLaunchHeightAndGroundTargetAreResolvedOnce() throws IOException {
        var salvo = skill("blaze", "salvo").getAsJsonObject("area");
        var line = CombatFootprint.resolve(salvo, FEET.add(0, 1.35, 0), AIM).getFirst();
        check(line, "line", FEET, .85, 10.5);
        var furnace = skill("blaze", "furnace").getAsJsonObject("area");
        check(CombatFootprint.resolve(furnace, FEET, AIM).getFirst(), "line", FEET, 1.45, 13.5);
        assertEquals(0, FORWARD.distanceTo(line.direction()), EPS);
        var ground = skill("blaze", "updraft").getAsJsonObject("area");
        ground.addProperty("originHeight", 1.35);
        check(CombatFootprint.resolve(ground, FEET, AIM).getFirst(), "round", FEET, 2.2, 2.2);
        var cone = CombatFootprint.resolve(skill("ghast", "updraft").getAsJsonObject("area"), FEET, AIM).getFirst();
        check(cone, "cone", FEET, 4.5, 4.5);
        assertEquals(84, cone.angle(), EPS);
        var slug = skill("parched", "ricochet_slug").getAsJsonObject("area");
        check(CombatFootprint.resolve(slug, FEET, AIM).getFirst(), "line", FEET, .55, 9.5);
        assertTrue(CombatFootprint.resolve(skill("blaze", "stoke").getAsJsonObject("area"), FEET, AIM).isEmpty());
        assertTrue(CombatFootprint.resolve(new JsonObject(), FEET, AIM).isEmpty());
    }

    @Test public void ellipseStaysAheadButStartContactRemainsAtCaster() throws IOException {
        var area = skill("magma_cube", "splash").getAsJsonObject("area");
        Vec3 center = SkillShapeGeometry.fixedCenter(area, FEET.add(0, .35, 0), AIM);
        var parts = CombatFootprint.resolve(area, center, AIM);
        assertEquals(2, parts.size());
        check(parts.getFirst(), "ellipse", FEET.add(FORWARD.scale(2.6)), 1.5, 2.6);
        check(parts.getLast(), "round", FEET, .9, .9);
    }

    @Test public void chargedJumpUsesAcceptedWidthAndLength() throws IOException {
        var jump = skill("magma_cube", "spring");
        for (double progress : new double[]{0, .5, 1}) {
            var area = SkillShapeGeometry.resolveArea(jump, .1 + progress * .9);
            check(CombatFootprint.resolve(area, FEET, AIM).getFirst(),
                    "line", FEET, 1.3 + .1 * progress, 4.5 + 9.5 * progress);
        }
    }

    @Test public void compoundAreasStayWithinPlanarServerTests() {
        for (String json : new String[]{
                "{\"shape\":\"cross\",\"length\":5,\"radius\":1,\"diagonalCross\":true}",
                "{\"shape\":\"box\",\"length\":7,\"width\":3}",
                "{\"shape\":\"ring\",\"radius\":5,\"innerRadius\":3,\"centerRadius\":1}",
                "{\"shape\":\"line_fan\",\"width\":2,\"length\":7,\"endSweepRadius\":2,\"startSweepRadius\":1}"
        }) {
            var area = JsonParser.parseString(json).getAsJsonObject();
            var parts = CombatFootprint.resolve(area, FEET, Vec3.ZERO);
            var first = parts.getFirst();
            switch (area.get("shape").getAsString()) {
                case "cross" -> {
                    assertEquals(2, parts.size());
                    assertEquals(Math.sqrt(.5), first.direction().x, EPS);
                    assertEquals(0, first.direction().dot(parts.getLast().direction()), EPS);
                }
                case "box" -> check(first, "box", FEET.add(0, 0, 3.5), 1.5, 3.5);
                case "ring" -> {
                    assertEquals(.6, first.innerRatio(), EPS);
                    check(parts.get(1), "round", FEET, 1, 1);
                }
                case "line_fan" -> {
                    assertEquals(4, parts.size());
                    check(first, "line", FEET, 1, 7);
                    check(parts.get(1), "cone", FEET.add(0, 0, 7), 4, 4);
                    check(parts.get(2), "round", FEET.add(0, 0, 7), 2, 2);
                    check(parts.get(3), "round", FEET, 1, 1);
                }
            }
            for (var part : parts) {
                var mesh = CombatSurface.shape(part.shape(), part.angle(), part.innerRatio(), 1.9f, null, false);
                Vec3 dir = part.direction(), side = new Vec3(dir.z, 0, -dir.x);
                for (int i = 0; i < mesh.vertexCount(); i++) {
                    var vertex = mesh.vertex(i);
                    Vec3 point = part.origin().add(dir.scale(vertex.z() * part.length()))
                            .add(side.scale(vertex.x() * part.radius()));
                    assertTrue(json, PlanarGeometry.inside(area, FEET, FEET, Vec3.ZERO, point, EPS));
                }
            }
        }
    }
}
