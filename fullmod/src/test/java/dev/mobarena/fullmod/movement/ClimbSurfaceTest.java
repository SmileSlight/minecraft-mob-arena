package dev.mobarena.fullmod.movement;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public final class ClimbSurfaceTest {
    private static BlockHitResult hit(Direction normal, Vec3 point) {
        return new BlockHitResult(point, normal, BlockPos.containing(point), false);
    }

    @Test public void allFourDirectionsUseCollisionFacesAndThePlayerPhysicalWidth() {
        assertEquals(.56, ClimbSurface.reach(.6), .00001);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            var face = side.getOpposite();
            var foot = side.getUnitVec3().scale(.48);
            assertTrue(ClimbSurface.supports(hit(face, foot.add(0,.26,0)), hit(face, foot.add(0,.61,0)), side));
        }
    }

    @Test public void floorsHalfStepsInsideHitsAndSetbacksCannotActAsWalls() {
        var low = hit(Direction.WEST, new Vec3(.42,.26,0));
        var upper = new Vec3(.42,.61,0);
        var air = BlockHitResult.miss(upper, Direction.WEST, BlockPos.ZERO);
        assertFalse(ClimbSurface.supports(low, air, Direction.EAST));
        assertFalse(ClimbSurface.supports(low, hit(Direction.UP, upper), Direction.EAST));
        assertFalse(ClimbSurface.supports(low, hit(Direction.WEST, upper.add(.1,0,0)), Direction.EAST));
        assertFalse(ClimbSurface.supports(low, hit(Direction.WEST, upper), Direction.WEST));
        assertFalse(ClimbSurface.supports(low, new BlockHitResult(upper, Direction.WEST, BlockPos.ZERO, true), Direction.EAST));
    }
}
