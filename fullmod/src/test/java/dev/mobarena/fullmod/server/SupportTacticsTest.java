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
import java.util.UUID;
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

    private static void owned(JsonObject rule, String key) {
        var condition = obj(rule, "condition");
        assertEquals("owned_buff", str(condition, "type", ""));
        assertEquals("target", str(condition, "subject", ""));
        assertEquals(key, str(condition, "key", ""));
    }

    private static void reward(JsonObject skill, JsonObject effect, String key) {
        owned(effect, key);
        before(skill, effect(skill, "magic"), effect);
        assertTrue(ArenaSkills.EffectTarget.impactMark(effect));
        // Scanning an ally or an unmarked enemy first must not lose a later qualifying contact.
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
        reward(prism, refund, "mr_break");
        before(prism, refund, effect(prism, "mr_break"));
        assertEquals(3, num(refund, "seconds", 0), 0);
        assertTrue(SkillValues.cooldownSeconds(q, 5) > num(refund, "seconds", 0));
        var area = obj(prism, "area");
        assertEquals(num(area, "length", 0), num(obj(area, "ricochet"), "totalLength", -1), 0);
    }

    @Test public void spinesAndReefEnableAnEarlyDisarmAndSanctumHealsOncePerRecipient() throws IOException {
        var skills = kit("elder_guardian");
        var ray = obj(skills, "ray");
        var disarm = effect(ray, "disarm");
        owned(disarm, "attack_slow");
        before(ray, disarm, effect(ray, "attack_slow"));
        assertTrue(bool(disarm, "oncePerCast", false));
        assertTrue(integer(effect(obj(skills, "spines"), "attack_slow"), "duration", 0) > pulses(ray).getFirst());
        var wall = effect(obj(skills, "reef"), "stone_brick_wall");
        assertTrue(arr(wall, "contactBuffs").asList().stream()
                .anyMatch(e -> "attack_slow".equals(str(e.getAsJsonObject(), "key", ""))));
        var heal = effect(obj(skills, "sanctum"), "heal");
        assertTrue(bool(heal, "oncePerCast", false));
        var owner = new UUID(0, 1);
        assertNotEquals(ArenaSkills.EffectTarget.once(heal, 3, owner, new UUID(0, 2)),
                ArenaSkills.EffectTarget.once(heal, 3, owner, new UUID(0, 3)));
    }

    @Test public void liftedShellProtectsOneTeammateAtTheImpactPoint() throws IOException {
        var lift = obj(kit("shulker"), "w");
        var shield = effect(lift, "shield");
        reward(lift, shield, "slow");
        assertTrue(bool(shield, "useCenter", false));
        assertEquals(num(obj(lift, "area"), "radius", 0), num(shield, "allyRadius", -1), 0);
        assertEquals(1, integer(shield, "allyCount", 0));
        assertEquals("lowest_health", str(shield, "allyOrder", ""));
        assertFalse(shield.has("soloShieldScale"));
        assertTrue(FeedbackProfile.read(lift).benefitReturnVfx().enabled());
    }

    @Test public void witchMustAttackHerOwnPoisonedTargetToRecoverTheHealingFlask() throws IOException {
        var skills = kit("witch");
        var passive = obj(skills, "passive");
        assertEquals("attack", str(passive, "trigger", ""));
        assertTrue(bool(passive, "hostileTrigger", false));
        owned(passive, "poison");
        assertEquals(2.5, num(effect(passive, "w"), "seconds", 0), 0);
        owned(effect(obj(skills, "r"), "grievous"), "poison");
        var w = obj(skills, "w");
        before(w, effect(w, "haste"), effect(w, "heal"));
        assertEquals(.4, num(obj(effect(w, "haste"), "condition"), "value", 0), 0);
    }

    @Test public void villagerRepaysOneHealthCostAndSplitsThePactIntoTwoHalves() throws IOException {
        var skills = kit("zombie_villager");
        var flask = obj(skills, "w");
        var refund = arr(flask, "effects").get(2).getAsJsonObject();
        reward(flask, refund, "weaken");
        assertEquals(num(flask, "healthCost", 0), num(refund, "amount", -1), 0);
        assertEquals(.04, num(obj(effect(flask, "heal"), "scaling"), "ownerMissingHealth", 0), 0);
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
    }

    @Test public void nautilusChecksTheCastersPoolAtProjectileImpact() throws IOException {
        var skills = kit("zombie_nautilus");
        var dart = obj(skills, "q");
        var grounded = effect(dart, "grounded");
        before(dart, effect(dart, "magic"), grounded);
        assertTrue(bool(grounded, "requireHit", false));
        var gate = obj(grounded, "condition");
        assertEquals("own_area", str(gate, "type", ""));
        assertEquals("self", str(gate, "subject", "self"));
        assertEquals("w", str(gate, "key", ""));
        assertEquals(List.of(0, 10, 20, 30, 40), pulses(obj(skills, "w")));
        var area = obj(dart, "area");
        assertEquals("projectile", str(area, "anchor", ""));
        var frames = ProjectileRules.flightTicks(integer(area, "duration", 0), EngineClock.scale());
        assertEquals(12.5, (frames - 1) * num(area, "speed", 0) / EngineClock.scale(), .001);
    }
}
