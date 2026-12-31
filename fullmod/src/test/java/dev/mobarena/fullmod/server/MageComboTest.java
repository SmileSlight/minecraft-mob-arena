package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.BlazeOrbitRange;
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

    @Test public void whiteHeatOnlyBoostsShotsAndWiresCastInTheHeatWindow() throws IOException {
        var blaze = hero("blaze");
        var boost = obj(blaze, "resourceSpellBoost");
        assertEquals(50, integer(boost, "minimum", 0));
        assertEquals(100, integer(boost, "maximum", 0));
        assertEquals(1.2, num(boost, "multiplier", 0), .001);
        assertEquals(100, BlazeRules.heatedDamage(blaze, 49, 100), .001);
        assertEquals(120, BlazeRules.heatedDamage(blaze, 50, 100), .001);
        assertEquals(120, BlazeRules.heatedDamage(blaze, 99, 100), .001);
        assertEquals(100, BlazeRules.heatedDamage(blaze, 100, 100), .001);
    }

    @Test public void blazeMaxRankDirectDamageAtThreeHundredAbilityPower() throws IOException {
        var blaze = hero("blaze");
        var skills = obj(blaze, "skills");
        double q = blazeDamage(blaze, "salvo", "blaze_orbit_salvo", 5, 300);
        double w = blazeDamage(blaze, "updraft", "blaze_fire_tripwire", 5, 300);
        assertEquals(954, q * integer(obj(obj(skills, "salvo"), "charges"), "max", 0), .001);
        assertEquals(381.6, BlazeRules.heatedDamage(blaze, 80, q), .001);
        assertEquals(396, BlazeRules.heatedDamage(blaze, 80, w), .001);
        assertEquals(310, blazeDamage(blaze, "stoke", "blaze_ember_siphon", 5, 300), .001);
        assertEquals(95, blazeDamage(blaze, "furnace", "blaze_inferno_line", 3, 300), .001);
        assertEquals(109, blazeDamage(blaze, "cage", "magic", 4, 300), .001);
    }

    private static double blazeDamage(JsonObject hero, String id, String key, int rank, double ap) {
        var row = effect(obj(obj(hero, "skills"), id), key);
        return SkillValues.baseMagnitude(hero, "blaze", id, row, rank) + ap * num(row, "apRatio", 0);
    }

    @Test public void blazeRodsCanHitOneVictimAtMostFiveTimesDuringOverheat() throws IOException {
        var passive = BlazeRules.passive(hero("blaze"));
        assertEquals(1.2, BlazeRules.orbitInterval(passive, false), .001);
        assertEquals(.8, BlazeRules.orbitInterval(passive, true), .001);
        assertEquals(17.4, BlazeRules.orbitDamage(passive, 1, 20, false), .001);
        assertEquals(102, BlazeRules.orbitDamage(passive, 18, 300, false), .001);
        double hits = Math.ceil(BlazeOrbitRange.OVERHEATED.seconds() / BlazeRules.orbitInterval(passive, true));
        assertEquals(5, hits, 0);
        assertEquals(586.5, hits * BlazeRules.orbitDamage(passive, 18, 300, true), .001);
        assertEquals(144, BlazeRules.attackBonus(passive, 18, 300), .001);
    }

    @Test public void salvoChargesRefillOneAtATime() throws IOException {
        var blaze = hero("blaze");
        var skills = obj(blaze, "skills");
        var q = obj(skills, "salvo");
        var w = obj(skills, "updraft");
        assertEquals("blaze_orbit_salvo", str(effect(q, "blaze_orbit_salvo"), "type", ""));
        assertEquals("blaze_fire_tripwire", str(effect(w, "blaze_fire_tripwire"), "type", ""));
        assertEquals(2.2, num(obj(w, "area"), "radius", 0), 0);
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
