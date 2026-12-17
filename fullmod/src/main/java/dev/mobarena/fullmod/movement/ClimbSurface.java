package dev.mobarena.fullmod.movement;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Actual collision faces shared by spider movement and the client's wall attachment pose. */
public final class ClimbSurface {
    private ClimbSurface() {}

    public static double reach(double width) {
        return Math.clamp(width * .5 + .26, .35, 1);
    }

    public static boolean touching(LivingEntity entity) {
        double reach = reach(entity.getBbWidth());
        for (Direction side : Direction.Plane.HORIZONTAL)
            if (probe(entity, entity.position(), side, reach) != null) return true;
        return false;
    }

    public static BlockHitResult probe(LivingEntity entity, Vec3 origin, Direction side, double reach) {
        double top = entity.getBoundingBox().getYsize() * .6;
        Vec3 offset = side.getUnitVec3().scale(reach);
        BlockHitResult low = clip(entity, origin.add(0, Math.min(.26, top), 0), offset);
        if (!face(low, side)) return null;
        BlockHitResult high = clip(entity, origin.add(0, Math.min(.61, top), 0), offset);
        return supports(low, high, side) ? high : null;
    }

    private static BlockHitResult clip(LivingEntity entity, Vec3 start, Vec3 offset) {
        return entity.level().clip(new ClipContext(start, start.add(offset),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
    }

    private static boolean face(BlockHitResult hit, Direction side) {
        return hit.getType() == HitResult.Type.BLOCK && !hit.isInside()
                && side.getAxis().isHorizontal() && hit.getDirection() == side.getOpposite();
    }

    // A floor edge or a stair with a setback at torso height is not a continuous wall.
    static boolean supports(BlockHitResult low, BlockHitResult high, Direction side) {
        return face(low, side) && face(high, side)
                && Math.abs(low.getLocation().subtract(high.getLocation()).dot(side.getUnitVec3())) <= .04;
    }
}
