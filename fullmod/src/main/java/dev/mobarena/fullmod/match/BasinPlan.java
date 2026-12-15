package dev.mobarena.fullmod.match;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.match.MatchMap.segmentSquared;

/**
 * Static anchors from the supplied 5v5.html tactical sheet. Only the coordinates are
 * used. Roads, banks, cliffs and visibility patches are authored on our block grid.
 */
final class BasinPlan {
    private BasinPlan() {}

    record Base(Vec3 fountain, Vec3 shop, Vec3 nexus, List<Vec3> guards,
                List<Vec3> inhibitors, List<List<Vec3>> towers) {}

    // Project WORLD_BOUNDS onto the 225 block centres, with north along Minecraft -Z.
    // Rounding after projection (rather than reflecting blue) preserves the two sides'
    // slightly different distances from the middle of the board.
    private record Cell(int x, int z) {
        Vec3 in(MatchMap map) { return map.at(x, z); }
    }

    private static Cell cell(int x, int y) {
        int east = (int)Math.round((x + 120) * (2.0 * MatchMap.HALF) / 14990) - MatchMap.HALF;
        int south = (int)Math.round((14980 - y) * (2.0 * MatchMap.HALF) / 15100) - MatchMap.HALF;
        return new Cell(east, south);
    }

    private static Vec3 project(MatchMap map, int x, int y) { return cell(x, y).in(map); }

    private static final Cell TOP = cell(2200, 12800), MID = cell(7400, 7400), BOT = cell(12600, 2200);
    private static final Cell BARON = cell(5007, 10471), DRAGON = cell(9866, 4414);
    private static final Cell NORTH_CRAB = cell(4400, 9600), SOUTH_CRAB = cell(10500, 5170);

    static List<Base> bases(MatchMap m) {
        return List.of(
            new Base(project(m, 450, 450), m.at(-97, 106), project(m, 1540, 1650),
                List.of(project(m, 1748, 2270), project(m, 2177, 1807)),
                List.of(project(m, 1171, 3571), project(m, 3203, 3208), project(m, 3452, 1236)),
                List.of(List.of(project(m, 981, 10441), project(m, 1512, 6699), project(m, 1169, 4287)),
                        List.of(project(m, 5846, 6396), project(m, 5048, 4812), project(m, 3651, 3696)),
                        List.of(project(m, 10504, 1029), project(m, 6919, 1483), project(m, 4281, 1253)))),
            new Base(project(m, 14400, 14400), m.at(99, -105), project(m, 13280, 13200),
                List.of(project(m, 12611, 13084), project(m, 13052, 12612)),
                List.of(project(m, 11261, 13676), project(m, 11598, 11667), project(m, 13604, 11316)),
                List.of(List.of(project(m, 4318, 13875), project(m, 7943, 13411), project(m, 10481, 13650)),
                        List.of(project(m, 8955, 8510), project(m, 9767, 10113), project(m, 11134, 11207)),
                        List.of(project(m, 13866, 4505), project(m, 13327, 8226), project(m, 13624, 10572)))));
    }

    static List<Vec3> bend(MatchMap m, int lane) {
        return switch (lane) {
            case 0 -> List.of(m.at(-93, -58), m.at(-88, -69), TOP.in(m),
                    m.at(-65, -89), m.at(-55, -94));
            case 1 -> List.of(MID.in(m));
            case 2 -> List.of(m.at(60, 93), m.at(70, 87), BOT.in(m),
                    m.at(87, 69), m.at(94, 56));
            default -> throw new IllegalArgumentException("Unknown lane " + lane);
        };
    }

    static List<MatchMap.Camp> camps(MatchMap m) {
        return List.of(
            camp(m, "blue", 0, 3872, 7900), camp(m, "gromp", 0, 2110, 8450),
            camp(m, "wolves", 0, 3780, 6440), camp(m, "red", 0, 7765, 4020),
            camp(m, "krugs", 0, 8400, 2700), camp(m, "raptors", 0, 6950, 5350),
            camp(m, "blue", 1, 11000, 6980), camp(m, "gromp", 1, 12700, 6450),
            camp(m, "wolves", 1, 11050, 8380), camp(m, "red", 1, 7100, 10900),
            camp(m, "krugs", 1, 6450, 12200), camp(m, "raptors", 1, 7850, 9550),
            new MatchMap.Camp("scuttle_north", "scuttle", -1, NORTH_CRAB.in(m)),
            new MatchMap.Camp("scuttle_south", "scuttle", -1, SOUTH_CRAB.in(m)),
            new MatchMap.Camp("baron", "baron", -1, BARON.in(m)),
            new MatchMap.Camp("dragon", "dragon", -1, DRAGON.in(m)));
    }

    private static MatchMap.Camp camp(MatchMap m, String kind, int side, int x, int y) {
        return new MatchMap.Camp(kind + "_" + side, kind, side, project(m, x, y));
    }

    static List<MatchMap.Brush> brushes(MatchMap map) {
        var patches = new ArrayList<MatchMap.Brush>();
        for (int s : new int[]{1, -1}) {
            // Keep the three side-lane ambushes separate from each other and from the river.
            brush(patches, map, s, -101, -63, 3, 8);
            brush(patches, map, s, -93, -81, 5, 5);
            brush(patches, map, s, -79, -94, 7, 4);
            brush(patches, map, s, -58, -103, 8, 3);
            brush(patches, map, s, -104, -16, 3, 7);
            brush(patches, map, s, -14, -103, 8, 3);
            // River exits, objective flanks, and the side pockets of mid.
            brush(patches, map, s, -74, -64, 5, 3);
            brush(patches, map, s, -61, -70, 3, 5);
            brush(patches, map, s, -63, -45, 3, 5);
            brush(patches, map, s, -32, -21, 4, 3);
            brush(patches, map, s, -14, -11, 5, 3);
            brush(patches, map, s, -6, -16, 3, 5);
            // Buff approaches, alternate paths around the camps and gate exits.
            brush(patches, map, s, -67, -15, 3, 4);
            brush(patches, map, s, -42, -2, 4, 3);
            brush(patches, map, s, -72, 19, 4, 5);
            brush(patches, map, s, -44, 30, 3, 5);
            brush(patches, map, s, -12, 45, 4, 3);
            brush(patches, map, s, 18, 50, 3, 5);
            brush(patches, map, s, 32, 69, 5, 3);
            brush(patches, map, s, -21, 73, 5, 3);
        }
        return List.copyOf(patches);
    }

    private static void brush(List<MatchMap.Brush> out, MatchMap map, int s, int x, int z, int rx, int rz) {
        out.add(new MatchMap.Brush(map.at(s * x, s * z), rx, rz));
    }

    // The two crab spawn points lie on the open bank, offset from the recessed pits.
    // The middle crossings go through the two river labels on the tactical sheet.
    private static final Cell[] CHANNEL = {
        TOP, new Cell(-66, -64), new Cell(-57, -47), new Cell(-53, -41), NORTH_CRAB,
        new Cell(-35, -23), new Cell(-26, -19), cell(6100, 8800), new Cell(-10, -11), MID,
        new Cell(12, 11), cell(8800, 6100), new Cell(29, 20), new Cell(38, 25),
        SOUTH_CRAB, new Cell(56, 43), new Cell(65, 60), BOT
    };

    static List<Vec3> riverPath(MatchMap map) {
        var path = new ArrayList<Vec3>(CHANNEL.length);
        for (Cell cell : CHANNEL) path.add(cell.in(map));
        return List.copyOf(path);
    }

    static double riverDistance(int x, int z) {
        double d = Double.POSITIVE_INFINITY;
        for (int i = 1; i < CHANNEL.length; i++) {
            Cell a = CHANNEL[i - 1], b = CHANNEL[i];
            d = Math.min(d, segmentSquared(x, z, a.x, a.z, b.x, b.z));
        }
        return Math.sqrt(d);
    }

    // Each polyline is one connected ridge. Keep gaps for a 3x3 footprint, including
    // two entrances into each jungle from the river and a clear bridge across mid.
    private static final int[][] RIDGES = {
        // Base gates, then the return paths towards the side lanes.
        {-108, 53, -104, 53}, {-82, 54, -76, 54, -70, 56}, {-54, 67, -53, 78, -52, 82},
        {-53, 102, -53, 109}, {-81, 36, -75, 41, -64, 43}, {-42, 60, -37, 68, -36, 80},
        // Gromp, its lane ramp and separate exits to the river and the blue sentry.
        {-88, -8, -88, -21, -82, -26, -73, -25}, {-80, -5, -74, -4, -69, 1},
        {-85, -37, -80, -41, -78, -53}, {-69, -31, -62, -27, -60, -23},
        {-64, -56, -72, -52, -70, -43},
        // Blue approach, wolves, a parallel corridor behind the outer mid tower.
        {-53, -17, -45, -17, -40, -12}, {-62, -5, -61, 1, -55, 4, -47, 4},
        {-64, 11, -63, 20, -56, 25, -49, 25}, {-78, 6, -80, 13, -77, 23},
        {-34, -9, -31, -2, -25, 2}, {-42, 14, -39, 18, -35, 21},
        {-61, 34, -57, 37, -51, 40},
        // Raptors, red sentry and stone camp. Flanking routes run around the hooks.
        {-16, 34, -11, 39, -4, 40, 3, 36}, {-6, 21, 0, 22, 4, 26},
        {-23, 43, -30, 49, -30, 56}, {-6, 51, -2, 59, 8, 61, 17, 61},
        {11, 43, 15, 39, 17, 31}, {3, 68, 4, 76, 13, 80, 21, 79},
        {26, 74, 35, 78, 43, 77}, {-20, 61, -13, 67, -6, 69},
        // Two ledges set back from the lower river and the side-lane junction.
        {27, 55, 31, 60, 40, 61}, {49, 57, 51, 64, 58, 71}, {50, 83, 57, 81}
    };

    static boolean ridge(int x, int z) {
        if (pit(x - BARON.x, z - BARON.z) || pit(DRAGON.x - x, DRAGON.z - z)) return true;
        if (x > z) { x = -x; z = -z; }
        for (int[] points : RIDGES) {
            for (int i = 2; i < points.length; i += 2) {
                if (segmentSquared(x, z, points[i - 2], points[i - 1], points[i], points[i + 1]) <= 7)
                    return true;
            }
        }
        return false;
    }

    /** Each pit opens onto the river, never into the back of the enemy jungle. */
    private static boolean pit(int dx, int dz) {
        int d = dx * dx + dz * dz;
        return d >= 100 && d <= 169 && dz - dx <= 8;
    }
}
