package dev.mobarena.core;

import dev.mobarena.platform.MobPlatformPlugin;
import dev.mobarena.platform.display.PacketDisplayRenderer;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.Set;

final class SkillVisuals {
    private static final int PARTICLES_PER_TICK = 768;
    private record Brush(Particle particle, Object data) {}
    private record Trail(
            UUID owner,
            UUID target,
            Model.Visual visual,
            Particle particle,
            Object data,
            boolean personal,
            long start) {}

    private final MobCorePlugin plugin;
    private final PacketDisplayRenderer renderer;
    private final List<Trail> trails = new ArrayList<>();
    private final IdentityHashMap<Model.Visual, Brush> brushes = new IdentityHashMap<>();
    private Model.Catalog catalog;
    private int remainingParticles = PARTICLES_PER_TICK;

    SkillVisuals(MobCorePlugin plugin) {
        this.plugin = plugin;
        renderer = MobPlatformPlugin.require(plugin).displays();
    }

    void playCast(Player owner, String id, long now, boolean modeled) {
        if (!modeled) {
            play(owner, owner, id, false, now);
            return;
        }
        Model.Visual visual = plugin.catalog().visuals().get(id);
        if (visual == null || remainingParticles <= 0) return;
        Brush brush = brush(visual);
        if (brush == null) return;
        Location at = owner.getLocation().add(0, 1, 0);
        var audience = PacketDisplayRenderer.Audience.nearby(owner, true, 48);
        if (!visual.sound().isBlank()) renderer.playSound(at, visual.sound(), 1f, 1f, audience);
        var viewers = renderer.observers(at, audience);
        if (viewers.isEmpty()) return;
        int count = Math.min(3, Math.min(visual.count(), remainingParticles / viewers.size()));
        if (count <= 0) return;
        for (var viewer : viewers) viewer.spawnParticle(brush.particle(), at, count, .15, .15, .15, 0, brush.data());
        remainingParticles -= count * viewers.size();
    }

    private Brush brush(Model.Visual visual) {
        if (catalog != plugin.catalog()) {
            brushes.clear();
            catalog = plugin.catalog();
        }
        return brushes.computeIfAbsent(visual, SkillVisuals::prepare);
    }

    private static Brush prepare(Model.Visual visual) {
        Particle particle;
        try {
            particle = Particle.valueOf(visual.particle().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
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
            else return null;
        }
        return new Brush(particle, data);
    }

    boolean play(Player owner, LivingEntity target, String id, boolean personal, long now) {
        Model.Visual visual = plugin.catalog().visuals().get(id);
        if (visual == null || remainingParticles <= 0 || owner.getWorld() != target.getWorld()) return false;
        Brush brush = brush(visual);
        if (brush == null) return false;
        var audience = audience(owner, target, personal);
        if (!visual.sound().isBlank()) {
            renderer.playSound(target.getLocation(), visual.sound(), 1f, 1f, audience);
        }
        Trail trail =
                new Trail(
                        owner.getUniqueId(),
                        target.getUniqueId(),
                        visual,
                        brush.particle(),
                        brush.data(),
                        personal,
                        now);
        draw(trail, owner, target);
        if (visual.duration() > 4 && trails.size() < 192) trails.add(trail);
        return true;
    }

    void tick(long now) {
        remainingParticles = PARTICLES_PER_TICK;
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
        Location middle = target.getLocation().add(0, target.getHeight() * .5, 0);
        var viewers = renderer.observers(middle, audience(owner, target, trail.personal()));
        if (viewers.isEmpty() || remainingParticles < viewers.size()) return;
        int count =
                Math.clamp(
                        trail.visual().count(), 1, Math.min(64, remainingParticles / viewers.size()));
        remainingParticles -= count * viewers.size();
        double extent = Math.clamp(trail.visual().size(), 0.05, 12.0);
        switch (trail.visual().pattern()) {
            case "burst" ->
                    emit(viewers, trail, middle, count, extent * .35, extent * .35, extent * .35);
            case "ring" -> {
                for (int i = 0; i < count; i++) {
                    double a = 2 * Math.PI * i / count;
                    Location point =
                            middle.clone().add(Math.cos(a) * extent, 0, Math.sin(a) * extent);
                    emit(viewers, trail, point, 1, 0, 0, 0);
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
                    emit(viewers, trail, point, 1, 0, 0, 0);
                }
            }
            default -> throw new IllegalArgumentException("未知视觉图案 " + trail.visual().pattern());
        }
    }

    private static PacketDisplayRenderer.Audience audience(Player owner, LivingEntity target, boolean personal) {
        return personal ? PacketDisplayRenderer.Audience.privateTo(owner).observing(target, true)
                : PacketDisplayRenderer.Audience.nearby(target, true, 48);
    }

    private static void emit(
            Set<Player> viewers,
            Trail trail,
            Location position,
            int count,
            double x,
            double y,
            double z) {
        for (var viewer : viewers) {
            viewer.spawnParticle(trail.particle(), position, count, x, y, z, 0, trail.data());
        }
    }

    void clear(UUID id) {
        trails.removeIf(trail -> trail.owner().equals(id) || trail.target().equals(id));
    }

    void close() {
        trails.clear();
    }
}
