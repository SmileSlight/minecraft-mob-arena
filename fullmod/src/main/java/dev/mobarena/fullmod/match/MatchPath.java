package dev.mobarena.fullmod.match;

import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.PriorityQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import static dev.mobarena.fullmod.match.SightMask.CELLS;
import static dev.mobarena.fullmod.match.SightMask.WIDTH;

/**
 * Shared steering for bots and point-to-walk. The map provides distant walls without
 * loading chunks. Live towers are per-room. Other dynamic obstacles are local. No world writes.
 */
public final class MatchPath {
    private static final int BUDGET = 960, LOOKAHEAD = 18, LOCAL = 7;
    private static final ConcurrentHashMap<Integer, Navigation> LAYOUTS = new ConcurrentHashMap<>();
    private static final ThreadLocal<Search> WORK = ThreadLocal.withInitial(Search::new);

    private record Navigation(byte[] clearance, short[][] landmarks) {
        static Navigation build(MatchMap map) {
            byte[] clearance = MatchPath.clearance(SightMask.terrain(map));
            return new Navigation(clearance, MatchPath.landmarks(map, clearance));
        }
    }

    private final int minX, minZ, floor;
    private final Navigation navigation;
    private final BitSet obstacles = new BitSet(CELLS);
    private final BitSet inflated = new BitSet(CELLS);
    private List<Vec3> towers = List.of();
    private final int[] route = new int[BUDGET + 1]; // Stored goal first, consumed from the end.
    private int remaining, lastTick = -1, refreshAt, planAt, expires, checkAt;
    private int avoid = -1, avoidUntil;
    private Vec3 previous, origin, scanCenter, planned, heading = Vec3.ZERO;
    private double radius, clearance, stepLength;

    public MatchPath(MatchMap map) {
        navigation = LAYOUTS.computeIfAbsent(map.layoutVersion(), ignored -> Navigation.build(map));
        minX = map.centerX() - MatchMap.HALF;
        minZ = map.centerZ() - MatchMap.HALF;
        floor = map.groundY();
    }

    public void reset() {
        remaining = refreshAt = planAt = expires = checkAt = avoidUntil = 0;
        lastTick = avoid = -1;
        previous = origin = planned = scanCenter = null;
        heading = Vec3.ZERO;
        obstacles.clear();
        inflated.clear();
    }

    /** A fallen tower opens the direct route immediately, even between local scans. */
    public void towers(List<Vec3> centers) {
        if (towers == centers || towers.equals(centers)) return;
        towers = List.copyOf(centers);
        reset();
    }

    /** Convert a click inside a wall or over the edge into a reachable floor point. */
    public Vec3 clickGoal(Vec3 from, Vec3 requested, double body, double push) {
        if (!Double.isFinite(requested.x) || !Double.isFinite(requested.z) || cell(from) < 0) return null;
        reset();
        previous = from;
        radius = Math.max(body, push) + .15;
        reserveTowers();
        if (clear(requested, requested, radius)) return requested;
        int best = nearest(requested, false);
        return best < 0 ? null : center(best);
    }

    /** Caller supplies visibility-filtered structures, and handles movement locks and speed. */
    public Vec3 next(Player player, Vec3 destination, int now, double push, Predicate<LivingEntity> building) {
        Vec3 from = player.position();
        Vec3 direction = steer(from, destination, now, player.getBbWidth() * .5, push,
                () -> scan(player, from, building));
        if (direction != Vec3.ZERO && !freeStep(player, direction.scale(Math.min(.55, stepLength)))) {
            remaining = refreshAt = planAt = 0;
            return heading = Vec3.ZERO;
        }
        return direction;
    }

    // All timing here is in room ticks, independently of the player's actual input rate.
    Vec3 steer(Vec3 from, Vec3 destination, int now, double body, double push, Runnable scanLocal) {
        if (destination == null || !Double.isFinite(destination.x) || !Double.isFinite(destination.z)
                || cell(from) < 0 || distance2(from, destination) < 1.0e-8) {
            reset();
            return Vec3.ZERO;
        }
        double desired = Math.max(body, push) + .15;
        if (lastTick < 0 || now < lastTick || now - lastTick > 8 || distance2(previous, from) > 16
                || Math.abs(desired - radius) > .001) reset();
        lastTick = now;
        previous = from;
        radius = desired;
        if (now >= avoidUntil) avoid = -1;

        // Distinguish a real stall from a short pause. Briefly detour around the failed step,
        // without pinning a transient obstruction in the shared terrain grid.
        if (origin == null || now >= checkAt) {
            if (origin != null && heading.horizontalDistanceSqr() > .5 && distance2(from, origin) < .20 * .20
                    && distance2(from, destination) > 1) {
                int ahead = cell(from.add(heading.scale(radius + 1.15)));
                if (ahead != cell(destination)) {
                    avoid = ahead;
                    avoidUntil = now + 20;
                }
                remaining = refreshAt = planAt = 0;
            }
            origin = from;
            checkAt = now + 12;
        }
        if (scanCenter == null || now >= refreshAt || distance2(from, scanCenter) > 6.25) {
            scanCenter = from;
            obstacles.clear();
            inflated.clear();
            reserveTowers();
            scanLocal.run();
            refreshAt = now + 5;
        }
        // A skill can leave the player closer to rock than the preferred shoulder margin.
        // Allow walking out with the true body width; never shrink the movement collider.
        clearance = clear(from, from, radius) ? radius : body - 1.0e-6;
        Vec3 point;
        if (clear(from, destination, clearance)
                || distance2(from, destination) < 1 && clear(from, destination, body - 1.0e-6)) {
            remaining = 0;
            planAt = 0;
            point = destination;
        } else {
            // Consume a finished partial route before deciding whether to plan again.
            // Otherwise every join between two bounded searches has one idle tick.
            while (remaining > 0 && distance2(from, center(route[remaining - 1])) < .28 * .28) remaining--;
            boolean changed = planned == null || distance2(planned, destination) > 2.25;
            if (now >= planAt && (remaining == 0 || now >= expires || changed)) {
                find(from, destination);
                planned = destination;
                planAt = now + (remaining == 0 ? 8 : 4);
                expires = now + 60;
            }
            point = follow(from);
            if (point == null && remaining > 0) {
                // A newly raised ice wall cuts the current route. Replan on the next update.
                remaining = 0;
                planAt = Math.min(planAt, now + 1);
            }
        }
        if (point == null) return heading = Vec3.ZERO;
        Vec3 delta = point.subtract(from).multiply(1, 0, 1);
        stepLength = delta.horizontalDistance();
        return heading = delta.normalize();
    }

    // Recheck the actual swept box even between scans. Subdivide only near a corner,
    // where the bounding box of an entire diagonal step can touch an unrelated wall.
    private boolean freeStep(Player player, Vec3 step) {
        var box = player.getBoundingBox().deflate(1.0e-6);
        var world = player.level();
        if (!world.getBlockCollisions(player, box.expandTowards(step)).iterator().hasNext()) return true;
        Vec3 part = step.scale(.25);
        for (int i = 0; i < 4; i++) {
            if (world.getBlockCollisions(player, box.expandTowards(part)).iterator().hasNext()) return false;
            box = box.move(part);
        }
        return true;
    }

    private Vec3 follow(Vec3 from) {
        // Pull a straight segment to the most distant safe waypoint. Testing a short bounded
        // window also lets a pursuer change course quickly as a moving opponent rounds a corner.
        for (int i = Math.max(0, remaining - LOOKAHEAD); i < remaining; i++) {
            Vec3 point = center(route[i]);
            if (clear(from, point, clearance)) {
                remaining = i + 1;
                return point;
            }
        }
        return null;
    }

    private void scan(Player player, Vec3 from, Predicate<LivingEntity> building) {
        var world = player.level();
        var context = CollisionContext.of(player);
        var pos = new BlockPos.MutableBlockPos();
        int here = cell(from), cx = here % WIDTH, cz = here / WIDTH;
        int top = floor + (int)Math.ceil(player.getBbHeight());
        int pad = (int)Math.floor(radius + .5);
        for (int z = Math.max(0, cz - LOCAL); z <= Math.min(WIDTH - 1, cz + LOCAL); z++) {
            for (int x = Math.max(0, cx - LOCAL); x <= Math.min(WIDTH - 1, cx + LOCAL); x++) {
                int id = z * WIDTH + x;
                if (navigation.clearance[id] == 0) continue;
                int wx = minX + x, wz = minZ + z;
                boolean blocked = !world.hasChunk(wx >> 4, wz >> 4);
                if (!blocked) {
                    pos.set(wx, floor - 1, wz);
                    blocked = world.getBlockState(pos).getCollisionShape(world, pos, context).isEmpty();
                }
                for (int y = floor; !blocked && y < top; y++) {
                    pos.set(wx, y, wz);
                    var state = world.getBlockState(pos);
                    blocked = !state.isAir() && !state.getCollisionShape(world, pos, context).isEmpty();
                }
                if (blocked) reserve(id, pad);
            }
        }
        // Other monuments use their visible anchor. Live tower plinths remain solid even
        // before the anchor enters tracking range and when we walk flush against the rim.
        for (var unit : world.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(LOCAL, 2, LOCAL),
                building)) {
            if (!unit.isAlive()) continue;
            int id = cell(unit.position());
            if (id >= 0 && distance2(from, unit.position()) > (radius + 1) * (radius + 1)) reserve(id, pad);
        }
    }

    /** Rasterise the padded centres for A*. Path smoothing uses the exact circular sweep below. */
    private void reserveTowers() {
        double reach = TowerCollision.RADIUS + radius;
        for (Vec3 tower : towers) {
            double cx = tower.x - minX - .5, cz = tower.z - minZ - .5;
            for (int z = (int)Math.ceil(cz - reach); z <= cz + reach; z++) {
                for (int x = (int)Math.ceil(cx - reach); x <= cx + reach; x++) {
                    double dx = x - cx, dz = z - cz;
                    if (dx * dx + dz * dz > reach * reach) continue;
                    int id = SightMask.index(x, z);
                    if (id >= 0) inflated.set(id);
                }
            }
        }
    }

    private void reserve(int id, int pad) {
        obstacles.set(id);
        int x = id % WIDTH, z = id / WIDTH;
        for (int dz = -pad; dz <= pad; dz++) {
            int row = z + dz;
            if (row < 0 || row >= WIDTH) continue;
            inflated.set(row * WIDTH + Math.max(0, x - pad), row * WIDTH + Math.min(WIDTH, x + pad + 1));
        }
    }

    private boolean clear(Vec3 a, Vec3 b, double radius) {
        // Tower clipping is directional: allow escaping a close start, never reverse the ray.
        if (!towers.isEmpty() && (distance2(a, b) < 1.0e-12
                ? !TowerCollision.clear(towers, a, radius)
                : TowerCollision.clip(towers, a, b, radius) != b)) return false;
        return a.z > b.z ? clearGrid(b, a, radius) : clearGrid(a, b, radius);
    }

    /** Exact swept square against grid columns, including grazing diagonal corners. */
    private boolean clearGrid(Vec3 a, Vec3 b, double radius) {
        // A ray tangent to a wall must stay blocked as its starting point advances.
        // The half-block steering margin often lands precisely on an integer boundary.
        radius += 1.0e-7;
        double x = a.x - minX, z = a.z - minZ, dx = b.x - a.x, dz = b.z - a.z;
        if (z < radius || z + dz >= WIDTH - radius || Math.min(x, x + dx) < radius
                || Math.max(x, x + dx) >= WIDTH - radius) return false;
        int end = (int)Math.floor(z + dz + radius);
        for (int row = (int)Math.floor(z - radius); row <= end; row++) {
            double t0 = dz == 0 ? 0 : Math.max(0, (row - radius - z) / dz);
            double t1 = dz == 0 ? 1 : Math.min(1, (row + 1 + radius - z) / dz);
            double left = x + dx * t0, right = x + dx * t1;
            int first = (int)Math.floor(Math.min(left, right) - radius);
            int last = (int)Math.floor(Math.max(left, right) + radius);
            for (int col = first; col <= last; col++) {
                int id = row * WIDTH + col;
                if (navigation.clearance[id] == 0 || obstacles.get(id) || id == avoid) return false;
            }
        }
        return true;
    }

    private boolean walkable(int id) {
        return id >= 0 && id < CELLS && navigation.clearance[id] > radius + .5 && id != avoid && !inflated.get(id);
    }

    private int nearest(Vec3 at, boolean start) {
        int x = Math.clamp((int)Math.floor(at.x - minX), 0, WIDTH - 1);
        int z = Math.clamp((int)Math.floor(at.z - minZ), 0, WIDTH - 1);
        int best = -1;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (int r = 0; r <= 8; r++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dx = -r; dx <= r; dx++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    int id = SightMask.index(x + dx, z + dz);
                    if (!walkable(id)) continue;
                    Vec3 candidate = center(id);
                    double d = distance2(at, candidate);
                    if ((d < bestDistance || d == bestDistance && best >= 0
                            && distance2(previous, candidate) < distance2(previous, center(best)))
                            && (!start || clear(at, candidate, clearance))) {
                        best = id;
                        bestDistance = d;
                    }
                }
            }
            if (best >= 0) break;
        }
        return best;
    }

    private void find(Vec3 from, Vec3 destination) {
        remaining = 0;
        int start = nearest(from, true), goal = nearest(destination, false);
        if (start < 0 || goal < 0) return;
        Search work = WORK.get();
        work.begin();
        work.offer(start, -1, 0, goal, navigation);
        int best = start, closest = heuristic(start, goal, navigation);
        for (int budget = BUDGET; budget > 0 && !work.open.isEmpty(); budget--) {
            Node current = work.open.remove();
            int id = current.id;
            if (current.cost != work.cost[id]) continue;
            work.cost[id] = -1; // Closed for this search. Spend the budget on new ground.
            if (current.h < closest) {
                closest = current.h;
                best = id;
            }
            if (id == goal) break;
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    if (dx == 0 && dz == 0) continue;
                    int next = id + dx + dz * WIDTH;
                    if (!walkable(next)) continue;
                    boolean diagonal = dx != 0 && dz != 0;
                    if (diagonal && (!walkable(id + dx) || !walkable(id + dz * WIDTH))) continue;
                    int margin = navigation.clearance[next];
                    int proximity = margin == 1 ? 12 : margin == 2 ? 3 : 0;
                    int cost = current.cost + (diagonal ? 14 : 10) + proximity;
                    work.offer(next, id, cost, goal, navigation);
                }
            }
        }
        // A distant destination may need several bounded searches. Follow the best prefix now.
        if (best == start && distance2(from, center(start)) < .28 * .28) return;
        for (int id = best; id != -1; id = work.parent[id]) route[remaining++] = id;
    }

    /**
     * Each layout shares distance fields across rooms, bots and walk orders. Use the
     * two fountains on the bridge where there are no jungle camps.
     * The two standard hero widths both need a clear 3x3 neighbourhood at a cell
     * centre. An orthogonal flood through that footprint records which side of a
     * ridge leads to its opening, including the long detours around recessed pits.
     * Only immutable terrain enters the fields. A zero denotes an unreachable cell.
     */
    private static short[][] landmarks(MatchMap map, byte[] clearance) {
        var camps = map.camps();
        short[][] fields = new short[camps.isEmpty() ? 2 : camps.size()][CELLS];
        int[] queue = new int[CELLS];
        int[] steps = {-1, 1, -WIDTH, WIDTH};
        for (int i = 0; i < fields.length; i++) {
            Vec3 origin = camps.isEmpty() ? map.fountain(i) : camps.get(i).pos();
            int start = SightMask.index((int)Math.floor(origin.x) - map.centerX() + MatchMap.HALF,
                    (int)Math.floor(origin.z) - map.centerZ() + MatchMap.HALF);
            if (start < 0 || clearance[start] < 2) continue;
            short[] distance = fields[i];
            distance[start] = 1;
            queue[0] = start;
            for (int head = 0, tail = 1; head < tail; head++) {
                int cell = queue[head];
                for (int step : steps) {
                    int next = cell + step;
                    if (clearance[next] < 2 || distance[next] != 0) continue;
                    distance[next] = (short)(distance[cell] + 1);
                    queue[tail++] = next;
                }
            }
        }
        return fields;
    }

    private static int heuristic(int id, int goal, Navigation navigation) {
        int dx = Math.abs(id % WIDTH - goal % WIDTH), dz = Math.abs(id / WIDTH - goal / WIDTH);
        int estimate = 10 * Math.max(dx, dz) + 4 * Math.min(dx, dz);
        // Triangle inequality gives a lower bound on orthogonal steps. A diagonal
        // costs 14 and can cover at most two of those steps without cutting corners.
        for (short[] distance : navigation.landmarks) {
            if (distance[id] == 0 || distance[goal] == 0) continue;
            estimate = Math.max(estimate, Math.abs(distance[id] - distance[goal]) * 7);
        }
        return estimate;
    }

    private record Node(int id, int cost, int h) implements Comparable<Node> {
        @Override public int compareTo(Node other) {
            int order = Integer.compare(cost * 5 + h * 6, other.cost * 5 + other.h * 6);
            return order == 0 ? Integer.compare(h, other.h) : order;
        }
    }

    /** One reusable scratch grid per thread, never retained by individual actors. */
    private static final class Search {
        final int[] cost = new int[CELLS], parent = new int[CELLS], seen = new int[CELLS];
        final PriorityQueue<Node> open = new PriorityQueue<>();
        int serial;

        void begin() {
            open.clear();
            if (++serial == 0) {
                Arrays.fill(seen, 0);
                serial = 1;
            }
        }

        void offer(int id, int previous, int distance, int goal, Navigation navigation) {
            if (seen[id] == serial && cost[id] <= distance) return;
            seen[id] = serial;
            cost[id] = distance;
            parent[id] = previous;
            open.add(new Node(id, distance, heuristic(id, goal, navigation)));
        }
    }

    private int cell(Vec3 point) {
        return SightMask.index((int)Math.floor(point.x - minX), (int)Math.floor(point.z - minZ));
    }

    private Vec3 center(int id) {
        return new Vec3(minX + id % WIDTH + .5, floor, minZ + id / WIDTH + .5);
    }

    private static double distance2(Vec3 a, Vec3 b) {
        double dx = a.x - b.x, dz = a.z - b.z;
        return dx * dx + dz * dz;
    }

    /** Chebyshev distance fits the native AABB. Bridge void and stone both block movement. */
    private static byte[] clearance(SightMask.Terrain terrain) {
        byte[] result = new byte[CELLS];
        Arrays.fill(result, Byte.MAX_VALUE);
        int[] queue = new int[CELLS];
        int count = 0;
        for (int i = 0; i < CELLS; i++) {
            if (!terrain.wall(i)) continue;
            result[i] = 0;
            queue[count++] = i;
        }
        for (int i = 0; i < count; i++) {
            int cell = queue[i];
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    int id = SightMask.index(cell % WIDTH + dx, cell / WIDTH + dz);
                    if (id < 0 || result[id] != Byte.MAX_VALUE) continue;
                    result[id] = (byte)(result[cell] + 1);
                    queue[count++] = id;
                }
            }
        }
        return result;
    }
}
