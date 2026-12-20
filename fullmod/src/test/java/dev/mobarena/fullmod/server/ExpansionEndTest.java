package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.SkillAimProfile;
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
                assertEquals(delay > 0 ? "area" : "cast", frame.windupSource());
                assertEquals(Math.round(frame.windupMs() / 50.0), delay + casting);
                assertEquals(frame.windupTicks(), delay + casting);
                assertTrue(frame.animRecoveryMs() > frame.logicRecoveryMs());
                assertTrue(SkillValues.cooldownSeconds(spell, ranks) > 0);
                ++slot;
            }
        }
    }

    @Test public void projectileTimingAndPierceBudgetAgreeWithSpellbook() throws IOException {
        var shell = obj(obj(kit("shulker"), "q"), "area");
        var shellRules = ProjectileRules.of(shell, false);
        assertTrue(shellRules.blockByWalls());
        assertTrue(shellRules.stopsAfter(0));
        var wind = kit("breeze");
        var path = obj(obj(wind, "q"), "area");
        var windRules = ProjectileRules.of(path, false);
        assertTrue(windRules.blockByWalls());
        assertFalse(windRules.stopsAfter(4));
        assertEquals("return", str(path, "obstacle", ""));
        assertEquals("per_leg", str(path, "hit", ""));
        assertEquals(9.2 + .72, SkillAimProfile.pathReach(path), .001);
        var vertices = arr(path, "path");
        assertEquals(3, vertices.size());
        assertEquals(0, integer(vertices.get(0).getAsJsonObject(), "tick", -1));
        assertEquals(9.2, num(vertices.get(1).getAsJsonObject(), "z", 0), .001);
        assertEquals(8, integer(vertices.get(1).getAsJsonObject(), "tick", -1));
        assertEquals(17, integer(vertices.get(2).getAsJsonObject(), "tick", -1));
        assertEquals(0, num(vertices.get(2).getAsJsonObject(), "z", -1), 0);
        for (int scale : new int[]{1, 3, 6}) {
            int moves = ProjectileRules.flightTicks(integer(shell, "duration", 0), scale) - 1;
            assertEquals(10.5, moves * num(shell, "speed", 0) / scale, 1e-6);
            assertEquals(17 * scale + 1, ProjectileRules.flightTicks(integer(path, "duration", 0), scale));
        }
        var refund = effect(wind, "q", 1);
        assertEquals("e", str(refund, "key", ""));
        assertEquals(2, num(refund, "seconds", 0), 0);
        assertTrue(bool(refund, "requireHit", false));
        assertTrue(bool(refund, "oncePerCast", false));
        assertTrue(bool(refund, "onceAcrossTargets", false));
        var gate = obj(refund, "condition");
        assertEquals("all", str(gate, "type", ""));
        var checks = arr(gate, "children");
        assertEquals("returning", str(checks.get(0).getAsJsonObject(), "type", ""));
        assertEquals("level_at_least", str(checks.get(1).getAsJsonObject(), "type", ""));
    }

    @Test public void shellPeelsWithAllyShieldAndTheWellPullsTowardTheCastPoint() throws IOException {
        var shell = kit("shulker");
        assertTrue(TargetCastRules.groundPoint(obj(shell, "w")));
        assertTrue(TargetCastRules.groundPoint(obj(shell, "r")));
        var well = effect(shell, "r", 1);
        assertTrue(bool(well, "grabToCenter", false));
        assertEquals("grab", str(well, "key", ""));
        assertEquals("grounded", str(effect(shell, "r", 2), "key", ""));
        assertEquals(36, integer(effect(shell, "r", 2), "duration", 0));
        var lift = effect(shell, "w", 1);
        assertEquals("airborne", str(lift, "key", ""));
        assertEquals(20, integer(lift, "duration", 0));
        assertTrue(bool(lift, "requireHit", false));
        var shield = effect(shell, "w", 2);
        assertEquals("shield", str(shield, "type", ""));
        assertTrue(bool(shield, "useCenter", false));
        assertTrue(bool(shield, "requireHit", false));
        assertTrue(bool(shield, "oncePerCast", false));
        assertEquals("lowest_health", str(shield, "allyOrder", ""));
        assertEquals(1, integer(shield, "allyCount", 0));
        assertEquals(.65, num(shield, "soloShieldScale", 0), 0);
        assertEquals(170, SkillValues.baseMagnitude(new JsonObject(), "shulker", "w", shield, 5), .001);
        for (int i = 0; i < 2; i++) {
            String target = i == 0 ? "self" : "ally";
            assertEquals(target, str(effect(shell, "e", i), "target", ""));
            assertEquals("soft", str(effect(shell, "e", i), "key", ""));
            JsonObject ward = effect(shell, "e", 2 + i);
            assertEquals(target, str(ward, "target", ""));
            assertEquals(122, SkillValues.baseMagnitude(new JsonObject(), "shulker", "e", ward, 5), .001);
        }
    }

    @Test public void miteFocusEnablesAmbushAndAttachmentRequiresAnEnemy() throws IOException {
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
        assertEquals("buff", str(mark, "type", ""));
        assertEquals("target", str(mark, "subject", ""));
        assertEquals("duelist_focus_v18", str(mark, "key", ""));
        assertEquals(str(mark, "key", ""), str(effect(mite, "e", 1), "key", ""));
        var wall = checks.get(1).getAsJsonObject();
        assertEquals("solid_wall_nearby", str(wall, "type", ""));
        assertEquals("target", str(wall, "subject", ""));
        assertEquals(.8, num(wall, "value", 0), .001);
        var attach = obj(mite, "w");
        assertTrue(TargetCastRules.pointTarget(attach));
        assertFalse(TargetCastRules.instantSelf(attach));
        assertFalse(TargetCastRules.directionOnlyMove(attach));
        assertEquals(4.5, num(attach, "targetRange", 0), 0);
        var detach = attach.deepCopy();
        assertTrue(SkillLifecycle.prepareLinkedRecast(detach));
        assertFalse(TargetCastRules.pointTarget(detach));
        assertFalse(detach.has("targetRange"));
        assertEquals(1, arr(detach, "effects").size());
        assertEquals("detach", str(arr(detach, "effects").get(0).getAsJsonObject(), "mode", ""));
        var parasite = effect(mite, "w", 0);
        assertEquals("enemy", str(parasite, "target", ""));
        assertEquals("parasite_attach", str(parasite, "type", ""));
        assertTrue(V19SignatureMechanics.EFFECT_TYPES.contains("parasite_attach"));
        assertEquals("magic", str(parasite, "damageKey", ""));
        assertEquals("endermite_gnaw_armor_v19", str(parasite, "statusKey", ""));
        assertEquals(40, integer(parasite, "duration", 0));
        assertEquals(182, SkillValues.baseMagnitude(new JsonObject(), "endermite", "w", parasite, 5), 0);
        assertEquals(.72, num(parasite, "adRatio", 0), 0);
        for (String id : List.of("q", "w")) {
            var recast = obj(obj(mite, id), "recast");
            assertEquals(2, integer(recast, "count", 0));
            assertEquals(id.equals("q") ? 50 : 40, integer(recast, "windowTicks", 0));
        }
        var bite = effect(mite, "q", 1);
        assertFalse(bite.has("condition"));
        assertEquals("armor_break", str(bite, "key", ""));
        assertTrue(bool(bite, "requireHit", false));
        assertTrue(TargetCastRules.pointTarget(obj(mite, "r")));
        var finisher = effect(mite, "r", 0);
        assertEquals("blink_strike", str(finisher, "type", ""));
        double missing = 3000 * num(obj(finisher, "scaling"), "targetMissingHealth", 0);
        assertEquals(180, ArenaSkills.capMonsterScaling(finisher, false, missing), .001);
        assertEquals(300, ArenaSkills.capMonsterScaling(finisher, true, missing), .001);
    }

    @Test public void bothRushesCoverTheWholeFlightAndContactAnEnemyOnlyOnce() throws IOException {
        for (String hero : List.of("breeze", "creaking")) {
            var kit = kit(hero);
            var move = obj(kit, "e");
            var travel = obj(move, "travel");
            var area = obj(move, "area");
            assertEquals("follow", str(area, "anchor", ""));
            assertEquals("once", str(area, "hit", ""));
            boolean breeze = hero.equals("breeze");
            assertEquals(breeze ? 4.8 : 5, num(travel, "distance", 0) * SkillValues.movementScale(move), 0);
            assertEquals(breeze ? 7 : 8, integer(travel, "ticks", 0));
            assertEquals(integer(travel, "ticks", 0) + 1, integer(area, "duration", 0));
            if (breeze) {
                assertEquals(2, integer(obj(move, "recast"), "count", 0));
                assertEquals(60, integer(obj(move, "recast"), "windowTicks", 0));
                var reset = effect(kit, "r", 2);
                assertEquals("e", str(reset, "key", ""));
                assertTrue(bool(reset, "requireHit", false));
                assertEquals(1, num(reset, "percent", 0), 0);
            } else {
                assertEquals("knockback", str(effect(kit, "e", 1), "type", ""));
                var root = effect(kit, "q", 1);
                assertEquals("root", str(root, "key", ""));
                var unseen = obj(root, "condition");
                assertEquals("not", str(unseen, "type", ""));
                var seen = arr(unseen, "children").get(0).getAsJsonObject();
                assertEquals("looking_at", str(seen, "type", ""));
                assertEquals(65, integer(seen, "angle", 0));
                assertEquals(seen, obj(effect(kit, "r", 1), "condition"));
                assertEquals(unseen, obj(effect(kit, "r", 2), "condition"));
                assertEquals("slow", str(effect(kit, "r", 1), "key", ""));
                assertEquals("fear", str(effect(kit, "r", 2), "key", ""));
            }
            assertEquals(hero.equals("breeze"), TargetCastRules.groundPoint(obj(kit, "r")));
        }
    }
}
