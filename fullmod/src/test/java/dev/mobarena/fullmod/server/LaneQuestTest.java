package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.MatchItems;
import dev.mobarena.fullmod.match.MatchMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.junit.Test;

import static org.junit.Assert.*;

public class LaneQuestTest {
    private static List<String> bag() {
        return new ArrayList<>(Collections.nCopies(MatchItems.SLOTS, ""));
    }

    @Test public void bottomRequiresOneHundredActualBottomLastHitsAndRewardsFutureKillsOnAnyLane() {
        var q = new LaneQuest();
        for (int i = 0; i < 100; i++) {
            assertEquals(.5, q.factor("bot", "top", i), 0);
            assertEquals(7, q.minion("bot", "mid", 14, i));
            assertEquals(0, q.minion("bot", "bot", 0, i));
        }
        assertFalse(q.bootSlot());
        for (int i = 0; i < 99; i++) assertEquals(20, q.minion("bot", "bot", 20, i));
        assertFalse(q.bootSlot());
        assertEquals(50, q.minion("bot", "bot", 50, 100));
        assertTrue(q.bootSlot());
        assertEquals(1, q.factor("bot", "top", 101), 0);
        assertEquals(16, q.minion("bot", "mid", 14, 101));
        assertEquals(52, q.minion("bot", "bot", 50, 102));
        assertFalse(new LaneQuest().bootSlot());
    }

    @Test public void bridgeAndOtherPositionsCannotUnlockTheExtraSlot() {
        for (String role : List.of("mid", "support", "top")) {
            var q = new LaneQuest();
            for (int i = 0; i < 120; i++) assertEquals(20, q.minion(role, "bot", 20, i));
            assertFalse(q.bootSlot());
        }
    }

    @Test public void bootsMoveWithoutOverwritingOtherGearAndAnEmptyFootwearSlotAcceptsLaterPurchases() {
        var full = new ArrayList<>(List.of("trinity","kraken","steelcaps","heart","spark","spring"));
        LaneQuest.unlockBoots(full);
        LaneQuest.unlockBoots(full);
        assertEquals(List.of("trinity","kraken","","heart","spark","spring","steelcaps"), full);
        var noShoes = new ArrayList<>(List.of("trinity","kraken","heart","heart","spark","spring"));
        LaneQuest.unlockBoots(noShoes);
        assertEquals("", noShoes.get(MatchItems.BOOT_SLOT));
        assertEquals("", MatchItems.restriction("berserker", noShoes, "bot"));
        assertFalse(MatchItems.restriction("boots", full, "bot").isEmpty());
    }

    @Test public void jungleLastHitCountsUseRoomSecondsNotEngineTicksOrFixedMinuteBuckets() {
        var q = new LaneQuest();
        int now = 59 * 20;
        for (int i = 0; i < 10; i++) assertEquals(20, q.minion("jungle", "bot", 20, now));
        assertEquals(.5, q.factor("jungle", "top", now + 20), 0);
        assertEquals(10, q.minion("jungle", "mid", 20, now + 20));
        assertEquals(.5, q.factor("jungle", "bot", now + 1200 - 1), 0);
        assertEquals(1, q.factor("jungle", "bot", now + 1200), 0);
        now = 14 * 60 * 20;
        for (int i = 0; i < 10; i++) assertEquals(14, q.minion("jungle", "top", 14, now - 1));
        assertEquals(7, q.minion("jungle", "bot", 14, now - 1));
        assertEquals(14, q.minion("jungle", "bot", 14, now));
    }

    @Test public void campThirtyFiveEvolvesExactlyTheOwnedPetAndOnlyFutureCampsPayTheBonus() {
        for (String pet : List.of("pet_blue", "pet_green", "pet_red")) {
            var q = new LaneQuest();
            var bag = bag();
            bag.set(0, "shard");
            for (int i = 0; i < 40; i++) assertEquals(0, q.camp(bag));
            assertEquals("", q.pet(bag));
            assertEquals(600, q.smite(1));
            bag.set(3, pet);
            for (int i = 0; i < 19; i++) assertEquals(0, q.camp(bag));
            assertEquals(600, q.smite(18));
            assertEquals(0, q.camp(bag));
            assertEquals(900, q.smite(1));
            for (int i = 20; i < 34; i++) assertEquals(0, q.camp(bag));
            assertFalse(q.petDone());
            assertEquals(900, q.smite(18));
            assertEquals(pet, q.pet(bag));
            assertEquals(0, q.camp(bag));
            assertTrue(q.petDone());
            assertEquals("shard", bag.get(0));
            assertEquals("", bag.get(3));
            assertEquals(MatchItems.SLOTS, bag.size());
            bag.set(3, "boots");
            assertEquals(1200, q.smite(7));
            assertEquals(pet, q.pet(bag));
            assertEquals(10, q.camp(bag));
            assertEquals("boots", bag.get(3));
        }
    }

    @Test public void speedIsForRiftCampsAndRiverNotBasesRoadsOrTheBridge() {
        var map = new MatchMap(768, 64, -256, "rift");
        for (var camp : map.camps()) assertTrue(camp.id(), LaneQuest.wild(map, camp.pos()));
        assertTrue(LaneQuest.wild(map, map.at(0, 0)));
        for (int side : List.of(0, 1)) {
            assertFalse(LaneQuest.wild(map, map.fountain(side)));
            assertFalse(LaneQuest.wild(map, map.nexus(side)));
            assertFalse(LaneQuest.wild(map, map.tower(side, 1, 1)));
        }
        assertFalse(LaneQuest.wild(map, map.at(120, 120)));
        var bridge = new MatchMap(0, 64, 0, "abyss");
        assertFalse(LaneQuest.wild(bridge, bridge.at(0, 0)));
    }

    @Test public void salaryRechargesEveryEighteenSecondsWithNoStoredOverflowOrUnequippedRefills() {
        for (int hz : List.of(20, 60, 120)) {
            var w = new LaneQuest.Wages();
            long step = 18L * hz;
            assertEquals(0, w.update(true, 0, step));
            assertEquals(0, w.update(true, step - 1, step));
            assertEquals(1, w.update(true, step, step));
            assertEquals(3, w.update(true, 10 * step, step));
            w.spend(20, 10 * step, step);
            assertEquals(2, w.update(true, 11 * step - 1, step));
            assertEquals(3, w.update(true, 11 * step, step));
            w.spend(22, 11 * step, step);
            w.spend(22, 11 * step, step);
            assertEquals(1, w.update(false, 11 * step, step));
            assertEquals(1, w.update(true, 20 * step, step));
            assertEquals(2, w.update(true, 21 * step, step));
        }
    }

    @Test public void wagesCountOnlyPaidGoldAndUpgradeTheHeldItemInPlaceOncePerTier() {
        for (int pay : List.of(20, 22)) {
            var w = new LaneQuest.Wages();
            var bag = new ArrayList<>(List.of("atlas", "boots", "heart", "spring", "spark", "veil"));
            int upgrades = 0;
            w.update(true, 0, 18);
            w.spend(800, 1, 18); // no charge
            for (int i = 1; (i - 1) * pay < 800; i++) {
                assertEquals(1, w.update(true, i * 18L, 18));
                w.spend(0, i * 18L, 18);
                w.spend(pay, i * 18L, 18);
                if (w.upgrade(bag)) upgrades++;
                assertEquals(i * pay < 400 ? "atlas" : i * pay < 800 ? "compass" : "bounty_world", bag.get(0));
                assertEquals(6, bag.size());
            }
            assertEquals(2, upgrades);
            assertEquals(0, w.update(true, 10000, 18));
            assertEquals("boots", bag.get(1));
            for (String id : List.of("bloodsong", "celestial", "sleigh", "dreammaker", "zaz")) {
                assertEquals("", MatchItems.restriction(id, bag, "support"));
                assertEquals(0, MatchItems.cost(MatchItems.find(id), bag));
            }
            assertTrue(w.done());
        }
    }

    @Test public void executeIsStrictAndOnlyPaysForTheOneConfirmedLastHit() {
        assertFalse(LaneQuest.low(50, 100, false));
        assertTrue(LaneQuest.low(49, 100, false));
        assertFalse(LaneQuest.low(30, 100, true));
        assertTrue(LaneQuest.low(29, 100, true));
        assertFalse(LaneQuest.low(0, 100, false));
        var w = new LaneQuest.Wages();
        UUID first = new UUID(1, 2), second = new UUID(1, 3);
        w.mark(first, 20);
        assertFalse(w.claim(second, 20));
        assertTrue(w.claim(first, 20));
        assertFalse(w.claim(first, 20));
        w.mark(second, 21);
        assertFalse(w.claim(second, 22));
    }
}
