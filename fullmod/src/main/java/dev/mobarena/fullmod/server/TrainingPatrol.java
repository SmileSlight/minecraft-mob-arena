package dev.mobarena.fullmod.server;

import java.util.List;
import net.minecraft.world.phys.Vec3;

/** Straight practice lanes around the arrival compass, with speeds in blocks per second. */
record TrainingPatrol(String label, Vec3 center, Vec3 halfSpan, double speed) {
    static List<TrainingPatrol> lanes(Vec3 spawn) {
        return List.of(
                new TrainingPatrol("缓行靶", spawn.add(-11, 0, 0), new Vec3(0, 0, 5), 2.5),
                new TrainingPatrol("匀速靶", spawn.add(11, 0, 0), new Vec3(0, 0, -6), 4),
                new TrainingPatrol("疾行靶", spawn.add(0, 0, 12), new Vec3(7, 0, 0), 5.5));
    }

    Vec3 destination(boolean outbound) {
        return outbound ? center.add(halfSpan) : center.subtract(halfSpan);
    }

    /** Recover perpendicular to the lane after a pull or knockback. Never catch up on missed steps. */
    Vec3 step(Vec3 from, boolean outbound, double multiplier, double ticksPerSecond) {
        double along = Math.clamp(from.subtract(center).dot(halfSpan) / halfSpan.lengthSqr(), -1, 1);
        Vec3 correction = center.add(halfSpan.scale(along)).subtract(from).multiply(1, 0, 1);
        Vec3 delta = correction.horizontalDistanceSqr() > .0001 ? correction
                : destination(outbound).subtract(from).multiply(1, 0, 1);
        double distance = delta.horizontalDistance();
        double budget = speed * Math.max(0, multiplier) / ticksPerSecond;
        return distance <= budget ? delta : delta.scale(budget / distance);
    }
}
