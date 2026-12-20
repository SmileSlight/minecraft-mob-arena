package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.CampTiming;
import org.junit.Test;

import static dev.mobarena.fullmod.server.MatchJungle.Loot.*;
import static org.junit.Assert.*;

public final class MatchJungleEconomyTest {
    @Test public void clearingEveryOpeningCampGivesLevelFourOnlyToTheJungler() {
        assertEquals(135, WOLVES.xp + 2 * SMALL_WOLF.xp);
        assertEquals(75, WOLVES.gold + 2 * SMALL_WOLF.gold);
        assertEquals(135, RAPTORS.xp + 4 * SMALL_RAPTOR.xp);
        assertEquals(85, RAPTORS.gold + 4 * SMALL_RAPTOR.gold);
        assertEquals(150, KRUGS.xp + SMALL_KRUG.xp);
        assertEquals(135, KRUGS.gold + SMALL_KRUG.gold);
        var opening = new MatchJungle.Loot[]{RED, BLUE, GROMP, WOLVES, SMALL_WOLF, SMALL_WOLF,
                RAPTORS, SMALL_RAPTOR, SMALL_RAPTOR, SMALL_RAPTOR, SMALL_RAPTOR, KRUGS, SMALL_KRUG};
        double lane = 0, jungle = 0;
        int gold = 0;
        for (var monster : opening) {
            assertTrue(monster.gold > 0 && monster.xp > 0);
            gold += monster.gold;
            lane += MatchJungle.monsterXp(monster.xp, 1, false);
            jungle += MatchJungle.monsterXp(monster.xp, 1, true);
        }
        assertEquals(590, gold);
        assertEquals(950, lane, 1e-6);
        assertEquals(1140, jungle, 1e-6);
    }

    @Test public void campLevelFreezesAtSpawnAndCrabsHaveNoLevelPenalty() {
        assertEquals(1, MatchJungle.campLevel(4.3, true));
        assertEquals(4, MatchJungle.campLevel(4.3, false));
        assertEquals(5, MatchJungle.campLevel(4.6, false));
        assertEquals(18, MatchJungle.campLevel(20, false));
        assertEquals(1, MatchJungle.campLevel(0, false));
        assertEquals(50, SCUTTLE.gold);
        assertEquals(165, MatchJungle.monsterXp(SCUTTLE.xp, 1, false), 0);
        assertEquals(165 * 1.12, MatchJungle.monsterXp(SCUTTLE.xp, 4, false), 1e-6);
        assertEquals(165 * 1.12 * 1.2, MatchJungle.monsterXp(SCUTTLE.xp, 4, true), 1e-6);
    }

    @Test public void heraldHasOneSpawnBeforeTheBaronWindow() {
        for (String kind : new String[]{"gromp", "wolves", "krugs", "blue", "red", "raptors"}) {
            int respawn = CampTiming.of(kind).respawn();
            assertTrue(respawn >= 110 && respawn <= 135);
        }
        assertEquals(840, CampTiming.of("herald").firstSpawn());
        assertEquals(0, CampTiming.of("herald").respawn());
        assertEquals("herald", CampTiming.pitKind(1199));
        assertEquals("baron", CampTiming.pitKind(1200));
        assertEquals(1200, CampTiming.of("baron").firstSpawn());
        assertEquals(360, CampTiming.of("baron").respawn());
    }

    @Test public void heraldSplitsOnlyWithinTwentyButDragonAlsoCountsRecentParticipants() {
        assertEquals(240, HERALD.xp);
        assertTrue(MatchJungle.epicContributor(true, 400, true, false, 300, null));
        assertFalse(MatchJungle.epicContributor(true, 401, true, true, 300, 290));
        assertFalse(MatchJungle.epicContributor(true, 0, false, false, 300, null));
        assertTrue(MatchJungle.epicContributor(false, 225, true, false, 300, null));
        assertFalse(MatchJungle.epicContributor(false, 226, true, false, 300, null));
        assertTrue(MatchJungle.epicContributor(false, 226, false, false, 300, 100));
        assertFalse(MatchJungle.epicContributor(false, 226, false, false, 300, 99));
        assertTrue(MatchJungle.epicContributor(false, 226, false, true, 300, null));
    }

    @Test public void epicCatchupIsCappedAndNeverPenalizesTheLeader() {
        assertEquals(3250, 5 * BARON.xp);
        assertEquals(25, BARON.gold);
        assertEquals(1, MatchJungle.catchup(12, 8), 0);
        assertEquals(1, MatchJungle.catchup(0, 8), 0);
        assertEquals(1.5, MatchJungle.catchup(4, 18), 0);
        double behind = MatchJungle.catchup(8, 10);
        assertEquals(1.2, behind, 1e-6);
        assertEquals(780, BARON.xp * behind, 1e-6);
        assertEquals(250 * behind, MatchJungle.dragonPool(6, 300, behind), 1e-6);
        assertEquals(350, MatchJungle.dragonPool(6, 1200, 1), 1e-6);
        assertEquals(490, MatchJungle.dragonPool(18, 3600, 1), 1e-6);
    }

    @Test public void onlyFirstFourDrakesAwardTheSoul() {
        assertEquals(1, MatchJungle.nextDrakes(0, 0));
        assertEquals(4, MatchJungle.nextDrakes(3, 3));
        assertEquals(3, MatchJungle.nextDrakes(3, 4));
        assertEquals(4, MatchJungle.nextDrakes(4, 3));
        assertEquals(2, MatchJungle.nextDrakes(1, 4));
    }
}
