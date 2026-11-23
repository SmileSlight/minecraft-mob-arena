package dev.mobarena.core;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** Reusable geometry visible exclusively to the player who is currently aiming. */
final class AimOverlay implements AutoCloseable {
    private enum Brush {
        LINE("edge", Material.CYAN_CONCRETE), HIT("hit", Material.SEA_LANTERN),
        MISS("miss", Material.RED_CONCRETE);
        final ItemStack packed;
        final ItemStack vanilla;

        Brush(String path, Material material) {
            vanilla = new ItemStack(material);
            packed = vanilla.clone();
            packed.editMeta(meta -> meta.setItemModel(new NamespacedKey("mobarena", "aim/" + path)));
        }
    }

    private static final Display.Brightness FULL_LIGHT = new Display.Brightness(15, 15);
    private final MobCorePlugin plugin;
    private final Player viewer;
    private final List<ItemDisplay> pieces = new ArrayList<>();
    private int used;
    private boolean packed;

    AimOverlay(MobCorePlugin plugin, Player viewer) {
        this.plugin = plugin;
        this.viewer = viewer;
    }

    void begin(boolean hasPack) {
        used = 0;
        packed = hasPack;
    }

    void finish() {
        while (pieces.size() > used) pieces.removeLast().remove();
    }

    @Override
    public void close() {
        used = 0;
        finish();
    }

    void trace(Location from, Location to) {
        var direction = to.toVector().subtract(from.toVector()).toVector3f();
        float length = direction.length();
        if (length < .012f) return;
        Location middle = from.clone().add(to.toVector()).multiply(.5);
        // Start eye traces just beyond the camera, so the crosshair remains unobstructed.
        if (from.distanceSquared(viewer.getEyeLocation()) < .02) {
            if (length <= .65f) return;
            middle.add(to.toVector().subtract(from.toVector()).normalize().multiply(.325));
            length -= .65f;
        }
        var rotation = new Quaternionf().rotationTo(new Vector3f(0, 0, 1), direction.normalize());
        piece(middle, Brush.LINE, rotation, new Vector3f(.055f, .055f, length));
    }

    void point(Location center, boolean valid) {
        piece(center, valid ? Brush.HIT : Brush.MISS, new Quaternionf(),
                new Vector3f(.24f, .24f, .24f));
    }

    private void piece(Location at, Brush brush, Quaternionf rotation, Vector3f size) {
        // Do not cause an unloaded chunk to be generated for a visual aid.
        if (used >= 128 || at.getWorld() != viewer.getWorld()
                || !at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) return;
        at.setYaw(0);
        at.setPitch(0);
        ItemDisplay display = used < pieces.size() ? pieces.get(used) : null;
        ItemStack item = packed ? brush.packed : brush.vanilla;
        var transform = new Transformation(new Vector3f(), rotation, size, new Quaternionf());
        if (display == null || !display.isValid() || display.getWorld() != at.getWorld()) {
            if (display != null) display.remove();
            display = at.getWorld().spawn(at, ItemDisplay.class, entity -> {
                // Set this before tracking starts: no public spawn packet, even for one tick.
                entity.setVisibleByDefault(false);
                entity.setPersistent(false);
                entity.setInvulnerable(true);
                entity.setBrightness(FULL_LIGHT);
                entity.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                entity.setItemStack(item);
                entity.setTransformation(transform);
            });
            if (used == pieces.size()) pieces.add(display);
            else pieces.set(used, display);
            viewer.showEntity(plugin, display);
        } else {
            if (display.getLocation().distanceSquared(at) > .000001) display.teleport(at);
            if (!item.equals(display.getItemStack())) display.setItemStack(item);
            if (!transform.equals(display.getTransformation())) display.setTransformation(transform);
        }
        used++;
    }
}
