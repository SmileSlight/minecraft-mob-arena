package dev.mobarena.fullmod.match;

import java.util.List;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Deterministic horizontal cylinder body-blocking solver for all combat units
 * (allied/enemy heroes, bots, lane minions, training dummies, summons, and jungle monsters).
 *
 * <p>Mirrors {@link TowerCollision} on both client prediction and server authority:
 * <ul>
 *   <li>Blocks horizontal entry into any overlapping vertical cylinder {@code r = body + blocker.radius}.</li>
 *   <li>Projects remaining displacement tangentially so units slide smoothly around blockers instead of snagging dead on slight angles, while stopping completely on head-on contact or multi-unit wedges.</li>
 *   <li>Never freezes already-overlapping units (e.g. after a dash/blink/ghosting ends): outward motion is unrestricted, and inward motion only strips the inward radial component.</li>
 * </ul>
 */
public final class UnitCollision {
    private static final double EPS = 1.0e-8;
    private static final double VERT_EPS = 1.0e-3;

    public record Blocker(double x, double z, double minY, double maxY, double radius) {}

    private UnitCollision() {}

    public static boolean overlapsVertically(double minY, double maxY, Blocker b) {
        return minY < b.maxY - VERT_EPS && b.minY < maxY - VERT_EPS;
    }

    public static boolean clear(List<Blocker> blockers, Vec3 at, double body, double minY, double maxY) {
        for (int i = 0; i < blockers.size(); i++) {
            Blocker b = blockers.get(i);
            if (!overlapsVertically(minY, maxY, b)) continue;
            double r = body + b.radius;
            double x = at.x - b.x, z = at.z - b.z;
            if (x * x + z * z < r * r - EPS) return false;
        }
        return true;
    }

    /** Shorten displacement at first cylinder contact without adding sideways slide. */
    public static Vec3 clip(List<Blocker> blockers, Vec3 from, Vec3 to, double body, double minY, double maxY) {
        return sweep(blockers, from, to, body, minY, maxY, false);
    }

    /** Walk to first contact, then slide along the blocker's tangent while respecting secondary blockers. */
    public static Vec3 walk(List<Blocker> blockers, Vec3 from, Vec3 to, double body, double minY, double maxY) {
        return sweep(blockers, from, to, body, minY, maxY, true);
    }

    public static Vec3 movement(List<Blocker> blockers, Vec3 from, Vec3 delta, double body, double minY, double maxY) {
        if (blockers.isEmpty()) return delta;
        Vec3 wanted = from.add(delta);
        Vec3 end = walk(blockers, from, wanted, body, minY, maxY);
        return end == wanted ? delta : new Vec3(end.x - from.x, delta.y, end.z - from.z);
    }

    /** Apply unit collision after native terrain collision without ever sliding into solid blocks. */
    public static Vec3 nativeStep(List<Blocker> blockers, LivingEntity actor, double body,
                                  double minY, double maxY, Vec3 delta) {
        if (blockers.isEmpty() || (delta.x == 0 && delta.z == 0)) return delta;
        Vec3 from = actor.position();
        Vec3 adjusted = movement(blockers, from, delta, body, minY, maxY);
        if (adjusted == delta || adjusted.horizontalDistanceSqr() < EPS) return adjusted;
        var box = actor.getBoundingBox().move(adjusted).deflate(1.0e-6);
        if (!actor.level().getBlockCollisions(actor, box).iterator().hasNext()) return adjusted;
        Vec3 end = clip(blockers, from, from.add(delta), body, minY, maxY);
        return new Vec3(end.x - from.x, delta.y, end.z - from.z);
    }

    private static Vec3 sweep(List<Blocker> blockers, Vec3 from, Vec3 to, double body,
                              double minY, double maxY, boolean slide) {
        if (blockers.isEmpty()) return to;
        double dx = to.x - from.x, dz = to.z - from.z;
        double length = Math.sqrt(dx * dx + dz * dz);
        if (length < EPS) return to;

        // Pass 1: if already overlapping one or more blockers, strip any inward radial component
        // toward overlapping centers while allowing outward separation freely.
        for (int i = 0; i < blockers.size(); i++) {
            Blocker b = blockers.get(i);
            if (!overlapsVertically(minY, maxY, b)) continue;
            double r = body + b.radius;
            double cx = b.x - from.x, cz = b.z - from.z;
            double distSq = cx * cx + cz * cz;
            if (distSq >= r * r - EPS) continue;
            double inward = cx * dx + cz * dz;
            if (inward <= 0) continue; // moving outward or tangent-outward: never trap!
            if (!slide || distSq < EPS) {
                return new Vec3(from.x, to.y, from.z);
            }
            double invDist = 1.0 / Math.sqrt(distSq);
            double nx = cx * invDist, nz = cz * invDist;
            double proj = dx * nx + dz * nz;
            dx -= nx * proj;
            dz -= nz * proj;
            length = Math.sqrt(dx * dx + dz * dz);
            if (length < EPS) return new Vec3(from.x, to.y, from.z);
        }

        double vx = dx / length, vz = dz / length;
        double limit = length;
        Blocker hit = null;
        for (int i = 0; i < blockers.size(); i++) {
            Blocker b = blockers.get(i);
            if (!overlapsVertically(minY, maxY, b)) continue;
            double r = body + b.radius;
            double cx = b.x - from.x, cz = b.z - from.z;
            if (cx * cx + cz * cz < r * r - EPS) continue; // handled in Pass 1
            if (Math.abs(cx) > Math.abs(dx) + r || Math.abs(cz) > Math.abs(dz) + r) continue;
            double d = TowerCollision.entry(cx, cz, vx, vz, r);
            if (d + EPS < limit) {
                limit = d;
                hit = b;
            }
        }
        if (hit == null) {
            return (dx == to.x - from.x && dz == to.z - from.z)
                    ? to
                    : new Vec3(from.x + dx, to.y, from.z + dz);
        }
        double contactX = from.x + vx * limit, contactZ = from.z + vz * limit;
        if (!slide) return new Vec3(contactX, to.y, contactZ);

        double nx = contactX - hit.x, nz = contactZ - hit.z;
        double nLenSq = nx * nx + nz * nz;
        if (nLenSq < EPS) return new Vec3(contactX, to.y, contactZ);
        double normal = (nx * vx + nz * vz) / nLenSq;
        double rem = length - limit;
        Vec3 slid = new Vec3(contactX + (vx - nx * normal) * rem, to.y,
                contactZ + (vz - nz * normal) * rem);
        // Clip the tangential slide against all remaining blockers so a multi-unit wall stops cleanly.
        return clip(blockers, new Vec3(contactX, from.y, contactZ), slid, body, minY, maxY);
    }
}
