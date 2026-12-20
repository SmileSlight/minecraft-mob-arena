package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.SummonerBook;
import java.util.Comparator;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Resolve server entities on the match plane. A distant pointer never snaps to an unrelated
 * enemy that happens to stand between the hero and the requested point. */
final class SummonerTargets {
    private SummonerTargets() {}

    static boolean live(LivingEntity target) {
        return target != null && !target.isRemoved() && target.isAlive() && !target.isSpectator()
                && (!(target instanceof ServerPlayer player) || !MatchParticipant.waiting(player));
    }

    private static double pointerScore(LivingEntity target, Vec3 point) {
        double radius = Math.max(.65, ArenaGeometry.radius(target, true));
        if (MatchUnits.tower(target)) radius = Math.max(radius, 1.65);
        double d = target.position().subtract(point).horizontalDistanceSqr();
        return d <= radius * radius ? d : Double.POSITIVE_INFINITY;
    }

    static LivingEntity hostile(Gear g, String id, Vec3 direction, Vec3 point) {
        ServerPlayer player = g.p;
        double range = SummonerBook.range(id);
        Vec3 from = player.position();
        if (point == null && (direction == null || direction.horizontalDistanceSqr() < 1e-6)) return null;
        Vec3 to = point == null ? from.add(direction.scale(range)) : point;
        LivingEntity selected = null;
        double best = Double.POSITIVE_INFINITY;
        boolean smite = "smite".equals(id);
        int side = g.room.side(player);
        var units = g.room.units();
        for (var target : player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(range + 1, 12, range + 1))) {
            if (target == player || !live(target)) continue;
            if (target instanceof ServerPlayer enemy) {
                if (g.room.side(enemy) != 1 - side || smite && !g.quest().petDone()) continue;
            } else if (!smite || !(units.largeMonster(target)
                    || units.laneMinion(target) && units.side(target) == 1 - side)) continue;
            if (!ArenaGeometry.centerInRange(player, target, range, false) || !ArenaCombat.target(player, target)
                    || !CombatVision.entity(player, target)) continue;
            double score = point == null ? ArenaGeometry.contactFraction(player, target, from, to, .2, true)
                    : pointerScore(target, point);
            if (score < best) {
                selected = target;
                best = score;
            }
        }
        return selected;
    }

    static ServerPlayer patient(Gear g, Vec3 point) {
        ServerPlayer hovered = null, lowest = null;
        double closest = Double.POSITIVE_INFINITY;
        for (ServerPlayer ally : g.allies(SummonerBook.range("heal"))) {
            if (ally == g.p) continue;
            if (lowest == null || ally.getHealth() < lowest.getHealth()) lowest = ally;
            if (point == null) continue;
            double distance = pointerScore(ally, point);
            if (distance < closest) {
                hovered = ally;
                closest = distance;
            }
        }
        return hovered != null ? hovered : lowest;
    }

    static boolean validAnchor(Gear g, LivingEntity target) {
        if (!live(target) || target.level() != g.room.level() || !g.room.map().inside(target.position())) return false;
        int side = g.room.side(g.p);
        if (side < 0) return false;
        if (MatchVision.isWard(target)) return MatchVision.wardSide(target) == side;
        return g.room.units().side(target) == side && (MatchUnits.tower(target) || g.room.units().laneMinion(target));
    }

    static LivingEntity anchor(Gear g, Vec3 requested) {
        Vec3 at = BattleLoadout.mapGround(g.room.map(), requested);
        if (at == null) return null;
        return g.p.level().getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(2, 10, 2),
                target -> validAnchor(g, target) && Double.isFinite(pointerScore(target, at)))
                .stream().min(Comparator.comparingDouble(target -> pointerScore(target, at))).orElse(null);
    }

    /** Never trust a click as a teleport endpoint. Resolve a supported walkable cell beside the
     * live anchor after channeling. Prefer the fountain-facing side, including at a tower. */
    static Vec3 landing(Gear g, LivingEntity anchor) {
        if (!validAnchor(g, anchor)) return null;
        var map = g.room.map();
        Vec3 at = new Vec3(anchor.getX(), map.groundY() + .001, anchor.getZ());
        Vec3 back = map.fountain(g.room.side(g.p)).subtract(at).multiply(1, 0, 1).normalize();
        if (back.lengthSqr() == 0) back = new Vec3(0, 0, 1);
        for (double distance = MatchUnits.tower(anchor) ? 2.25 : .9; distance <= 4; distance += .5) {
            for (int i = 0; i < 16; i++) {
                int step = i % 2 == 0 ? i / 2 : -(i + 1) / 2;
                Vec3 point = at.add(back.yRot((float) (step * Math.PI / 8)).scale(distance));
                if (map.inside(point) && !map.wall(point) && ServerMotion.canPlace(g.p, point)
                        && !g.p.level().noCollision(g.p, g.p.getBoundingBox().move(point.subtract(g.p.position()))
                                .move(0, -.12, 0))) return point;
            }
        }
        return null;
    }
}
