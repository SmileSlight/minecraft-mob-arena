package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.engine.EngineClock;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static dev.mobarena.fullmod.server.V19SignatureMechanics.*;
import static org.junit.Assert.*;

public final class SignatureSettlementTest {
    @Test public void onlyBasicsAndBlackstoneBoltsTriggerTheCoin() {
        assertTrue(triggersCoin(true, null));
        assertTrue(triggersCoin(false, "bolt"));
        assertFalse(triggersCoin(false, null));
        assertFalse(triggersCoin(false, "warrant"));
        assertFalse(triggersCoin(false, "bargain_bolt"));
        assertFalse(triggersCoin(false, "payout"));
    }

    @Test public void devourSlowsOnlyOnSuccessfulContactAndDetonationsDoNotStackDebuffs() {
        var devour = arr(ArenaCatalog.snapshot().skill("zombie", "ironhide"), "effects").get(0).getAsJsonObject();
        assertEquals("devour", str(devour, "mode", ""));
        String slow = str(devour, "statusKey", "");
        assertEquals("slow", slow);
        assertFalse(blastAppliesStatus(false, 0, slow));
        assertTrue(blastAppliesStatus(true, 0, slow));
        assertFalse(blastAppliesStatus(true, 1, slow));
        assertFalse(blastAppliesStatus(true, 0, ""));
    }

    @Test public void parasitePaysFourIntervalsAfterItsSeparateInitialBite() {
        var attach = arr(ArenaCatalog.snapshot().skill("endermite", "w"), "effects").get(0).getAsJsonObject();
        long born = 17;
        long until = born + EngineClock.legacyTicksToEngine(integer(attach, "duration", 0));
        int interval = EngineClock.legacyTicksToEngine(10);
        var bites = parasiteBites(born);
        int paid = 0;
        for (long now = born; now <= until + interval; now++) {
            boolean due = bites.claim(now, until);
            assertEquals(now < until && (now - born + 1) % interval == 0, due);
            if (due) paid++;
            assertFalse(bites.claim(now, until));
        }
        assertEquals(4, paid);
    }

    @Test public void delayedParasiteUpdateDoesNotPayMissedBitesInABurst() {
        int interval = EngineClock.legacyTicksToEngine(10);
        var bites = parasiteBites(0);
        assertTrue(bites.claim(3L * interval, 4L * interval));
        for (long now = 3L * interval; now <= 4L * interval; now++)
            assertFalse(bites.claim(now, 4L * interval));
    }
}
