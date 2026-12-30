package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.BasicVisualRange;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class BasicVisualRangeTest {
    private static Wire.Cue cue(int skill, int phase, int flags) {
        return new Wire.Cue(1, 2, 3, skill, phase, 4, 5, 0, 0, 0, 0, 0, 1, 6, flags);
    }

    @Test public void onlyBasicReleasesCarryReachAndAllOtherFlagsArePreserved() {
        int low = (1 << 14) - 1;
        int encoded = BasicVisualRange.encode(low, 67.873);
        assertEquals(low, encoded & low);
        for (int phase : new int[]{Wire.CUE_PROJECTILE, Wire.CUE_CAST})
            assertEquals(67.873, BasicVisualRange.blocks(cue(-1, phase, encoded)), 1e-6);
        assertEquals(0, BasicVisualRange.blocks(cue(0, Wire.CUE_CAST, encoded)), 0);
        assertEquals(0, BasicVisualRange.blocks(cue(-1, Wire.CUE_IMPACT, encoded)), 0);
        assertEquals(0, BasicVisualRange.blocks(cue(-1, Wire.CUE_PROJECTILE, Wire.CUE_EMPOWERED)), 0);
    }

    @Test public void speedChangesAndTurnsCannotOverrunServerTravelOrRewind() {
        var shot = new SkeletonVisuals.LockTrail(Vec3.ZERO, new Vec3(1, 0, 0));
        shot.reach = 4.6;
        shot.advance(1, 2, null);
        shot.rate = .35;
        shot.advance(2, 2, new Vec3(2, 0, 10));
        assertEquals(2.7, shot.distanceFlown, 1e-6);
        shot.rate = 1.4;
        shot.advance(3, 2, null);
        assertEquals(4.6, shot.distanceFlown, 1e-6);
        assertEquals(2.6, shot.advance(2.9, 2, null).z, 1e-6);
        assertEquals(2.6, shot.advance(6, 2, null).z, 1e-6);
    }
}
