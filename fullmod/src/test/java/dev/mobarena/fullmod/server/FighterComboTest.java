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
        for (String path : new String[]{"ender_dragon/landed_jaws", "guardian/prism", "piglin/bolt",
                "spider_jockey/notch", "warden/tap", "wither_skeleton/edge"}) {
            String[] ids = path.split("/");
            var hero = load("professions/" + ids[0]);
            var effects = array(obj(obj(hero, "skills"), ids[1]), "effects");
            var rewards = effects.asList().stream().map(e -> e.getAsJsonObject())
                    .filter(ArenaSkills.EffectTarget::impactMark).toList();
            assertEquals(path, 1, rewards.size());
            var reward = rewards.getFirst();
            assertFalse(path, ArenaSkills.EffectTarget.eligible(reward, true, false));
            assertTrue(path, ArenaSkills.EffectTarget.eligible(reward, false, true));
            assertEquals("target", str(obj(reward, "condition"), "subject", ""));
        }
        // Neither the claw's contact reward nor a flower field is a pre-hit enemy mark.
        assertFalse(ArenaSkills.EffectTarget.impactMark(effect(load("professions/zombie"), "rend", 2)));
        assertTrue(array(obj(obj(load("professions/bee"), "skills"), "dust"), "effects").asList().stream()
                .noneMatch(e -> ArenaSkills.EffectTarget.impactMark(e.getAsJsonObject())));
    }

    @Test public void zombieClawRefundsOnlyOneBiteAndDoesNotRequireAnArmorBreak() throws IOException {
        var hero = load("professions/zombie");
        var reward = effect(hero, "rend", 2);
        assertEquals("cooldown", str(reward, "type", ""));
        assertEquals("self", str(reward, "target", ""));
        assertEquals("lunge", str(reward, "key", ""));
        assertEquals(2, num(reward, "seconds", 0), 0);
        assertEquals("grab", str(effect(hero, "rend", 1), "key", ""));
        assertTrue(bool(effect(hero, "rend", 1), "grabToCenter", false));
        assertEquals("armor_break", str(effect(hero, "lunge", 2), "key", ""));
        assertFalse(ArenaSkills.EffectTarget.impactMark(reward));
        assertFalse(ArenaSkills.EffectTarget.eligible(reward, true, false));
        assertTrue(ArenaSkills.EffectTarget.eligible(reward, false, true));
        UUID owner = new UUID(0, 1);
        assertEquals(ArenaSkills.EffectTarget.once(reward, 2, owner, new UUID(0, 2)),
                     ArenaSkills.EffectTarget.once(reward, 2, owner, new UUID(0, 3)));
        double hp = stat(hero, "health", 18);
        assertEquals(5 * (7 + .003 * hp),
                ArenaSkills.zombieFrenzyHeal(hp / 2, hp, value(hero, "frenzy", 0, 18, 4)), .001);
    }

    @Test public void giantHammerScalesOneHitAndLocksControlAtRelease() throws IOException {
        var hero = load("professions/mutant_zombie");
        var q = obj(obj(hero, "skills"), "lunge");
        var charge = obj(q, "charge");
        var gate = obj(effect(hero, "lunge", 2), "condition");
        assertEquals("cast_time_at_least", str(gate, "type", ""));
        int threshold = integer(gate, "value", 0);
        assertEquals(11, threshold);
        int release = EngineClock.legacyTicksToEngine(threshold);
        assertFalse(SkillContactRules.timeReached(0, release - 1, release + 100, threshold));
        assertTrue(SkillContactRules.timeReached(0, release, release, threshold));
        assertEquals(1, num(charge, "minMultiplier", 0), 0);
        assertEquals(1.45, num(charge, "maxMultiplier", 0), 0);
        assertTrue(bool(charge, "scaleDamage", false));
        assertEquals(1, array(q, "effects").asList().stream()
                .filter(e -> "damage".equals(str(e.getAsJsonObject(), "type", ""))).count());
        double expected = 124 + .70 * stat(hero, "attack_damage", 6);
        assertEquals(expected, value(hero, "lunge", 1, 6, 3), .001);
        assertEquals(expected * 1.45, value(hero, "lunge", 1, 6, 3) * num(charge, "maxMultiplier", 0), .001);
    }

    @Test public void giantRockAndRecoveryStackFrenzyWhileTheShieldNeedsNoPriorStack() throws IOException {
        var hero = load("professions/mutant_zombie");
        var skills = obj(hero, "skills");
        var recovery = obj(skills, "ironhide");
        var shield = effect(hero, "ironhide", 1);
        var stack = effect(hero, "frenzy", 0);
        var rule = load("statuses/" + str(stack, "key", ""));
        assertTrue(bool(rule, "independentStacks", false));
        assertEquals(2, integer(rule, "maxStacks", -1));
        assertEquals("health_spent", str(obj(skills, "frenzy"), "trigger", ""));
        assertEquals(34, integer(obj(skills, "rend"), "healthCost", 0));
        assertEquals(32, integer(recovery, "healthCost", 0));
        assertTrue(integer(stack, "duration", 0) > integer(obj(recovery, "channel"), "durationTicks", 0));
        assertFalse(shield.has("condition"));
        var heal = effect(hero, "ironhide", 0);
        assertEquals("heal", str(heal, "type", ""));
        assertEquals(.16, num(obj(heal, "scaling"), "ownerMissingHealth", 0), .001);
        assertEquals("universal", str(shield, "shieldType", ""));
        assertEquals(70, integer(shield, "duration", 0));
        assertEquals(90 + .08 * stat(hero, "health", 6), value(hero, "ironhide", 1, 6, 1), .001);
    }

    @Test public void chainSetsUpRevengeStrikeButCannotRefundItself() throws IOException {
        var hero = load("professions/zombified_piglin");
        var chain = obj(obj(hero, "skills"), "drag");
        assertEquals(4, array(chain, "effects").size());
        var mark = effect(hero, "drag", 3);
        var gate = obj(effect(hero, "sword", 2), "condition");
        assertEquals("owned_buff", str(gate, "type", ""));
        assertEquals("target", str(gate, "subject", ""));
        assertEquals(str(mark, "key", ""), str(gate, "key", ""));
        assertTrue(bool(mark, "requireHit", false));
        assertEquals("pull", str(effect(hero, "drag", 1), "type", ""));
        assertFalse(effect(hero, "drag", 1).has("condition"));
        int duration = EngineClock.legacyTicksToEngine(integer(mark, "duration", 0));
        var sword = obj(obj(hero, "skills"), "sword");
        for (int rank = 1; rank <= 5; rank++) {
            assertTrue(SkillValues.cooldownTicks(chain, rank, 0, EngineClock.targetTps()) > duration);
            assertTrue(FrameProfile.of(sword).windupEngineTicks() < duration);
            double expected = 42 + 16 * (rank - 1) + .45 * stat(hero, "attack_damage", 18);
            assertEquals(expected, value(hero, "sword", 2, 18, rank), .001);
        }
    }

    @Test public void stompAlwaysGroundsAndFundsDashWhileAxeBranchesOnPreHitRage() throws IOException {
        var hero = load("professions/piglin_brute");
        var gate = obj(effect(hero, "axe", 4), "condition");
        assertEquals("cast_resource_at_least", str(gate, "type", ""));
        assertEquals(70, integer(gate, "value", 0));
        assertEquals(gate, obj(effect(hero, "axe", 3), "condition"));
        assertEquals(-30, integer(effect(hero, "axe", 4), "amount", 0));
        var gain = effect(hero, "axe", 5);
        assertEquals(22, integer(gain, "amount", 0));
        assertEquals("not", str(obj(gain, "condition"), "type", ""));
        assertEquals(gate, array(obj(gain, "condition"), "children").get(0));
        var control = effect(hero, "stamp", 1);
        assertEquals("grounded", str(control, "key", ""));
        assertFalse(control.has("condition"));
        assertTrue(bool(control, "requireHit", false));
        assertEquals(24, integer(control, "duration", 0));
        assertEquals(5, integer(effect(hero, "stamp", 2), "amount", -1)
                - integer(obj(obj(hero, "skills"), "stride"), "cost", 0));
        double expected = 188 + .72 * stat(hero, "attack_damage", 18);
        assertEquals(expected, value(hero, "stamp", 0, 18, 5), .001);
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
