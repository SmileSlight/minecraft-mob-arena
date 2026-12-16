package dev.mobarena.fullmod.match;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;

/** The painted river is water for skills, without changing vanilla swimming or fire rules. */
public final class BasinWater {
    public static final double HALF_WIDTH = 6;
    public static final double FORD_HALF_WIDTH = 4.15;
    private BasinWater() {}

    /** Pass a map only for an active match in the actor's current world. */
    public static boolean onRiver(LivingEntity actor, MatchMap map) {
        if (map == null) return false;
        var floor = BlockPos.containing(actor.getX(), actor.getY() - .05, actor.getZ());
        if (floor.getY() != map.groundY() - 1) return false;
        var surface = actor.level().getBlockState(floor);
        return riverTile(map, floor.getX(), actor.getY(), floor.getZ(),
                surface.is(Blocks.CYAN_STAINED_GLASS) || surface.is(Blocks.LIGHT_BLUE_STAINED_GLASS));
    }

    static boolean riverTile(MatchMap map, int x, double y, int z, boolean blueGlass) {
        if (!blueGlass || map == null || Math.abs(y - map.groundY()) > .05
                || Math.max(Math.abs(x - map.centerX()), Math.abs(z - map.centerZ())) >= MatchMap.HALF - 1
                || map.distanceToRiver(x, z) >= HALF_WIDTH || map.wall(x, z)) return false;
        double lane = map.distanceToLane(x, z);
        var center = map.at(x - map.centerX(), z - map.centerZ());
        if (lane <= FORD_HALF_WIDTH || map.brush(center)) return false;
        // Lane shoulders are painted before camps. Blue buff and gromp also use glass.
        if (lane <= 5.25) return true;
        for (var camp : map.camps()) {
            if (camp.kind().equals("scuttle")) continue;
            double radius = camp.kind().equals("dragon") || camp.kind().equals("baron") ? 9.5 : 5.5;
            if (camp.pos().distanceToSqr(center) <= radius * radius) return false;
        }
        return true;
    }
}
