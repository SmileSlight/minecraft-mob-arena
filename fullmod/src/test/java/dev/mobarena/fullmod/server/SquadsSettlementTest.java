package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.server.EngineV2SquadsBiomes.SurgeResult;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.function.Predicate;
import org.junit.Test;

import static org.junit.Assert.*;

public final class SquadsSettlementTest {
    @Test public void intersectingJawsCannotHitTwiceOrRetryAConsumedShield() {
        var attempted = new HashSet<String>();
        var calls = new ArrayList<String>();
        var roots = new ArrayList<String>();
        Predicate<String> damage = target -> {
            calls.add(target);
            return !target.equals("shield");
        };
        EngineV2SquadsBiomes.strikeJawLine(List.of("shield", "a", "b"), attempted, damage, roots::add);
        EngineV2SquadsBiomes.strikeJawLine(List.of("shield", "a", "c", "d"), attempted, damage, roots::add);
        EngineV2SquadsBiomes.strikeJawLine(List.of("b", "c"), attempted, damage, roots::add);
        assertEquals(List.of("shield", "a", "b", "c", "d"), calls);
        assertEquals(List.of("a", "c"), roots);
    }

    @Test public void surgeRequiresConfirmedHeroContactAndAnActualExecutionToReset() {
        var result = SurgeResult.MISS;
        assertEquals(result, result.include(false, true, true, true)); // executed minion
        assertEquals(result, result.include(true, false, true, false)); // blocked
        assertEquals(result, result.include(true, false, true, true)); // already down
        assertEquals(SurgeResult.HIT, result.include(true, true, true, false)); // death prevented
        assertEquals(SurgeResult.HIT, result.include(true, true, false, true)); // normal damage
        assertEquals(SurgeResult.EXECUTION, result.include(true, true, true, true));
    }

    @Test public void surgeKeepsItsStrongestOutcomeAcrossMixedTargets() {
        var result = SurgeResult.MISS.include(true, true, false, false);
        assertEquals(SurgeResult.HIT, result.include(true, false, true, false));
        result = result.include(true, true, true, true);
        assertEquals(SurgeResult.EXECUTION, result.include(true, true, false, false));
        assertEquals(SurgeResult.EXECUTION, result.include(false, false, false, false));
    }

    @Test public void raisingGhoulsRequiresAtLeastTwoGraves() {
        assertFalse(EngineV2SquadsBiomes.canRaise(0));
        assertFalse(EngineV2SquadsBiomes.canRaise(1));
        assertTrue(EngineV2SquadsBiomes.canRaise(2));
        assertTrue(EngineV2SquadsBiomes.canRaise(6));
    }

    @Test public void gravesRequireOpponentOrNeutralCampAndARealSeat() {
        for (int side = 0; side < 2; side++) {
            assertTrue(EngineV2SquadsBiomes.graveSide(side, 1 - side, false));
            assertTrue(EngineV2SquadsBiomes.graveSide(side, -1, true));
            assertFalse(EngineV2SquadsBiomes.graveSide(side, side, false));
            assertFalse(EngineV2SquadsBiomes.graveSide(side, -1, false));
            assertFalse(EngineV2SquadsBiomes.graveSide(side, side, true));
        }
        assertFalse(EngineV2SquadsBiomes.graveSide(-1, -1, true));
    }

    @Test public void distantAlliedAndOtherLayerDeathsDoNotCount() {
        assertTrue(EngineV2SquadsBiomes.graveInReach(true, true, 144));
        assertFalse(EngineV2SquadsBiomes.graveInReach(true, true, 144.01));
        assertFalse(EngineV2SquadsBiomes.graveInReach(true, false, 4));
        assertFalse(EngineV2SquadsBiomes.graveInReach(false, true, 4));
    }

    @Test public void biteAndHeroGravesPreserveTheThirdUnitCadence() {
        var tally = new EngineV2SquadsBiomes.GraveTally();
        assertTrue(tally.record(false, true));
        assertTrue(tally.record(true, false));
        assertFalse(tally.record(false, false));
        assertTrue(tally.record(false, false));
        assertFalse(tally.record(false, false));
        assertFalse(tally.record(false, false));
        assertTrue(tally.record(false, true));
        assertFalse(tally.record(false, false));
    }
}
