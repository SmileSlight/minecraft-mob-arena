package dev.mobarena.wardrobe;

import io.papermc.paper.event.player.PlayerTrackEntityEvent;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerHideEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

public final class RenderEngine implements Listener {
    private static final int PREVIEW_TICKS = 200;
    private final MobWardrobePlugin plugin;
    private final NamespacedKey marker;
    private final Map<UUID, Avatar> avatars = new HashMap<>();
    private final Map<UUID, Preview> previews = new HashMap<>();
    private final RenderMask mask;
    private final BukkitTask task;
    private long tick;

    private static final class Avatar {
        final Player owner;
        final int entityId;
        final OutfitModel model;
        RenderRig rig;

        Avatar(Player owner, OutfitModel model) {
            this.owner = owner;
            this.entityId = owner.getEntityId();
            this.model = model;
        }

        void removeRig() {
            if (rig != null) rig.remove();
            rig = null;
        }
    }

    private record Preview(Player owner, Location origin, long expires, RenderRig rig) {}

    public RenderEngine(MobWardrobePlugin plugin) {
        this.plugin = plugin;
        this.marker = new NamespacedKey(plugin, "costume_display");
        this.mask = new RenderMask(plugin);
        for (World world : Bukkit.getWorlds()) {
            world.getEntitiesByClass(BlockDisplay.class).forEach(this::removeOrphan);
        }
        Bukkit.getPluginManager().registerEvents(this, plugin);
        this.task = Bukkit.getScheduler().runTaskTimer(plugin, this::update, 1L, 1L);
    }

    public void show(Player owner, OutfitModel model) {
        Avatar previous = avatars.get(owner.getUniqueId());
        if (previous != null && previous.entityId == owner.getEntityId() && previous.model == model) return;
        if (previous != null) {
            previous.removeRig();
            if (previous.entityId != owner.getEntityId()) mask.deactivate(previous.entityId, null);
        }
        Avatar avatar = new Avatar(owner, model);
        avatars.put(owner.getUniqueId(), avatar);
        try {
            drawAvatar(avatar);
        } catch (RuntimeException failure) {
            clear(owner);
            throw failure;
        }
    }

    public void clear(Player owner) {
        stopPreview(owner);
        Avatar avatar = avatars.remove(owner.getUniqueId());
        if (avatar == null) return;
        avatar.removeRig();
        mask.deactivate(avatar.entityId, owner);
    }

    /** Vanilla doesn't report the F5 camera mode. Keep the owner's real first-person view and
     * show a private animated copy four blocks ahead for ten seconds instead. */
    public void preview(Player viewer, OutfitModel model) {
        stopPreview(viewer);
        Location anchor = viewer.getLocation();
        anchor.setPitch(0);
        anchor.add(anchor.getDirection().multiply(4));
        anchor.setYaw(anchor.getYaw() + 180);
        RenderRig rig = new RenderRig(plugin, marker, model, anchor, tick);
        previews.put(viewer.getUniqueId(), new Preview(viewer, anchor, tick + PREVIEW_TICKS, rig));
        rig.setViewers(Set.of(viewer));
    }

    private void stopPreview(Player owner) {
        Preview previous = previews.remove(owner.getUniqueId());
        if (previous != null) previous.rig.remove();
    }

    private void update() {
        tick++;
        for (Avatar avatar : List.copyOf(avatars.values())) {
            Player owner = avatar.owner;
            if (!owner.isOnline() || owner.isDead()) {
                clear(owner);
                continue;
            }
            try {
                if (avatar.entityId != owner.getEntityId()) show(owner, avatar.model);
                else drawAvatar(avatar);
            } catch (RuntimeException failure) {
                clear(owner);
                plugin.getLogger().log(Level.SEVERE, "停止渲染模型 " + avatar.model.id(), failure);
            }
        }
        Iterator<Preview> entries = previews.values().iterator();
        while (entries.hasNext()) {
            Preview preview = entries.next();
            Player owner = preview.owner;
            if (!owner.isOnline() || owner.isDead() || tick >= preview.expires
                    || !owner.getWorld().equals(preview.origin.getWorld())
                    || owner.getLocation().distanceSquared(preview.origin) > 32 * 32
                    || !preview.rig.isValidAt(preview.origin)) {
                preview.rig.remove();
                entries.remove();
            } else {
                preview.rig.update(preview.origin, tick);
            }
        }
    }

    private void drawAvatar(Avatar avatar) {
        Player owner = avatar.owner;
        if (owner.isInvisible() || owner.getGameMode() == GameMode.SPECTATOR) {
            avatar.removeRig();
            mask.setViewers(owner, Set.of());
            return;
        }
        Set<Player> viewers = new HashSet<>();
        for (Player viewer : owner.getTrackedBy()) {
            if (!viewer.equals(owner) && viewer.canSee(owner)) viewers.add(viewer);
        }
        if (viewers.isEmpty()) {
            avatar.removeRig();
            mask.setViewers(owner, Set.of());
            return;
        }
        Location anchor = owner.getLocation();
        anchor.setPitch(0);
        anchor.setYaw(owner.getBodyYaw());
        if (avatar.rig == null || !avatar.rig.isValidAt(anchor)) {
            avatar.removeRig();
            avatar.rig = new RenderRig(plugin, marker, avatar.model, anchor, tick);
        }
        avatar.rig.update(anchor, tick);
        avatar.rig.setViewers(viewers);
        // Some servers track players farther away than displays. Keep a visible real player
        // for an observer until their client is actually sent the replacement entities.
        viewers.retainAll(avatar.rig.trackingViewers());
        mask.setViewers(owner, viewers);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTrack(PlayerTrackEntityEvent event) {
        if (!(event.getEntity() instanceof Player owner) || !avatars.containsKey(owner.getUniqueId())) return;
        Player viewer = event.getPlayer();
        // A spawn packet may omit metadata index 0 when all vanilla flags are zero.
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (avatars.containsKey(owner.getUniqueId()) && viewer.isOnline() && owner.isOnline()
                    && owner.getTrackedBy().contains(viewer)) mask.refresh(viewer, owner);
        });
    }

    @EventHandler
    public void onHide(PlayerHideEntityEvent event) {
        if (!(event.getEntity() instanceof Player owner)) return;
        Avatar avatar = avatars.get(owner.getUniqueId());
        if (avatar != null && avatar.rig != null) avatar.rig.hideFrom(event.getPlayer());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        Player owner = event.getPlayer();
        stopPreview(owner);
        Avatar avatar = avatars.get(owner.getUniqueId());
        if (avatar != null) avatar.removeRig();
    }

    @EventHandler
    public void onViewerQuit(PlayerQuitEvent event) {
        for (Avatar avatar : avatars.values()) {
            if (avatar.rig != null) avatar.rig.hideFrom(event.getPlayer());
        }
    }

    @EventHandler
    public void onEntitiesLoaded(EntitiesLoadEvent event) {
        for (Entity entity : event.getEntities()) {
            if (entity instanceof BlockDisplay display) removeOrphan(display);
        }
    }

    private void removeOrphan(BlockDisplay display) {
        if (!display.getPersistentDataContainer().has(marker, PersistentDataType.BYTE)) return;
        for (Avatar avatar : avatars.values()) {
            if (avatar.rig != null && avatar.rig.contains(display)) return;
        }
        for (Preview preview : previews.values()) {
            if (preview.rig.contains(display)) return;
        }
        display.remove();
    }

    public void close() {
        task.cancel();
        HandlerList.unregisterAll(this);
        for (Preview preview : previews.values()) preview.rig.remove();
        previews.clear();
        for (Avatar avatar : avatars.values()) {
            avatar.removeRig();
            mask.deactivate(avatar.entityId, avatar.owner);
        }
        avatars.clear();
        mask.close();
    }
}
