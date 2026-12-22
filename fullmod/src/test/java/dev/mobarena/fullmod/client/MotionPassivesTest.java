package dev.mobarena.fullmod.client;

import com.google.gson.JsonParser;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.SlimeCue;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.*;

public final class MotionPassivesTest {
    private static Wire.Cue cue(int phase, int flags) {
        return new Wire.Cue(1, 1, 1, 1, phase, 4, 10, 0, 0, 0, 0, 0, 1, 20, flags);
    }

    private static Wire.Fx fx(String id, int duration) {
        return new Wire.Fx(id, 1, 0, 0, 0, 0, 0, 1, duration);
    }

    private static MotionActions.Selection sample(MotionPassives passives, String style, double ms) {
        return passives.select(-1, MotionLibrary.get(style), style, ms, null, null);
    }

    @Test public void authoredOneShotsMatchTheirRealSkillOrFollowUp() throws IOException {
        try (var stream = getClass().getResourceAsStream("/data/mobarena/mobarena/catalog/default.json")) {
            var heroes = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("professions");
            var forms = new HashSet<>(heroes.keySet());
            forms.add("ender_dragon_grounded");
            int count = 0;
            for (String style : forms) {
                var clip = MotionPassives.clip(MotionLibrary.get(style));
                // Bow, magazine and the drowned's shoal use the weapon or movement layer.
                if (Set.of("skeleton", "pillager", "drowned").contains(style)) {
                    assertNull(style, clip);
                    continue;
                }
                assertNotNull(style, clip);
                assertFalse(style, clip.loop());
                var hero = heroes.getAsJsonObject(style.replaceFirst("_grounded$", ""));
                String expected = switch (style) {
                    case "panda" -> "tai_chi_strike";
                    case "spider" -> "ambush_hit_v6";
                    case "ender_dragon_grounded" -> "crystal_followup";
                    default -> hero.get("passiveId").getAsString();
                };
                assertEquals(style, expected, clip.skillId());
                count++;
            }
            assertEquals(50, count);
        }
    }

    @Test public void hitRequiredAndASecondTargetDoesNotRestartTheSwing() {
        var p = new MotionPassives();
        p.cue(cue(Wire.CUE_CAST, 0), "quill", 0);
        assertNull(sample(p, "guardian", 20));
        p.cue(cue(Wire.CUE_IMPACT, 0), "quill", 100);
        assertEquals("passive_quill", sample(p, "guardian", 100).clip().id());
        var before = sample(p, "guardian", 240);
        assertEquals(1, before.weight(), .001);
        p.cue(cue(Wire.CUE_IMPACT, 0), "quill", 250);
        assertTrue(sample(p, "guardian", 260).time() > before.time());
        p.cue(cue(Wire.CUE_BASIC, 0), "", 265);
        assertNull(sample(p, "guardian", 350));
    }

    @Test public void distinguishBlobPickupFromEnemyCrushAndNormalFromEmpoweredGnaw() {
        var p = new MotionPassives();
        p.cue(cue(Wire.CUE_IMPACT, SlimeCue.ENEMY_CONTACT), "molt", 0);
        assertNull(sample(p, "slime", 0));
        p.cue(cue(Wire.CUE_IMPACT, SlimeCue.FRIENDLY_CONTACT), "molt", 20);
        assertEquals("passive_molt", sample(p, "slime", 50).clip().id());
        p = new MotionPassives();
        p.cue(cue(Wire.CUE_IMPACT, 0), "gnaw", 0);
        assertNull(sample(p, "silverfish", 0));
        p.cue(cue(Wire.CUE_IMPACT, Wire.CUE_EMPOWERED), "gnaw", 20);
        assertEquals("passive_hide", sample(p, "silverfish", 50).clip().id());
    }

    @Test public void crystalCreationIsNotItsLeaseRefreshOrTheLandingHit() {
        var p = new MotionPassives();
        p.fx(fx("visual:v19_dragon_crystal", EngineClock.legacyTicksToEngine(118)), 10);
        assertNull(sample(p, "ender_dragon", 20));
        p.fx(fx("visual:v19_dragon_crystal", EngineClock.legacyTicksToEngine(130)), 30);
        assertEquals("passive_crystal", sample(p, "ender_dragon", 40).clip().id());
        assertNull(sample(p, "ender_dragon_grounded", 50));
        p.cue(cue(Wire.CUE_IMPACT, 0), "crystal_followup", 55);
        assertEquals("passive_followup", sample(p, "ender_dragon_grounded", 60).clip().id());
        assertNull(sample(p, "ender_dragon_grounded", 2200));
    }

    @Test public void castHasPriorityAndBrokenPassiveDoesNotResume() {
        var p = new MotionPassives();
        var rig = MotionLibrary.get("blaze");
        var cast = new PlayerActions.ActionView("blaze", "q", .6F, false, 1, 12, null, 0);
        p.cue(cue(Wire.CUE_FIELD_START, 0), "cage", 100);
        assertNull(p.select(-1, rig, "blaze", 160, cast, null));
        var resumed = sample(p, "blaze", 220);
        assertTrue(resumed.time() > 0);
        assertEquals(0, resumed.weight(), .001);
        assertEquals(1, sample(p, "blaze", 400).weight(), .001);
        p.fx(fx("status:break_passive", EngineClock.msToTicks(300)), 410);
        assertNull(sample(p, "blaze", 430));
        assertNull(sample(p, "blaze", 750));
    }
}
