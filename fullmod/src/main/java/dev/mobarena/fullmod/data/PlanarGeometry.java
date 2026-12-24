package dev.mobarena.fullmod.data;

import com.google.gson.JsonObject;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.data.DataJson.*;

/** Shared XZ contact tests for server adjudication and predictive targeting. */
public final class PlanarGeometry {
    private static final double EPSILON = 1.0e-9;

    private PlanarGeometry() {}

    /** Closest XZ approach of a camera ray while it passes through the selectable body height.
     *  The ray has already been shortened at the first visible block. This is cursor picking only. */
    public static double cursorBodyTime(Vec3 from, Vec3 end, double x, double z, double bottom, double top) {
        double dy = end.y - from.y;
        double near = 0, far = 1;
        if (Math.abs(dy) < EPSILON) {
            if (from.y < bottom || from.y > top) return Double.POSITIVE_INFINITY;
        } else {
            double a = (bottom - from.y) / dy, b = (top - from.y) / dy;
            near = Math.max(0, Math.min(a, b));
            far = Math.min(1, Math.max(a, b));
            if (near > far) return Double.POSITIVE_INFINITY;
        }
        double dx = end.x - from.x, dz = end.z - from.z;
        double lengthSquared = dx * dx + dz * dz;
        if (lengthSquared < EPSILON) return near;
        return Math.clamp(((x - from.x) * dx + (z - from.z) * dz) / lengthSquared, near, far);
    }

    /** First contact along a closed line segment with a closed circle. Infinity represents a miss. */
    public static double segmentContact(double x0, double z0, double x1, double z1, double x, double z, double radius) {
        double ox = x - x0, oz = z - z0, radiusSqr = radius * radius;
        if (ox * ox + oz * oz <= radiusSqr) return 0;
        double dx = x1 - x0, dz = z1 - z0, length = Math.hypot(dx, dz);
        if (length == 0) return Double.POSITIVE_INFINITY;
        dx /= length;
        dz /= length;
        double along = ox * dx + oz * dz, across = ox * dz - oz * dx;
        double discriminant = radiusSqr - across * across;
        if (discriminant < -EPSILON) return Double.POSITIVE_INFINITY;
        double first = along - Math.sqrt(Math.max(0, discriminant));
        return first >= -EPSILON && first <= length + EPSILON ? Math.clamp(first / length, 0, 1) : Double.POSITIVE_INFINITY;
    }

    public static boolean inside(JsonObject area, Vec3 center, Vec3 previous, Vec3 direction, Vec3 target, double hitRadius) {
        Vec3 delta = target.subtract(center);
        Vec3 forward = new Vec3(direction.x, 0, direction.z).normalize();
        if (forward.lengthSqr() < EPSILON) forward = new Vec3(0, 0, 1);
        forward = SkillShapeGeometry.footprintHeading(area, forward);
        double distanceSqr = delta.horizontalDistanceSqr(), along = delta.dot(forward), side = delta.x * forward.z - delta.z * forward.x;
        double radius = num(area, "radius", 2.5), length = num(area, "length", 5);
        if (startContact(area, along, side, hitRadius)) return true;
        return switch (str(area, "shape", "sphere")) {
            case "sphere" -> {
                String anchor = str(area, "anchor", "fixed");
                if (anchor.equals("projectile") || anchor.equals("path"))
                    yield Double.isFinite(segmentContact(previous.x, previous.z, center.x, center.z, target.x, target.z, radius + hitRadius));
                yield distanceSqr <= radius * radius + EPSILON;
            }
            case "ring" -> {
                double distance = Math.sqrt(distanceSqr), inner = num(area, "innerRadius", radius * .5), core = num(area, "centerRadius", 0);
                String anchor = str(area, "anchor", "fixed");
                // Planted ground rings test the target center like ground circles.
                // Existing fixed sword/spear rings are melee sweeps and retain contact.
                double extent = anchor.equals("ground") ? 0 : hitRadius;
                yield core > 0 && distance <= core + extent + EPSILON
                        || distance <= radius + extent + EPSILON && distance + extent + EPSILON >= inner;
            }
            case "line" -> nearRectangle(along, side, 0, length, radius, hitRadius);
            case "box" -> nearRectangle(along, side, 0, length, num(area, "width", radius * 2) / 2, hitRadius);
            // The center is already resolved at cast time. Test feet without enlarging the ellipse.
            case "ellipse" -> {
                double a = length * .5, b = num(area, "width", radius * 2) * .5;
                yield a > 0 && b > 0 && along * along / (a * a) + side * side / (b * b) <= 1 + EPSILON;
            }
            // Prediction covers the union of the launch, straight strip and terminal slash.
            case "line_fan" -> nearRectangle(along, side, 0, length, num(area, "width", radius * 2) / 2, hitRadius)
                    || sweepContact((along - length) * (along - length) + side * side, num(area, "endSweepRadius", 0), hitRadius)
                    || nearSector(along - length, side, num(area, "endLength", 4),
                            Math.toRadians(num(area, "endAngle", 110) * .5), hitRadius);
            case "cross" -> nearRectangle(along, side, -length, length, radius, hitRadius)
                    || nearRectangle(side, along, -length, length, radius, hitRadius);
            case "cone" -> nearSector(along, side, length, Math.toRadians(num(area, "angle", 70) / 2), hitRadius)
                    || sweepContact(distanceSqr, num(area, "endSweepRadius", 0), hitRadius);
            default -> false;
        };
    }

    /** One union with the existing shape so contact never applies damage or hit rewards twice.
     * Fixed ellipses use the resolved centre ahead of the caster. Undo that offset only here. */
    public static boolean startContact(JsonObject area, double along, double side, double hitRadius) {
        if (!area.has("startSweepRadius")) return false;
        double forward = along + num(area, "forwardOffset", 0);
        return sweepContact(forward * forward + side * side, num(area, "startSweepRadius", 0), hitRadius);
    }

    public static boolean sweepContact(double distanceSqr, double radius, double hitRadius) {
        double reach = radius + hitRadius;
        return radius > 0 && distanceSqr <= reach * reach + EPSILON;
    }

    private static boolean nearRectangle(double along, double side, double near, double far, double halfWidth, double radius) {
        double x = along - Math.clamp(along, near, far), z = Math.max(0, Math.abs(side) - halfWidth);
        return x * x + z * z <= radius * radius + EPSILON;
    }

    private static boolean nearSector(double along, double side, double length, double halfAngle, double radius) {
        side = Math.abs(side);
        if (Math.atan2(side, along) <= halfAngle) return Math.hypot(along, side) <= length + radius + EPSILON;
        double x = Math.cos(halfAngle), z = Math.sin(halfAngle);
        double t = Math.clamp(along * x + side * z, 0, length);
        return Math.hypot(along - t * x, side - t * z) <= radius + EPSILON;
    }
}
