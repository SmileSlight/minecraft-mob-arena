package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class ElasticPlaystyleTest {
    private static final Vec3 FORWARD = new Vec3(0, 0, 1);

    private static JsonObject skills(String hero) throws IOException {
        try (var in = ElasticPlaystyleTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/professions/" + hero + ".json")) {
            assertNotNull(hero, in);
            return obj(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject(), "skills");
        }
    }

    private static JsonObject effect(JsonObject s, String type) {
        return arr(s, "effects").asList().stream().map(item -> item.getAsJsonObject())
                .filter(e -> type.equals(str(e, "type", ""))).findFirst().orElseThrow();
    }

    private static JsonObject guard(JsonObject e, String type) {
        var gate = obj(e, "condition");
        if (type.equals(str(gate, "type", ""))) return gate;
        assertEquals("all", str(gate, "type", ""));
        return arr(gate, "children").asList().stream().map(item -> item.getAsJsonObject())
                .filter(child -> type.equals(str(child, "type", ""))).findFirst().orElseThrow();
    }

    private static void singleReward(JsonObject effect) {
        // A scan can find the caster first. A later hit must still qualify exactly once.
        assertEquals("self", str(effect, "target", ""));
        assertFalse(ArenaSkills.EffectTarget.eligible(effect, true, false));
        assertTrue(ArenaSkills.EffectTarget.eligible(effect, false, true));
        assertTrue(bool(effect, "oncePerCast", false));
        var owner = new UUID(1, 0);
        assertEquals(ArenaSkills.EffectTarget.once(effect, 3, owner, new UUID(2, 1)),
                ArenaSkills.EffectTarget.once(effect, 3, owner, new UUID(2, 2)));
    }

    private static void ownsMark(JsonObject effect, String key) {
        var gate = guard(effect, "owned_buff");
        assertEquals("target", str(gate, "subject", ""));
        assertEquals(key, str(gate, "key", ""));
    }

    @Test public void dischargeAndBiteSpendOnlyTheCastersMarkAfterDamage() throws IOException {
        var rabbit = skills("killer_rabbit");
        for (var skill : List.of(obj(rabbit, "nap"), obj(rabbit, "sneeze"),
                obj(skills("charged_creeper"), "spark"))) {
            var spend = effect(skill, "remove_buff");
            assertTrue(bool(spend, "requireHit", false));
            assertTrue(ArenaSkills.EffectTarget.spendsOwnMark(spend));
            var unrelated = spend.deepCopy();
            unrelated.addProperty("key", "slow");
            assertFalse(ArenaSkills.EffectTarget.spendsOwnMark(unrelated));
            var ally = new Object();
            var first = new ArenaStatuses.SourceStacks<>(ally, .1, 1, "", 30);
            var layers = new java.util.ArrayList<>(List.of(first));
            assertTrue(ArenaStatuses.reserveSingle(layers, str(spend, "key", ""), new Object(), .2, 50));
            assertTrue(layers.contains(first));
        }
        assertFalse(ArenaSkills.EffectTarget.spendsOwnMark(effect(obj(skills("panda"), "sneeze"), "remove_buff")));
    }

    @Test public void smokeIntoTapPaysOnceAndDoesNotNeedAFullCharge() throws IOException {
        var s = skills("creeper");
        var smoke = obj(s, "leap");
        var q = obj(s, "spark");
        var gain = effect(q, "resource");
        singleReward(gain);
        ownsMark(gain, "blind");
        assertTrue(ArenaSkills.EffectTarget.impactMark(gain));
        assertEquals(22, integer(gain, "amount", 0));
        var tap = SkillShapeGeometry.resolveArea(q, 1);
        double contact = num(obj(smoke, "area"), "radius", 0);
        assertTrue(PlanarGeometry.inside(tap, Vec3.ZERO, Vec3.ZERO, FORWARD, FORWARD.scale(contact), 0));
        assertFalse(PlanarGeometry.inside(tap, Vec3.ZERO, Vec3.ZERO, FORWARD, FORWARD.scale(4), 0));
        assertTrue(PlanarGeometry.inside(SkillShapeGeometry.resolveArea(q, 1.5), Vec3.ZERO,
                Vec3.ZERO, FORWARD, FORWARD.scale(4), 0));
    }

    @Test public void creeperBotsTapOnlyWithinTheirOwnSmokeWindowAndTapRadius() throws IOException {
        var s = skills("creeper");
        var smoke = obj(s, "leap");
        var q = obj(s, "spark");
        int pulse = integer(obj(smoke, "area"), "delay", 0);
        int blind = arr(smoke, "effects").asList().stream().map(item -> item.getAsJsonObject())
                .filter(e -> "blind".equals(str(e, "key", ""))).mapToInt(e -> integer(e, "duration", 0))
                .findFirst().orElseThrow();
        for (int interval : new int[]{10, 6, 3}) {
            int follow = MatchBotCombat.smokeFollowTicks(smoke, interval);
            assertTrue(follow > pulse);
            // The first opportunity to release is the next room tick. Then the Q warning still has to play.
            assertTrue(follow + 1 + integer(obj(q, "area"), "delay", 0) < pulse + blind);
        }
        assertFalse(MatchBotCombat.smokeTap(q, 2.2, false));
        assertTrue(MatchBotCombat.smokeTap(q, 2.2, true));
        assertTrue(MatchBotCombat.smokeTap(q, 2.8, true));
        assertFalse(MatchBotCombat.smokeTap(q, 2.81, true));
        for (double prediction : new double[]{0, .4, .85})
            assertEquals(25, MatchBotCombat.chargeTicks("creeper/spark", q, 4.2, prediction));
    }

    @Test public void thunderBotsReachTheRefundThresholdEvenWhenTheChargeWasBuffered() throws IOException {
        var q = obj(skills("charged_creeper"), "spark");
        assertEquals(2.6, MatchBotCombat.reach(q, 0), 1e-8);
        for (double prediction : new double[]{0, .4, .85}) {
            int ticks = MatchBotCombat.chargeTicks("charged_creeper/spark", q, 2.6, prediction);
            assertTrue(ticks >= 15 && ticks <= 25);
        }
        var progress = new JsonObject();
        long start = 1234L + EngineClock.legacyTicksToEngine(3);
        progress.addProperty("startedTick", start);
        progress.addProperty("endTick", start + EngineClock.legacyTicksToEngine(integer(obj(q, "charge"), "maxTicks", 0)));
        long threshold = start + EngineClock.legacyTicksToEngine(15);
        assertFalse(MatchBotCombat.dischargeReady(progress, threshold - 1));
        assertTrue(MatchBotCombat.dischargeReady(progress, threshold));
    }

    @Test public void dischargeRewardsChargedHeroHitsBeforeSpendingStatic() throws IOException {
        var q = obj(skills("charged_creeper"), "spark");
        var refund = effect(q, "cooldown");
        var consume = effect(q, "remove_buff");
        singleReward(refund);
        assertTrue(ArenaSkills.EffectTarget.impactMark(refund));
        ownsMark(refund, "charged_static_v6");
        ownsMark(consume, "charged_static_v6");
        assertEquals("leap", str(refund, "key", ""));
        assertEquals(.65, num(refund, "percent", 0), 0);
        assertEquals("target", str(guard(refund, "level_at_least"), "subject", ""));
        var charge = obj(q, "charge");
        double gate = num(guard(refund, "cast_strength_at_least"), "value", 0);
        int total = EngineClock.legacyTicksToEngine(integer(charge, "maxTicks", 0));
        int threshold = EngineClock.legacyTicksToEngine(15);
        for (int t = 0; t <= total; ++t) {
            double min = num(charge, "minMultiplier", 0);
            double strength = min + (num(charge, "maxMultiplier", 0) - min) * t / total;
            assertEquals(t >= threshold, strength + 1e-8 >= gate);
        }
        assertEquals(consume, arr(q, "effects").asList().getLast());
        var plus = obj(obj(skills("creeper"), "overload"), "area");
        var cross = obj(obj(skills("charged_creeper"), "overload"), "area");
        for (var area : List.of(plus, cross)) {
            assertEquals(area == plus, PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, FORWARD, FORWARD.scale(4), .65));
            assertEquals(area == cross, PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, FORWARD, new Vec3(3, 0, 3), .65));
        }
    }

    @Test public void onlyRecoveredBlobsGrantTheShortPalmAndCannotShortenAnActivePalm() throws IOException {
        var s = skills("slime");
        var palm = effect(obj(s, "bank_shot"), "buff");
        assertEquals(V9RoleBRuntime.SLIME_BASIC, str(palm, "key", ""));
        for (String id : List.of("molt", "body_slam")) {
            var blob = obj(effect(obj(s, id), "object"), "object");
            assertTrue(num(blob, "scatter", 0) > 1);
            var bonus = arr(blob, "pickupStatuses").get(1).getAsJsonObject();
            assertEquals(V9RoleBRuntime.SLIME_BASIC, str(bonus, "key", ""));
            assertEquals(30, integer(bonus, "duration", 0));
            var owner = new Object();
            var layers = new java.util.ArrayList<ArenaStatuses.SourceStacks<Object>>();
            layers.add(new ArenaStatuses.SourceStacks<>(owner, num(palm, "amount", 0), 1, "", integer(palm, "duration", 0)));
            assertFalse(ArenaStatuses.reserveSingle(layers, V9RoleBRuntime.SLIME_BASIC, owner,
                    num(bonus, "strength", 0), 1 + integer(bonus, "duration", 0)));
            assertTrue(ArenaStatuses.reserveSingle(layers, V9RoleBRuntime.SLIME_BASIC, owner,
                    num(bonus, "strength", 0), integer(palm, "duration", 0) + 1));
        }
        assertFalse(obj(effect(obj(s, "springboard"), "object"), "object").has("pickupStatuses"));
    }

    @Test public void onlyTheSecondMagmaWaveRestoresTheSharedLandingPassive() throws IOException {
        var s = skills("magma_cube");
        var q = obj(s, "splash");
        var jump = obj(s, "spring");
        var refund = effect(q, "cooldown");
        singleReward(refund);
        assertTrue(ArenaSkills.EffectTarget.impactMark(refund));
        ownsMark(refund, "ignite");
        assertEquals(q.get("linkedPassive"), refund.get("key"));
        assertEquals(jump.get("linkedPassive"), refund.get("key"));
        assertEquals(1, num(refund, "percent", 0), 0);
        var area = obj(q, "area");
        double threshold = num(guard(refund, "cast_time_at_least"), "value", 0);
        int first = EngineClock.legacyTicksToEngine(integer(area, "delay", 0));
        int second = first + EngineClock.legacyTicksToEngine(integer(area, "every", 0));
        assertTrue(EngineClock.engineTicksToLegacy(first) < threshold);
        assertTrue(EngineClock.engineTicksToLegacy(second) >= threshold);
        assertTrue(second < EngineClock.legacyTicksToEngine(integer(area, "duration", 0)));
        assertEquals(obj(jump, "area").get("radius"), obj(obj(s, "hearth"), "area").get("radius"));
    }

    @Test public void pandaDoesNotSpendChiOnAMissAndShieldsOnlyOneAlly() throws IOException {
        var s = skills("panda");
        var sneeze = obj(s, "sneeze");
        var guard = effect(sneeze, "shield");
        var spend = effect(sneeze, "remove_buff");
        for (var reward : List.of(guard, spend)) {
            singleReward(reward);
            assertEquals(obj(s, "tai_chi_strike").get("condition"), reward.get("condition"));
        }
        assertEquals(1, integer(guard, "allyCount", 0));
        assertNotEquals("nearest", str(guard, "allyOrder", ""));
        assertEquals(.5, num(guard, "soloShieldScale", 0), 0);
        assertEquals(spend, arr(sneeze, "effects").asList().getLast());
        assertEquals(guard.getAsJsonObject("condition").get("key"), spend.get("key"));
    }

    @Test public void kickingAnOpenWoundTradesTheBiteForOneMorePounce() throws IOException {
        var s = skills("killer_rabbit");
        var kick = obj(s, "sneeze");
        var refund = effect(kick, "cooldown");
        singleReward(refund);
        assertTrue(ArenaSkills.EffectTarget.impactMark(refund));
        String mark = "killer_rabbit_laceration_v6";
        ownsMark(refund, mark);
        assertEquals("target", str(guard(refund, "level_at_least"), "subject", ""));
        for (var skill : List.of(kick, obj(s, "nap"))) {
            var consume = effect(skill, "remove_buff");
            ownsMark(consume, mark);
            assertEquals(mark, str(consume, "key", ""));
            assertEquals(consume, arr(skill, "effects").asList().getLast());
        }
        assertTrue(bool(refund, "refillCharge", false));
        String key = str(refund, "key", "");
        assertEquals("roll", key);
        var q = obj(s, key);
        var state = new SkillLifecycle();
        state.accepted(key, q, 0, false);
        state.accepted(key, q, 1, false);
        assertEquals(0, state.charges(key, q, 2));
        assertTrue(state.refillCharge(key, 2));
        assertEquals(1, state.charges(key, q, 2));
        assertEquals(2, state.charges(key, q, 2 + 6L * EngineClock.targetTps()));
    }
}
