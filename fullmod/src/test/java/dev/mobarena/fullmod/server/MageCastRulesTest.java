package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class MageCastRulesTest {
    private static JsonObject config(String path) throws IOException {
        try (var stream = MageCastRulesTest.class.getResourceAsStream("/data/mobarena/mobarena/" + path + ".json")) {
            assertNotNull(path, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static List<Integer> pulses(JsonObject area) {
        int delay = integer(area, "delay", 0);
        return IntStream.range(delay, integer(area, "duration", 1))
                .filter(tick -> (tick - delay) % integer(area, "every", 1) == 0).boxed().toList();
    }

    @Test public void overheatArmsOnceAndDoesNotRecheckHeatAfterTheFirstVictim() throws IOException {
        var blaze = config("professions/blaze");
        var skills = obj(blaze, "skills");
        var passive = obj(skills, "cage");
        double maxHeat = num(obj(blaze, "resource"), "max", 0);
        assertEquals(100, maxHeat, 0);
        assertEquals(120, integer(obj(blaze, "resource"), "decayAfterCombatTicks", 0));
        assertEquals(maxHeat, num(obj(blaze, "resourceSpellBoost"), "maximum", 0), 0);
        assertNull(MageCastRules.fireRing(passive, maxHeat - 1));
        var ring = MageCastRules.fireRing(passive, maxHeat);
        assertNotNull(ring);
        assertFalse(ring.has("condition"));
        assertTrue(passive.has("condition"));
        assertEquals(3.5, num(obj(ring, "area"), "radius", 0), 0);
        assertEquals(List.of(0), pulses(obj(ring, "area")));
        var vent = arr(ring, "effects").asList().stream().map(row -> row.getAsJsonObject())
                .filter(row -> "resource".equals(str(row, "type", ""))).findFirst().orElseThrow();
        assertEquals(-50, num(vent, "amount", 0), 0);
        assertNull(MageCastRules.fireRing(passive, maxHeat + num(vent, "amount", 0)));
        assertEquals(List.of(10, 20, 30, 40), pulses(obj(obj(skills, "furnace"), "area")));
        assertEquals(.18, num(config("statuses/blaze_rods"), "strength", 0), 0);
    }

    @Test public void blazeCanStoreTwoCastsOnlyFromRankThreeAndRefillsThemSerially() throws IOException {
        var q = obj(obj(config("professions/blaze"), "skills"), "salvo");
        var charges = new SkillLifecycle();
        long sixSeconds = EngineClock.targetTps() * 6L;
        assertEquals(1, charges.charges("salvo", q, 2, 0));
        assertEquals(2, charges.charges("salvo", q, 3, 0));
        charges.accepted("salvo", q, 0, false);
        charges.accepted("salvo", q, 5, false);
        assertEquals(0, charges.charges("salvo", q, 3, sixSeconds - 1));
        assertEquals(1, charges.charges("salvo", q, 3, sixSeconds));
        assertEquals(2, charges.charges("salvo", q, 3, 2 * sixSeconds));
    }

    @Test public void ghastFiresImmediatelyAndOnlyTheOpeningShotCanFrightenOrPush() throws IOException {
        var r = obj(obj(config("professions/ghast"), "skills"), "salvo");
        var area = obj(r, "area");
        var channel = obj(r, "channel");
        assertEquals(0, num(r, "healthCost", 0), 0);
        assertEquals(28, num(r, "cost", 0), 0);
        assertFalse(bool(channel, "interruptOnDamage", true));
        assertTrue(MageCastRules.immediateSalvo("ghast", "salvo", area));
        assertFalse(MageCastRules.immediateSalvo("blaze", "salvo", area));
        MageCastRules.prepareSalvo(area, integer(channel, "durationTicks", 0), integer(channel, "intervalTicks", 0));
        assertEquals(45, integer(area, "duration", 0));
        assertEquals(List.of(0, 15, 30), pulses(area));
        int missiles = 0, controls = 0;
        for (var effect : arr(r, "effects")) {
            var value = effect.getAsJsonObject();
            assertFalse(bool(value, "firstPulse", false));
            if ("object".equals(str(value, "type", ""))) {
                assertFalse(value.has("condition"));
                missiles++;
            } else {
                var gate = obj(value, "condition");
                assertEquals("not", str(gate, "type", ""));
                var time = arr(gate, "children").get(0).getAsJsonObject();
                assertEquals("cast_time_at_least", str(time, "type", ""));
                assertEquals(List.of(0), pulses(area).stream().filter(t -> t < num(time, "value", 0)).toList());
                controls++;
            }
        }
        assertEquals(1, missiles);
        assertEquals(2, controls);
        assertEquals(.20, num(config("statuses/ghast_ethereal_v8"), "strength", 0), 0);
    }

    @Test public void guardianFocusIsExactlyTwentyPercentForEveryRankAndAbilityPower() throws IOException {
        var hero = config("professions/guardian");
        var skills = obj(hero, "skills");
        var thread = obj(skills, "thread");
        var effects = arr(thread, "effects");
        var normal = effects.get(1).getAsJsonObject();
        var focused = effects.get(2).getAsJsonObject();
        assertEquals(List.of(10, 20, 30, 40), pulses(obj(thread, "area")));
        assertEquals("guardian_focus_v8", str(obj(thread, "channel"), "moveWhileBuff", ""));
        assertEquals(70, integer(config("statuses/guardian_focus_v8"), "duration", 0));
        assertEquals(70, integer(arr(obj(skills, "flick"), "effects").get(0).getAsJsonObject(), "duration", 0));
        for (int rank = 1; rank <= 5; rank++) {
            for (double power : new double[]{0, 54, 152.6, 350}) {
                double base = SkillValues.baseMagnitude(hero, "guardian", "thread", normal, rank)
                        + power * num(normal, "apRatio", 0);
                double buffed = SkillValues.baseMagnitude(hero, "guardian", "thread", focused, rank)
                        + power * num(focused, "apRatio", 0);
                assertEquals(1.2 * base, buffed, 1e-8);
            }
        }
        var weaken = arr(obj(skills, "scale"), "effects").get(2).getAsJsonObject();
        assertEquals("buff", str(obj(weaken, "condition"), "type", ""));
        assertEquals("mr_break", str(obj(weaken, "condition"), "key", ""));
    }
}
