package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.MatchMap;
import net.minecraft.world.phys.Vec3;

/** Derive movement and scouting from the same terrain that is visible to players. */
final class MatchJungle {
    private MatchJungle() {}

    /** Amounts are per monster. Wolf, raptor and krug totals include their two, four and one escorts. */
    enum Loot {
        BLUE(105, 165), RED(105, 165), GROMP(85, 200), SCUTTLE(50, 165),
        WOLVES(45, 85), SMALL_WOLF(15, 25),
        RAPTORS(45, 55), SMALL_RAPTOR(10, 20),
        KRUGS(100, 115), SMALL_KRUG(35, 35),
        // Epic gold is last-hit gold. Baron also grants a global award to every teammate.
        HERALD(100, 240), DRAGON(25, 150), BARON(25, 650);

        final int gold, xp;
        Loot(int gold, int xp) {
            this.gold = gold;
            this.xp = xp;
        }
    }

    static int campLevel(double averageLevel, boolean firstRegularPack) {
        return firstRegularPack ? 1 : Math.clamp(Math.round(averageLevel), 1, 18);
    }

    static double monsterXp(int base, int level, boolean jungler) {
        // The opening six camps contain 950 base XP. The jungle item lifts that to level four (1140).
        return base * (100 + 4 * (Math.clamp(level, 1, 18) - 1)) * (jungler ? 120 : 100) / 10_000d;
    }

    static double catchup(double friendlyLevel, double enemyLevel) {
        if (friendlyLevel <= 0 || enemyLevel <= 0) return 1;
        return 1 + Math.clamp((enemyLevel - friendlyLevel) * .10, 0, .50);
    }

    static double dragonPool(int level, int seconds, double catchup) {
        int growth = Math.max(level - 1, seconds / 120);
        return (Loot.DRAGON.xp + 20 * Math.clamp(growth, 0, 17)) * catchup;
    }

    static int nextDrakes(int current, int opposing) {
        // Only the first team to claim four elemental drakes can hold the soul.
        return Math.min(opposing >= 4 ? 3 : 4, current + 1);
    }

    static boolean epicContributor(boolean herald, double squaredDistance, boolean active,
                                   boolean killer, int now, Integer hitAt) {
        if (herald) return active && squaredDistance <= 20 * 20;
        return killer || active && squaredDistance <= 15 * 15 || hitAt != null && now - hitAt <= 10 * 20;
    }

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
