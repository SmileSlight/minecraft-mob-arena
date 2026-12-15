package dev.mobarena.fullmod.server;

import org.junit.Test;
import static org.junit.Assert.*;

public class MatchPhaseClockTest {
    private final MatchPhaseClock timer = new MatchPhaseClock();

    @Test public void soloHumanWithBotsCanWaitThroughEveryStage() {
        for (String phase : new String[]{"ban", "pick", "runes"}) {
            timer.start(phase, true, 1);
            assertEquals(-1, timer.seconds());
            for (int tick = 0; tick < 20 * 3600; tick++) assertFalse(timer.expiredOnTick());
            assertEquals(-1, timer.seconds());
        }
        timer.start("playing", true, 1);
        assertEquals(0, timer.seconds());
        assertFalse(timer.expiredOnTick());
        timer.start("result", true, 1);
        expiresAfter(20);
    }

    @Test public void multiplayerAndManualStartsWithoutBotsKeepTimers() {
        for (int humans : new int[]{1, 2, 10}) {
            boolean bots = humans == 2;
            timer.start("ban", bots, humans);
            expiresAfter(25);
            timer.start("pick", bots, humans);
            expiresAfter(30);
            timer.start("runes", bots, humans);
            expiresAfter(60);
        }
    }

    @Test public void cancelAndReadmitRecomputeTimeForNewSeatsAndNewTurns() {
        timer.start("runes", true, 1);
        timer.start("lobby", true, 0);
        assertEquals(0, timer.seconds());
        timer.start("ban", true, 3);
        assertEquals(25, timer.seconds());
        timer.start("pick", true, 3);
        for (int tick = 0; tick < 29 * 20; tick++) assertFalse(timer.expiredOnTick());
        assertEquals(1, timer.seconds());
        timer.start("pick", true, 3);
        expiresAfter(30);
        timer.start("runes", true, 3);
        expiresAfter(60);
    }

    private void expiresAfter(int seconds) {
        for (int step = 0; step < seconds * 20; step++) {
            assertEquals(seconds - step / 20, timer.seconds());
            assertEquals(step == seconds * 20 - 1, timer.expiredOnTick());
        }
        assertEquals(0, timer.seconds());
        assertFalse(timer.expiredOnTick());
    }
}
