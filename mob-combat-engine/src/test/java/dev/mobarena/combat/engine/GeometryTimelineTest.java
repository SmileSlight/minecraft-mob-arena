package dev.mobarena.combat.engine;

import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.api.actor.ActorId;
import dev.mobarena.combat.api.actor.ActorKind;
import dev.mobarena.combat.api.geometry.Aabb;
import dev.mobarena.combat.api.geometry.CollisionSpace;
import dev.mobarena.combat.api.geometry.ProjectileHit;
import dev.mobarena.combat.api.geometry.ProjectileSpec;
import dev.mobarena.combat.api.geometry.TargetBox;
import dev.mobarena.combat.api.geometry.Vec3;
import dev.mobarena.combat.api.skill.CancelReason;
import dev.mobarena.combat.api.skill.SkillActions;
import dev.mobarena.combat.api.skill.SkillDefinition;
import dev.mobarena.combat.api.skill.SkillExecution;
import dev.mobarena.combat.api.skill.SkillPhase;
import dev.mobarena.combat.engine.geometry.SweptAabb;
import dev.mobarena.combat.engine.geometry.VirtualProjectile;
import dev.mobarena.combat.engine.skill.OwnedResourcePool;
import dev.mobarena.combat.engine.skill.SkillClock;
import dev.mobarena.combat.engine.skill.SkillPipeline;
import dev.mobarena.combat.engine.tick.CombatTicker;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.Test;
import static org.junit.Assert.*;

public class GeometryTimelineTest {
    @Test public void continuousSweepFindsFastCrossingAndRejectsParallelMisses() {
        var bounds = new Aabb(new Vec3(5, -.5, -.5), new Vec3(6, .5, .5));
        assertEquals(.5, SweptAabb.intersectionFraction(Vec3.ZERO, new Vec3(10, 0, 0), bounds, 0).orElseThrow(), 1e-9);
        assertTrue(SweptAabb.intersectionFraction(new Vec3(0, 2, 0), new Vec3(10, 2, 0), bounds, 0).isEmpty());
        assertEquals(0, SweptAabb.intersectionFraction(new Vec3(5.5, 0, 0), new Vec3(5.5, 0, 0), bounds, 0).orElseThrow(), 0.0);
        assertEquals(.4, SweptAabb.intersectionFraction(new Vec3(10, 0, 0), Vec3.ZERO, bounds, 0).orElseThrow(), 1e-9);
    }

    @Test public void virtualProjectileOrdersContactsAndStopsAtWallBeforeTargetsBehindIt() {
        var guard = MainThreadGuard.ownerThread(); var scope = Fixtures.scope(guard);
        var front = new TargetBox(new ActorId(UUID.randomUUID()), new Aabb(new Vec3(2, -.5, -.5), new Vec3(2.5, .5, .5)), scope.lease());
        var behind = new TargetBox(new ActorId(UUID.randomUUID()), new Aabb(new Vec3(8, -.5, -.5), new Vec3(9, .5, .5)), scope.lease());
        var worldId = UUID.randomUUID(); var hits = new ArrayList<ProjectileHit>();
        var world = new CollisionSpace() {
            @Override public double blockFraction(UUID id, Vec3 from, Vec3 to, double radius) { assertEquals(worldId, id); return .4; }
            @Override public Iterable<TargetBox> targets(UUID id, Aabb swept) { return List.of(behind, front, front); }
        };
        var spec = new ProjectileSpec(worldId, Vec3.ZERO, new Vec3(10, 0, 0), 0, 0, 20, 10, 3);
        var projectile = new VirtualProjectile(guard, spec, 0, scope, hits::add);
        projectile.step(1, world);
        assertEquals(1, hits.size()); assertEquals(front.actor(), hits.getFirst().target());
        assertEquals(4, projectile.position().x(), 1e-9); assertFalse(projectile.active());
    }

    @Test public void virtualProjectileRequiresConsecutiveTicksAndExpiresByScopeAndLifetime() {
        var guard = MainThreadGuard.ownerThread(); var scope = Fixtures.scope(guard);
        var world = new CollisionSpace() {
            @Override public double blockFraction(UUID id, Vec3 from, Vec3 to, double radius) { return Double.POSITIVE_INFINITY; }
            @Override public Iterable<TargetBox> targets(UUID id, Aabb swept) { return List.of(); }
        };
        var spec = new ProjectileSpec(UUID.randomUUID(), Vec3.ZERO, new Vec3(1, 0, 0), 0, 0, 10, 2, 1);
        var projectile = new VirtualProjectile(guard, spec, 0, scope, hit -> fail("unexpected hit"));
        assertThrows(IllegalArgumentException.class, () -> projectile.step(2, world));
        projectile.step(1, world); assertTrue(projectile.active());
        projectile.step(2, world); assertFalse(projectile.active()); assertEquals(2, projectile.position().x(), 0.0);
        var cancelled = new VirtualProjectile(guard, spec, 0, scope, hit -> fail("unexpected hit"));
        scope.close(); assertFalse(cancelled.active());
    }

    @Test public void timelineAdvancesWindupActiveRecoveryAndFinishesWithoutOrphanScope() {
        var guard = MainThreadGuard.ownerThread(); var scope = Fixtures.scope(guard);
        var ticker = new CombatTicker(guard); var actor = Fixtures.actor(guard, scope, ActorKind.PLAYER);
        var pipeline = new SkillPipeline(guard, ticker); var phases = new ArrayList<SkillPhase>();
        var result = pipeline.tryCast(actor, new SkillDefinition("q", 2, 2, 1, 10, 10),
                new SkillClock(guard), new OwnedResourcePool(guard, 100, 100), () -> true, new SkillActions() {
                    @Override public void enter(SkillExecution execution, SkillPhase phase) { phases.add(phase); }
                });
        assertTrue(result.accepted()); assertEquals(SkillPhase.WINDUP, result.execution().phase());
        ticker.tick(); ticker.tick(); assertEquals(SkillPhase.ACTIVE, result.execution().phase());
        ticker.tick(); ticker.tick(); assertEquals(SkillPhase.RECOVERY, result.execution().phase());
        ticker.tick(); assertEquals(SkillPhase.FINISHED, result.execution().phase());
        assertTrue(result.execution().scope().closed());
        assertEquals(List.of(SkillPhase.WINDUP, SkillPhase.ACTIVE, SkillPhase.RECOVERY, SkillPhase.FINISHED), phases);
    }

    @Test public void instantCastEntersActiveImmediatelyAndScopeCancelCannotRefundResourceOrCd() {
        var guard = MainThreadGuard.ownerThread(); var scope = Fixtures.scope(guard);
        var ticker = new CombatTicker(guard); var actor = Fixtures.actor(guard, scope, ActorKind.PLAYER);
        var resource = new OwnedResourcePool(guard, 100, 100); var clock = new SkillClock(guard);
        var definition = new SkillDefinition("q", 0, 10, 0, 20, 10, true, true, true, 1, 0);
        var result = new SkillPipeline(guard, ticker).tryCast(actor, definition, clock, resource, () -> true, new SkillActions() {});
        assertEquals(SkillPhase.ACTIVE, result.execution().phase());
        actor.classScope().close();
        assertEquals(SkillPhase.CANCELLED, result.execution().phase());
        assertEquals(90, resource.current(), 0.0); assertEquals(20, clock.readyAt());
    }

    @Test public void explicitCancellationRefundIsAppliedOnlyOnceAndCanRespectUninterruptibleWindup() {
        var guard = MainThreadGuard.ownerThread(); var scope = Fixtures.scope(guard);
        var ticker = new CombatTicker(guard); var actor = Fixtures.actor(guard, scope, ActorKind.PLAYER);
        var resource = new OwnedResourcePool(guard, 100, 100); var clock = new SkillClock(guard);
        var definition = new SkillDefinition("q", 5, 2, 2, 10, 10, false, true, true, .5, .5);
        var execution = new SkillPipeline(guard, ticker).tryCast(actor, definition, clock, resource, () -> true, new SkillActions() {}).execution();
        assertFalse(execution.cancel(CancelReason.CONTROL));
        assertTrue(execution.cancel(CancelReason.MANUAL)); assertFalse(execution.cancel(CancelReason.MANUAL));
        assertEquals(95, resource.current(), 0.0); assertEquals(5, clock.readyAt()); assertTrue(execution.scope().closed());
    }

    @Test public void finishingCallbackFailureStillDisposesTimeline() {
        var guard = MainThreadGuard.ownerThread(); var scope = Fixtures.scope(guard);
        var ticker = new CombatTicker(guard); var actor = Fixtures.actor(guard, scope, ActorKind.PLAYER);
        var result = new SkillPipeline(guard, ticker).tryCast(actor, new SkillDefinition("q", 0, 1, 0, 0, 0),
                new SkillClock(guard), new OwnedResourcePool(guard, 0, 0), () -> true, new SkillActions() {
                    @Override public void enter(SkillExecution execution, SkillPhase phase) { if (phase == SkillPhase.FINISHED) throw new IllegalStateException("expected"); }
                });
        assertThrows(IllegalStateException.class, ticker::tick);
        assertTrue(result.execution().scope().closed()); ticker.tick();
    }
}
