package dev.mobarena.platform.display;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

final class ViewerIndex {
    private static final int CELL = 32;
    private final Supplier<? extends Collection<? extends Player>> online;
    private final Function<UUID, Player> player;
    private final Function<UUID, Entity> entity;
    private final Function<UUID, World> world;
    private final Map<UUID, Map<Long, ArrayList<Player>>> worlds = new HashMap<>();
    private long built = Long.MIN_VALUE;

    ViewerIndex() {
        this(Bukkit::getOnlinePlayers, Bukkit::getPlayer, Bukkit::getEntity, Bukkit::getWorld);
    }

    ViewerIndex(Supplier<? extends Collection<? extends Player>> online,
                Function<UUID, Player> player, Function<UUID, Entity> entity) {
        this(online, player, entity, id -> {
            for (Player viewer : online.get()) if (viewer.getWorld().getUID().equals(id)) return viewer.getWorld();
            return null;
        });
    }

    ViewerIndex(Supplier<? extends Collection<? extends Player>> online,
                Function<UUID, Player> player, Function<UUID, Entity> entity, Function<UUID, World> world) {
        this.online = online;
        this.player = player;
        this.entity = entity;
        this.world = world;
    }

    void rebuild(long tick) {
        if (built != Long.MIN_VALUE && tick >= built && tick - built < 4) return;
        worlds.clear();
        for (Player viewer : online.get()) {
            if (!viewer.isOnline()) continue;
            Location at = viewer.getLocation();
            worlds.computeIfAbsent(at.getWorld().getUID(), ignored -> new HashMap<>())
                    .computeIfAbsent(cell(at.getX(), at.getZ()), ignored -> new ArrayList<>()).add(viewer);
        }
        built = tick;
    }

    private static long cell(double x, double z) {
        return key((int) Math.floor(x / CELL), (int) Math.floor(z / CELL));
    }

    private static long key(int x, int z) {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }

    Entity owner(PacketDisplayRenderer.Audience audience) {
        return audience.owner == null ? null : entity.apply(audience.owner);
    }

    Entity entity(UUID id) { return entity.apply(id); }
    World world(UUID id) { return world.apply(id); }

    void collect(PacketDisplayRenderer.Audience audience, Location at, Set<Player> result,
                 Set<UUID> concealed) {
        result.clear();
        if (audience.explicit != null) {
            for (UUID id : audience.explicit) {
                Player viewer = player.apply(id);
                if (allowed(audience, at, viewer, concealed)) result.add(viewer);
            }
            return;
        }
        var cells = worlds.get(at.getWorld().getUID());
        if (cells == null) return;
        int minX = (int) Math.floor((at.getX() - audience.radius) / CELL);
        int maxX = (int) Math.floor((at.getX() + audience.radius) / CELL);
        int minZ = (int) Math.floor((at.getZ() - audience.radius) / CELL);
        int maxZ = (int) Math.floor((at.getZ() + audience.radius) / CELL);
        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) {
            var viewers = cells.get(key(x, z));
            if (viewers == null) continue;
            for (Player viewer : viewers) if (allowed(audience, at, viewer, concealed)) result.add(viewer);
        }
    }

    boolean allowed(PacketDisplayRenderer.Audience audience, Location at, Player viewer,
                    Set<UUID> concealed) {
        if (viewer == null || !viewer.isOnline() || at.getWorld() == null
                || viewer.getWorld() != at.getWorld()
                || viewer.getLocation().distanceSquared(at) > audience.radius * audience.radius) return false;
        if (audience.explicit != null && !audience.explicit.contains(viewer.getUniqueId())) return false;
        if (audience.owner == null) return true;
        if (audience.owner.equals(viewer.getUniqueId())) return audience.includeOwner;
        Entity owner = owner(audience);
        return owner != null && owner.isValid() && owner.getWorld() == at.getWorld() && !owner.isDead()
                && !concealed.contains(audience.owner) && viewer.canSee(owner)
                && (!audience.respectInvisibility || !(owner instanceof LivingEntity living) || !living.isInvisible());
    }

    void close() {
        worlds.clear();
    }
}
