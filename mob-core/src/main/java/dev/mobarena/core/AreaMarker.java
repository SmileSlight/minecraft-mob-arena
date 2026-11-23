package dev.mobarena.core;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/** A horizontal cross-section of the actual skill area, rendered with vanilla dust. */
final class AreaMarker {
    private static long frame = Long.MIN_VALUE;
    private static int remaining;

    private AreaMarker() {}

    static void draw(Player owner, Model.Area area, Location origin, Vector forward, long tick) {
        if (area.outline().isEmpty() || !owner.getWorld().equals(origin.getWorld())) return;
        if (frame != tick) {
            frame = tick;
            remaining = 1536;
        }
        final int samples = 24;
        if (remaining < samples) return;
        remaining -= samples;
        var dust =
                new Particle.DustOptions(
                        Color.fromRGB(Integer.parseInt(area.outline().substring(1), 16)), .65f);
        World world = origin.getWorld();
        for (int i = 0; i < samples; i++) {
            double t = (double) i / samples;
            double side, along;
            switch (area.shape()) {
                case "line" -> {
                    double edge = t * 4;
                    if (edge < 1) {
                        side = -area.radius();
                        along = edge * area.length();
                    } else if (edge < 2) {
                        side = (2 * (edge - 1) - 1) * area.radius();
                        along = area.length();
                    } else if (edge < 3) {
                        side = area.radius();
                        along = (3 - edge) * area.length();
                    } else {
                        side = (1 - 2 * (edge - 3)) * area.radius();
                        along = 0;
                    }
                }
                case "cone" -> {
                    double half = Math.toRadians(area.angle() / 2);
                    double theta, radius;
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
                default -> {
                    side = Math.sin(t * Math.PI * 2) * area.radius();
                    along = Math.cos(t * Math.PI * 2) * area.radius();
                }
            }
            double x = origin.getX() + forward.getX() * along - forward.getZ() * side;
            double z = origin.getZ() + forward.getZ() * along + forward.getX() * side;
            world.spawnParticle(Particle.DUST, x, origin.getY() + .12, z, 1, 0, 0, 0, 0, dust);
        }
    }
}
