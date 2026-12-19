package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.MatchMap;
import net.minecraft.world.phys.Vec3;

/** Derive movement and scouting from the same terrain that is visible to players. */
final class MatchJungle {
    private MatchJungle() {}

    /** Computed once per river camp. Sample both halves of its patrol line. */
    static Vec3 patrolAxis(MatchMap map, Vec3 home) {
        Vec3 axis = Vec3.ZERO;
        double best = Double.POSITIVE_INFINITY;
        for (int i = 0; i < 16; i++) {
            double angle = i * Math.PI / 16;
            Vec3 candidate = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            double score = 0;
            for (int d = -6; d <= 6; d++) {
                Vec3 p = home.add(candidate.scale(d));
                if (map.wall(p) || !map.river(p.x, p.z)) {
                    score = Double.POSITIVE_INFINITY;
                    break;
                }
                score += map.distanceToRiver(p.x, p.z);
            }
            if (score < best) { best = score; axis = candidate; }
        }
        return axis;
    }

    /** Before camp spawn, guard an allied entrance from actual brush, then rotate to red. */
    static Vec3 guard(MatchMap map, int side, boolean river) {
        if (map.singleLane()) return map.tower(side, 1, 0);
        Vec3 home = map.fountain(side), enemy = map.fountain(1 - side);
        Vec3 buff = map.camps().stream()
                .filter(c -> c.side() == side && c.kind().equals(river ? "blue" : "red"))
                .findFirst().orElseThrow().pos();
        Vec3 goal = river ? buff.lerp(map.at(0, 0), .65) : buff;
        Vec3 best = buff;
        double nearest = Double.POSITIVE_INFINITY;
        for (var brush : map.brushes()) {
            Vec3 p = brush.center();
            if (map.wall(p) || !map.brush(p) || p.distanceToSqr(home) >= p.distanceToSqr(enemy)) continue;
            double score = p.distanceToSqr(goal);
            if (river) {
                double gap = map.distanceToRiver(p.x, p.z);
                score += gap * gap;
            }
            if (score < nearest) { best = p; nearest = score; }
        }
        return best;
    }

    /** Use the river mouth nearest to this pit, not the old diagonal through the map centre. */
    static Vec3 mouth(MatchMap map, Vec3 pit) {
        Vec3 entrance = pit;
        double best = Double.POSITIVE_INFINITY;
        for (var site : map.camps()) {
            if (!site.kind().equals("scuttle")) continue;
            double d = pit.distanceToSqr(site.pos());
            if (d < best) { best = d; entrance = site.pos(); }
        }
        return pit.add(entrance.subtract(pit).normalize().scale(6));
    }

    /** Ward from mid toward the patrol on the team's red-buff side. */
    static Vec3 riverWard(MatchMap map, int side, Vec3 from) {
        if (from.distanceToSqr(map.at(0, 0)) > 100) return null;
        for (var site : map.camps()) {
            if (!site.kind().equals("scuttle") || (site.pos().z > map.centerZ()) != (side == 0)) continue;
            Vec3 direction = site.pos().subtract(from).multiply(1, 0, 1).normalize();
            for (int d = 8; d >= 5; d--) {
                Vec3 p = from.add(direction.scale(d));
                if (!map.wall(p) && map.river(p.x, p.z)) return p;
            }
        }
        return null;
    }
}
