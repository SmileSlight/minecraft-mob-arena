package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.engine.EnginePhysics;
import java.util.ArrayDeque;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Movement for NoAI summons. Path queries do not run native goals or native attacks. */
final class SummonMotion {
    private static final Set<String> AIR = Set.of("minecraft:bee", "minecraft:vex", "minecraft:blaze",
            "minecraft:ghast", "minecraft:allay", "minecraft:phantom");
    private static final int PATH_DISTANCE = 24, PATH_MARGIN = 8, MAX_PATHS_PER_TICK = 8;
    private static long budgetTick = Long.MIN_VALUE;
    private static int pathsThisTick;
    private static final ArrayDeque<SummonMotion> REQUESTS = new ArrayDeque<>();
    private final Mob mob;
    private final boolean flying;
    private final PathNavigation navigation;
    private Path path;
    private Vec3 pathGoal;
    private Vec3 requestedGoal;
    private long nextPath;
    private boolean queued, closed;

    SummonMotion(Mob mob, String type) {
        this.mob = mob;
        flying = AIR.contains(type);
        navigation = flying ? new FlyingPathNavigation(mob, mob.level()) : mob.getNavigation();
        navigation.setCanFloat(true);
    }

    boolean flying() { return flying; }

    void tick(Vec3 goal, double stopDistance, double speed, boolean canMove, long now) {
        Vec3 steering = Vec3.ZERO;
        if (canMove && goal != null && finite(goal)) {
            Vec3 delta = goal.subtract(mob.position());
            double distance = delta.horizontalDistance();
            if (distance > stopDistance || flying && Math.abs(delta.y) > .12) {
                Vec3 waypoint = waypoint(goal, now);
                Vec3 toward = waypoint.subtract(mob.position());
                double horizontal = toward.horizontalDistance();
                double step = Math.min(speed, Math.max(0, distance - stopDistance));
                if (flying) {
                    if (distance <= stopDistance)
                        steering = new Vec3(0, Math.clamp(delta.y, -speed, speed), 0);
                    else if (toward.lengthSqr() > .0001)
                        steering = toward.normalize().scale(Math.min(speed, Math.max(distance - stopDistance, Math.abs(delta.y))));
                } else if (horizontal > .001) {
                    steering = toward.multiply(1, 0, 1).scale(step / horizontal);
                    if (mob.onGround() && toward.y > .35 && horizontal < 1.8)
                        mob.setDeltaMovement(mob.getDeltaMovement().x, Math.max(EnginePhysics.scaleJumpPower(mob.level(), .42F), mob.getDeltaMovement().y), mob.getDeltaMovement().z);
                    else if (mob.isInWater() && toward.y > .15)
                        mob.setDeltaMovement(mob.getDeltaMovement().x, Math.max(EngineClock.perLegacyTickToEngine(.12), mob.getDeltaMovement().y), mob.getDeltaMovement().z);
                }
            } else clearPath();
        } else clearPath();
        move(steering);
    }

    /** A decoy rush is a straight collision-limited movement, not a native horse goal. */
    void rush(Vec3 direction, double speed, boolean canMove) {
        clearPath();
        Vec3 horizontal = direction.multiply(1, 0, 1);
        move(canMove && finite(horizontal) && horizontal.lengthSqr() > .0001
                ? horizontal.normalize().scale(speed) : Vec3.ZERO);
    }

    private Vec3 waypoint(Vec3 goal, long now) {
        if ((pathGoal == null || pathGoal.distanceToSqr(goal) > 1 || now >= nextPath)
                && (flying || mob.onGround() || mob.isInWater())) {
            requestedGoal = goal;
            if (!queued) { queued = true; REQUESTS.addLast(this); }
        }
        processPaths();
        if (path != null) {
            while (!path.isDone()) {
                Vec3 next = path.getNextEntityPos(mob);
                if (flying) next = next.add(0, goal.y - Math.floor(goal.y), 0);
                Vec3 delta = next.subtract(mob.position());
                boolean reached = flying ? delta.lengthSqr() < .36
                        : delta.horizontalDistanceSqr() < .36 && Math.abs(delta.y) < .65;
                if (!reached) return next;
                path.advance();
            }
        }
        // No path (or an exhausted partial path) may never grant a route through blocks.
        Vec3 shortStep = goal.subtract(mob.position());
        if (!flying) shortStep = shortStep.multiply(1, 0, 1);
        if (shortStep.lengthSqr() > 1) shortStep = shortStep.normalize();
        var swept = mob.getBoundingBox().expandTowards(shortStep);
        return loaded(swept) && mob.level().getWorldBorder().isWithinBounds(swept) && mob.level().noCollision(mob, swept)
                ? goal : mob.position();
    }

    private static void processPaths() {
        if (REQUESTS.isEmpty()) return;
        // All rooms share this server-tick budget, but each queued unit owns its retry clock.
        long raw = ArenaServer.now();
        if (budgetTick != raw) { budgetTick = raw; pathsThisTick = 0; }
        // FIFO also serves older requests before a frequently retargeting unit can enqueue again.
        while (pathsThisTick < MAX_PATHS_PER_TICK && !REQUESTS.isEmpty()) {
            SummonMotion motion = REQUESTS.removeFirst();
            motion.queued = false;
            Vec3 goal = motion.requestedGoal;
            motion.requestedGoal = null;
            if (motion.closed || goal == null || !motion.mob.isAlive() || motion.mob.isRemoved()) continue;
            // Drop stale work without consuming budget. The first active tick can enqueue a fresh goal.
            if (MatchRooms.paused(motion.mob)) continue;
            pathsThisTick++;
            motion.path = motion.pathAreaLoaded()
                    ? motion.navigation.createPath(BlockPos.containing(goal), 0, PATH_DISTANCE) : null;
            motion.pathGoal = goal;
            motion.nextPath = MatchRooms.localTime(motion.mob, raw) + EngineClock.legacyTicksToEngine(10)
                    + Math.floorMod(motion.mob.getId(), 3 * EngineClock.scale());
        }
    }

    private boolean pathAreaLoaded() {
        // Native PathNavigationRegion reads a square of maxDistance + its eight-block margin.
        // Verify that square before querying; never load a chunk to chase a target.
        int radius = PATH_DISTANCE + PATH_MARGIN;
        var at = mob.blockPosition();
        for (int x = (at.getX() - radius) >> 4; x <= (at.getX() + radius) >> 4; x++)
            for (int z = (at.getZ() - radius) >> 4; z <= (at.getZ() + radius) >> 4; z++)
                if (!mob.level().hasChunkAt(new BlockPos(x << 4, at.getY(), z << 4))) return false;
        return true;
    }

    private void move(Vec3 steering) {
        Vec3 velocity = mob.getDeltaMovement();
        if (!finite(velocity)) velocity = Vec3.ZERO;
        // Steering is applied once by move(), never stored as momentum for the next tick.
        // Real knockback remains in deltaMovement and decays independently of root/stun.
        Vec3 external = new Vec3(Math.clamp(velocity.x, -2, 2), Math.clamp(velocity.y, -2, 2), Math.clamp(velocity.z, -2, 2));
        double dy = external.y + steering.y;
        if (!flying && mob.onGround() && dy <= 0) dy = -.001;
        Vec3 step = new Vec3(steering.x + external.x, dy, steering.z + external.z);
        AABB swept = mob.getBoundingBox().expandTowards(step).inflate(.001);
        if (!loaded(swept) || !mob.level().getWorldBorder().isWithinBounds(swept)) {
            clearPath();
            mob.setDeltaMovement(Vec3.ZERO);
            return;
        }
        Vec3 before = mob.position();
        boolean oldNoPhysics = mob.noPhysics;
        try {
            mob.noPhysics = false;
            mob.move(MoverType.SELF, step);
        } finally { mob.noPhysics = oldNoPhysics; }
        Vec3 actual = mob.position().subtract(before);
        double drag = EnginePhysics.scaleDrag(mob.level(), .8F);
        double vDrag = EnginePhysics.scaleDrag(mob.level(), .98F);
        double gravity = mob.isNoGravity() ? 0 : EnginePhysics.scaleGravity(mob.level(), mob.getGravity());
        double vx = Math.abs(actual.x - step.x) > .0001 ? 0 : external.x * drag;
        double vz = Math.abs(actual.z - step.z) > .0001 ? 0 : external.z * drag;
        double vy = Math.abs(actual.y - step.y) > .0001 || !flying && mob.onGround() && dy <= 0 ? 0
                : flying ? external.y * drag : (dy - gravity) * vDrag;
        mob.setDeltaMovement(vx, vy, vz);
        if (actual.lengthSqr() > .000001) mob.hurtMarked = true;
        if (steering.horizontalDistanceSqr() > .000001) {
            float yaw = (float)Math.toDegrees(Math.atan2(-steering.x, steering.z));
            mob.setYRot(yaw); mob.setYHeadRot(yaw); mob.yBodyRot = yaw;
        }
    }

    private boolean loaded(AABB box) {
        int minX = BlockPos.containing(box.minX, box.minY, box.minZ).getX() >> 4;
        int maxX = BlockPos.containing(box.maxX, box.maxY, box.maxZ).getX() >> 4;
        int minZ = BlockPos.containing(box.minX, box.minY, box.minZ).getZ() >> 4;
        int maxZ = BlockPos.containing(box.maxX, box.maxY, box.maxZ).getZ() >> 4;
        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++)
            if (!mob.level().hasChunkAt(new BlockPos(x << 4, mob.blockPosition().getY(), z << 4))) return false;
        return true;
    }

    private static boolean finite(Vec3 vector) {
        return Double.isFinite(vector.x) && Double.isFinite(vector.y) && Double.isFinite(vector.z);
    }

    private void clearPath() {
        path = null; pathGoal = null; requestedGoal = null;
        if (queued) { REQUESTS.remove(this); queued = false; }
    }
    void close() { closed = true; clearPath(); navigation.stop(); }
}
