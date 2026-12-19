package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.Test;

import static dev.mobarena.fullmod.data.DataJson.*;
import static org.junit.Assert.*;

/** Unitemized, before resistances. Level six uses Q3 / W1 / E1 / R1. */
public final class FighterComboTest {
    private static JsonObject load(String path) throws IOException {
        try (var input = FighterComboTest.class.getResourceAsStream("/data/mobarena/mobarena/" + path + ".json")) {
            assertNotNull(path, input);
            return JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject effect(JsonObject hero, String id, int index) {
        return array(obj(obj(hero, "skills"), id), "effects").get(index).getAsJsonObject();
    }

    private static double stat(JsonObject hero, String stat, int level) {
        return num(obj(hero, "stats"), stat, 0) + (level - 1) * num(obj(hero, "growth"), stat, 0);
    }

    private static double value(JsonObject hero, String id, int index, int level, int rank) {
        var row = effect(hero, id, index);
        return SkillValues.baseMagnitude(hero, str(hero, "id", ""), id, row, rank)
                + num(row, "adRatio", 0) * stat(hero, "attack_damage", level)
                + num(obj(row, "scaling"), "ownerMaxHealth", 0) * stat(hero, "health", level);
    }

    @Test public void onlyPriorMarksQualifyForRewardsAfterDeathClearsTheTarget() throws IOException {
        for (String path : new String[]{"zombie/rend", "blaze/updraft", "ender_dragon/landed_jaws",
                "piglin/bolt", "silverfish/masonry", "wither/brand"}) {
            String[] ids = path.split("/");
            var hero = load("professions/" + ids[0]);
            var effects = array(obj(obj(hero, "skills"), ids[1]), "effects");
            var rewards = effects.asList().stream().map(e -> e.getAsJsonObject())
                    .filter(ArenaSkills.EffectTarget::impactMark).toList();
            assertEquals(path, 1, rewards.size());
            assertFalse(path, ArenaSkills.EffectTarget.eligible(rewards.getFirst(), true, false));
            assertTrue(path, ArenaSkills.EffectTarget.eligible(rewards.getFirst(), false, true));
        }
        // The chain needs a successful new slow. The flower needs the caster inside the field.
        assertFalse(ArenaSkills.EffectTarget.impactMark(effect(load("professions/zombified_piglin"), "drag", 5)));
        assertTrue(array(obj(obj(load("professions/bee"), "skills"), "dust"), "effects").asList().stream()
                .noneMatch(e -> ArenaSkills.EffectTarget.impactMark(e.getAsJsonObject())));
    }

    @Test public void zombieCanOnlyRefundOneBitePerClawCastAndMustOwnTheBreak() throws IOException {
        var hero = load("professions/zombie");
        var reward = effect(hero, "rend", 3);
        var gate = obj(reward, "condition");
        assertEquals("cooldown", str(reward, "type", ""));
        assertEquals("self", str(reward, "target", ""));
        assertEquals("lunge", str(reward, "key", ""));
        assertEquals(2, num(reward, "seconds", 0), 0);
        assertEquals("owned_buff", str(gate, "type", ""));
        assertEquals("target", str(gate, "subject", ""));
        assertEquals(str(effect(hero, "lunge", 3), "key", ""), str(gate, "key", ""));
        assertFalse(ArenaSkills.EffectTarget.eligible(reward, true, false));
        assertTrue(ArenaSkills.EffectTarget.eligible(reward, false, true));
        UUID owner = new UUID(0, 1);
        assertEquals(ArenaSkills.EffectTarget.once(reward, 3, owner, new UUID(0, 2)),
                     ArenaSkills.EffectTarget.once(reward, 3, owner, new UUID(0, 3)));
        double hp = stat(hero, "health", 18);
        assertEquals(5 * (7 + .003 * hp),
                ArenaSkills.zombieFrenzyHeal(hp / 2, hp, value(hero, "frenzy", 0, 18, 4)), .001);
    }

    @Test public void giantHammerReservesTheSecondHitForTheFinalChargeTick() throws IOException {
        var hero = load("professions/mutant_zombie");
        var q = obj(obj(hero, "skills"), "lunge");
        var charge = obj(q, "charge");
        var gate = obj(effect(hero, "lunge", 4), "condition");
        assertEquals("cast_strength_at_least", str(gate, "type", ""));
        double full = num(charge, "maxMultiplier", 0);
        double previous = full - (full - num(charge, "minMultiplier", 1))
                / EngineClock.legacyTicksToEngine(integer(charge, "maxTicks", 1));
        assertEquals(full, num(gate, "value", 0), 1e-8);
        assertTrue(previous + 1e-8 < num(gate, "value", 0));
        assertTrue(bool(charge, "scaleDamage", true));
        double base = value(hero, "lunge", 1, 6, 3);
        double hp = stat(hero, "health", 6);
        double expected = 75 + .3 * stat(hero, "attack_damage", 6) + .02 * hp;
        assertEquals(expected * 1.2, base * 1.2, .001);
        assertEquals((expected + 25 + .01 * hp) * 1.4, (base + value(hero, "lunge", 4, 6, 3)) * full, .001);
    }

    @Test public void giantHasTimeToFinishTheTwoStackShieldAfterThrowingARock() throws IOException {
        var hero = load("professions/mutant_zombie");
        var skills = obj(hero, "skills");
        var recovery = obj(skills, "ironhide");
        var shield = effect(hero, "ironhide", 1);
        var gate = obj(shield, "condition");
        var stack = effect(hero, "frenzy", 0);
        var rule = load("statuses/" + str(stack, "key", ""));
        assertTrue(bool(rule, "independentStacks", false));
        assertEquals("health_spent", str(obj(skills, "frenzy"), "trigger", ""));
        assertEquals(34, integer(obj(skills, "rend"), "healthCost", 0));
        assertEquals(32, integer(recovery, "healthCost", 0));
        assertTrue(integer(stack, "duration", 0) > integer(obj(recovery, "channel"), "durationTicks", 0));
        assertEquals(str(stack, "key", ""), str(gate, "key", ""));
        assertEquals("self", str(gate, "subject", ""));
        assertEquals(2, integer(gate, "value", 0));
        assertEquals("universal", str(shield, "shieldType", ""));
        assertEquals(50, integer(shield, "duration", 0));
        assertEquals(45 + .03 * stat(hero, "health", 6), value(hero, "ironhide", 1, 6, 1), .001);
    }

    @Test public void unmarkedHeroChainCanPullBeforeTheMarkExpiresAtEveryRank() throws IOException {
        var hero = load("professions/zombified_piglin");
        var chain = obj(obj(hero, "skills"), "drag");
        var refund = effect(hero, "drag", 5);
        var gate = obj(refund, "condition");
        var tests = array(gate, "children");
        assertEquals("all", str(gate, "type", ""));
        assertEquals(obj(effect(hero, "drag", 4), "condition"), tests.get(0));
        assertEquals("level_at_least", str(tests.get(1).getAsJsonObject(), "type", ""));
        assertEquals("target", str(tests.get(1).getAsJsonObject(), "subject", ""));
        assertEquals("owned_buff", str(tests.get(2).getAsJsonObject(), "type", ""));
        assertEquals("slow", str(tests.get(2).getAsJsonObject(), "key", ""));
        assertEquals("drag", str(refund, "key", ""));
        assertFalse(ArenaSkills.EffectTarget.eligible(refund, true, false));
        int mark = EngineClock.legacyTicksToEngine(integer(effect(hero, "drag", 6), "duration", 0));
        for (int rank = 1; rank <= 5; rank++) {
            int cd = SkillValues.cooldownTicks(chain, rank, 0, EngineClock.targetTps());
            assertTrue(cd > mark);
            double secondHit = Math.ceil(cd * (1 - num(refund, "percent", 0))) + FrameProfile.of(chain).windupEngineTicks();
            assertTrue(secondHit + EngineClock.targetTps() * .5 < mark);
        }
    }

    @Test public void stompUsesPreHitRageAndPreservesTheImmediateDash() throws IOException {
        var hero = load("professions/piglin_brute");
        var gate = obj(effect(hero, "stamp", 4), "condition");
        assertEquals("cast_resource_at_least", str(gate, "type", ""));
        assertEquals(70, integer(gate, "value", 0));
        assertEquals("grounded", str(effect(hero, "stamp", 1), "key", ""));
        assertEquals(gate, obj(effect(hero, "stamp", 1), "condition"));
        var slow = effect(hero, "stamp", 5);
        assertEquals("slow", str(slow, "key", ""));
        assertEquals("not", str(obj(slow, "condition"), "type", ""));
        assertEquals(gate, array(obj(slow, "condition"), "children").get(0));
        assertEquals(integer(obj(obj(hero, "skills"), "stride"), "cost", 0),
                integer(effect(hero, "stamp", 2), "amount", -1));
        double opener = value(hero, "stamp", 0, 18, 5);
        double expected = 109 + .40 * stat(hero, "attack_damage", 18);
        assertEquals(expected, opener, .001);
        assertEquals(expected + 44, opener + value(hero, "stamp", 4, 18, 5), .001);
    }

    @Test public void mountedChargeRewardsMomentumWithoutDoublingTheTerminalHit() throws IOException {
        var hero = load("professions/skeleton_horse_rider");
        var state = new RiderMomentum();
        state.run(5);
        state.hit("scabbard");
        state.hit("edge");
        var row = effect(hero, "sentence", 0);
        assertEquals("true", str(row, "key", ""));
        assertFalse(bool(row, "finishOnly", false));
        assertTrue(bool(effect(hero, "sentence", 1), "finishOnly", false));
        double ad = stat(hero, "attack_damage", 18);
        double damage = SkillValues.baseMagnitude(hero, "skeleton_horse_rider", "sentence", row, 3)
                + ad * state.attackMultiplier() * num(row, "adRatio", 0);
        assertEquals((180 + .35 * ad * 1.35) * 1.4, damage * state.chargeMultiplier(), .001);
    }
}
