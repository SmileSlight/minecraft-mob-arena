package dev.mobarena.wardrobe;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A group of vanilla block displays with one rigid rotation per animated part. */
final class RenderRig extends OutfitView {
    private record Piece(OutfitModel.Voxel voxel, BlockDisplay display) {}
    private record Limb(OutfitModel.Part part, List<Piece> pieces) {}

    private final BlockDisplay bounds;
    private double lastWidth = -1, lastHeight = -1;
    private final List<Limb> limbs = new ArrayList<>();

    RenderRig(NamespacedKey marker, OutfitModel model, Location origin, long tick) {
        super(origin);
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
                    displays.add(display);
                    pieces.add(new Piece(voxel, display));
                }
            }
            Location axisAligned = origin.clone();
            axisAligned.setYaw(0);
            bounds = origin.getWorld().spawn(axisAligned, BlockDisplay.class, e -> {
                e.setVisibleByDefault(false);
                e.setPersistent(false);
                e.setGravity(false);
                e.setInvulnerable(true);
                e.setBlock(org.bukkit.Material.GLASS.createBlockData());
                e.setTeleportDuration(2);
                e.getPersistentDataContainer().set(marker, PersistentDataType.BYTE, (byte) 1);
            });
            displays.add(bounds);
        } catch (RuntimeException failure) {
            remove();
            throw failure;
        }
    }

    @Override void update(Location anchor, long tick, double width, double height) {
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
        if (width != lastWidth || height != lastHeight) {
            bounds.setTransformation(new Transformation(new Vector3f((float)(-width/2), 0, (float)(-width/2)),
                    new Quaternionf(), new Vector3f((float)width, (float)height, (float)width), new Quaternionf()));
            lastWidth = width;
            lastHeight = height;
        }
        if (moved) {
            Location axisAligned = anchor.clone();
            axisAligned.setYaw(0);
            bounds.teleport(axisAligned);
        }
        if (moved) origin = anchor.clone();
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
