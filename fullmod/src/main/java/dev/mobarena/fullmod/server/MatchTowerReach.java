package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.data.CombatRadii;
import dev.mobarena.fullmod.match.MatchMap;
import net.minecraft.world.phys.Vec3;

/** Distance from the centre of one turret to the near edge of an enemy unit. */
record MatchTowerReach(double radius) {
    // Open plazas have no opposite wall. Never measure through them into the jungle.
    static final MatchTowerReach PLAZA = new MatchTowerReach(10.5);
    private static final double SIEGE_MARGIN = .5;

    /** Bake once at spawn. The reflected sockets share a radius despite one-block differences in the mesh. */
    static MatchTowerReach at(MatchMap map, int side, int lane, int tier) {
        double local = span(map, side, lane, tier);
        double mirror = span(map, 1 - side, lane < 0 ? -1 : 2 - lane, tier);
        return new MatchTowerReach(Math.max(PLAZA.radius, Math.ceil(Math.max(local, mirror) * 4) / 4));
    }

    private static double span(MatchMap map, int side, int lane, int tier) {
        if (lane < 0) {
            // The paired guards each close their half of the approach to the nexus.
            Vec3 guard = map.baseTower(side, tier);
            Vec3 forward = map.nexus(1 - side).subtract(map.nexus(side)).normalize();
            Vec3 across = new Vec3(-forward.z, 0, forward.x);
            if (guard.subtract(map.nexus(side)).dot(across) < 0) across = across.scale(-1);
            return shoulder(map, guard, across);
        }
        Vec3 tower = map.tower(side, lane, tier);
        var route = map.lane(side, lane);
        int i = route.indexOf(tower);
        if (i <= 0 || i + 1 == route.size()) return PLAZA.radius;
        // Average the incoming and outgoing tangents so long segments do not skew a bend.
        Vec3 forward = tower.subtract(route.get(i - 1)).normalize()
                .add(route.get(i + 1).subtract(tower).normalize()).normalize();
        Vec3 across = new Vec3(-forward.z, 0, forward.x);
        return Math.max(shoulder(map, tower, across), shoulder(map, tower, across.scale(-1)));
    }

    private static double shoulder(MatchMap map, Vec3 tower, Vec3 across) {
        // The bridge has a wider side passage beside the outer tower. On the rift, a ray
        // beyond 14 blocks has already left the lane for a junction or an open base.
        double limit = map.singleLane() ? 17 : 14;
        for (double d = .0625; d <= limit; d += .0625) {
            if (map.wall(tower.x + across.x * d, tower.z + across.z * d)) return d;
        }
        return PLAZA.radius;
    }

    double against(double targetRadius) { return radius + targetRadius; }
    double acquisition() { return against(CombatRadii.MAX_RADIUS); }
    // Sight is evaluated at block centres. Include the far half-diagonal of the last cell.
    int sight() { return Math.max(17, (int)Math.ceil(acquisition() + Math.sqrt(.5))); }
    double siegeLimit(double attackerRadius) { return against(attackerRadius) - SIEGE_MARGIN; }
    double siegeRange(double basicRange, double towerBody) {
        return Math.min(basicRange, radius - towerBody - SIEGE_MARGIN);
    }
}
