package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.movement.MotionCurve;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.Assert.*;

public final class GuardianFlashTest {
    private static final Vec3 EYE = new Vec3(0, 12, 3);
    private static final Vec3 DIR = new Vec3(.6, 0, .8);

    private static JsonObject resource(String path) throws IOException {
        try (var stream = GuardianFlashTest.class.getResourceAsStream(path)) {
            assertNotNull(path, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject focus() throws IOException {
        return resource("/data/mobarena/mobarena/professions/guardian.json")
                .getAsJsonObject("skills").getAsJsonObject("flick");
    }

    @Test public void fixedFlashBlindsOnHitAndRecoilAndMagicShieldOnlyTriggerOnce() throws IOException {
        var focus = focus();
        var area = focus.getAsJsonObject("area");
        assertEquals("fixed", area.get("anchor").getAsString());
        assertEquals(4, area.get("delay").getAsInt());
        assertEquals(5, area.get("duration").getAsInt());
        assertEquals("once", area.get("hit").getAsString());
        var effects = focus.getAsJsonArray("effects");
        assertEquals(4, effects.size());
        for (int i = 0; i < 4; i++) {
            var rule = effects.get(i).getAsJsonObject();
            assertEquals(List.of("damage", "buff", "recoil", "shield").get(i), rule.get("type").getAsString());
            assertEquals(i < 2 ? "enemy" : "self", rule.get("target").getAsString());
            if (i >= 2) assertTrue(rule.get("oncePerCast").getAsBoolean());
        }
        assertEquals("magic", effects.get(0).getAsJsonObject().get("key").getAsString());
        assertEquals("blind", effects.get(1).getAsJsonObject().get("key").getAsString());
        assertTrue(effects.get(1).getAsJsonObject().get("requireHit").getAsBoolean());
        assertEquals(2.4, MotionCurve.dashDistance(effects.get(2).getAsJsonObject().get("amount").getAsDouble()), .001);
        assertEquals("magic", effects.get(3).getAsJsonObject().get("shieldType").getAsString());
    }

    @Test public void facetsStayInsideTheTrueRadiusDuringWarningImpactAndFade() throws IOException {
        var area = focus().getAsJsonObject("area");
        double radius = area.get("radius").getAsDouble();
        assertEquals(3.6, radius, .001);
        for (double age : new double[]{-3, -1, 0, 2, 9}) {
            var g = new GpuSkillFx.Geometry(EYE);
            Page2HeroVisuals.draw(g, "guardian", "flick", area,
                    age <= 0 ? Wire.CUE_FIELD_START : Wire.CUE_FIELD_END, age < 0,
                    Vec3.ZERO, DIR, null, Math.max(age, 0), age < 0 ? 1 + age / 4 : 1, 1, null, 0, 0);
            assertFalse(g.quads.isEmpty());
            double maximum = 0;
            for (var q : g.quads) for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
                maximum = Math.max(maximum, EYE.add(v.x(), v.y(), v.z()).horizontalDistance());
            }
            assertEquals(radius, maximum, .001);
        }
    }

    @Test public void finalPulseFinsStayWithTheActorAndRespectTheDrawBudget() throws IOException {
        JsonObject area = resource("/data/mobarena/mobarena/professions/guardian.json")
                .getAsJsonObject("skills").getAsJsonObject("thread").getAsJsonObject("area");
        assertFalse(Page2HeroVisuals.finalPrismPulse(area, 29.95));
        assertTrue(Page2HeroVisuals.finalPrismPulse(area, 30));
        Vec3 feet = new Vec3(19, 1, 5);
        var g = new GpuSkillFx.Geometry(EYE);
        Page2HeroVisuals.focusPrisms(g, feet, null, DIR, 40, 0);
        assertTrue(g.quads.isEmpty());
        Page2HeroVisuals.focusPrisms(g, feet, feet.add(.6, .97, .4), DIR, 40, 1);
        assertTrue(g.quads.size() >= 14 && g.quads.size() <= 48);
        for (var q : g.quads) for (var v : List.of(q.a(), q.b(), q.c(), q.d()))
            assertTrue(EYE.add(v.x(), v.y(), v.z()).subtract(feet).horizontalDistance() < 1.5);
        g.quads.clear();
        g.limit = 3;
        Page2HeroVisuals.focusPrisms(g, feet, null, DIR, 1, 1);
        assertEquals(3, g.quads.size());
    }

    @Test public void floorMaterialsAndFluidsNeverGateASkill() throws IOException {
        var heroes = resource("/data/mobarena/mobarena/catalog/default.json").getAsJsonObject("professions");
        var wallBonuses = new java.util.TreeSet<String>();
        for (var hero : heroes.entrySet()) {
            for (var skill : hero.getValue().getAsJsonObject().getAsJsonObject("skills").entrySet()) {
                String id = hero.getKey() + "/" + skill.getKey();
                var rules = skill.getValue().getAsJsonObject();
                String json = rules.toString();
                for (String old : List.of("surface_tag", "in_water", "waterDistance", "\"wall_nearby\""))
                    assertFalse(id + "/" + old, json.contains(old));
                // Solid geometry can amplify a hit. The cast itself may not require a particular
                // wall, material or liquid. Endermite's passive also works with a shared mark.
                if (!json.contains("solid_wall_nearby")) continue;
                wallBonuses.add(id);
                if (id.equals("endermite/passive")) {
                    var condition = rules.getAsJsonObject("condition");
                    assertEquals("any", condition.get("type").getAsString());
                    assertTrue(condition.getAsJsonArray("children").asList().stream()
                            .map(com.google.gson.JsonElement::getAsJsonObject)
                            .anyMatch(c -> "buff".equals(c.get("type").getAsString())
                                    && "duelist_focus_v18".equals(c.get("key").getAsString())));
                } else {
                    assertFalse(id, rules.has("condition") && rules.get("condition").toString().contains("solid_wall_nearby"));
                    assertTrue(id, rules.get("effects").toString().contains("solid_wall_nearby"));
                }
            }
        }
        assertEquals(java.util.Set.of("ravager/poppy", "stray/fletch", "endermite/passive"), wallBonuses);
    }
}
