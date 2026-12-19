package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.SkillPresentation;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.data.TargetCastRules;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

/** Check the release data against the same targeting, projectile and frame calculations used by combat. */
public final class ExpansionEndTest {
    private static JsonObject kit(String hero) throws IOException {
        String path = "/data/mobarena/mobarena/professions/" + hero + ".json";
        try (var source = ExpansionEndTest.class.getResourceAsStream(path)) {
            assertNotNull(path, source);
            var data = JsonParser.parseReader(new InputStreamReader(source, StandardCharsets.UTF_8)).getAsJsonObject();
            return obj(data, "skills");
        }
    }

    private static JsonObject effect(JsonObject kit, String skill, int index) {
        return arr(obj(kit, skill), "effects").get(index).getAsJsonObject();
    }

    @Test public void eachSpellHasOneWindupAndCancelableFollowThrough() throws IOException {
        for (String hero : List.of("shulker", "endermite", "breeze", "creaking")) {
            var skills = kit(hero);
            assertEquals(4, integer(obj(skills, "passive"), "maxRank", 0));
            assertTrue(bool(obj(skills, "passive"), "hostileTrigger", false));
            int slot = 0;
            for (String key : List.of("q", "w", "e", "r")) {
                var spell = obj(skills, key);
                assertEquals(slot + 1, integer(spell, "slot", 0));
                int ranks = SkillValues.learnedMaxRank(slot, spell);
                assertEquals(slot == 3 ? 3 : 5, ranks);
                assertEquals(slot == 3 ? 16 : 9, SkillValues.requiredLevel(slot, ranks, spell));
                var frame = FrameProfile.of(spell);
                assertNotNull(frame);
                int delay = integer(obj(spell, "area"), "delay", 0);
                int casting = SkillPresentation.castWindup(spell);
                assertTrue((delay > 0) ^ (casting > 0));
                assertEquals((delay + casting) * 50, frame.windupMs());
                assertTrue(frame.animRecoveryMs() > frame.logicRecoveryMs());
                assertTrue(SkillValues.cooldownSeconds(spell, ranks) > 0);
                ++slot;
            }
        }
    }

    @Test public void projectileTimingAndPierceBudgetAgreeWithSpellbook() throws IOException {
        for (String hero : List.of("shulker", "breeze")) {
            boolean shell = hero.equals("shulker");
            var area = obj(obj(kit(hero), "q"), "area");
            var rules = ProjectileRules.of(area, false);
            assertTrue(rules.blockByWalls());
            for (int scale : new int[]{1, 3, 6}) {
                int moves = ProjectileRules.flightTicks(integer(area, "duration", 0), scale) - 1;
                assertEquals(shell ? 10.5 : 9.5, moves * num(area, "speed", 0) / scale, 1e-6);
            }
            assertEquals(shell, rules.stopsAfter(0));
            if (!shell) assertFalse(rules.stopsAfter(3));
            assertTrue(rules.stopsAfter(4));
        }
    }

    @Test public void shellPeelsWithAllyShieldAndTheWellPullsTowardTheCastPoint() throws IOException {
        var shell = kit("shulker");
        assertTrue(TargetCastRules.groundPoint(obj(shell, "w")));
        assertTrue(TargetCastRules.groundPoint(obj(shell, "r")));
        var well = effect(shell, "r", 1);
        assertTrue(bool(well, "grabToCenter", false));
        assertEquals("grab", str(well, "key", ""));
        assertEquals("slow", str(effect(shell, "r", 2), "key", ""));
        assertEquals("slow", str(obj(effect(shell, "w", 1), "condition"), "key", ""));
        assertEquals("airborne", str(effect(shell, "w", 2), "key", ""));
        for (int i = 0; i < 2; i++) {
            String target = i == 0 ? "self" : "ally";
            assertEquals(target, str(effect(shell, "e", i), "target", ""));
            assertEquals("soft", str(effect(shell, "e", i), "key", ""));
            JsonObject ward = effect(shell, "e", 2 + i);
            assertEquals(target, str(ward, "target", ""));
            assertEquals(122, SkillValues.baseMagnitude(new JsonObject(), "shulker", "e", ward, 5), .001);
        }
    }

    @Test public void miteOpensWithFreeBlinkButNeedsAnEnemyToFinish() throws IOException {
        var mite = kit("endermite");
        var passive = obj(mite, "passive");
        assertEquals("attack", str(passive, "trigger", ""));
        assertFalse(passive.has("attackEvery"));
        assertEquals(3.5, SkillValues.cooldownSeconds(passive, 4), .001);
        var gate = obj(passive, "condition");
        assertEquals("any", str(gate, "type", ""));
        var checks = arr(gate, "children");
        assertEquals(2, checks.size());
        var mark = checks.get(0).getAsJsonObject();
        assertEquals("owned_buff", str(mark, "type", ""));
        assertEquals("target", str(mark, "subject", ""));
        assertEquals("mark", str(mark, "key", ""));
        assertEquals(str(mark, "key", ""), str(effect(mite, "e", 2), "key", ""));
        var wall = checks.get(1).getAsJsonObject();
        assertEquals("solid_wall_nearby", str(wall, "type", ""));
        assertEquals("target", str(wall, "subject", ""));
        assertEquals(.8, num(wall, "value", 0), .001);
        assertFalse(TargetCastRules.pointTarget(obj(mite, "w")));
        assertFalse(TargetCastRules.instantSelf(obj(mite, "w")));
        assertTrue(TargetCastRules.directionOnlyMove(obj(mite, "w")));
        assertEquals(5.2, num(effect(mite, "w", 0), "amount", 0) * SkillValues.movementScale(obj(mite, "w")), .001);
        assertTrue(TargetCastRules.pointTarget(obj(mite, "r")));
        var bonus = obj(effect(mite, "q", 1), "condition");
        assertEquals("any", str(bonus, "type", ""));
        assertEquals(2, arr(bonus, "children").size());
        assertTrue(bool(effect(mite, "q", 1), "requireHit", false));
        var sources = List.of(effect(mite, "e", 1), effect(mite, "passive", 0));
        for (int i = 0; i < sources.size(); i++) {
            var check = arr(bonus, "children").get(i).getAsJsonObject();
            assertEquals("owned_buff", str(check, "type", ""));
            assertEquals("target", str(check, "subject", ""));
            assertEquals(str(sources.get(i), "key", ""), str(check, "key", ""));
        }
        var finisher = effect(mite, "r", 0);
        assertEquals("blink_strike", str(finisher, "type", ""));
        double missing = 3000 * num(obj(finisher, "scaling"), "targetMissingHealth", 0);
        assertEquals(180, ArenaSkills.capMonsterScaling(finisher, false, missing), .001);
        assertEquals(420, ArenaSkills.capMonsterScaling(finisher, true, missing), .001);
    }

    @Test public void bothRushesCoverTheWholeFlightAndContactAnEnemyOnlyOnce() throws IOException {
        for (String hero : List.of("breeze", "creaking")) {
            var kit = kit(hero);
            var move = obj(kit, "e");
            var travel = obj(move, "travel");
            var area = obj(move, "area");
            assertEquals("follow", str(area, "anchor", ""));
            assertEquals("once", str(area, "hit", ""));
            assertEquals(5, num(travel, "distance", 0) * SkillValues.movementScale(move), 0);
            assertEquals(integer(travel, "ticks", 0) + 1, integer(area, "duration", 0));
            assertEquals("slow", str(obj(effect(kit, "q", 1), "condition"), "key", ""));
            assertEquals("slow", str(hero.equals("breeze") ? effect(kit, "e", 1) : effect(kit, "w", 2), "key", ""));
            assertEquals(hero.equals("breeze"), TargetCastRules.groundPoint(obj(kit, "r")));
        }
    }
}
