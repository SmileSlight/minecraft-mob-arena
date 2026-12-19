package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.MatchMap;
import dev.mobarena.fullmod.match.SightMask;
import java.util.BitSet;
import net.minecraft.world.phys.Vec3;

/** Shadow casting across eight octants. Rock ridges stop a ray, each brush has its own interior. */
final class MatchSightField {
    private static final int[][] OCTANTS = {
            {1, 0, 0, 1}, {0, 1, 1, 0}, {0, -1, 1, 0}, {-1, 0, 0, 1},
            {-1, 0, 0, -1}, {0, -1, -1, 0}, {0, 1, -1, 0}, {1, 0, 0, -1}
    };
    private final SightMask.Terrain terrain;
    private final int minX, minZ;
    private final BitSet visible = new BitSet(SightMask.CELLS);
    private final BitSet illuminated = new BitSet(SightMask.CELLS);
    private final BitSet firing = new BitSet(SightMask.CELLS);
    private final BitSet detection = new BitSet(SightMask.CELLS);
    private final BitSet transmitted = new BitSet(SightMask.CELLS);
    private String encoded = "";

    MatchSightField(MatchMap map) {
        terrain = SightMask.terrain(map);
        minX = map.centerX() - MatchMap.HALF;
        minZ = map.centerZ() - MatchMap.HALF;
    }

    void clear() {
        visible.clear();
        illuminated.clear();
        firing.clear();
        detection.clear();
    }

    private int cell(Vec3 at) {
        return SightMask.index((int) Math.floor(at.x) - minX, (int) Math.floor(at.z) - minZ);
    }

    boolean visible(Vec3 at) {
        int index = cell(at);
        return index >= 0 && visible.get(index);
    }

    /** A shot can light its launch cell without exposing another unit sharing the same brush tile. */
    boolean unitVisible(Vec3 at, boolean hasFired) {
        return unitVisible(at, hasFired, false);
    }

    /** A reveal belongs to one unit and never changes the visibility of its cell. */
    boolean unitVisible(Vec3 at, boolean hasFired, boolean marked) {
        int index = cell(at);
        return index >= 0 && (marked || visible.get(index) && (hasFired || !firing.get(index)));
    }

    boolean detected(Vec3 at) {
        int index = cell(at);
        return index >= 0 && detection.get(index);
    }

    void expose(Vec3 at) {
        int index = cell(at);
        if (index >= 0 && illuminated.get(index) && !visible.get(index)) {
            firing.set(index);
            visible.set(index);
        }
    }

    String encoded() {
        if (encoded.isEmpty() || !visible.equals(transmitted)) {
            transmitted.clear();
            transmitted.or(visible);
            encoded = SightMask.encode(visible);
        }
        return encoded;
    }

    void add(Vec3 origin, int radius) { add(origin, radius, false); }

    void add(Vec3 origin, int radius, boolean control) {
        add(origin, radius, control, -1);
    }

    /** See brush within the tower's defended corridor, without granting control-ward detection. */
    void addTower(Vec3 origin, MatchTowerReach tower) {
        add(origin, tower.sight(), false, tower.radius() * tower.radius());
    }

    private void add(Vec3 origin, int radius, boolean control, double brushReachSquared) {
        int index = cell(origin);
        if (index < 0) return;
        int brush = terrain.brush(index);
        light(index, brush, control);
        for (int[] octant : OCTANTS) {
            cast(index % SightMask.WIDTH, index / SightMask.WIDTH, Math.clamp(radius, 1, 48),
                    1, 1, 0, octant, brush, control, brushReachSquared);
        }
    }

    private void light(int index, int sourceBrush, boolean control) {
        illuminated.set(index);
        int brush = terrain.brush(index);
        if (brush < 0 || brush == sourceBrush || control) visible.set(index);
        if (control) detection.set(index);
    }

    private void cast(int cx, int cz, int radius, int row, double start, double end,
                      int[] transform, int sourceBrush, boolean control, double brushReachSquared) {
        if (start < end) return;
        double next = start;
        for (int distance = row; distance <= radius; distance++) {
            boolean blocked = false;
            for (int offset = -distance; offset <= 0; offset++) {
                double left = (offset - .5) / (-distance + .5);
                double right = (offset + .5) / (-distance - .5);
                if (start < right) continue;
                if (end > left) break;
                int index = SightMask.index(cx + offset * transform[0] - distance * transform[1],
                        cz + offset * transform[2] - distance * transform[3]);
                boolean wall = index < 0 || terrain.wall(index);
                int squared = offset * offset + distance * distance;
                if (index >= 0 && squared <= radius * radius) {
                    light(index, sourceBrush, control);
                    if (squared <= brushReachSquared) visible.set(index);
                }
                if (blocked) {
                    if (wall) next = right;
                    else {
                        blocked = false;
                        start = next;
                    }
                } else if (wall && distance < radius) {
                    blocked = true;
                    cast(cx, cz, radius, distance + 1, start, left, transform, sourceBrush, control, brushReachSquared);
                    next = right;
                }
            }
            if (blocked) break;
        }
    }
}
