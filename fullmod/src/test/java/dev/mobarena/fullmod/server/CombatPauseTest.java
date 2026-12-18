package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.engine.EngineClock;
import org.junit.Test;
import static org.junit.Assert.*;

public final class CombatPauseTest {
    @Test public void pauseRejectsBufferedAttacksAndSkillsWithoutClearingRecovery() {
        for (int slot = -2; slot < 4; slot++) {
            var clock = new MatchPauseClock();
            var sting = new BeeStingRecovery();
            var recovery = new CastRecovery();
            sting.begin(100, 1);
            recovery.beginDual("swing", 100, 2, 0, 2, 4, 3, false);
            int[] rejected = {0};
            Runnable perform = () -> fail("stale input fired after resume");
            Runnable reject = () -> rejected[0]++;
            assertTrue(sting.intercept(101, slot, perform, reject));
            assertTrue(recovery.intercept(101, slot, false, perform, reject));
            assertEquals(0, rejected[0]);
            clock.setPaused(true, 101);
            ArenaSkills.discardBufferedInput(sting, recovery);
            assertEquals(2, rejected[0]);
            assertTrue(sting.movementLocked(clock.localTime(1000)));
            assertTrue(recovery.logicLocked(clock.localTime(1000)));
            clock.setPaused(false, 1000);
            recovery.tick(clock.localTime(1001));
            assertFalse(recovery.logicLocked(clock.localTime(1001)));
            assertTrue(recovery.animActive(clock.localTime(1001)));
            sting.tick(clock.localTime(1000 + EngineClock.legacyTicksToEngine(6)));
            assertEquals(2, rejected[0]);
        }
    }

    @Test public void repeatedPausesPreserveRecastAndSequentialRecharge() {
        var clock = new MatchPauseClock();
        var lifecycle = new SkillLifecycle();
        var skill = new JsonObject();
        var charges = new JsonObject();
        charges.addProperty("max", 2);
        charges.addProperty("rechargeSeconds", 1);
        skill.add("charges", charges);
        var recast = new JsonObject();
        recast.addProperty("count", 2);
        recast.addProperty("windowTicks", 20);
        skill.add("recast", recast);
        lifecycle.accepted("leap", skill, 100, false);
        int second = EngineClock.targetTps();
        clock.setPaused(true, 100 + second - 1);
        assertTrue(lifecycle.recast("leap", clock.localTime(3000)));
        clock.setPaused(false, 3000);
        lifecycle.accepted("leap", skill, clock.localTime(3000), false);
        assertFalse(lifecycle.recast("leap", clock.localTime(3000)));
        assertEquals(0, lifecycle.charges("leap", skill, clock.localTime(3000)));
        assertEquals(1, lifecycle.charges("leap", skill, clock.localTime(3001)));
        clock.setPaused(true, 3000 + second);
        assertEquals(1, lifecycle.charges("leap", skill, clock.localTime(6000)));
        clock.setPaused(false, 6000);
        assertEquals(2, lifecycle.charges("leap", skill, clock.localTime(6001)));
    }
}
