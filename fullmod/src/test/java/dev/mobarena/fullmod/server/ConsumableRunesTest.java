package dev.mobarena.fullmod.server;

import com.mojang.serialization.JsonOps;
import dev.mobarena.fullmod.Progression;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.match.MatchItems;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ConsumableRunes.*;
import static org.junit.Assert.*;

public class ConsumableRunesTest {
    private static final long SECOND = EngineClock.targetTps();
    private static final int DELIVERY = 120 * MatchPhaseClock.SECOND;
    private static final double EPS = 1e-7;

    @Test public void greedAndPowerAreOneMinuteWindowsAndTheSkillPointIsGrantedOnce() {
        var tonic = new Tonics();
        long span = 60 * SECOND;
        assertEquals(0, tonic.update(2, 10, span));
        assertFalse(tonic.greed(10));
        assertEquals(0, tonic.update(3, 20, span));
        assertTrue(tonic.greed(20));
        assertEquals(Tonics.POWER_CHANGE, tonic.update(6, 30, span));
        assertTrue(tonic.greed(20 + span - 1));
        assertFalse(tonic.greed(20 + span));
        assertEquals(Tonics.GOLD, tonic.update(7, 20 + span, span));
        assertTrue(tonic.power(20 + span));
        assertEquals(Tonics.POINT, tonic.update(9, 21 + span, span));
        assertEquals(Tonics.POWER_CHANGE, tonic.update(9, 30 + span, span));
        assertFalse(tonic.power(30 + span));
        assertEquals(0, tonic.update(18, span * 3, span));
        var skip = new Tonics();
        assertEquals(Tonics.POINT | Tonics.POWER_CHANGE, skip.update(10, 0, span));
        assertEquals(Tonics.GOLD | Tonics.POWER_CHANGE, skip.update(11, span * 2, span));
        assertEquals(0, skip.update(11, span * 2, span));
    }

    @Test public void skillTonicPreservesAnExtraSpentPointThroughSaveAndRespectsUltimateLocksAndCap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var hero = new HeroProfile("", Map.of(), List.of(), 0, Optional.empty()).choose("skeleton");
        assertSame(hero, hero.grantSkillTonic());
        hero = hero.progress(new Progression(9, 0, List.of(4, 3, 1, 1)));
        assertEquals(0, hero.points());
        var buffed = hero.grantSkillTonic();
        assertEquals(1, buffed.points());
        assertSame(buffed, buffed.grantSkillTonic());
        assertSame(buffed, buffed.learn(3));
        buffed = buffed.learn(0).combat(60, HeroProfile.READY);
        assertEquals(0, buffed.points());
        assertEquals(5, buffed.rank(0));
        var encoded = HeroProfile.CODEC.encodeStart(JsonOps.INSTANCE, buffed).getOrThrow();
        var loaded = HeroProfile.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow().reconcile();
        assertEquals(buffed, loaded);
        assertEquals(1, loaded.gain(loaded.need()).points());
        assertEquals(0, loaded.progress(Progression.trainingFull()).points());
        assertEquals(0, hero.points());
    }

    @Test public void warpFrontLoadsFortyPercentButPreservesDurationAndTotalForBothPotions() {
        for (boolean refill : List.of(false, true)) for (boolean warp : List.of(false, true)) {
            var dose = new Dose(7, refill, warp);
            double total = refill ? 100 : 120;
            int seconds = refill ? 12 : 15;
            double first = dose.immediate();
            assertEquals(warp ? .4 * total : 0, first, EPS);
            assertEquals(0, dose.tick(6 + SECOND, SECOND), EPS);
            double pulse = dose.tick(7 + SECOND, SECOND);
            assertEquals((total - first) / seconds, pulse, EPS);
            assertEquals(0, dose.tick(7 + SECOND, SECOND), EPS);
            double middle = dose.tick(6 + SECOND * seconds, SECOND);
            assertFalse(dose.finished());
            assertEquals(total, first + pulse + middle + dose.tick(7 + SECOND * seconds, SECOND), EPS);
            assertTrue(dose.finished());
            assertEquals(0, dose.tick(60 * SECOND, SECOND), EPS);
        }
    }

    @Test public void activeRemovesOnlyThePressedPotionAndRefillableOnlySpendsCharges() {
        var bag = new ArrayList<>(List.of("potion", "", "potion", "refillable", "", ""));
        var g = new Gear(null, bag, new LaneQuest());
        var consumables = new ConsumableRunes();
        consumables.purchased(g, MatchItems.find("refillable"));
        assertFalse(consumables.active(g, "potion", 3));
        assertTrue(consumables.active(g, "potion", 2));
        assertEquals("", bag.get(2));
        assertEquals("potion", bag.get(0));
        assertFalse(consumables.active(g, "potion", 2));
        assertTrue(consumables.active(g, "refillable", 3));
        assertTrue(consumables.active(g, "refillable", 3));
        assertFalse(consumables.active(g, "refillable", 3));
        assertEquals("refillable", bag.get(3));
    }

    @Test public void aFullBagDefersAllThreeBiscuitsAndNeverUsesTheDedicatedShoeSlot() {
        var bag = new ArrayList<>(Collections.nCopies(MatchItems.SLOTS, "shard"));
        bag.add("");
        var stack = new Biscuits();
        assertFalse(stack.deliver(bag, DELIVERY));
        assertFalse(stack.deliver(bag, 3 * DELIVERY));
        assertEquals("", bag.get(MatchItems.BOOT_SLOT));
        assertEquals(0, stack.count());
        bag.set(4, "");
        assertTrue(stack.deliver(bag, 3 * DELIVERY));
        assertEquals(3, stack.count());
        assertEquals("biscuit", bag.get(4));
        Collections.swap(bag, 4, 0);
        assertFalse(stack.consume(bag, 4, false));
        assertTrue(stack.consume(bag, 0, false));
        assertEquals(30, stack.bonusHealth(), EPS);
        assertEquals(2, stack.count());
        assertEquals("biscuit", bag.set(0, ""));
        assertTrue(stack.consume(bag, 0, true));
        assertEquals("biscuit", bag.get(0));
        assertEquals(1, stack.count());
        assertTrue(stack.consume(bag, 0, false));
        assertEquals("", bag.get(0));
        assertFalse(stack.consume(bag, 0, true));
        assertFalse(stack.deliver(bag, 100 * DELIVERY));
        assertEquals(90, stack.bonusHealth(), EPS);
    }

    @Test public void biscuitsArriveAtTwoFourAndSixMinutesAndSellForFiveGoldEach() {
        var bag = new ArrayList<>(Collections.nCopies(MatchItems.SLOTS, ""));
        var stack = new Biscuits();
        assertEquals(5, MatchItems.sellPrice(MatchItems.find("biscuit")));
        for (int i = 1; i <= 3; i++) {
            assertFalse(stack.deliver(bag, i * DELIVERY - 1));
            assertTrue(stack.deliver(bag, i * DELIVERY));
            assertFalse(stack.deliver(bag, i * DELIVERY));
            assertEquals(i, stack.count());
            assertEquals(1, Collections.frequency(bag, "biscuit"));
        }
    }
}
