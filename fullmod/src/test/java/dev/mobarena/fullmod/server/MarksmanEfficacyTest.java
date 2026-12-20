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
        var refund = reward(spell("spider_jockey", "notch"), "cooldown", "shove");
        assertEquals(1.5, num(refund, "seconds", 0), 0);
        var cycle = new SkillLifecycle();
        var trap = spell("spider_jockey", "shove");
        cycle.accepted("shove", trap, 0, false);
        int hz = dev.mobarena.fullmod.engine.EngineClock.targetTps();
        assertEquals(15L * hz, cycle.ready("shove", 0));
        assertTrue(cycle.reduce("shove", (long) (num(refund, "seconds", 0) * hz), 0, 0));
        assertEquals((long) (13.5 * hz), cycle.ready("shove", 0));
        var bolt = spell("piglin", "bolt");
        var gold = reward(bolt, "resource", "");
        assertEquals(10, num(gold, "amount", 0), 0);
        assertEquals("piglin_wanted_060", str(obj(gold, "condition"), "key", ""));
        assertEquals(obj(arr(bolt, "effects").get(1).getAsJsonObject(), "condition"), obj(gold, "condition"));
    }

    @Test public void skeletonBothLegsDealTheSameDamageWithPerLegFalloff() throws IOException {
        var shot = spell("skeleton", "shaft");
        var area = obj(shot, "area");
        assertEquals("path", str(area, "anchor", ""));
        assertEquals("per_leg", str(area, "hit", ""));
        assertEquals("return", str(area, "obstacle", ""));
        assertTrue(bool(area, "penetrationPerLeg", false));
        var path = arr(area, "path");
        assertEquals(8.8, num(path.get(1).getAsJsonObject(), "z", 0), 1e-6);
        assertEquals(0, num(path.get(2).getAsJsonObject(), "z", 1), 0);
        var rules = ProjectileRules.of(area, false);
        assertFalse(rules.stopsAfter(0));
        assertTrue(rules.stopsAfter(1));
        var damage = effect(shot, "damage", "physical");
        assertFalse(damage.has("condition"));
        assertEquals(1, arr(shot, "effects").asList().stream()
                .filter(e -> "damage".equals(str(e.getAsJsonObject(), "type", ""))).count());
        double primary = DataJson.ranked(damage, 5, 100, 0);
        assertEquals(246, primary, 1e-6);
        assertEquals(184.5, primary * rules.falloff(), 1e-6);
    }

    @Test public void advancingBoneRainHitsFourTimesAndSundersOnContact() throws IOException {
        var rain = spell("skeleton", "palisade");
        var area = obj(rain, "area");
        assertEquals("box", str(area, "shape", ""));
        assertEquals("repeat", str(area, "hit", ""));
        assertEquals(4.2, num(area, "length", 0), 1e-6);
        assertEquals(3.6, num(area, "width", 0), 1e-6);
        assertEquals(7.5, num(obj(area, "advance"), "distance", 0), 1e-6);
        assertEquals(36, integer(obj(area, "advance"), "ticks", 0));
        assertEquals(12, integer(area, "every", 0));
        assertEquals(4, 1 + (integer(area, "duration", 0) - 1 - integer(area, "delay", 0))
                / integer(area, "every", 0));
        var pulse = effect(rain, "damage", "physical");
        assertEquals(150, DataJson.ranked(pulse, 3, 100, 0), 1e-6);
        assertFalse(pulse.has("centerDamageBonus"));
        var shred = effect(rain, "buff", "armor_break");
        assertTrue(bool(shred, "requireHit", false));
        assertEquals(22, DataJson.ranked(shred, 3, 0, 0), 1e-6);
        assertEquals(60, integer(shred, "duration", 0));
        var slow = effect(rain, "buff", "slow");
        assertTrue(bool(slow, "requireHit", false));
        assertEquals(.30, num(slow, "amount", 0), 1e-6);
        assertEquals(24, integer(slow, "duration", 0));
    }

    @Test public void longRangeAttacksAccelerateTheThrowWithoutSpendingStride() throws IOException {
        var passive = spell("skeleton", "notch");
        assertEquals("attack", str(passive, "trigger", ""));
        var gate = obj(passive, "condition");
        assertEquals("distance_at_least", str(gate, "type", ""));
        assertEquals("target", str(gate, "subject", ""));
        assertEquals(5.5, num(gate, "value", 0), 0);
        assertEquals(.5, num(effect(passive, "cooldown", "shaft"), "seconds", 0), 0);
        var stride = effect(passive, "buff", "skeleton_stride_040");
        assertEquals(24, integer(stride, "duration", 0));
        assertEquals(.3, DataJson.ranked(stride, 4, 0, 0), 1e-6);
        var shot = spell("skeleton", "shaft");
        assertFalse(shot.has("consumeBuff"));
        assertTrue(arr(shot, "effects").asList().stream()
                .noneMatch(e -> "shield".equals(str(e.getAsJsonObject(), "type", ""))));
    }

    @Test public void riderRootsOnReturnWithoutAMarkButMarkedAttacksRefundTheTrap() throws IOException {
        var shot = spell("spider_jockey", "shaft");
        var area = obj(shot, "area");
        assertTrue(ProjectileRules.of(area, false).stopsAfter(0));
        assertTrue(bool(area, "penetrationPerLeg", false));
        assertEquals("per_leg", str(area, "hit", ""));
        var root = effect(shot, "buff", "root");
        assertEquals("returning", str(obj(root, "condition"), "type", ""));
        assertTrue(bool(root, "requireHit", false));
        assertEquals(12, integer(root, "duration", 0));
        var passive = spell("spider_jockey", "notch");
        var gate = obj(passive, "condition");
        assertEquals("any", str(gate, "type", ""));
        var keys = new java.util.HashSet<String>();
        for (var part : arr(gate, "children")) {
            var status = part.getAsJsonObject();
            assertEquals("buff", str(status, "type", ""));
            assertEquals("target", str(status, "subject", ""));
            keys.add(str(status, "key", ""));
        }
        assertEquals(java.util.Set.of("root", "tether", "slow", "grounded", "stun", "silence", "disarm", "suppression",
                "airborne", "grab", "charm", "fear", "taunt", "sleep", "blind", "attack_slow"), keys);
        var refund = reward(passive, "cooldown", "shove");
        assertEquals("mark", str(obj(refund, "condition"), "key", ""));
        assertEquals("buff", str(obj(refund, "condition"), "type", ""));
        assertTrue(ArenaSkills.EffectTarget.impactMark(refund));
    }

    @Test public void frostSlideRefundIsImmediateWhileTheTrailAndStormBuildFreezingStacks() throws IOException {
        var slide = spell("stray", "snowshoe");
        var refund = effect(slide, "cooldown", "fletch");
        assertEquals("self", str(refund, "target", ""));
        assertTrue(bool(refund, "oncePerCast", false));
        assertTrue(ArenaSkills.EffectTarget.eligible(refund, true, false));
        assertFalse(ArenaSkills.EffectTarget.eligible(refund, false, true));
        assertEquals(1.5, num(refund, "seconds", 0), 0);
        assertEquals(3.6, dev.mobarena.fullmod.movement.MotionCurve.dashDistance(
                num(effect(slide, "dash", ""), "amount", 0)), 1e-6);
        var haste = effect(slide, "buff", "attack_haste");
        assertEquals(.25, num(haste, "amount", 0), 0);
        assertEquals(45, integer(haste, "duration", 0));
        var trail = obj(slide, "motionEffect");
        assertEquals("path", str(trail, "anchor", ""));
        assertEquals(1.65, num(trail, "radius", 0), 1e-6);
        assertEquals(154, DataJson.ranked(effect(trail, "damage", "magic"), 5, 100, 0), 1e-6);
        var storm = spell("stray", "thaw");
        for (var source : java.util.List.of(trail, storm)) {
            var frost = effect(source, "buff", "stray_frost_v19");
            assertEquals("enemy", str(frost, "target", ""));
            assertEquals(1, integer(frost, "stacks", 0));
            assertEquals(75, integer(frost, "duration", 0));
        }
        int stacks = integer(effect(spell("stray", "fletch"), "buff", MarksmanRework.FROST), "stacks", 0)
                + integer(effect(trail, "buff", MarksmanRework.FROST), "stacks", 0);
        assertFalse(MarksmanRework.canShatter(stacks, 100, 100));
        stacks += integer(effect(storm, "buff", MarksmanRework.FROST), "stacks", 0);
        assertTrue(MarksmanRework.canShatter(stacks, 100, 100));
        var chill = effect(storm, "buff", "attack_slow");
        assertTrue(bool(chill, "requireHit", false));
        assertEquals(30, integer(chill, "duration", 0));
        assertTrue(bool(effect(storm, "buff", "stray_frost_v19"), "requireHit", false));
    }

    @Test public void netRefreshesEachVictimsMarkOnEachDamagingPulse() throws IOException {
        var web = spell("spider_jockey", "palisade");
        var area = obj(web, "area");
        assertEquals("repeat", str(area, "hit", ""));
        int pulses = 1 + (integer(area, "duration", 0) - 1 - integer(area, "delay", 0))
                / integer(area, "every", 0);
        assertEquals(3, pulses);
        var rows = arr(web, "effects");
        assertEquals(2, rows.size());
        var pulse = rows.get(0).getAsJsonObject();
        var mark = rows.get(1).getAsJsonObject();
        assertEquals("damage", str(pulse, "type", ""));
        assertEquals("mark", str(mark, "key", ""));
        assertEquals("enemy", str(mark, "target", ""));
        assertTrue(bool(mark, "requireHit", false));
        assertFalse(bool(pulse, "oncePerCast", false));
        assertFalse(bool(mark, "oncePerCast", false));
        assertEquals(80, integer(mark, "duration", 0));
        UUID owner = new UUID(0, 0), first = new UUID(0, 1), second = new UUID(0, 2);
        assertNotEquals(ArenaSkills.EffectTarget.once(mark, 1, owner, first),
                ArenaSkills.EffectTarget.once(mark, 1, owner, second));
        assertEquals(714, pulses * DataJson.ranked(pulse, 3, 100, 0), 1e-6);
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
        assertEquals(1.78, num(obj(config, "finale"), "attackRatio", 0), 0);
        assertEquals(.75, num(obj(config, "slide"), "heroHitCooldownRefund", 0), 0);
        var magazine = obj(config, "magazine");
        assertEquals(.20, num(magazine, "slideBoost", 0) + 4 * num(magazine, "slideBoostPerRank", 0), 1e-6);
        var salvo = obj(spell("pillager", "curtain_salvo"), "salvo");
        assertEquals(825, 3 * DataJson.ranked(obj(salvo, "shotDamage"), 3, 100, 0)
                + DataJson.ranked(obj(salvo, "finalDamage"), 3, 100, 0), 1e-6);
    }
}
