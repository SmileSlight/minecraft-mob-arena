package dev.mobarena.combat.engine;

import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.api.Registration;
import dev.mobarena.combat.api.stat.SourceKey;
import dev.mobarena.combat.api.stat.StatKey;
import dev.mobarena.combat.api.stat.StatModifier;
import dev.mobarena.combat.api.stat.Stats;
import dev.mobarena.combat.engine.event.ScopedEventBus;
import dev.mobarena.combat.engine.stat.DirtyStatBlock;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class EventStatTest {
    @Test public void eventListenersAreScopedOrderedAndMutationSafe() {
        var guard = MainThreadGuard.ownerThread();
        var bus = new ScopedEventBus(guard);
        var scope = Fixtures.scope(guard);
        var output = new ArrayList<String>();
        Registration removed = bus.subscribe(String.class, 10, e -> output.add("removed"), scope);
        bus.subscribe(String.class, -1, e -> {
            output.add("first"); removed.close();
            if (e.equals("one")) bus.subscribe(String.class, 2, later -> output.add("new"), scope);
        }, scope);
        bus.subscribe(Object.class, 1, e -> output.add("object"), scope);
        bus.publish("one"); assertEquals(List.of("first", "object"), output);
        output.clear(); bus.publish("two"); assertEquals(List.of("first", "object", "new"), output);
        scope.close(); output.clear(); bus.publish("three"); assertTrue(output.isEmpty());
    }

    @Test public void statsUseLayeredFormulaAndLazyDirtyRecalculation() {
        var stats = new DirtyStatBlock(MainThreadGuard.ownerThread());
        var source = new SourceKey("buff:power");
        stats.setBase(Stats.ATTACK_DAMAGE, 100);
        stats.put(new StatModifier(source, Stats.ATTACK_DAMAGE, StatModifier.Operation.FLAT, 20));
        stats.put(new StatModifier(source, Stats.ATTACK_DAMAGE, StatModifier.Operation.ADD_PERCENT, .25));
        stats.put(new StatModifier(new SourceKey("item:ring"), Stats.ATTACK_DAMAGE, StatModifier.Operation.MULTIPLY, .5));
        assertEquals(0, stats.recomputations());
        assertEquals(75, stats.value(Stats.ATTACK_DAMAGE), 1e-9);
        assertEquals(75, stats.value(Stats.ATTACK_DAMAGE), 1e-9);
        assertEquals(1, stats.recomputations());
        stats.put(new StatModifier(source, Stats.ATTACK_DAMAGE, StatModifier.Operation.FLAT, 30));
        assertEquals(1, stats.recomputations());
        assertEquals(81.25, stats.value(Stats.ATTACK_DAMAGE), 1e-9);
        assertEquals(2, stats.removeSource(source));
        assertEquals(50, stats.value(Stats.ATTACK_DAMAGE), 1e-9);
    }

    @Test public void removingClassPrefixDoesNotRemoveLookalikesOrEnemyBuffs() {
        var stats = new DirtyStatBlock(MainThreadGuard.ownerThread());
        stats.setBase(Stats.ARMOR, 10);
        for (var key : List.of("class:fighter", "class:fighter/stance", "class:fighter2", "enemy:curse")) {
            stats.put(new StatModifier(new SourceKey(key), Stats.ARMOR, StatModifier.Operation.FLAT, 1));
        }
        assertEquals(2, stats.clearSourcePrefix(new SourceKey("class:fighter")));
        assertEquals(12, stats.value(Stats.ARMOR), 0.0);
        var custom = new StatKey("combat:luck"); stats.setBase(custom, 7);
        assertEquals(7, stats.value(custom), 0.0);
    }

    @Test public void invalidInputsAndOverflowAreRejected() {
        var stats = new DirtyStatBlock(MainThreadGuard.ownerThread());
        assertThrows(IllegalArgumentException.class, () -> stats.setBase(Stats.ARMOR, Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> new StatModifier(new SourceKey("buff:test"), Stats.ARMOR, StatModifier.Operation.MULTIPLY, -1));
        stats.setBase(Stats.ARMOR, Double.MAX_VALUE);
        stats.put(new StatModifier(new SourceKey("buff:test"), Stats.ARMOR, StatModifier.Operation.MULTIPLY, 2));
        assertThrows(IllegalStateException.class, () -> stats.value(Stats.ARMOR));
    }
}
