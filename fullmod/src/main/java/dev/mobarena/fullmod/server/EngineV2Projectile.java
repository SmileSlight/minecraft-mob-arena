package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.engine.EngineClock;
import java.util.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Shared travelling linear projectile & delayed-landing scheduler for Engine V2 hooks, skillshots,
 * and arcing potion/hive lobs so hit/pull/CC always resolves on actual visual contact instead of tick 0.
 */
final class EngineV2Projectile {
    @FunctionalInterface
    interface HitCallback {
        /** Return true to consume the projectile (stop immediately), false to continue piercing. */
        boolean onHit(LivingEntity enemy, Vec3 contactPoint, long now);
    }

    @FunctionalInterface
    interface FinishCallback {
        void onFinish(Vec3 endPoint, boolean hitEnemy, boolean hitWall, long now);
    }

    @FunctionalInterface
    interface TimedCallback {
        void run(ServerPlayer owner, long now);
    }

    @FunctionalInterface
    interface StepCallback {
        void onStep(ServerPlayer owner, Vec3 pos, long now);
    }

    private static final class Shot {
        final ServerPlayer owner;
        Vec3 pos;
        final Vec3 dir;
        final double maxRange;
        final double speedPerLegacyTick;
        final double width;
        final boolean stopOnWall;
        final HitCallback onHit;
        final FinishCallback onFinish;
        final StepCallback onStep;
        final Set<UUID> hit = new HashSet<>();
        double traveled;
        boolean finished;

        Shot(ServerPlayer owner, Vec3 origin, Vec3 dir, double maxRange, double speedPerLegacyTick,
             double width, boolean stopOnWall, HitCallback onHit, FinishCallback onFinish, StepCallback onStep) {
            this.owner = owner;
            this.pos = origin;
            this.dir = dir;
            this.maxRange = maxRange;
            this.speedPerLegacyTick = speedPerLegacyTick;
            this.width = width;
            this.stopOnWall = stopOnWall;
            this.onHit = onHit;
            this.onFinish = onFinish;
            this.onStep = onStep;
        }
    }

    private static final class Delayed {
        final long fireAt;
        final TimedCallback action;

        Delayed(long fireAt, TimedCallback action) {
            this.fireAt = fireAt;
            this.action = action;
        }
    }

    private static final Map<UUID, List<Shot>> SHOTS = new HashMap<>();
    private static final Map<UUID, List<Delayed>> DELAYED = new HashMap<>();

    private EngineV2Projectile() {}

    static void launch(ServerPlayer owner, Vec3 origin, Vec3 dir, double maxRange, double speedPerLegacyTick,
                       double width, boolean stopOnWall, HitCallback onHit, FinishCallback onFinish) {
        launch(owner, origin, dir, maxRange, speedPerLegacyTick, width, stopOnWall, onHit, onFinish, null);
    }

    static void launch(ServerPlayer owner, Vec3 origin, Vec3 dir, double maxRange, double speedPerLegacyTick,
                       double width, boolean stopOnWall, HitCallback onHit, FinishCallback onFinish, StepCallback onStep) {
        if (owner == null || origin == null || dir == null) return;
        Vec3 flat = dir.multiply(1, 0, 1);
        if (flat.lengthSqr() < 1e-6) return;
        Vec3 unit = flat.normalize();
        SHOTS.computeIfAbsent(owner.getUUID(), k -> new ArrayList<>())
                .add(new Shot(owner, origin, unit, Math.max(0.5, maxRange),
                        Math.max(0.25, speedPerLegacyTick), Math.max(0.25, width), stopOnWall, onHit, onFinish, onStep));
    }

    static void schedule(ServerPlayer owner, long fireAt, TimedCallback action) {
        if (owner == null || action == null) return;
        DELAYED.computeIfAbsent(owner.getUUID(), k -> new ArrayList<>()).add(new Delayed(fireAt, action));
    }

    static void tick(ServerPlayer owner, long now) {
        if (owner == null) return;
        UUID id = owner.getUUID();
        List<Shot> shots = SHOTS.get(id);
        if (shots != null && !shots.isEmpty()) {
            // Snapshot size so callbacks that spawn secondary shots never CME
            List<Shot> active = new ArrayList<>(shots);
            for (Shot s : active) {
                if (s.finished) continue;
                if (!owner.isAlive() || owner.isRemoved() || owner.isSpectator()) {
                    s.finished = true;
                    continue;
                }
                double step = Math.min(s.maxRange - s.traveled, EngineClock.perLegacyTickToEngine(s.speedPerLegacyTick));
                if (step <= 1e-4) {
                    s.finished = true;
                    if (s.onFinish != null) s.onFinish.onFinish(s.pos, false, false, now);
                    continue;
                }
                Vec3 next = s.pos.add(s.dir.scale(step));
                boolean hitWall = false;
                if (s.stopOnWall) {
                    var clip = ArenaFields.clip(owner, s.pos, next);
                    if (clip.getType() != HitResult.Type.MISS) {
                        next = clip.getLocation();
                        hitWall = true;
                    }
                }
                List<LivingEntity> candidates = EngineV2Mechanics.enemiesOnLine(owner, s.pos, next, s.width);
                candidates.sort(Comparator.comparingDouble(e -> e.position().distanceToSqr(s.pos)));
                boolean stoppedByEnemy = false;
                Vec3 stopPoint = next;
                for (LivingEntity enemy : candidates) {
                    if (!s.hit.add(enemy.getUUID())) continue;
                    Vec3 contact = enemy.getBoundingBox().getCenter();
                    if (s.onHit != null && s.onHit.onHit(enemy, contact, now)) {
                        stoppedByEnemy = true;
                        stopPoint = contact;
                        break;
                    }
                }
                s.traveled += s.pos.distanceTo(stopPoint);
                s.pos = stopPoint;
                if (stoppedByEnemy) {
                    s.finished = true;
                    if (s.onFinish != null) s.onFinish.onFinish(stopPoint, true, false, now);
                } else if (hitWall || s.traveled >= s.maxRange - 1e-3) {
                    s.finished = true;
                    if (s.onFinish != null) s.onFinish.onFinish(stopPoint, false, hitWall, now);
                } else if (s.onStep != null) {
                    s.onStep.onStep(owner, stopPoint, now);
                }
            }
            shots.removeIf(s -> s.finished);
            if (shots.isEmpty()) SHOTS.remove(id);
        }

        List<Delayed> delayed = DELAYED.get(id);
        if (delayed != null && !delayed.isEmpty()) {
            List<Delayed> ready = new ArrayList<>();
            delayed.removeIf(d -> {
                if (now >= d.fireAt) {
                    ready.add(d);
                    return true;
                }
                return false;
            });
            if (delayed.isEmpty()) DELAYED.remove(id);
            for (Delayed d : ready) {
                if (owner.isAlive() && !owner.isRemoved()) d.action.run(owner, now);
            }
        }
    }

    static void clearPlayer(ServerPlayer owner) {
        if (owner == null) return;
        SHOTS.remove(owner.getUUID());
        DELAYED.remove(owner.getUUID());
    }

    static void reset() {
        SHOTS.clear();
        DELAYED.clear();
    }
}
