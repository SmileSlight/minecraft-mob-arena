package dev.mobarena.fullmod.server;

import java.util.HashMap;
import java.util.UUID;
import org.junit.Test;

import static dev.mobarena.fullmod.server.EngineV2PhysicsBailout.*;
import static org.junit.Assert.*;

public class PhysicsSettlementTest {
    private static final UUID FIRST = new UUID(0, 1);
    private static final UUID SECOND = new UUID(0, 2);

    @Test public void failedFirstArrowOrWaveDoesNotSpendTheFullDamageHit() {
        for (double scale : new double[]{.35, .50}) {
            var hits = new RepeatHits();
            assertFalse(hits.hit(FIRST, 100, scale, amount -> false));
            assertFalse(hits.any());
            assertTrue(hits.hit(FIRST, 100, scale, amount -> amount == 100));
            assertTrue(hits.any());
            assertTrue(hits.hit(FIRST, 100, scale, amount -> amount == 100 * scale));
            assertTrue(hits.hit(SECOND, 100, scale, amount -> amount == 100));
        }
    }

    @Test public void huntCritAndEverySecondShotHaveTheSameReach() {
        double edge = 6.5 * 6.5;
        assertFalse(huntBite(false, 1, edge));
        assertTrue(huntBite(true, 1, edge));
        assertTrue(huntBite(false, 2, edge));
        assertFalse(huntBite(true, 2, Math.nextUp(edge)));
    }

    @Test public void onlyTheFirstAirborneDashCanOpenARecast() {
        assertTrue(startsAirDive(120, 0, 100));
        assertFalse(startsAirDive(100, 0, 100));
        assertFalse(startsAirDive(160, 150, 100));
        assertTrue(startsAirDive(160, 150, 150));
    }

    @Test public void parryOnlyEmpowersFromControlWithinTheOriginalWindow() {
        var parry = new WitherParryState();
        parry.fireAt = 100;
        assertTrue(parry.guarding(99));
        assertFalse(parry.blockedCc);
        parry.rejectControl(100);
        assertFalse(parry.blockedCc);
        parry.rejectControl(90);
        assertTrue(parry.blockedCc);
        assertTrue(parry.guarding(99));
        assertFalse(parry.guarding(100));
    }

    @Test public void thePassiveFollowupDoesNotReapplyZoglinBleed() {
        assertTrue(crimsonBleed(true, null));
        for (String active : new String[]{"q", "w", "e", "r"}) assertTrue(crimsonBleed(false, active));
        assertFalse(crimsonBleed(false, "passive"));
        assertFalse(crimsonBleed(false, "summoner"));
        assertFalse(crimsonBleed(false, null));
    }

    @Test public void onlyThroatRipHealsFromSettledDamage() {
        assertEquals(22, throatRipHeal(false, "w", false, 40), 1e-8);
        assertEquals(0, throatRipHeal(false, "w", true, 40), 0);
        assertEquals(0, throatRipHeal(false, "w", false, 0), 0);
        assertEquals(0, throatRipHeal(true, null, false, 40), 0);
        assertEquals(0, throatRipHeal(false, "passive", false, 40), 0);
    }

    @Test public void slimePalmIsSingleUseAndExpiresEvenIfAnotherBlobIsPickedUp() {
        var charges = new HashMap<UUID, SlimePalm>();
        charges.put(FIRST, new SlimePalm(60, 100));
        charges.put(SECOND, new SlimePalm(60, 140));
        assertEquals(100, SlimePalm.consume(charges, FIRST, 59).damage(), 0);
        assertNull(SlimePalm.consume(charges, FIRST, 59));
        assertNull(SlimePalm.consume(charges, SECOND, 60));
        assertTrue(charges.isEmpty());
    }
}
