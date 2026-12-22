package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.SkillPresentation;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static dev.mobarena.fullmod.server.TerrorStormRework.*;
import static org.junit.Assert.*;

public class TerrorStormReworkTest {
    private static JsonObject read(String name) throws IOException {
        try (var input = TerrorStormReworkTest.class.getResourceAsStream("/data/mobarena/mobarena/" + name + ".json")) {
            assertNotNull(name, input);
            return JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject spell(String hero, String id) throws IOException {
        return obj(obj(read("professions/" + hero), "skills"), id);
    }

    @Test public void eachTargetHasASeparateFearLockoutAndShorterHissWindow() {
        FearTimers first = new FearTimers(), second = new FearTimers();
        first.feared(5, true);
        assertTrue(first.amplified(5 + EngineClock.secondsToTicks(8) - 1));
        assertFalse(first.amplified(5 + EngineClock.secondsToTicks(8)));
        assertFalse(first.passiveReady(5 + EngineClock.secondsToTicks(10)));
        assertTrue(second.passiveReady(5 + EngineClock.secondsToTicks(10)));
        first.feared(5 + EngineClock.secondsToTicks(11), false);
        assertTrue(first.passiveReady(5 + EngineClock.secondsToTicks(12)));
        assertTrue(first.amplified(5 + EngineClock.secondsToTicks(12)));
        assertTrue(first.expired(5 + EngineClock.secondsToTicks(19)));
        assertEquals(117, hissDamage(52, 1000, false), .00001);
        assertEquals(117 * 1.75, hissDamage(52, 1000, true), .00001);
    }

    @Test public void drainPulsesRunForExactlyTwoSecondsAndHealOnActualLoss() {
        for (int done = 0; done < 5; done++) {
            assertEquals(15 + EngineClock.msToTicks(400 * (done + 1)), drainDue(15, done));
            assertEquals(done == 4 ? 106 : 26, drainDamage(26, 800, done + 1), .00001);
        }
        assertEquals(0, drainHeal(0, true), .00001);
        assertEquals(37.5, drainHeal(75, true), .00001);
        assertEquals(21, drainHeal(75, false), .00001);
        assertEquals(0, healthLost(70, 70, false), .00001);
        assertEquals(7, healthLost(7, -24, false), .00001);
        assertEquals(0, healthLost(12, 40, false), .00001);
        assertEquals(.5, drainHeal(healthLost(1, 1, true), true), .00001);
        assertEquals(3.5, drainHeal(healthLost(7, 1, true), true), .00001);
        assertTrue(drainRefund(2, true, true));
        assertFalse(drainRefund(2, true, false));
        assertFalse(drainRefund(5, false, false));
        assertTrue(drainRefund(5, true, false));
    }

    @Test public void blinkUsesTheInterruptibleCastOnceAndTheStormFollowsItForFourSeconds() throws IOException {
        var spell = spell("creeper", "creeper_crowstorm");
        assertTrue(ownsField("creeper_crowstorm"));
        assertTrue(bool(spell, "blinkOverWall", false));
        assertEquals(27, SkillPresentation.castWindup(spell));
        assertEquals(1350, FrameProfile.of(spell).windupMs());
        assertEquals("STANDARD", FrameProfile.of(spell).interruptibleBy());
        assertFalse(spell.has("channel"));
        assertEquals(0, integer(obj(spell, "area"), "delay", -1));
        int pulses = 0;
        for (int elapsed = 0; elapsed < EngineClock.secondsToTicks(5); elapsed++) {
            if (!pulseDue(elapsed, pulses)) continue;
            assertEquals(EngineClock.msToTicks(550 * pulses), elapsed);
            pulses++;
        }
        assertEquals(8, pulses);
    }

    @Test public void reapUsesTheGroundPointForOneEffigyAndOnlySilencesItsCore() throws IOException {
        var reap = spell("creeper", "phosphor_reap");
        assertFalse(ownsField("phosphor_reap"));
        assertEquals("ground", str(obj(reap, "area"), "anchor", ""));
        assertEquals("once", str(obj(reap, "area"), "hit", ""));
        assertEquals(1, arr(reap, "effects").asList().stream()
                .filter(e -> str(e.getAsJsonObject(), "type", "").equals("creeper_effigy_fear")).count());
        assertEquals(1, arr(reap, "effects").asList().stream()
                .filter(e -> str(e.getAsJsonObject(), "type", "").equals("creeper_reap_core")).count());
        Vec3 at = new Vec3(6, 4, -2);
        assertTrue(inReapCore(at.add(1.25, 3, 0), at));
        assertFalse(inReapCore(at.add(0, 0, 1.26), at));
    }

    @Test public void skyAndLeapEnterTheRuntimeOnceEvenOnEmptyGround() throws IOException {
        for (String id : new String[]{"sky_splitter", "stormbringer_leap"}) {
            var spell = spell("charged_creeper", id);
            assertTrue(ownsField(id));
            assertEquals("ground", str(obj(spell, "area"), "anchor", ""));
            var effects = arr(spell, "effects");
            assertEquals(1, effects.size());
            assertEquals("self", str(effects.get(0).getAsJsonObject(), "target", ""));
        }
        var sky = spell("charged_creeper", "sky_splitter");
        assertEquals(28, integer(obj(sky, "area"), "delay", -1));
        assertEquals(0, SkillPresentation.castWindup(sky));
        var leap = spell("charged_creeper", "stormbringer_leap");
        assertEquals(450, FrameProfile.of(leap).activeMs());
        assertTrue(bool(leap, "blinkOverWall", false));
    }

    @Test public void chargedCreeperDoesNotDoubleApplyStatsOrMaulScaling() throws IOException {
        var passive = spell("charged_creeper", "relentless_storm");
        assertEquals("attack", str(passive, "trigger", ""));
        var storm = read("statuses/volicreeper_storm_v20");
        assertEquals(5, integer(storm, "maxStacks", 0));
        assertEquals(.05, num(storm, "strength", 0), .00001);
        assertFalse(obj(storm, "stats").has("attack_speed"));
        var rush = read("statuses/volicreeper_rush_v20");
        assertFalse(obj(rush, "stats").has("move_speed"));
        var form = read("statuses/volicreeper_stormform_v20");
        assertEquals(.65, num(obj(form, "stats"), "attack_range", 0), .00001);
        assertEquals(.12, num(form, "strength", 0), .00001);
        var maul = arr(spell("charged_creeper", "frenzied_maul"), "effects").get(0).getAsJsonObject();
        assertEquals(.035, num(obj(maul, "scaling"), "ownerMaxHealth", 0), .00001);
        assertEquals(.72, num(maul, "adRatio", 0), .00001);
        assertEquals(18, levelValue(18, 81, 1), .00001);
        assertEquals(81, levelValue(18, 81, 18), .00001);
        assertEquals(79, levelValue(22, 79, 18), .00001);
    }
}
