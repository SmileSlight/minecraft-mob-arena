package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.SkillPresentation;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.data.SummonTypes;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.movement.MotionCurve;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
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
        for (String name : List.of("evoker", "vex", "illusioner", "witch")) {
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
                assertEquals(frame.windupMs(), (delay + SkillPresentation.castWindup(skill)) * 50);
                assertTrue(frame.animRecoveryMs() > frame.logicRecoveryMs());
                assertTrue(SkillValues.cooldownSeconds(skill, slot == 3 ? 3 : 5) > 0);
                assertEquals(slot == 3 ? 3 : 5, SkillValues.learnedMaxRank(slot, skill));
                slot++;
            }
            for (int rank = 1; rank <= 3; rank++)
                assertEquals(1 + 5 * rank, SkillValues.requiredLevel(3, rank, obj(skills, "r")));
        }
    }

    @Test public void evokerSummonsPrioritizeExactlyTheMarkThatEnablesBonusFangs() throws IOException {
        var h = hero("evoker");
        var skills = obj(h, "skills");
        String mark = str(at(obj(skills, "passive"), 0), "key", "");
        var bonus = obj(at(obj(skills, "q"), 1), "condition");
        assertEquals("owned_buff", str(bonus, "type", ""));
        assertEquals(mark, str(bonus, "key", ""));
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

    @Test public void vexPhaseCanCoverTheConeAndThreeHitCycleKeepsMeleeBudget() throws IOException {
        var h = hero("vex");
        var skills = obj(h, "skills");
        var base = obj(h, "stats");
        var growth = obj(h, "growth");
        double speed = num(base, "attack_speed", 0) + 17 * num(growth, "attack_speed", 0);
        double ad = num(base, "attack_damage", 0) + 17 * num(growth, "attack_damage", 0);
        assertEquals(1.2023, speed, .0001);
        var passive = obj(skills, "passive");
        int hits = integer(passive, "attackEvery", 0);
        assertEquals(3, hits);
        var proc = effect(passive, "damage", "enemy");
        var heal = effect(passive, "heal", "self");
        double extra = SkillValues.baseMagnitude(h, "vex", "passive", proc, 4) + ad * num(proc, "adRatio", 0);
        double recovery = SkillValues.baseMagnitude(h, "vex", "passive", heal, 4) + ad * num(heal, "adRatio", 0);
        assertEquals(164.6, speed * (ad + extra / hits), .2);
        assertEquals(16.54, speed * recovery / hits, .1);
        var w = obj(skills, "w");
        var e = obj(skills, "e");
        var phase = effect(w, "buff", "self");
        assertEquals("ethereal", str(phase, "key", ""));
        assertEquals(str(phase, "key", ""), str(obj(at(e, 2), "condition"), "key", ""));
        assertTrue(integer(phase, "duration", 0) * 50 > FrameProfile.of(w).logicRecoveryMs()
                + FrameProfile.of(w).activeMs() + FrameProfile.of(e).windupMs());
    }

    @Test public void vexBlinkRequiresOwnActiveArmorBreakAndContactEvenForLethalRefunds() throws IOException {
        var h = hero("vex");
        var skills = obj(h, "skills");
        var mark = effect(obj(skills, "q"), "buff", "enemy");
        assertEquals("armor_break", str(mark, "key", ""));
        assertEquals(60, integer(mark, "duration", 0));
        assertTrue(bool(mark, "requireHit", false));
        var r = obj(skills, "r");
        assertTrue(TargetCastRules.pointTarget(r));
        assertEquals(7.5, num(r, "targetRange", 0), .001);
        var blink = effect(r, "blink_strike", "enemy");
        assertSame(blink, at(r, 0));
        assertFalse(blink.has("scaling"));
        var bonus = effect(r, "damage", "enemy");
        assertEquals("magic", str(bonus, "key", ""));
        for (int rank = 1; rank <= 3; rank++)
            assertEquals(50 + 35 * (rank - 1), SkillValues.baseMagnitude(h, "vex", "r", bonus, rank), .001);
        var refund = effect(r, "cooldown", "self");
        for (var reward : List.of(bonus, refund)) {
            var requirement = obj(reward, "condition");
            assertTrue(bool(reward, "requireHit", false));
            assertEquals("owned_buff", str(requirement, "type", ""));
            assertEquals("target", str(requirement, "subject", ""));
            assertEquals(str(mark, "key", ""), str(requirement, "key", ""));
        }
        assertEquals("self", str(refund, "recipient", ""));
        assertEquals("q", str(refund, "key", ""));
        assertEquals(3, num(refund, "seconds", 0), .001);
        assertTrue(ArenaSkills.EffectTarget.impactMark(refund));
        assertFalse(ArenaSkills.EffectTarget.eligible(refund, true, false));
        assertTrue(ArenaSkills.EffectTarget.eligible(refund, false, true));
    }

    @Test public void illusionerHasADamageableCostumeDoubleAndThreeContactArrow() throws IOException {
        var skills = obj(hero("illusioner"), "skills");
        var passive = obj(skills, "passive");
        assertEquals(3, integer(passive, "attackEvery", 0));
        var blind = effect(passive, "buff", "enemy");
        assertEquals("blind", str(blind, "key", ""));
        assertEquals(8, integer(blind, "duration", 0));
        var escapeBlind = effect(obj(skills, "e"), "buff", "enemy");
        assertEquals("blind", str(escapeBlind, "key", ""));
        assertEquals(16, integer(escapeBlind, "duration", 0));
        var w = obj(skills, "w");
        var model = obj(at(w, 0), "summon");
        assertFalse(TargetCastRules.instantSelf(w));
        assertEquals(15, TargetCastRules.rushDistance("illusioner", at(w, 0)), .001);
        assertEquals("owner_costume", str(model, "appearance", ""));
        assertEquals("decoy", str(model, "behavior", ""));
        assertEquals("invisible", str(at(w, 1), "key", ""));
        assertTrue(integer(model, "rushTicks", 0) > integer(at(w, 1), "duration", 0));
        var area = obj(obj(skills, "q"), "area");
        var projectile = ProjectileRules.of(area, false);
        assertFalse(projectile.stopsAfter(1));
        assertTrue(projectile.stopsAfter(2));
        for (int scale : List.of(1, 3, 6)) {
            int steps = ProjectileRules.flightTicks(integer(area, "duration", 0), scale) - 1;
            assertEquals(10, steps * num(area, "speed", 0) / scale, .001);
        }
        var recoil = effect(obj(skills, "e"), "recoil", "self");
        assertEquals(3.2, MotionCurve.dashDistance(num(recoil, "amount", 0)), .001);
    }

    @Test public void witchHasFourPulsesAndOnlyHealsHerselfInTheSelectedArea() throws IOException {
        var skills = obj(hero("witch"), "skills");
        for (String key : List.of("w", "r")) {
            var spell = obj(skills, key);
            var self = effect(spell, "heal", "self");
            var ally = effect(spell, "heal", "ally");
            assertEquals("own_area", str(obj(self, "condition"), "type", ""));
            assertEquals(key, str(obj(self, "condition"), "key", ""));
            for (String scalar : List.of("amount", "perRank", "apRatio"))
                assertEquals(num(ally, scalar, -1), num(self, scalar, -2), .001);
        }
        var area = obj(obj(skills, "r"), "area");
        assertEquals("repeat", str(area, "hit", ""));
        assertEquals(4, (integer(area, "duration", 0) - integer(area, "delay", 0)) / integer(area, "every", 1));
        var silence = obj(at(obj(skills, "e"), 1), "condition");
        assertEquals("owned_buff", str(silence, "type", ""));
        assertEquals("poison", str(silence, "key", ""));
    }
}
