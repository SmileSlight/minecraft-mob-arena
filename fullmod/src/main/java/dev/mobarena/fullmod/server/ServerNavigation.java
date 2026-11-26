package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import dev.mobarena.combat.api.scope.ScopeLease;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.movement.MotionCurve;
import dev.mobarena.fullmod.platform.NativeCombatActor;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Server-approved walking intent. Native player movement follows a bounded route, without teleport loops. */
public final class ServerNavigation {
    private static final double MAX_RANGE = 32, HALF_WIDTH = .3, HEIGHT = 1.8;
    private static final int MAX_SEARCH = 512, MAX_ROUTE = 64;
    private static final Map<UUID, Plan> PLANS = new HashMap<>();
    private static final Map<UUID, Long> REQUESTS = new HashMap<>(), CORRECTIONS = new HashMap<>();
    private static long searchTick = -1;
    private static int searches;

    private static final class Plan {
        final ServerPlayer player;
        final ServerLevel world;
        final ScopeLease lease;
        final long revision;
        final Vec3 destination;
        final boolean attackMove, explicit;
        int sequence;
        long until, sent, routed, budgetTick = -1;
        double spent;
        LivingEntity target;
        Vec3 routedGoal, pathOrigin;
        List<Vec3> path = List.of();
        boolean attacking, attackStarted;
        Plan(ServerPlayer player, int sequence, Vec3 destination, boolean attackMove, LivingEntity target) {
            this.player = player; world = player.level(); this.sequence = sequence; this.destination = destination;
            this.attackMove = attackMove; this.target = target; explicit = target != null;
            revision = ArenaCatalog.snapshot().revision(); lease = NativeCombatActor.get(player).classScope().lease();
            until = ArenaServer.now() + 400;
        }
    }

    private record Search(BlockPos position, double cost, double estimate) {}

    private ServerNavigation() {}

    static void request(ServerPlayer player, Wire.Navigate request) {
        long now = ArenaServer.now();
        if (!CombatSettings.leagueControls(player) || !ArenaServer.active(player) || !player.isAlive() || player.isSpectator()
                || player.containerMenu != player.inventoryMenu || player.isPassenger()
                || (ServerControl.flags(player) & Wire.CONTROL_MOVE) != 0 || ServerMotion.active(player)) return;
        var combat = ArenaServer.combat(player);
        if (combat == null) return;
        var current = PLANS.get(player.getUUID());
        if (current != null && current.attackStarted && !combat.drawing()) {
            cancel(player);
            current = null;
        }
        Vec3 point = new Vec3(request.x(), request.y(), request.z());
        if (!MotionCurve.finite(point)) { keepCurrent(player, current, request.sequence(), now); return; }
        LivingEntity target = request.target() >= 0 && player.level().getEntity(request.target()) instanceof LivingEntity living
                && player.distanceToSqr(living) <= MAX_RANGE * MAX_RANGE && ServerAutoTarget.visible(player, living) ? living : null;
        boolean replacingAttack = target == null && !request.attackMove()
                && valid(current) && (current.target != null || current.attackMove);
        // A ground move can interrupt an attack immediately, even within the click throttle.
        if (!replacingAttack && now - REQUESTS.getOrDefault(player.getUUID(), -10L) < 2) {
            keepCurrent(player, current, request.sequence(), now); return;
        }
        REQUESTS.put(player.getUUID(), now);
        if (target == null && (player.position().distanceToSqr(point) > MAX_RANGE * MAX_RANGE
                || !loaded(player.level(), point) || !CombatVision.region(player, point))) {
            keepCurrent(player, current, request.sequence(), now); return;
        }
        // Repeated orders on the same target do not restart a draw.
        if (target != null && valid(current) && current.explicit && current.target == target) {
            keepCurrent(player, current, request.sequence(), now); return;
        }
        Vec3 goal = target == null ? floor(player, point) : player.position();
        if (target != null && ServerAutoTarget.basicDirection(player, target) == null) goal = approach(player, target);
        if (goal == null && replacingAttack) {
            cancel(player);
            keepCurrent(player, null, request.sequence(), now);
            return;
        }
        if (goal == null || current == null && PLANS.size() >= 256) {
            keepCurrent(player, current, request.sequence(), now); return;
        }
        cancel(player);
        var plan = new Plan(player, request.sequence(), goal, request.attackMove(), target);
        PLANS.put(player.getUUID(), plan);
        update(plan, now, true);
    }

    public static LivingEntity target(ServerPlayer player) {
        var plan = PLANS.get(player.getUUID());
        return valid(plan) && plan.attacking && ServerAutoTarget.visible(player, plan.target) ? plan.target : null;
    }

    private static boolean valid(Plan plan) {
        return plan != null && plan.player.isAlive() && !plan.player.isRemoved() && !plan.player.isSpectator()
                && !plan.player.hasDisconnected() && plan.player.level() == plan.world && !plan.player.isPassenger()
                && ArenaServer.active(plan.player) && CombatSettings.leagueControls(plan.player)
                && plan.revision == ArenaCatalog.snapshot().revision() && plan.lease.valid()
                && plan.until > ArenaServer.now();
    }

    public static void tick(MinecraftServer server) {
        for (var plan : List.copyOf(PLANS.values())) {
            if (!valid(plan) || server.getPlayerList().getPlayer(plan.player.getUUID()) != plan.player
                    || (ServerControl.flags(plan.player) & Wire.CONTROL_MOVE) != 0 || ServerMotion.active(plan.player)) {
                cancel(plan.player); continue;
            }
            update(plan, ArenaServer.now(), false);
        }
    }

    private static void update(Plan plan, long now, boolean force) {
        var player = plan.player;
        var combat = ArenaServer.combat(player);
        if (combat == null || plan.attackStarted && !combat.drawing()) { cancel(player); return; }
        if (plan.target != null && (!ServerAutoTarget.visible(player, plan.target)
                || player.distanceToSqr(plan.target) > MAX_RANGE * MAX_RANGE)) {
            if (plan.explicit) { cancel(player); return; }
            combat.stop();
            plan.target = null; plan.attacking = false; plan.attackStarted = false;
        }
        if (plan.target == null && plan.attackMove) plan.target = ServerAutoTarget.basicTarget(player);
        boolean ready = plan.target != null && ServerAutoTarget.basicDirection(player, plan.target) != null;
        if (ready) {
            if (!plan.attacking || !plan.path.isEmpty() || force) {
                plan.attacking = true; plan.path = List.of(); send(plan, now);
            }
            if (!plan.attackStarted) plan.attackStarted = combat.tap(now, null);
        } else {
            if (plan.attacking) { plan.attacking = false; plan.attackStarted = false; combat.stop(); force = true; }
            Vec3 goal = plan.target == null ? plan.destination : approach(player, plan.target);
            if (goal == null) { cancel(player); return; }
            if (plan.target == null && horizontal(player.position(), goal) < .12 && Math.abs(player.getY() - goal.y) < 1) {
                cancel(player); return;
            }
            boolean reroute = force || plan.path.isEmpty() || now - plan.routed >= 10
                    && (plan.routedGoal == null || horizontal(goal, plan.routedGoal) > .6 || !nextFree(plan));
            if (reroute) {
                var route = route(player, goal, now);
                if (route.isEmpty()) { cancel(player); return; }
                plan.path = route; plan.pathOrigin = player.position(); plan.routedGoal = goal; plan.routed = now; send(plan, now);
            }
        }
        if (now - plan.sent >= 40) send(plan, now);
    }

    private static boolean nextFree(Plan plan) {
        for (var point : plan.path) if (horizontal(point, plan.player.position()) > .15)
            return positionFree(plan.player, point);
        return true;
    }

    private static void send(Plan plan, long now) {
        plan.until = now + 400; plan.sent = now;
        var json = new JsonArray();
        for (var point : plan.path) { var node = new JsonArray(); node.add(point.x); node.add(point.y); node.add(point.z); json.add(node); }
        if (ServerPlayNetworking.canSend(plan.player, Wire.NavPath.TYPE)) ServerPlayNetworking.send(plan.player,
                new Wire.NavPath(plan.player.getId(), plan.sequence, plan.revision, 400,
                        plan.target == null ? -1 : plan.target.getId(), plan.attacking, json.toString()));
    }

    private static boolean loaded(ServerLevel world, Vec3 point) {
        return point.y >= world.getMinY() && point.y + HEIGHT < world.getMaxY()
                && world.hasChunkAt(BlockPos.containing(point)) && world.getWorldBorder().isWithinBounds(box(point));
    }

    private static AABB box(Vec3 point) {
        return new AABB(point.x - HALF_WIDTH, point.y + .002, point.z - HALF_WIDTH,
                point.x + HALF_WIDTH, point.y + HEIGHT, point.z + HALF_WIDTH);
    }

    public static boolean positionFree(ServerPlayer player, Vec3 point) {
        if (!MotionCurve.finite(point) || !loaded(player.level(), point) || !CombatVision.region(player, point)) return false;
        var box = box(point);
        for (int x = ((int)Math.floor(box.minX)) >> 4; x <= ((int)Math.floor(box.maxX)) >> 4; x++)
            for (int z = ((int)Math.floor(box.minZ)) >> 4; z <= ((int)Math.floor(box.maxZ)) >> 4; z++)
                if (!player.level().hasChunk(x, z)) return false;
        return player.level().noCollision(player, box);
    }

    private static boolean standable(ServerPlayer player, Vec3 point) {
        return positionFree(player, point) && !player.level().noCollision(player, box(point).move(0, -.07, 0))
                && player.level().getFluidState(BlockPos.containing(point)).isEmpty();
    }

    private static Vec3 floor(ServerPlayer player, Vec3 requested) {
        if (!loaded(player.level(), requested)) return null;
        var hit = ArenaFields.clip(player, requested.add(0, 1.05, 0), requested.add(0, -3.05, 0));
        if (hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS || hit.getDirection() != net.minecraft.core.Direction.UP) return null;
        Vec3 point = hit.getLocation();
        return standable(player, point) ? point : null;
    }

    private static Vec3 approach(ServerPlayer player, LivingEntity target) {
        Vec3 away = player.position().subtract(target.position()).multiply(1, 0, 1).normalize();
        if (away.lengthSqr() < .01) away = new Vec3(0, 0, -1);
        double distance = Math.clamp(ArenaServer.stat(player, "attack_range") - .5, .9, 24);
        for (double angle : new double[]{0, .15, -.15, .35, -.35, .7, -.7, 1.2, -1.2, Math.PI}) {
            double c = Math.cos(angle), s = Math.sin(angle);
            Vec3 direction = new Vec3(away.x * c - away.z * s, 0, away.z * c + away.x * s);
            for (double fraction : new double[]{1, .75, .5}) {
                Vec3 point = target.position().add(direction.scale(distance * fraction));
                Vec3 floor = floor(player, point);
                if (floor != null && ServerAutoTarget.basicDirectionFrom(player, target, floor) != null) return floor;
            }
        }
        return null;
    }

    private static boolean segmentFree(ServerPlayer player, Vec3 from, Vec3 to) {
        int steps = Math.clamp((int)Math.ceil(from.distanceTo(to) / .2), 1, 256);
        for (int i = 1; i <= steps; i++) if (!positionFree(player, from.lerp(to, i / (double)steps))) return false;
        return true;
    }

    private static boolean transitionFree(ServerPlayer player, Vec3 from, Vec3 to) {
        double rise = to.y - from.y;
        if (Math.abs(rise) > 1.05) return false;
        if (rise > .1) return positionFree(player, from.add(0, rise + .02, 0))
                && segmentFree(player, from.add(0, rise + .02, 0), to.add(0, .02, 0));
        if (rise < -.1) return segmentFree(player, from, to.add(0, -rise, 0)) && positionFree(player, to);
        return segmentFree(player, from, to);
    }

    private static List<Vec3> route(ServerPlayer player, Vec3 goal, long now) {
        if (searchTick != now) { searchTick = now; searches = 0; }
        if (++searches > 8) return List.of();
        Vec3 start = player.position();
        if (Math.abs(goal.y - start.y) < .1 && walkingSegment(player, start, goal)) return List.of(goal);
        BlockPos first = BlockPos.containing(start), last = BlockPos.containing(goal);
        var open = new PriorityQueue<Search>(Comparator.comparingDouble(Search::estimate));
        var costs = new HashMap<BlockPos, Double>();
        var parents = new HashMap<BlockPos, BlockPos>();
        var positions = new HashMap<BlockPos, Vec3>(); positions.put(first, start);
        open.add(new Search(first, 0, heuristic(first, last))); costs.put(first, 0.0);
        BlockPos result = null;
        int visited = 0;
        while (!open.isEmpty() && visited++ < MAX_SEARCH) {
            var current = open.remove();
            if (current.cost > costs.getOrDefault(current.position, Double.POSITIVE_INFINITY)) continue;
            if (current.position.getX() == last.getX() && current.position.getZ() == last.getZ()
                    && Math.abs(current.position.getY() - last.getY()) <= 1) { result = current.position; break; }
            Vec3 from = positions.get(current.position);
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                for (int dy : new int[]{0, 1, -1}) {
                    var candidate = current.position.offset(dx, dy, dz); Vec3 point = floor(player, feet(candidate));
                    if (point == null || Math.abs(point.y - from.y) > 1.05) continue;
                    var next = BlockPos.containing(point);
                    if (horizontal(start, point) > MAX_RANGE * MAX_RANGE
                            || !transitionFree(player, from, point)) continue;
                    double cost = current.cost + Math.hypot(dx, dz) + Math.abs(dy) * .4;
                    if (cost >= costs.getOrDefault(next, Double.POSITIVE_INFINITY)) continue;
                    costs.put(next, cost); parents.put(next, current.position); positions.put(next, point);
                    open.add(new Search(next, cost, cost + heuristic(next, last)));
                    break;
                }
            }
        }
        if (result == null) return List.of();
        var path = new ArrayList<Vec3>();
        for (var node = result; !node.equals(first); node = parents.get(node)) {
            if (node == null || path.size() >= MAX_ROUTE) return List.of();
            path.add(positions.get(node));
        }
        java.util.Collections.reverse(path);
        if (!path.isEmpty() && path.size() < MAX_ROUTE && transitionFree(player, path.getLast(), goal)) path.add(goal);
        return List.copyOf(path);
    }

    private static boolean walkingSegment(ServerPlayer player, Vec3 from, Vec3 to) {
        if (!segmentFree(player, from, to)) return false;
        int steps = Math.max(1, (int)Math.ceil(from.distanceTo(to) / .5));
        for (int i = 1; i <= steps; i++) if (!standable(player, from.lerp(to, i / (double)steps))) return false;
        return true;
    }

    private static Vec3 feet(BlockPos pos) { return new Vec3(pos.getX() + .5, pos.getY(), pos.getZ() + .5); }
    private static double heuristic(BlockPos a, BlockPos b) { return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ()) + Math.abs(a.getY() - b.getY()) * .4; }
    private static double horizontal(Vec3 a, Vec3 b) { return a.subtract(b).horizontalDistanceSqr(); }

    /** The vanilla packet path remains authoritative; requests cannot create motion outside the approved corridor. */
    public static ServerboundMovePlayerPacket clamp(ServerPlayer player, ServerboundMovePlayerPacket packet) {
        if (!CombatSettings.leagueControls(player) || !ArenaServer.active(player) || !packet.hasPosition() || ServerMotion.active(player)
                || !Double.isFinite(packet.getX(0)) || !Double.isFinite(packet.getY(0)) || !Double.isFinite(packet.getZ(0))) return packet;
        Vec3 from = player.position(), proposed = new Vec3(packet.getX(from.x), packet.getY(from.y), packet.getZ(from.z));
        var plan = PLANS.get(player.getUUID());
        double distance = Math.sqrt(horizontal(from, proposed));
        Vec3 impulse = player.getDeltaMovement().multiply(1, 0, 1);
        double nativeSpeed = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
        boolean external = impulse.length() > Math.max(.32, nativeSpeed * 3.2)
                && proposed.subtract(from).multiply(1, 0, 1).dot(impulse) > 0;
        boolean walking = valid(plan) && !plan.attacking && !plan.path.isEmpty();
        long now = ArenaServer.now();
        double budget = Math.max(.12, player.getAttributeValue(Attributes.MOVEMENT_SPEED) * 2.6 + .06)
                + (external ? impulse.length() : 0);
        if (walking && plan.budgetTick != now) { plan.budgetTick = now; plan.spent = 0; }
        boolean corridor = walking && corridor(plan, proposed);
        boolean withinBudget = distance + (walking ? plan.spent : 0) <= budget;
        boolean allowed = distance < .015 || (corridor || external) && withinBudget
                && positionFree(player, proposed) && segmentFree(player, from, proposed);
        if (allowed) { if (walking) plan.spent += distance; return packet; }
        if (now - CORRECTIONS.getOrDefault(player.getUUID(), -10L) >= 5) {
            CORRECTIONS.put(player.getUUID(), now);
            // Brake at attack range and keep approved routes when packets bunch in one server tick.
            if (!(valid(plan) && plan.attacking) && !(corridor && !withinBudget)) cancel(player);
            ServerMotion.correct(player);
        }
        return new ServerboundMovePlayerPacket.PosRot(from.x, packet.getY(from.y), from.z,
                packet.getYRot(player.getYRot()), packet.getXRot(player.getXRot()), packet.isOnGround(), packet.horizontalCollision());
    }

    private static boolean corridor(Plan plan, Vec3 point) {
        Vec3 from = plan.pathOrigin == null ? plan.player.position() : plan.pathOrigin;
        for (var to : plan.path) {
            Vec3 segment = to.subtract(from).multiply(1, 0, 1);
            double amount = segment.lengthSqr() < .00001 ? 0 : Math.clamp(point.subtract(from).dot(segment) / segment.lengthSqr(), 0, 1);
            if (horizontal(point, from.add(segment.scale(amount))) < .64 && Math.abs(point.y - to.y) < 1.6) return true;
            from = to;
        }
        return false;
    }

    public static Input clampInput(ServerPlayer player, Input input) {
        if (!CombatSettings.leagueControls(player) || !ArenaServer.active(player)) return input;
        var plan = PLANS.get(player.getUUID());
        boolean walk = valid(plan) && !plan.attacking && !plan.path.isEmpty();
        return new Input(walk && input.forward(), walk && input.backward(), walk && input.left(), walk && input.right(),
                walk && input.jump(), input.shift(), false);
    }

    public static void cancel(ServerPlayer player) {
        var plan = PLANS.remove(player.getUUID());
        if (plan == null) return;
        var combat = ArenaServer.combat(player); if (combat != null) combat.stop();
        if (!player.hasDisconnected() && ServerPlayNetworking.canSend(player, Wire.NavPath.TYPE)) ServerPlayNetworking.send(player,
                new Wire.NavPath(player.getId(), plan.sequence, plan.revision, 0, -1, false, "[]"));
    }

    private static void keepCurrent(ServerPlayer player, Plan plan, int sequence, long now) {
        if (valid(plan)) {
            plan.sequence = sequence;
            send(plan, now);
        } else if (ServerPlayNetworking.canSend(player, Wire.NavPath.TYPE)) ServerPlayNetworking.send(player,
                new Wire.NavPath(player.getId(), sequence, ArenaCatalog.snapshot().revision(), 0, -1, false, "[]"));
    }

    static void forget(ServerPlayer player) { cancel(player); REQUESTS.remove(player.getUUID()); CORRECTIONS.remove(player.getUUID()); }
    static void clear() { for (var plan : List.copyOf(PLANS.values())) cancel(plan.player); PLANS.clear(); REQUESTS.clear(); CORRECTIONS.clear(); }
}
