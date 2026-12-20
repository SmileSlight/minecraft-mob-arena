package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.DataJson;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.SkillPresentation;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.data.SummonTypes;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.engine.EngineClock;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class ExpansionIllTest {
    private static JsonObject hero(String id) throws IOException {
        var path = "/data/mobarena/mobarena/professions/" + id + ".json";
        try (var stream = ExpansionIllTest.class.getResourceAsStream(path)) {
            assertNotNull(path, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject effect(JsonObject skill, String type, String target) {
        return arr(skill, "effects").asList().stream().map(e -> e.getAsJsonObject())
                .filter(e -> str(e, "type", "").equals(type) && str(e, "target", "").equals(target))
                .findFirst().orElseThrow();
    }

    private static JsonObject at(JsonObject skill, int index) {
        return arr(skill, "effects").get(index).getAsJsonObject();
    }

    @Test public void everyWindupHasOneTimingSourceAndUsesTheSameLevelGates() throws IOException {
        var windups = Map.of("evoker", List.of(300, 250, 300, 650), "vex", List.of(100, 50, 200, 220),
                "illusioner", List.of(190, 60, 260, 500), "witch", List.of(350, 200, 40, 500));
        for (String name : windups.keySet()) {
            var hero = hero(name);
            var skills = obj(hero, "skills");
            assertEquals(Set.of("passive", "q", "w", "e", "r"), skills.keySet());
            assertEquals(4, integer(obj(skills, "passive"), "maxRank", 0));
            int slot = 0;
            for (String id : List.of("q", "w", "e", "r")) {
                var skill = obj(skills, id);
                assertEquals(slot + 1, integer(skill, "slot", 0));
                var frame = FrameProfile.of(skill);
                assertNotNull(frame);
                int delay = integer(obj(skill, "area"), "delay", 0);
                int expected = windups.get(name).get(slot);
                assertEquals(name + "/" + id, expected, frame.windupMs());
                if (delay > 0) {
                    assertEquals(expected, delay * 50);
                    assertEquals(0, SkillPresentation.castWindup(skill));
                } else {
                    assertEquals(Math.round(expected / 50f), SkillPresentation.castWindup(skill));
                }
                assertTrue(frame.animRecoveryMs() > frame.logicRecoveryMs());
                assertTrue(SkillValues.cooldownSeconds(skill, slot == 3 ? 3 : 5) > 0);
                assertEquals(slot == 3 ? 3 : 5, SkillValues.learnedMaxRank(slot, skill));
                slot++;
            }
            for (int rank = 1; rank <= 3; rank++)
                assertEquals(1 + 5 * rank, SkillValues.requiredLevel(3, rank, obj(skills, "r")));
        }
    }

    @Test public void evokerSummonsFocusResistBreakAndFangsNeedNoMark() throws IOException {
        var h = hero("evoker");
        var skills = obj(h, "skills");
        String mark = str(at(obj(skills, "passive"), 0), "key", "");
        assertEquals("mr_break", mark);
        var q = obj(skills, "q");
        assertEquals(11.5, num(obj(q, "area"), "length", 0), .001);
        assertEquals(1, arr(q, "effects").size());
        var fangs = effect(q, "damage", "enemy");
        assertFalse(fangs.has("condition"));
        assertEquals(464, SkillValues.baseMagnitude(h, "evoker", "q", fangs, 5) + 200 * num(fangs, "apRatio", 0), .001);
        var blast = effect(obj(skills, "e"), "consume_summon_blast", "self");
        assertEquals(mark, str(blast, "statusKey", ""));
        assertFalse(bool(blast, "consume", true));
        var w = obj(skills, "w");
        assertTrue(TargetCastRules.groundPoint(w));
        var summon = effect(w, "summon", "self");
        var settings = obj(summon, "summon");
        assertTrue(SummonTypes.TYPES.contains(str(summon, "key", "")));
        assertFalse(settings.has("damage")); // A constant override would discard AP and rank scaling.
        assertEquals(mark, str(settings, "targetPriorityBuff", ""));
        assertEquals("attack", str(settings, "behavior", ""));
        int contacts = (integer(summon, "duration", 0) - 1) / integer(settings, "intervalTicks", 1);
        assertEquals(8, contacts * integer(summon, "count", 1));
        assertEquals(47, SkillValues.baseMagnitude(h, "evoker", "w", summon, 5)
                + 200 * num(summon, "apRatio", 0), .001);
    }

    @Test public void vexPhaseCanEmpowerTheCrossAndThreeHitCycleKeepsMeleeBudget() throws IOException {
        var h = hero("vex");
        var skills = obj(h, "skills");
        var base = obj(h, "stats");
        var growth = obj(h, "growth");
        double speed = num(base, "attack_speed", 0) + 17 * num(growth, "attack_speed", 0);
        double ad = num(base, "attack_damage", 0) + 17 * num(growth, "attack_damage", 0);
        assertEquals(1.186, speed, .0001);
        assertEquals(115.1, ad, .001);
        var passive = obj(skills, "passive");
        int hits = integer(passive, "attackEvery", 0);
        assertEquals(3, hits);
        var proc = effect(passive, "damage", "enemy");
        var heal = effect(passive, "heal", "self");
        double extra = SkillValues.baseMagnitude(h, "vex", "passive", proc, 4) + ad * num(proc, "adRatio", 0);
        double recovery = SkillValues.baseMagnitude(h, "vex", "passive", heal, 4) + ad * num(heal, "adRatio", 0);
        assertEquals(153.038277, speed * (ad + extra / hits), .001);
        assertEquals(16.014953, speed * recovery / hits, .001);
        var w = obj(skills, "w");
        var e = obj(skills, "e");
        var phase = effect(w, "buff", "self");
        assertEquals("ethereal", str(phase, "key", ""));
        assertEquals("cross", str(obj(e, "area"), "shape", ""));
        assertTrue(bool(obj(e, "area"), "diagonalCross", false));
        assertEquals("ethereal", str(e, "consumeBuff", ""));
        var haste = effect(e, "buff", "self");
        assertEquals("attack_haste", str(haste, "key", ""));
        assertEquals(.35, num(haste, "amount", 0), .001);
        assertTrue(bool(haste, "requireHit", false));
        for (var procEffect : List.of(at(e, 1), haste)) {
            var condition = obj(procEffect, "condition");
            assertEquals("consumed_buff", str(condition, "type", ""));
            assertEquals(str(phase, "key", ""), str(condition, "key", ""));
        }
        assertTrue(integer(phase, "duration", 0) * 50 > FrameProfile.of(w).logicRecoveryMs()
                + FrameProfile.of(w).activeMs() + FrameProfile.of(e).windupMs());
    }

    @Test public void vexBlinkRefundsDashOnContactWithoutRequiringResistBreak() throws IOException {
        var h = hero("vex");
        var skills = obj(h, "skills");
        var mark = effect(obj(skills, "q"), "buff", "enemy");
        assertEquals("mr_break", str(mark, "key", ""));
        assertEquals(60, integer(mark, "duration", 0));
        assertTrue(bool(mark, "requireHit", false));
        var r = obj(skills, "r");
        assertTrue(TargetCastRules.pointTarget(r));
        assertEquals(7.5, num(r, "targetRange", 0), .001);
        var blink = effect(r, "blink_strike", "enemy");
        assertSame(blink, at(r, 0));
        assertFalse(blink.has("scaling"));
        assertEquals("magic", str(blink, "key", ""));
        assertEquals(.85, num(blink, "apRatio", 0), .001);
        assertEquals(2, arr(r, "effects").size());
        for (int rank = 1; rank <= 3; rank++)
            assertEquals(140 + 70 * (rank - 1), SkillValues.baseMagnitude(h, "vex", "r", blink, rank), .001);
        var refund = effect(r, "cooldown", "self");
        assertTrue(bool(refund, "requireHit", false));
        assertTrue(bool(refund, "oncePerCast", false));
        assertFalse(refund.has("condition"));
        assertEquals("q", str(refund, "key", ""));
        assertEquals(4, num(refund, "seconds", 0), .001);
        assertFalse(ArenaSkills.EffectTarget.impactMark(refund));
        assertFalse(ArenaSkills.EffectTarget.eligible(refund, true, false));
        assertTrue(ArenaSkills.EffectTarget.eligible(refund, false, true));
    }

    @Test public void illusionerCanSwapOnceInSixSecondsAndCharmAtTheBlinkOrigin() throws IOException {
        var skills = obj(hero("illusioner"), "skills");
        var passive = obj(skills, "passive");
        assertEquals(3, integer(passive, "attackEvery", 0));
        var proc = effect(passive, "damage", "enemy");
        assertEquals("magic", str(proc, "key", ""));
        assertEquals(100, DataJson.ranked(proc, 4, 0, 100), 1e-6);
        var blink = obj(skills, "e");
        assertTrue(bool(blink, "blinkOverWall", false));
        assertTrue(TargetCastRules.directionalCursor(blink));
        assertEquals(3.8, num(effect(blink, "blink", "self"), "amount", 0), .001);
        var origin = obj(blink, "motionEffect");
        assertEquals("departure", str(origin, "anchor", ""));
        assertEquals(2.8, num(origin, "radius", 0), .001);
        assertEquals(169, DataJson.ranked(effect(origin, "damage", "enemy"), 5, 0, 100), 1e-6);
        var charm = effect(origin, "buff", "enemy");
        assertEquals("charm", str(charm, "key", ""));
        assertEquals(16, integer(charm, "duration", 0));
        var decoy = effect(blink, "summon", "self");
        assertEquals(90, integer(decoy, "duration", 0));
        assertEquals("decoy", str(obj(decoy, "summon"), "behavior", ""));
        assertEquals("owner_costume", str(obj(decoy, "summon"), "appearance", ""));
        assertTrue(bool(obj(decoy, "summon"), "atCaster", false));
        var w = obj(skills, "w");
        var swap = effect(w, "swap_decoy", "self");
        assertTrue(TargetCastRules.previewSelf(w));
        assertFalse(TargetCastRules.instantSelf(w));
        assertFalse(TargetCastRules.directionalCursor(w));
        assertEquals("blind", str(swap, "statusKey", ""));
        assertEquals(16, integer(swap, "statusDuration", 0));
        assertEquals(2.8, num(swap, "radius", 0), .001);
        assertEquals("invisible", str(at(w, 1), "key", ""));
        assertEquals(28, integer(at(w, 1), "duration", 0));
        assertEquals("haste", str(at(w, 2), "key", ""));
        assertEquals(28, integer(at(w, 2), "duration", 0));
        assertEquals(170, DataJson.ranked(swap, 5, 0, 100), 1e-6);
        var lifecycle = new SkillLifecycle();
        lifecycle.accepted("w", w, 0, false);
        long end = 6L * EngineClock.targetTps();
        assertTrue(lifecycle.recast("w", end - 1));
        assertFalse(lifecycle.recast("w", end));
        lifecycle.clear();
        lifecycle.accepted("w", w, 0, false);
        assertEquals(0, SkillLifecycle.cost(w, "cost", true), 0);
        var swapCast = w.deepCopy();
        assertTrue(SkillLifecycle.prepareLinkedRecast(swapCast));
        assertEquals(1, arr(swapCast, "effects").size());
        assertEquals("swap", str(effect(swapCast, "swap_decoy", "self"), "mode", ""));
        assertEquals(3, arr(w, "effects").size());
        assertFalse(swap.has("mode"));
        lifecycle.accepted("w", swapCast, end - 1, false);
        assertFalse(lifecycle.recast("w", end - 1));
        var army = obj(skills, "r");
        assertTrue(TargetCastRules.pointTarget(army));
        assertEquals(8.5, num(army, "targetRange", 0), .001);
        var encircle = effect(army, "hallucination_army", "enemy");
        assertEquals(120, integer(encircle, "duration", 0));
        assertEquals(308, DataJson.ranked(encircle, 3, 0, 100), 1e-6);
    }

    @Test public void witchSharesHealingAtTheLandingPointAndRotatesHerNextSplash() throws IOException {
        var skills = obj(hero("witch"), "skills");
        for (String key : List.of("w", "r")) {
            var spell = obj(skills, key);
            var self = effect(spell, "heal", "self");
            assertTrue(TargetCastRules.groundPoint(spell));
            assertTrue(bool(self, "useCenter", false));
            assertEquals(num(obj(spell, "area"), "radius", 0), num(self, "allyRadius", -1), .001);
            assertEquals(key.equals("w") ? 2 : 4, integer(self, "allyCount", 0));
            if ("w".equals(key)) assertEquals("lowest_health", str(self, "allyOrder", ""));
        }
        var area = obj(obj(skills, "r"), "area");
        assertEquals("repeat", str(area, "hit", ""));
        assertEquals(4, (integer(area, "duration", 0) - integer(area, "delay", 0)) / integer(area, "every", 1));
        var brew = effect(obj(skills, "e"), "brew_cycle", "self");
        assertEquals(300, integer(brew, "duration", 0));
        var q = obj(skills, "q");
        var splash = effect(q, "alchemical_splash", "self");
        assertEquals("mr_break", str(splash, "statusKey", ""));
        assertEquals(2.8, num(splash, "radius", 0), .001);
        var charges = new SkillLifecycle();
        charges.accepted("q", q, 0, false);
        charges.accepted("q", q, EngineClock.targetTps(), false);
        long ready = EngineClock.secondsToTicks(10.8);
        assertEquals(0, charges.charges("q", q, ready - 1));
        assertEquals(1, charges.charges("q", q, ready));
        assertEquals(2, charges.charges("q", q, ready * 2));
    }
}
