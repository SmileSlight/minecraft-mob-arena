package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.engine.EngineClock;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class MirageCombatTest {
    private static JsonObject read(String id) throws IOException {
        try (var input = MirageCombatTest.class.getResourceAsStream("/" + id + ".json")) {
            assertNotNull(id, input);
            return JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject skills(String name) throws IOException {
        return obj(read("data/mobarena/mobarena/professions/" + name), "skills");
    }

    private static JsonObject effect(JsonObject skill, String type) {
        return arr(skill, "effects").asList().stream().map(e -> e.getAsJsonObject())
                .filter(e -> type.equals(str(e, "type", "")) || type.equals(str(e, "key", "")))
                .findFirst().orElseThrow();
    }

    private static void own(JsonObject gate, String key) {
        assertEquals("owned_buff", str(gate, "type", ""));
        assertEquals("target", str(gate, "subject", ""));
        assertEquals(key, str(gate, "key", ""));
    }

    private static void inverse(JsonObject negative, JsonObject positive) {
        var condition = obj(negative, "condition");
        assertEquals("not", str(condition, "type", ""));
        assertEquals(obj(positive, "condition"), arr(condition, "children").get(0));
    }

    @Test public void onlyAConnectedBackstabSpendsTheMarkAndOnlyACourtLandingShields() throws IOException {
        assertTrue(bool(read("data/mobarena/mobarena/statuses/enderman_offended_060"), "privateMark", false));
        var kit = skills("enderman");
        for (String id : List.of("ambush", "frenzy_step")) {
            var strike = obj(kit, id);
            assertTrue(TargetCastRules.pointTarget(strike));
            var blink = effect(strike, "blink_strike");
            var spend = effect(strike, "remove_buff");
            assertEquals(blink, arr(strike, "effects").get(0));
            assertEquals("enemy", str(spend, "target", ""));
            assertEquals("enderman_offended_060", str(spend, "key", ""));
            assertEquals(str(spend, "key", ""), str(obj(blink, "condition"), "key", ""));
            assertTrue(bool(spend, "requireHit", false));
            own(obj(strike, "condition"), "enderman_offended_060");
            assertEquals(obj(strike, "condition"), obj(blink, "condition"));
            assertEquals(obj(strike, "condition"), obj(spend, "condition"));
            assertTrue(ArenaSkills.EffectTarget.spendsOwnMark(spend));
        }
        var reward = effect(obj(kit, "frenzy_step"), "shield");
        assertFalse(ArenaSkills.EffectTarget.eligible(reward, true, false));
        assertTrue(ArenaSkills.EffectTarget.eligible(reward, false, true));
        assertEquals("own_area", str(obj(reward, "condition"), "type", ""));
        assertEquals("court", str(obj(reward, "condition"), "key", ""));
        var court = obj(obj(kit, "court"), "area");
        assertEquals("fixed", str(court, "anchor", ""));
        var forward = new Vec3(1, 0, 0);
        assertTrue(PlanarGeometry.inside(court, Vec3.ZERO, Vec3.ZERO, forward, forward.scale(5.5), .65));
        assertFalse(PlanarGeometry.inside(court, Vec3.ZERO, Vec3.ZERO, forward, forward.scale(5.51), .65));
        var escape = obj(kit, "afterimage");
        assertEquals("owner_costume", str(obj(effect(escape, "summon"), "summon"), "appearance", ""));
        assertEquals(22, integer(effect(escape, "invisible"), "duration", 0));
        assertTrue(TargetCastRules.instantSelf(obj(kit, "return_image")));
    }

    @Test public void sleepingDurationDependsOnWhoseMarkSurvivesTheWarning() throws IOException {
        var kit = skills("phantom");
        var bank = obj(kit, "bank");
        var sleeps = arr(bank, "effects");
        var normal = sleeps.get(0).getAsJsonObject();
        var deeper = sleeps.get(1).getAsJsonObject();
        inverse(normal, deeper);
        own(obj(deeper, "condition"), "mark");
        assertEquals(13, integer(normal, "duration", 0));
        assertEquals(24, integer(deeper, "duration", 0));
        var dive = obj(kit, "dive");
        var delay = integer(obj(dive, "travel"), "ticks", 0);
        assertEquals(delay, integer(obj(dive, "area"), "delay", 0));
        var frames = FrameProfile.of(bank);
        int landing = frames.activeEngineTicks() + frames.logicRecoveryEngineTicks() + EngineClock.legacyTicksToEngine(delay);
        assertTrue(landing < EngineClock.legacyTicksToEngine(integer(normal, "duration", 0)));
        var approach = obj(kit, "flyby");
        assertEquals(23, MatchBotCombat.reach(approach, 0), 0);
        assertEquals("line", str(obj(approach, "travel"), "impact", ""));
        assertTrue(V9RoleBRuntime.approachTicks(9, .106, num(obj(approach, "travel"), "approachSpeedMultiplier", 0))
                > integer(deeper, "duration", 0));
    }

    @Test public void aPiercingMirrorArrowCanRefractOnlyOnceEvenWhenSeveralVictimsArePrimed() throws IOException {
        var kit = skills("illusioner");
        var arrow = obj(kit, "q");
        var shatter = effect(arrow, "chain_damage");
        own(obj(shatter, "condition"), "attack_slow");
        assertTrue(bool(shatter, "oncePerCast", false));
        var owner = new UUID(0, 1);
        assertEquals(ArenaSkills.EffectTarget.once(shatter, 0, owner, new UUID(0, 2)),
                ArenaSkills.EffectTarget.once(shatter, 0, owner, new UUID(0, 3)));
        var area = obj(arrow, "area");
        var flight = ProjectileRules.flightTicks(integer(area, "duration", 0), EngineClock.scale()) - 1;
        assertEquals(10, flight * num(area, "speed", 0) / EngineClock.scale(), 1e-6);
        for (var id : List.of("passive", "e", "r")) {
            var setup = obj(kit, id);
            var time = EngineClock.legacyTicksToEngine(integer(effect(setup, "attack_slow"), "duration", 0));
            var frame = FrameProfile.of(setup);
            assertTrue(id, time > frame.activeEngineTicks() + frame.logicRecoveryEngineTicks()
                    + FrameProfile.of(arrow).windupEngineTicks() + flight);
        }
    }

    @Test public void oneBargainRepaysOneRoundOnlyAfterAHitWithBothMarks() throws IOException {
        var kit = skills("piglin");
        var bolt = obj(kit, "bargain_bolt");
        assertTrue(bool(effect(bolt, "silence"), "requireHit", false));
        assertTrue(bool(effect(obj(kit, "payout"), "disarm"), "oncePerCast", false));
        var award = effect(bolt, "resource");
        assertTrue(ArenaSkills.EffectTarget.impactMark(award));
        assertFalse(ArenaSkills.EffectTarget.eligible(award, true, false));
        assertTrue(ArenaSkills.EffectTarget.eligible(award, false, true));
        var condition = obj(award, "condition");
        assertEquals("all", str(condition, "type", ""));
        var marks = arr(condition, "children");
        assertEquals("piglin_wanted_060", str(marks.get(0).getAsJsonObject(), "key", ""));
        own(marks.get(1).getAsJsonObject(), "armor_break");
        assertTrue(bool(obj(bolt, "area"), "consumeOnHit", false));
        assertTrue(bool(obj(obj(kit, "bolt"), "area"), "consumeOnHit", false));
        double cost = num(obj(kit, "barter"), "cost", 0);
        assertEquals(cost, num(award, "amount", 0), 0);
        double round = num(obj(kit, "payout"), "cost", 0);
        var volley = new PiglinPayout(3 * round - cost + num(award, "amount", 0), round, false);
        assertEquals(0, volley.release(2 * round, false), 0);
        assertEquals(round, volley.release(2 * round, false), 0);
        assertEquals(round, volley.release(round, false), 0);
        assertTrue(volley.finished());
    }

    @Test public void watchingTheGroveTradesFearForASlowAndOnlyTheAttackerFeedsHeartwood() throws IOException {
        var kit = skills("creaking");
        var eyes = obj(kit, "r");
        var slow = effect(eyes, "slow");
        inverse(effect(eyes, "fear"), slow);
        var facing = obj(slow, "condition");
        assertEquals("looking_at", str(facing, "type", ""));
        assertEquals("target", str(facing, "subject", ""));
        assertEquals(60, num(facing, "value", 0), 0);
        var q = obj(kit, "q");
        own(obj(effect(q, "root"), "condition"), "slow");
        var refund = effect(q, "cooldown");
        own(obj(refund, "condition"), "weaken");
        assertTrue(ArenaSkills.EffectTarget.impactMark(refund));
        assertEquals("w", str(refund, "key", ""));
        assertTrue(num(refund, "seconds", 0) < SkillValues.cooldownSeconds(obj(kit, "w"), 5));
        assertTrue(EngineClock.legacyTicksToEngine(integer(slow, "duration", 0)) >
                FrameProfile.of(eyes).activeEngineTicks() + FrameProfile.of(eyes).logicRecoveryEngineTicks()
                        + FrameProfile.of(q).windupEngineTicks());
    }

    @Test public void eachActionFitsItsPackagedClipAndKeepsRangedShotReleaseCues() throws IOException {
        for (String hero : List.of("enderman", "phantom", "illusioner", "piglin", "creaking")) {
            for (var row : skills(hero).entrySet()) {
                var skill = row.getValue().getAsJsonObject();
                if (integer(skill, "slot", 0) == 0) continue;
                String id = hero + "/" + row.getKey();
                var frame = FrameProfile.of(skill);
                var clip = read("assets/mobarena/animations/" + id);
                int length = Math.max(580, frame.windupMs() + frame.activeMs() + frame.animRecoveryMs());
                assertEquals(id, integer(clip, "durationMs", 0), length);
                if ("projectile".equals(str(obj(skill, "area"), "anchor", ""))) {
                    var cue = arr(clip, "notifies").get(0).getAsJsonObject();
                    assertEquals(id, "SOCKET_VFX", str(cue, "type", ""));
                    assertEquals(id, integer(cue, "timeMs", 0), frame.windupMs());
                }
            }
        }
    }
}
