package dev.mobarena.fullmod.movement;

import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** The client guide and server movement must try the same supported points, nearest the
 * requested point first. The caller checks the full player body along the parabolic arc. */
public final class LandingPath {
    private LandingPath() {}

    public static Vec3 resolve(Player player, Vec3 pick, Predicate<Vec3> canReach) {
        if (pick == null || !player.isAlive() || player.isSpectator() || player.isPassenger()) return null;
        return find(player.position(), pick, guess -> {
            if (!player.level().hasChunkAt(BlockPos.containing(guess))) return null;
            var floor = player.level().clip(new ClipContext(guess.add(0, 1.1, 0), guess.add(0, -1.1, 0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (floor.getType() == HitResult.Type.MISS || floor.getDirection() != Direction.UP) return null;
            var point = new Vec3(guess.x, floor.getLocation().y, guess.z);
            return canReach.test(point) ? point : null;
        });
    }

    static Vec3 find(Vec3 feet, Vec3 pick, Function<Vec3, Vec3> supported) {
        Vec3 offset = pick.subtract(feet).multiply(1, 0, 1);
        double distance = offset.length();
        if (!Double.isFinite(distance) || distance > 32) return null;
        // A precise click at the caster's feet is allowed, but an obstructed long jump
        // cannot silently turn into an in-place cast that spends a charge.
        if (distance < .5) return supported.apply(feet.add(offset));
        Vec3 heading = offset.scale(1 / distance);
        for (double d = distance; d >= .5; d -= .5) {
            Vec3 point = supported.apply(feet.add(heading.scale(d)));
            if (point != null) return point;
        }
        return null;
    }
}
