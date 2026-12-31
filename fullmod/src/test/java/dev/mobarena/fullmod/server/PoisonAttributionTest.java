package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.server.ArenaStatuses.SourceStacks;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

public final class PoisonAttributionTest {
    private final Object spider = new Object(), bee = new Object();
    private final List<SourceStacks<Object>> layers = new ArrayList<>();

    private SourceStacks<Object> add(Object owner, double power, int stacks, long until) {
        int count = ArenaStatuses.reserveStacks(layers, owner, stacks, 4, true);
        var layer = new SourceStacks<>(owner, power, count, "", until);
        layers.add(layer);
        assertTrue(layers.stream().mapToInt(s -> s.stacks).sum() <= 4);
        assertEquals(1, layers.stream().filter(s -> s.source == owner).count());
        return layer;
    }

    @Test public void aWebExtendsOnlyItsOwnLivePoison() {
        var venom = add(spider, 20, 2, 80);
        var sting = add(bee, 11, 2, 65);
        assertEquals(40, venom.totalPower(), .001);
        assertEquals(22, sting.totalPower(), .001);
        assertTrue(venom.refreshFrom(spider, 10, 80));
        assertFalse(sting.refreshFrom(spider, 10, 80));
        assertEquals(90, venom.until);
        assertEquals(65, sting.until);
        assertFalse(sting.refreshFrom(bee, 65, 60));
        assertFalse(venom.refreshFrom(spider, 90, 80));
        assertEquals(2, venom.stacks);
    }

    @Test public void overflowDisplacesOnlyTheRequiredEarliestExpiringStacks() {
        var venom = add(spider, 20, 4, 80);
        var sting = add(bee, 11, 2, 63);
        assertEquals(2, venom.stacks);
        var newer = add(spider, 21, 1, 90);
        assertEquals(3, newer.stacks);
        assertEquals(63, newer.totalPower(), .001);
        assertEquals(1, sting.stacks);
        assertEquals(11, sting.totalPower(), .001);
        assertEquals(63, sting.until);
        var otherSpider = add(new Object(), 13, 2, 100);
        assertEquals(List.of(newer, otherSpider), layers);
        assertEquals(2, newer.stacks);
        assertEquals(2, otherSpider.stacks);
        assertEquals(4, add(spider, 22, 4, 110).stacks);
        assertEquals(1, layers.size());
    }

    @Test public void aSharedPulsePaysBothSourcesAndNeverCrossesOneHealth() {
        var rule = new com.google.gson.JsonObject();
        int hz = EngineClock.targetTps();
        var pulse = new StatusPulse(0, hz);
        add(bee, 11, 2, 3L * hz);
        add(spider, 20, 2, 4L * hz + hz / 2);
        double health = 500;
        for (long now = 0; now < 5L * hz; now++) {
            long tick = now;
            layers.removeIf(l -> l.until <= tick);
            if (layers.isEmpty() || !pulse.claim(now, layers.getFirst().until)) continue;
            for (var layer : layers) health -= layer.pulseDamage(rule, 0, 0, health, 0, true);
            assertFalse(pulse.claim(now, layers.getLast().until));
        }
        assertEquals(500 - 3 * 22 - 4 * 40, health, .001);
        add(bee, 11, 2, 6L * hz);
        add(spider, 20, 2, 7L * hz);
        health = 30;
        for (var layer : layers) health -= layer.pulseDamage(rule, 0, 0, health, 0, true);
        assertEquals(1, health, .001);
    }

    @Test public void independentHealingStacksAndAreaLeasesStaySeparate() {
        var lease = new SourceStacks<>(spider, 14, 1, "aura", 50);
        var first = new SourceStacks<>(spider, 10, 2, "", 60);
        layers.add(lease);
        layers.add(first);
        assertEquals(1, ArenaStatuses.reserveStacks(layers, spider, 1, 2, false));
        assertEquals(List.of(lease, first), layers);
        assertEquals(1, first.stacks);
        assertEquals(1, lease.stacks);
    }
}
