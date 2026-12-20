package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.MatchItems;
import dev.mobarena.fullmod.match.SummonerBook;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import static dev.mobarena.fullmod.server.MatchBotSummoners.*;
import static org.junit.Assert.*;

public final class MatchBotSummonersTest {
    private static BattleLoadout.Slot slot(String id, int ticks) {
        return new BattleLoadout.Slot(id, id, true, ticks, MatchItems.find(id).cooldownSeconds() * 60);
    }

    @Test public void castsResolveByIdentityAndReadinessEvenWhenBindingsAreReversed() {
        var choices = new java.util.HashSet<String>();
        for (var hero : List.of("skeleton", "zombie", "parched", "blaze", "spider")) {
            for (String lane : MatchDraft.LANES) {
                var pair = SummonerBook.recommend(hero, lane);
                choices.addAll(pair);
                var state = List.of(slot(pair.getLast(), 0), slot(pair.getFirst(), 30));
                assertEquals(0, available(state, pair.getLast()));
                assertEquals(-1, available(state, pair.getFirst()));
            }
        }
        assertEquals(new java.util.HashSet<>(SummonerBook.IDS), choices);
        assertEquals(1, available(List.of(slot("ignite", 0), slot("blink", 0)), "blink"));
        assertEquals(-1, available(List.of(slot("hexflash", 0), slot("heal", 0)), "blink"));
        assertEquals(-1, available(List.of(new BattleLoadout.Slot("ignite", "引燃", false, 0, 0)), "ignite"));
    }

    @Test public void expendsAChargeOnHeroesOnlyAfterFinalEvolutionAndReservesTheLastUnlessLethal() {
        for (int camps : List.of(0, 19, 20, 34))
            assertFalse(smiteHero(SummonerBook.smite(camps), 2, 1, true, false));
        int evolved = SummonerBook.smite(35);
        assertFalse(smiteHero(evolved, 0, 10, true, false));
        assertFalse(smiteHero(evolved, 1, 41, true, false));
        assertTrue(smiteHero(evolved, 1, 40, false, true));
        assertTrue(smiteHero(evolved, 2, 250, true, true));
        assertTrue(smiteHero(evolved, 2, 250, false, false));
        assertFalse(smiteHero(evolved, 2, 250, false, true));
    }

    @Test public void cleanseNeverSpendsIntoSuppressionOrAirborneAndRecognizesBothSummonerDebuffs() {
        assertFalse(canCleanse(true, false, true, true, true, .2));
        assertFalse(canCleanse(false, true, true, true, true, .2));
        assertTrue(canCleanse(false, false, true, false, false, 1));
        assertTrue(canCleanse(false, false, false, true, false, 1));
        assertTrue(canCleanse(false, false, false, false, true, .25));
        assertFalse(canCleanse(false, false, false, false, true, .9));
        assertFalse(canCleanse(false, false, false, false, false, .2));
    }

    @Test public void tacticalEscapeUsesCurrentFourBlockRangeAndGhostChasesOnlyLowHealthTargets() {
        assertTrue(usefulBlink(3.95, 2.2));
        assertFalse(usefulBlink(3.95, .4));
        assertFalse(usefulBlink(2.5, 2.5));
        assertTrue(needGhost(true, true, .25, .8));
        assertFalse(needGhost(false, true, .85, .25));
        assertFalse(needGhost(false, false, .2, .25));
        assertTrue(needGhost(false, false, .8, .25));
        assertFalse(needGhost(false, false, .8, .95));
    }

    @Test public void igniteUsesRealLevelAndWillNotOverlapAnAllysBurn() {
        assertTrue(ignite(1, 70, .1, false, true));
        assertFalse(ignite(1, 71, .1, false, true));
        assertTrue(ignite(18, 410, .3, false, true));
        assertTrue(ignite(18, 480, .3, false, false));
        assertFalse(ignite(18, 200, .3, true, false));
        assertFalse(ignite(18, 900, .8, false, false));
    }

    @Test public void hexflashIsOnlyAnApproachFromConcealmentWithinActualReachWithBackup() {
        assertTrue(canAmbush(true, .9, 4.25, 1, 1));
        assertFalse(canAmbush(true, .9, 4.26, 1, 1));
        assertFalse(canAmbush(false, .9, 3, 1, 1));
        assertFalse(canAmbush(true, .9, 3, 1, 2));
        assertFalse(canAmbush(true, .4, 3, 1, 1));
        assertFalse(canAmbush(true, .9, .1, 1, 1));
    }

    @Test public void teleportWaitsForRefillAndARealSafeReturnOpportunity() {
        assertFalse(returnReady(0, 1, 100, 1, 0));
        assertFalse(returnReady(2000, .6, 100, 1, 0));
        assertFalse(returnReady(2000, 1, 33, 1, 0));
        assertFalse(returnReady(2000, 1, 100, .1, 0));
        assertFalse(returnReady(2000, 1, 100, .9, 2));
        assertTrue(returnReady(2000, 1, 100, .9, 1));
    }

    @Test public void freeBootsDoNotBlockStarterOrNextLegendaryAndNeverChangeTheRealBag() {
        var opening = new MatchBotLoadout.Bag(Collections.nCopies(6, ""), 500, "", false, false);
        assertSame(opening, MatchBotLoadout.reserveBoots(opening, "berserker"));
        var bag = new MatchBotLoadout.Bag(List.of("doran_blade", "kraken", "", "", "", ""), 3400, "", false, false);
        var order = MatchBotLoadout.order("skeleton", "mid", MatchBotLoadout.reserveBoots(bag, "berserker"));
        assertEquals(new MatchBotLoadout.Order("buy", "phantom_dancer"), order);
        assertEquals("", bag.equipment().getLast());
        assertEquals(new MatchBotLoadout.Order("buy", "berserker"), MatchBotLoadout.order("skeleton", "mid", bag));
    }
}
