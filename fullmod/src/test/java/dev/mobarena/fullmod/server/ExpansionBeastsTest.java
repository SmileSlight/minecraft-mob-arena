package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.BasicAttackTiming;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.data.DataJson.*;
import static org.junit.Assert.*;

public final class ExpansionBeastsTest {
    private static JsonObject hero(String id) throws IOException {
        String path = "/data/mobarena/mobarena/professions/" + id + ".json";
        try (var stream = ExpansionBeastsTest.class.getResourceAsStream(path)) {
            assertNotNull(path, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject effect(JsonObject skills, String slot, int index) {
        return array(obj(skills, slot), "effects").get(index).getAsJsonObject();
    }

    private static int pulses(JsonObject skill) {
        var area = obj(skill, "area");
        assertEquals("repeat", str(area, "hit", ""));
        int duration = integer(area, "duration", 0) - integer(area, "delay", 0);
        return Math.ceilDiv(duration, integer(area, "every", 0));
    }

    @Test public void fourKitsHaveFourRankPassivesAndASeparateActionClock() throws IOException {
        for (String id : List.of("hoglin", "zoglin", "giant", "zombie_villager")) {
            var hero = hero(id);
            var skills = obj(hero, "skills");
            assertEquals(5, skills.size());
            var passive = obj(skills, str(hero, "passiveId", ""));
            assertEquals(4, integer(passive, "maxRank", -1));
            assertEquals(5, integer(passive, "levelStep", -1));
            assertEquals(!id.equals("zombie_villager"), bool(obj(hero, "weapon"), "unarmed", false));
            int slot = 0;
            for (String key : List.of("q", "w", "e", "r")) {
                var skill = obj(skills, key);
                assertEquals(++slot, integer(skill, "slot", -1));
                var frame = FrameProfile.of(skill);
                assertNotNull(frame);
                assertTrue(frame.animRecoveryMs() > frame.logicRecoveryMs());
                int delay = integer(obj(skill, "area"), "delay", 0);
                // A leap starts immediately and spends its windup in the air.
                if (TargetCastRules.cursorLanding(skill)) {
                    assertEquals(0, integer(obj(skill, "presentation"), "castWindup", -1));
                    assertEquals(delay * 50, frame.windupMs());
                    assertEquals(delay, frame.activeTicks());
                } else assertTrue(frame.windupMs() > 0);
                if (frame.windupSource().equals("area")) {
                    assertEquals(delay, frame.windupTicks());
                    assertEquals(0, integer(obj(skill, "presentation"), "castWindup", -1));
                } else assertEquals(frame.windupTicks(), integer(obj(skill, "presentation"), "castWindup", -1));
            }
            var ult = obj(skills, "r");
            assertEquals(3, SkillValues.learnedMaxRank(3, ult));
            for (int rank = 1; rank <= 3; rank++) assertEquals(1 + 5 * rank, SkillValues.requiredLevel(3, rank, ult));
        }
    }

    @Test public void hoglinFirstContactChasesAndTossesEnemiesBehindTheCaster() throws IOException {
        var skills = obj(hero("hoglin"), "skills");
        var dash = obj(skills, "e");
        var area = obj(dash, "area");
        assertEquals("follow", str(area, "anchor", ""));
        assertEquals("once", str(area, "hit", ""));
        assertEquals(6.5, num(obj(dash, "travel"), "distance", 0), 0);
        assertTrue(integer(area, "duration", 0) > integer(obj(dash, "travel"), "ticks", 0));
        var haste = effect(skills, "e", 1);
        assertFalse(ArenaSkills.EffectTarget.eligible(haste, true, false));
        assertTrue(ArenaSkills.EffectTarget.eligible(haste, false, true));
        assertTrue(bool(haste, "oncePerCast", false));
        var toss = effect(skills, "w", 0);
        assertEquals("skewer_toss", str(toss, "type", ""));
        assertTrue(V19SignatureMechanics.EFFECT_TYPES.contains("skewer_toss"));
        assertEquals("enemy", str(toss, "target", ""));
        assertEquals(2.5, num(toss, "throwDistance", 0), 0);
        assertEquals("physical", str(toss, "damageKey", ""));
        assertEquals(229, ranked(toss, 5, 100, 0), .001);
        assertEquals("slow", str(toss, "statusKey", ""));
        assertEquals(30, integer(toss, "statusDuration", 0));
        assertEquals(10, integer(toss, "duration", 0));
        var shred = effect(skills, "q", 1);
        assertEquals("armor_break", str(shred, "key", ""));
        assertTrue(bool(shred, "requireHit", false));
        var gate = obj(obj(skills, "passive"), "condition");
        assertEquals("buff", str(gate, "type", ""));
        assertEquals("target", str(gate, "subject", ""));
        assertEquals(shred.get("key"), gate.get("key"));
    }

    @Test public void zoglinShortLeapRespectsCursorAndBloodMistHasSixPulses() throws IOException {
        var zoglin = hero("zoglin");
        var skills = obj(zoglin, "skills");
        var leap = obj(skills, "e");
        assertTrue(TargetCastRules.cursorLanding(leap));
        assertEquals(2, TargetCastRules.landingPoint(leap, Vec3.ZERO, new Vec3(0, 4, 2)).z, .001);
        assertEquals(5, TargetCastRules.landingPoint(leap, Vec3.ZERO, new Vec3(0, 1, 20)).z, .001);
        assertEquals(integer(obj(leap, "travel"), "ticks", -1), integer(obj(leap, "area"), "delay", 0));
        var heal = effect(skills, "q", 1);
        assertFalse(ArenaSkills.EffectTarget.impactMark(heal));
        assertTrue(bool(heal, "requireHit", false));
        assertTrue(bool(heal, "oncePerCast", false));
        var state = new SkillLifecycle();
        state.accepted("e", leap, 0, false);
        long end = EngineClock.legacyTicksToEngine(60);
        assertTrue(state.recast("e", end - 1));
        assertFalse(state.recast("e", end));
        state.accepted("e", leap, end - 1, false);
        assertFalse(state.recast("e", end - 1));
        int count = pulses(obj(skills, "r"));
        assertEquals(6, count);
        var pulse = effect(skills, "r", 2);
        assertEquals("damage", str(pulse, "type", ""));
        assertEquals("creeper_slow_immune_v10", str(effect(skills, "r", 1), "key", ""));
        assertEquals(6 * (96 + .38 * 130), count * ranked(pulse, 3, 130, 0), .001);
        assertEquals(.05, num(obj(pulse, "scaling"), "ownerMissingHealth", 0), 1e-6);
        assertTrue(bool(effect(skills, "r", 0), "oncePerCast", false));
        // Compare the same base damage at full health before the live missing-health bonus.
        double ad = num(obj(zoglin, "stats"), "attack_damage", 0) + 17 * num(obj(zoglin, "growth"), "attack_damage", 0);
        double vamp = ranked(effect(skills, "r", 0), 3, ad, 0);
        double minionScale = num(obj(skills, "r"), "nonHeroVampMultiplier", 1);
        assertEquals(.28, vamp, 1e-6);
        assertEquals(.25, minionScale, 1e-6);
        assertEquals(36 * (96 + .38 * ad) * .28 * .25,
                6 * count * ranked(pulse, 3, ad, 0) * vamp * minionScale, .001);
        for (String slot : List.of("passive", "q", "w", "e"))
            assertFalse(obj(skills, slot).has("nonHeroVampMultiplier"));
    }

    @Test public void giantEarnsATimedAntiProjectileShieldOnAnUnprimedBasic() throws IOException {
        var giant = hero("giant");
        var skills = obj(giant, "skills");
        var passive = obj(skills, "passive");
        assertEquals("attack", str(passive, "trigger", ""));
        assertTrue(bool(passive, "hostileTrigger", false));
        assertFalse(passive.has("condition"));
        assertEquals(1, array(passive, "effects").size());
        var plate = effect(skills, "passive", 0);
        assertTrue(bool(plate, "projectileOnly", false));
        assertEquals("physical", str(plate, "shieldType", ""));
        assertEquals("timed", str(plate, "shieldMode", ""));
        assertEquals("replace", str(plate, "stackPolicy", ""));
        var stats = obj(giant, "stats");
        int tps = EngineClock.targetTps();
        int period = (int) (tps / num(stats, "attack_speed", 0));
        int swing = BasicAttackTiming.ofEngine(period, false, obj(giant, "weapon"), false).windupTicks();
        // At base speed and zero tenacity an available melee strike must land before each status expires.
        var statuses = java.util.Map.of("w", "taunt", "e", "grounded", "r", "airborne");
        for (String slot : statuses.keySet()) {
            var control = effect(skills, slot, 1);
            assertEquals("enemy", str(control, "target", ""));
            assertTrue(bool(control, "requireHit", false));
            assertEquals(statuses.get(slot), str(control, "key", ""));
            var frame = FrameProfile.of(obj(skills, slot));
            int contact = frame.activeEngineTicks() + frame.logicRecoveryEngineTicks() + swing;
            assertTrue(slot, contact < EngineClock.legacyTicksToEngine(integer(control, "duration", 0)));
        }
        assertEquals(6 * tps, SkillValues.cooldownTicks(passive, 1, 0, tps));
        var shield = effect(skills, "passive", 0);
        assertEquals("shield", str(shield, "type", ""));
        assertEquals("self", str(shield, "target", ""));
        assertEquals(70, integer(shield, "duration", 0));
        double ratio = num(obj(shield, "scaling"), "ownerMaxHealth", 0);
        double hp = num(stats, "health", 0);
        assertEquals(80 + .08 * hp, ranked(shield, 1, 0, 0) + ratio * hp, .001);
        hp += 17 * num(obj(giant, "growth"), "health", 0);
        assertEquals(170 + .08 * hp, ranked(shield, 4, 0, 0) + ratio * hp, .001);
    }

    @Test public void giantSlowsAttackSpeedOnHitAndLeavesAVisibleEscapeWindow() throws IOException {
        var giant = hero("giant");
        var skills = obj(giant, "skills");
        var slow = effect(skills, "q", 1);
        assertEquals("attack_slow", str(slow, "key", ""));
        assertFalse(slow.has("condition"));
        assertTrue(bool(slow, "requireHit", false));
        assertEquals(.32, num(slow, "amount", 0), .001);
        assertEquals(44, integer(slow, "duration", 0));
        var ult = obj(skills, "r");
        assertEquals(700, FrameProfile.of(ult).windupMs());
        var area = obj(ult, "area");
        Vec3 forward = new Vec3(0, 0, 1);
        assertTrue(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, forward, forward.scale(8), .65));
        assertFalse(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, forward, new Vec3(7, 0, 1), .65));

        // One hit per spell. No items, runes or mitigation.
        var base = obj(giant, "stats");
        var growth = obj(giant, "growth");
        double hp = num(base, "health", 0) + 17 * num(growth, "health", 0);
        double ad = num(base, "attack_damage", 0) + 17 * num(growth, "attack_damage", 0);
        double hpRatio = 0, damage = 0;
        for (String slot : List.of("q", "w", "e", "r")) {
            var spell = obj(skills, slot);
            for (var entry : array(spell, "effects")) {
                var hit = entry.getAsJsonObject();
                if (!str(hit, "type", "").equals("damage")) continue;
                hpRatio += num(obj(hit, "scaling"), "ownerMaxHealth", 0);
                damage += ranked(hit, integer(spell, "maxRank", 0), ad, 0);
            }
        }
        assertEquals(.08, hpRatio, 1e-6);
        assertEquals(280, ranked(effect(skills, "r", 0), 3, 0, 0), 0);
        assertEquals(720 + 2.2 * ad + .08 * hp, damage + hpRatio * hp, .001);
    }

    @Test public void villagerPaysForTwoTargetHealingAndCanSetUpOneRootPerFoe() throws IOException {
        var skills = obj(hero("zombie_villager"), "skills");
        assertEquals("support_hit", str(obj(skills, "passive"), "trigger", ""));
        assertEquals(32, num(obj(skills, "w"), "healthCost", 0), 0);
        for (String slot : List.of("w", "r")) {
            var heal = effect(skills, slot, 0);
            assertEquals("self", str(heal, "target", ""));
            assertTrue(bool(heal, "useCenter", false));
            assertEquals(slot.equals("w") ? 2 : 4, integer(heal, "allyCount", 0));
            assertEquals(slot.equals("w") ? 2.8 : 3.5, num(heal, "allyRadius", -1), .001);
            assertEquals(slot.equals("w") ? 2.75 : 3.5, num(obj(obj(skills, slot), "area"), "radius", 0), .001);
        }
        assertEquals(4, pulses(obj(skills, "r")));
        var area = obj(obj(skills, "r"), "area");
        var payout = obj(effect(skills, "r", 0), "condition");
        var attack = obj(effect(skills, "r", 1), "condition");
        assertEquals("cast_time_at_least", str(payout, "type", ""));
        assertEquals(integer(area, "delay", -1) + 2 * integer(area, "every", -1), integer(payout, "value", 0));
        assertEquals("not", str(attack, "type", ""));
        assertEquals(payout, array(attack, "children").get(0));
        var root = effect(skills, "r", 2);
        assertTrue(bool(root, "requireHit", false));
        assertEquals(str(effect(skills, "q", 1), "key", ""), str(obj(root, "condition"), "key", "-"));
        assertTrue(bool(root, "oncePerCast", false));
        assertFalse(bool(root, "onceAcrossTargets", false));
    }
}
