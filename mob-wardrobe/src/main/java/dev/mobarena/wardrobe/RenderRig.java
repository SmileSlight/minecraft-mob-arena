package dev.mobarena.wardrobe;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A group of vanilla block displays with one rigid rotation per animated part. */
final class RenderRig {
    private record Piece(OutfitModel.Voxel voxel, BlockDisplay display) {}
    private record Limb(OutfitModel.Part part, List<Piece> pieces) {}

    private final MobWardrobePlugin plugin;
    private final Set<UUID> viewers = new HashSet<>();
    private final List<Limb> limbs = new ArrayList<>();
    private Location origin;

    RenderRig(MobWardrobePlugin plugin, NamespacedKey marker, OutfitModel model, Location origin, long tick) {
        this.plugin = plugin;
        this.origin = origin.clone();
        try {
            for (OutfitModel.Part part : model.parts()) {
                List<Piece> pieces = new ArrayList<>();
                limbs.add(new Limb(part, pieces));
                Quaternionf rotation = rotation(part.motion(), tick);
                for (OutfitModel.Voxel voxel : part.voxels()) {
                    BlockDisplay display = origin.getWorld().spawn(origin, BlockDisplay.class, entity -> {
                        entity.setVisibleByDefault(false);
                        entity.setPersistent(false);
                        entity.setInvulnerable(true);
                        entity.setGravity(false);
                        entity.setViewRange(8.0f);
                        entity.setTeleportDuration(2);
                        entity.setInterpolationDuration(2);
                        entity.setBlock(voxel.block());
                        entity.setTransformation(transform(part.pivot(), voxel, rotation));
                        entity.getPersistentDataContainer().set(marker, PersistentDataType.BYTE, (byte) 1);
                    });
                    pieces.add(new Piece(voxel, display));
                }
            }
        } catch (RuntimeException failure) {
            remove();
            throw failure;
        }
    }

    boolean isValidAt(Location anchor) {
        if (!origin.getWorld().equals(anchor.getWorld())) return false;
        for (Limb limb : limbs) {
            for (Piece piece : limb.pieces()) {
                if (!piece.display().isValid()) return false;
            }
        }
        return true;
    }

    void update(Location anchor, long tick) {
        boolean moved = tick % 2 == 0 && !origin.equals(anchor);
        for (Limb limb : limbs) {
            OutfitModel.Part part = limb.part();
            boolean animate = part.motion().amplitudeDegrees() != 0 && tick % 2 == 0;
            if (!moved && !animate) continue;
            Quaternionf rotation = animate ? rotation(part.motion(), tick) : null;
            for (Piece piece : limb.pieces()) {
                BlockDisplay display = piece.display();
                if (moved) display.teleport(anchor);
                if (animate) {
                    display.setTransformation(transform(part.pivot(), piece.voxel(), rotation));
                    display.setInterpolationDelay(0);
                }
            }
        }
        if (moved) origin = anchor.clone();
    }

    Set<Player> trackingViewers() {
        // All blocks have the same entity anchor and tracking range.
        return limbs.getFirst().pieces().getFirst().display().getTrackedBy();
    }

    void setViewers(Set<Player> wanted) {
        Set<UUID> ids = new HashSet<>();
        for (Player viewer : wanted) {
            ids.add(viewer.getUniqueId());
            if (viewers.add(viewer.getUniqueId())) changeVisibility(viewer, true);
        }
        Iterator<UUID> current = viewers.iterator();
        while (current.hasNext()) {
            UUID id = current.next();
            if (ids.contains(id)) continue;
            current.remove();
            Player viewer = Bukkit.getPlayer(id);
            if (viewer != null) changeVisibility(viewer, false);
        }
    }

    void hideFrom(Player viewer) {
        if (viewers.remove(viewer.getUniqueId())) changeVisibility(viewer, false);
    }

    private void changeVisibility(Player viewer, boolean visible) {
        for (Limb limb : limbs) {
            for (Piece piece : limb.pieces()) {
                if (visible) viewer.showEntity(plugin, piece.display());
                else viewer.hideEntity(plugin, piece.display());
            }
        }
    }

    boolean contains(BlockDisplay display) {
        for (Limb limb : limbs) {
            for (Piece piece : limb.pieces()) {
                if (piece.display().equals(display)) return true;
            }
        }
        return false;
    }

    void remove() {
        for (Limb limb : limbs) {
            for (Piece piece : limb.pieces()) piece.display().remove();
        }
        limbs.clear();
        viewers.clear();
    }

    private static Quaternionf rotation(OutfitModel.Motion motion, long tick) {
        double phase = 2 * Math.PI * (tick % motion.periodTicks()) / motion.periodTicks()
                + Math.toRadians(motion.phaseDegrees());
        float angle = (float) Math.toRadians(motion.amplitudeDegrees() * Math.sin(phase));
        Vector axis = motion.axis();
        return new Quaternionf().rotationAxis(angle, (float) axis.getX(), (float) axis.getY(), (float) axis.getZ());
    }

    private static Transformation transform(Vector pivot, OutfitModel.Voxel voxel, Quaternionf rotation) {
        Vector3f center = pivot.toVector3f();
        // Each voxel origin is a minimum corner in model coordinates, not relative to its pivot.
        Vector3f offset = voxel.offset().toVector3f().sub(center).rotate(rotation).add(center);
        return new Transformation(offset, rotation, new Vector3f((float) voxel.size()), new Quaternionf());
    }
}
