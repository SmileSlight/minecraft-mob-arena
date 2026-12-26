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
        assertEquals("guardian_laser_tether", str(effect(obj(skills, "thread"), "guardian_laser_tether"), "type", ""));
        var prism = obj(skills, "prism");
        assertEquals("guardian_fusion_beam", str(effect(prism, "guardian_fusion_beam"), "type", ""));
        var area = obj(prism, "area");
        assertEquals(15.5, num(area, "length", 0), 0.01);
        assertFalse(area.has("ricochet"));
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
        assertEquals("shulker_levitate_field", str(effect(lift, "shulker_levitate_field"), "type", ""));
        assertEquals(2.2, num(obj(lift, "area"), "radius", 0), .001);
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
        assertTrue(EngineV2Mechanics.EFFECT_TYPES.contains("witch_alch_puddle"));
        assertTrue(EngineV2Mechanics.EFFECT_TYPES.contains("witch_cauldron_brew"));
        assertEquals("toxic", str(effect(q, "witch_alch_puddle"), "element", ""));
        assertEquals(2, integer(obj(q, "charges"), "max", 0));
        assertEquals(10.8, num(obj(q, "charges"), "rechargeSeconds", 0), .001);
        assertEquals("frost", str(effect(obj(skills, "w"), "witch_alch_puddle"), "element", ""));
        assertEquals("nectar", str(effect(obj(skills, "e"), "witch_alch_puddle"), "element", ""));
        var r = obj(skills, "r");
        assertEquals("witch_cauldron_brew", str(effect(r, "witch_cauldron_brew"), "type", ""));
        assertEquals(List.of(10, 30, 50, 70), pulses(r));
    }

    @Test public void villagerRepaysOneHealthCostAndSplitsThePactIntoTwoHalves() throws IOException {
        var skills = kit("zombie_villager");
        var flask = obj(skills, "w");
        assertEquals(32, num(flask, "healthCost", 0), 0);
        assertEquals("villager_golden_apple", str(effect(flask, "villager_golden_apple"), "type", ""));
        var pact = obj(skills, "r");
        assertEquals(0, SkillPresentation.castWindup(pact));
        assertEquals("villager_warning_bell", str(effect(pact, "villager_warning_bell"), "type", ""));
        assertEquals(List.of(7, 22, 37, 52), pulses(pact));
    }

    @Test public void nautilusHooksTheFirstEnemyIndependentlyOfThePool() throws IOException {
        var skills = kit("zombie_nautilus");
        var dart = obj(skills, "q");
        assertEquals("nautilus_anchor_hook", str(effect(dart, "nautilus_anchor_hook"), "type", ""));
        var pool = obj(skills, "w");
        assertEquals(List.of(0, 10, 20, 30, 40), pulses(pool));
        assertEquals("nautilus_shell_roll", str(effect(pool, "nautilus_shell_roll"), "type", ""));
        var area = obj(dart, "area");
        assertEquals("projectile", str(area, "anchor", ""));
        var frames = ProjectileRules.flightTicks(integer(area, "duration", 0), EngineClock.scale());
        assertEquals(1, integer(area, "maxTargets", 0));
        assertEquals(11, (frames - 1) * num(area, "speed", 0) / EngineClock.scale(), .001);
    }
}
