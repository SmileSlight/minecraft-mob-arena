package dev.mobarena.platform.display;

import dev.mobarena.combat.api.Registration;
import dev.mobarena.combat.api.scope.LifecycleScope;
import dev.mobarena.combat.api.vfx.ModelRenderer;
import dev.mobarena.combat.api.vfx.VfxCue;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** One platform-owned renderer; all representations are packets, never Bukkit entities. */
public final class PacketDisplayRenderer implements ModelRenderer, AutoCloseable {
    public enum Kind { ITEM, BLOCK, TEXT }
    private static final int DISPLAY_LIMIT = 4096, VIEWER_LIMIT = 512, PACKETS_PER_TICK = 8192;

    public static final class Audience {
        final Set<UUID> explicit;
        final UUID owner;
        final boolean includeOwner;
        final double radius;
        final boolean respectInvisibility;

        private Audience(Set<UUID> explicit, UUID owner, boolean includeOwner, double radius) {
            this(explicit, owner, includeOwner, radius, true);
        }

        private Audience(Set<UUID> explicit, UUID owner, boolean includeOwner, double radius, boolean respectInvisibility) {
            if (!Double.isFinite(radius) || radius <= 0 || radius > 48)
                throw new IllegalArgumentException("Display audience radius must be in (0,48]");
            this.explicit = explicit == null ? null : Set.copyOf(explicit);
            this.owner = owner;
            this.includeOwner = includeOwner;
            this.radius = radius;
            this.respectInvisibility = respectInvisibility;
        }

        public static Audience privateTo(Player player) {
            return new Audience(Set.of(player.getUniqueId()), null, true, 48);
        }

        public static Audience explicit(Collection<? extends Player> players) {
            Set<UUID> ids = new HashSet<>();
            for (Player player : players) ids.add(player.getUniqueId());
            return new Audience(ids, null, true, 48);
        }

        public static Audience nearby(Entity owner, boolean includeOwner, double radius) {
            return new Audience(null, owner == null ? null : owner.getUniqueId(), includeOwner, radius);
        }

        public Audience observing(Entity entity, boolean includeSelf) {
            return new Audience(explicit, entity == null ? null : entity.getUniqueId(), includeSelf, radius, respectInvisibility);
        }

        public Audience respectInvisibility(boolean value) {
            return new Audience(explicit, owner, includeOwner, radius, value);
        }
    }

    public static final class Settings {
        Display.Billboard billboard = Display.Billboard.FIXED;
        int blockLight = 13, skyLight = 13, teleportTicks = 2;
        float viewRange = 1, width = 2, height = 2;
        ItemDisplay.ItemDisplayTransform itemTransform = ItemDisplay.ItemDisplayTransform.NONE;
        int lineWidth = 160, background;
        byte opacity = (byte) 255;
        boolean shadowed, seeThrough;

        public static Settings defaults() { return new Settings(); }
        public Settings billboard(Display.Billboard value) { billboard = Objects.requireNonNull(value); return this; }
        public Settings brightness(int block, int sky) {
            if (block < -1 || sky < -1 || block > 15 || sky > 15 || (block < 0) != (sky < 0))
                throw new IllegalArgumentException("Invalid display light");
            blockLight = block; skyLight = sky; return this;
        }
        public Settings teleportDuration(int ticks) {
            if (ticks < 0 || ticks > 59) throw new IllegalArgumentException("Invalid teleport interpolation duration");
            teleportTicks = ticks; return this;
        }
        public Settings culling(float x, float y) {
            if (!Float.isFinite(x) || !Float.isFinite(y) || x < 0 || y < 0 || x > 128 || y > 128)
                throw new IllegalArgumentException("Invalid display culling extent");
            width = x; height = y; return this;
        }
        public Settings viewRange(float range) {
            if (!Float.isFinite(range) || range <= 0 || range > 8) throw new IllegalArgumentException("Invalid view range");
            viewRange = range; return this;
        }
        public Settings itemTransform(ItemDisplay.ItemDisplayTransform value) {
            itemTransform = Objects.requireNonNull(value); return this;
        }
        public Settings textStyle(int argb, byte alpha, boolean shadow, boolean through, int pixels) {
            if (pixels < 1 || pixels > 2048) throw new IllegalArgumentException("Invalid text line width");
            background = argb; opacity = alpha; shadowed = shadow; seeThrough = through; lineWidth = pixels;
            return this;
        }
        Settings copy() {
            var out = new Settings();
            out.billboard = billboard; out.blockLight = blockLight; out.skyLight = skyLight;
            out.teleportTicks = teleportTicks; out.viewRange = viewRange; out.width = width; out.height = height;
            out.itemTransform = itemTransform; out.lineWidth = lineWidth; out.background = background;
            out.opacity = opacity; out.shadowed = shadowed; out.seeThrough = seeThrough;
            return out;
        }
        @Override public boolean equals(Object object) {
            if (!(object instanceof Settings other)) return false;
            return billboard == other.billboard && blockLight == other.blockLight && skyLight == other.skyLight
                    && teleportTicks == other.teleportTicks && viewRange == other.viewRange && width == other.width
                    && height == other.height && itemTransform == other.itemTransform && lineWidth == other.lineWidth
                    && background == other.background && opacity == other.opacity && shadowed == other.shadowed
                    && seeThrough == other.seeThrough;
        }
        @Override public int hashCode() {
            return Objects.hash(billboard, blockLight, skyLight, teleportTicks, viewRange, width, height,
                    itemTransform, lineWidth, background, opacity, shadowed, seeThrough);
        }
    }

    public record Stats(int handles, int observerEdges, long spawned, long destroyed,
                        long moved, long metadata, long dropped, long failed, int worldEntityAllocations) {}

    public record Sound(String key, float volume, float pitch) {
        public Sound {
            if (key == null || key.isBlank() || !Float.isFinite(volume) || !Float.isFinite(pitch)
                    || volume < 0 || volume > 4 || pitch < .5f || pitch > 2)
                throw new IllegalArgumentException("Invalid sound profile");
        }
    }

    private static final class Shown {
        final Player viewer;
        DisplaySnapshot metadata, position;
        long revision;
        Shown(Player viewer, DisplaySnapshot snapshot, long revision) {
            this.viewer = viewer; metadata = position = snapshot; this.revision = revision;
        }
    }

    public final class Handle implements AutoCloseable {
        private final int id;
        private final UUID uuid = UUID.randomUUID();
        private final Kind kind;
        private final String scopeId;
        private final Map<UUID, Shown> shown = new HashMap<>();
        private final Set<Player> wanted = new HashSet<>();
        private Location at;
        private Object content;
        private Transformation pose = identity();
        private Settings settings = Settings.defaults();
        private int interpolation;
        private long revision = 1, expiry = Long.MAX_VALUE;
        private Audience audience;
        private boolean removed, enabled = true, audienceDirty = true;
        private Registration ownership;

        private Handle() {
            id = 0; kind = Kind.ITEM; scopeId = ""; removed = true;
            audience = new Audience(Set.of(), null, true, 48);
        }

        private Handle(LifecycleScope scope, Location at, Kind kind, Object content, Audience audience) {
            this.id = transport.nextEntityId();
            this.scopeId = scope.id();
            this.at = location(at);
            this.kind = kind;
            this.content = content;
            this.audience = Objects.requireNonNull(audience);
            liveHandles++;
            pending.add(this);
            ownership = scope.onClose(this);
        }

        public boolean alive() { return !removed && !closed; }
        public Kind kind() { return kind; }
        public int entityId() { return id; }
        public void move(Location target) {
            guard.run();
            if (!alive()) return;
            Location next = location(target);
            if (at.getWorld() != next.getWorld()) audienceDirty = true;
            at = next;
        }
        public void transform(Transformation value, int ticks) {
            guard.run();
            if (!alive()) return;
            if (ticks < 0 || ticks > 1200) throw new IllegalArgumentException("Invalid transformation interpolation duration");
            Transformation next = transformation(value);
            if (interpolation != ticks || !pose.equals(next)) {
                pose = next; interpolation = ticks; revision++;
            }
        }
        public void item(ItemStack value) { replace(Kind.ITEM, Objects.requireNonNull(value)); }
        public void block(BlockData value) { replace(Kind.BLOCK, Objects.requireNonNull(value)); }
        public void text(Component value) { replace(Kind.TEXT, Objects.requireNonNull(value)); }
        private void replace(Kind expected, Object value) {
            guard.run();
            if (!alive()) return;
            if (kind != expected) throw new IllegalStateException("Display content type cannot change");
            if (!content.equals(value)) {
                content = ownedContent(kind, value); revision++;
            }
        }
        public void settings(Settings value) {
            guard.run();
            if (alive() && !settings.equals(value)) { settings = value.copy(); revision++; }
        }
        public void viewers(Collection<? extends Player> viewers) {
            guard.run();
            if (!alive()) return;
            audience = Audience.explicit(viewers);
            audienceDirty = true;
        }
        public void audience(Audience value) {
            guard.run();
            if (!alive()) return;
            audience = Objects.requireNonNull(value); audienceDirty = true;
        }
        public Set<Player> viewers() {
            guard.run();
            Set<Player> result = new HashSet<>();
            for (Shown pair : shown.values()) result.add(pair.viewer);
            return Set.copyOf(result);
        }
        public void visible(boolean value) {
            guard.run();
            if (alive() && enabled != value) { enabled = value; audienceDirty = true; }
        }
        public void expiresAt(long tick) { guard.run(); expiry = tick; }
        private DisplaySnapshot snapshot() {
            return new DisplaySnapshot(id, uuid, kind, at, content, pose, interpolation, settings);
        }
        @Override public void close() {
            guard.run();
            if (removed) return;
            removed = true;
            liveHandles--;
            if (!flushing) destroyPairs(this);
            if (ownership != null) { Registration registration = ownership; ownership = null; registration.close(); }
        }
    }

    private final DisplayTransport transport;
    private final ViewerIndex viewers;
    private final Runnable guard;
    private final Consumer<RuntimeException> failure;
    private final Map<Integer, Handle> active = new LinkedHashMap<>();
    private final List<Handle> pending = new ArrayList<>();
    private final Set<UUID> concealed = new HashSet<>();
    private final Map<UUID, Integer> viewerCounts = new HashMap<>();
    private final List<Integer> removed = new ArrayList<>();
    private final CuePresentation cues;
    private final Handle empty;
    private long now, spawned, destroyed, moved, metadata, dropped, failed;
    private int budget, liveHandles;
    private boolean closed, flushing;

    public PacketDisplayRenderer(JavaPlugin plugin) {
        this(new DisplayPacketCodec(), new ViewerIndex(), () -> {
            if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("Display mutation requires the server main thread");
        }, error -> plugin.getLogger().log(Level.SEVERE, "Virtual display transport failed", error));
    }

    PacketDisplayRenderer(DisplayTransport transport, ViewerIndex viewers, Runnable guard,
                          Consumer<RuntimeException> failure) {
        this.transport = transport; this.viewers = viewers; this.guard = guard; this.failure = failure;
        cues = new CuePresentation(this);
        empty = new Handle();
    }

    public Handle item(LifecycleScope scope, Location at, ItemStack content, Audience audience) {
        return create(scope, at, Kind.ITEM, content, audience);
    }
    public Handle block(LifecycleScope scope, Location at, BlockData content, Audience audience) {
        return create(scope, at, Kind.BLOCK, content, audience);
    }
    public Handle text(LifecycleScope scope, Location at, Component content, Audience audience) {
        return create(scope, at, Kind.TEXT, content, audience);
    }
    private Handle create(LifecycleScope scope, Location at, Kind kind, Object content, Audience audience) {
        guard.run();
        if (closed || scope.closed() || liveHandles >= DISPLAY_LIMIT) {
            dropped++;
            return empty;
        }
        return new Handle(scope, at, kind, ownedContent(kind, Objects.requireNonNull(content)), audience);
    }

    public void concealed(UUID owner, boolean value) {
        guard.run();
        if (value) concealed.add(owner); else concealed.remove(owner);
        for (Handle handle : active.values()) if (owner.equals(handle.audience.owner)) handle.audienceDirty = true;
    }

    @Override public Registration emit(VfxCue cue, LifecycleScope scope) {
        guard.run();
        if (closed) return Registration.EMPTY;
        return cues.emit(cue, scope);
    }

    @Override public void clearScope(String scopeId) {
        guard.run();
        for (Handle handle : List.copyOf(active.values())) if (handle.scopeId.equals(scopeId)) handle.close();
        for (Handle handle : List.copyOf(pending)) if (handle.scopeId.equals(scopeId)) handle.close();
        cues.clearScope(scopeId);
    }

    @Override public void tick(long tick) {
        guard.run();
        if (closed) return;
        if (flushing) throw new IllegalStateException("Virtual display flush cannot be reentered");
        now = tick;
        budget = PACKETS_PER_TICK;
        viewers.rebuild(tick);
        cues.tick(tick);
        if (closed) return;
        for (Handle handle : pending) if (handle.alive()) active.put(handle.id, handle);
        pending.clear();
        removed.clear();
        flushing = true;
        try {
            for (Handle handle : active.values()) {
                if (closed) break;
                if (!handle.alive() || now >= handle.expiry) {
                    handle.close(); continue;
                }
                if (!handle.enabled) handle.wanted.clear();
                else if (handle.audienceDirty || tick % 4 == 0) {
                    handle.audienceDirty = false;
                    viewers.collect(handle.audience, handle.at, handle.wanted, concealed);
                }
                flush(handle);
            }
        } finally {
            try {
                // A transport callback may synchronously close a scope or the whole renderer.
                for (Handle handle : active.values()) if (handle.removed || closed) {
                    destroyPairs(handle);
                    removed.add(handle.id);
                }
                for (int id : removed) active.remove(id);
                if (closed) dispose();
            } finally {
                flushing = false;
            }
        }
    }

    private void flush(Handle handle) {
        DisplaySnapshot snapshot = handle.snapshot();
        long snapshotRevision = handle.revision;
        var pairs = handle.shown.values().iterator();
        while (pairs.hasNext()) {
            Shown pair = pairs.next();
            if (pair.position.at().getWorld() == handle.at.getWorld() && handle.wanted.contains(pair.viewer)
                    && viewers.allowed(handle.audience, handle.at, pair.viewer, concealed)) continue;
            pairs.remove();
            reduce(pair.viewer.getUniqueId());
            destroy(pair.viewer, handle.id);
        }
        if (!handle.alive()) return;
        for (Player viewer : handle.wanted) {
            if (!handle.alive()) return;
            UUID id = viewer.getUniqueId();
            Shown pair = handle.shown.get(id);
            if (!current(handle, viewer, snapshot)) {
                if (pair != null) unshow(handle, id, pair);
                continue;
            }
            if (pair != null && pair.viewer != viewer) {
                unshow(handle, id, pair); pair = null;
            }
            try {
                if (pair == null) {
                    if (budget < 2 || viewerCounts.getOrDefault(id, 0) >= VIEWER_LIMIT) { dropped++; continue; }
                    transport.spawn(viewer, snapshot);
                    spawned++; budget--;
                    if (!current(handle, viewer, snapshot)) { destroy(viewer, handle.id); continue; }
                    transport.metadata(viewer, snapshot, null);
                    metadata++; budget--;
                    if (!current(handle, viewer, snapshot)) { destroy(viewer, handle.id); continue; }
                    handle.shown.put(id, new Shown(viewer, snapshot, snapshotRevision));
                    viewerCounts.merge(id, 1, Integer::sum);
                } else {
                    if (pair.revision != snapshotRevision && budget > 0) {
                        transport.metadata(viewer, snapshot, pair.metadata);
                        metadata++; budget--; pair.metadata = snapshot; pair.revision = snapshotRevision;
                    }
                    if (!current(handle, viewer, snapshot)) { unshow(handle, id, pair); continue; }
                    if (!pair.position.at().equals(snapshot.at()) && budget > 0 && (now % 2 == 0 || handle.audienceDirty)) {
                        transport.move(viewer, snapshot);
                        moved++; budget--; pair.position = snapshot;
                        if (!current(handle, viewer, snapshot)) unshow(handle, id, pair);
                    }
                }
            } catch (RuntimeException error) {
                failed++; failure.accept(error);
                destroy(viewer, handle.id);
                handle.close();
                return;
            }
        }
    }

    private boolean current(Handle handle, Player viewer, DisplaySnapshot snapshot) {
        return handle.alive() && handle.enabled && handle.at.getWorld() == snapshot.at().getWorld()
                && viewer.getWorld() == snapshot.at().getWorld()
                && viewers.allowed(handle.audience, handle.at, viewer, concealed);
    }

    private void unshow(Handle handle, UUID viewer, Shown pair) {
        if (!handle.shown.remove(viewer, pair)) return;
        reduce(viewer);
        destroy(pair.viewer, handle.id);
    }

    private void reduce(UUID viewer) {
        int next = viewerCounts.getOrDefault(viewer, 1) - 1;
        if (next <= 0) viewerCounts.remove(viewer); else viewerCounts.put(viewer, next);
    }
    private void destroy(Player viewer, int id) {
        if (!viewer.isOnline()) return;
        try { transport.destroy(viewer, id); destroyed++; }
        catch (RuntimeException error) { failed++; failure.accept(error); }
    }
    private void destroyPairs(Handle handle) {
        Shown[] pairs = handle.shown.values().toArray(Shown[]::new);
        handle.shown.clear();
        handle.wanted.clear();
        for (Shown pair : pairs) {
            reduce(pair.viewer.getUniqueId());
            destroy(pair.viewer, handle.id);
        }
    }

    public Stats stats() {
        int edges = 0;
        for (int count : viewerCounts.values()) edges += count;
        return new Stats(liveHandles, edges, spawned, destroyed, moved, metadata, dropped, failed, 0);
    }
    public long now() { return now; }
    World world(UUID id) { return viewers.world(id); }
    Entity entity(UUID id) { return viewers.entity(id); }

    void sound(Location at, String key, float volume, float pitch, Audience audience) {
        Set<Player> heard = observers(at, audience);
        for (Player viewer : heard) viewer.playSound(at, key, org.bukkit.SoundCategory.PLAYERS, volume, pitch);
    }
    public Set<Player> observers(Location at, Audience audience) {
        guard.run();
        Set<Player> result = new HashSet<>();
        if (closed) return result;
        viewers.rebuild(now);
        viewers.collect(audience, location(at), result, concealed);
        return result;
    }
    public void registerSounds(String appearanceKey, Map<VfxCue.Phase, Sound> profile) {
        guard.run();
        cues.registerSounds(appearanceKey, profile);
    }
    public void playSound(Location at, String key, float volume, float pitch, Audience audience) {
        guard.run();
        if (closed || key == null || key.isBlank() || !Float.isFinite(volume) || !Float.isFinite(pitch)) return;
        sound(location(at), key, Math.clamp(volume, 0, 4), Math.clamp(pitch, .5f, 2f), audience);
    }

    static Transformation identity() {
        return new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(1), new Quaternionf());
    }
    private static Transformation transformation(Transformation value) {
        Objects.requireNonNull(value);
        var translation = new Vector3f(value.getTranslation());
        var scale = new Vector3f(value.getScale());
        var left = new Quaternionf(value.getLeftRotation());
        var right = new Quaternionf(value.getRightRotation());
        if (!translation.isFinite() || !scale.isFinite() || !left.isFinite() || !right.isFinite()
                || scale.x < 0 || scale.y < 0 || scale.z < 0 || scale.x > 128 || scale.y > 128 || scale.z > 128)
            throw new IllegalArgumentException("Invalid display transformation");
        return new Transformation(translation, left, scale, right);
    }
    private static Location location(Location value) {
        Objects.requireNonNull(value);
        if (value.getWorld() == null || !Double.isFinite(value.getX()) || !Double.isFinite(value.getY())
                || !Double.isFinite(value.getZ()) || !Float.isFinite(value.getYaw()) || !Float.isFinite(value.getPitch()))
            throw new IllegalArgumentException("Invalid display location");
        if (Math.abs(value.getX()) > 30_000_000 || Math.abs(value.getY()) > 30_000_000 || Math.abs(value.getZ()) > 30_000_000)
            throw new IllegalArgumentException("Display position exceeds the vanilla world boundary");
        return value.clone();
    }
    private static Object ownedContent(Kind kind, Object content) {
        return switch (kind) {
            case ITEM -> ((ItemStack) content).clone();
            case BLOCK -> ((BlockData) content).clone();
            case TEXT -> (Component) content;
        };
    }

    @Override public void close() {
        guard.run();
        if (closed) return;
        closed = true;
        cues.close();
        for (Handle handle : List.copyOf(active.values())) handle.close();
        for (Handle handle : List.copyOf(pending)) handle.close();
        if (!flushing) dispose();
    }

    private void dispose() {
        for (Handle handle : active.values()) destroyPairs(handle);
        for (Handle handle : pending) destroyPairs(handle);
        active.clear(); pending.clear(); viewerCounts.clear(); concealed.clear(); viewers.close();
    }
}
