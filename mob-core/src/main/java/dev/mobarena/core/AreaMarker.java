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
    private static final Particle.DustOptions INVALID = dust("#FF847C", .8f);
    private static final Particle.DustOptions LINK = dust("#A4DDD9", .85f);

    private AreaMarker() {}

    static void draw(Player owner, Model.Area area, Location origin, Vector forward, long tick) {
        if (area.outline().isEmpty() || !owner.getWorld().equals(origin.getWorld())) return;
        if (frame != tick) {
            frame = tick;
            remaining = 1536;
        }
        int cost = area.shape().equals("ring") ? STEPS * 2 : STEPS;
        if (remaining < cost) return;
        remaining -= cost;
        outline(null, area, origin, forward);
    }

    static void outline(Player viewer, Model.Area area, Location origin, Vector forward) {
        var ink = area.outline().isEmpty() ? GUIDE : dust(area.outline(), .65f);
        int circles = area.shape().equals("ring") ? 2 : 1;
        for (int ring = 0; ring < circles; ring++) {
            double r = ring == 0 ? area.radius() : area.innerRadius();
            for (int i = 0; i < STEPS; i++) {
                double t = (double) i / STEPS;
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
                pixel(viewer, origin, x, origin.getY() + .13, z, ink);
            }
        }
    }

    static void trace(Player viewer, Location from, Location to, int count) {
        line(viewer, from, to, count, GUIDE);
    }

    static void point(Player viewer, Location p, boolean valid) {
        pixel(viewer, p, p.getX(), p.getY(), p.getZ(), valid ? GUIDE : INVALID);
    }

    static void arc(Location from, Location to) {
        line(null, from, to, 12, LINK);
    }

    private static void line(
            Player viewer, Location from, Location to, int count, Particle.DustOptions ink) {
        Vector delta = to.toVector().subtract(from.toVector());
        for (int i = 1; i <= count; i++) {
            double t = (double) i / count;
            pixel(
                    viewer,
                    from,
                    from.getX() + delta.getX() * t,
                    from.getY() + delta.getY() * t,
                    from.getZ() + delta.getZ() * t,
                    ink);
        }
    }

    private static Particle.DustOptions dust(String color, float size) {
        return new Particle.DustOptions(
                Color.fromRGB(Integer.parseInt(color.substring(1), 16)), size);
    }

    private static void pixel(
            Player viewer, Location world, double x, double y, double z, Particle.DustOptions ink) {
        if (viewer != null) viewer.spawnParticle(Particle.DUST, x, y, z, 1, 0, 0, 0, 0, ink);
        else world.getWorld().spawnParticle(Particle.DUST, x, y, z, 1, 0, 0, 0, 0, ink);
    }
}
