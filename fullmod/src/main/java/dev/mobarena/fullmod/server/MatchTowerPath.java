package dev.mobarena.fullmod.server;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.world.phys.Vec3;

/** One room's circular tower plinths. Combat range still uses the smaller entity anchors. */
final class MatchTowerPath {
    // MatchTowerArt builds both teams' outer skirt at radius 1.37, with no world scale.
    static final double PLINTH = 1.37;
    private static final double MARGIN = .08;
    private static final double EPS = 1e-8;
    private record Tower(Vec3 center, BooleanSupplier alive) {}
    private final List<Tower> towers = new ArrayList<>(22);

    void add(Vec3 center, BooleanSupplier alive) {
        remove(center);
        towers.add(new Tower(center, alive));
    }

    void remove(Vec3 center) {
        towers.removeIf(t -> t.center.equals(center));
    }

    /** First entry on a horizontal ray of unit length. An overlapping body may still walk out. */
    private static double entry(double x, double z, double dx, double dz, double r) {
        double along = x * dx + z * dz;
        if (along <= 0) return Double.POSITIVE_INFINITY;
        double cross = x * dz - z * dx;
        double chord = r * r - cross * cross;
        if (chord <= EPS) return Double.POSITIVE_INFINITY;
        return Math.max(0, along - Math.sqrt(chord));
    }

    /** For forced motion, only shorten XZ. A vertical arc remains the caller's responsibility. */
    Vec3 clip(Vec3 from, Vec3 to, double body) {
        double dx = to.x - from.x, dz = to.z - from.z;
        double distance = Math.sqrt(dx * dx + dz * dz);
        if (distance < EPS) return to;
        double limit = distance;
        for (int i = 0; i < towers.size(); i++) {
            Tower tower = towers.get(i);
            double x = tower.center.x - from.x, z = tower.center.z - from.z;
            double d = entry(x, z, dx / distance, dz / distance, PLINTH + body + MARGIN);
            if (d < limit && tower.alive.getAsBoolean()) limit = d;
        }
        if (limit == distance) return to;
        return new Vec3(from.x + dx * limit / distance, to.y, from.z + dz * limit / distance);
    }

    /** A tangent is continuous across the approach, skirt and departure. Never seek the tower's
     * centre just because it is also a lane waypoint. An attack order ends at melee/ranged reach. */
    Vec3 step(Vec3 from, Vec3 goal, double stop, double maxStep, double body, double file, Vec3 lane) {
        double dx = goal.x - from.x, dz = goal.z - from.z;
        double distance = Math.sqrt(dx * dx + dz * dz);
        if (distance <= stop + EPS) return Vec3.ZERO;
        double step = Math.min(maxStep, distance - stop);
        dx /= distance;
        dz /= distance;
        // Leave a little space between the middle and outer files as they round the same plinth.
        double r = PLINTH + body + MARGIN + (lane == null ? 0 : Math.abs(file) * .48);
        double limit = Math.min(5, distance - stop);
        Tower obstruction = null;
        for (int i = 0; i < towers.size(); i++) {
            Tower tower = towers.get(i);
            double x = tower.center.x - from.x, z = tower.center.z - from.z;
            if (Math.abs(x) > limit + r || Math.abs(z) > limit + r) continue;
            double d = entry(x, z, dx, dz, r);
            if (d < limit && tower.alive.getAsBoolean()) {
                limit = d;
                obstruction = tower;
            }
        }
        if (obstruction == null) return new Vec3(dx * step, 0, dz * step);
        double x = obstruction.center.x - from.x, z = obstruction.center.z - from.z;
        double length = Math.sqrt(x * x + z * z);
        if (length < EPS) return new Vec3(dx * step, 0, dz * step);
        // Rejoin on the side where the chase ended. Cutting across to the original file
        // before passing the tower can otherwise alternate the two tangents every tick.
        double cross = lane == null ? x * dz - z * dx : x * lane.z - z * lane.x;
        double side = Math.abs(cross) < EPS ? (file < 0 ? -1 : 1) : Math.copySign(1, cross);
        double sin = side * Math.min(1, r / length);
        double cos = Math.sqrt(Math.max(0, 1 - sin * sin));
        return new Vec3((x * cos - z * sin) * step / length, 0, (z * cos + x * sin) * step / length);
    }
}
