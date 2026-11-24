package dev.mobarena.core;

import io.papermc.paper.event.player.PlayerTrackEntityEvent;
import io.papermc.paper.event.player.PlayerUntrackEntityEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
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

/** One non-persistent label per observed mob, using Paper's existing entity tracking pairs. */
final class OverheadHealth implements Listener {
    private static final int SEGMENTS = 12;
    private static final TextColor FILL = TextColor.color(0x54E49F);
    private static final TextColor EMPTY = TextColor.color(0x454F53);
    private final MobCorePlugin plugin;
    private final Map<UUID, Tracked> targets = new HashMap<>();
    // Paper raises tracking events inside ChunkMap.newTrackerTick. Never change entity visibility
    // or remove/spawn a display while Paper is iterating that collection.
    private final ArrayDeque<Runnable> changes = new ArrayDeque<>();
    private final ArrayList<Tracked> replaced = new ArrayList<>();

    private static final class Tracked {
        final LivingEntity owner;
        final Set<Player> tracking = new HashSet<>();
        final Set<Player> visible = new HashSet<>();
        TextDisplay label;
        int fill = -1;

        Tracked(LivingEntity owner) {
            this.owner = owner;
        }

        void clearLabel() {
            if (label != null) label.remove();
            label = null;
            fill = -1;
            visible.clear();
        }
    }

    OverheadHealth(MobCorePlugin plugin) {
        this.plugin = plugin;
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
            target = new Tracked(living);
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
        replaced.forEach(Tracked::clearLabel);
        replaced.clear();
        targets.values().removeIf(target -> {
            var living = target.owner;
            if (target.tracking.isEmpty() || !living.isValid()) {
                target.clearLabel();
                return true;
            }
            if (target.label != null && (!target.label.isValid() || target.label.getWorld() != living.getWorld()))
                target.clearLabel();
            if (living.isDead() || living.isInvisible() || (living instanceof Player p
                    && (p.getGameMode() == GameMode.SPECTATOR || plugin.engine().isConcealed(p)))) {
                target.clearLabel();
                return false;
            }
            // This loop runs on the HUD scheduler with the complete desired observer set.
            target.visible.removeIf(viewer -> {
                if (target.tracking.contains(viewer) && canObserve(viewer, living)) return false;
                if (viewer.isOnline() && target.label != null) viewer.hideEntity(plugin, target.label);
                return true;
            });
            for (var viewer : target.tracking) {
                if (!target.visible.contains(viewer) && canObserve(viewer, living)) {
                    if (target.label == null) target.label = spawn(living);
                    viewer.showEntity(plugin, target.label);
                    target.visible.add(viewer);
                }
            }
            if (target.visible.isEmpty()) target.clearLabel();
            else refreshLabel(target);
            return false;
        });
    }

    private static boolean canObserve(Player viewer, LivingEntity living) {
        return viewer.isOnline() && viewer.getWorld() == living.getWorld() && viewer.canSee(living);
    }

    private static void refreshLabel(Tracked target) {
        LivingEntity living = target.owner;
        Location next = anchor(living);
        if (target.label.getLocation().distanceSquared(next) > 0.0004) target.label.teleport(next);
        var max = living.getAttribute(Attribute.MAX_HEALTH);
        int filled = max == null || max.getValue() <= 0 ? 0 :
                Math.clamp((int) Math.ceil(SEGMENTS * living.getHealth() / max.getValue()), 0, SEGMENTS);
        if (filled != target.fill) {
            target.fill = filled;
            target.label.text(Component.text("▰".repeat(filled), FILL)
                    .append(Component.text("▰".repeat(SEGMENTS - filled), EMPTY)));
        }
    }

    private static Location anchor(LivingEntity target) {
        Location at = target.getLocation();
        at.setY(target.getBoundingBox().getMaxY() + (target instanceof Player || target.isCustomNameVisible() ? 0.55 : 0.24));
        at.setYaw(0);
        at.setPitch(0);
        return at;
    }

    private TextDisplay spawn(LivingEntity living) {
        return living.getWorld().spawn(anchor(living), TextDisplay.class, display -> {
            display.setVisibleByDefault(false);
            display.setPersistent(false);
            display.setGravity(false);
            display.setInvulnerable(true);
            display.setBillboard(Display.Billboard.CENTER);
            display.setSeeThrough(false);
            display.setShadowed(false);
            display.setBackgroundColor(Color.fromARGB(165, 14, 20, 22));
            display.setBrightness(new Display.Brightness(15, 15));
            display.setTeleportDuration(2);
            display.setViewRange(8);
            display.setDisplayWidth(1.6f);
            display.setDisplayHeight(0.4f);
            var transform = display.getTransformation();
            transform.getScale().set(0.54f);
            display.setTransformation(transform);
        });
    }

    void close() {
        HandlerList.unregisterAll(this);
        changes.clear();
        replaced.forEach(Tracked::clearLabel);
        replaced.clear();
        targets.values().forEach(Tracked::clearLabel);
        targets.clear();
    }
}
