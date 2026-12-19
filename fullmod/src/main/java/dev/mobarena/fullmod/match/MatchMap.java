package dev.mobarena.fullmod.match;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/**
 * The two causeways, central road, river and paired jungle camps of the Shard Basin.
 * Coordinates are block centres. groundY is the top of the walking surface.
 * Sides are blue (0, southwest) and red (1, northeast), lanes top/mid/bottom.
 */
public final class MatchMap {
    public static final int HALF = 112;
    private static final int WIDTH = 2 * HALF + 1;

    public record Camp(String id, String kind, int side, Vec3 pos) {}
    public record Brush(Vec3 center, double radiusX, double radiusZ) {}

    private final int centerX;
    private final int groundY;
    private final int centerZ;
    private final int layout;
    private final VoxelTerrain voxels;
    private final List<BasinPlan.Base> bases;
    private final List<List<Vec3>> routes;
    private final List<Camp> camps;
    private final List<Brush> brushes;

    public MatchMap(int centerX, int groundY, int centerZ) {
        this(centerX, groundY, centerZ, 5);
    }

    /** Rooms always select an explicit map. The three-argument constructor describes the v5 save. */
    public MatchMap(int centerX, int groundY, int centerZ, String key) {
        this(centerX, groundY, centerZ, switch (key) {
            case "abyss" -> 7;
            case "rift" -> 8;
            default -> throw new IllegalArgumentException("Unknown map " + key);
        });
    }

    public String key() { return singleLane() ? "abyss" : layout >= 6 ? "rift" : "legacy"; }
    public boolean singleLane() { return layout == 7; }
    public int laneTowerCount() { return singleLane() ? 2 : 3; }
    private static final List<Integer> ALL_LANES = List.of(0,1,2), BRIDGE = List.of(1);
    public List<Integer> activeLanes() { return singleLane() ? BRIDGE : ALL_LANES; }
    public VoxelTerrain voxels() { return voxels; }
    public MatchMap basinLayout() { return new MatchMap(centerX, groundY, centerZ, 5); }

    /** Server migration only. Old rooms have no version tag, so compare against their original terrain. */
    public MatchMap alpha3Layout() { return new MatchMap(centerX, groundY, centerZ, 3); }
    public MatchMap alpha4Layout() { return new MatchMap(centerX, groundY, centerZ, 4); }
    public MatchMap riftV6Layout() { return new MatchMap(centerX, groundY, centerZ, 6); }
    public int layoutVersion() { return layout; }

    private MatchMap(int centerX, int groundY, int centerZ, int layout) {
        this.centerX = centerX;
        this.groundY = groundY;
        this.centerZ = centerZ;
        this.layout = layout;
        voxels = layout >= 6 ? VoxelTerrain.load(layout) : null;
        if (voxels != null) {
            bases = voxels.bases(this);
            routes = voxels.routes(this);
            camps = voxels.camps(this);
            brushes = voxels.brushes(this);
            return;
        }
        bases = layout == 5 ? BasinPlan.bases(this) : List.of();
        routes = List.of(route(0), route(1), route(2));
        if (layout == 5) {
            camps = BasinPlan.camps(this);
            brushes = BasinPlan.brushes(this);
            return;
        }

        // Legacy map data is frozen. Both generations must match every original column.
        boolean original = layout == 3;
        List<Camp> allCamps = new ArrayList<>();
        for (int side = 0; side < 2; side++) {
            int sign = side == 0 ? 1 : -1;
            addCamp(allCamps, side, "blue", (original ? -53 : -52) * sign, (original ? -11 : -16) * sign);
            addCamp(allCamps, side, "gromp", (original ? -75 : -73) * sign, (original ? -16 : -32) * sign);
            addCamp(allCamps, side, "wolves", (original ? -58 : -56) * sign, (original ? 12 : 10) * sign);
            addCamp(allCamps, side, "red", (original ? 14 : 17) * sign, (original ? 52 : 54) * sign);
            addCamp(allCamps, side, "krugs", (original ? 16 : 27) * sign, (original ? 75 : 74) * sign);
            addCamp(allCamps, side, "raptors", -9 * sign, 45 * sign);
        }
        allCamps.add(new Camp("scuttle_north", "scuttle", -1, at(-25, -25)));
        allCamps.add(new Camp("scuttle_south", "scuttle", -1, at(25, 25)));
        allCamps.add(new Camp("baron", "baron", -1, at(-49, -49)));
        allCamps.add(new Camp("dragon", "dragon", -1, at(49, 49)));
        camps = List.copyOf(allCamps);

        List<Brush> thickets = new ArrayList<>();
        for (int sign : new int[]{1, -1}) {
            addBrush(thickets, sign, -102, -57, 3, 9);
            addBrush(thickets, sign, -102, -31, 3, 8);
            addBrush(thickets, sign, -102, -5, 3, 8);
            addBrush(thickets, sign, -58, -102, 9, 3);
            addBrush(thickets, sign, -30, -102, 8, 3);
            addBrush(thickets, sign, -5, -102, 8, 3);
            addBrush(thickets, sign, -76, -68, 5, 3);
            addBrush(thickets, sign, -63, -37, 5, 4);
            addBrush(thickets, sign, -38, -59, 3, 5);
            addBrush(thickets, sign, -16, -12, 5, 3);
            addBrush(thickets, sign, -22, -35, 3, 5);
            addBrush(thickets, sign, -36, -17, 4, 3);
            addBrush(thickets, sign, -73, 25, 6, 4);
            addBrush(thickets, sign, -43, 13, 4, 4);
            addBrush(thickets, sign, 3, 61, 4, 6);
            addBrush(thickets, sign, -21, 72, 5, 3);
        }
        brushes = List.copyOf(thickets);
    }

    private void addCamp(List<Camp> list, int side, String kind, int x, int z) {
        list.add(new Camp(kind + "_" + side, kind, side, at(x, z)));
    }

    private void addBrush(List<Brush> list, int sign, int x, int z, int rx, int rz) {
        list.add(new Brush(at(sign * x, sign * z), rx, rz));
    }

    public int centerX() { return centerX; }
    public int centerZ() { return centerZ; }
    public int groundY() { return groundY; }
    public List<Camp> camps() { return camps; }
    public List<Brush> brushes() { return brushes; }
    public Vec3 at(double dx, double dz) { return new Vec3(centerX + dx + .5, groundY, centerZ + dz + .5); }
    public Vec3 fountain(int side) {
        return layout >= 5 ? bases.get(side).fountain() : side == 0 ? at(-97, 97) : at(97, -97);
    }
    public Vec3 shop(int side) {
        return layout >= 5 ? bases.get(side).shop() : side == 0 ? at(-101, 101) : at(101, -101);
    }
    public Vec3 nexus(int side) {
        return layout >= 5 ? bases.get(side).nexus() : side == 0 ? at(-82, 82) : at(82, -82);
    }

    public Vec3 baseTower(int side, int index) {
        if (layout >= 5) return bases.get(side).guards().get(index);
        int sign = side == 0 ? 1 : -1;
        return index == 0 ? at(-82 * sign, 72 * sign) : at(-72 * sign, 82 * sign);
    }

    public Vec3 inhibitor(int side, int lane) {
        if (layout >= 5) return bases.get(side).inhibitors().get(lane);
        return lanePoint(side, lane, -91, 60, 62);
    }

    /** tier counts outward-in: outer tower, inner tower, high ground tower. */
    public Vec3 tower(int side, int lane, int tier) {
        if (layout >= 5) return bases.get(side).towers().get(lane).get(tier);
        return switch (tier) {
            case 0 -> lanePoint(side, lane, -92, -20, 22);
            case 1 -> lanePoint(side, lane, -92, 21, 40);
            case 2 -> lanePoint(side, lane, -92, 49, 54);
            default -> throw new IllegalArgumentException("Unknown tower tier " + tier);
        };
    }

    private Vec3 lanePoint(int side, int lane, int x, int z, int diagonal) {
        return switch (lane) {
            case 0 -> side == 0 ? at(x, z) : at(z, x);
            case 1 -> side == 0 ? at(-diagonal, diagonal) : at(diagonal, -diagonal);
            case 2 -> side == 0 ? at(-z, -x) : at(-x, -z);
            default -> throw new IllegalArgumentException("Unknown lane " + lane);
        };
    }

    private List<Vec3> route(int lane) {
        List<Vec3> path = new ArrayList<>();
        path.add(nexus(0));
        path.add(inhibitor(0, lane));
        path.add(tower(0, lane, 2));
        path.add(tower(0, lane, 1));
        if (layout == 5 && lane == 0) path.add(at(-94, -14));
        path.add(tower(0, lane, 0));
        if (layout == 5) {
            path.addAll(BasinPlan.bend(this, lane));
        } else if (lane == 1) {
            path.add(at(0, 0));
        } else {
            int sign = lane == 0 ? -1 : 1;
            List<Vec3> bend = List.of(at(92 * sign, 67 * sign), at(87 * sign, 81 * sign),
                    at(81 * sign, 87 * sign), at(67 * sign, 92 * sign));
            path.addAll(lane == 0 ? bend : bend.reversed());
        }
        path.add(tower(1, lane, 0));
        if (layout == 5 && lane == 2) path.add(at(95, 15));
        path.add(tower(1, lane, 1));
        path.add(tower(1, lane, 2));
        path.add(inhibitor(1, lane));
        path.add(nexus(1));
        return List.copyOf(path);
    }

    public List<Vec3> lane(int lane) { return routes.get(lane); }
    public List<Vec3> lane(int side, int lane) { return side == 0 ? lane(lane) : lane(lane).reversed(); }

    public boolean inside(Vec3 pos) {
        if (Math.abs(pos.x - centerX - .5) >= HALF || Math.abs(pos.z - centerZ - .5) >= HALF) return false;
        return voxels == null || voxels.inside((int)Math.floor(pos.x)-centerX, (int)Math.floor(pos.z)-centerZ);
    }

    public boolean brush(Vec3 pos) { return brushId(pos) >= 0; }

    public int brushId(Vec3 pos) {
        int index = index(pos.x, pos.z);
        return index < 0 ? -1 : grid().brush[index] - 1;
    }

    public boolean sameBrush(Vec3 a, Vec3 b) {
        int id = brushId(a);
        return id >= 0 && id == brushId(b);
    }

    public boolean wall(Vec3 pos) { return wall(pos.x, pos.z); }

    public boolean wall(double worldX, double worldZ) {
        int index = index(worldX, worldZ);
        return index >= 0 && grid().wall[index];
    }

    public double distanceToLane(double worldX, double worldZ) {
        int index = index(worldX, worldZ);
        return index < 0 ? Double.POSITIVE_INFINITY : grid().lane[index];
    }

    public double distanceToRiver(double worldX, double worldZ) {
        int index = index(worldX, worldZ);
        if (index < 0) return Double.POSITIVE_INFINITY;
        if (layout >= 5) return grid().river[index];
        int x = index % WIDTH - HALF, z = index / WIDTH - HALF;
        return Math.abs((x - z) * .70710678 + 1.8 * Math.sin((x + z) * .087));
    }

    public boolean river(double worldX, double worldZ) {
        return distanceToRiver(worldX, worldZ) < 7.5;
    }

    /** Current-layout centreline for the room preview. Old slots migrate before play. */
    public List<Vec3> riverPath() { return voxels == null ? BasinPlan.riverPath(this) : voxels.river(this); }

    private int index(double worldX, double worldZ) {
        int x = (int) Math.floor(worldX) - centerX;
        int z = (int) Math.floor(worldZ) - centerZ;
        return Math.abs(x) > HALF || Math.abs(z) > HALF ? -1 : (z + HALF) * WIDTH + x + HALF;
    }

    private Grid grid() {
        if (layout == 6) return RiftV6.GRID;
        if (voxels != null) return singleLane() ? Bridge.GRID : Rift.GRID;
        return layout == 5 ? Current.GRID : layout == 4 ? Legacy.ALPHA4 : Legacy.ALPHA3;
    }
    private static final class RiftV6 { static final Grid GRID = new Grid(new MatchMap(0,0,0,6)); }
    private static final class Rift { static final Grid GRID = new Grid(new MatchMap(0,0,0,"rift")); }
    private static final class Bridge { static final Grid GRID = new Grid(new MatchMap(0,0,0,"abyss")); }
    private static final class Current {
        static final Grid GRID = new Grid(new MatchMap(0, 0, 0));
    }
    private static final class Legacy {
        static final Grid ALPHA3 = new Grid(new MatchMap(0, 0, 0, 3));
        static final Grid ALPHA4 = new Grid(new MatchMap(0, 0, 0, 4));
    }

    /** Once per JVM and layout. Clients need only the current footprint. */
    private static final class Grid {
        final byte[] brush = new byte[WIDTH * WIDTH];
        final boolean[] wall = new boolean[WIDTH * WIDTH];
        final float[] lane = new float[WIDTH * WIDTH];
        final float[] river;

        Grid(MatchMap template) {
            boolean current = template.layout >= 5;
            river = new float[current ? WIDTH * WIDTH : 0];
            Vec3 blue = template.shop(0), red = template.shop(1);
            for (int z = -HALF; z <= HALF; z++) {
                for (int x = -HALF; x <= HALF; x++) {
                    int index = (z + HALF) * WIDTH + x + HALF;
                    double d = laneDistance(template, x + .5, z + .5);
                    lane[index] = (float) d;
                    if (template.voxels != null) {
                        brush[index] = template.voxels.brush(index);
                        wall[index] = template.voxels.wall(index);
                        river[index] = template.voxels.riverDistance(x,z);
                        continue;
                    }
                    brush[index] = brushAt(template, x + .5, z + .5);
                    wall[index] = Math.max(Math.abs(x), Math.abs(z)) >= HALF - 1
                            || shopWall(x - (int)Math.floor(blue.x), z - (int)Math.floor(blue.z))
                            || shopWall((int)Math.floor(red.x) - x, (int)Math.floor(red.z) - z);
                    if (current) river[index] = (float) BasinPlan.riverDistance(x, z);
                    if (!wall[index] && d > 5.5 && brush[index] == 0) {
                        wall[index] = switch (template.layout) {
                            case 3 -> originalRock(x, z) || originalRock(-x, -z);
                            case 4 -> rock(x, z) || rock(-x, -z);
                            default -> BasinPlan.ridge(x, z);
                        };
                    }
                }
            }
        }

        private static boolean shopWall(int dx, int dz) {
            return dz == 3 && Math.abs(dx) <= 2 || dz == 1 && Math.abs(dx) == 2;
        }

        private static byte brushAt(MatchMap map, double x, double z) {
            for (int i = 0; i < map.brushes.size(); i++) {
                Brush brush = map.brushes.get(i);
                double dx = (x - brush.center.x) / brush.radiusX;
                double dz = (z - brush.center.z) / brush.radiusZ;
                if (dx * dx + dz * dz <= 1) return (byte) (i + 1);
            }
            return 0;
        }

        private static double laneDistance(MatchMap map, double x, double z) {
            double nearest = Double.MAX_VALUE;
            for (List<Vec3> path : map.routes) {
                for (int i = 1; i < path.size(); i++) {
                    Vec3 a = path.get(i - 1), b = path.get(i);
                    nearest = Math.min(nearest, segmentSquared(x, z, a.x, a.z, b.x, b.z));
                }
            }
            return Math.sqrt(nearest);
        }

        private static boolean pit(int x, int z) {
            int dx = x - 49, dz = z - 49;
            int distance = dx * dx + dz * dz;
            return distance >= 100 && distance <= 169 && dx + dz >= -8;
        }

        /** Blue side ridges, rotated around the river centre for red. Keep each camp's entry open. */
        private static boolean rock(int x, int z) {
            if (pit(x, z)) return true;
            // Frog pond on the outer bank. A hook separates it from top lane without blocking
            // the northern river crossing or the southeast path directly to blue.
            if (x < -23) {
                return segmentSquared(x, z, -81, -39, -82, -24) <= 7
                        || segmentSquared(x, z, -82, -24, -73, -21) <= 7
                        || segmentSquared(x, z, -78, -42, -68, -43) <= 6
                        || segmentSquared(x, z, -65, -17, -64, -5) <= 7
                        || segmentSquared(x, z, -56, -27, -45, -25) <= 7
                        || segmentSquared(x, z, -45, -25, -42, -22) <= 6
                        || segmentSquared(x, z, -55, -6, -43, -4) <= 7
                        || segmentSquared(x, z, -43, -4, -35, 1) <= 7
                        || segmentSquared(x, z, -80, 3, -72, 14) <= 10
                        || segmentSquared(x, z, -64, 18, -52, 22) <= 8
                        || segmentSquared(x, z, -69, 38, -62, 44) <= 11
                        || segmentSquared(x, z, -40, 55, -31, 68) <= 7;
            }
            // Split the raptor, red and rock camps with gaps towards mid lane, river and bot.
            return segmentSquared(x, z, -17, 56, -5, 55) <= 7
                    || segmentSquared(x, z, -5, 34, 7, 36) <= 7
                    || segmentSquared(x, z, 7, 36, 11, 43) <= 6
                    || segmentSquared(x, z, 26, 48, 31, 56) <= 7
                    || segmentSquared(x, z, 17, 64, 31, 64) <= 7
                    || segmentSquared(x, z, 15, 74, 18, 81) <= 7
                    || segmentSquared(x, z, 36, 78, 42, 72) <= 7;
        }

        private static boolean originalRock(int x, int z) {
            if (pit(x, z)) return true;
            return segmentSquared(x, z, -77, -29, -65, -26) <= 6
                    || segmentSquared(x, z, -64, -21, -64, -4) <= 5
                    || segmentSquared(x, z, -57, -22, -44, -19) <= 7
                    || segmentSquared(x, z, -80, 3, -72, 14) <= 10
                    || segmentSquared(x, z, -62, 23, -48, 27) <= 7
                    || segmentSquared(x, z, -52, 3, -41, -4) <= 6
                    || segmentSquared(x, z, -69, 38, -62, 44) <= 11
                    || segmentSquared(x, z, -40, 55, -31, 68) <= 7
                    || segmentSquared(x, z, -18, 55, -6, 54) <= 6
                    || segmentSquared(x, z, -4, 34, 9, 35) <= 7
                    || segmentSquared(x, z, 17, 41, 26, 53) <= 6
                    || segmentSquared(x, z, 22, 63, 35, 71) <= 8
                    || segmentSquared(x, z, 4, 73, 7, 80) <= 8;
        }

    }

    static double segmentSquared(double x, double z, double x1, double z1, double x2, double z2) {
        double dx = x2 - x1, dz = z2 - z1;
        double t = Math.clamp(((x - x1) * dx + (z - z1) * dz) / (dx * dx + dz * dz), 0, 1);
        double ex = x - x1 - dx * t, ez = z - z1 - dz * t;
        return ex * ex + ez * ez;
    }
}
