package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillPresentation;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.movement.MotionCurve;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class WardenEchoTest {
    private static JsonObject data(String path) throws IOException {
        try (var stream = WardenEchoTest.class.getResourceAsStream("/data/mobarena/mobarena/" + path + ".json")) {
            assertNotNull(path, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject skill(String id) throws IOException {
        return obj(obj(data("professions/warden"), "skills"), id);
    }

    private static JsonObject effect(JsonObject skill, String key) {
        return arr(skill, "effects").asList().stream().map(e -> e.getAsJsonObject())
                .filter(e -> str(e, "key", str(e, "type", "")).equals(key)).findFirst().orElseThrow();
    }

    private static void threshold(JsonObject rule, int stacks) {
        assertEquals("buff", str(rule, "type", ""));
        assertEquals("target", str(rule, "subject", ""));
        assertEquals("sculk_echo", str(rule, "key", ""));
        assertEquals(stacks, integer(rule, "value", 0));
    }

    @Test public void actionAndFootstepMarksShareRadiusLifetimeAndTierLimit() throws IOException {
        var passive = skill("vibration");
        assertEquals(7, num(obj(passive, "area"), "radius", 0), 0);
        assertEquals(20, integer(passive, "interval", 0));
        var mark = data("statuses/sculk_echo");
        assertEquals(3, integer(mark, "maxStacks", 0));
        assertEquals(100, integer(mark, "duration", 0));
        for (String id : List.of("vibration", "tap", "listen", "pursue"))
            assertEquals(100, integer(effect(skill(id), "sculk_echo"), "duration", 0));
        var counts = new JsonObject();
        var snapshot = new JsonObject();
        snapshot.add("counts", counts);
        for (int tier = 0; tier <= 3; tier++) {
            counts.addProperty("sculk_echo", tier);
            int flags = WardenEcho.tierFlags(snapshot) | 5;
            assertEquals(tier, (flags >>> 3) & 3);
            assertEquals(5, flags & 7);
            assertEquals(0, flags >>> 5);
        }
    }

    @Test public void footstepsStopAtTwoWithoutRefreshingAndCombatCanCompleteTheMark() throws IOException {
        var passive = skill("vibration");
        var gate = obj(passive, "condition");
        assertEquals("all", str(gate, "type", ""));
        var parts = arr(gate, "children");
        assertEquals(2, parts.size());
        var moving = parts.get(0).getAsJsonObject();
        assertEquals("moving", str(moving, "type", ""));
        assertEquals("target", str(moving, "subject", ""));
        var belowCap = parts.get(1).getAsJsonObject();
        assertEquals("not", str(belowCap, "type", ""));
        var cap = arr(belowCap, "children");
        assertEquals(1, cap.size());
        threshold(cap.get(0).getAsJsonObject(), 2);
        assertFalse(passive.toString().contains("surface_tag"));
        for (String id : List.of("vibration", "listen", "tap"))
            assertFalse(effect(skill(id), "sculk_echo").has("condition"));
    }

    @Test public void tapChecksBeforeAddingAndShieldsOnlyOnce() throws IOException {
        var tap = skill("tap");
        var effects = arr(tap, "effects").asList();
        var silence = effect(tap, "silence");
        var shield = effect(tap, "shield");
        for (var gated : List.of(silence, shield)) {
            threshold(obj(gated, "condition"), 2);
            assertTrue(bool(gated, "requireHit", false));
            assertTrue(effects.indexOf(gated) < effects.indexOf(effect(tap, "sculk_echo")));
        }
        assertEquals(20, integer(silence, "duration", 0));
        assertEquals(550, FrameProfile.of(tap).windupMs());
        assertTrue(bool(shield, "oncePerCast", false));
        assertEquals("self", str(shield, "target", ""));
        assertEquals(55, integer(shield, "duration", 0));
        assertEquals(156, num(shield, "amount", 0) + num(obj(shield, "scaling"), "ownerMaxHealth", 0) * 1100, 1e-6);
        var refund = effect(tap, "resource");
        assertTrue(bool(refund, "requireHit", false) && bool(refund, "oncePerCast", false));
        assertFalse(refund.has("condition"));
        assertEquals("self", str(refund, "target", ""));
        assertEquals(18, integer(refund, "amount", 0));
    }

    @Test public void wellPulsesTwiceRegardlessOfFootsteps() throws IOException {
        var well = skill("listen");
        var area = obj(well, "area");
        int delay = integer(area, "delay", 0), end = integer(area, "duration", 0);
        assertEquals("repeat", str(area, "hit", ""));
        assertEquals(0, SkillPresentation.castWindup(well));
        assertEquals(30, end - delay);
        assertEquals(List.of(5, 20), IntStream.range(delay, end)
                .filter(t -> (t - delay) % integer(area, "every", 1) == 0).boxed().toList());
        for (String key : List.of("blind", "sculk_echo")) {
            assertFalse(bool(effect(well, key), "oncePerCast", false));
            assertTrue(bool(effect(well, key), "requireHit", false));
        }
        assertEquals(24, integer(effect(well, "blind"), "duration", 0));
        assertEquals(1, integer(effect(well, "sculk_echo"), "stacks", 0));
        for (var row : arr(well, "effects")) assertFalse(row.getAsJsonObject().has("condition"));
    }

    @Test public void pursueOnlyAddsOneAfterPullAndFearChecks() throws IOException {
        var pursue = skill("pursue");
        assertTrue(TargetCastRules.pointTarget(pursue));
        threshold(obj(pursue, "condition"), 1);
        threshold(obj(effect(pursue, "pull"), "condition"), 2);
        threshold(obj(effect(pursue, "fear"), "condition"), 3);
        var effects = arr(pursue, "effects").asList();
        var last = effects.getLast().getAsJsonObject();
        assertEquals("sculk_echo", str(last, "key", ""));
        var condition = obj(last, "condition");
        assertEquals("not", str(condition, "type", ""));
        threshold(arr(condition, "children").get(0).getAsJsonObject(), 2);
        assertFalse(effect(pursue, "slow").has("condition"));
    }

    @Test public void closeRangePullCannotCrossTheCaster() throws IOException {
        var pull = effect(skill("pursue"), "pull");
        double strength = num(pull, "amount", 0);
        assertEquals(.75, strength, 0);
        double reach = num(skill("pursue"), "targetRange", 0);
        double slam = num(obj(skill("tap"), "area"), "radius", 0);
        for (int rank = 1; rank <= 5; rank++) {
            double impulse = strength + num(pull, "perRank", 0) * (rank - 1);
            double distance = MotionCurve.dashDistance(WardenEcho.pullPower(reach - 1, impulse));
            assertEquals(3.6 + (rank - 1) * .12, distance, 1e-6);
            assertTrue(reach - distance < slam);
        }
        assertEquals(8, integer(effect(skill("pursue"), "fear"), "duration", 0));
        assertEquals(0, WardenEcho.pullPower(-.3, strength), 0);
        assertEquals(.8, MotionCurve.dashDistance(WardenEcho.pullPower(.8, strength)), 1e-6);
        assertEquals(strength, WardenEcho.pullPower(5, strength), 0);
    }

    @Test public void sonicAimsFreelyAndAddsTrueDamageAtFullEchoBeforeClearingIt() throws IOException {
        var sonic = skill("sonic");
        var area = obj(sonic, "area");
        assertFalse(TargetCastRules.pointTarget(sonic));
        assertFalse(sonic.has("initialTargetCondition"));
        assertFalse(bool(sonic, "requireInitialTarget", false));
        assertEquals(18, integer(obj(sonic, "channel"), "durationTicks", 0));
        assertEquals(18, integer(area, "delay", 0));
        assertEquals(0, SkillPresentation.castWindup(sonic));
        assertEquals("ignore", str(area, "occlusion", ""));
        Vec3 forward = new Vec3(0, 0, 1);
        assertTrue(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, forward, forward.scale(12), 0));
        assertFalse(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, forward, new Vec3(6, 0, 10), 0));
        var full = obj(effect(sonic, "true"), "condition");
        threshold(full, 3);
        assertEquals(full, obj(effect(sonic, "fear"), "condition"));
        var magic = effect(sonic, "magic");
        assertFalse(magic.has("condition"));
        assertEquals(150, integer(magic, "amount", 0));
        assertEquals(110, integer(effect(sonic, "true"), "amount", 0));
        assertTrue(bool(effect(sonic, "fear"), "requireHit", false));
        assertEquals(18, integer(effect(sonic, "fear"), "duration", 0));
        var effects = arr(sonic, "effects").asList();
        assertEquals(List.of("magic", "true", "fear", "sculk_echo"), effects.stream()
                .map(row -> str(row.getAsJsonObject(), "key", "")).toList());
        var clear = effects.getLast().getAsJsonObject();
        assertTrue(bool(clear, "requireHit", false));
        assertFalse(clear.has("condition"));
        assertEquals("remove_buff", str(clear, "type", ""));
        assertEquals("sculk_echo", str(clear, "key", ""));
    }
}
