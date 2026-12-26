package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.movement.HeroInput;
import net.minecraft.world.entity.player.Input;
import org.junit.Test;

import static org.junit.Assert.*;

public class HeroMovementControlTest {
    private static final Input DIAGONAL = new Input(true, false, false, true, true, true, true);

    @Test public void heroKeepsDirectionAndShiftButLosesVanillaJumpAndSprint() {
        var walking = new Input(true, false, false, true, false, false, false);
        assertFalse(HeroInput.heroMovement(null, true));
        assertEquals(walking, HeroInput.clampInput(DIAGONAL, 0, false, true));
        assertSame(walking, HeroInput.clampInput(walking, 0, false, true));
        assertSame(DIAGONAL, HeroInput.clampInput(DIAGONAL, 0, false, false));
    }

    @Test public void ordinaryControlAndAuthoredMotionStillOverrideHeroInput() {
        var stopped = new Input(false, false, false, false, false, false, false);
        assertEquals(stopped, HeroInput.clampInput(DIAGONAL, 0, true, true));
        assertEquals(stopped, HeroInput.clampInput(DIAGONAL, Wire.CONTROL_MOVE, false, true));
        assertEquals(new Input(true, false, false, true, false, true, true),
                HeroInput.clampInput(DIAGONAL, Wire.CONTROL_JUMP, false, false));
    }

    @Test public void onlyUnauthorisedTakeoffIsClamped() {
        assertTrue(ServerControl.startsNativeJump(true, false, .14, 0));
        assertTrue(ServerControl.startsNativeJump(true, false, .42, -.08));
        assertFalse(ServerControl.startsNativeJump(true, true, 1, 0));      // step
        assertFalse(ServerControl.startsNativeJump(true, false, -.1, 0));  // ledge
        assertFalse(ServerControl.startsNativeJump(true, false, .3, .3));  // launch
        assertFalse(ServerControl.startsNativeJump(false, false, .1, 0));  // in flight
    }
}
