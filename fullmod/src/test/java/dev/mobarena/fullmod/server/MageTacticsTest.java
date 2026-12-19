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

    @Test public void rodsPayForOneShotAndKeepTheSecondShotInTheQueue() throws IOException {
        var skills = obj(config("professions/blaze"), "skills");
        var q = obj(skills, "salvo");
        var vent = MageCastRules.fireRing(obj(skills, "cage"), 100);
        var protect = obj(effect(skills, "cage", "damage"), "condition");
        var refill = effect(skills, "cage", "cooldown");
        var consume = effect(skills, "cage", "remove_buff");
        assertEquals("not", str(protect, "type", ""));
        assertEquals(obj(refill, "condition"), arr(protect, "children").get(0));
        assertEquals("blaze_rods", str(obj(refill, "condition"), "key", ""));
        assertEquals("blaze_rods", str(consume, "key", ""));
        assertTrue(arr(vent, "effects").asList().indexOf(refill) < arr(vent, "effects").asList().indexOf(consume));
        assertTrue(bool(refill, "oncePerCast", false) && bool(refill, "refillCharge", false));
        var lifecycle = new SkillLifecycle();
        long second = EngineClock.targetTps();
        lifecycle.accepted("salvo", q, 0, false);
        lifecycle.accepted("salvo", q, second, false);
        assertTrue(lifecycle.refillCharge(str(refill, "key", ""), second));
        assertEquals(1, lifecycle.charges("salvo", q, 3, second));
        assertEquals(2, lifecycle.charges("salvo", q, 3, second * 7));
        assertFalse(lifecycle.refillCharge("salvo", second * 7));
    }

    @Test public void onlyTheTearCanReturnAndTheReturnCannotApplyIgnite() throws IOException {
        var skills = obj(config("professions/ghast"), "skills");
        var q = effect(skills, "tear", "object");
        var ball = obj(q, "object");
        assertEquals(12.5, TargetCastRules.missileRange(q), .001);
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
        assertTrue(arr(obj(skills, "e"), "effects").asList().stream()
                .anyMatch(item -> priority.equals(str(item.getAsJsonObject(), "key", ""))));
        assertEquals("haste", str(effect(skills, "passive", "summon_buff"), "key", ""));
        var bonus = effect(skills, "r", "summon_buff");
        assertEquals("damage_boost", str(bonus, "key", ""));
        assertTrue(bool(bonus, "oncePerCast", false));
        assertEquals(.45, SkillValues.baseMagnitude(new JsonObject(), "evoker", "r", bonus, 3), .001);
    }

    @Test public void breezeMustLandOwnSlowOrLaunchAndOnlyRefundOneDashPerCast() throws IOException {
        var skills = obj(config("professions/breeze"), "skills");
        UUID caster = UUID.randomUUID();
        for (String id : List.of("q", "r")) {
            var refund = effect(skills, id, "cooldown");
            assertEquals("e", str(refund, "key", ""));
            assertEquals("self", str(refund, "recipient", ""));
            assertEquals("owned_buff", str(obj(refund, "condition"), "type", ""));
            assertEquals(id.equals("q") ? "slow" : "airborne", str(obj(refund, "condition"), "key", ""));
            assertFalse(ArenaSkills.EffectTarget.eligible(refund, true, false));
            assertTrue(ArenaSkills.EffectTarget.eligible(refund, false, true));
            assertEquals(ArenaSkills.EffectTarget.once(refund, 2, caster, UUID.randomUUID()),
                    ArenaSkills.EffectTarget.once(refund, 2, caster, UUID.randomUUID()));
        }
        assertEquals(3, integer(effect(skills, "q", "cooldown"), "seconds", 0));
        assertEquals(1, num(effect(skills, "r", "cooldown"), "percent", 0), 0);
    }
}
