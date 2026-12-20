package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.match.MatchItems;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class MageGearTest {
    private static final double EPS = 1e-7;
    private static final long SECOND = EngineClock.secondsToTicks(1);

    @Test public void spellShieldOnlyRechargesAfterFortyUninterruptedSeconds() {
        var inventory = new java.util.ArrayList<String>();
        var gear = new Gear(null, inventory, new LaneQuest());
        gear.championHit();
        assertFalse(gear.consumeSpellShield());
        inventory.add("banshee");
        gear.championHit();
        assertTrue(gear.consumeSpellShield());
        assertFalse(gear.consumeSpellShield());
        gear.now += gear.ticks(39);
        gear.championHit();
        inventory.set(0, "edge_night");
        gear.now += gear.ticks(40) - 1;
        assertFalse(gear.consumeSpellShield());
        gear.now++;
        gear.championHit();
        assertTrue(gear.consumeSpellShield());
    }

    @Test public void spellItemsUseEngineCooldownOnlyForManualActivations() {
        var mages = MatchItems.ALL.stream().filter(item -> item.category().equals("法师")).toList();
        assertEquals(Set.of("luden", "deathcap", "zhonya", "shadowflame", "void_staff", "liandry", "rylai",
                "morello", "lich_bane", "stormsurge", "horizon", "banshee", "roa", "seraph", "rocketbelt",
                "cosmic", "riftmaker", "blackfire"), mages.stream().map(MatchItems.Item::id).collect(Collectors.toSet()));
        for (var item : mages) {
            assertEquals(item.id(), switch (item.id()) {
                case "zhonya" -> 120;
                case "rocketbelt" -> 40;
                default -> 0;
            }, item.cooldownSeconds());
        }
        assertEquals(.4, MatchItems.find("void_staff").stats().get("magic_penetration_percent"), EPS);
        assertEquals(15, MatchItems.find("shadowflame").stats().get("magic_penetration"), EPS);
        assertEquals(40, MatchItems.find("banshee").stats().get("magic_resist"), EPS);
    }

    @Test public void stormCountsSameTickAndDropsOnlyExpiredImpacts() {
        var window = new MageGear.StormWindow();
        long duration = EngineClock.secondsToTicks(2.5);
        assertFalse(window.record(0, duration, 110, 1000));
        assertFalse(window.record(SECOND, duration, 30, 1000));
        assertFalse(window.record(SECOND, duration, 90, 1000));
        assertFalse(window.record(duration + 1, duration, 20, 1000));
        assertTrue(window.record(duration + SECOND, duration, 110, 1000));
        assertFalse(window.expired(duration * 2 + SECOND, duration));
        assertTrue(window.expired(duration * 2 + SECOND + 1, duration));
    }

    @Test public void stormIsTargetLocalAndThresholdIsInclusive() {
        var first = new MageGear.StormWindow();
        var second = new MageGear.StormWindow();
        long duration = EngineClock.secondsToTicks(2.5);
        assertFalse(first.record(0, duration, 249, 1000));
        assertFalse(second.record(0, duration, 1, 1000));
        assertTrue(first.record(duration, duration, 1, 1000));
        assertFalse(second.record(duration, duration, 248, 1000));
    }

    @Test public void burnTotalsAtThreeSecondsAndNoFurtherTicks() {
        var b = new MageGear.Burn();
        long step = EngineClock.secondsToTicks(.5);
        b.refresh(0, step);
        assertEquals(0, b.pulses(step - 1, step));
        assertEquals(1, b.pulses(step, step));
        assertEquals(0, b.pulses(step, step));
        assertFalse(b.expired(3 * SECOND - 1));
        assertEquals(5, b.pulses(3 * SECOND, step));
        assertTrue(b.expired(3 * SECOND));
        assertEquals(0, b.pulses(4 * SECOND, step));
        assertEquals(150, 6 * MageGear.burnPulse(true, false, 2500, 200), EPS);
        assertEquals(72, 6 * MageGear.burnPulse(false, true, 2500, 200), EPS);
        assertEquals(222, 6 * MageGear.burnPulse(true, true, 2500, 200), EPS);
    }

    @Test public void refreshDoesNotStackOrPostponeBurnPulses() {
        var b = new MageGear.Burn();
        long step = EngineClock.secondsToTicks(.5);
        b.refresh(0, step);
        b.refresh(step - 1, step);
        b.refresh(step - 1, step);
        assertEquals(1, b.pulses(step, step));
        b.refresh(2 * step, step);
        assertEquals(1, b.pulses(2 * step, step));
        assertEquals(6, b.pulses(8 * step, step));
        assertTrue(b.expired(8 * step));
        b.refresh(10 * step, step);
        assertEquals(0, b.pulses(10 * step, step));
        assertEquals(6, b.pulses(16 * step, step));
    }

    @Test public void rodUsesPurchaseClockAndOnlyOneLevelPerMatch() {
        var rod = new MageGear.Growth();
        long minute = 60 * SECOND;
        assertFalse(rod.update(20 * minute, minute));
        rod.equip(true, 30 * minute);
        assertFalse(rod.update(31 * minute - 1, minute));
        assertTrue(rod.update(31 * minute, minute));
        assertEquals(1, rod.stacks());
        assertFalse(rod.update(31 * minute, minute));
        assertTrue(rod.update(40 * minute - 1, minute));
        assertFalse(rod.claimLevel());
        assertTrue(rod.update(40 * minute, minute));
        assertTrue(rod.claimLevel());
        assertFalse(rod.claimLevel());
        assertFalse(rod.update(41 * minute, minute));
        rod.equip(false, 41 * minute);
        assertEquals(0, rod.stacks());
        rod.equip(true, 42 * minute);
        assertTrue(rod.update(95 * minute, minute));
        assertEquals(10, rod.stacks());
        assertFalse(rod.claimLevel());
    }

    @Test public void barrageDiminishesOnRepeatTargetsAndSpellbladeUsesBaseAd() {
        assertEquals(0, MageGear.barrageDamage(200, 0), EPS);
        assertEquals(85, MageGear.barrageDamage(200, 1), EPS);
        assertEquals(127.5, MageGear.barrageDamage(200, 2), EPS);
        assertEquals(297.5, MageGear.barrageDamage(200, 6), EPS);
        assertEquals(155, MageGear.lich(100, 200), EPS);
    }

    @Test public void distinctRampCapsAndShadowflameThreshold() {
        assertEquals(1, MageGear.ramp(0, true, true), EPS);
        assertEquals(1.08, MageGear.ramp(2, true, true), EPS);
        assertEquals(1.06, MageGear.ramp(5, true, false), EPS);
        assertEquals(1.08, MageGear.ramp(5, false, true), EPS);
        assertEquals(1.14, MageGear.ramp(8, true, true), EPS);
        assertEquals(1, MageGear.shadow("magic", 400, 1000), EPS);
        assertEquals(1.2, MageGear.shadow("magic", 399, 1000), EPS);
        assertEquals(1.2, MageGear.shadow("true", 399, 1000), EPS);
        assertEquals(1, MageGear.shadow("physical", 399, 1000), EPS);
    }

    @Test public void seraphUsesCurrentManaAndOnlyTriggersBelowThreshold() {
        assertEquals(0, MageGear.lifeline(450, 1000, 150, 500), EPS);
        assertEquals(300, MageGear.lifeline(450, 1000, 151, 500), EPS);
        assertEquals(200, MageGear.lifeline(299, 1000, 1, 0), EPS);
        assertEquals(0, MageGear.lifeline(1, 1000, 0, 500), EPS);
    }

    @Test public void flatConversionsPrecedeTheSingleTotalApMultiplier() {
        assertEquals(1, MageGear.multiplier(false, 0), EPS);
        assertEquals(1.35, MageGear.multiplier(true, 0), EPS);
        assertEquals(1.43, MageGear.multiplier(true, 2), EPS);
        assertEquals(1.20, MageGear.multiplier(false, 5), EPS);
        assertEquals(50, MageGear.conversion(true, true, 1500, 1000), EPS);
        assertEquals(20, MageGear.conversion(false, true, 1500, 1000), EPS);
        assertEquals(0, MageGear.conversion(true, false, -200, 1000), EPS);
    }

    @Test public void beltFanIsSymmetricAroundTheCursorHeading() {
        Vec3 heading = new Vec3(1, 0, 0);
        Vec3 center = MageGear.rocketVector(heading, 3);
        assertEquals(1, center.x, EPS);
        assertEquals(0, center.z, EPS);
        for (int index = 0; index < 3; index++) {
            Vec3 left = MageGear.rocketVector(heading, index);
            Vec3 right = MageGear.rocketVector(heading, 6 - index);
            assertEquals(Math.cos(Math.toRadians((3 - index) * 10)), left.x, .0002);
            assertEquals(left.x, right.x, .0002);
            assertEquals(-left.z, right.z, .0002);
            assertTrue(left.x > 0);
        }
    }
}
