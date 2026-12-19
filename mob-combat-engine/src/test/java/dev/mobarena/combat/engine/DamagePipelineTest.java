package dev.mobarena.combat.engine;

import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.api.actor.ActorKind;
import dev.mobarena.combat.api.damage.DamageCommit;
import dev.mobarena.combat.api.damage.DamagePhase;
import dev.mobarena.combat.api.damage.DamageRequest;
import dev.mobarena.combat.api.damage.DamageType;
import dev.mobarena.combat.api.event.ActorDeathEvent;
import dev.mobarena.combat.api.event.DamageResolvedEvent;
import dev.mobarena.combat.api.stat.SourceKey;
import dev.mobarena.combat.api.stat.Stats;
import dev.mobarena.combat.engine.damage.DamagePipeline;
import dev.mobarena.combat.engine.damage.ShieldStack;
import dev.mobarena.combat.engine.event.ScopedEventBus;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class DamagePipelineTest {
    @Test public void everyActorKindIncludingOrdinaryMobsUsesTheSamePipeline() {
        var guard = MainThreadGuard.ownerThread(); var scope = Fixtures.scope(guard);
        var pipeline = new DamagePipeline(guard);
        for (var kind : ActorKind.values()) {
            var actor = Fixtures.actor(guard, scope, kind);
            var prepared = pipeline.prepare(new DamageRequest(null, actor, 10, DamageType.TRUE, new SourceKey("environment"), 0));
            assertTrue(pipeline.commit(prepared, DamageCommit.owned(0)).landed());
            assertEquals(kind, actor.kind()); assertEquals(90, actor.health().snapshot().health(), 0.0);
        }
    }

    @Test public void cancelledPreparationDoesNotSpendShieldsHitIntervalsOrHealth() {
        var guard = MainThreadGuard.ownerThread(); var scope = Fixtures.scope(guard);
        var attacker = Fixtures.actor(guard, scope, ActorKind.PLAYER);
        var target = Fixtures.actor(guard, scope, ActorKind.DUMMY);
        var pipeline = new DamagePipeline(guard);
        pipeline.shields(target.id()).add(new SourceKey("buff:shield"), 40, 100, target.actorScope());
        var request = new DamageRequest(attacker, target, 60, DamageType.PHYSICAL, new SourceKey("skill:q"), 0, 5, false, 1, false, false, attacker.classScope().lease());
        var prepared = pipeline.prepare(request);
        assertEquals(40, prepared.absorbedDamage(), 0.0); assertEquals(20, prepared.healthDamage(), 0.0);
        assertEquals(100, target.health().snapshot().health(), 0.0);
        prepared.cancel("protection"); assertFalse(pipeline.commit(prepared, DamageCommit.owned(0)).landed());
        assertEquals(40, pipeline.shields(target.id()).available(0), 0.0);
        assertEquals(100, target.health().snapshot().health(), 0.0);
        assertTrue(pipeline.hitIntervals().ready(request, 0));
    }

    @Test public void committedDamageUsesArmorShieldsAndPerCasterSourceIntervals() {
        var guard = MainThreadGuard.ownerThread(); var scope = Fixtures.scope(guard);
        var attacker = Fixtures.actor(guard, scope, ActorKind.PLAYER);
        var target = Fixtures.actor(guard, scope, ActorKind.SUMMON);
        target.stats().setBase(Stats.ARMOR, 100);
        var pipeline = new DamagePipeline(guard);
        pipeline.shields(target.id()).add(new SourceKey("buff:shield"), 40, 100, target.actorScope());
        var request = new DamageRequest(attacker, target, 100, DamageType.PHYSICAL, new SourceKey("skill:q"), 0, 5, false, 1, false, false, attacker.classScope().lease());
        var prepared = pipeline.prepare(request); assertEquals(50, prepared.previewDamage(), 0.0);
        var result = pipeline.commit(prepared, DamageCommit.owned(0));
        assertTrue(result.landed()); assertEquals(10, result.healthDamage(), 0.0); assertEquals(90, target.health().snapshot().health(), 0.0);
        assertFalse(pipeline.prepare(request).valid());
        var other = Fixtures.actor(guard, scope, ActorKind.PLAYER);
        assertTrue(pipeline.prepare(new DamageRequest(other, target, 10, DamageType.PHYSICAL, request.source(), 1)).valid());
        assertFalse(pipeline.commit(prepared, DamageCommit.owned(1)).landed());
    }

    @Test public void nativeObservedCommitNeverAppliesHealthAgainAndPublishesFatalResult() {
        var guard = MainThreadGuard.ownerThread(); var scope = Fixtures.scope(guard);
        var bus = new ScopedEventBus(guard); var deaths = new ArrayList<ActorDeathEvent>();
        var damages = new ArrayList<DamageResolvedEvent>();
        bus.subscribe(ActorDeathEvent.class, 0, deaths::add, scope); bus.subscribe(DamageResolvedEvent.class, 0, damages::add, scope);
        var attacker = Fixtures.actor(guard, scope, ActorKind.PLAYER);
        var target = Fixtures.actor(guard, scope, ActorKind.DUMMY);
        var pipeline = new DamagePipeline(guard, bus);
        var request = new DamageRequest(attacker, target, 100, DamageType.TRUE, new SourceKey("skill:r"), 0, 0, false, 1, true, false, attacker.classScope().lease());
        var result = pipeline.commit(pipeline.prepare(request), DamageCommit.nativeObserved(0, 100, 20, 0));
        assertTrue(result.killed()); assertEquals(1, deaths.size()); assertEquals(1, damages.size());
        assertEquals(100, target.health().snapshot().health(), 0.0); assertEquals(0, target.health().snapshot().revision());
    }

    @Test public void sourceReselectionInvalidatesPreparedDamage() {
        var guard = MainThreadGuard.ownerThread(); var scope = Fixtures.scope(guard);
        var attacker = Fixtures.actor(guard, scope, ActorKind.PLAYER);
        var target = Fixtures.actor(guard, scope, ActorKind.PLAYER);
        var pipeline = new DamagePipeline(guard);
        var prepared = pipeline.prepare(new DamageRequest(attacker, target, 50, DamageType.TRUE, new SourceKey("skill:q"), 0));
        attacker.classScope().close(); attacker.replaceClassScope(attacker.actorScope().child("new-class"));
        assertFalse(pipeline.commit(prepared, DamageCommit.owned(0)).landed());
        assertEquals(100, target.health().snapshot().health(), 0.0);
    }

    @Test public void allSevenPhasesRunInOrderAndHealthHookCanPreventDeath() {
        var guard = MainThreadGuard.ownerThread(); var scope = Fixtures.scope(guard);
        var attacker = Fixtures.actor(guard, scope, ActorKind.PLAYER);
        var target = Fixtures.actor(guard, scope, ActorKind.DUMMY);
        var pipeline = new DamagePipeline(guard); var phases = new ArrayList<DamagePhase>();
        for (var phase : DamagePhase.values()) pipeline.register(phase, 0, frame -> phases.add(phase), scope);
        pipeline.commit(pipeline.prepare(new DamageRequest(attacker, target, 200, DamageType.TRUE, new SourceKey("skill:r"), 0)), DamageCommit.owned(0));
        assertEquals(Arrays.asList(DamagePhase.values()), phases);
        var protectedTarget = Fixtures.actor(guard, scope, ActorKind.DUMMY);
        pipeline.register(DamagePhase.HEALTH, -1, frame -> frame.minimumHealth(1), protectedTarget.classScope());
        var guarded = pipeline.commit(pipeline.prepare(new DamageRequest(attacker, protectedTarget, 200, DamageType.TRUE, new SourceKey("skill:r"), 0)), DamageCommit.owned(0));
        assertFalse(guarded.killed()); assertEquals(1, protectedTarget.health().snapshot().health(), 0.0);
    }

    @Test public void nativeAdapterCanReadHealthFloorWithoutChangingRawPreview() {
        var guard = MainThreadGuard.ownerThread(); var scope = Fixtures.scope(guard);
        var target = Fixtures.actor(guard, scope, ActorKind.PLAYER);
        var pipeline = new DamagePipeline(guard);
        var request = new DamageRequest(null, target, 200, DamageType.TRUE, new SourceKey("native"), 0);
        var ordinary = pipeline.prepare(request);
        assertEquals(0, ordinary.minimumHealth(), 0.0); assertEquals(100, ordinary.healthDamage(), 0.0);
        pipeline.register(DamagePhase.HEALTH, 0, frame -> frame.minimumHealth(35), target.classScope());
        var protectedHit = pipeline.prepare(request);
        assertTrue(protectedHit.valid()); assertEquals(35, protectedHit.minimumHealth(), 0.0);
        assertEquals(200, protectedHit.previewDamage(), 0.0); assertEquals(65, protectedHit.healthDamage(), 0.0);
        var observed = pipeline.commit(protectedHit, DamageCommit.nativeObserved(0, 65, 0, 35));
        assertTrue(observed.landed()); assertFalse(observed.killed()); assertEquals(35, observed.remainingHealth(), 0.0);
        assertEquals(100, target.health().snapshot().health(), 0.0);
    }

    @Test public void environmentalDamageLeavesResistanceAndCriticalMitigationToNativeAdapter() {
        var guard = MainThreadGuard.ownerThread(); var scope = Fixtures.scope(guard);
        var attacker = Fixtures.actor(guard, scope, ActorKind.PLAYER);
        var target = Fixtures.actor(guard, scope, ActorKind.PLAYER);
        attacker.stats().setBase(Stats.CRIT_CHANCE, 1); attacker.stats().setBase(Stats.CRIT_MULTIPLIER, 3);
        target.stats().setBase(Stats.ARMOR, 500); target.stats().setBase(Stats.MAGIC_RESIST, 500);
        var pipeline = new DamagePipeline(guard);
        var request = new DamageRequest(attacker, target, 60, DamageType.ENVIRONMENT,
                new SourceKey("native:fire"), 0, 0, true, 0, true, false, attacker.classScope().lease());
        var prepared = pipeline.prepare(request);
        assertEquals(60, prepared.previewDamage(), 0.0); assertFalse(prepared.critical());
        assertEquals(60, DamagePipeline.previewDamage(60, DamageType.ENVIRONMENT, 500, 10), 0.0);
        var observed = pipeline.commit(prepared, DamageCommit.nativeObserved(0, 24, 0, 76));
        assertTrue(observed.landed()); assertEquals(DamageType.ENVIRONMENT, observed.type());
        assertEquals(24, observed.healthDamage(), 0.0); assertEquals(76, observed.remainingHealth(), 0.0);
        assertFalse(observed.critical()); assertEquals(100, target.health().snapshot().health(), 0.0);
    }

    @Test public void shieldPlansConsumeExpiryOrderAndRejectChangedLayers() {
        var guard = MainThreadGuard.ownerThread(); var scope = Fixtures.scope(guard); var stack = new ShieldStack(guard);
        stack.add(new SourceKey("long"), 30, 100, scope);
        stack.add(new SourceKey("short"), 20, 50, scope);
        var plan = stack.prepare(25, 0); assertTrue(stack.commit(plan, 25, 0));
        assertEquals(25, stack.available(51), 0.0);
        var stale = stack.prepare(5, 0); stack.add(new SourceKey("new"), 5, 80, scope);
        assertFalse(stack.commit(stale, 5, 0));
    }

    @Test public void targetClassCleanupInvalidatesPreparationBeforeItsRevisionChanges() {
        var guard = MainThreadGuard.ownerThread(); var scope = Fixtures.scope(guard);
        var attacker = Fixtures.actor(guard, scope, ActorKind.PLAYER);
        var target = Fixtures.actor(guard, scope, ActorKind.PLAYER);
        var pipeline = new DamagePipeline(guard);
        var prepared = pipeline.prepare(new DamageRequest(attacker, target, 10, DamageType.TRUE, new SourceKey("skill:q"), 0));
        target.classScope().close();
        assertFalse(prepared.valid()); assertFalse(pipeline.commit(prepared, DamageCommit.owned(0)).landed());
        assertEquals(100, target.health().snapshot().health(), 0.0);
    }

    @Test public void postHookReselectionStopsOldHooksButStillBroadcastsCommittedResult() {
        var guard = MainThreadGuard.ownerThread(); var scope = Fixtures.scope(guard);
        var attacker = Fixtures.actor(guard, scope, ActorKind.PLAYER);
        var target = Fixtures.actor(guard, scope, ActorKind.PLAYER);
        var bus = new ScopedEventBus(guard); var events = new ArrayList<DamageResolvedEvent>();
        bus.subscribe(DamageResolvedEvent.class, 0, events::add, scope);
        var pipeline = new DamagePipeline(guard, bus);
        pipeline.register(DamagePhase.POST_DAMAGE, 0, frame -> {
            attacker.classScope().close(); attacker.replaceClassScope(attacker.actorScope().child("new-class"));
        }, scope);
        pipeline.register(DamagePhase.POST_DAMAGE, 1, frame -> fail("old-life post hook"), scope);
        var result = pipeline.commit(pipeline.prepare(new DamageRequest(attacker, target, 10, DamageType.TRUE, new SourceKey("skill:q"), 0)), DamageCommit.owned(0));
        assertTrue(result.landed()); assertEquals(1, events.size()); assertEquals(90, target.health().snapshot().health(), 0.0);
    }

    @Test public void recursivePostDamageIsBounded() {
        var guard = MainThreadGuard.ownerThread(); var scope = Fixtures.scope(guard);
        var attacker = Fixtures.actor(guard, scope, ActorKind.PLAYER);
        var target = Fixtures.actor(guard, scope, ActorKind.PLAYER);
        var pipeline = new DamagePipeline(guard); var results = new ArrayList<dev.mobarena.combat.api.damage.DamageResult>();
        pipeline.register(DamagePhase.POST_DAMAGE, 0, frame -> {
            var request = frame.request();
            var reflection = new DamageRequest(request.target(), request.attacker(), 1, DamageType.TRUE, new SourceKey("passive:reflect"), 0);
            results.add(pipeline.commit(pipeline.prepare(reflection), DamageCommit.owned(0)));
        }, scope);
        pipeline.commit(pipeline.prepare(new DamageRequest(attacker, target, 1, DamageType.TRUE, new SourceKey("basic"), 0)), DamageCommit.owned(0));
        assertEquals(64, results.size()); assertEquals(1, results.stream().filter(result -> !result.landed()).count());
        assertEquals(68, attacker.health().snapshot().health(), 0.0); assertEquals(68, target.health().snapshot().health(), 0.0);
    }

    @Test public void fatalNativeObservationIsReportedOncePerLifeAndActorCloseRemovesState() {
        var guard = MainThreadGuard.ownerThread(); var scope = Fixtures.scope(guard);
        var attacker = Fixtures.actor(guard, scope, ActorKind.PLAYER);
        var target = Fixtures.actor(guard, scope, ActorKind.PLAYER);
        var bus = new ScopedEventBus(guard); var deaths = new ArrayList<ActorDeathEvent>();
        bus.subscribe(ActorDeathEvent.class, 0, deaths::add, scope);
        var pipeline = new DamagePipeline(guard, bus);
        var request = new DamageRequest(attacker, target, 100, DamageType.TRUE, new SourceKey("skill:r"), 0, 0, false, 1, true, false, null);
        var first = pipeline.prepare(request); var second = pipeline.prepare(request);
        assertTrue(pipeline.commit(first, DamageCommit.nativeObserved(0, 100, 0, 0)).killed());
        assertFalse(pipeline.commit(second, DamageCommit.nativeObserved(0, 100, 0, 0)).landed());
        assertEquals(1, deaths.size()); assertFalse(pipeline.prepare(request).valid());
        target.classScope().close(); target.replaceClassScope(target.actorScope().child("respawn"));
        assertTrue(pipeline.prepare(request).valid());
        var stack = pipeline.shields(target.id()); stack.add(new SourceKey("shield"), 10, 100, target.actorScope());
        target.actorScope().close(); assertEquals(0, stack.available(0), 0.0);
    }
}
