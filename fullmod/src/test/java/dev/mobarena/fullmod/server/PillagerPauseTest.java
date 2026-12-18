package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.engine.EngineClock;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public final class PillagerPauseTest {
    @Test public void delayedSmokeAndReloadKeepTheirLastTickAcrossPauses() {
        var clock = new MatchPauseClock();
        var smoke = new PillagerRuntime.Smoke(1, 1, Vec3.ZERO, Vec3.ZERO, 0, 3, 100, 7, 51);
        var magazine = new PillagerMagazine(new PillagerMagazine.Rules(4, 15, 51, 140, 7, 8, .08, .02), 0, 100);
        clock.setPaused(true, 106);
        assertEquals(0, smoke.maskTicks(clock.localTime(606)));
        assertEquals(45, magazine.view(clock.localTime(606)).reloadTicksLeft());
        clock.setPaused(false, 606);
        assertEquals(44, smoke.maskTicks(clock.localTime(607)));
        clock.setPaused(true, 650);
        assertEquals(1, smoke.maskTicks(clock.localTime(800)));
        assertEquals(0, smoke.maskTicks(800));
        assertEquals(1, magazine.view(clock.localTime(800)).reloadTicksLeft());
        clock.setPaused(false, 800);
        assertEquals(0, smoke.maskTicks(clock.localTime(801)));
        assertEquals(4, magazine.view(clock.localTime(801)).remaining());
    }

    @Test public void resendWhenJoiningAnOlderClockButAvoidRepeatedFrozenPackets() {
        long last = 1000;
        assertTrue(PillagerRuntime.heartbeatDue(last, last - 1));
        assertFalse(PillagerRuntime.heartbeatDue(last, last));
        assertFalse(PillagerRuntime.heartbeatDue(last, last + EngineClock.targetTps() - 1));
        assertTrue(PillagerRuntime.heartbeatDue(last, last + EngineClock.targetTps()));
    }
}
