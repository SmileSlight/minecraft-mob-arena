package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.data.DataJson.*;
import static org.junit.Assert.*;

public class BeastCombatRhythmTest {
    private static JsonObject hero(String name) throws IOException {
        try (var stream = BeastCombatRhythmTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/professions/" + name + ".json")) {
            assertNotNull(name, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject skill(String name, String slot) throws IOException {
        return obj(obj(hero(name), "skills"), slot);
    }

    private static JsonObject effect(JsonObject skill, String type, String key) {
        return array(skill, "effects").asList().stream().map(row -> row.getAsJsonObject())
                .filter(row -> type.equals(str(row, "type", "")) && key.equals(str(row, "key", "")))
                .findFirst().orElseThrow();
    }

    @Test public void quicksandTestsOldWoundsAndReservesOnlyOneRootPerEnemy() throws IOException {
        var sand = skill("husk", "w");
        var area = obj(sand, "area");
        var root = effect(sand, "buff", "root");
        var wound = effect(sand, "buff", "grievous");
        var nodes = array(sand, "effects").asList();
        assertTrue(nodes.indexOf(effect(sand, "damage", "physical")) < nodes.indexOf(root));
        assertTrue(nodes.indexOf(root) < nodes.indexOf(wound));
        assertTrue(bool(root, "requireHit", false) && bool(root, "oncePerCast", false));
        var condition = obj(root, "condition");
        assertEquals("buff", str(condition, "type", ""));
        assertEquals("target", str(condition, "subject", ""));
        assertEquals("grievous", str(condition, "key", ""));
        UUID owner = UUID.randomUUID();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        assertNotEquals(ArenaSkills.EffectTarget.once(root, nodes.indexOf(root), owner, a),
                        ArenaSkills.EffectTarget.once(root, nodes.indexOf(root), owner, b));
        assertEquals("repeat", str(area, "hit", ""));
        int delay = integer(area, "delay", -1), interval = integer(area, "every", -1);
        assertEquals(FrameProfile.of(sand).windupEngineTicks(), EngineClock.legacyTicksToEngine(delay));
        assertEquals(EngineClock.targetTps(), EngineClock.legacyTicksToEngine(interval));
        assertEquals(2, Math.ceilDiv(integer(area, "duration", 0) - delay, interval));
        assertTrue(integer(wound, "duration", 0) > interval);
    }

    @Test public void chargeStopsAtOneBodyAndProbesTheVictimsTerrain() throws IOException {
        var dash = skill("hoglin", "e");
        var area = obj(dash, "area");
        assertEquals("follow", str(area, "anchor", ""));
        assertTrue(bool(area, "consumeOnHit", false));
        var stun = effect(dash, "buff", "stun");
        assertTrue(bool(stun, "requireHit", false));
        var gate = obj(stun, "condition");
        assertEquals("solid_wall_nearby", str(gate, "type", ""));
        assertEquals("target", str(gate, "subject", ""));
        assertEquals(.7, num(gate, "value", -1), .0001);
        var bite = effect(skill("hoglin", "passive"), "damage", "physical");
        var hpBonus = num(obj(bite, "scaling"), "targetMaxHealth", 0) * 5000;
        assertEquals(60, ArenaSkills.capMonsterScaling(bite, false, hpBonus), .001);
        assertEquals(200, ArenaSkills.capMonsterScaling(bite, true, hpBonus), .001);
    }

    @Test public void bloodCostCanBeEarnedBackWithOneBiteAndMistEasesAsHealthReturns() throws IOException {
        var roar = skill("zoglin", "w");
        var wound = effect(roar, "buff", "attack_slow");
        var q = skill("zoglin", "q");
        var heal = effect(q, "heal", "");
        assertEquals(40, num(roar, "healthCost", 0), .001);
        assertEquals("owned_buff", str(obj(heal, "condition"), "type", ""));
        assertEquals(str(wound, "key", ""), str(obj(heal, "condition"), "key", "-"));
        assertTrue(ArenaSkills.EffectTarget.impactMark(heal));
        int gap = FrameProfile.of(roar).activeEngineTicks() + FrameProfile.of(roar).logicRecoveryEngineTicks()
                + FrameProfile.of(q).windupEngineTicks();
        assertTrue(gap < EngineClock.legacyTicksToEngine(integer(wound, "duration", 0)));
        assertTrue(num(heal, "amount", 0) > num(roar, "healthCost", 0));
        var mist = effect(skill("zoglin", "r"), "damage", "physical");
        assertEquals(9, 600 * num(obj(mist, "scaling"), "ownerMissingHealth", 0), .001);
    }

    @Test public void caravanCanCollectTeammatesAlongItsPathWithoutStackingShields() throws IOException {
        var tent = skill("camel_husk", "w");
        var area = obj(tent, "area");
        assertEquals("follow", str(area, "anchor", ""));
        assertEquals("once", str(area, "hit", ""));
        int lease = EngineClock.legacyTicksToEngine(integer(area, "duration", 0));
        var first = FrameProfile.of(tent);
        var run = FrameProfile.of(skill("camel_husk", "q"));
        var returnLeap = FrameProfile.of(skill("camel_husk", "r"));
        assertTrue(lease > first.activeEngineTicks() + first.logicRecoveryEngineTicks() + run.windupEngineTicks()
                + run.activeEngineTicks() + run.logicRecoveryEngineTicks() + returnLeap.activeEngineTicks());
        var end = new Vec3(0, 0, num(obj(skill("camel_husk", "q"), "travel"), "distance", 0));
        var teammate = end.add(0, 0, 1);
        assertFalse(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, end, teammate, .65));
        assertTrue(PlanarGeometry.inside(area, end, end, end, teammate, .65));
        for (var who : List.of("ally", "self")) {
            long shields = array(tent, "effects").asList().stream().map(node -> node.getAsJsonObject())
                    .filter(node -> "shield".equals(str(node, "type", "")) && who.equals(str(node, "target", "")))
                    .count();
            assertEquals(1, shields);
        }
    }

    @Test public void horseCanAffordASecondPassOnlyWithTheRightSetup() throws IOException {
        var horse = hero("zombie_horse");
        var q = obj(obj(horse, "skills"), "q");
        var w = obj(obj(horse, "skills"), "w");
        var reset = effect(q, "cooldown", "w");
        assertTrue(ArenaSkills.EffectTarget.impactMark(reset));
        assertTrue(ArenaSkills.EffectTarget.eligible(reset, false, true));
        assertFalse(ArenaSkills.EffectTarget.eligible(reset, true, false));
        assertEquals(1, num(reset, "percent", 0), 0);
        var gate = obj(reset, "condition");
        assertEquals("all", str(gate, "type", ""));
        var checks = array(gate, "children");
        assertEquals(2, checks.size());
        var own = checks.get(0).getAsJsonObject();
        assertEquals("owned_buff", str(own, "type", ""));
        assertEquals(str(effect(w, "buff", "armor_break"), "key", ""), str(own, "key", "-"));
        var energy = checks.get(1).getAsJsonObject();
        assertEquals("cast_resource_at_least", str(energy, "type", ""));
        double threshold = num(energy, "value", -1);
        var resource = obj(horse, "resource");
        double afterDash = num(resource, "initial", 0) - num(w, "cost", 0);
        assertTrue(afterDash >= threshold && afterDash - num(q, "cost", 0) < threshold);
        assertTrue(threshold >= num(q, "cost", 0) + num(w, "cost", 0));
        assertTrue(afterDash - num(obj(obj(horse, "skills"), "e"), "cost", 0) < threshold);
        assertTrue(SkillValues.cooldownSeconds(q, 5) > integer(effect(w, "buff", "armor_break"), "duration", 0) / 20.);
    }
}
