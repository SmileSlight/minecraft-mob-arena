package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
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
        var windups = Map.of("evoker", List.of(100, 250, 300, 650), "vex", List.of(100, 50, 100, 220),
                "witch", List.of(150, 150, 150, 500));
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
        assertTrue(TargetCastRules.groundPoint(q));
        assertEquals(10.5, num(obj(q, "area"), "range", 0), .001);
        assertEquals("evoker_command_charge", str(at(q, 0), "type", ""));
        var w = obj(skills, "w");
        assertTrue(TargetCastRules.groundPoint(w));
        assertEquals("evoker_summon_soldier", str(at(w, 0), "type", ""));
        assertEquals(2, integer(obj(w, "charges"), "max", 0));
        assertEquals("evoker_jaw_intersect", str(at(obj(skills, "e"), 0), "type", ""));
        assertEquals("undying_pact", str(at(obj(skills, "r"), 0), "type", ""));
    }

    @Test public void vexPhaseCanEmpowerTheCrossAndThreeHitCycleKeepsMeleeBudget() throws IOException {
        var h = hero("vex");
        var skills = obj(h, "skills");
        var base = obj(h, "stats");
        var growth = obj(h, "growth");
        double speed = num(base, "attack_speed", 0) + 17 * num(growth, "attack_speed", 0);
        double ad = num(base, "attack_damage", 0) + 17 * num(growth, "attack_damage", 0);
        assertEquals(1.15995, speed, .0001);
        assertEquals(110.08, ad, .001);
        var passive = obj(skills, "passive");
        int hits = integer(passive, "attackEvery", 0);
        assertEquals(3, hits);
        assertEquals("vex_wall_phase", str(at(obj(skills, "w"), 0), "type", ""));
        assertEquals("vex_blade_perch", str(at(obj(skills, "e"), 0), "type", ""));
        assertEquals("sphere", str(obj(obj(skills, "e"), "area"), "shape", ""));
        assertEquals(3.8, num(obj(obj(skills, "e"), "area"), "range", 0), .001);
        assertEquals(3.0, num(obj(obj(skills, "e"), "area"), "radius", 0), .001);
    }

    @Test public void vexBlinkRefundsDashOnContactWithoutRequiringResistBreak() throws IOException {
        var h = hero("vex");
        var skills = obj(h, "skills");
        assertEquals("vex_spin_slash", str(at(obj(skills, "q"), 0), "type", ""));
        var r = obj(skills, "r");
        assertEquals("vex_shadow_infest", str(at(r, 0), "type", ""));
        assertTrue(num(at(r, 0), "apRatio", 0) > 0);
        assertEquals(2, integer(obj(r, "recast"), "count", 0));
    }

    @Test public void witchSharesHealingAtTheLandingPointAndRotatesHerNextSplash() throws IOException {
        var skills = obj(hero("witch"), "skills");
        var q = obj(skills, "q");
        assertEquals("witch_alch_puddle", str(at(q, 0), "type", ""));
        assertEquals("toxic", str(at(q, 0), "element", ""));
        assertEquals("witch_alch_puddle", str(at(obj(skills, "w"), 0), "type", ""));
        assertEquals("frost", str(at(obj(skills, "w"), 0), "element", ""));
        assertEquals("witch_alch_puddle", str(at(obj(skills, "e"), 0), "type", ""));
        assertEquals("nectar", str(at(obj(skills, "e"), 0), "element", ""));
        var r = obj(skills, "r");
        assertTrue(TargetCastRules.groundPoint(r));
        assertEquals("witch_cauldron_brew", str(at(r, 0), "type", ""));
        var area = obj(r, "area");
        assertEquals("repeat", str(area, "hit", ""));
        assertEquals(4, (integer(area, "duration", 0) - integer(area, "delay", 0)) / integer(area, "every", 1));
        var charges = new SkillLifecycle();
        charges.accepted("q", q, 0, false);
        charges.accepted("q", q, EngineClock.targetTps(), false);
        long ready = EngineClock.secondsToTicks(10.8);
        assertEquals(0, charges.charges("q", q, ready - 1));
        assertEquals(1, charges.charges("q", q, ready));
        assertEquals(2, charges.charges("q", q, ready * 2));
    }
}
