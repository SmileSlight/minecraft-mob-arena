package dev.mobarena.wardrobe;

import dev.mobarena.combat.api.scope.LifecycleScope;
import dev.mobarena.platform.display.PacketDisplayRenderer;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A group of vanilla block displays with one rigid rotation per animated part. */
final class RenderRig extends OutfitView {
    private record Piece(OutfitModel.Voxel voxel, PacketDisplayRenderer.Handle display) {}
    private record Limb(OutfitModel.Part part, List<Piece> pieces) {}

    private final PacketDisplayRenderer.Handle bounds;
    private double lastWidth = -1, lastHeight = -1;
    private final List<Limb> limbs = new ArrayList<>();

    RenderRig(PacketDisplayRenderer renderer, LifecycleScope scope, Player owner, OutfitModel model, Location origin, long tick) {
        super(renderer, scope, owner, origin);
        try {
            for (OutfitModel.Part part : model.parts()) {
                List<Piece> pieces = new ArrayList<>();
                limbs.add(new Limb(part, pieces));
                Quaternionf rotation = rotation(part.motion(), tick);
                for (OutfitModel.Voxel voxel : part.voxels()) {
                    var display = renderer.block(scope, origin, voxel.block(), audience());
                    if (!display.alive()) throw new IllegalStateException("Custom outfit display budget exhausted");
                    displays.add(display);
                    display.settings(PacketDisplayRenderer.Settings.defaults().brightness(-1, -1)
                            .viewRange(1.6f).culling(0, 0).teleportDuration(2));
                    display.transform(transform(part.pivot(), voxel, rotation), 2);
                    pieces.add(new Piece(voxel, display));
                }
            }
            Location axisAligned = origin.clone();
            axisAligned.setYaw(0);
            bounds = renderer.block(scope, axisAligned, org.bukkit.Material.GLASS.createBlockData(), audience());
            if (!bounds.alive()) throw new IllegalStateException("Outfit bounds display budget exhausted");
            displays.add(bounds);
            bounds.settings(PacketDisplayRenderer.Settings.defaults().brightness(-1, -1)
                    .viewRange(1.6f).culling(0, 0).teleportDuration(2));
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
                var display = piece.display();
                if (moved) display.move(anchor);
                if (animate) {
                    display.transform(transform(part.pivot(), piece.voxel(), rotation), 2);
                }
            }
        }
        if (width != lastWidth || height != lastHeight) {
            bounds.transform(new Transformation(new Vector3f((float)(-width/2), 0, (float)(-width/2)),
                    new Quaternionf(), new Vector3f((float)width, (float)height, (float)width), new Quaternionf()), 2);
            lastWidth = width;
            lastHeight = height;
        }
        if (moved) {
            Location axisAligned = anchor.clone();
            axisAligned.setYaw(0);
            bounds.move(axisAligned);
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
