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

    record Sight(LivingEntity entity, Location end) {}

    static Sight sight(Player owner) {
        return sight(owner, AIM_RANGE);
    }

    static Sight sight(Player owner, double range) {
        Location eye = owner.getEyeLocation();
        Vector direction = eye.getDirection();
        Location end = loadedEnd(eye, direction, range);
        double distance = eye.distance(end);
        if (distance < .001) return new Sight(null, eye);
        var result =
                owner.getWorld()
                        .rayTrace(
                                eye,
                                direction,
                                distance,
                                FluidCollisionMode.NEVER,
                                true,
                                .16,
                                entity -> candidate(owner, entity));
        if (result == null) return new Sight(null, end);
        LivingEntity target = result.getHitEntity() instanceof LivingEntity living ? living : null;
        return new Sight(target, result.getHitPosition().toLocation(owner.getWorld()));
    }

    static LivingEntity aim(Player owner) {
        return sight(owner).entity();
    }

    static Location origin(Player owner, Model.Area area) {
        if (!area.anchor().equals("ground")) return owner.getLocation().add(0, Math.max(0, area.originHeight()), 0);
        Location eye = owner.getEyeLocation();
        Vector dir = eye.getDirection();
        Location end = loadedEnd(eye, dir, area.range());
        double distance = end.distance(eye);
        if (distance < .001) return null;
        RayTraceResult impact =
                eye.getWorld().rayTraceBlocks(eye, dir, distance, FluidCollisionMode.NEVER, true);
        if (impact != null) {
            end =
                    impact.getHitPosition()
                            .toLocation(eye.getWorld())
                            .subtract(dir.clone().multiply(.02));
        }
        RayTraceResult floor =
                eye.getWorld()
                        .rayTraceBlocks(
                                end, new Vector(0, -1, 0), 8, FluidCollisionMode.NEVER, true);
        if (floor == null
                || floor.getHitBlock() == null
                || floor.getHitBlockFace() != org.bukkit.block.BlockFace.UP) return null;
        return floor.getHitPosition().toLocation(eye.getWorld()).add(0, .015, 0);
    }

    static Location loadedEnd(Location start, Vector direction, double range) {
        Location end = start.clone().add(direction.clone().multiply(range));
        if (loadedBetween(start, end)) return end;
        // The search never advances a ray into an unloaded chunk, including for diagonal headings.
        double lo = 0, hi = range;
        for (int i = 0; i < 12; i++) {
            double mid = (lo + hi) * .5;
            if (loadedBetween(start, start.clone().add(direction.clone().multiply(mid)))) lo = mid;
            else hi = mid;
        }
        return start.clone().add(direction.clone().multiply(lo));
    }

    static boolean loadedBetween(Location start, Location end) {
        int x0 = start.getBlockX() >> 4, x1 = end.getBlockX() >> 4;
        int z0 = start.getBlockZ() >> 4, z1 = end.getBlockZ() >> 4;
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++)
            for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++)
                if (!start.getWorld().isChunkLoaded(x, z)) return false;
        return true;
    }

    static boolean clearSight(Location from, Location to) {
        Vector delta = to.toVector().subtract(from.toVector());
        double length = delta.length();
        if (!loadedBetween(from, to)) return false;
        return length < .001 || from.getWorld().rayTraceBlocks(
                from, delta.multiply(1 / length), length, FluidCollisionMode.NEVER, true) == null;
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
                switch (area.shape()) {
                    case "ring", "sphere" -> area.radius();
                    default -> area.length() + area.radius();
                };
        double height =
                area.shape().equals("ring") || area.shape().equals("cross") ? 1.5 : area.radius();
        BoundingBox search =
                BoundingBox.of(start.toVector(), end.toVector())
                        .expand(extent + 1, height + 1, extent + 1);
        return start
                .getWorld()
                .getNearbyEntities(search, entity -> candidate(owner, entity))
                .stream()
                .map(LivingEntity.class::cast)
                .filter(entity -> !exclude.contains(entity.getUniqueId()))
                .filter(entity -> inside(area, start, end, direction, entity))
                .filter(entity -> !area.obstacle().equals("return") || exposed(start, end, entity))
                .sorted(
                        Comparator.comparingDouble(
                                        (LivingEntity entity) ->
                                                entity.getLocation().distanceSquared(start))
                                .thenComparing(Entity::getUniqueId))
                .limit(48)
                .toList();
    }

    /** A blade grazing the face of a thin wall cannot hit a body on the other side. */
    private static boolean exposed(Location start, Location end, LivingEntity target) {
        var box = target.getBoundingBox();
        Vector segment = end.toVector().subtract(start.toVector());
        double length2 = segment.lengthSquared();
        double fraction = length2 < 1e-12 ? 0
                : Math.clamp(box.getCenter().subtract(start.toVector()).dot(segment) / length2, 0, 1);
        Location center = start.clone().add(segment.multiply(fraction));
        Location body = target.getLocation();
        body.setY(Math.clamp(center.getY(), box.getMinY(), box.getMaxY()));
        return clearSight(center, body);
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
        BoundingBox box = entity.getBoundingBox();
        return inside(area, start, end, dir, entity.getLocation(), box.getMinY(), box.getMaxY());
    }

    static boolean inside(
            Model.Area area,
            Location start,
            Location end,
            Vector dir,
            Location target,
            double bottom,
            double top) {
        double x = target.getX() - start.getX(), z = target.getZ() - start.getZ();
        double dx = start.getX() - end.getX(), dz = start.getZ() - end.getZ();
        double along = x * dir.getX() + z * dir.getZ(), da = dx * dir.getX() + dz * dir.getZ();
        double side = x * dir.getZ() - z * dir.getX(), ds = dx * dir.getZ() - dz * dir.getX();
        double y = start.getY(), dy = end.getY() - start.getY();
        double radius = area.radius();
        Interval t = new Interval();
        if (area.shape().equals("ring") || area.shape().equals("cross")) {
            if (!t.inside(y, dy, bottom - 1.5, top + 1.5)) return false;
            if (area.shape().equals("cross")) {
                return rectangle(t, along, da, side, ds, area.length(), radius)
                        || rectangle(t, side, ds, along, da, area.length(), radius);
            }
            // Squared horizontal distance is convex. Its full attained range on [lo,hi]
            // intersects the annulus exactly when min <= outer² and max >= inner².
            double velocity2 = da * da + ds * ds;
            double closest =
                    velocity2 <= 1e-12
                            ? t.lo
                            : Math.clamp(-(along * da + side * ds) / velocity2, t.lo, t.hi);
            double min = horizontal2(along, da, side, ds, closest);
            double max =
                    Math.max(
                            horizontal2(along, da, side, ds, t.lo),
                            horizontal2(along, da, side, ds, t.hi));
            if (area.centerRadius() > 0 && min <= area.centerRadius() * area.centerRadius() + 1e-9) return true;
            return min <= radius * radius + 1e-9
                    && max + 1e-9 >= area.innerRadius() * area.innerRadius();
        }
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

    private static boolean rectangle(
            Interval base, double a, double da, double b, double db, double length, double width) {
        Interval t = new Interval();
        t.lo = base.lo;
        t.hi = base.hi;
        return t.inside(a, da, -length, length) && t.inside(b, db, -width, width);
    }

    private static double horizontal2(double a, double da, double b, double db, double t) {
        double x = a + t * da, z = b + t * db;
        return x * x + z * z;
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
