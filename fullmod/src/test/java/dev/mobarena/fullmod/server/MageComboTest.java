package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.CatalogValidator;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.engine.EngineClock;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class MageComboTest {
    private static JsonObject hero(String id) throws IOException {
        try (var in = MageComboTest.class.getResourceAsStream("/data/mobarena/mobarena/professions/" + id + ".json")) {
            assertNotNull(id, in);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject effect(JsonObject skill, String key) {
        return arr(skill, "effects").asList().stream().map(row -> row.getAsJsonObject())
                .filter(row -> key.equals(str(row, "key", str(row, "type", "")))).findFirst().orElseThrow();
    }

    @Test public void allSixIndependentDefinitionsPassTheLiveCatalogRules() throws IOException {
        try (var in = MageComboTest.class.getResourceAsStream("/data/mobarena/mobarena/catalog/default.json")) {
            assertNotNull(in);
            var root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            var heroes = obj(root, "professions");
            for (String id : new String[]{"blaze", "guardian", "ghast", "wither", "ender_dragon", "warden"})
                heroes.add(id, hero(id));
            CatalogValidator.validate(root);
        }
    }

    @Test public void updraftVentsOnceAndNeverAdvancesTheSalvoQueue() throws IOException {
        var blaze = hero("blaze");
        var boost = obj(blaze, "resourceSpellBoost");
        assertEquals(50, integer(boost, "minimum", 0));
        assertEquals(100, integer(boost, "maximum", 0));
        assertEquals(1.25, num(boost, "multiplier", 0), .001);
        var skills = obj(blaze, "skills");
        var q = obj(skills, "salvo");
        var w = obj(skills, "updraft");
        assertEquals("blaze_orbit_salvo", str(effect(q, "blaze_orbit_salvo"), "type", ""));
        assertEquals("blaze_fire_tripwire", str(effect(w, "blaze_fire_tripwire"), "type", ""));
        assertEquals(3.25, num(obj(w, "area"), "radius", 0), 0);
        var charges = new SkillLifecycle();
        long second = EngineClock.targetTps();
        long recharge = 11 * second / 2;
        charges.accepted("salvo", q, 0, false);
        charges.accepted("salvo", q, second / 2, false);
        charges.accepted("salvo", q, second, false);
        assertEquals(0, charges.charges("salvo", q, 3, recharge - 1));
        assertEquals(1, charges.charges("salvo", q, 3, recharge));
        assertEquals(1, charges.charges("salvo", q, 3, 2 * recharge - 1));
        assertEquals(2, charges.charges("salvo", q, 3, 2 * recharge));
    }

    @Test public void guardianOnlyRootsAndBreaksResistsOnTheFourthBeamHit() throws IOException {
        var thread = obj(obj(hero("guardian"), "skills"), "thread");
        assertEquals("guardian_laser_tether", str(effect(thread, "guardian_laser_tether"), "type", ""));
        var area = obj(thread, "area");
        assertEquals("repeat", str(area, "hit", ""));
        assertEquals(10, integer(area, "delay", 0));
        assertEquals(10, integer(area, "every", 0));
        assertEquals(41, integer(area, "duration", 0));
    }

    @Test public void ghastFeintSlowsAndBlindsEachHitEvenWithoutIgnite() throws IOException {
        var hero = hero("ghast");
        var w = obj(obj(hero, "skills"), "feint");
        assertTrue(TargetCastRules.groundPoint(w));
        assertEquals(12.5, num(obj(w, "area"), "range", 0), .001);
        assertEquals(2.75, num(obj(w, "area"), "radius", 0), .001);
        assertEquals("ghast_resonance_bell", str(effect(w, "ghast_resonance_bell"), "type", ""));
    }

    @Test public void dragonFirstBiteCannotCreateItsOwnHealingCondition() throws IOException {
        var hero = hero("ender_dragon");
        assertFalse(bool(hero, "earlyOffensiveHit", false));
        var skills = obj(hero, "skills");
        var bite = obj(skills, "landed_jaws");
        var area = obj(bite, "area");
        assertEquals("cone", str(area, "shape", ""));
        assertEquals(4.2, num(area, "length", 0), .001);
        assertEquals(90, integer(area, "angle", 0));
        assertEquals("offensive_hit", str(obj(skills, "crystal_followup"), "trigger", ""));
        var hit = effect(bite, "magic");
        assertFalse(hit.has("condition"));
        var shatter = effect(bite, "true");
        var heal = effect(bite, "heal");
        var consume = effect(bite, "dragon_crack");
        assertEquals(List.of(hit, shatter, heal, consume), arr(bite, "effects").asList());
        for (var followup : List.of(shatter, heal)) {
            var condition = obj(followup, "condition");
            assertEquals("buff", str(condition, "type", ""));
            assertEquals("target", str(condition, "subject", ""));
            assertEquals("dragon_crack", str(condition, "key", ""));
        }
        assertEquals("remove_buff", str(consume, "type", ""));
        assertEquals("enemy", str(consume, "target", ""));
        assertTrue(bool(consume, "requireHit", false));
        assertTrue(ArenaSkills.EffectTarget.impactMark(heal));
        assertTrue(bool(heal, "oncePerCast", false));
        assertEquals(118, SkillValues.baseMagnitude(hero, "ender_dragon", "landed_jaws", shatter, 5)
                + 1000 * num(obj(shatter, "scaling"), "targetMissingHealth", 0), .001);
        assertEquals(140.8, SkillValues.baseMagnitude(hero, "ender_dragon", "landed_jaws", heal, 5)
                + 160 * num(heal, "apRatio", 0), .001);
    }
}
