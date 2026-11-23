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
        EDGE("edge_1"), EDGE4("edge_4"), EDGE12("edge_12"), EDGE32("edge_32"),
        ARROW("arrow_1"), ARROW4("arrow_4"), ARROW12("arrow_12"), ARROW32("arrow_32"),
        HIT("hit", Material.POLISHED_ANDESITE), MISS("miss", Material.TERRACOTTA),
        CIRCLE("circle"), FINE_CIRCLE("fine_circle"), CELL("cell");
        final ItemStack packed;
        final ItemStack vanilla;

        Brush(String path) {
            this(path, Material.LIGHT_GRAY_CONCRETE);
        }

        Brush(String path, Material material) {
            vanilla = new ItemStack(material);
            packed = vanilla.clone();
            packed.editMeta(meta -> meta.setItemModel(new NamespacedKey("mobarena", "aim/" + path)));
        }
    }

    private static final Display.Brightness GUIDE_LIGHT = new Display.Brightness(12, 12);
    private static final Quaternionf IDENTITY = new Quaternionf();
    private static final Vector3f UNIT = new Vector3f(1);
    private static final Vector3f DOT = new Vector3f(.18f);
    private static final Vector3f ZERO = new Vector3f();
    private final MobCorePlugin plugin;
    private final Player viewer;
    private final List<Piece> pieces = new ArrayList<>();
    private Location eye;
    private int used;
    private boolean packed;

    // Own the last values sent. CraftDisplay getters reconstruct a Bukkit item or decompose a
    // matrix, even on the many frames where the marker has not changed.
    private static final class Piece {
        final ItemDisplay display;
        Location at;
        ItemStack brush;
        Quaternionf rotation;
        Vector3f size;

        Piece(ItemDisplay display, Location at, ItemStack brush, Quaternionf rotation, Vector3f size) {
            this.display = display;
            this.at = at;
            this.brush = brush;
            this.rotation = rotation;
            this.size = size;
        }
    }

    AimOverlay(MobCorePlugin plugin, Player viewer) {
        this.plugin = plugin;
        this.viewer = viewer;
    }

    void begin(boolean hasPack) {
        used = 0;
        packed = hasPack;
        eye = viewer.getEyeLocation();
    }

    void finish() {
        while (pieces.size() > used) pieces.removeLast().display.remove();
    }

    @Override
    public void close() {
        used = 0;
        finish();
    }

    void trace(Location from, Location to) {
        stroke(from, to, true);
    }

    void edge(Location from, Location to) {
        stroke(from, to, false);
    }

    private void stroke(Location from, Location to, boolean arrow) {
        var direction = new Vector3f((float) (to.getX() - from.getX()),
                (float) (to.getY() - from.getY()), (float) (to.getZ() - from.getZ()));
        float length = direction.length();
        if (length < .012f) return;
        Location middle = new Location(from.getWorld(), (from.getX() + to.getX()) * .5,
                (from.getY() + to.getY()) * .5, (from.getZ() + to.getZ()) * .5);
        direction.normalize();
        // Start eye traces just beyond the camera, so the crosshair remains unobstructed.
        if (from.distanceSquared(eye) < .02) {
            if (length <= .65f) return;
            middle.add(direction.x * .325, direction.y * .325, direction.z * .325);
            length -= .65f;
        }
        var rotation = new Quaternionf().rotationTo(0, 0, 1, direction.x, direction.y, direction.z);
        if (packed) {
            Brush brush;
            if (length < 1.4) brush = arrow ? Brush.ARROW : Brush.EDGE;
            else if (length < 4.5) brush = arrow ? Brush.ARROW4 : Brush.EDGE4;
            else if (length < 14) brush = arrow ? Brush.ARROW12 : Brush.EDGE12;
            else brush = arrow ? Brush.ARROW32 : Brush.EDGE32;
            piece(middle, brush, rotation, new Vector3f(.045f, .045f, length));
        } else {
            int dashes = Math.clamp(Math.round(length), 1, arrow ? 12 : 4);
            float pitch = length / dashes;
            for (int i = 0; i < dashes; i++) {
                float offset = pitch * (i + .5f) - length / 2;
                Location center = middle.clone().add(direction.x * offset, direction.y * offset,
                        direction.z * offset);
                piece(center, Brush.EDGE, rotation, new Vector3f(.045f, .045f, pitch * .62f));
            }
            if (arrow && length >= .4) {
                // Give even a vertical shot an arrowhead using the line's local coordinate frame.
                for (int side : new int[] {-1, 1}) {
                    Vector3f tip = rotation.transform(new Vector3f(side * .10f, 0, -.18f));
                    Location wing = to.clone().add(tip.x, tip.y, tip.z);
                    edge(wing, to);
                }
            }
        }
    }

    void point(Location center, boolean valid) {
        piece(center, valid ? Brush.HIT : Brush.MISS, IDENTITY, DOT);
    }

    void circle(Location origin, double radius, double lift) {
        if (radius <= 0) return;
        Location center = origin.clone().add(0, lift, 0);
        if (packed) {
            float diameter = (float) (2 * radius);
            piece(center, radius > 3 ? Brush.FINE_CIRCLE : Brush.CIRCLE,
                    IDENTITY, new Vector3f(diameter, 1, diameter));
        } else {
            // Each dash is a chord with both endpoints on the true circumference.
            float length = (float) (2 * radius * Math.sin(.16));
            double middleRadius = radius * Math.cos(.16);
            for (int i = 0; i < 12; i++) {
                double angle = i * Math.PI / 6;
                Location at = center.clone().add(Math.sin(angle) * middleRadius, 0, Math.cos(angle) * middleRadius);
                piece(at, Brush.EDGE, new Quaternionf().rotationY((float) angle + (float) Math.PI / 2),
                        new Vector3f(.045f, .045f, length));
            }
        }
    }

    void wallCell(Location corner) {
        if (packed) {
            piece(corner.clone().add(.5, .5, .5), Brush.CELL, IDENTITY, UNIT);
        } else {
            // Leave a small gap at each corner of the block's twelve edges.
            for (int side = 0; side <= 1; side++) {
                for (int other = 0; other <= 1; other++) {
                    edge(corner.clone().add(0, side, other), corner.clone().add(1, side, other));
                    edge(corner.clone().add(side, 0, other), corner.clone().add(side, 1, other));
                    edge(corner.clone().add(side, other, 0), corner.clone().add(side, other, 1));
                }
            }
        }
    }

    private void piece(Location at, Brush brush, Quaternionf rotation, Vector3f size) {
        // Do not cause an unloaded chunk to be generated for a visual aid.
        if (used >= 128 || at.getWorld() != viewer.getWorld()
                || !at.getWorld().isChunkLoaded(at.getBlockX() >> 4, at.getBlockZ() >> 4)) return;
        Piece current = used < pieces.size() ? pieces.get(used) : null;
        ItemStack item = packed ? brush.packed : brush.vanilla;
        if (current == null || !current.display.isValid() || current.at.getWorld() != at.getWorld()) {
            if (current != null) current.display.remove();
            Location position = neutralPosition(at);
            ItemDisplay display = at.getWorld().spawn(position, ItemDisplay.class, entity -> {
                // Set this before tracking starts: no public spawn packet, even for one tick.
                entity.setVisibleByDefault(false);
                entity.setPersistent(false);
                entity.setInvulnerable(true);
                entity.setBrightness(GUIDE_LIGHT);
                entity.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                entity.setItemStack(item);
                entity.setTransformation(new Transformation(ZERO, rotation, size, IDENTITY));
            });
            current = new Piece(display, position, item, rotation, size);
            if (used == pieces.size()) pieces.add(current);
            else pieces.set(used, current);
            viewer.showEntity(plugin, display);
        } else {
            if (current.at.distanceSquared(at) > .000001) {
                Location position = neutralPosition(at);
                if (current.display.teleport(position)) current.at = position;
            }
            if (current.brush != item) {
                current.display.setItemStack(item);
                current.brush = item;
            }
            if (!current.rotation.equals(rotation) || !current.size.equals(size)) {
                current.display.setTransformation(new Transformation(ZERO, rotation, size, IDENTITY));
                current.rotation = rotation;
                current.size = size;
            }
        }
        used++;
    }

    private static Location neutralPosition(Location at) {
        return new Location(at.getWorld(), at.getX(), at.getY(), at.getZ());
    }
}
