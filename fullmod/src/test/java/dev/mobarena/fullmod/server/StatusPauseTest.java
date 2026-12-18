package dev.mobarena.fullmod.server;

import org.junit.Test;

import static org.junit.Assert.*;

/** The same engine tick can represent different points in two ongoing matches. */
public class StatusPauseTest {
    @Test public void pauseRetainsTheFinalLivePulseAndShieldWithoutFreezingOtherRooms() {
        for (int hz : new int[] {20, 60, 120}) {
            var room = new MatchPauseClock();
            var other = new MatchPauseClock();
            long born = 10L * hz;
            long until = born + hz;
            long frozen = until - 2;
            long resumed = frozen + 300L * hz;
            var pulse = new StatusPulse(born, hz);
            var otherPulse = new StatusPulse(born, hz);
            var shield = new ArenaShields.Layer(null, "one", "guard", "test", "hero", "w", "guard",
                    ArenaShields.Type.UNIVERSAL, 50, hz, 0, -1, born, false);
            room.setPaused(true, frozen);
            assertTrue(otherPulse.claim(other.localTime(until - 1), until));
            assertFalse(shield.live(other.localTime(until)));
            assertTrue(shield.live(room.localTime(resumed)));
            assertFalse(pulse.claim(room.localTime(resumed), until));
            room.setPaused(false, resumed);
            assertTrue(pulse.claim(room.localTime(resumed + 1), until));
            assertFalse(pulse.claim(room.localTime(resumed + 1), until));
            assertTrue(shield.live(room.localTime(resumed + 1)));
            assertFalse(shield.live(room.localTime(resumed + 2)));
        }
    }

    @Test public void repeatedPausesKeepSourceRefreshValidAndInspectionAvailable() {
        Object caster = new Object();
        var mark = new ArenaStatuses.SourceStacks<>(caster, 1, 2, "", 102);
        var room = new MatchPauseClock();
        var budget = new HeroInspection.Budget();
        for (int i = 0; i < 4; i++) assertTrue(budget.take(100));
        assertFalse(budget.take(100));
        room.setPaused(true, 100);
        assertTrue(budget.take(104));
        room.setPaused(false, 200);
        room.setPaused(true, 201);
        room.setPaused(false, 301);
        assertTrue(mark.refreshFrom(caster, room.localTime(301), 10));
        assertEquals(111, mark.until);
        assertFalse(mark.refreshFrom(caster, room.localTime(311), 10));
    }
}
