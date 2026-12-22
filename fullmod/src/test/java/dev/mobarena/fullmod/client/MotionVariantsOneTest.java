package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.engine.EngineClock;
import org.junit.Test;

import static org.junit.Assert.*;

public final class MotionVariantsOneTest {
    @Test public void tapIsStrictlyBelowTheRealElevenTickKnockupBoundary() {
        for (int scale : new int[]{1, 2, 3, 6}) {
            assertEquals("q_tap", MotionVariantsOne.chargeRelease("lunge", 11L * scale - 1, 26 * scale));
            assertNull(MotionVariantsOne.chargeRelease("lunge", 11L * scale, 26 * scale));
            assertEquals("q_short", MotionVariantsOne.chargeRelease("pierce_lance", 23L * scale - 1, 23 * scale));
            assertNull(MotionVariantsOne.chargeRelease("pierce_lance", 23L * scale, 23 * scale));
        }
        assertNull(MotionVariantsOne.chargeRelease("lunge", -1, 26));
        assertNull(MotionVariantsOne.chargeRelease("lunge", 0, 0));
    }

    @Test public void chargeBindsToTheActualReleaseAndNeverLeaksThroughCancel() {
        var variants = new MotionVariantsOne();
        String skill = "pierce_lance";
        variants.cue(cue(Wire.CUE_WINDUP, 9, 0, 69, 0), skill, 0);
        variants.cue(cue(Wire.CUE_CAST, 12, 30, 25, 0), skill, 500);
        assertEquals("q_short", clip(variants, "stray", "q", skill, 12, 500));
        variants.cue(cue(Wire.CUE_WINDUP, 15, 100, 69, 0), skill, 1600);
        variants.cue(cue(Wire.CUE_CANCEL, 15, 101, 0, 0), skill, 1620);
        variants.cue(cue(Wire.CUE_CAST, 16, 122, 25, 0), skill, 2000);
        assertNull(clip(variants, "stray", "q", skill, 16, 2000));
    }

    @Test public void oneChoicePerAcceptedShotAndNoComboAfterPause() {
        var variants = new MotionVariantsOne();
        String[] expected = {null, "q_pair", "q_fan", null};
        for (int i = 0; i < 4; i++) {
            double now = i == 3 ? 5000 : i * 500;
            for (int n = 0; n < 2; n++) {
                variants.cue(cue(Wire.CUE_CAST, 100 + i, i * 30, 20, 0), "salvo", now);
                assertEquals(expected[i], clip(variants, "blaze", "q", "salvo", 100 + i, now));
            }
        }
    }

    @Test public void confirmedSecondaryFxDrivesOnlyItsOwnHeroAndExpires() {
        var variants = new MotionVariantsOne();
        variants.fx(fx("frost_chain", 0, 10), 0);
        assertNull(variants.sustained(-1, "stray", 10));
        variants.fx(fx("frost_chain", 0, 12), 1100);
        assertEquals("r_spread", variants.sustained(-1, "stray", 1300));
        assertNull(variants.sustained(-1, "bogged", 1300));
        assertNull(variants.sustained(-1, "stray", 2000));
        variants.fx(fx("crowstorm", 3, 80), 2200);
        assertEquals("tempest", variants.sustained(-1, "creeper", 3100));
        variants.fx(fx("crowstorm", 0, 0), 3400);
        assertNull(variants.sustained(-1, "creeper", 3400));
    }

    @Test public void fullPoisonTargetWinsEvenWhenAnotherHitIsLight() {
        var variants = new MotionVariantsOne();
        variants.fx(fx("toxic_pop", 1, 10), 0);
        assertEquals("e_light", clip(variants, "bogged", "e", "toxic_expunge", 1, 10));
        variants.fx(fx("toxic_pop", 2.8F, 10), 20);
        variants.fx(fx("toxic_pop", 1, 10), 22);
        assertNull(clip(variants, "bogged", "e", "toxic_expunge", 1, 25));
        assertNull(clip(variants, "bogged", "e", "toxic_expunge", 2, 500));
    }

    @Test public void empoweredAndConsumedOnlyAffectTheRightCast() {
        var variants = new MotionVariantsOne();
        variants.cue(cue(Wire.CUE_CAST, 5, 0, 20, Wire.CUE_EMPOWERED), "riptide", 0);
        assertEquals("longrush", clip(variants, "drowned", "w", "riptide", 5, 10));
        assertNull(clip(variants, "drowned", "w", "riptide", 6, 600));
        variants.cue(cue(Wire.CUE_CAST, 7, 60, 20, Wire.CUE_CONSUMED), "e", 1000);
        assertEquals("e_phase", clip(variants, "vex", "e", "e", 7, 1000));
        assertNull(clip(variants, "vex", "e", "e", 8, 1600));
    }

    @Test public void normalFlightAndLaterShotsCannotInheritTheWallReturn() {
        var variants = new MotionVariantsOne();
        var redirect = new Wire.Region(1, -1, 1, 1, 71, 10, Wire.REGION_REDIRECT,
                0, 0, 0, 0, 0, 1, 4, -1, Wire.REGION_RETURNING, 3, 1, 1, -1);
        assertNull(clip(variants, "breeze", "q", "q", 71, 0));
        variants.returning(redirect, 100);
        assertEquals("q_wall", clip(variants, "breeze", "q", "q", 71, 100));
        assertNull(clip(variants, "breeze", "q", "q", 72, 1000));
    }

    @Test public void aSecondStepRequiresASeparateAcceptedCastInsideTheRecastWindow() {
        var variants = new MotionVariantsOne();
        int[] times = {0, 400, 1400, 2400, 3000, 6100};
        String[] expected = {null, "e_pair", null, "e_second", null, null};
        for (int i = 0; i < times.length; i++) {
            int id = i + 50;
            variants.cue(cue(Wire.CUE_CAST, id, times[i], 10, 0), "e", times[i]);
            assertEquals(expected[i], clip(variants, "breeze", "e", "e", id, times[i]));
        }
    }

    private static Wire.Cue cue(int phase, int serial, long tick, int duration, int flags) {
        return new Wire.Cue(1, -1, 1, 1, phase, serial, tick, 0, 0, 0, 0, 0, 1, duration, flags);
    }

    private static Wire.Fx fx(String name, float radius, int ticks) {
        return new Wire.Fx("visual:v20_" + name, -1, 0, 0, 0, radius, 0, 0, EngineClock.legacyTicksToEngine(ticks));
    }

    private static String clip(MotionVariantsOne variants, String hero, String base, String skill, int serial, double now) {
        var view = new PlayerActions.ActionView(hero, skill, .5F, false, 1, serial, null, 1);
        return variants.variant(-1, hero, base, view, now);
    }
}
