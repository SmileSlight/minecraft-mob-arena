package dev.mobarena.combat.engine;

import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.api.actor.ActorKind;
import dev.mobarena.combat.api.actor.HealthBackend;
import dev.mobarena.combat.api.advancement.ClassNode;
import dev.mobarena.combat.api.advancement.ClassProfile;
import dev.mobarena.combat.api.advancement.MigrationPolicy;
import dev.mobarena.combat.api.advancement.SkillBinding;
import dev.mobarena.combat.api.advancement.SkillProgress;
import dev.mobarena.combat.api.advancement.SkillSlot;
import dev.mobarena.combat.api.stat.SourceKey;
import dev.mobarena.combat.api.stat.StatModifier;
import dev.mobarena.combat.api.stat.Stats;
import dev.mobarena.combat.engine.actor.MutableCombatActor;
import dev.mobarena.combat.engine.advancement.AdvancementTransaction;
import dev.mobarena.combat.engine.advancement.ClassState;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import static org.junit.Assert.*;

public class AdvancementTransactionTest {
    private static final SkillSlot Q = new SkillSlot("q"), W = new SkillSlot("w"), E = new SkillSlot("e"), R = new SkillSlot("r");

    @Test public void advancementPreservesHostileModifiersHpRatioAndAllFourSkillPolicies() {
        var guard = MainThreadGuard.ownerThread(); var match = Fixtures.scope(guard);
        var actor = Fixtures.actor(guard, match, ActorKind.PLAYER);
        actor.health().commit(actor.health().snapshot(), 50, 100);
        var oldScope = actor.classScope(); var oldSource = new SourceKey(oldScope.id());
        actor.stats().put(new StatModifier(oldSource, Stats.ARMOR, StatModifier.Operation.FLAT, 10));
        actor.stats().put(new StatModifier(new SourceKey("enemy:curse"), Stats.ARMOR, StatModifier.Operation.FLAT, -8));
        var count = new AtomicInteger(); oldScope.onClose(count::incrementAndGet);
        var old = new ClassProfile("base", 5, 0, Map.of(
                Q, new SkillProgress("q", 3, 100, 75), W, new SkillProgress("w", 4, 60, 50), R, new SkillProgress("r", 2, 80, 45)));
        var state = new ClassState(guard, old, oldSource);
        var target = new ClassNode("advanced", "base", 5, Map.of(Stats.HEALTH, 200d, Stats.ARMOR, 20d), Map.of(
                Q, new SkillBinding("q-evolved", MigrationPolicy.EVOLVE, 4, 80, 1),
                W, new SkillBinding("w-replaced", MigrationPolicy.REPLACE, 4, 30, 1),
                E, new SkillBinding("e-new", MigrationPolicy.UNLOCK, 4, 40, 1),
                R, new SkillBinding("r", MigrationPolicy.INHERIT, 4, 80, 1)));
        var result = new AdvancementTransaction(guard).advance(actor, state, target, id -> true, 25);
        assertTrue(result.committed()); assertEquals(1, count.get()); assertTrue(oldScope.closed());
        assertEquals(100, actor.health().snapshot().health(), 0.0); assertEquals(200, actor.health().snapshot().maximum(), 0.0);
        assertEquals(12, actor.stats().value(Stats.ARMOR), 0.0); assertEquals(3, state.profile().skillPoints());
        assertEquals(3, state.profile().skills().get(Q).rank()); assertEquals(65, state.profile().skills().get(Q).readyAt());
        assertEquals(1, state.profile().skills().get(W).rank()); assertEquals(50, state.profile().skills().get(W).readyAt());
        assertEquals(25, state.profile().skills().get(E).readyAt()); assertEquals(45, state.profile().skills().get(R).readyAt());
        assertTrue(actor.stats().modifiers().stream().anyMatch(m -> m.source().value().equals("enemy:curse")));
        assertFalse(actor.classScope().closed());
    }

    @Test public void invalidOrLockedBranchLeavesCurrentClassUntouched() {
        var guard = MainThreadGuard.ownerThread(); var match = Fixtures.scope(guard); var actor = Fixtures.actor(guard, match, ActorKind.PLAYER);
        var state = new ClassState(guard, new ClassProfile("base", 5, 0, Map.of()), new SourceKey(actor.classScope().id()));
        var oldScope = actor.classScope(); var target = new ClassNode("advanced", "wrong-parent", 5, Map.of(Stats.HEALTH, 200d), Map.of());
        assertFalse(new AdvancementTransaction(guard).advance(actor, state, target, id -> true, 0).committed());
        target = new ClassNode("advanced", "base", 5, Map.of(Stats.HEALTH, 200d), Map.of());
        assertFalse(new AdvancementTransaction(guard).advance(actor, state, target, id -> false, 0).committed());
        assertSame(oldScope, actor.classScope()); assertFalse(oldScope.closed()); assertEquals(100, actor.health().snapshot().health(), 0.0);
    }

    @Test public void healthBackendRejectionOccursBeforeDestructiveCleanup() {
        var guard = MainThreadGuard.ownerThread(); var match = Fixtures.scope(guard); var original = Fixtures.actor(guard, match, ActorKind.PLAYER);
        var rejected = new HealthBackend() {
            @Override public Snapshot snapshot() { return new Snapshot(50, 100, 0); }
            @Override public boolean commit(Snapshot expected, double health, double maximum) { return false; }
        };
        var actor = new MutableCombatActor(guard, original.id(), original.kind(), original.stats(), rejected, original.actorScope());
        var oldScope = actor.classScope();
        var state = new ClassState(guard, new ClassProfile("base", 5, 0, Map.of()), new SourceKey(oldScope.id()));
        var target = new ClassNode("advanced", "base", 5, Map.of(Stats.HEALTH, 200d), Map.of());
        var result = new AdvancementTransaction(guard).advance(actor, state, target, id -> true, 0);
        assertFalse(result.committed()); assertFalse(oldScope.closed()); assertSame(oldScope, actor.classScope());
        assertEquals("base", state.profile().classId()); assertEquals(100, actor.stats().value(Stats.HEALTH), 0.0);
    }

    @Test public void cleanupFailureIsReportedWithoutLeavingTheActorHalfAdvanced() {
        var guard = MainThreadGuard.ownerThread(); var match = Fixtures.scope(guard); var actor = Fixtures.actor(guard, match, ActorKind.PLAYER);
        var state = new ClassState(guard, new ClassProfile("base", 5, 0, Map.of()), new SourceKey(actor.classScope().id()));
        actor.classScope().onClose(() -> { throw new IllegalStateException("expected"); });
        var target = new ClassNode("advanced", "base", 5, Map.of(Stats.HEALTH, 200d), Map.of());
        var result = new AdvancementTransaction(guard).advance(actor, state, target, id -> true, 0);
        assertTrue(result.committed()); assertEquals(1, result.callbackFailures().size());
        assertEquals("advanced", state.profile().classId()); assertFalse(actor.classScope().closed());
    }

    @Test public void thrownHealthCommitKeepsTheOldClassAndReportsFailure() {
        var guard = MainThreadGuard.ownerThread(); var match = Fixtures.scope(guard); var original = Fixtures.actor(guard, match, ActorKind.PLAYER);
        var backend = new HealthBackend() {
            @Override public Snapshot snapshot() { return new Snapshot(50, 100, 0); }
            @Override public boolean commit(Snapshot expected, double health, double maximum) { throw new IllegalStateException("expected"); }
        };
        var actor = new MutableCombatActor(guard, original.id(), original.kind(), original.stats(), backend, original.actorScope());
        var oldScope = actor.classScope(); var state = new ClassState(guard, new ClassProfile("base", 5, 0, Map.of()), new SourceKey(oldScope.id()));
        var result = new AdvancementTransaction(guard).advance(actor, state, new ClassNode("advanced", "base", 5, Map.of(Stats.HEALTH, 200d), Map.of()), id -> true, 0);
        assertFalse(result.committed()); assertEquals(1, result.callbackFailures().size());
        assertSame(oldScope, actor.classScope()); assertFalse(oldScope.closed()); assertEquals("base", state.profile().classId());
    }
}
