package dev.mobarena.combat.engine;

import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.api.Registration;
import dev.mobarena.combat.api.tick.TickPhase;
import dev.mobarena.combat.engine.tick.CombatTicker;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import static org.junit.Assert.*;

public class ScopeTickerTest {
    @Test public void hierarchyInvalidatesLeasesAndDisposesEachResourceOnce() {
        var guard = MainThreadGuard.ownerThread();
        var match = Fixtures.scope(guard);
        var actor = match.child("actor");
        var profession = actor.child("class");
        var lease = profession.lease();
        var order = new ArrayList<String>();
        actor.onClose(() -> order.add("actor"));
        Registration handle = profession.onClose(() -> order.add("class"));
        match.close(); handle.close(); match.close();
        assertFalse(lease.valid());
        assertEquals(List.of("class", "actor"), order);
    }

    @Test public void cleanupContinuesAfterAResourceFails() {
        var scope = Fixtures.scope(MainThreadGuard.ownerThread());
        var output = new ArrayList<String>();
        scope.onClose(() -> output.add("earlier"));
        scope.onClose(() -> { throw new IllegalStateException("expected"); });
        scope.onClose(() -> output.add("later"));
        assertThrows(IllegalStateException.class, scope::close);
        assertEquals(List.of("later", "earlier"), output);
        assertTrue(scope.closed());
    }

    @Test public void phasesHaveStableOrder() {
        var guard = MainThreadGuard.ownerThread();
        var ticker = new CombatTicker(guard);
        var scope = Fixtures.scope(guard);
        var phases = new ArrayList<TickPhase>();
        for (TickPhase phase : TickPhase.values()) ticker.register(phase, phase.name(), tick -> phases.add(phase), scope);
        ticker.tick();
        assertEquals(Arrays.asList(TickPhase.values()), phases);
        assertEquals(TickPhase.NETWORK_FLUSH, phases.getLast());
        assertEquals(1, ticker.currentTick());
    }

    @Test public void mutationDuringTickIsDeferredButCancellationIsImmediate() {
        var guard = MainThreadGuard.ownerThread();
        var ticker = new CombatTicker(guard);
        var scope = Fixtures.scope(guard);
        var output = new ArrayList<String>();
        Registration doomed = ticker.register(TickPhase.SKILL, "old", tick -> output.add("old"), scope);
        ticker.register(TickPhase.INPUT, "input", tick -> {
            if (tick == 1) {
                doomed.close();
                ticker.register(TickPhase.STATUS, "new", ignored -> output.add("new"), scope);
                ticker.afterTicks(0, TickPhase.INPUT, scope, () -> output.add("next"));
            }
        }, scope);
        ticker.tick(); assertTrue(output.isEmpty());
        ticker.tick(); assertEquals(List.of("next", "new"), output);
    }

    @Test public void closedScopeSuppressesDelayedTasks() {
        var guard = MainThreadGuard.ownerThread();
        var ticker = new CombatTicker(guard);
        var scope = Fixtures.scope(guard);
        ticker.afterTicks(1, scope, () -> fail("closed scope callback"));
        scope.close(); ticker.tick();
    }

    @Test public void offThreadMutationIsRejected() throws InterruptedException {
        var ticker = new CombatTicker(MainThreadGuard.ownerThread());
        var failure = new AtomicReference<Throwable>();
        var thread = new Thread(() -> { try { ticker.tick(); } catch (Throwable ex) { failure.set(ex); } });
        thread.start(); thread.join();
        assertTrue("Expected IllegalStateException, got " + failure.get(), failure.get() instanceof IllegalStateException);
    }
}
