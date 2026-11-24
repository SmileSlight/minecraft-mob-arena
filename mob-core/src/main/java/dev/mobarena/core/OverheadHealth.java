package dev.mobarena.core;

import dev.mobarena.combat.api.scope.LifecycleScope;
import dev.mobarena.platform.MobPlatformPlugin;
import dev.mobarena.platform.display.PacketDisplayRenderer;
import io.papermc.paper.event.player.PlayerTrackEntityEvent;
import io.papermc.paper.event.player.PlayerUntrackEntityEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Packet-only labels discover living targets through Paper's existing body-tracking pairs. */
final class OverheadHealth implements Listener {
    private static final int SEGMENTS = 12;
    private static final TextColor FILL = TextColor.color(0x54E49F);
    private static final TextColor EMPTY = TextColor.color(0x454F53);
    private final MobCorePlugin plugin;
    private final PacketDisplayRenderer renderer;
    private final LifecycleScope scope;
    private final Map<UUID, Tracked> targets = new HashMap<>();
    // Fold tracking transitions on the presentation phase rather than inside ChunkMap iteration.
    private final ArrayDeque<Runnable> changes = new ArrayDeque<>();
    private final ArrayList<Tracked> replaced = new ArrayList<>();

    private static final class Tracked {
        final LivingEntity owner;
        final Set<Player> tracking = new HashSet<>();
        final Set<Player> visible = new HashSet<>();
        final LifecycleScope scope;
        PacketDisplayRenderer.Handle label;
        Reading reading;
        Location at;

        Tracked(LivingEntity owner, LifecycleScope parent) {
            this.owner = owner;
            scope = parent.child("entity-" + owner.getUniqueId());
        }

        void clearLabel() {
            if (label != null) label.close();
            label = null;
            reading = null;
            at = null;
            visible.clear();
        }

        void close() { clearLabel(); scope.close(); }
    }

    private record Reading(long hp, long max, int fill, long absorption, long timed,
                           long decaying, long charged, int charges) {}

    OverheadHealth(MobCorePlugin plugin) {
        this.plugin = plugin;
        renderer = MobPlatformPlugin.require(plugin).displays();
        scope = plugin.loop().scope().child("overhead-health");
        Bukkit.getPluginManager().registerEvents(this, plugin);
        // Also initialise a hot-enabled plugin. Subsequent discovery is entirely event driven.
        for (var world : Bukkit.getWorlds()) {
            if (world.getPlayers().isEmpty()) continue;
            for (var living : world.getLivingEntities())
                for (var viewer : living.getTrackedBy()) track(living, viewer);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void startTracking(PlayerTrackEntityEvent event) {
        if (event.getEntity() instanceof LivingEntity living) {
            var viewer = event.getPlayer();
            changes.add(() -> track(living, viewer));
        }
    }

    private void track(LivingEntity living, Player viewer) {
        if (living == viewer || living instanceof ArmorStand stand && stand.isMarker()) return;
        Tracked target = targets.get(living.getUniqueId());
        if (target == null || target.owner != living) {
            if (target != null) replaced.add(target);
            target = new Tracked(living, scope);
            targets.put(living.getUniqueId(), target);
        }
        target.tracking.add(viewer);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void stopTracking(PlayerUntrackEntityEvent event) {
        if (event.getEntity() instanceof LivingEntity living) {
            var viewer = event.getPlayer();
            changes.add(() -> {
                Tracked target = targets.get(living.getUniqueId());
                if (target != null && target.owner == living) target.tracking.remove(viewer);
            });
        }
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) {
        var player = event.getPlayer();
        changes.add(() -> {
            for (Tracked target : targets.values()) {
                if (target.owner == player) target.tracking.clear();
                else target.tracking.remove(player);
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void respawn(PlayerRespawnEvent event) {
        var player = event.getPlayer();
        changes.add(() -> {
            if (player.isOnline())
                for (var viewer : player.getTrackedBy()) track(player, viewer);
        });
    }

    void update() {
        // Fold all transitions first. Untrack -> track in one tick keeps the original display.
        while (!changes.isEmpty()) changes.remove().run();
        replaced.forEach(Tracked::close);
        replaced.clear();
        targets.values().removeIf(target -> {
            var living = target.owner;
            if (target.tracking.isEmpty() || !living.isValid()) {
                target.close();
                return true;
            }
            if (target.label != null && (!target.label.alive() || target.at.getWorld() != living.getWorld()))
                target.clearLabel();
            if (living.isDead() || living.isInvisible() || (living instanceof Player p
                    && (p.getGameMode() == GameMode.SPECTATOR || plugin.engine().isConcealed(p)))) {
                target.clearLabel();
                return false;
            }
            Set<Player> wanted = new HashSet<>();
            for (var viewer : target.tracking) {
                if (canObserve(viewer, living)) wanted.add(viewer);
            }
            if (wanted.isEmpty()) target.clearLabel();
            else {
                if (target.label == null) spawn(target, wanted);
                if (target.label != null) {
                    if (!target.visible.equals(wanted)) {
                        target.label.audience(PacketDisplayRenderer.Audience.explicit(wanted).observing(living, false));
                        target.visible.clear(); target.visible.addAll(wanted);
                    }
                    refreshLabel(target);
                }
            }
            return false;
        });
    }

    private static boolean canObserve(Player viewer, LivingEntity living) {
        return viewer.isOnline() && viewer.getWorld() == living.getWorld() && viewer.canSee(living)
                && viewer.getLocation().distanceSquared(living.getLocation()) <= 48 * 48;
    }

    private void refreshLabel(Tracked target) {
        LivingEntity living = target.owner;
        Location next = anchor(living);
        if (target.at.distanceSquared(next) > 0.0004) { target.label.move(next); target.at = next; }
        var max = living.getAttribute(Attribute.MAX_HEALTH);
        int filled = max == null || max.getValue() <= 0 ? 0 :
                Math.clamp((int) Math.ceil(SEGMENTS * living.getHealth() / max.getValue()), 0, SEGMENTS);
        var shield = plugin.combat().shieldReading(living);
        var reading = new Reading(tenths(living.getHealth()), tenths(max == null ? 0 : max.getValue()), filled,
                tenths(living.getAbsorptionAmount()), tenths(shield.timed()), tenths(shield.decaying()),
                tenths(shield.charged()), shield.charges());
        if (!reading.equals(target.reading)) {
            target.reading = reading;
            Component label = Component.text("▰".repeat(filled), FILL)
                    .append(Component.text("▰".repeat(SEGMENTS - filled), EMPTY))
                    .append(Component.newline()).append(Component.text(number(reading.hp()) + "/" + number(reading.max()), FILL));
            if (reading.absorption() > 0) label = label.append(amount(reading.absorption(), 0xE7C45E));
            if (reading.timed() > 0) label = label.append(amount(reading.timed(), 0x79C9FA));
            if (reading.decaying() > 0) label = label.append(amount(reading.decaying(), 0xC2CAD0));
            if (reading.charged() > 0) label = label.append(amount(reading.charged(), 0xF8D47B))
                    .append(Component.text("x" + reading.charges(), TextColor.color(0xF8D47B)));
            target.label.text(label);
        }
    }

    private static Component amount(long value, int rgb) {
        return Component.text(" +" + number(value), TextColor.color(rgb));
    }

    private static long tenths(double value) { return value > 0 ? Math.max(1, Math.round(value * 10)) : 0; }
    private static String number(long value) {
        return value % 10 == 0 ? Long.toString(value / 10) : value / 10 + "." + value % 10;
    }

    private static Location anchor(LivingEntity target) {
        Location at = target.getLocation();
        at.setY(target.getBoundingBox().getMaxY() + (target instanceof Player || target.isCustomNameVisible() ? 0.55 : 0.24));
        at.setYaw(0);
        at.setPitch(0);
        return at;
    }

    private void spawn(Tracked target, Set<Player> wanted) {
        target.at = anchor(target.owner);
        var label = renderer.text(target.scope, target.at, Component.empty(),
                PacketDisplayRenderer.Audience.explicit(wanted).observing(target.owner, false));
        if (!label.alive()) return;
        label.settings(PacketDisplayRenderer.Settings.defaults().billboard(Display.Billboard.CENTER)
                .brightness(15, 15).teleportDuration(2).viewRange(1.6f).culling(2.8f, .8f)
                .textStyle(0xA50E1416, (byte) 255, false, false, 256));
        label.transform(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(.54f), new Quaternionf()), 0);
        target.label = label;
    }

    void close() {
        HandlerList.unregisterAll(this);
        changes.clear();
        replaced.forEach(Tracked::close);
        replaced.clear();
        targets.values().forEach(Tracked::close);
        targets.clear();
        scope.close();
    }
}
