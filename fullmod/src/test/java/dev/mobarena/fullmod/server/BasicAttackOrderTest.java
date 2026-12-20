package dev.mobarena.fullmod.server;

import com.google.gson.JsonParser;
import dev.mobarena.fullmod.BasicAttackTiming;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

import static dev.mobarena.fullmod.server.BasicAttackOrder.Step.*;
import static org.junit.Assert.*;

public final class BasicAttackOrderTest {
    @Test public void aSkillDisplacementWaitsWithoutAcquiringAnotherUnit() {
        var order = new BasicAttackOrder<Object>();
        var enemy = new Object();
        order.select(enemy, 11, false);
        order.plant(2, 3);
        assertEquals(WAIT, order.step(12, true, false, true, 6, 3));
        assertEquals(WAIT, order.step(13, false, false, true, 9, 3));
        assertEquals(READY, order.step(14, false, false, false, 9, 3));
        assertSame(enemy, order.target());
        assertEquals(0, order.reachAllowance(null, true), 0);
        order.clear();
        assertEquals(READY, order.step(15, false, false, false, 9, 3));
        assertNull(order.target());
    }

    @Test public void onlyTheOriginalMeleeVictimGetsContactTolerance() {
        var order = new BasicAttackOrder<Object>();
        var first = new Object();
        order.select(first, 1, false);
        assertEquals(.75, order.reachAllowance(first, true), 0);
        assertEquals(0, order.reachAllowance(first, false), 0);
        order.select(new Object(), 2, false);
        assertEquals(0, order.reachAllowance(first, true), 0);
    }

    @Test public void aMovingClickCanOnlyWaitForTheMatchingKeyUp() {
        var order = new BasicAttackOrder<String>();
        order.select("camp", 5, true);
        assertEquals(WAIT, order.step(5, false, true, false, 0, 0));
        assertEquals(READY, order.step(6, false, false, false, 0, 0));
        assertEquals("camp", order.target());
        assertEquals(CANCEL, order.step(7, false, true, false, 0, 0));
        assertNull(order.target());
        order.select("camp", 30, true);
        assertEquals(CANCEL, order.step(30 + EngineClock.msToTicks(100), false, true, false, 0, 0));
        assertNull(order.target());
    }

    @Test public void spamCannotHideMovementEvenOnTheReleaseTick() {
        var order = new BasicAttackOrder<String>();
        for (int t = 1; t <= 120; t++) {
            order.select("tower", t, true);
            assertNotEquals(READY, order.step(t, false, true, false, t, 0));
        }
        order.plant(121, 0);
        assertEquals(READY, order.step(121, true, false, false, 121, 0));
        order.select("tower", 122, true);
        assertEquals(CANCEL, order.step(122, true, true, false, 121, 0));
        assertNull(order.target());
    }

    @Test public void slowDriftIsMeasuredFromTheStartNotTheLastPacket() {
        var order = new BasicAttackOrder<String>();
        order.select("bot", 1, false);
        order.plant(-200, 151);
        for (int t = 1; t <= 8; t++) {
            assertEquals(READY, order.step(t, true, false, false, -200 + .01 * t, 151 + .01 * t));
        }
        assertEquals(CANCEL, order.step(9, true, false, false, -199.91, 151.09));
        assertNull(order.target());
    }

    @Test public void eachWeaponRequiresAFullStrikeBeforeMovementAndPreservesTheAttackPeriod() throws IOException {
        try (var in = getClass().getResourceAsStream("/data/mobarena/mobarena/catalog/default.json")) {
            assertNotNull(in);
            var heroes = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("professions");
            assertTrue(heroes.size() >= 52);
            for (var entry : heroes.entrySet()) {
                String name = entry.getKey();
                var hero = entry.getValue().getAsJsonObject();
                var weapon = hero.getAsJsonObject("weapon");
                boolean ranged = "ranged".equals(weapon.get("mode").getAsString());
                var profile = FrameProfile.of(weapon);
                assertNotNull(name, profile);
                double speed = hero.getAsJsonObject("stats").get("attack_speed").getAsDouble();
                for (boolean empowered : new boolean[]{false, true}) {
                    int period = (int)(EngineClock.targetTps() / speed);
                    var timing = BasicAttackTiming.ofEngine(period, ranged, weapon, empowered);
                    int contact = timing.windupTicks();
                    assertEquals(name, period, timing.periodTicks());
                    assertEquals(name, "basic", profile.windupSource());
                    assertEquals(name, profile.windupEngineTicks(), contact);
                    var order = new BasicAttackOrder<String>();
                    order.select(name, 0, false);
                    order.plant(2, 5);
                    for (int t = 1; t <= contact; t++) {
                        assertEquals(name, READY, order.step(t, true, false, false, 2, 5));
                    }
                    var recovery = new CastRecovery();
                    recovery.beginBasic(1, contact, period, empowered, profile);
                    assertTrue(name, recovery.movementLocked(contact));
                    assertEquals(name, Math.min(period,
                            contact + profile.activeEngineTicks() + profile.logicRecoveryEngineTicks()), recovery.logicFreeAt());
                    assertFalse(name, recovery.movementLocked(period));
                    assertEquals(name, Math.min(period, contact + profile.totalAnimEngineTicks()), recovery.animEndAt());
                    assertEquals(name, contact + timing.visualRecoveryTicks(), recovery.animEndAt());
                    assertTrue(name, recovery.animActive(recovery.logicFreeAt()));
                    assertTrue(name, recovery.animEndAt() < period);
                }
            }
        }
    }
}
