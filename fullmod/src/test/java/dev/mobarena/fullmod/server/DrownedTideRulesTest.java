package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.DrownedTideRules;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.data.SkillValues;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class DrownedTideRulesTest {
    private static JsonObject data(String path) throws IOException {
        try (var file = DrownedTideRulesTest.class.getResourceAsStream("/data/mobarena/mobarena/" + path + ".json")) {
            assertNotNull(path, file);
            return JsonParser.parseReader(new InputStreamReader(file, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test public void hostileDamageRatherThanFloorMaterialEnablesSurge() throws IOException {
        var hero = data("professions/drowned");
        var skills = obj(hero, "skills");
        for (String retired : new String[]{"surface_tag", "in_water", "waterDistance", "waterAreaSkill", "roster/reef"})
            assertFalse(retired, skills.toString().contains(retired));
        var passive = obj(skills, "shoal");
        assertEquals("offensive_hit", str(passive, "trigger", ""));
        assertTrue(bool(passive, "hostileTrigger", false));
        assertFalse(passive.has("condition"));
        assertEquals(4, num(passive, "cooldown", 0), 0);
        var effects = arr(passive, "effects");
        var refund = effects.get(0).getAsJsonObject();
        var speed = effects.get(1).getAsJsonObject();
        var surge = effects.get(2).getAsJsonObject();
        assertEquals("resource", str(refund, "type", ""));
        assertEquals("haste", str(speed, "key", ""));
        assertEquals(32, integer(speed, "duration", 0));
        for (int rank = 1; rank <= 4; rank++) {
            assertEquals(4 + 2 * rank, SkillValues.baseMagnitude(hero, "drowned", "shoal", refund, rank), 0);
            assertEquals(.14 + .02 * rank, SkillValues.baseMagnitude(hero, "drowned", "shoal", speed, rank), 1e-8);
        }
        assertEquals(DrownedTideRules.SURGE, str(surge, "key", ""));
        assertEquals(60, integer(surge, "duration", 0));
        assertEquals(60, integer(data("statuses/" + DrownedTideRules.SURGE), "duration", 0));
        assertNotNull(getClass().getResource("/assets/mobarena/textures/gui/sprites/status/" + DrownedTideRules.SURGE + ".png"));
    }

    @Test public void bothPoolsUseTheRealScaledRadiusAndLastFourSeconds() throws IOException {
        var skills = obj(data("professions/drowned"), "skills");
        var pool = obj(skills, DrownedTideRules.POOL);
        for (String name : new String[]{"tines", "shore"}) {
            var cast = obj(skills, name);
            assertFalse(cast.has("linkedPassive"));
            double scale = name.equals("shore") ? 2.0 : 1.0;
            var area = SkillShapeGeometry.resolveArea(pool, scale);
            double r = name.equals("shore") ? 5 : 2.5;
            assertEquals(r, num(area, "radius", 0), .001);
            assertEquals(80, integer(area, "duration", 0));
            Vec3 dir = new Vec3(1, 0, 0);
            assertTrue(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, dir, dir.scale(r), .65));
            assertFalse(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, dir, dir.scale(r + .01), .65));
        }
    }

    @Test public void autoAimIncludesTheMovingFieldAndHonorsInterruptedPaths() throws IOException {
        var skill = obj(obj(data("professions/drowned"), "skills"), "riptide");
        assertFalse(skill.has("travel"));
        assertEquals("drowned_tidal_swim", str(arr(skill, "effects").get(0).getAsJsonObject(), "type", ""));
        var synthetic = skill.deepCopy();
        var travelObj = new JsonObject();
        travelObj.addProperty("distance", 6.0);
        travelObj.addProperty("tideDistance", 10.5);
        synthetic.add("travel", travelObj);
        double radius = num(obj(skill, "area"), "radius", 0);
        assertEquals(1.5, radius, 0);
        Vec3 start = new Vec3(14, 80, 23), dir = new Vec3(.6, 0, .8);
        for (boolean boosted : new boolean[]{false, true}) {
            double travel = boosted ? 10.5 : 6;
            assertEquals(travel, DrownedTideRules.distance(synthetic, boosted), .001);
            assertEquals(travel + radius, DrownedTideRules.reach(synthetic, boosted), .001);
            Vec3 end = start.add(dir.scale(travel));
            assertTrue(DrownedTideRules.canReach(start, end, end.add(dir.scale(radius)), radius));
            assertFalse(DrownedTideRules.canReach(start, end, end.add(dir.scale(radius + .01)), radius));
            assertTrue(DrownedTideRules.canReach(start, end, start.add(dir.scale(3)), radius));
            assertFalse(DrownedTideRules.canReach(start, start.add(dir.scale(2)), start.add(dir.scale(4)), radius));
            assertFalse(DrownedTideRules.canReach(start, null, start.add(dir.scale(1.6)), radius));
        }
    }
}
