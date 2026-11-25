package dev.mobarena.fullmod.visual;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Projects only the local top-down aiming guide. Real trajectories remain in world space. */
final class GroundSkillGuide {
    record Stroke(Vec3 from, Vec3 to) {}
    private final ClientLevel level;
    private final Player player;
    private final Map<Vec3, Vec3> floor = new HashMap<>();
    private final List<Stroke> strokes = new ArrayList<>();
    Vec3 sightOrigin;

    GroundSkillGuide(ClientLevel level, Player player) {
        this.level = level;
        this.player = player;
    }

    List<Stroke> strokes() { return strokes; }

    void line(Vec3 from, Vec3 to, boolean arrow) {
        Vec3 dir = to.subtract(from).multiply(1, 0, 1);
        double distance = dir.length();
        if (distance < .02) return;
        int count = Math.clamp((int)Math.ceil(distance / .85), 1, 48);
        Vec3 previous = ground(from);
        for (int i = 1; i <= count; i++) {
            Vec3 current = ground(i == count ? to : from.lerp(to, (double)i / count));
            if (previous != null && current != null && Math.abs(current.y - previous.y) < .75) {
                strokes.add(new Stroke(previous, current));
            }
            previous = current;
        }
        if (arrow && distance > .45) {
            Vec3 forward = dir.normalize().scale(Math.min(.6, distance * .25));
            Vec3 side = new Vec3(-forward.z, 0, forward.x).scale(.5);
            Vec3 neck = to.subtract(forward);
            line(neck.add(side), to, false);
            line(neck.subtract(side), to, false);
        }
    }

    private Vec3 ground(Vec3 point) {
        if (floor.containsKey(point)) return floor.get(point);
        if (floor.size() >= 144 || !level.hasChunkAt(BlockPos.containing(point))) return null;
        var surface = level.clip(new ClipContext(point.add(0, 1.25, 0), point.add(0, -8, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 result = null;
        if (surface.getType() != HitResult.Type.MISS && surface.getDirection() == Direction.UP) {
            var p = surface.getLocation().add(0, .045, 0);
            if (sightOrigin == null || level.clip(new ClipContext(sightOrigin, p.add(0, .35, 0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS) result = p;
        }
        floor.put(point, result);
        return result;
    }
}
