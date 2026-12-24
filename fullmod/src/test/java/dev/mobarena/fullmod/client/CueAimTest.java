package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.Wire;
import org.junit.Test;
import static org.junit.Assert.*;

public final class CueAimTest {
    private static Wire.Cue cue(int skill, int phase, int flags, int duration) {
        return new Wire.Cue(1, 1, 1, skill, phase, 4, 10, 0, 0, 0, 0, 0, 1, duration, flags);
    }

    @Test public void blastAndImpactCannotSteerTheNextAction() {
        assertTrue(SkeletonClient.controlsAim(cue(1, Wire.CUE_WINDUP, 1, 4)));
        assertTrue(SkeletonClient.controlsAim(cue(1, Wire.CUE_CAST, 1 | Wire.CUE_EMPOWERED, 10)));
        assertFalse(SkeletonClient.controlsAim(cue(1, Wire.CUE_CAST, 1 | Wire.CUE_TERMINAL | Wire.CUE_EMPOWERED, 12)));
        assertFalse(SkeletonClient.controlsAim(cue(4, Wire.CUE_CAST, 3 | Wire.CUE_TERMINAL | Wire.CUE_CRITICAL, 14)));
        assertFalse(SkeletonClient.controlsAim(cue(4, Wire.CUE_IMPACT, 0, 4)));
        assertFalse(SkeletonClient.controlsAim(cue(4, Wire.CUE_FIELD_END, 0, 0)));
    }

    @Test public void actualShotsAndCancelStillControlFacing() {
        assertTrue(SkeletonClient.controlsAim(cue(-1, Wire.CUE_BASIC, 0, 20)));
        assertTrue(SkeletonClient.controlsAim(cue(-1, Wire.CUE_PROJECTILE, 0, 0)));
        assertTrue(SkeletonClient.controlsAim(cue(4, Wire.CUE_PROJECTILE, Wire.CUE_CRITICAL, 10)));
        assertTrue(SkeletonClient.controlsAim(cue(4, Wire.CUE_CANCEL, 0, 0)));
    }
}
