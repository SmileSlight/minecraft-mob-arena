package dev.mobarena.core;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

final class SkillVisuals {
    private record Trail(
            UUID owner,
            UUID target,
            Model.Visual visual,
            Particle particle,
            Object data,
            boolean personal,
            long start) {}

    private final MobCorePlugin plugin;
    private final List<Trail> trails = new ArrayList<>();
    private int remainingParticles = 4096;

    SkillVisuals(MobCorePlugin plugin) {
        this.plugin = plugin;
    }

    boolean play(Player owner, LivingEntity target, String id, boolean personal, long now) {
        Model.Visual visual = plugin.catalog().visuals().get(id);
        if (visual == null
                || !owner.getWorld().equals(target.getWorld())
                || remainingParticles <= 0) return false;
        Particle particle;
        try {
            particle = Particle.valueOf(visual.particle().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return false;
        }
        Object data = null;
        Class<?> type = particle.getDataType();
        if (type != Void.class) {
            Color color = Color.fromRGB(Integer.parseInt(visual.color().substring(1), 16));
            float size = (float) Math.clamp(visual.size(), 0.01, 4);
            if (type == Particle.DustOptions.class) data = new Particle.DustOptions(color, size);
            else if (type == Particle.DustTransition.class)
                data = new Particle.DustTransition(color, Color.WHITE, size);
            else if (type == Color.class) data = color;
            else return false;
        }
        if (!visual.sound().isBlank()) {
            if (personal) owner.playSound(target.getLocation(), visual.sound(), 1f, 1f);
            else target.getWorld().playSound(target.getLocation(), visual.sound(), 1f, 1f);
        }
        Trail trail =
                new Trail(
                        owner.getUniqueId(),
                        target.getUniqueId(),
                        visual,
                        particle,
                        data,
                        personal,
                        now);
        draw(trail, owner, target);
        if (visual.duration() > 4 && trails.size() < 192) trails.add(trail);
        return true;
    }

    void tick(long now) {
        remainingParticles = 4096;
        Iterator<Trail> it = trails.iterator();
        while (it.hasNext()) {
            Trail trail = it.next();
            long age = now - trail.start();
            if (age >= trail.visual().duration()) {
                it.remove();
            } else if (age % 4 == 0) {
                Player owner = Bukkit.getPlayer(trail.owner());
                if (owner == null
                        || owner.isDead()
                        || !(Bukkit.getEntity(trail.target()) instanceof LivingEntity target)
                        || target.isDead()
                        || !owner.getWorld().equals(target.getWorld())) it.remove();
                else draw(trail, owner, target);
            }
        }
    }

    private void draw(Trail trail, Player owner, LivingEntity target) {
        int count =
                Math.clamp(
                        trail.visual().count(), 1, Math.min(64, Math.max(1, remainingParticles)));
        if (remainingParticles < count) return;
        remainingParticles -= count;
        Player viewer = trail.personal() ? owner : null;
        Location middle = target.getLocation().add(0, target.getHeight() * .5, 0);
        double extent = Math.clamp(trail.visual().size(), 0.05, 12.0);
        switch (trail.visual().pattern()) {
            case "burst" ->
                    emit(viewer, trail, middle, count, extent * .35, extent * .35, extent * .35);
            case "ring" -> {
                for (int i = 0; i < count; i++) {
                    double a = 2 * Math.PI * i / count;
                    Location point =
                            middle.clone().add(Math.cos(a) * extent, 0, Math.sin(a) * extent);
                    emit(viewer, trail, point, 1, 0, 0, 0);
                }
            }
            case "beam" -> {
                Location from = owner.getEyeLocation();
                Vector span =
                        owner.equals(target)
                                ? from.getDirection().multiply(4)
                                : middle.toVector().subtract(from.toVector());
                for (int i = 1; i <= count; i++) {
                    Location point = from.clone().add(span.clone().multiply((double) i / count));
                    emit(viewer, trail, point, 1, 0, 0, 0);
                }
            }
            default -> throw new IllegalArgumentException("未知视觉图案 " + trail.visual().pattern());
        }
    }

    private static void emit(
            Player viewer,
            Trail trail,
            Location position,
            int count,
            double x,
            double y,
            double z) {
        if (viewer != null) {
            viewer.spawnParticle(trail.particle(), position, count, x, y, z, 0, trail.data());
        } else {
            World world = position.getWorld();
            world.spawnParticle(trail.particle(), position, count, x, y, z, 0, trail.data());
        }
    }

    void clear(UUID id) {
        trails.removeIf(trail -> trail.owner().equals(id) || trail.target().equals(id));
    }

    void close() {
        trails.clear();
    }
}
