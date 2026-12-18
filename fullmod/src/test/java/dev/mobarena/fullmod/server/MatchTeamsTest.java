package dev.mobarena.fullmod.server;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.Team;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.junit.Assert.*;

public final class MatchTeamsTest {
    @BeforeClass public static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test public void savedTeamsDoNotPreventNineBotsFromStartingAndReplayingOnTheSameMap() {
        var board = new Scoreboard();
        for (int side = 0; side < 2; side++) {
            var old = MatchTeams.create(board, 0, side);
            board.addPlayerToTeam("Offline" + side, old);
            for (String lane : MatchDraft.LANES)
                if (side != 0 || !lane.equals("jungle"))
                    board.addPlayerToTeam(MatchDraft.botName(0, side, lane), old);
            for (int round = 0; round < 2; round++) {
                var next = MatchTeams.create(board, 0, side);
                assertNotSame(old, next);
                for (String lane : MatchDraft.LANES) {
                    if (side == 1 && lane.equals("jungle")) continue;
                    var seat = new MatchDraft.Seat(0, side, lane);
                    MatchTeams.enrollBot(next, 0, seat, team -> false);
                    assertSame(next, board.getPlayersTeam(seat.name));
                }
                assertSame(old, board.getPlayersTeam("Offline" + side));
                if (side == 1) assertSame(old, board.getPlayersTeam("AI-1R-Lynx"));
                assertEquals(side == 0 ? 5 : 4, next.getPlayers().size());
                board.removePlayerTeam(next);
            }
        }
    }

    @Test public void recoveryAlsoWorksWhenTheInterruptedMatchUsedAFallbackTeam() {
        var board = new Scoreboard();
        var reserved = board.addPlayerTeam("mba_0_blue");
        var first = MatchTeams.create(board, 0, 0);
        var second = MatchTeams.create(board, 0, 0);
        var seat = new MatchDraft.Seat(0, 0, "top");
        assertEquals("AI-1B-Onyx", seat.name);
        board.addPlayerToTeam(seat.name, first);
        MatchTeams.enrollBot(second, 0, seat, t -> false);
        assertSame(second, board.getPlayersTeam(seat.name));
        assertSame(reserved, board.getPlayerTeam("mba_0_blue"));
    }

    @Test public void neverTakeANameFromAnActiveOrForeignTeam() {
        var board = new Scoreboard();
        var active = MatchTeams.create(board, 0, 0);
        var next = MatchTeams.create(board, 0, 0);
        var custom = board.addPlayerTeam("friends");
        var otherSlot = MatchTeams.create(board, 1, 0);
        var otherSide = MatchTeams.create(board, 0, 1);
        var seat = new MatchDraft.Seat(0, 0, "top");
        for (var owner : java.util.List.of(active, custom, otherSlot, otherSide)) {
            board.addPlayerToTeam(seat.name, owner);
            assertThrows(IllegalStateException.class,
                    () -> MatchTeams.enrollBot(next, 0, seat, team -> team == active));
            assertSame(owner, board.getPlayersTeam(seat.name));
        }
        active.setCollisionRule(Team.CollisionRule.ALWAYS);
        board.addPlayerToTeam(seat.name, active);
        assertThrows(IllegalStateException.class, () -> MatchTeams.enrollBot(next, 0, seat, team -> false));
        assertSame(active, board.getPlayersTeam(seat.name));
        assertTrue(next.getPlayers().isEmpty());
    }
}
