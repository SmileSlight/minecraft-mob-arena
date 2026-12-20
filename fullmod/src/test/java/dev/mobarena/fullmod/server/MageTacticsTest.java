package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.CatalogValidator;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public class MageTacticsTest {
    private static JsonObject config(String path) throws IOException {
        try (var stream = MageTacticsTest.class.getResourceAsStream("/data/mobarena/mobarena/" + path + ".json")) {
            assertNotNull(path, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject effect(JsonObject skills, String id, String type) {
        return arr(obj(skills, id), "effects").asList().stream().map(e -> e.getAsJsonObject())
                .filter(e -> type.equals(str(e, "type", ""))).findFirst().orElseThrow();
    }

    @Test public void mageDefinitionsValidateBeforeCatalogAssembly() throws IOException {
        var catalog = config("catalog/default");
        for (String hero : List.of("ender_dragon", "wither", "blaze", "ghast", "evoker", "breeze"))
            obj(catalog, "professions").add(hero, config("professions/" + hero));
        CatalogValidator.validate(catalog);
    }

    @Test public void furnaceGuardDoesNotProtectAgainstOverheatOrRefillSalvo() throws IOException {
        var skills = obj(config("professions/blaze"), "skills");
        var guard = effect(skills, "stoke", "summon");
        assertEquals("minecraft:blaze", str(guard, "key", ""));
        var summon = obj(guard, "summon");
        assertEquals("guard", str(summon, "behavior", ""));
        assertEquals("ignite", str(summon, "targetPriorityBuff", ""));
        assertTrue(bool(summon, "fireImmune", false));
        assertEquals(120, integer(guard, "duration", 0));
        assertFalse(skills.toString().contains("blaze_rods"));
        assertNull(MageCastRules.fireRing(obj(skills, "cage"), 99));
        var vent = MageCastRules.fireRing(obj(skills, "cage"), 100);
        assertNotNull(vent);
        assertFalse(vent.has("condition"));
        var self = effect(skills, "cage", "damage");
        assertEquals("true", str(self, "key", ""));
        assertEquals("self", str(self, "target", ""));
        assertFalse(self.has("condition"));
        assertEquals(-50, num(effect(skills, "cage", "resource"), "amount", 0), 0);
        assertTrue(arr(vent, "effects").asList().stream()
                .noneMatch(row -> "cooldown".equals(str(row.getAsJsonObject(), "type", ""))));
    }

    @Test public void manualRefillRestoresOnlyOneChargeAndPreservesTheQueue() throws IOException {
        var q = obj(obj(config("professions/blaze"), "skills"), "salvo");
        var lifecycle = new SkillLifecycle();
        long second = EngineClock.targetTps();
        lifecycle.accepted("salvo", q, 0, false);
        lifecycle.accepted("salvo", q, second, false);
        assertEquals(0, lifecycle.charges("salvo", q, 3, second));
        assertEquals(1, lifecycle.charges("salvo", q, 4, second));
        assertTrue(lifecycle.refillCharge("salvo", second));
        assertEquals(1, lifecycle.charges("salvo", q, 3, second));
        long ready = second + 11 * second / 2;
        assertEquals(1, lifecycle.charges("salvo", q, 3, ready - 1));
        assertEquals(2, lifecycle.charges("salvo", q, 3, ready));
        assertFalse(lifecycle.refillCharge("salvo", second * 7));
    }

    @Test public void onlyTheTearCanReturnAndTheReturnCannotApplyIgnite() throws IOException {
        var skills = obj(config("professions/ghast"), "skills");
        var q = effect(skills, "tear", "object");
        var ball = obj(q, "object");
        assertEquals(13.5, TargetCastRules.missileRange(q), .001);
        assertEquals(12.5, num(ball, "returnRange", 0), .001);
        assertTrue(bool(ball, "deflectable", false));
        var statuses = SkillValues.objectStatuses("tear", ball);
        assertEquals(List.of("direct", "return"), statuses.stream().map(s -> str(s, "scope", "")).toList());
        assertEquals(List.of("ignite", "stun"), statuses.stream().map(s -> str(s, "key", "")).toList());
        var salvo = obj(effect(skills, "salvo", "object"), "object");
        assertFalse(bool(salvo, "deflectable", true));
        assertEquals("feint", str(salvo, "hitCooldownSkill", ""));
    }

    @Test public void ordersBoostOwnedSummonsOnlyAndBothMarksGuideTheSamePair() throws IOException {
        var skills = obj(config("professions/evoker"), "skills");
        var summon = effect(skills, "w", "summon");
        String priority = str(obj(summon, "summon"), "targetPriorityBuff", "");
        assertEquals(priority, str(effect(skills, "passive", "buff"), "key", ""));
        var blast = effect(skills, "e", "consume_summon_blast");
        assertEquals(priority, str(blast, "statusKey", ""));
        assertEquals(60, integer(blast, "statusDuration", 0));
        assertFalse(bool(blast, "consume", true));
        assertEquals(4, integer(blast, "maxCount", 0));
        assertEquals(2.8, num(blast, "radius", 0), .001);
        assertEquals("haste", str(effect(skills, "passive", "summon_buff"), "key", ""));
        var bonus = effect(skills, "r", "summon_buff");
        assertEquals("damage_boost", str(bonus, "key", ""));
        assertTrue(bool(bonus, "oncePerCast", false));
        var pact = effect(skills, "r", "undying_pact");
        assertEquals(7.5, num(pact, "radius", 0), .001);
        assertEquals(.6, num(pact, "apRatio", 0), .001);
        assertEquals(80, integer(pact, "duration", 0));
        assertEquals(80, integer(bonus, "duration", 0));
        for (int rank = 1; rank <= 3; rank++) {
            assertEquals(.35, SkillValues.baseMagnitude(new JsonObject(), "evoker", "r", bonus, rank), .001);
            assertEquals(140 + 70 * (rank - 1), SkillValues.baseMagnitude(new JsonObject(), "evoker", "r", pact, rank), .001);
        }
    }

    @Test public void breezeRefundsOneDashPerCastOnReturnHitOrUltimateContact() throws IOException {
        var skills = obj(config("professions/breeze"), "skills");
        UUID caster = UUID.randomUUID();
        for (String id : List.of("q", "r")) {
            var refund = effect(skills, id, "cooldown");
            assertEquals("e", str(refund, "key", ""));
            assertEquals("self", str(refund, "recipient", ""));
            assertEquals("self", str(refund, "target", ""));
            assertTrue(bool(refund, "oncePerCast", false));
            var condition = obj(refund, "condition");
            if (id.equals("q")) {
                assertTrue(bool(refund, "onceAcrossTargets", false));
                assertEquals("all", str(condition, "type", ""));
                var terms = arr(condition, "children");
                assertEquals(2, terms.size());
                assertEquals("returning", str(terms.get(0).getAsJsonObject(), "type", ""));
                condition = terms.get(1).getAsJsonObject();
            }
            assertEquals("level_at_least", str(condition, "type", ""));
            assertEquals("target", str(condition, "subject", ""));
            assertEquals(1, integer(condition, "value", 0));
            assertFalse(ArenaSkills.EffectTarget.eligible(refund, true, false));
            assertTrue(ArenaSkills.EffectTarget.eligible(refund, false, true));
            assertEquals(caster, ArenaSkills.EffectTarget.once(refund, 2, caster, caster).target());
        }
        assertEquals(2, integer(effect(skills, "q", "cooldown"), "seconds", 0));
        assertEquals(1, num(effect(skills, "r", "cooldown"), "percent", 0), 0);
    }
}
