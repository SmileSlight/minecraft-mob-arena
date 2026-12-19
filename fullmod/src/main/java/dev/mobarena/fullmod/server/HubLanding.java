package dev.mobarena.fullmod.server;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Check the actual deck after the construction tickets have expired. Never edit the world to fit a visitor. */
final class HubLanding {
    private static final double LIFT = 1.0 / 16;
    private static final List<Vec3> DECK = offsets(0), NEARBY = offsets(2);

    private HubLanding() {}

    private static List<Vec3> offsets(int rise) {
        var result = new ArrayList<Vec3>();
        for (int y = -rise; y <= rise; y++)
            for (int z = -4; z <= 4; z++)
                for (int x = -4; x <= 4; x++) result.add(new Vec3(x, y, z));
        result.sort(Comparator.comparingDouble(Vec3::lengthSqr).thenComparingDouble(d -> Math.abs(d.y)));
        return List.copyOf(result);
    }

    static Vec3 resolve(ServerLevel level, ServerPlayer player, Vec3 spawn, Vec3 previous) {
        var standing = player.getDimensions(Pose.STANDING);
        Vec3 target = find(spawn, previous, feet -> {
            AABB body = standing.makeBoundingBox(feet).expandTowards(0, LIFT, 0);
            return level.getWorldBorder().isWithinBounds(body) && clear(level, feet, body)
                    && level.noBlockCollision(player, body);
        });
        if (target == null) return null;
        // Reading support above loads the full chunk. Keep it loaded across the vanilla teleport/ACK.
        level.getChunkSource().addTicketWithRadius(TicketType.PORTAL, new ChunkPos(BlockPos.containing(target)), 3);
        return target.add(0, LIFT, 0);
    }

    static boolean clear(BlockGetter blocks, Vec3 feet, AABB body) {
        BlockPos below = BlockPos.containing(feet).below();
        var support = blocks.getBlockState(below);
        if (!support.isCollisionShapeFullBlock(blocks, below) || !support.getFluidState().isEmpty()
                || EntityType.PLAYER.isBlockDangerous(support)) return false;
        for (var pos : BlockPos.betweenClosed(body)) if (!blocks.getBlockState(pos).isAir()) return false;
        return true;
    }

    /** Return to a valid former lobby spot, then try the nearest tile. Both central decks are flat. */
    static Vec3 find(Vec3 spawn, Vec3 previous, Predicate<Vec3> clear) {
        if (previous != null && HubTerrain.inside(previous)) {
            double y = Math.max(spawn.y, Math.floor(previous.y));
            var former = new Vec3(previous.x, y, previous.z);
            if (available(former, clear)) return former;
            var tile = Vec3.atBottomCenterOf(BlockPos.containing(former));
            boolean central = Math.abs(tile.x - spawn.x) <= 4 && Math.abs(tile.z - spawn.z) <= 4;
            for (var offset : central ? DECK : NEARBY) {
                Vec3 at = tile.add(offset);
                if (at.y >= spawn.y && HubTerrain.inside(at) && available(at, clear)) return at;
            }
        }
        for (var offset : DECK) {
            Vec3 at = spawn.add(offset);
            if (available(at, clear)) return at;
        }
        return null;
    }

    private static boolean available(Vec3 feet, Predicate<Vec3> clear) {
        if (HubGates.atGate(feet)) return false;
        for (var pad : HubLaunchPads.PADS) if (pad.covers(feet, .3)) return false;
        return clear.test(feet);
    }

    static boolean stuck(ServerPlayer p, Vec3 spawn) {
        return stuck(p.level(), p, p.getBoundingBox(), spawn.y, p.getAbilities().flying);
    }

    static boolean stuck(CollisionGetter level, Entity player, AABB body, double floor, boolean flying) {
        // Preserve flying and the shallow fountain pools. Shrink the current pose to ignore edge contact.
        return body.minY < floor - 9 || !flying && body.minY < floor - 1.05
                || !level.noBlockCollision(player, body.deflate(.01));
    }
}
