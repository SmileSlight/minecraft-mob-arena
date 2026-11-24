package dev.mobarena.wardrobe;

import dev.mobarena.combat.api.Registration;
import dev.mobarena.combat.api.scope.LifecycleScope;
import dev.mobarena.combat.api.tick.TickPhase;
import dev.mobarena.platform.MobPlatformPlugin;
import dev.mobarena.platform.display.PacketDisplayRenderer;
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
import org.bukkit.entity.Display;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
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

public final class RenderEngine implements Listener {
    private static final int PREVIEW_TICKS = 200;
    private final MobWardrobePlugin plugin;
    private final MobPlatformPlugin platform;
    private final PacketDisplayRenderer renderer;
    private final LifecycleScope scope;
    private final NamespacedKey marker;
    private final Map<UUID, Avatar> avatars = new HashMap<>();
    private final Map<UUID, Preview> previews = new HashMap<>();
    private record CombatVisibility(boolean concealed, boolean revealed) {}
    private final Map<UUID, CombatVisibility> combatVisibility = new HashMap<>();
    private final RenderMask mask;
    private final Registration task;
    private static final UUID PACK_ID = UUID.fromString("07299f6b-110b-4c50-8f66-46bfa01c04ac");
    private static final NamespacedKey LOCAL_PACK = new NamespacedKey("mobcore", "local-skill-pack");
    private final Set<UUID> packedPlayers = new HashSet<>();
    private long tick;
    private long rigSequence;
    private boolean closed;

    private static final class Avatar {
        final Player owner;
        final int entityId;
        final OutfitModel model;
        OutfitView rig, packed;

        Avatar(Player owner, OutfitModel model) {
            this.owner = owner;
            this.entityId = owner.getEntityId();
            this.model = model;
        }

        void removeRig() {
            if (rig != null) rig.remove();
            if (packed != null) packed.remove();
            packed = null;
            rig = null;
        }
    }

    private record Preview(Player owner, Location origin, long expires, OutfitView rig) {}

    public RenderEngine(MobWardrobePlugin plugin) {
        this.plugin = plugin;
        platform = MobPlatformPlugin.require(plugin);
        renderer = platform.displays();
        scope = platform.scope("wardrobe");
        this.marker = new NamespacedKey(plugin, "costume_display");
        this.mask = new RenderMask(plugin);
        for (World world : Bukkit.getWorlds()) {
            world.getEntitiesByClass(Display.class).forEach(this::removeOrphan);
        }
        Bukkit.getPluginManager().registerEvents(this, plugin);
        task = platform.ticker().register(TickPhase.PRESENTATION, "wardrobe/render", this::update, scope);
        scope.onClose(this::close);
    }

    public void show(Player owner, OutfitModel model) {
        platform.guard().check();
        if (closed) return;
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
        combatVisibility.remove(owner.getUniqueId());
        mask.setConcealed(owner, false);
        Avatar avatar = avatars.remove(owner.getUniqueId());
        if (avatar == null) return;
        avatar.removeRig();
        mask.deactivate(avatar.entityId, owner);
    }

    public void setCombatVisibility(Player owner, boolean concealed, boolean revealed) {
        var next = new CombatVisibility(concealed, revealed);
        var previous = combatVisibility.get(owner.getUniqueId());
        if (next.equals(previous) || previous == null && !concealed && !revealed) return;
        if (!concealed && !revealed) combatVisibility.remove(owner.getUniqueId());
        else combatVisibility.put(owner.getUniqueId(), next);
        mask.setConcealed(owner, concealed && !revealed);
        Avatar avatar = avatars.get(owner.getUniqueId());
        if (avatar != null && owner.isOnline() && !owner.isDead()) drawAvatar(avatar);
    }

    /** Vanilla doesn't report the F5 camera mode. Keep the owner's real first-person view and
     * show a private animated copy four blocks ahead for ten seconds instead. */
    public void preview(Player viewer, OutfitModel model) {
        platform.guard().check();
        if (closed) return;
        stopPreview(viewer);
        Location anchor = viewer.getLocation();
        anchor.setPitch(0);
        anchor.add(anchor.getDirection().multiply(4));
        anchor.setYaw(anchor.getYaw() + 180);
        OutfitView rig = createRig(viewer, model, model.packagedCostume() && packed(viewer), anchor);
        rig.update(anchor, tick, .6, 1.8);
        previews.put(viewer.getUniqueId(), new Preview(viewer, anchor, tick + PREVIEW_TICKS, rig));
        rig.setViewers(Set.of(viewer), true);
    }

    private void stopPreview(Player owner) {
        Preview previous = previews.remove(owner.getUniqueId());
        if (previous != null) previous.rig.remove();
    }

    private void update(long now) {
        if (closed) return;
        tick = now;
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
                preview.rig.update(preview.origin, tick, .6, 1.8);
            }
        }
    }

    private void drawAvatar(Avatar avatar) {
        Player owner = avatar.owner;
        var visibility = combatVisibility.get(owner.getUniqueId());
        boolean revealed = visibility != null && visibility.revealed();
        boolean concealed = visibility != null && visibility.concealed() && !revealed;
        if (concealed || owner.isInvisible() && !revealed || owner.getGameMode() == GameMode.SPECTATOR) {
            avatar.removeRig();
            mask.setViewers(owner, Set.of());
            return;
        }
        Set<Player> original = new HashSet<>(), textured = new HashSet<>();
        for (Player viewer : owner.getTrackedBy()) {
            if (viewer == owner || !viewer.isOnline() || viewer.getWorld() != owner.getWorld()
                    || !viewer.canSee(owner) || viewer.getLocation().distanceSquared(owner.getLocation()) > 48 * 48) continue;
            (avatar.model.packagedCostume() && packed(viewer) ? textured : original).add(viewer);
        }
        Location anchor = owner.getLocation();
        anchor.setPitch(0);
        anchor.setYaw(owner.getBodyYaw());
        var box = owner.getBoundingBox();
        avatar.rig = draw(owner, avatar.rig, avatar.model, original, false, !revealed, anchor, box.getWidthX(), box.getHeight());
        avatar.packed = draw(owner, avatar.packed, avatar.model, textured, true, !revealed, anchor, box.getWidthX(), box.getHeight());
        original.addAll(textured);
        mask.setViewers(owner, original);
    }

    private OutfitView draw(Player owner, OutfitView rig, OutfitModel model, Set<Player> observers, boolean textured,
                            boolean respectNativeInvisibility,
                            Location anchor, double width, double height) {
        if (observers.isEmpty()) {
            if (rig != null) rig.remove();
            return null;
        }
        if (rig == null || !rig.isValidAt(anchor)) {
            if (rig != null) rig.remove();
            rig = createRig(owner, model, textured, anchor);
        }
        rig.update(anchor, tick, width, height);
        rig.setViewers(observers, respectNativeInvisibility);
        // Hide the native body only after every virtual piece has actually reached the viewer.
        observers.retainAll(rig.trackingViewers());
        return rig;
    }

    private OutfitView createRig(Player owner, OutfitModel model, boolean textured, Location anchor) {
        var rigScope = scope.child("rig-" + owner.getUniqueId() + "-" + ++rigSequence);
        return textured ? new CostumeRig(renderer, rigScope, owner, model.id(), anchor)
                : new RenderRig(renderer, rigScope, owner, model, anchor, tick);
    }

    private boolean packed(Player p) {
        return packedPlayers.contains(p.getUniqueId()) || p.getPersistentDataContainer().has(LOCAL_PACK, PersistentDataType.BYTE);
    }

    @EventHandler
    public void packStatus(PlayerResourcePackStatusEvent e) {
        if (!PACK_ID.equals(e.getID())) return;
        if (e.getStatus() == PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED)
            packedPlayers.add(e.getPlayer().getUniqueId());
        else packedPlayers.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTrack(PlayerTrackEntityEvent event) {
        if (!(event.getEntity() instanceof Player owner)
                || !avatars.containsKey(owner.getUniqueId()) && !combatVisibility.containsKey(owner.getUniqueId())) return;
        Player viewer = event.getPlayer();
        // A spawn packet may omit metadata index 0 when all vanilla flags are zero.
        platform.ticker().afterTicks(1, scope, () -> {
            if ((avatars.containsKey(owner.getUniqueId()) || combatVisibility.containsKey(owner.getUniqueId()))
                    && viewer.isOnline() && owner.isOnline()
                    && owner.getTrackedBy().contains(viewer)) mask.refresh(viewer, owner);
        });
    }

    @EventHandler
    public void onHide(PlayerHideEntityEvent event) {
        if (!(event.getEntity() instanceof Player owner)) return;
        Avatar avatar = avatars.get(owner.getUniqueId());
        if (avatar == null) return;
        if (avatar.rig != null) avatar.rig.hideFrom(event.getPlayer());
        if (avatar.packed != null) avatar.packed.hideFrom(event.getPlayer());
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
        packedPlayers.remove(event.getPlayer().getUniqueId());
        for (Avatar avatar : avatars.values()) {
            if (avatar.rig != null) avatar.rig.hideFrom(event.getPlayer());
            if (avatar.packed != null) avatar.packed.hideFrom(event.getPlayer());
        }
        clear(event.getPlayer());
    }

    @EventHandler
    public void onEntitiesLoaded(EntitiesLoadEvent event) {
        for (Entity entity : event.getEntities()) {
            if (entity instanceof Display display) removeOrphan(display);
        }
    }

    private void removeOrphan(Display display) {
        if (!display.getPersistentDataContainer().has(marker, PersistentDataType.BYTE)) return;
        // Only legacy, marker-owned world entities need migration cleanup. New rigs have none.
        display.remove();
    }

    public void close() {
        platform.guard().check();
        if (closed) return;
        closed = true;
        task.close();
        HandlerList.unregisterAll(this);
        for (Preview preview : previews.values()) preview.rig.remove();
        previews.clear();
        for (Avatar avatar : avatars.values()) {
            avatar.removeRig();
            mask.deactivate(avatar.entityId, avatar.owner);
        }
        avatars.clear();
        for (Player owner : Bukkit.getOnlinePlayers()) mask.setConcealed(owner, false);
        combatVisibility.clear();
        mask.close();
        scope.close();
    }
}
