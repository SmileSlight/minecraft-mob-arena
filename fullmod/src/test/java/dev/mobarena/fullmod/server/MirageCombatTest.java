package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.engine.EngineClock;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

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

    @Test public void onlyAConnectedBackstabSpendsTheMarkAndCourtGroundsItsVictims() throws IOException {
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
        var frenzy = obj(kit, "frenzy_step");
        assertEquals("enderman_court_060", str(frenzy, "activationBuff", ""));
        assertEquals(2, arr(frenzy, "effects").size());
        var ground = effect(obj(kit, "court"), "grounded");
        assertTrue(bool(ground, "requireHit", false));
        assertEquals(24, integer(ground, "duration", 0));
        var court = obj(obj(kit, "court"), "area");
        assertEquals("fixed", str(court, "anchor", ""));
        var forward = new Vec3(1, 0, 0);
        assertTrue(PlanarGeometry.inside(court, Vec3.ZERO, Vec3.ZERO, forward, forward.scale(5.5), .65));
        assertFalse(PlanarGeometry.inside(court, Vec3.ZERO, Vec3.ZERO, forward, forward.scale(5.51), .65));
        var escape = obj(kit, "afterimage");
        assertEquals("owner_costume", str(obj(effect(escape, "summon"), "summon"), "appearance", ""));
        assertEquals(20, integer(effect(escape, "invisible"), "duration", 0));
        assertTrue(TargetCastRules.instantSelf(obj(kit, "return_image")));
    }

    @Test public void warningSetsUpAFullDiveButNotALongFlyby() throws IOException {
        var kit = skills("phantom");
        var bank = obj(kit, "bank");
        assertEquals(1, arr(bank, "effects").size());
        var sleep = effect(bank, "sleep");
        assertFalse(sleep.has("condition"));
        assertEquals(20, integer(sleep, "duration", 0));
        var dive = obj(kit, "dive");
        var abduction = effect(dive, "sky_abduct");
        assertEquals("physical", str(abduction, "damageKey", ""));
        assertEquals(222, SkillValues.baseMagnitude(new JsonObject(), "phantom", "dive", abduction, 5)
                + 100 * num(abduction, "adRatio", 0), .001);
        assertEquals("landing", str(obj(dive, "travel"), "impact", ""));
        assertEquals(400, FrameProfile.of(dive).windupMs());
        var delay = integer(obj(dive, "travel"), "ticks", 0);
        assertEquals(8, delay);
        assertEquals(delay, integer(obj(dive, "area"), "delay", 0));
        var frames = FrameProfile.of(bank);
        int landing = frames.activeEngineTicks() + frames.logicRecoveryEngineTicks() + EngineClock.legacyTicksToEngine(delay);
        assertTrue(landing < EngineClock.legacyTicksToEngine(integer(sleep, "duration", 0)));
        var approach = obj(kit, "flyby");
        assertEquals(23, MatchBotCombat.reach(approach, 0), 0);
        assertEquals("line", str(obj(approach, "travel"), "impact", ""));
        assertTrue(V9RoleBRuntime.approachTicks(9, .107, num(obj(approach, "travel"), "approachSpeedMultiplier", 0))
                > integer(sleep, "duration", 0));
    }

    @Test public void mirrorVolleyConvergesFromThreeDecoysAndTheCasterOnASharedFocus() throws IOException {
        var q = obj(skills("illusioner"), "q");
        var area = obj(q, "area");
        var volley = effect(q, "mirror_volley");
        assertTrue(TargetCastRules.groundPoint(q));
        assertFalse(TargetCastRules.pointTarget(q));
        assertFalse(SkillShapeGeometry.chainsOnlyOnContact(area));
        assertFalse(area.has("ricochet"));
        assertEquals("self", str(volley, "target", ""));
        assertTrue(bool(volley, "oncePerCast", false));
        double range = num(area, "range", 0);
        assertEquals(9.5, range, .001);
        assertEquals(range, num(volley, "length", 0), .001);
        assertEquals(1.3, num(volley, "width", 0), .001);
        assertEquals(num(volley, "width", 0) / 2, num(area, "radius", 0), .001);
        var focus = new Vec3(3, 0, 4);
        assertEquals(focus, TargetCastRules.clampGroundPoint(Vec3.ZERO, focus, range));
        var clamped = TargetCastRules.clampGroundPoint(Vec3.ZERO, focus.scale(4), range);
        assertEquals(5.7, clamped.x, .001);
        assertEquals(7.6, clamped.z, .001);
        double base = SkillValues.baseMagnitude(new JsonObject(), "illusioner", "q", volley, 5)
                + 100 * num(volley, "apRatio", 0);
        assertEquals(186, base, .001);
        double width = num(volley, "width", 0) * .5;
        int hits = 0;
        for (int i = -1; i < 3; i++) {
            Vec3 from = i < 0 ? Vec3.ZERO : MarksmanRework.armyPoint(focus, i, 0);
            Vec3 beam = MarksmanRework.beamDirection(from, focus, Vec3.ZERO);
            Vec3 end = from.add(beam.scale(range));
            if (Double.isFinite(PlanarGeometry.segmentContact(from.x, from.z, end.x, end.z,
                    focus.x, focus.z, width))) hits++;
        }
        assertEquals(4, hits);
        assertEquals(381.3, base * MarksmanRework.volleyMultiplier(hits), .001);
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
        assertEquals("armor_break", str(marks.get(1).getAsJsonObject(), "key", ""));
        assertEquals(2, marks.size());
        for (var mark : marks) {
            assertEquals("buff", str(mark.getAsJsonObject(), "type", ""));
            assertEquals("target", str(mark.getAsJsonObject(), "subject", ""));
        }
        var coin = effect(obj(kit, "warrant"), "coin_toss");
        assertEquals("toss", str(coin, "mode", ""));
        assertEquals(6.5, num(coin, "radius", 0), .001);
        assertEquals(70, integer(coin, "duration", 0));
        assertTrue(bool(coin, "oncePerCast", false));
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

    @Test public void watchingTheGroveTradesFearForASlowAndAvoidsTheRoot() throws IOException {
        var kit = skills("creaking");
        var eyes = obj(kit, "r");
        var slow = effect(eyes, "slow");
        inverse(effect(eyes, "fear"), slow);
        var facing = obj(slow, "condition");
        assertEquals("looking_at", str(facing, "type", ""));
        assertEquals("target", str(facing, "subject", ""));
        assertEquals(65, num(facing, "angle", 0), 0);
        var q = obj(kit, "q");
        var root = effect(q, "root");
        inverse(root, slow);
        assertTrue(bool(root, "requireHit", false));
        assertEquals(20, integer(root, "duration", 0));
        assertEquals(21, integer(effect(eyes, "fear"), "duration", 0));
        assertEquals(.45, num(slow, "amount", 0), 0);
        assertEquals(2, arr(q, "effects").size());
        assertTrue(EngineClock.legacyTicksToEngine(integer(slow, "duration", 0)) >
                FrameProfile.of(eyes).activeEngineTicks() + FrameProfile.of(eyes).logicRecoveryEngineTicks()
                        + FrameProfile.of(q).windupEngineTicks());
    }

    @Test public void eachActionFitsItsPackagedClipAndKeepsRangedShotReleaseCues() throws IOException {
        for (String hero : List.of("enderman", "phantom", "illusioner", "piglin", "creaking")) {
            var actions = read("assets/mobarena/action_profiles/" + hero);
            for (var row : skills(hero).entrySet()) {
                var skill = row.getValue().getAsJsonObject();
                if (integer(skill, "slot", 0) == 0) continue;
                String id = hero + "/" + row.getKey();
                var frame = FrameProfile.of(skill);
                var clip = read("assets/mobarena/animations/" + id);
                var profile = obj(actions, row.getKey());
                assertEquals(id, integer(clip, "durationMs", 0), integer(profile, "baseDurationMs", -1));
                int contact = Math.max(20, frame.windupMs());
                assertEquals(id, contact, integer(profile, "contactMs", 0));
                assertEquals(id, contact + frame.activeMs() + frame.logicRecoveryMs(), integer(profile, "logicFreeAtMs", 0));
                // Payout follows the repeated release events until the entire volley has been played.
                boolean volley = "piglin/payout".equals(id);
                assertEquals(id, volley, bool(profile, "eventDriven", false));
                int length = volley ? integer(clip, "durationMs", 0) : contact + frame.activeMs() + frame.animRecoveryMs();
                assertEquals(id, length, integer(profile, "durationMs", 0));
                var release = arr(profile, "notifies").get(0).getAsJsonObject();
                assertEquals(id, contact, integer(release, "timeMs", -1));
                if ("projectile".equals(str(obj(skill, "area"), "anchor", ""))) {
                    var cue = arr(clip, "notifies").get(0).getAsJsonObject();
                    assertEquals(id, "SOCKET_VFX", str(cue, "type", ""));
                    assertEquals(id, integer(cue, "timeMs", 0), integer(profile, "baseContactMs", -1));
                    assertEquals(id, "SOCKET_VFX", str(release, "type", ""));
                }
            }
        }
    }
}
