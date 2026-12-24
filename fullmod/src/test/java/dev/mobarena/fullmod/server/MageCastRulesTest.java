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
        var furnace = obj(skills, "furnace");
        assertEquals(List.of(10, 20, 30, 40), pulses(obj(furnace, "area")));
        assertEquals("blaze_open", str(obj(furnace, "startBuff"), "key", ""));
        assertEquals(45, integer(obj(furnace, "startBuff"), "duration", 0));
        assertEquals(-6, num(obj(config("statuses/blaze_open"), "stats"), "armor", 0), 0);
    }

    @Test public void blazeGainsAThirdSingleShotAtRankFourAndRefillsSerially() throws IOException {
        var q = obj(obj(config("professions/blaze"), "skills"), "salvo");
        var charges = new SkillLifecycle();
        long refill = (long)Math.ceil(EngineClock.targetTps() * 5.5);
        assertEquals(3, charges.charges("salvo", q, 1, 0));
        assertEquals(3, charges.charges("salvo", q, 5, 0));
        var area = obj(q, "area");
        assertEquals("once", str(area, "hit", ""));
        assertEquals(List.of(1), pulses(area));
        assertEquals("blaze_orbit_salvo", str(arr(q, "effects").get(0).getAsJsonObject(), "type", ""));
        charges.accepted("salvo", q, 0, false);
        assertEquals(2, charges.charges("salvo", q, 4, 0));
        charges.accepted("salvo", q, 5, false);
        charges.accepted("salvo", q, 10, false);
        assertEquals(0, charges.charges("salvo", q, 4, refill - 1));
        assertEquals(1, charges.charges("salvo", q, 4, refill));
        assertEquals(2, charges.charges("salvo", q, 4, 2 * refill));
        assertEquals(3, charges.charges("salvo", q, 4, 3 * refill));
    }

    @Test public void ghastTelegraphsBeforeItsThreeProjectilePulses() throws IOException {
        var r = obj(obj(config("professions/ghast"), "skills"), "salvo");
        var area = obj(r, "area");
        var channel = obj(r, "channel");
        assertEquals(0, num(r, "healthCost", 0), 0);
        assertEquals(45, num(r, "cost", 0), 0);
        assertFalse(bool(channel, "interruptOnDamage", true));
        assertTrue(MageCastRules.timedSalvo("ghast", "salvo", area));
        assertFalse(MageCastRules.timedSalvo("blaze", "salvo", area));
        MageCastRules.prepareSalvo(area, integer(channel, "durationTicks", 0), integer(channel, "intervalTicks", 0));
        assertEquals(45, integer(area, "duration", 0));
        assertEquals(List.of(7, 22, 37), pulses(area));
        var frames = dev.mobarena.fullmod.data.FrameProfile.of(r);
        assertEquals(integer(area, "delay", 0) * 50, frames.windupMs());
        assertTrue(ArenaSkills.borrowsWindup(frames, r));
        assertEquals("ghast_artillery_ritual", str(arr(r, "effects").get(0).getAsJsonObject(), "type", ""));
    }

    @Test public void guardianThreadAppliesControlOnItsFourthPulseWithoutRetiredFocus() throws IOException {
        var hero = config("professions/guardian");
        var skills = obj(hero, "skills");
        var thread = obj(skills, "thread");
        assertEquals(List.of(10, 20, 30, 40), pulses(obj(thread, "area")));
        assertEquals(500, dev.mobarena.fullmod.data.FrameProfile.of(thread).windupMs());
        assertFalse(obj(thread, "channel").has("moveWhileBuff"));
        assertEquals("guardian_laser_tether", str(arr(thread, "effects").get(0).getAsJsonObject(), "type", ""));
        assertEquals("guardian_prism_node", str(arr(obj(skills, "flick"), "effects").get(0).getAsJsonObject(), "type", ""));
        var scale = obj(skills, "scale");
        assertEquals(240, dev.mobarena.fullmod.data.FrameProfile.of(scale).windupMs());
        assertEquals("guardian_prism_slice", str(arr(scale, "effects").get(0).getAsJsonObject(), "type", ""));
        assertEquals("guardian_fusion_beam", str(arr(obj(skills, "prism"), "effects").get(0).getAsJsonObject(), "type", ""));
    }
}
