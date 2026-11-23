package dev.mobarena.wardrobe;

import java.util.List;
import org.bukkit.block.data.BlockData;
import org.bukkit.util.Vector;

/** Pivot and voxel origins are in blocks, relative to the wearer's feet at yaw zero (+Z forward). */
public record OutfitModel(String id, List<Part> parts) {
    public record Part(String name, Vector pivot, Motion motion, List<Voxel> voxels) {}
    public record Voxel(Vector offset, BlockData block, double size) {}
    public record Motion(Vector axis, double amplitudeDegrees, int periodTicks, double phaseDegrees) {}
}
