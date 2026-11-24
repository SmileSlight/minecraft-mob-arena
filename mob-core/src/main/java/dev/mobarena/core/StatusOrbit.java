package dev.mobarena.core;

import dev.mobarena.combat.api.scope.LifecycleScope;
import dev.mobarena.platform.MobPlatformPlugin;
import dev.mobarena.platform.display.PacketDisplayRenderer;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** A single cosmetic rig per affected player. Only packed viewers receive its model. */
final class StatusOrbit implements AutoCloseable {
    private static final Particle.DustOptions[] DUST = {
            dust(0x66bbef), dust(0xa9b4bc), dust(0xf0c45e), dust(0x86d5b2)};
    private final MobCorePlugin plugin;
    private final SkillItems items;
    private final PacketDisplayRenderer renderer;
    private final LifecycleScope scope;
    private final Map<Integer, ItemStack> models = new HashMap<>();
    private final Map<Player, Orbit> active = new HashMap<>();

    StatusOrbit(MobCorePlugin plugin, SkillItems items) {
        this.plugin = plugin;
        this.items = items;
        renderer = MobPlatformPlugin.require(plugin).displays();
        scope = plugin.loop().scope().child("status-orbit");
    }

    private static Particle.DustOptions dust(int rgb) {
        return new Particle.DustOptions(Color.fromRGB(rgb), .65f);
    }

    void update(Player owner, int flags, int tick) {
        if (flags == 0) {
            clear(owner);
            return;
        }
        Location at = owner.getLocation();
        var orbit = active.computeIfAbsent(owner, ignored -> new Orbit(scope.child("actor-" + owner.getUniqueId())));
        if (orbit.display != null && !orbit.display.alive())
            orbit.remove();

        // The user's own invisibility and every observer's visibility permissions apply to the rig.
        // Tracking callbacks can run in Paper's entity iteration; all entity mutations happen here.
        orbit.wanted.clear();
        visit(owner, owner, orbit, at, flags, tick);
        if (!owner.isInvisible() && !plugin.engine().isConcealed(owner)) {
            for (Player viewer : owner.getTrackedBy()) {
                if (viewer != owner && viewer.canSee(owner) && viewer.getWorld() == at.getWorld()
                        && viewer.getLocation().distanceSquared(at) <= 48 * 48)
                    visit(owner, viewer, orbit, at, flags, tick);
            }
        }
        if (orbit.wanted.isEmpty()) {
            orbit.remove();
            return;
        }
        at.setYaw(0);
        at.setPitch(0);
        if (orbit.display == null) {
            orbit.display = renderer.item(orbit.scope, at, models.computeIfAbsent(flags, StatusOrbit::model),
                    PacketDisplayRenderer.Audience.explicit(orbit.wanted).observing(owner, true));
            if (!orbit.display.alive()) { orbit.display = null; return; }
            orbit.display.settings(PacketDisplayRenderer.Settings.defaults().culling(2, 2)
                    .brightness(13, 13).teleportDuration(2));
            orbit.at = at;
            orbit.flags = flags;
        } else {
            if (orbit.flags != flags) {
                orbit.display.item(models.computeIfAbsent(flags, StatusOrbit::model));
                orbit.flags = flags;
            }
            if (at.getWorld() != orbit.at.getWorld() || at.distanceSquared(orbit.at) > .0001) {
                orbit.display.move(at);
                orbit.at = at;
            }
        }
        if (!orbit.shown.equals(orbit.wanted)) {
            orbit.display.audience(PacketDisplayRenderer.Audience.explicit(orbit.wanted).observing(owner, true));
            orbit.shown.clear(); orbit.shown.addAll(orbit.wanted);
        }
    }

    private void visit(Player owner, Player viewer, Orbit orbit, Location at, int flags, int tick) {
        if (items.packed(viewer)) {
            orbit.wanted.add(viewer);
        } else if ((tick / 2 + owner.getEntityId()) % 6 == 0) {
            for (int i = 0; i < DUST.length; i++) if ((flags & (1 << i)) != 0) {
                double y = i == 3 ? .06 : .4 + i * .3;
                for (int point = 0; point < 4; point++) {
                    double angle = tick * .095 + point * Math.PI / 2;
                    viewer.spawnParticle(Particle.DUST, at.getX() + Math.cos(angle)*.59,
                            at.getY() + y, at.getZ() + Math.sin(angle)*.59, 1, 0, 0, 0, 0, DUST[i]);
                }
            }
        }
    }

    private static ItemStack model(int flags) {
        ItemStack item = new ItemStack(Material.PRISMARINE_CRYSTALS);
        item.editMeta(meta -> {
            meta.setItemModel(new NamespacedKey("mobarena", "status/orbit"));
            var data = meta.getCustomModelDataComponent();
            data.setFlags(List.of((flags & 1) != 0, (flags & 2) != 0, (flags & 4) != 0, (flags & 8) != 0));
            meta.setCustomModelDataComponent(data);
        });
        return item;
    }

    void clear(Player owner) {
        Orbit orbit = active.remove(owner);
        if (orbit != null) { orbit.remove(); orbit.scope.close(); }
    }

    @Override public void close() {
        active.values().forEach(Orbit::remove);
        active.clear(); models.clear(); scope.close();
    }

    private static final class Orbit {
        final LifecycleScope scope;
        PacketDisplayRenderer.Handle display;
        int flags;
        Location at;
        final Set<Player> wanted = new HashSet<>(), shown = new HashSet<>();

        Orbit(LifecycleScope scope) { this.scope = scope; }

        void remove() {
            if (display != null) display.close();
            display = null;
            shown.clear();
        }
    }
}
