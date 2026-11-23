package dev.mobarena.core;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/** Identical horizontal footprints for the public cast and the caster's private aiming UI. */
final class AreaMarker {
    private static long frame = Long.MIN_VALUE;
    private static int remaining;
    private static final int STEPS = 36;
    private static final Particle.DustOptions GUIDE = dust("#C7EBDB", .58f);
    private static final Particle.DustOptions LINK = dust("#A4DDD9", .85f);

    private AreaMarker() {}

    static void draw(Player owner, Model.Area area, Location origin, Vector forward, long tick) {
        if (area.outline().isEmpty() || !owner.getWorld().equals(origin.getWorld())) return;
        if (reserve(tick, area.shape().equals("ring") ? STEPS * (area.centerRadius() > 0 ? 3 : 2) : STEPS))
            outline(null, area, origin, forward);
    }

    private static boolean reserve(long tick, int cost) {
        if (frame != tick) {
            frame = tick;
            remaining = 1536;
        }
        if (remaining < cost) return false;
        remaining -= cost;
        return true;
    }

    static void stakeBoundary(Player viewer, Model.Area area, Location center, long tick) {
        if (!reserve(tick, area.centerRadius() > 0 ? 36 : 24)) return;
        for (int i = 0; i < 12; i++) {
            double theta = Math.PI * i / 6, dx = Math.cos(theta), dz = Math.sin(theta);
            if (area.centerRadius() > 0) stakePoint(viewer, center, dx, dz, area.centerRadius());
            stakePoint(viewer, center, dx, dz, area.innerRadius());
            stakePoint(viewer, center, dx, dz, area.radius());
        }
    }

    private static final Particle.DustOptions BONE = dust("#E2CB8E", .85f);
    private static void stakePoint(Player viewer, Location center, double dx, double dz, double radius) {
        viewer.spawnParticle(Particle.DUST, center.getX() + dx * radius, center.getY() + .13,
                center.getZ() + dz * radius, 1, 0, 0, 0, 0, BONE);
    }

    static void outline(AimOverlay preview, Model.Area area, Location origin, Vector forward) {
        double lift = area.originHeight() >= 0 ? 0 : .13;
        if (preview != null && (area.shape().equals("sphere") || area.shape().equals("ring"))) {
            preview.circle(origin, area.radius(), lift);
            if (area.centerRadius() > 0) preview.circle(origin, area.centerRadius(), lift);
            if (area.shape().equals("ring")) preview.circle(origin, area.innerRadius(), lift);
            return;
        }
        var ink = preview != null || area.outline().isEmpty() ? GUIDE : dust(area.outline(), .65f);
        int circles = area.shape().equals("ring") ? (area.centerRadius() > 0 ? 3 : 2) : 1;
        for (int ring = 0; ring < circles; ring++) {
            double r = ring == 0 ? area.radius() : ring == 1 ? area.innerRadius() : area.centerRadius();
            int steps = preview == null ? STEPS : switch (area.shape()) {
                case "line" -> 4;
                case "cross" -> 12;
                case "cone" -> 24;
                default -> 20;
            };
            Location previous = null;
            for (int i = 0; i < steps + (preview == null ? 0 : 1); i++) {
                // A straight cone edge needs only its endpoints in a connected line mesh.
                if (preview != null && area.shape().equals("cone")
                        && ((i > 0 && i < steps / 4) || (i > 3 * steps / 4 && i < steps))) continue;
                double t = (double) (i % steps) / steps;
                double side, along;
                switch (area.shape()) {
                    case "line" -> {
                        double edge = t * 4;
                        if (edge < 1) {
                            side = -r;
                            along = edge * area.length();
                        } else if (edge < 2) {
                            side = (2 * (edge - 1) - 1) * r;
                            along = area.length();
                        } else if (edge < 3) {
                            side = r;
                            along = (3 - edge) * area.length();
                        } else {
                            side = (1 - 2 * (edge - 3)) * r;
                            along = 0;
                        }
                    }
                    case "cone" -> {
                        double half = Math.toRadians(area.angle() / 2), theta, radius;
                        if (t < .25) {
                            theta = -half;
                            radius = t * 4 * area.length();
                        } else if (t < .75) {
                            theta = -half + (t - .25) * 4 * half;
                            radius = area.length();
                        } else {
                            theta = half;
                            radius = (1 - t) * 4 * area.length();
                        }
                        side = Math.sin(theta) * radius;
                        along = Math.cos(theta) * radius;
                    }
                    case "cross" -> {
                        // Trace one arm (outer end and two sides); rotate its points four times.
                        double quarter = t * 4;
                        int rotation = (int) quarter;
                        double edge = (quarter - rotation) * 3;
                        double len = area.length();
                        double x = edge < 1 ? -r : edge < 2 ? (2 * (edge - 1) - 1) * r : r;
                        double z =
                                edge < 1
                                        ? r + edge * (len - r)
                                        : edge < 2 ? len : len - (edge - 2) * (len - r);
                        side =
                                switch (rotation) {
                                    case 0 -> x;
                                    case 1 -> z;
                                    case 2 -> -x;
                                    default -> -z;
                                };
                        along =
                                switch (rotation) {
                                    case 0 -> z;
                                    case 1 -> -x;
                                    case 2 -> -z;
                                    default -> x;
                                };
                    }
                    default -> {
                        side = Math.sin(t * Math.PI * 2) * r;
                        along = Math.cos(t * Math.PI * 2) * r;
                    }
                }
                double x = origin.getX() + forward.getX() * along - forward.getZ() * side;
                double z = origin.getZ() + forward.getZ() * along + forward.getX() * side;
                Location point = new Location(origin.getWorld(), x, origin.getY() + lift, z);
                if (preview == null) {
                    point.getWorld().spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0, ink);
                } else {
                    if (previous != null) preview.edge(previous, point);
                    previous = point;
                }
            }
        }
    }

    static void arc(Location from, Location to) {
        Vector delta = to.toVector().subtract(from.toVector());
        for (int i = 1; i <= 12; i++) {
            Location point = from.clone().add(delta.clone().multiply(i / 12.0));
            point.getWorld().spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0, LINK);
        }
    }

    private static Particle.DustOptions dust(String color, float size) {
        return new Particle.DustOptions(
                Color.fromRGB(Integer.parseInt(color.substring(1), 16)), size);
    }
}
