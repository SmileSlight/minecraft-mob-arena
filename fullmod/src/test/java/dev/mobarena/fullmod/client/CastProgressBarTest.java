package dev.mobarena.fullmod.client;

import org.junit.Test;
import static org.junit.Assert.*;

public final class CastProgressBarTest {
    @Test public void heldChargesFillWhilePreparationsAndChannelsCountDown() {
        for (String kind : new String[]{"charge", "channel", "windup", "summoner"}) {
            var meter = new ClientStats.CastProgress(kind, "ability", 2, 100, 181, 110, 107);
            boolean fill = kind.equals("charge");
            assertEquals(fill ? 0 : 1, CastProgressBar.fraction(meter, 100), 1e-9);
            assertEquals(.5, CastProgressBar.fraction(meter, 140.5), 1e-9);
            assertEquals(fill ? 1 : 0, CastProgressBar.fraction(meter, 186), 1e-9);
        }
    }

    @Test public void countdownKeepsTenthsAndHundredthsAndRoundsUpNearRelease() {
        assertEquals("1.35秒", CastProgressBar.timeLeft(81 / 60.0));
        assertEquals("1.00秒", CastProgressBar.timeLeft(1));
        assertEquals("0.01秒", CastProgressBar.timeLeft(.002));
        assertEquals("0.00秒", CastProgressBar.timeLeft(-1));
    }
}
