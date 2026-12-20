package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.engine.EngineClock;
import java.util.HashMap;
import java.util.UUID;
import org.junit.Test;

import static org.junit.Assert.*;

public class CreeperReworkTest {
    private static int ticks(int legacy) { return EngineClock.legacyTicksToEngine(legacy); }

    @Test public void martyrUsesOneCooldownAcrossLivesWhileMatchRuns() {
        var clock = new HashMap<UUID, Long>();
        UUID first = new UUID(0, 1), other = new UUID(0, 2);
        long lethal = 100, expiry = lethal + EngineClock.secondsToTicks(90);
        assertTrue(CreeperRework.proc(clock, first, lethal, 90));
        assertTrue(CreeperRework.proc(clock, other, lethal, 90));
        assertFalse(CreeperRework.proc(clock, first, lethal + ticks(25), 90));
        assertFalse(CreeperRework.proc(clock, first, expiry - 1, 90));
        assertTrue(CreeperRework.proc(clock, first, expiry, 90));
        assertEquals(128, CreeperRework.martyrDamage(1, 0), .001);
        assertEquals(499, CreeperRework.martyrDamage(18, 100), .001);
    }

    @Test public void shieldContactEnablesPerShooterRetaliationWithoutFeedbackLoops() {
        var attackers = new HashMap<UUID, Long>();
        UUID first = new UUID(0, 1), second = new UUID(0, 2);
        long expiry = ticks(70);
        assertFalse(CreeperRework.ionContact(attackers, first, 0, expiry, 1, 55));
        assertFalse(CreeperRework.ionContact(attackers, first, 0, expiry, 0, 0));
        assertTrue(attackers.isEmpty());
        assertTrue(CreeperRework.ionContact(attackers, first, 0, expiry, 0, 55));
        assertTrue(CreeperRework.ionContact(attackers, second, 0, expiry, 0, 55));
        assertFalse(CreeperRework.ionContact(attackers, first, ticks(20) - 1, expiry, 0, 12));
        assertTrue(CreeperRework.ionContact(attackers, first, ticks(20), expiry, 0, 12));
        assertFalse(CreeperRework.ionContact(attackers, first, expiry, expiry, 0, 12));
    }

    @Test public void stormPulsesSixTimesAndNeverOnItsExpiryTick() {
        long start = 271, end = start + ticks(80), next = start + ticks(13);
        int pulses = 0;
        for (long now = start; now <= end; now++) {
            if (!CreeperRework.pulseDue(now, next, end, pulses)) continue;
            assertEquals(start + ticks(13 * (pulses + 1)), now);
            next += ticks(13);
            pulses++;
        }
        assertEquals(6, pulses);
        assertFalse(CreeperRework.pulseDue(end, end, end, 5));
        assertFalse(CreeperRework.pulseDue(end - 1, end - 1, end, 6));
    }

    @Test public void bombStacksAndCoreBonusAreCappedIndependently() {
        assertEquals(100, CreeperRework.stickyDamage(100, 0), .001);
        assertEquals(122, CreeperRework.stickyDamage(100, 1), .001);
        assertEquals(144, CreeperRework.stickyDamage(100, 9), .001);
        assertEquals(120, CreeperRework.coreBonus(6.25, 1000), .001);
        assertEquals(280, CreeperRework.coreBonus(1, 4500), .001);
        assertEquals(0, CreeperRework.coreBonus(6.26, 1000), .001);
    }

    @Test public void electricalArcScalesOnceAndDoesNotCompoundEachJump() {
        assertEquals(100, CreeperRework.arcDamage(100, 0, false), .001);
        assertEquals(122, CreeperRework.arcDamage(100, 0, true), .001);
        assertEquals(82, CreeperRework.arcDamage(100, 1, false), .001);
        assertEquals(100.04, CreeperRework.arcDamage(100, 3, true), .001);
    }
}
