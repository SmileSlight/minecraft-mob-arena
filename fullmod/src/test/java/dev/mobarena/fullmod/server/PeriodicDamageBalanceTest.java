package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.server.ArenaServer.DamagePath;
import dev.mobarena.fullmod.server.ArenaStatuses.SourceStacks;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class PeriodicDamageBalanceTest {
    private static final double EPS = 1e-6;

    private static JsonObject buff(String id) {
        return ArenaCatalog.snapshot().buff(id);
    }

    @Test public void onlyDirectHitsRunAttackerPassives() {
        assertTrue(DamagePath.directImpact(false, false, false));
        assertFalse(DamagePath.directImpact(true, false, false));
        assertFalse(DamagePath.directImpact(false, true, false));
        assertFalse(DamagePath.directImpact(false, false, true));
    }

    @Test public void noItemOrRuneChainFromResidualDamageOrBlazeRiders() {
        for (var hit : List.of(
                new GearHit(null, null, "magic", null, false, true, false, false, false),
                new GearHit(null, null, "true", "bog_venom", false, true, false, false, false),
                new GearHit(null, null, "magic", "cage", false, false, false, false, false))) {
            assertTrue(hit.proc());
            assertFalse(hit.spell());
        }
        for (String ability : List.of("furnace", "piercing_barrage")) {
            var field = new GearHit(null, null, "magic", ability, false, true, false, false, false);
            assertTrue(field.spell());
            assertFalse(field.proc());
        }
        var basic = new GearHit(null, null, "physical", null, true, false, false, false, false);
        assertFalse(basic.proc());
        assertFalse(basic.spell());
    }

    @Test public void ordinaryStatusesScaleOnceAndCapBaseDamageOnlyAgainstHeroes() {
        var dose = new SourceStacks<>("caster", 10, 1, "", 80);
        assertEquals(7, dose.pulseDamage(buff("ignite"), 0, 0, 1000, 1000, false), EPS);
        assertEquals(6, dose.pulseDamage(buff("poison"), 0, 0, 1000, 1000, true), EPS);
        assertEquals(7.5, dose.pulseDamage(buff("wither"), 0, 0, 1000, 1000, false), EPS);
        assertEquals(20, dose.pulseDamage(buff("ignite"), 40, 10, 1000, 1000, false), EPS);
        assertEquals(35, dose.pulseDamage(buff("ignite"), 40, 10, 1000, 0, false), EPS);
        assertEquals(25, dose.pulseDamage(buff("wither"), 0, 50, 1000, 1000, false), EPS);
    }

    @Test public void fourPoisonStacksShareTheSameBudgetAndKeepOneHealth() {
        var poison = buff("poison");
        var a = new SourceStacks<>("a", 60, 1, "", 80);
        var b = new SourceStacks<>("b", 80, 3, "", 80);
        double perSecond = a.pulseDamage(poison, 0, 0, 1000, 1000, true)
                + b.pulseDamage(poison, 0, 0, 1000, 1000, true);
        assertEquals(32, perSecond, EPS);
        assertEquals(128, perSecond * integer(poison, "duration", 0) / integer(poison, "interval", 1), EPS);
        assertEquals(4, b.pulseDamage(poison, 0, 0, 5, 1000, true), EPS);
        assertEquals(0, b.pulseDamage(poison, 0, 0, 1, 1000, true), EPS);
    }

    @Test public void aBleedCannotBorrowOrRefreshSomeoneElsesStacks() {
        Object first = new Object(), second = new Object();
        var a = new SourceStacks<>(first, 10, 4, "", 63);
        var b = new SourceStacks<>(second, 6, 1, "", 70);
        var layers = new ArrayList<>(List.of(a, b));
        assertEquals(2, ArenaStatuses.mergeStacks(layers, second, 1, 5, true));
        assertEquals(List.of(a), layers);
        assertEquals(63, a.until);
        assertEquals(4, a.stacks);
        assertEquals(5, ArenaStatuses.mergeStacks(layers, first, 5, 5, true));
    }

    @Test public void instantFireFieldPaysAtMostNinePulsesEvenWithRepeatedUpdates() {
        for (int hz : new int[]{20, 60}) {
            var fire = new StatusPulse(0, hz / 2, true);
            int until = 9 * hz / 2;
            int paid = 0;
            for (int tick = 0; tick <= until; tick++) {
                boolean claimed = fire.claim(tick, until);
                if (claimed) paid++;
                assertEquals(tick < until && tick % (hz / 2) == 0, claimed);
                assertFalse(fire.claim(tick, until));
            }
            assertEquals(9, paid);
        }
    }

    @Test public void bleedsAreNotFireAndExpireOnTheirOwnAtBothTickRates() {
        for (String id : List.of("vindicator_bleed_v23", "zoglin_bleed_v23")) {
            var rule = buff(id);
            assertEquals("bleed", str(rule, "mechanic", ""));
            double high = num(rule, "strength", 0) + 17 * num(rule, "perLevel", 0);
            for (int hz : new int[]{20, 60}) {
                int duration = integer(rule, "duration", 0) * hz / 20;
                var pulse = new StatusPulse(0, integer(rule, "interval", 0) * hz / 20);
                var bleed = new SourceStacks<>("caster", high, 1, "", duration);
                double total = 0;
                for (int tick = 0; tick < 12 * hz; tick++) {
                    if (!pulse.claim(tick, bleed.until)) continue;
                    total += bleed.pulseDamage(rule, 0, 0, 1000, 1000, false);
                    assertFalse(pulse.claim(tick, bleed.until));
                }
                assertEquals(id.startsWith("vindicator") ? 54 : 39.8, total, EPS);
            }
        }
    }
}
