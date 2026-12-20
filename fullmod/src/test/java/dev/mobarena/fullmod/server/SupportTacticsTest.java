package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.FeedbackProfile;
import dev.mobarena.fullmod.data.SkillPresentation;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class SupportTacticsTest {
    private static JsonObject kit(String id) throws IOException {
        try (var stream = SupportTacticsTest.class.getResourceAsStream("/data/mobarena/mobarena/professions/" + id + ".json")) {
            assertNotNull(id, stream);
            return obj(JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject(), "skills");
        }
    }

    private static JsonObject effect(JsonObject skill, String key) {
        return arr(skill, "effects").asList().stream().map(e -> e.getAsJsonObject())
                .filter(e -> key.equals(str(e, "key", str(e, "type", "")))).findFirst().orElseThrow();
    }

    private static void before(JsonObject skill, JsonObject first, JsonObject second) {
        var effects = arr(skill, "effects").asList();
        assertTrue(effects.indexOf(first) >= 0 && effects.indexOf(first) < effects.indexOf(second));
    }

    private static void targetHas(JsonObject rule, String key) {
        var condition = obj(rule, "condition");
        assertEquals("buff", str(condition, "type", ""));
        assertEquals("target", str(condition, "subject", ""));
        assertEquals(key, str(condition, "key", ""));
        assertEquals(1, integer(condition, "value", 0));
    }

    private static void reward(JsonObject skill, JsonObject effect) {
        before(skill, effect(skill, "magic"), effect);
        // Scanning an ally first must not lose a later qualifying contact.
        assertTrue(bool(effect, "requireHit", false));
        assertFalse(ArenaSkills.EffectTarget.eligible(effect, true, false));
        assertTrue(ArenaSkills.EffectTarget.eligible(effect, false, true));
        assertTrue(bool(effect, "oncePerCast", false));
        assertEquals("self", str(effect, "target", ""));
    }

    private static List<Integer> pulses(JsonObject skill) {
        var area = obj(skill, "area");
        int until = EngineClock.legacyTicksToEngine(integer(area, "duration", 0));
        int step = EngineClock.legacyTicksToEngine(integer(area, "every", 1));
        var times = new ArrayList<Integer>();
        for (int t = EngineClock.legacyTicksToEngine(integer(area, "delay", 0)); t < until; t += step)
            times.add((int) EngineClock.engineTicksToLegacy(t));
        return times;
    }

    @Test public void prismChecksForAnEarlierFractureBeforeApplyingItsOwn() throws IOException {
        var skills = kit("guardian");
        var q = obj(skills, "thread");
        var gate = obj(effect(q, "mr_break"), "condition");
        assertEquals("cast_time_at_least", str(gate, "type", ""));
        assertEquals(List.of(40), pulses(q).stream().filter(t -> t >= integer(gate, "value", 0)).toList());
        var prism = obj(skills, "prism");
        var refund = effect(prism, "thread");
        reward(prism, refund);
        targetHas(refund, "mr_break");
        assertTrue(ArenaSkills.EffectTarget.impactMark(refund));
        before(prism, refund, effect(prism, "mr_break"));
        assertEquals(3, num(refund, "seconds", 0), 0);
        assertTrue(SkillValues.cooldownSeconds(q, 5) > num(refund, "seconds", 0));
        var area = obj(prism, "area");
        assertEquals(num(area, "length", 0), num(obj(area, "ricochet"), "totalLength", -1), 0);
    }

    @Test public void deathRayDisarmsOnDirectHitAndTheVortexRepeatsItsPull() throws IOException {
        var skills = kit("elder_guardian");
        var ray = obj(skills, "ray");
        var disarm = effect(ray, "disarm");
        assertFalse(disarm.has("condition"));
        assertTrue(bool(disarm, "requireHit", false));
        assertEquals(11, integer(disarm, "duration", 0));
        assertEquals("once", str(obj(ray, "area"), "hit", ""));
        before(ray, effect(ray, "magic"), disarm);
        var fatigue = effect(ray, "attack_slow");
        assertTrue(bool(fatigue, "requireHit", false));
        assertEquals(.32, num(fatigue, "amount", 0), .001);
        assertEquals(32, integer(fatigue, "duration", 0));
        assertEquals(40, integer(effect(obj(skills, "spines"), "attack_slow"), "duration", 0));
        var wall = effect(obj(skills, "reef"), "stone_brick_wall");
        assertTrue(arr(wall, "contactBuffs").asList().stream()
                .anyMatch(e -> "attack_slow".equals(str(e.getAsJsonObject(), "key", ""))));
        var vortex = obj(skills, "sanctum");
        assertEquals("repeat", str(obj(vortex, "area"), "hit", ""));
        assertEquals(List.of(0, 20, 40), pulses(vortex));
        var pull = effect(vortex, "pull");
        assertTrue(bool(pull, "radial", false));
        assertEquals(1.5, num(pull, "amount", 0), .001);
        assertFalse(bool(pull, "oncePerCast", false));
        assertFalse(arr(vortex, "effects").asList().stream()
                .anyMatch(e -> "heal".equals(str(e.getAsJsonObject(), "type", ""))));
    }

    @Test public void liftedShellProtectsOneTeammateAtTheImpactPoint() throws IOException {
        var lift = obj(kit("shulker"), "w");
        var shield = effect(lift, "shield");
        reward(lift, shield);
        assertFalse(shield.has("condition"));
        assertEquals(20, integer(effect(lift, "airborne"), "duration", 0));
        assertTrue(bool(shield, "useCenter", false));
        assertEquals(2.2, num(obj(lift, "area"), "radius", 0), .001);
        assertEquals(4.5, num(shield, "allyRadius", 0), .001);
        assertEquals(1, integer(shield, "allyCount", 0));
        assertEquals("lowest_health", str(shield, "allyOrder", ""));
        assertEquals(.65, num(shield, "soloShieldScale", 0), .001);
        assertTrue(FeedbackProfile.read(lift).benefitReturnVfx().enabled());
    }

    @Test public void witchBrewsTwoStoredFlasksAndRecoversHealingOnlyFromHerOwnPoison() throws IOException {
        var skills = kit("witch");
        var passive = obj(skills, "passive");
        assertEquals("attack", str(passive, "trigger", ""));
        assertTrue(bool(passive, "hostileTrigger", false));
        var poison = obj(passive, "condition");
        assertEquals("owned_buff", str(poison, "type", ""));
        assertEquals("target", str(poison, "subject", ""));
        assertEquals("poison", str(poison, "key", ""));
        assertEquals(1, integer(poison, "value", 0));
        assertEquals(8, integer(effect(passive, "resource"), "amount", 0));
        assertEquals(2, integer(effect(passive, "resource"), "perRank", 0));
        assertEquals(2.5, num(effect(passive, "w"), "seconds", 0), 0);
        var q = obj(skills, "q");
        assertTrue(V19SignatureMechanics.EFFECT_TYPES.contains("alchemical_splash"));
        assertTrue(V19SignatureMechanics.EFFECT_TYPES.contains("brew_cycle"));
        var bottle = effect(q, "alchemical_splash");
        assertEquals(2.8, num(bottle, "radius", 0), .001);
        assertEquals(num(bottle, "radius", 0), num(obj(q, "area"), "radius", 0), 0);
        assertTrue(bool(bottle, "oncePerCast", false));
        assertEquals("mr_break", str(bottle, "statusKey", ""));
        assertEquals(2, integer(obj(q, "charges"), "max", 0));
        assertEquals(10.8, num(obj(q, "charges"), "rechargeSeconds", 0), .001);
        assertEquals(300, integer(effect(obj(skills, "e"), "brew_cycle"), "duration", 0));
        var r = obj(skills, "r");
        var grievous = effect(r, "grievous");
        assertTrue(bool(grievous, "requireHit", false));
        assertFalse(grievous.has("condition"));
        assertEquals(List.of(10, 30, 50, 70), pulses(r));
        assertTrue(bool(effect(r, "heal"), "useCenter", false));
        var w = obj(skills, "w");
        for (var benefit : List.of(effect(w, "heal"), effect(w, "haste"))) {
            assertTrue(bool(benefit, "useCenter", false));
            assertEquals(2, integer(benefit, "allyCount", 0));
            assertEquals("lowest_health", str(benefit, "allyOrder", ""));
            assertEquals(2.6, num(benefit, "allyRadius", 0), .001);
        }
        assertEquals(.24, num(effect(w, "haste"), "amount", 0), .001);
    }

    @Test public void villagerRepaysOneHealthCostAndSplitsThePactIntoTwoHalves() throws IOException {
        var skills = kit("zombie_villager");
        var flask = obj(skills, "w");
        var refund = arr(flask, "effects").get(2).getAsJsonObject();
        reward(flask, refund);
        assertFalse(refund.has("condition"));
        assertEquals(32, num(flask, "healthCost", 0), 0);
        assertEquals(36, num(refund, "amount", 0), 0);
        assertEquals(76, SkillValues.baseMagnitude(new JsonObject(), "", "", refund, 5), 0);
        assertTrue(bool(effect(flask, "heal"), "useCenter", false));
        assertEquals(.14, num(obj(effect(flask, "heal"), "scaling"), "ownerMissingHealth", 0), 0);
        var pact = obj(skills, "r");
        assertEquals(0, SkillPresentation.castWindup(pact));
        var heal = obj(effect(pact, "heal"), "condition");
        var damage = obj(effect(pact, "magic"), "condition");
        assertEquals("cast_time_at_least", str(heal, "type", ""));
        assertEquals("not", str(damage, "type", ""));
        assertEquals(heal, arr(damage, "children").get(0));
        assertEquals(List.of(7, 22, 37, 52), pulses(pact));
        assertEquals(pulses(pact).get(2).intValue(), integer(heal, "value", 0));
        assertTrue(bool(effect(pact, "root"), "requireHit", false));
        targetHas(effect(pact, "root"), "weaken");
        assertTrue(bool(effect(pact, "root"), "oncePerCast", false));
    }

    @Test public void nautilusHooksTheFirstEnemyIndependentlyOfThePool() throws IOException {
        var skills = kit("zombie_nautilus");
        var dart = obj(skills, "q");
        var grounded = effect(dart, "grounded");
        before(dart, effect(dart, "magic"), grounded);
        assertTrue(bool(grounded, "requireHit", false));
        assertFalse(grounded.has("condition"));
        assertEquals(16, integer(grounded, "duration", 0));
        var pull = effect(dart, "pull");
        assertTrue(bool(pull, "pullToCaster", false));
        assertEquals(1.4, num(pull, "toCasterFront", 0), .001);
        assertEquals(10, integer(pull, "duration", 0));
        var pool = obj(skills, "w");
        assertEquals(List.of(0, 10, 20, 30, 40), pulses(pool));
        assertTrue(bool(effect(pool, "heal"), "useCenter", false));
        assertFalse(bool(effect(pool, "slow"), "requireHit", false));
        assertEquals(.3, num(effect(pool, "slow"), "amount", 0), .001);
        var area = obj(dart, "area");
        assertEquals("projectile", str(area, "anchor", ""));
        var frames = ProjectileRules.flightTicks(integer(area, "duration", 0), EngineClock.scale());
        assertEquals(1, integer(area, "maxTargets", 0));
        assertEquals(11, (frames - 1) * num(area, "speed", 0) / EngineClock.scale(), .001);
    }
}
