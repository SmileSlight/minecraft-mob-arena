package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.Wire;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

public final class ExpansionSceneBindingsTest {
    private static final List<String> HEROES = List.of(
            "shulker", "endermite", "breeze", "creaking", "evoker", "vex", "illusioner", "witch",
            "bogged", "parched", "vindicator", "husk", "hoglin", "zoglin", "giant", "zombie_villager",
            "camel_husk", "zombie_horse", "zombie_nautilus");

    private static JsonObject resource(String path) throws IOException {
        try (var input = ExpansionSceneBindingsTest.class.getResourceAsStream(path)) {
            assertNotNull(path, input);
            return JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test public void everyExpansionSkillHasOneRendererAndACompleteEffectDefinition() throws IOException {
        var table = resource("/assets/mobarena/native_skill_scenes.json").getAsJsonObject("skills");
        for (String hero : HEROES) {
            assertTrue(hero, ExpansionScenes.handles(hero));
            assertNotEquals(hero, ExpansionVisualsA.handles(hero), ExpansionVisualsB.handles(hero));
            var skills = resource("/data/mobarena/mobarena/professions/" + hero + ".json").getAsJsonObject("skills");
            var scenes = table.getAsJsonObject(hero);
            assertEquals(hero, 5, skills.size());
            assertEquals(hero, skills.keySet(), scenes.keySet());
            for (String key : skills.keySet()) {
                String label = hero + "/" + key;
                var skill = skills.getAsJsonObject(key);
                assertNotNull(label, skill);
                assertFalse(label, skill.has("itemModel"));
                var scene = scenes.getAsJsonObject(key);
                assertNotNull(label, scene);
                var stages = scene.getAsJsonObject("stages");
                var visual = scene.getAsJsonObject("visual");
                assertTrue(label, visual.get("layered").getAsBoolean());
                assertFalse(label, visual.getAsJsonObject("groundFx").isEmpty());
                assertFalse(label, stages.getAsJsonArray("impact").isEmpty());
                var particles = visual.getAsJsonObject("particles");
                assertTrue(label, particles.has("impact"));
                if (SixHeroVisuals.hero(hero)) {
                    assertTrue(label, SixHeroVisuals.handles(hero, key));
                    assertEquals(label, 9, visual.get("impactTicks").getAsInt());
                    if ("cast".equals(skill.get("trigger").getAsString())) {
                        assertFalse(label, stages.getAsJsonArray("windup").isEmpty());
                        assertTrue(label, visual.get("castTicks").getAsInt() >= 7);
                        assertTrue(label, particles.has("windup") && particles.has("cast"));
                    }
                } else if (key.equals("passive")) {
                    assertEquals(label, 8, visual.get("impactTicks").getAsInt());
                    assertFalse(label, particles.has("field"));
                } else {
                    assertFalse(label, stages.getAsJsonArray("windup").isEmpty());
                    assertTrue(label, visual.get("castTicks").getAsInt() >= 10);
                    assertTrue(label, visual.get("fieldTailTicks").getAsInt() >= 12);
                    assertTrue(label, particles.has("windup") && particles.has("cast") && particles.has("residue"));
                }
                var travel = skill.getAsJsonObject("travel");
                boolean hoofCharge = travel != null && travel.has("impact") && travel.get("impact").getAsString().equals("line");
                assertEquals(label, hoofCharge, ExpansionScenes.gallop(hero, key));
            }
        }
        assertFalse(ExpansionScenes.handles("skeleton"));
    }

    @Test public void missedOneTickReleaseCanFadeButAnInterruptedWarningCannotDetonate() {
        assertEquals(9, ExpansionScenes.releasedAge(8.7, 9, true), 0);
        assertEquals(9, ExpansionScenes.releasedAge(-1, 9, true), 0);
        assertTrue(ExpansionScenes.releasedAge(8.7, 9, false) < 0);
        assertEquals(11.25, ExpansionScenes.releasedAge(11.25, 9, false), 0);
    }

    @Test public void aFlyingRegionIsDistinctFromItsWarningAndTerminalContact() {
        assertEquals(Wire.CUE_FIELD_START, ExpansionScenes.phase(Wire.CUE_FIELD_START, "warning"));
        assertEquals(Wire.CUE_PROJECTILE, ExpansionScenes.phase(Wire.CUE_FIELD_START, "projectile"));
        assertEquals(Wire.CUE_IMPACT, ExpansionScenes.phase(Wire.CUE_IMPACT, "impact"));
    }
}
