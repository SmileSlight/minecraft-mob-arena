package dev.mobarena.fullmod.match;

import com.google.gson.Gson;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.zip.GZIPInputStream;
import net.minecraft.world.phys.Vec3;

/** Immutable 225-square Blender bake. All coordinates here are relative to the room centre. */
public final class VoxelTerrain {
    private static final int WIDTH = MatchMap.HALF * 2 + 1, STRIDE = 6;
    private record Base(int[] nexus, int[][] guards, int[] fountain, int[] shop, int[][] inhibitor, int[][][] tower) {}
    private record Plan(String key, Base[] bases, int[][][] routes, String[][] camps, int[][] river,
                        int[][] brushes, String[] palette) {}
    private final Plan plan;
    private final byte[] cells;

    private VoxelTerrain(String key, String resource) {
        String file = "/data/mobarena/maps/" + resource + ".vox.gz";
        try (var input = new DataInputStream(new GZIPInputStream(
                Objects.requireNonNull(VoxelTerrain.class.getResourceAsStream(file), file)))) {
            if (input.readInt() != 0x4d415031) throw new IOException("Unsupported voxel map format");
            int size = input.readInt();
            if (size <= 0 || size > 65536) throw new IOException("Invalid map header");
            plan = new Gson().fromJson(new String(input.readNBytes(size), StandardCharsets.UTF_8), Plan.class);
            if (!key.equals(plan.key) || plan.bases.length != 2 || plan.routes.length != 3)
                throw new IOException("Inconsistent map " + key);
            cells = new byte[WIDTH * WIDTH * STRIDE];
            input.readFully(cells);
            if (input.read() != -1) throw new IOException("Unexpected bytes at end of " + key);
            for (int i = 0; i < cells.length; i += STRIDE) {
                int high = cells[i], low = cells[i + 1];
                if (high != -128 && (low < -20 || high > 15 || low >= high)
                        || Byte.toUnsignedInt(cells[i+3]) > plan.brushes.length
                        || Byte.toUnsignedInt(cells[i+4]) >= plan.palette.length)
                    throw new IOException("Bad map column " + (i / STRIDE));
            }
        } catch (IOException error) {
            throw new IllegalStateException("Cannot load " + file, error);
        }
    }

    // The archive still has its original key; only the file name changed.
    private static final class RiftV6 { static final VoxelTerrain DATA = new VoxelTerrain("rift", "rift_v6"); }
    private static final class Rift { static final VoxelTerrain DATA = new VoxelTerrain("rift", "rift"); }
    private static final class Abyss { static final VoxelTerrain DATA = new VoxelTerrain("abyss", "abyss"); }
    static VoxelTerrain load(int layout) {
        return switch (layout) {
            case 6 -> RiftV6.DATA;
            case 7 -> Abyss.DATA;
            case 8 -> Rift.DATA;
            default -> throw new IllegalArgumentException("Unknown terrain layout " + layout);
        };
    }

    private static int offset(int x, int z) {
        return ((z + MatchMap.HALF) * WIDTH + x + MatchMap.HALF) * STRIDE;
    }
    public int height(int x, int z) { return cells[offset(x,z)]; }
    public int bottom(int x, int z) { return cells[offset(x,z)+1]; }
    public boolean painted(int x, int z) { return (cells[offset(x,z)+2] & 4) != 0; }
    boolean inside(int x, int z) { return (cells[offset(x,z)+2] & 2) != 0; }
    boolean wall(int index) { return (cells[index * STRIDE + 2] & 1) != 0; }
    byte brush(int index) { return cells[index * STRIDE + 3]; }
    public String material(int x,int z) { return plan.palette[Byte.toUnsignedInt(cells[offset(x,z)+4])]; }
    public int formation(int x,int z) { return Byte.toUnsignedInt(cells[offset(x,z)+5]); }

    private static Vec3 at(MatchMap m, int[] p) { return m.at(p[0], p[1]); }
    private static List<Vec3> points(MatchMap m, int[][] path) {
        return Arrays.stream(path).map(cell -> at(m, cell)).toList();
    }
    List<BasinPlan.Base> bases(MatchMap m) {
        return Arrays.stream(plan.bases).map(b -> new BasinPlan.Base(at(m,b.fountain), at(m,b.shop),
                at(m,b.nexus), points(m,b.guards), points(m,b.inhibitor),
                Arrays.stream(b.tower).map(path -> points(m,path)).toList())).toList();
    }
    List<List<Vec3>> routes(MatchMap m) {
        return Arrays.stream(plan.routes).map(path -> points(m, path)).toList();
    }
    List<MatchMap.Camp> camps(MatchMap m) {
        return Arrays.stream(plan.camps).map(row -> new MatchMap.Camp(row[0], row[1],
                Integer.parseInt(row[2]),m.at(Integer.parseInt(row[3]), Integer.parseInt(row[4])))).toList();
    }
    List<MatchMap.Brush> brushes(MatchMap m) {
        return Arrays.stream(plan.brushes).map(b -> new MatchMap.Brush(at(m,b),b[2],b[3])).toList();
    }
    List<Vec3> river(MatchMap m) { return points(m,plan.river); }
    float riverDistance(int x, int z) {
        double best = Double.POSITIVE_INFINITY;
        for (int i=1;i<plan.river.length;i++) {
            int[] from=plan.river[i-1], to=plan.river[i];
            best = Math.min(best, MatchMap.segmentSquared(x,z,from[0],from[1],to[0],to[1]));
        }
        return (float)Math.sqrt(best);
    }
}
