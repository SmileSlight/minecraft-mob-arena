package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.SkillPresentation;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.data.SkillValues;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class FuseAndMagmaTest {
    private static JsonObject hero(String id) throws IOException {
        try (var stream = FuseAndMagmaTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/professions/" + id + ".json")) {
            assertNotNull(id, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject effect(JsonObject skill, String type, String key) {
        return arr(skill, "effects").asList().stream().map(e -> e.getAsJsonObject())
                .filter(e -> type.equals(str(e, "type", "")) && key.equals(str(e, "key", "")))
                .findFirst().orElseThrow(() -> new AssertionError(type + " " + key));
    }

    @Test public void fullChargeAndWarningsUseOneClock() throws IOException {
        for (String id : List.of("creeper", "charged_creeper")) {
            boolean electric = id.equals("charged_creeper");
            var hero = hero(id);
            assertEquals(120, integer(obj(hero, "resource"), "decayAfterCombatTicks", 0));
            var q = obj(obj(hero, "skills"), "spark");
            var charge = obj(q, "charge");
            assertTrue(bool(charge, "autoRelease", false) && bool(charge, "cooldownOnCancel", false));
            assertEquals(25, integer(charge, "maxTicks", 0));
            var area = SkillShapeGeometry.resolveArea(q, num(charge, "maxMultiplier", 0));
            assertEquals(electric ? 2.6 : 4.2, num(area, "radius", 0), .001);
            assertEquals(electric ? 0 : 3, SkillPresentation.castWindup(q) + integer(area, "delay", 0));
            assertEquals(electric ? 6.5 : 6, SkillValues.cooldownSeconds(q, 5), .001);
            var ult = obj(obj(hero, "skills"), "overload");
            var field = obj(ult, "area");
            int delay = electric ? 22 : 16;
            assertEquals(electric, bool(field, "diagonalCross", false));
            assertEquals(delay, integer(field, "delay", 0));
            assertEquals(delay + 1, integer(field, "duration", 0));
            assertEquals(delay * 50, FrameProfile.of(ult).windupMs());
            assertEquals(0, SkillPresentation.castWindup(ult));
        }
    }

    @Test public void sprintStartsAtOnceAndPaysTwelveRankedPulses() throws IOException {
        var hero = hero("creeper");
        var skills = obj(hero, "skills");
        var sprint = obj(skills, "leap");
        assertFalse(sprint.has("startBuff"));
        var speed = effect(sprint, "buff", "creeper_burning_run_v8");
        var immune = effect(sprint, "buff", "creeper_slow_immune_v10");
        for (var status : List.of(speed, immune)) {
            assertTrue(bool(status, "firstPulse", false));
            assertEquals(48, integer(status, "duration", 0));
        }
        var area = obj(sprint, "area");
        int hits = 0;
        for (int t = integer(area, "delay", 0); t < integer(area, "duration", 0); t += integer(area, "every", 1)) hits++;
        assertEquals(12, hits);
        var powder = effect(sprint, "resource", "");
        assertFalse(bool(powder, "firstPulse", false));
        for (int rank = 1; rank <= 5; rank++) {
            assertEquals(.27 + .03 * rank, SkillValues.baseMagnitude(hero, "creeper", "leap", speed, rank), .001);
            assertEquals(21.6 + 7.2 * rank, SkillValues.baseMagnitude(hero, "creeper", "leap", powder, rank) * hits, .001);
        }
        var ult = obj(skills, "overload");
        var gate = obj(effect(ult, "buff", "ignite"), "condition");
        assertEquals(gate.get("key"), ult.get("consumeBuff"));
        for (String key : List.of("armor_break", "mr_break", "slow"))
            assertEquals(gate, obj(effect(ult, "buff", key), "condition"));
        var knock = obj(effect(ult, "knockback", ""), "condition");
        assertEquals("not", str(knock, "type", ""));
        assertEquals(gate, arr(knock, "children").get(0));
    }

    @Test public void movingSmokeCannotChainBlindOrPayForEachVictim() throws IOException {
        var skill = obj(obj(hero("creeper"), "skills"), "leap");
        var area = obj(skill, "area");
        assertEquals("follow", str(area, "anchor", ""));
        assertEquals("sphere", str(area, "shape", ""));
        assertEquals("sight", str(area, "occlusion", "sight"));
        assertEquals(2.2, num(area, "radius", 0), .001);
        assertEquals(4, integer(area, "delay", -1));
        assertEquals(4, integer(area, "every", -1));
        var blind = effect(skill, "buff", "blind");
        assertEquals("enemy", str(blind, "target", ""));
        assertEquals(13, integer(blind, "duration", -1));
        assertFalse(bool(blind, "firstPulse", false));
        assertTrue(bool(blind, "oncePerCast", false));
        assertEquals(1, arr(skill, "effects").asList().stream()
                .filter(e -> "enemy".equals(str(e.getAsJsonObject(), "target", ""))).count());
        var owner = new UUID(0, 1);
        var first = new UUID(0, 2);
        var late = new UUID(0, 3);
        int index = arr(skill, "effects").asList().indexOf(blind);
        var attempted = new HashSet<ArenaSkills.EffectTarget>();
        assertTrue(attempted.add(ArenaSkills.EffectTarget.once(blind, index, owner, first)));
        assertTrue(attempted.add(ArenaSkills.EffectTarget.once(blind, index, owner, late)));
        assertFalse(attempted.add(ArenaSkills.EffectTarget.once(blind, index, owner, first)));
        var powder = effect(skill, "resource", "");
        assertTrue(ArenaSkills.EffectTarget.eligible(powder, true, false));
        assertFalse(ArenaSkills.EffectTarget.eligible(powder, false, false));
    }

    @Test public void botsCanSprintIntoContactOrBlindAtPointBlank() throws IOException {
        var skill = obj(obj(hero("creeper"), "skills"), "leap");
        double radius = MatchBotCombat.reach(skill, 2.8);
        assertEquals(2.2, radius, .001);
        assertTrue(MatchBotCombat.smokePriority(1.6, radius, false) > 60);
        assertTrue(MatchBotCombat.smokePriority(4, radius, false) > 60);
        assertTrue(MatchBotCombat.smokePriority(6, radius, false) > 0);
        assertEquals(0, MatchBotCombat.smokePriority(1.6, radius, true));
        assertEquals(0, MatchBotCombat.smokePriority(9, radius, false));
        assertTrue(MatchBotCombat.forwardEscape("creeper/leap"));
    }

    @Test public void lightningNeedsChargeAndOnlyPullsAndStunsAtOuterRange() throws IOException {
        var skills = obj(hero("charged_creeper"), "skills");
        var passive = obj(skills, "anger_hit");
        assertEquals(40, integer(passive, "interval", 0));
        assertEquals(40, integer(obj(passive, "condition"), "value", 0));
        assertEquals(50, integer(effect(passive, "buff", "charged_static_v6"), "duration", 0));
        var dash = obj(skills, "leap");
        var start = effect(dash, "resource", "");
        assertTrue(bool(start, "firstPulse", false) && bool(start, "oncePerCast", false));
        assertEquals(15, integer(start, "amount", 0));
        var q = obj(skills, "spark");
        assertEquals(obj(effect(q, "chain_damage", "magic"), "condition"), obj(effect(q, "buff", "stun"), "condition"));
        var ult = obj(skills, "overload");
        var gate = obj(effect(ult, "damage", "true"), "condition");
        assertEquals("all", str(gate, "type", ""));
        assertEquals(ult.get("consumeBuff"), arr(gate, "children").get(0).getAsJsonObject().get("key"));
        var range = arr(gate, "children").get(1).getAsJsonObject();
        assertEquals("distance_at_least", str(range, "type", ""));
        assertEquals(1.5, num(range, "value", 0), .001);
        assertEquals(gate, obj(effect(ult, "pull", ""), "condition"));
        assertEquals(gate, obj(effect(ult, "buff", "stun"), "condition"));
        var knock = obj(effect(ult, "knockback", ""), "condition");
        assertEquals("not", str(knock, "type", ""));
        assertEquals(gate, arr(knock, "children").get(0));
    }

    @Test public void magmaJumpArrivesBeforeLandingCheckAndBothHitsDealMagicDamage() throws IOException {
        var skills = obj(hero("magma_cube"), "skills");
        var jump = obj(skills, "spring");
        var travel = obj(jump, "travel");
        var landing = obj(jump, "area");
        assertEquals(7.15, num(travel, "distance", 0) * SkillValues.movementScale(jump), .001);
        assertEquals(9, integer(travel, "ticks", 0));
        assertEquals(integer(travel, "ticks", 0), integer(landing, "delay", -1));
        assertTrue(integer(landing, "duration", 0) > integer(landing, "delay", 0));
        var smash = obj(skills, "splash");
        assertEquals(jump.get("linkedPassive"), smash.get("linkedPassive"));
        var wave = effect(smash, "damage", "magic");
        assertEquals(.02, num(obj(wave, "scaling"), "ownerMaxHealth", 0), .0001);
        assertEquals(.22, num(wave, "apRatio", 0), .0001);
        assertTrue(bool(effect(smash, "knockback", ""), "oncePerCast", false));
        assertEquals(11, integer(effect(smash, "buff", "stun"), "duration", 0));
        assertEquals(0, integer(obj(skills, "vent"), "healthCost", 0));
        var pool = obj(skills, "caldera");
        assertEquals(.35, num(effect(pool, "damage", "magic"), "centerDamageBonus", 0), .0001);
        assertEquals(20, integer(effect(pool, "buff", "exposed"), "duration", 0));
    }
}
