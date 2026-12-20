package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.MatchItems;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public final class InspirationRunesTest {
    private static final double EPS = 1e-7;
    private static final UUID A = new UUID(1, 1), B = new UUID(2, 2);

    @Test public void firstStrikeOpensOnceOnOneOpponentForExactlyThreeSeconds() {
        for (long second : new long[]{20, 60, 120}) {
            var trade = new InspirationRunes.Opening();
            long start = 200 * second, cd = 25 * second;
            assertTrue(trade.contact(A, true, start, second, cd));
            assertFalse(trade.contact(A, true, start + 1, second, cd));
            assertFalse(trade.contact(B, true, start + 2, second, cd));
            assertEquals(7, trade.bonus(A, 100, start), EPS);
            assertEquals(0, trade.bonus(B, 100, start), EPS);
            assertEquals(7, trade.bonus(A, 100, start + 3 * second - 1), EPS);
            assertEquals(0, trade.bonus(A, 100, start + 3 * second), EPS);
            trade.reset();
            assertFalse(trade.contact(A, true, start + cd - 1, second, cd));
            trade.reset();
            assertTrue(trade.contact(B, true, start + cd, second, cd));
        }
    }

    @Test public void firstStrikeAllowsQuarterSecondResponseButNotLateRetaliationOrProlongedCombat() {
        for (long second : new long[]{20, 60, 120}) {
            var trade = new InspirationRunes.Opening();
            long cd = 15 * second;
            assertFalse(trade.contact(A, false, 0, second, cd));
            assertTrue(trade.contact(A, true, second / 4, second, cd));
            assertFalse(trade.contact(A, false, cd, second, cd));
            assertFalse(trade.contact(A, true, cd + second / 4 + 1, second, cd));
            for (int i = 1; i < 20; i++) assertFalse(trade.contact(A, true, cd + i * second, second, cd));
            assertTrue(trade.contact(B, true, cd + 25 * second, second, cd));
        }
    }

    @Test public void smallFirstStrikeHitsAccumulateInsteadOfRoundingPerProjectile() {
        var trade = new InspirationRunes.Opening();
        int paid = 0;
        for (int i = 0; i < 20; i++) paid += trade.coins(true, 1);
        assertEquals(7, paid);
        assertEquals(10, trade.coins(false, 20));
        assertEquals(0, trade.coins(false, -20));
    }

    @Test public void iceUsesThreeFiniteGroundRaysRatherThanAnEntireDisc() {
        var center = new Vec3(10, 40, -4);
        var field = new InspirationRunes.Ice(center, center.add(2, 9, 0), 240, .2);
        assertEquals(3, field.tips.size());
        for (var tip : field.tips) {
            assertEquals(InspirationRunes.Ice.LENGTH, tip.distanceTo(center), .01);
            assertTrue(field.covers(tip, 239));
        }
        assertTrue(field.covers(center.add(5, 2, .79), 239));
        assertFalse(field.covers(center.add(5, 0, .81), 239));
        assertFalse(field.covers(center.add(-4, 0, 0), 239));
        assertFalse(field.covers(center.add(8, 0, 0), 239));
        assertFalse(field.covers(center, 240));
        var overlap = new InspirationRunes.Ice(center, center, 240, .2);
        assertTrue(overlap.covers(center.add(0, 0, 5), 0));
    }

    @Test public void glacialUsesBonusAdAndFractionalHealAndShieldPower() {
        assertEquals(.20, InspirationRunes.glacialSlow(0, 0, 0), EPS);
        assertEquals(.44, InspirationRunes.glacialSlow(100, 100, .10), EPS);
        assertEquals(.68, InspirationRunes.glacialSlow(200, 200, .20), EPS);
        assertEquals(1, InspirationRunes.glacialSlow(1_000, 0, 0), EPS);
    }

    @Test public void freeBootsWaitForAnEmptySlotAndRetainTheirEnchantmentThroughAnUpgrade() {
        var shoes = new InspirationRunes.Footwear();
        var inventory = new ArrayList<>(Collections.nCopies(6, "shard"));
        assertFalse(shoes.deliver(inventory, 720 * 20));
        assertTrue(shoes.pending());
        inventory.set(2, "");
        assertTrue(shoes.deliver(inventory, 721 * 20));
        assertEquals("boots", inventory.get(2));
        inventory.set(2, "mercury");
        shoes.replaced(inventory);
        assertTrue(shoes.enchanted());
        inventory.set(2, "");
        shoes.replaced(inventory);
        assertFalse(shoes.enchanted());
        assertFalse(shoes.pending());
        assertFalse(shoes.deliver(inventory, 999 * 20));
    }

    @Test public void takedownsReduceTheRoomDeadlineAndAwardInTheIndependentFootwearSlot() {
        var shoes = new InspirationRunes.Footwear();
        var inventory = new ArrayList<>(Collections.nCopies(7, ""));
        assertEquals(720, shoes.remaining(0));
        shoes.takedown();
        shoes.takedown();
        assertEquals(630, shoes.remaining(0));
        assertEquals(1, shoes.remaining(630 * 20 - 1));
        assertFalse(shoes.deliver(inventory, 630 * 20 - 1));
        assertTrue(shoes.deliver(inventory, 630 * 20));
        assertEquals(0, shoes.remaining(631 * 20));
        assertEquals("boots", inventory.get(6));
        assertTrue(inventory.getFirst().isEmpty());
    }

    @Test public void cashbackUsesFullLegendaryPriceNotTheRemainingComponentBill() {
        var item = MatchItems.find("luden");
        assertEquals(1600, MatchItems.cost(item, List.of("spark", "spark", "dial")));
        assertEquals(171, InspirationRunes.cashback(item));
        assertEquals(199, InspirationRunes.cashback(MatchItems.find("trinity")));
        for (String id : List.of("shard", "boots", "mercury", "bounty_world", "bloodsong", "pet_red", "doran_blade"))
            assertEquals(0, InspirationRunes.cashback(MatchItems.find(id)));
    }

    @Test public void jackCountsEachEquipmentAttributeOnceIncludingTheExtraBootSlot() {
        assertEquals(0, InspirationRunes.jack(List.of("", "control_ward")), EPS);
        assertEquals(2.5, InspirationRunes.jack(List.of("shard", "shard")), EPS);
        assertEquals(10, InspirationRunes.jack(List.of("trinity", "shard")), EPS);
        assertEquals(22.5, InspirationRunes.jack(List.of("trinity", "shard", "lens")), EPS);
        // AD, AS, HP, haste, AP, mana, armor, crit, crit multiplier, boots' flat speed.
        assertEquals(50, InspirationRunes.jack(List.of("trinity", "luden", "vow", "infinity", "", "", "boots")), EPS);
    }

    @Test public void cosmicAddsToExistingBootHasteAndJackChangesWithThePurchasedStats() {
        var bag = new ArrayList<>(List.of("trinity", "luden"));
        var gear = new Gear(null, bag, new LaneQuest());
        var effects = gear.effect(InspirationRunes.class);
        var stats = new HashMap<>(MatchItems.find("lucidity").stats());
        gear.runes = new RuneEffects("400002110000");
        effects.stats(gear, stats);
        assertEquals(28, stats.get("summoner_haste"), EPS);
        assertEquals(10, stats.get("item_haste"), EPS);
        gear.runes = new RuneEffects("400022110000");
        stats.clear();
        effects.stats(gear, stats);
        assertEquals(25, stats.get("ability_power"), EPS);
        bag.remove("luden");
        stats.clear();
        effects.stats(gear, stats);
        assertEquals(6, stats.get("attack_damage"), EPS);
    }

    @Test public void approachDependsOnTravelDirectionInsteadOfViewHeading() {
        var delta = new Vec3(4, 12, 0);
        assertTrue(InspirationRunes.approaching(new Vec3(.1, -3, .1), delta));
        assertFalse(InspirationRunes.approaching(new Vec3(-.1, 0, .1), delta));
        assertFalse(InspirationRunes.approaching(new Vec3(0, 0, .1), delta));
        assertFalse(InspirationRunes.approaching(Vec3.ZERO, delta));
    }
}
