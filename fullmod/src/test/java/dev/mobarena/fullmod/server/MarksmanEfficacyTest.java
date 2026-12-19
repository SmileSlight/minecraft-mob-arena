package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.DataJson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public class MarksmanEfficacyTest {
    private static JsonObject hero(String id) throws IOException {
        try (var stream = MarksmanEfficacyTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/professions/" + id + ".json")) {
            assertNotNull(id, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject spell(String hero, String id) throws IOException {
        return obj(obj(hero(hero), "skills"), id);
    }

    private static JsonObject effect(JsonObject spell, String type, String key) {
        for (var value : arr(spell, "effects")) {
            JsonObject effect = value.getAsJsonObject();
            if (str(effect, "type", "").equals(type) && str(effect, "key", "").equals(key)) return effect;
        }
        throw new AssertionError(type + "/" + key);
    }

    private static JsonObject reward(JsonObject spell, String type, String key) {
        var row = effect(spell, type, key);
        assertEquals("self", str(row, "target", ""));
        assertTrue(bool(row, "oncePerCast", false));
        assertFalse(ArenaSkills.EffectTarget.eligible(row, true, false));
        assertTrue(ArenaSkills.EffectTarget.eligible(row, false, true));
        return row;
    }

    @Test public void refundsRequireARealHitAndOnlyApplyOncePerCast() throws IOException {
        assertEquals(1.5, num(reward(spell("skeleton", "skeleton_counter_v9"), "cooldown", "shaft"), "seconds", 0), 0);
        assertEquals(1.25, num(reward(spell("stray", "snowshoe"), "cooldown", "fletch"), "seconds", 0), 0);
        assertEquals(2, num(reward(spell("spider_jockey", "shove"), "cooldown", "draw"), "seconds", 0), 0);
        var bolt = spell("piglin", "bolt");
        var gold = reward(bolt, "resource", "");
        assertEquals(10, num(gold, "amount", 0), 0);
        assertEquals("piglin_wanted_060", str(obj(gold, "condition"), "key", ""));
        assertEquals(obj(arr(bolt, "effects").get(1).getAsJsonObject(), "condition"), obj(gold, "condition"));
    }

    @Test public void skeletonReturnReplacesOutgoingDamageAndPalisadeRewardsCentering() throws IOException {
        var rows = arr(spell("skeleton", "shaft"), "effects");
        var out = rows.get(0).getAsJsonObject();
        var back = rows.get(1).getAsJsonObject();
        assertEquals("not", str(obj(out, "condition"), "type", ""));
        assertEquals(obj(back, "condition"), arr(obj(out, "condition"), "children").get(0));
        assertEquals("returning", str(obj(back, "condition"), "type", ""));
        assertEquals(142, DataJson.ranked(out, 5, 100, 0), 1e-6);
        assertEquals(163, DataJson.ranked(back, 5, 100, 0), 1e-6);
        var prison = effect(spell("skeleton", "palisade"), "damage", "physical");
        assertEquals(.25, num(prison, "centerDamageBonus", 0), 1e-6);
    }

    @Test public void onlyAnEmpoweredReturningHitCanPayOneShieldPerThrow() throws IOException {
        var shot = spell("skeleton", "shaft");
        var shield = reward(shot, "shield", "");
        var gate = obj(shield, "condition");
        assertEquals("all", str(gate, "type", ""));
        var parts = arr(gate, "children");
        assertEquals("returning", str(parts.get(0).getAsJsonObject(), "type", ""));
        var consumed = parts.get(1).getAsJsonObject();
        assertEquals("consumed_buff", str(consumed, "type", ""));
        assertEquals("skeleton_stride_040", str(shot, "consumeBuff", ""));
        assertEquals(str(shot, "consumeBuff", ""), str(consumed, "key", ""));
        assertEquals("universal", str(shield, "shieldType", ""));
        assertEquals(94, DataJson.ranked(shield, 5, 100, 0), 1e-6);
        assertEquals(30, integer(shield, "duration", 0));
    }

    @Test public void riderNeedsOwnSilkOrMarkForTheReturnAndCannotPierceTheFrontLine() throws IOException {
        var shot = spell("spider_jockey", "shaft");
        var area = obj(shot, "area");
        assertTrue(ProjectileRules.of(area, false).stopsAfter(0));
        assertTrue(bool(area, "penetrationPerLeg", false));
        var gate = obj(effect(shot, "buff", "root"), "condition");
        assertEquals("all", str(gate, "type", ""));
        assertEquals("returning", str(arr(gate, "children").get(0).getAsJsonObject(), "type", ""));
        var setup = arr(gate, "children").get(1).getAsJsonObject();
        assertEquals("any", str(setup, "type", ""));
        var keys = new java.util.HashSet<String>();
        for (var part : arr(setup, "children")) {
            var status = part.getAsJsonObject();
            assertEquals("owned_buff", str(status, "type", ""));
            assertEquals("target", str(status, "subject", ""));
            keys.add(str(status, "key", ""));
        }
        assertEquals(java.util.Set.of("slow", "mark"), keys);
        var refund = reward(spell("spider_jockey", "notch"), "cooldown", "shove");
        assertEquals("mark", str(obj(refund, "condition"), "key", ""));
        assertEquals("owned_buff", str(obj(refund, "condition"), "type", ""));
    }

    @Test public void frostTombOnlyRootsTargetsSlowedByThisCasterBeforeImpact() throws IOException {
        var tomb = spell("stray", "thaw");
        var root = effect(tomb, "buff", "root");
        assertEquals("owned_buff", str(obj(root, "condition"), "type", ""));
        assertEquals("slow", str(obj(root, "condition"), "key", ""));
        assertEquals("target", str(obj(root, "condition"), "subject", ""));
        assertEquals(13, integer(root, "duration", 0));
        assertTrue(bool(root, "requireHit", false));
        var values = arr(tomb, "effects").asList();
        assertTrue(values.indexOf(effect(tomb, "damage", "magic")) < values.indexOf(root));
        assertTrue(values.indexOf(root) < values.indexOf(effect(tomb, "buff", "slow")));
    }

    @Test public void netBonusIsOncePerVictimEvenIfVictimsArriveAtDifferentPulses() throws IOException {
        var rows = arr(spell("spider_jockey", "palisade"), "effects");
        var pulse = rows.get(0).getAsJsonObject();
        var bonus = rows.get(1).getAsJsonObject();
        assertFalse(bool(pulse, "oncePerCast", false));
        assertTrue(bool(bonus, "oncePerCast", false));
        UUID owner = new UUID(0, 0), first = new UUID(0, 1), second = new UUID(0, 2);
        assertNotEquals(ArenaSkills.EffectTarget.once(bonus, 1, owner, first),
                ArenaSkills.EffectTarget.once(bonus, 1, owner, second));
        assertEquals(398, 3 * DataJson.ranked(pulse, 3, 100, 0) + DataJson.ranked(bonus, 3, 100, 0), 1e-6);
    }

    @Test public void payoutUsesExactlyOneOpeningHitAndShortSalvosRefundBelowThreeRounds() throws IOException {
        var skill = spell("piglin", "payout");
        var area = obj(skill, "area");
        var rows = arr(skill, "effects");
        var repeat = rows.get(0).getAsJsonObject();
        var first = rows.get(2).getAsJsonObject();
        int secondTick = integer(area, "delay", -1) + integer(area, "every", -1);
        assertEquals("cast_time_at_least", str(obj(repeat, "condition"), "type", ""));
        assertEquals(secondTick, integer(obj(repeat, "condition"), "value", -1));
        assertEquals("not", str(obj(first, "condition"), "type", ""));
        assertEquals(obj(repeat, "condition"), arr(obj(first, "condition"), "children").get(0));
        assertEquals(179, DataJson.ranked(first, 3, 100, 0), 1e-6);
        assertEquals(499, DataJson.ranked(first, 3, 100, 0) + 4 * DataJson.ranked(repeat, 3, 100, 0), 1e-6);
        var refund = reward(skill, "cooldown", "payout");
        assertEquals(.35, num(refund, "percent", 0), 1e-6);
        var rule = obj(refund, "condition");
        assertEquals("not", str(rule, "type", ""));
        var threshold = arr(rule, "children").get(0).getAsJsonObject();
        assertEquals("cast_resource_at_least", str(threshold, "type", ""));
        assertEquals(3 * num(skill, "cost", 0), num(threshold, "value", 0), 0);
    }

    @Test public void pillagerFourthShotAndManualBarrageKeepSeparateRatios() throws IOException {
        var config = obj(hero("pillager"), "pillager");
        assertEquals(1.55, num(obj(config, "finale"), "attackRatio", 0), 0);
        assertEquals(.75, num(obj(config, "slide"), "heroHitCooldownRefund", 0), 0);
        var magazine = obj(config, "magazine");
        assertEquals(.20, num(magazine, "slideBoost", 0) + 4 * num(magazine, "slideBoostPerRank", 0), 1e-6);
        var salvo = obj(spell("pillager", "curtain_salvo"), "salvo");
        assertEquals(544, 3 * DataJson.ranked(obj(salvo, "shotDamage"), 3, 100, 0)
                + DataJson.ranked(obj(salvo, "finalDamage"), 3, 100, 0), 1e-6);
    }
}
