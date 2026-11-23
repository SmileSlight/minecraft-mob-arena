package dev.mobarena.core;

import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

final class SkillSpace {
    private static final double AIM_RANGE = 32;

    private SkillSpace() {}

    static boolean candidate(Player owner, Entity entity) {
        return entity instanceof LivingEntity living
                && !(entity instanceof ArmorStand)
                && !entity.equals(owner)
                && entity.isValid()
                && !living.isDead()
                && owner.getWorld().equals(entity.getWorld())
                && owner.canSee(entity)
                && (!(entity instanceof Player other) || other.getGameMode() != GameMode.SPECTATOR);
    }

    static LivingEntity aim(Player owner) {
        Location eye = owner.getEyeLocation();
        RayTraceResult result =
                owner.getWorld()
                        .rayTrace(
                                eye,
                                eye.getDirection(),
                                AIM_RANGE,
                                FluidCollisionMode.NEVER,
                                true,
                                0.16,
                                entity -> candidate(owner, entity));
        return result != null && result.getHitEntity() instanceof LivingEntity living
                ? living
                : null;
    }

    static Vector heading(LivingEntity entity) {
        double yaw = Math.toRadians(entity.getLocation().getYaw());
        return new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
    }

    /** Sweep a single straight section of a trajectory, with the original facing held constant. */
    static List<LivingEntity> targets(
            Player owner,
            Model.Area area,
            Location start,
            Location end,
            Vector direction,
            Set<UUID> exclude) {
        double extent =
                area.shape().equals("sphere") ? area.radius() : area.length() + area.radius();
        BoundingBox search =
                BoundingBox.of(start.toVector(), end.toVector())
                        .expand(extent + 1, area.radius() + 1, extent + 1);
        return start
                .getWorld()
                .getNearbyEntities(search, entity -> candidate(owner, entity))
                .stream()
                .map(LivingEntity.class::cast)
                .filter(entity -> !exclude.contains(entity.getUniqueId()))
                .filter(entity -> inside(area, start, end, direction, entity))
                .sorted(
                        Comparator.comparingDouble(
                                        (LivingEntity entity) ->
                                                entity.getLocation().distanceSquared(start))
                                .thenComparing(Entity::getUniqueId))
                .limit(48)
                .toList();
    }

    /** Parametric interval t in [0, 1] for intersection with a moving shape. */
    private static final class Interval {
        double lo = 0, hi = 1;

        boolean atLeast(double initial, double delta, double minimum) {
            if (Math.abs(delta) < 1e-12) return initial + 1e-9 >= minimum;
            double crossing = (minimum - initial) / delta;
            if (delta > 0) lo = Math.max(lo, crossing);
            else hi = Math.min(hi, crossing);
            return lo <= hi;
        }

        boolean inside(double initial, double delta, double min, double max) {
            return atLeast(initial, delta, min) && atLeast(-initial, -delta, -max);
        }
    }

    private static boolean inside(
            Model.Area area, Location start, Location end, Vector dir, LivingEntity entity) {
        Location target = entity.getLocation();
        double x = target.getX() - start.getX(), z = target.getZ() - start.getZ();
        double dx = start.getX() - end.getX(), dz = start.getZ() - end.getZ();
        double along = x * dir.getX() + z * dir.getZ(), da = dx * dir.getX() + dz * dir.getZ();
        double side = x * dir.getZ() - z * dir.getX(), ds = dx * dir.getZ() - dz * dir.getX();
        double y = start.getY(), dy = end.getY() - start.getY();
        BoundingBox box = entity.getBoundingBox();
        double bottom = box.getMinY(), top = box.getMaxY();
        double radius = area.radius();
        Interval t = new Interval();
        if (area.shape().equals("cone")) {
            if (!t.inside(y, dy, bottom - radius, top + radius)) return false;
            // Clip the moving horizontal point to the circular sector, then to its two angular
            // edges.
            double a = da * da + ds * ds, b = along * da + side * ds;
            double c = along * along + side * side - area.length() * area.length();
            if (a <= 1e-12) {
                if (c > 1e-8) return false;
            } else {
                double disc = b * b - a * c;
                if (disc < -1e-8) return false;
                double root = Math.sqrt(Math.max(0, disc));
                t.lo = Math.max(t.lo, (-b - root) / a);
                t.hi = Math.min(t.hi, (-b + root) / a);
                if (t.lo > t.hi) return false;
            }
            double half = Math.toRadians(area.angle() / 2),
                    sin = Math.sin(half),
                    cos = Math.cos(half);
            double left = along * sin - side * cos, right = along * sin + side * cos;
            double dl = da * sin - ds * cos, dr = da * sin + ds * cos;
            if (area.angle() <= 180) return t.atLeast(left, dl, 0) && t.atLeast(right, dr, 0);
            return Math.max(left + dl * t.lo, left + dl * t.hi) >= -1e-9
                    || Math.max(right + dr * t.lo, right + dr * t.hi) >= -1e-9;
        }
        if (area.shape().equals("line")) {
            if (!t.inside(along, da, 0, area.length())) return false;
            // The axial coordinate is already constrained. Measure distance in the cross-section.
            along = 0;
            da = 0;
        }
        // Closest distance from the moving point to the target's vertical body segment.
        // The height term is piecewise quadratic: below its feet, inside its height, or above its
        // head.
        double distance =
                Math.min(
                        distanceAt(t.lo, along, da, side, ds, y, dy, bottom, top),
                        distanceAt(t.hi, along, da, side, ds, y, dy, bottom, top));
        double horizontalRate = da * da + ds * ds;
        double horizontalDot = along * da + side * ds;
        if (horizontalRate > 1e-12) {
            distance =
                    Math.min(
                            distance,
                            distanceAt(
                                    Math.clamp(-horizontalDot / horizontalRate, t.lo, t.hi),
                                    along,
                                    da,
                                    side,
                                    ds,
                                    y,
                                    dy,
                                    bottom,
                                    top));
        }
        double rate = horizontalRate + dy * dy;
        if (rate > 1e-12) {
            double foot = -(horizontalDot + (y - bottom) * dy) / rate;
            double head = -(horizontalDot + (y - top) * dy) / rate;
            distance =
                    Math.min(
                            distance,
                            distanceAt(
                                    Math.clamp(foot, t.lo, t.hi),
                                    along,
                                    da,
                                    side,
                                    ds,
                                    y,
                                    dy,
                                    bottom,
                                    top));
            distance =
                    Math.min(
                            distance,
                            distanceAt(
                                    Math.clamp(head, t.lo, t.hi),
                                    along,
                                    da,
                                    side,
                                    ds,
                                    y,
                                    dy,
                                    bottom,
                                    top));
        }
        return distance <= radius * radius + 1e-9;
    }

    private static double distanceAt(
            double t,
            double a,
            double da,
            double s,
            double ds,
            double y,
            double dy,
            double bottom,
            double top) {
        double along = a + t * da, side = s + t * ds, height = y + t * dy;
        double vertical = Math.max(0, Math.max(bottom - height, height - top));
        return along * along + side * side + vertical * vertical;
    }
}
