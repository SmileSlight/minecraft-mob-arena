package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.data.SkillValues;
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

    @Test public void counterPrimesDrainAndDuelChecksOwnedWitherBeforeExecuting() throws IOException {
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
        assertTrue(bool(obj(r, "area"), "lockedTargetOnly", false));
        assertEquals(5, num(obj(r, "area"), "range", 0), 0);
        var duel = effect(r, "soul_tether_duel", "");
        assertTrue(V19SignatureMechanics.EFFECT_TYPES.contains("soul_tether_duel"));
        assertEquals(80, integer(duel, "duration", 0));
        assertEquals(4.6, num(duel, "radius", 0), 0);
        assertEquals(.4, num(duel, "outsideReduction", 0), 0);
        assertEquals("physical", str(duel, "damageKey", ""));
        assertEquals(198, SkillValues.baseMagnitude(new JsonObject(), "wither_skeleton", "sentence", duel, 3), 0);
        assertEquals(.7, num(duel, "adRatio", 0), 0);
        assertEquals(str(counter, "key", ""), str(duel, "statusKey", ""));
        assertEquals("wither_skeleton_duel_v19", str(duel, "selfStatusKey", ""));
        var execute = effect(r, "execute", "");
        assertEquals(decay, obj(execute, "condition"));
        assertEquals(.16, num(execute, "threshold", 0), 0);
        assertTrue(bool(execute, "ignoreShield", false));
        assertTrue(arr(r, "effects").asList().indexOf(duel) < arr(r, "effects").asList().indexOf(execute));
        singleReward(effect(obj(skills, "scabbard"), "buff", "damage_boost"));
    }

    @Test public void lanceHitsPointBlankAndStillRewardsOneStompReductionPerSweep() throws IOException {
        var skills = skills("skeleton_horse_rider");
        var q = obj(skills, "edge");
        var reward = effect(q, "cooldown", "sidestep");
        singleReward(reward);
        assertFalse(reward.has("condition"));
        assertTrue(bool(reward, "onceAcrossTargets", false));
        assertEquals(2, num(reward, "seconds", 0), 0);
        var shred = effect(q, "buff", "armor_break");
        assertFalse(shred.has("condition"));
        assertTrue(bool(shred, "requireHit", false));
        var area = obj(q, "area");
        assertEquals("ring", str(area, "shape", ""));
        var dir = new Vec3(0, 0, 1);
        assertEquals(0, MatchBotCombat.minimumReach(q), 0);
        assertEquals(3.9, MatchBotCombat.reach(q, 2.95), 1e-9);
        assertTrue(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, dir, Vec3.ZERO, 0));
        assertTrue(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, dir, new Vec3(-.8, 0, -.7), .55));
        assertTrue(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, dir, dir.scale(1.99), 0));
        assertTrue(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, dir, dir.scale(2), 0));
        assertTrue(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, dir, dir.scale(-3.9), 0));
        assertFalse(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, dir, dir.scale(-3.91), 0));
        assertTrue(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, dir, dir.scale(4.45), .55));
        assertFalse(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, dir, dir.scale(4.46), .55));
        assertTrue(num(reward, "seconds", 0) < SkillValues.cooldownSeconds(obj(skills, "sidestep"), 5));
        var e = obj(skills, "scabbard");
        var chase = effect(e, "buff", "haste");
        singleReward(chase);
        assertTrue(num(obj(chase, "condition"), "value", 0) > num(area, "radius", 0));
        assertEquals(14, num(SkillShapeGeometry.resolveArea(obj(skills, "sentence"), 2), "length", 0), 0);
    }

    @Test public void riderChargeCoversCloseContactsWithoutWideningTheLaneOrTheFarArc() throws IOException {
        var r = obj(skills("skeleton_horse_rider"), "sentence");
        var travel = obj(r, "travel");
        var dir = new Vec3(.6, 0, .8);
        var side = new Vec3(.8, 0, -.6);
        assertEquals(0, MatchBotCombat.minimumReach(r), 0);
        assertEquals(17.9, MatchBotCombat.reach(r, 2.95), 1e-9);
        for (double strength : new double[]{1, 1.5, 2}) {
            var area = SkillShapeGeometry.resolveArea(r, strength);
            double distance = num(area, "length", 0);
            var end = dir.scale(distance);
            var lane = area.deepCopy();
            lane.addProperty("shape", "line");
            lane.addProperty("length", .3);
            var close = dir.scale(-1.4);
            assertTrue(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, dir, close, .55));
            assertTrue(PlanarGeometry.inside(lane, Vec3.ZERO, Vec3.ZERO, dir, close, .55));
            assertFalse(PlanarGeometry.inside(lane, Vec3.ZERO, Vec3.ZERO, dir, dir.scale(-1.46), .55));
            assertFalse(PlanarGeometry.inside(lane, Vec3.ZERO, Vec3.ZERO, dir, side.scale(1.46), .55));
            assertFalse(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, dir, side.scale(1).add(dir), 0));
            lane.remove("startSweepRadius");
            assertFalse(PlanarGeometry.inside(lane, Vec3.ZERO, Vec3.ZERO, dir, close, .55));

            var finish = area.deepCopy();
            finish.addProperty("shape", str(travel, "finishShape", ""));
            finish.addProperty("length", num(travel, "finishLength", 0));
            finish.addProperty("angle", num(travel, "finishAngle", 0));
            for (int i = 0; i < 24; i++) {
                var target = end.add(dir.yRot((float)(i * Math.TAU / 24)).normalize().scale(2));
                assertTrue(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, dir, target, 0));
                assertTrue(PlanarGeometry.inside(finish, end, end, dir, target, 0));
            }
            assertTrue(PlanarGeometry.inside(finish, end, end, dir, end.add(side.scale(2.55)), .55));
            assertFalse(PlanarGeometry.inside(finish, end, end, dir, end.add(side.scale(2.56)), .55));
            assertTrue(PlanarGeometry.inside(finish, end, end, dir, end.add(dir.scale(3.9)), 0));
            assertFalse(PlanarGeometry.inside(finish, end, end, dir, end.add(dir.scale(3.91)), 0));
            var outside = end.add(dir.yRot((float)Math.toRadians(71)).scale(3));
            assertFalse(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, dir, outside, 0));
            assertFalse(PlanarGeometry.inside(finish, end, end, dir, outside, 0));
        }
    }

    @Test public void lightningChainsOnceAndHealsTheTwoLowestAlliesWithoutChanneling() throws IOException {
        var skills = skills("drowned");
        var pool = str(obj(skills, "tines"), "linkedPassive", "");
        var tide = obj(skills, pool);
        assertEquals(pool, str(obj(skills, "shore"), "linkedPassive", ""));
        assertEquals("repeat", str(obj(tide, "area"), "hit", ""));
        assertEquals("ally", str(effect(tide, "buff", "haste"), "target", ""));
        assertTrue(bool(effect(tide, "visual", "drowned_hit"), "oncePerCast", false));
        var r = obj(skills, "surge");
        assertFalse(r.has("channel"));
        var area = obj(r, "area");
        assertEquals("once", str(area, "hit", ""));
        assertEquals(4.8, num(area, "radius", 0), 0);
        assertEquals(9, integer(area, "delay", 0));
        assertEquals(13, integer(area, "duration", 0));
        var lightning = effect(r, "chain_damage", "magic");
        assertEquals(252, SkillValues.baseMagnitude(new JsonObject(), "drowned", "surge", lightning, 3), 0);
        assertEquals(.65, num(lightning, "apRatio", 0), 0);
        var slow = arr(lightning, "chainBuffs").get(0).getAsJsonObject();
        assertEquals("slow", str(slow, "key", ""));
        assertEquals(.35, num(slow, "amount", 0), 0);
        assertEquals(36, integer(slow, "duration", 0));
        var heal = effect(r, "heal", "");
        assertTrue(bool(heal, "oncePerCast", false));
        assertTrue(ArenaSkills.EffectTarget.eligible(heal, true, false));
        assertFalse(heal.has("condition"));
        assertEquals(2, integer(heal, "allyCount", 0));
        assertEquals(5, num(heal, "allyRadius", 0), 0);
        assertEquals("lowest_health", str(heal, "allyOrder", ""));
        assertEquals(182, SkillValues.baseMagnitude(new JsonObject(), "drowned", "surge", heal, 3), 0);
        assertEquals(.52, num(heal, "apRatio", 0), 0);
    }

    @Test public void chainAppliesGrudgeButRoarAndSwordCheckPriorGrudge() throws IOException {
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
        assertFalse(pull.has("condition"));
        assertTrue(bool(pull, "pullToCaster", false));
        assertEquals(8.5, num(drag, "targetRange", 0), 0);
        assertEquals(8, integer(pull, "duration", 0));
        var grounded = effect(drag, "buff", "grounded");
        assertTrue(bool(grounded, "requireHit", false));
        assertEquals(20, integer(grounded, "duration", 0));
        var applied = effect(drag, "buff", "zombified_piglin_grudge");
        assertTrue(bool(applied, "requireHit", false));
        assertEquals(100, integer(applied, "duration", 0));
        var blade = obj(skills, "sword");
        assertEquals(3.5, num(obj(blade, "area"), "length", 0), 0);
        assertFalse(effect(blade, "damage", "physical").has("condition"));
        var bonus = arr(blade, "effects").get(2).getAsJsonObject();
        assertEquals("physical", str(bonus, "key", ""));
        assertEquals(gate, obj(bonus, "condition"));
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
        assertEquals(-30, num(resources.getFirst(), "amount", 0), 0);
        assertEquals(22, num(resources.getLast(), "amount", 0), 0);
        assertEquals(threshold, obj(resources.getFirst(), "condition"));
        opposite(threshold, obj(resources.getLast(), "condition"));
        var stomp = obj(skills, "stamp");
        var grounded = effect(stomp, "buff", "grounded");
        assertFalse(grounded.has("condition"));
        assertEquals(24, integer(grounded, "duration", 0));
        assertTrue(bool(grounded, "requireHit", false));
        var gain = effect(stomp, "resource", "");
        singleReward(gain);
        assertEquals(20, num(gain, "amount", 0), 0);
    }

    @Test public void challengeReadsFacingAndAxeHealsOnlyOnOuterHits() throws IOException {
        var skills = skills("vindicator");
        var e = obj(skills, "e");
        var facing = obj(effect(e, "buff", "taunt"), "condition");
        assertEquals("looking_at", str(facing, "type", ""));
        assertEquals("target", str(facing, "subject", ""));
        assertEquals(75, integer(facing, "angle", 0));
        opposite(facing, obj(effect(e, "buff", "armor_break"), "condition"));
        opposite(facing, obj(effect(e, "buff", "duelist_focus_v18"), "condition"));
        var shield = effect(e, "shield", "");
        assertTrue(bool(shield, "oncePerCast", false));
        assertEquals(170, SkillValues.baseMagnitude(new JsonObject(), "vindicator", "e", shield, 5), 0);
        var root = effect(obj(skills, "w"), "buff", "root");
        assertFalse(root.has("condition"));
        assertTrue(bool(root, "requireHit", false));
        assertEquals(16, integer(root, "duration", 0));
        var passive = obj(skills, "passive");
        var steps = arr(passive, "effects").asList();
        var haste = effect(passive, "buff", "haste");
        assertTrue(steps.indexOf(haste) < steps.indexOf(effect(passive, "buff", "armor_break")));
        var guard = obj(haste, "condition");
        assertEquals("buff", str(guard, "type", ""));
        assertEquals("target", str(guard, "subject", ""));
        assertEquals("armor_break", str(guard, "key", ""));
        var q = obj(skills, "q");
        var heal = effect(q, "heal", "");
        singleReward(heal);
        var outer = obj(heal, "condition");
        assertEquals("distance_at_least", str(outer, "type", ""));
        assertEquals(2.2, num(outer, "value", 0), 0);
        assertEquals(outer, obj(arr(q, "effects").get(1).getAsJsonObject(), "condition"));
    }
}
