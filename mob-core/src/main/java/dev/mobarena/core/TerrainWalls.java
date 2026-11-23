package dev.mobarena.core;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;

import java.util.*;

/**
 * Real, short-lived cover. Undo information is stored in the same saved chunk as the placed block.
 */
final class TerrainWalls implements Listener {
    private record Cell(Material before, Material placed, long expires, UUID caster, long wall) {}

    private long nextWall;
    private long nextExpiry = Long.MAX_VALUE;

    private static final int MAX_CELLS = 384;
    private final Map<Block, Cell> cells = new HashMap<>();
    private final NamespacedKey undo;

    TerrainWalls(MobCorePlugin plugin) {
        undo = new NamespacedKey(plugin, "temporary_cover_v1");
        for (World world : Bukkit.getWorlds())
            for (Chunk chunk : world.getLoadedChunks()) recover(chunk);
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    List<BlockState> plan(Player player) {
        if (cells.size() + 6 > MAX_CELLS) return List.of();
        long owned =
                cells.values().stream()
                        .filter(c -> c.caster().equals(player.getUniqueId()))
                        .count();
        if (owned >= 24) return List.of();
        var world = player.getWorld();
        Location feet = player.getLocation();
        int y = feet.getBlockY();
        if (y <= world.getMinHeight() || y + 1 >= world.getMaxHeight()) return List.of();
        // Round to one horizontal cardinal direction; the wall is perpendicular to it.
        int facing = Math.floorMod(Math.round(feet.getYaw() / 90f), 4);
        int dx =
                switch (facing) {
                    case 1 -> -1;
                    case 3 -> 1;
                    default -> 0;
                };
        int dz =
                switch (facing) {
                    case 0 -> 1;
                    case 2 -> -1;
                    default -> 0;
                };
        for (int step = 1; step < 3; step++) {
            int x = feet.getBlockX() + step * dx, z = feet.getBlockZ() + step * dz;
            if (!world.isChunkLoaded(x >> 4, z >> 4) || !world.getBlockAt(x, y + 1, z).isPassable())
                return List.of();
        }
        List<BlockState> original = new ArrayList<>();
        for (int side = -1; side <= 1; side++) {
            int x = feet.getBlockX() + 3 * dx + side * dz,
                    z = feet.getBlockZ() + 3 * dz - side * dx;
            if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
            Block low = world.getBlockAt(x, y, z), high = low.getRelative(BlockFace.UP);
            if (!canBuildAt(player, low) || !low.getRelative(BlockFace.DOWN).getType().isSolid())
                continue;
            if (!low.getType().isAir()
                    || !high.getType().isAir()
                    || cells.containsKey(low)
                    || cells.containsKey(high)) continue;
            var bounds = new BoundingBox(x, y, z, x + 1, y + 2, z + 1);
            if (!world.getNearbyEntities(bounds, entity -> entity instanceof LivingEntity)
                    .isEmpty()) continue;
            original.add(low.getState());
            original.add(high.getState());
        }
        return owned + original.size() > 24 ? List.of() : original;
    }

    Location place(Player player, String blockId, int duration, long tick) {
        Material material = Material.matchMaterial(blockId);
        if (!allowed(material)) return null;
        List<BlockState> original = plan(player);
        if (original.isEmpty()) return null;
        Set<Chunk> chunks = new HashSet<>();
        long wall = ++nextWall;
        for (BlockState state : original) {
            Block b = state.getBlock();
            cells.put(
                    b, new Cell(state.getType(), material, tick + duration, player.getUniqueId(), wall));
            chunks.add(b.getChunk());
        }
        // Record the pre-image before changing the world, including during the build-permission
        // event.
        boolean granted = false;
        try {
            chunks.forEach(this::journal);
            for (BlockState before : original) before.getBlock().setType(material, false);
            var place =
                    new BlockMultiPlaceEvent(
                            original,
                            original.getFirst().getBlock().getRelative(BlockFace.DOWN),
                            new ItemStack(material),
                            player,
                            true,
                            EquipmentSlot.HAND);
            Bukkit.getPluginManager().callEvent(place);
            granted = !place.isCancelled() && place.canBuild();
            if (granted) nextExpiry = Math.min(nextExpiry, tick + duration);
            if (!granted) return null;
            var first = original.getFirst();
            var last = original.getLast();
            return new Location(player.getWorld(), (first.getX() + last.getX() + 1) * .5,
                    first.getY(), (first.getZ() + last.getZ() + 1) * .5);
        } finally {
            if (!granted) for (BlockState before : original) remove(before.getBlock());
            chunks.forEach(this::journal);
        }
    }

    private static boolean allowed(Material material) {
        return material == Material.PRISMARINE
                || material == Material.DARK_PRISMARINE
                || material == Material.OBSIDIAN
                || material == Material.PACKED_ICE;
    }

    private static boolean canBuildAt(Player owner, Block block) {
        World world = block.getWorld();
        if (!world.getWorldBorder().isInside(block.getLocation().add(.5, 0, .5))) return false;
        int radius = Bukkit.getSpawnRadius();
        if (radius <= 0
                || owner.isOp()
                || Bukkit.getOperators().isEmpty()
                || !Bukkit.getWorlds().getFirst().equals(world)) return true;
        Location spawn = world.getSpawnLocation();
        return Math.max(
                        Math.abs(spawn.getBlockX() - block.getX()),
                        Math.abs(spawn.getBlockZ() - block.getZ()))
                > radius;
    }

    void tick(long now) {
        if (now < nextExpiry) return;
        clearIf((block, cell) -> cell.expires() <= now);
        nextExpiry = Long.MAX_VALUE;
        for (Cell cell : cells.values()) nextExpiry = Math.min(nextExpiry, cell.expires());
    }

    Location breakEnemyWall(Player player) {
        var hit = player.getTargetBlockExact(4, org.bukkit.FluidCollisionMode.NEVER);
        Cell first = hit == null ? null : cells.get(hit);
        if (first == null || first.placed() != hit.getType() || first.caster().equals(player.getUniqueId())) return null;
        Player owner = Bukkit.getPlayer(first.caster());
        var team = player.getScoreboard().getEntityTeam(player);
        if (owner == null || (team != null && team.hasEntity(owner))) return null;
        clearIf((block, c) -> c.wall() == first.wall());
        return hit.getLocation().add(.5, 0, .5);
    }

    void clear(UUID caster) {
        clearIf((block, cell) -> cell.caster().equals(caster));
    }

    void reset() {
        clearIf((block, cell) -> true);
    }

    private void clearIf(java.util.function.BiPredicate<Block, Cell> predicate) {
        Set<Chunk> dirty = new HashSet<>();
        for (Block b : List.copyOf(cells.keySet())) {
            if (predicate.test(b, cells.get(b))
                    && b.getWorld().isChunkLoaded(b.getX() >> 4, b.getZ() >> 4)) {
                dirty.add(b.getChunk());
                remove(b);
            }
        }
        dirty.forEach(this::journal);
    }

    private void remove(Block b) {
        Cell c = cells.remove(b);
        // An external edit wins; only restore a block still identical to our material.
        if (c != null && b.getType() == c.placed()) b.setType(c.before(), false);
    }

    private static boolean belongs(Block block, Chunk chunk) {
        return block.getWorld().equals(chunk.getWorld())
                && (block.getX() >> 4) == chunk.getX()
                && (block.getZ() >> 4) == chunk.getZ();
    }

    private void journal(Chunk chunk) {
        StringBuilder data = new StringBuilder();
        cells.forEach(
                (b, c) -> {
                    if (belongs(b, chunk))
                        data.append(b.getX() & 15)
                                .append(',')
                                .append(b.getY())
                                .append(',')
                                .append(b.getZ() & 15)
                                .append(',')
                                .append(c.before().name())
                                .append(',')
                                .append(c.placed().name())
                                .append('\n');
                });
        if (data.isEmpty()) chunk.getPersistentDataContainer().remove(undo);
        else
            chunk.getPersistentDataContainer()
                    .set(undo, PersistentDataType.STRING, data.toString());
    }

    private void recover(Chunk chunk) {
        String text = chunk.getPersistentDataContainer().get(undo, PersistentDataType.STRING);
        if (text == null) return;
        for (String row : text.split("\n")) {
            String[] f = row.split(",");
            if (f.length != 5) continue;
            try {
                int x = Integer.parseInt(f[0]),
                        y = Integer.parseInt(f[1]),
                        z = Integer.parseInt(f[2]);
                Material before = Material.matchMaterial(f[3]),
                        placed = Material.matchMaterial(f[4]);
                if (x < 0
                        || x > 15
                        || z < 0
                        || z > 15
                        || y < chunk.getWorld().getMinHeight()
                        || y >= chunk.getWorld().getMaxHeight()) continue;
                if (before == null || !before.isAir() || !allowed(placed)) continue;
                Block b = chunk.getBlock(x, y, z);
                if (!cells.containsKey(b) && b.getType() == placed) b.setType(before, false);
            } catch (NumberFormatException malformed) {
                /* Ignore records from a malformed chunk. */
            }
        }
        journal(chunk);
    }

    @EventHandler
    public void chunkLoaded(ChunkLoadEvent e) {
        recover(e.getChunk());
    }

    @EventHandler
    public void chunkUnloaded(ChunkUnloadEvent e) {
        Chunk chunk = e.getChunk();
        if (cells.keySet().stream().noneMatch(block -> belongs(block, chunk))) return;
        for (Block b : List.copyOf(cells.keySet())) if (belongs(b, chunk)) remove(b);
        journal(chunk);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void breakBlock(BlockBreakEvent e) {
        if (cells.containsKey(e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void entityChange(EntityChangeBlockEvent e) {
        if (cells.containsKey(e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void explosion(EntityExplodeEvent e) {
        e.blockList().removeIf(cells::containsKey);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void explosion(BlockExplodeEvent e) {
        e.blockList().removeIf(cells::containsKey);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void extend(BlockPistonExtendEvent e) {
        if (e.getBlocks().stream().anyMatch(cells::containsKey)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void retract(BlockPistonRetractEvent e) {
        if (e.getBlocks().stream().anyMatch(cells::containsKey)) e.setCancelled(true);
    }
}
