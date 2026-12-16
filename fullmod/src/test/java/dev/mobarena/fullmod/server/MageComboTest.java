package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.CatalogValidator;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.engine.EngineClock;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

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

    private static void ownIgnite(JsonObject gate) {
        assertEquals("owned_buff", str(gate, "type", ""));
        assertEquals("target", str(gate, "subject", ""));
        assertEquals("ignite", str(gate, "key", ""));
    }

    @Test public void hotVentOnlyAdvancesTheQueueOnceForAGroupOfBurningEnemies() throws IOException {
        var skills = obj(hero("blaze"), "skills");
        var q = obj(skills, "salvo");
        var w = obj(skills, "updraft");
        var refund = effect(w, "salvo");
        assertEquals("cooldown", str(refund, "type", ""));
        assertEquals("self", str(refund, "target", ""));
        assertEquals("self", str(refund, "recipient", ""));
        assertTrue(bool(refund, "requireHit", false));
        assertTrue(bool(refund, "oncePerCast", false) && bool(refund, "onceAcrossTargets", false));
        assertTrue(arr(w, "effects").asList().indexOf(refund) > arr(w, "effects").asList().indexOf(effect(w, "magic")));
        var gate = obj(refund, "condition");
        assertEquals("all", str(gate, "type", ""));
        var heat = arr(gate, "children").get(0).getAsJsonObject();
        assertEquals("cast_resource_at_least", str(heat, "type", ""));
        assertEquals(50, num(heat, "value", 0), 0);
        ownIgnite(arr(gate, "children").get(1).getAsJsonObject());
        var charges = new SkillLifecycle();
        long second = EngineClock.targetTps();
        charges.accepted("salvo", q, 0, false);
        charges.accepted("salvo", q, second / 2, false);
        assertTrue(charges.reduce("salvo", EngineClock.secondsToTicks(num(refund, "seconds", 0)), 0, second));
        assertEquals(0, charges.charges("salvo", q, 3, second * 3 - 1));
        assertEquals(1, charges.charges("salvo", q, 3, second * 3));
        assertEquals(2, charges.charges("salvo", q, 3, second * 9));
    }

    @Test public void guardianOnlyRootsOnAnUnfocusedFourthBeamHit() throws IOException {
        var thread = obj(obj(hero("guardian"), "skills"), "thread");
        var root = effect(thread, "root");
        assertEquals(13, integer(root, "duration", 0));
        assertTrue(bool(root, "requireHit", false));
        var gate = obj(root, "condition");
        assertEquals("all", str(gate, "type", ""));
        var end = arr(gate, "children").get(0).getAsJsonObject();
        assertEquals("cast_time_at_least", str(end, "type", ""));
        assertEquals(40, integer(end, "value", 0));
        var focus = arr(gate, "children").get(1).getAsJsonObject();
        assertEquals("not", str(focus, "type", ""));
        assertEquals("guardian_focus_v8", str(arr(focus, "children").get(0).getAsJsonObject(), "key", ""));
        assertEquals(.10, num(effect(thread, "spellvamp"), "amount", 0), 0);
    }

    @Test public void ghastCanStillSlowAnUnlitTargetButMustPrimeTheBlind() throws IOException {
        var hero = hero("ghast");
        var w = obj(obj(hero, "skills"), "feint");
        var blind = effect(w, "blind");
        ownIgnite(obj(blind, "condition"));
        assertTrue(bool(blind, "requireHit", false));
        assertEquals(20, integer(blind, "duration", 0));
        assertFalse(effect(w, "slow").has("condition"));
        var hit = effect(w, "magic");
        double edge = SkillValues.baseMagnitude(hero, "ghast", "feint", hit, 5) + 200 * num(hit, "apRatio", 0);
        assertEquals(248, edge, .001);
        assertEquals(347.2, edge * (1 + num(hit, "centerDamageBonus", 0)), .001);
    }

    @Test public void dragonFirstBiteCannotCreateItsOwnHealingCondition() throws IOException {
        var hero = hero("ender_dragon");
        assertFalse(bool(hero, "earlyOffensiveHit", false));
        var skills = obj(hero, "skills");
        var bite = obj(skills, "landed_jaws");
        for (String key : new String[]{"mr_break", "heal"}) {
            var followup = effect(bite, key);
            assertEquals("dragon_crack", str(obj(followup, "condition"), "key", ""));
            assertTrue(bool(followup, "requireHit", false));
        }
        assertEquals("offensive_hit", str(obj(skills, "crystal_followup"), "trigger", ""));
        var heal = effect(bite, "heal");
        assertTrue(bool(heal, "oncePerCast", false));
        assertEquals(140, SkillValues.baseMagnitude(hero, "ender_dragon", "landed_jaws", heal, 5)
                + 160 * num(heal, "apRatio", 0), .001);
    }
}
