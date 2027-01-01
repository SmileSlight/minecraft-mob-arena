package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.MatchMap;
import dev.mobarena.fullmod.match.SightMask;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraft.world.phys.Vec3;

/** Serial server-side sight work only. One sample updates both teams in every room. */
public final class SightLoad {
    private record Source(List<Vec3> path, int phase, int radius) {}

    private static final class Team {
        private final MatchMap map;
        private final MatchSightField field;
        private final Vec3 fountain;
        private final List<Vec3> towers = new ArrayList<>();
        private final List<Source> sources = new ArrayList<>();

        Team(MatchMap map, int side, int offset) {
            this.map = map;
            field = new MatchSightField(map);
            fountain = map.fountain(side);
            for (int i = 0; i < 2; i++) towers.add(map.baseTower(side, i));
            int laneIndex = 0;
            for (int lane : map.activeLanes()) {
                for (int t = 0; t < map.laneTowerCount(); t++) towers.add(map.tower(side, lane, t));
                var path = laneCells(map, map.lane(side, lane));
                for (int i = laneIndex++; i < 5; i += map.activeLanes().size())
                    sources.add(new Source(path, offset + 19 * i, 17));
                for (int i = 0; i < 6; i++) sources.add(new Source(path, offset + 2 * i, 12));
            }
        }

        int update(int step) {
            field.clear();
            field.add(fountain, 19, true);
            for (var tower : towers) field.add(tower, 17);
            for (var source : sources) {
                var path = source.path();
                field.add(path.get((source.phase() + step) % path.size()), source.radius());
            }
            return field.encoded().length();
        }

        void verify() {
            var mask = SightMask.decode(field.encoded());
            if (mask.isEmpty() || mask.length() > SightMask.CELLS) throw new AssertionError("Invalid team mask");
            for (int i = 0; i < SightMask.CELLS; i++) {
                var at = map.at(i % SightMask.WIDTH - MatchMap.HALF, i / SightMask.WIDTH - MatchMap.HALF);
                if (mask.get(i) != field.visible(at)) throw new AssertionError("Mask mismatch at " + i);
            }
        }
    }

    // Fixed, traversable samples along each lane. Pathfinding and interpolation are outside the timer.
    private static List<Vec3> laneCells(MatchMap map, List<Vec3> anchors) {
        var cells = new ArrayList<Vec3>();
        for (int i = 1; i < anchors.size(); i++) {
            Vec3 a = anchors.get(i - 1), b = anchors.get(i);
            int count = (int) Math.ceil(Math.hypot(b.x - a.x, b.z - a.z));
            for (int j = 0; j < count; j++) {
                double t = (double) j / count;
                var at = new Vec3(a.x + t * (b.x - a.x), a.y, a.z + t * (b.z - a.z));
                if (map.inside(at) && !map.wall(at)) cells.add(at);
            }
        }
        if (cells.isEmpty()) throw new AssertionError("Empty lane in " + map.key());
        return cells;
    }

    private static void measure(String key, int rooms, boolean moving, int samples) {
        var teams = new ArrayList<Team>();
        for (int r = 0; r < rooms; r++) {
            var map = new MatchMap(8192 + 512 * r, 276, 8192, key);
            for (int side = 0; side < 2; side++) teams.add(new Team(map, side, 7 * r));
        }
        long[] ns = new long[samples];
        long totalChars = 0;
        for (int i = -100; i < samples; i++) {
            int step = moving ? i + 100 : 0;
            int chars = 0;
            long start = System.nanoTime();
            for (var team : teams) chars += team.update(step);
            long elapsed = System.nanoTime() - start;
            if (i >= 0) {
                ns[i] = elapsed;
                totalChars += chars;
            }
        }
        teams.forEach(Team::verify);
        Arrays.sort(ns);
        System.out.printf(Locale.ROOT, "%s,%d,%s,%d,%.3f,%.3f,%.3f,%.1f%n",
                key, rooms, moving ? "moving" : "static", samples,
                percentile(ns, 50), percentile(ns, 95), percentile(ns, 99),
                (double) totalChars / samples / teams.size());
    }

    private static double percentile(long[] sorted, int p) {
        return sorted[(int) Math.ceil(sorted.length * p / 100.0) - 1] / 1_000_000.0;
    }

    public static void main(String[] args) {
        if (args.length > 2) throw new IllegalArgumentException("Expected [rooms] [samples]");
        int rooms = args.length > 0 ? Integer.parseInt(args[0]) : 4;
        int samples = args.length > 1 ? Integer.parseInt(args[1]) : 300;
        if (rooms < 1 || rooms > 32 || samples < 100 || samples > 10000)
            throw new IllegalArgumentException("Expected 1..32 rooms and 100..10000 samples");
        System.out.println("map,rooms,scenario,samples,p50_ms,p95_ms,p99_ms,mean_mask_chars_per_team");
        for (String key : List.of("rift", "abyss"))
            for (boolean moving : new boolean[]{false, true}) measure(key, rooms, moving, samples);
    }
}
