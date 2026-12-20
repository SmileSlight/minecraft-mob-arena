package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.engine.EngineClock;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

public final class SummonerTimersTest {
    private final SummonerTimers timers = new SummonerTimers();
    private final List<String> original = List.of("blink", "heal");
    private static long ticks(double seconds) { return EngineClock.secondsToTicks(seconds); }

    @Test public void oneRemainingSmiteIsUsableWhileRechargingAndSecondSpendDoesNotResetTheFirstTimer() {
        long t = ticks(9);
        assertEquals(2, timers.charges());
        timers.cast(0, "smite", 15, 0, t);
        assertEquals(1, timers.charges());
        assertEquals(0, timers.remaining("smite", t, 0));
        assertEquals(ticks(15), timers.left("smite", t));
        timers.cast(0, "smite", 15, 0, t + ticks(5));
        assertEquals(0, timers.charges());
        assertEquals(ticks(10), timers.remaining("smite", t + ticks(5), 0));
        timers.recharge(t + ticks(15) - 1, 0);
        assertEquals(0, timers.charges());
        timers.recharge(t + ticks(15), 0);
        assertEquals(1, timers.charges());
        assertEquals(ticks(15), timers.left("smite", t + ticks(15)));
        timers.recharge(t + ticks(30), 0);
        assertEquals(2, timers.charges());
        assertEquals(0, timers.left("smite", t + ticks(30)));
    }

    @Test public void smiteUsesHasteAtChargeStartAndCatchesUpAcrossASlowFrame() {
        timers.cast(1, "smite", 15, 25, 0);
        timers.cast(1, "smite", 15, 25, 0);
        assertEquals(ticks(12), timers.total("smite", 0, 15, 50));
        timers.recharge(ticks(22), 50);
        assertEquals(2, timers.charges());
        assertEquals(0, timers.left("smite", ticks(22)));
    }

    @Test public void normalFlashTakesPriorityOverHexflashAndKeepsItsOwnCooldown() {
        var reversed = List.of("heal", "blink");
        long now = ticks(20);
        assertEquals("blink", timers.spell(reversed, 1, true, now));
        timers.cast(1, "blink", 300, 0, now);
        assertEquals("hexflash", timers.spell(reversed, 1, true, now));
        assertEquals("blink", timers.spell(reversed, 1, false, now));
        assertEquals(ticks(10), timers.remaining("hexflash", now, now));
        assertEquals(0, timers.remaining("hexflash", now + ticks(10), now));
        timers.cast(1, "hexflash", 20, 0, now + ticks(290));
        assertEquals(ticks(10), timers.remaining("blink", now + ticks(290), now));
        assertEquals("blink", timers.spell(reversed, 1, true, now + ticks(300)));
    }

    @Test public void unsealedSpellbookCanNeverRequestARealSlotOrASecondUnspentReplacement() {
        long now = ticks(4000);
        assertEquals(ticks(1), timers.swapLeft(359, now));
        assertFalse(timers.swap(original, 0, "ignite", 359, now));
        for (String id : List.of("blink", "heal", "hexflash", "invalid"))
            assertFalse(timers.swap(original, 0, id, 360, now));
        assertFalse(timers.swap(original, -1, "ignite", 360, now));
        timers.cast(0, "blink", 300, 0, now);
        assertTrue(timers.swap(original, 0, "ignite", 360, now));
        assertEquals(0, timers.swapped());
        assertEquals("ignite", timers.spell(original, 0, true, now));
        assertFalse(timers.swap(original, 1, "barrier", 800, now + ticks(400)));
        timers.cast(0, "ignite", 180, 0, now + ticks(1));
        assertEquals(-1, timers.swapped());
        assertEquals("blink", timers.spell(original, 0, false, now + ticks(1)));
        assertEquals(ticks(299), timers.left("blink", now + ticks(1)));
        assertEquals(ticks(275), timers.swapLeft(360, now));
        assertFalse(timers.swap(original, 1, "barrier", 634, now + ticks(275) - 1));
        assertFalse(timers.swap(original, 1, "ignite", 635, now + ticks(275)));
        assertTrue(timers.swap(original, 1, "barrier", 635, now + ticks(275)));
    }

    @Test public void spellbookCyclesThroughSevenDistinctOptionsAndHasA150SecondFloor() {
        List<String> options = timers.choices(original);
        assertEquals(7, options.size());
        long now = ticks(360);
        int count = 0;
        for (String id : options) {
            assertTrue(timers.swap(original, 0, id, 360, now));
            timers.cast(0, id, 15, 0, now);
            assertEquals(ticks(Math.max(150, 300 - 25 * ++count)), timers.swapLeft(360, now));
            now += ticks(300);
        }
        assertEquals(options, timers.choices(original));
    }

    @Test public void hasteScalesCooldownNotChannelDuration() {
        assertEquals(ticks(300 / 1.18), SummonerTimers.delay(300, 18));
        assertEquals(ticks(300 / 1.28), SummonerTimers.delay(300, 28));
        assertEquals(ticks(300), SummonerTimers.delay(300, -10));
    }
}
