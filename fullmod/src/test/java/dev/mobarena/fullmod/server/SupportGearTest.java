package dev.mobarena.fullmod.server;

import java.util.HashMap;
import java.util.UUID;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public final class SupportGearTest {
    private static final double EPS = 1e-8;
    private static final UUID SOURCE = new UUID(0, 1), ALLY = new UUID(0, 2), OTHER = new UUID(0, 3);

    @Test public void celestialNeedsQuietTimeAndAChampionHitAndPulsesOnlyOnce() {
        for (int second : new int[]{20, 60, 120}) {
            var guard = new SupportGear.Celestial();
            long window = second * 2L, recharge = second * 18L;
            guard.reset(recharge);
            assertFalse(guard.tick(recharge - 1, false));
            assertEquals(100, guard.incoming(recharge - 1, window, recharge, true, false, 100), EPS);
            guard.tick(recharge, true);
            assertEquals(100, guard.incoming(recharge, window, recharge, true, false, 100), EPS);
            long first = 2 * recharge;
            guard.tick(first, false);
            assertEquals(100, guard.incoming(first, window, recharge, false, false, 100), EPS);
            assertEquals(50, guard.incoming(first, window, recharge, true, false, 100), EPS);
            assertEquals(50, guard.incoming(first + window - 1, window, recharge, false, false, 100), EPS);
            assertFalse(guard.tick(first + window - 1, true));
            assertTrue(guard.tick(first + window, true));
            assertFalse(guard.tick(first + window, true));
            guard.tick(first + recharge - 1, false);
            assertEquals(100, guard.incoming(first + recharge - 1, window, recharge, true, false, 100), EPS);
            guard.tick(first + recharge, false);
            assertEquals(60, guard.incoming(first + recharge, window, recharge, true, true, 100), EPS);
        }
    }

    @Test public void dreamBubblesConsumeIndependentlyAndDoNotLeaveLeftoverProtection() {
        var dream = new SupportGear.Dream();
        dream.grant(180, 1);
        assertEquals(60, dream.attack(0), EPS);
        assertEquals(0, dream.attack(1), EPS);
        assertEquals(0, dream.defend(2, 20), EPS);
        assertEquals(80, dream.defend(3, 80), EPS);
        dream.grant(280, 18);
        assertEquals(5, dream.defend(200, 120), EPS);
        assertEquals(90, dream.attack(279), EPS);
        dream.grant(460, 18);
        assertEquals(0, dream.attack(460), EPS);
        assertEquals(120, dream.defend(460, 120), EPS);
    }

    @Test public void mandateDoesNotSelfDetonateOrLeakAcrossVictims() {
        var first = new SupportGear.Marks();
        var second = new SupportGear.Marks();
        first.put(SOURCE, 300);
        second.put(SOURCE, 350);
        assertNull(first.consume(SOURCE, 10));
        assertEquals(SOURCE, first.consume(ALLY, 299));
        assertNull(first.consume(ALLY, 299));
        assertEquals(SOURCE, second.consume(ALLY, 300));
        second.put(SOURCE, 650);
        assertNull(second.consume(ALLY, 650));
    }

    @Test public void twoMandatesDoNotConsumeTheWrongSupportMark() {
        var marks = new SupportGear.Marks();
        marks.put(SOURCE, 900);
        marks.put(OTHER, 920);
        assertEquals(OTHER, marks.consume(SOURCE, 890));
        assertEquals(SOURCE, marks.consume(ALLY, 890));
        assertNull(marks.consume(OTHER, 890));
    }

    @Test public void zekePulsesFiveTimesAtOneSecondIntervalsWithoutRepeatingAPausedTick() {
        for (int second : new int[]{20, 60, 120}) {
            var storm = new SupportGear.Blizzard();
            assertFalse(storm.pulse(80, second));
            storm.start(80);
            for (int i = 0; i < 5; i++) {
                long pulse = 80L + i * second;
                assertFalse(storm.pulse(pulse - 1, second));
                assertTrue(storm.pulse(pulse, second));
                assertFalse(storm.pulse(pulse, second));
            }
            assertFalse(storm.pulse(80L + 5 * second, second));
        }
    }

    @Test public void locketDecayRespectsShieldDamageAndPause() {
        assertEquals(360, SupportGear.fade(360, 360, 0, 150), EPS);
        assertEquals(180, SupportGear.fade(360, 360, 75, 150), EPS);
        assertEquals(14, SupportGear.fade(360, 50, 15, 150), EPS);
        assertEquals(0, SupportGear.fade(360, 50, 75, 150), EPS);
    }

    @Test public void moonstoneDoesNotApplyTheOwnersPowerTwice() {
        assertEquals(35, SupportGear.bounce(100, true, 0), EPS);
        assertEquals(30, SupportGear.bounce(100, false, 0), EPS);
        assertEquals(42, SupportGear.bounce(120, true, .20) * 1.2, EPS);
        assertEquals(36, SupportGear.bounce(120, false, .20) * 1.2, EPS);
    }

    @Test public void dawncoreUsesPercentRegenWithFractionalProgressAndPreservesExistingBonuses() {
        var stats = new HashMap<String, Double>();
        stats.put("ability_power", 45d);
        stats.put("heal_shield_power", .16);
        stats.put("mana_regen", 10d);
        assertEquals(0, SupportGear.dawncore(stats), EPS);
        stats.put("mana_regen_percent", 1.25);
        assertEquals(1.25, SupportGear.dawncore(stats), EPS);
        assertEquals(57.5, stats.get("ability_power"), EPS);
        assertEquals(.185, stats.get("heal_shield_power"), EPS);
    }

    @Test public void controlTriggersDifferFromMikaelCleanse() {
        for (String shared : new String[]{"root", "slow", "tether", "grab", "fear", "stun"}) {
            assertTrue(SupportGear.impairs(shared));
            assertTrue(SupportGear.removable(shared));
        }
        for (String exception : new String[]{"airborne", "suppression"}) {
            assertTrue(SupportGear.impairs(exception));
            assertFalse(SupportGear.removable(exception));
        }
        for (String removable : new String[]{"attack_slow", "blind", "disarm", "silence"}) {
            assertFalse(SupportGear.impairs(removable));
            assertTrue(SupportGear.removable(removable));
        }
        assertFalse(SupportGear.removable("poison"));
        assertFalse(SupportGear.impairs(null));
    }

    @Test public void redemptionUsesTheChosenLocationAndPreservesDirectionAtTheRangeLimit() {
        Vec3 at = new Vec3(7, 65, 8);
        assertEquals(at, SupportGear.clampPoint(at, new Vec3(Double.NaN, 0, 0)));
        Vec3 near = at.add(3, -1, 4);
        assertEquals(near, SupportGear.clampPoint(at, near));
        Vec3 far = SupportGear.clampPoint(at, at.add(-60, 0, 80)).subtract(at);
        assertEquals(-33, far.x, EPS);
        assertEquals(44, far.z, EPS);
    }

    @Test public void levelScalingAndZazUseActualTargetMaxHealth() {
        assertEquals(200, SupportGear.scale(0, 200, 400), EPS);
        assertEquals(400, SupportGear.scale(20, 200, 400), EPS);
        assertEquals(230, SupportGear.scale(18, 100, 230), EPS);
        assertEquals(8, SupportGear.scale(1, 8, 6), EPS);
        assertEquals(6, SupportGear.scale(18, 8, 6), EPS);
        assertEquals(100, SupportGear.burstDamage(150, 2000), EPS);
    }
}
