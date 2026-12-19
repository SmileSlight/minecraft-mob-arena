package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class DuelFollowupTest {
    private static JsonObject skills(String hero) throws IOException {
        try (var in = DuelFollowupTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/professions/" + hero + ".json")) {
            assertNotNull(hero, in);
            return obj(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject(), "skills");
        }
    }

    private static JsonObject effect(JsonObject skill, String type, String key) {
        return arr(skill, "effects").asList().stream().map(item -> item.getAsJsonObject())
                .filter(e -> type.equals(str(e, "type", "")) && key.equals(str(e, "key", "")))
                .findFirst().orElseThrow();
    }

    private static void opposite(JsonObject test, JsonObject other) {
        assertEquals("not", str(other, "type", ""));
        assertEquals(1, arr(other, "children").size());
        assertEquals(test, arr(other, "children").get(0));
    }

    private static void singleReward(JsonObject effect) {
        assertEquals("self", str(effect, "target", ""));
        assertFalse(ArenaSkills.EffectTarget.eligible(effect, true, false));
        assertTrue(ArenaSkills.EffectTarget.eligible(effect, false, true));
        assertTrue(bool(effect, "oncePerCast", false));
    }

    @Test public void counterCanPrimeDrainAndExecutionButCannotGiveBothFinishers() throws IOException {
        var skills = skills("wither_skeleton");
        var counter = effect(obj(skills, "parry_counter"), "buff", "wither");
        assertTrue(bool(counter, "requireHit", false));
        var drain = effect(obj(skills, "edge"), "heal", "");
        singleReward(drain);
        assertTrue(ArenaSkills.EffectTarget.impactMark(drain));
        var decay = obj(drain, "condition");
        assertEquals("owned_buff", str(decay, "type", ""));
        assertEquals(str(counter, "key", ""), str(decay, "key", ""));
        var r = obj(skills, "sentence");
        assertEquals(decay, obj(effect(r, "execute", "true"), "condition"));
        opposite(decay, obj(effect(r, "damage", "true"), "condition"));
        singleReward(effect(obj(skills, "scabbard"), "buff", "damage_boost"));
    }

    @Test public void lanceTipRewardsPositioningWithoutResettingTheStomp() throws IOException {
        var skills = skills("skeleton_horse_rider");
        var q = obj(skills, "edge");
        var reward = effect(q, "cooldown", "sidestep");
        singleReward(reward);
        var gate = obj(reward, "condition");
        assertEquals("distance_at_least", str(gate, "type", ""));
        assertEquals(gate, obj(effect(q, "buff", "armor_break"), "condition"));
        var area = obj(q, "area");
        double tip = num(gate, "value", 0);
        assertTrue(tip > num(area, "innerRadius", 0) && tip < num(area, "radius", 0));
        var dir = new Vec3(0, 0, 1);
        assertTrue(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, dir, dir.scale(tip), .65));
        assertFalse(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, dir, Vec3.ZERO, .65));
        assertTrue(num(reward, "seconds", 0) < SkillValues.cooldownSeconds(obj(skills, "sidestep"), 5));
        var e = obj(skills, "scabbard");
        var chase = effect(e, "buff", "haste");
        singleReward(chase);
        assertTrue(num(obj(chase, "condition"), "value", 0) > num(area, "radius", 0));
        assertEquals(14, num(SkillShapeGeometry.resolveArea(obj(skills, "sentence"), 2), "length", 0), 0);
    }

    @Test public void finalLightningNeedsOwnPoolAndAHitAfterThreeEarlierPulses() throws IOException {
        var skills = skills("drowned");
        var pool = str(obj(skills, "tines"), "linkedPassive", "");
        var tide = obj(skills, pool);
        assertEquals(pool, str(obj(skills, "shore"), "linkedPassive", ""));
        assertEquals("repeat", str(obj(tide, "area"), "hit", ""));
        assertEquals("ally", str(effect(tide, "buff", "haste"), "target", ""));
        assertTrue(bool(effect(tide, "visual", "drowned_hit"), "oncePerCast", false));
        var r = obj(skills, "surge");
        var heal = effect(r, "heal", "");
        singleReward(heal);
        assertEquals(1, integer(heal, "allyCount", 0));
        assertEquals("lowest_health", str(heal, "allyOrder", ""));
        var condition = obj(heal, "condition");
        assertEquals("all", str(condition, "type", ""));
        var position = arr(condition, "children").get(0).getAsJsonObject();
        assertEquals("own_area", str(position, "type", ""));
        assertEquals(pool, str(position, "key", ""));
        var time = arr(condition, "children").get(1).getAsJsonObject();
        assertEquals("cast_time_at_least", str(time, "type", ""));
        int interval = EngineClock.legacyTicksToEngine(integer(obj(r, "channel"), "intervalTicks", 0));
        for (int i = 1; i <= 4; i++)
            assertEquals(i == 4, EngineClock.engineTicksToLegacy(i * interval) >= num(time, "value", 0));
    }

    @Test public void roarChecksTheOldGrudgeAndTheChainOnlyPullsSoFar() throws IOException {
        var skills = skills("zombified_piglin");
        var w = obj(skills, "rally");
        var taunt = effect(w, "buff", "taunt");
        var mark = effect(w, "buff", "zombified_piglin_grudge");
        assertTrue(arr(w, "effects").asList().indexOf(taunt) < arr(w, "effects").asList().indexOf(mark));
        var gate = obj(taunt, "condition");
        assertEquals("owned_buff", str(gate, "type", ""));
        assertEquals(str(mark, "key", ""), str(gate, "key", ""));
        var drag = obj(skills, "drag");
        var pull = effect(drag, "pull", "");
        assertEquals(gate, obj(pull, "condition"));
        var close = obj(arr(obj(skills, "sword"), "effects").get(0).getAsJsonObject(), "condition");
        assertEquals("all", str(close, "type", ""));
        assertEquals(gate, arr(close, "children").get(0));
        double blade = num(arr(close, "children").get(1).getAsJsonObject(), "value", 0);
        assertTrue(num(pull, "toCasterFront", 0) < blade);
        assertTrue(num(drag, "targetRange", 0) - num(pull, "maxPullDistance", 0) > blade);
    }

    @Test public void aSingleAxeCannotBothGainAndSpendRageAcrossVictims() throws IOException {
        var skills = skills("piglin_brute");
        var axe = obj(skills, "axe");
        var threshold = obj(effect(axe, "buff", "break_passive"), "condition");
        assertEquals("cast_resource_at_least", str(threshold, "type", ""));
        assertEquals(num(obj(obj(skills, "full_anger"), "condition"), "value", 0),
                num(threshold, "value", 0), 0);
        var resources = arr(axe, "effects").asList().stream().map(item -> item.getAsJsonObject())
                .filter(e -> "resource".equals(str(e, "type", ""))).toList();
        assertEquals(2, resources.size());
        resources.forEach(DuelFollowupTest::singleReward);
        assertTrue(num(resources.getFirst(), "amount", 0) > 0);
        assertTrue(num(resources.getLast(), "amount", 0) < 0);
        opposite(threshold, obj(resources.getFirst(), "condition"));
        assertEquals(threshold, obj(resources.getLast(), "condition"));
        var stomp = obj(skills, "stamp");
        assertEquals(threshold, obj(effect(stomp, "buff", "grounded"), "condition"));
        opposite(threshold, obj(effect(stomp, "buff", "slow"), "condition"));
    }

    @Test public void challengeReadsOpponentFacingAndOnlyOwnBreaksFuelCombos() throws IOException {
        var skills = skills("vindicator");
        var e = obj(skills, "e");
        var facing = obj(effect(e, "buff", "taunt"), "condition");
        assertEquals("looking_at", str(facing, "type", ""));
        assertEquals("target", str(facing, "subject", ""));
        assertTrue(num(facing, "value", 0) > 0 && num(facing, "value", 0) < 90);
        opposite(facing, obj(effect(e, "buff", "armor_break"), "condition"));
        var gate = obj(effect(obj(skills, "w"), "buff", "root"), "condition");
        assertEquals("owned_buff", str(gate, "type", ""));
        assertEquals("armor_break", str(gate, "key", ""));
        assertEquals(gate, obj(effect(obj(skills, "passive"), "buff", "haste"), "condition"));
        for (var reward : new JsonObject[]{effect(obj(skills, "q"), "cooldown", "q"),
                effect(obj(skills, "q"), "resource", "")}) {
            singleReward(reward);
            assertEquals(gate, obj(reward, "condition"));
        }
    }
}
