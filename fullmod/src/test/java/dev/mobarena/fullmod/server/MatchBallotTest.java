package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import java.util.Set;
import java.util.UUID;
import org.junit.Test;
import static dev.mobarena.fullmod.server.MatchBallot.Result.*;
import static org.junit.Assert.*;

public class MatchBallotTest {
    private final UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID(),
            d = UUID.randomUUID(), e = UUID.randomUUID(), outsider = UUID.randomUUID();
    private final MatchBallot team = new MatchBallot(Set.of(a, b, c, d, e));

    @Test public void rejectsUnknownAndDuplicateVotesAndRequiresFourOfFive() {
        assertEquals(REJECTED, team.cast(outsider, true, 2));
        assertEquals(REJECTED, team.cast(a, false, 3));
        assertEquals(OPENED, team.cast(a, true, 4));
        assertEquals(REJECTED, team.cast(a, false, 5));
        assertEquals(RECORDED, team.cast(b, true, 6));
        assertEquals(RECORDED, team.cast(c, true, 7));
        assertEquals(RECORDED, team.cast(d, false, 8));
        assertEquals(PASSED, team.cast(e, true, 9));
        assertEquals(REJECTED, team.cast(e, true, 10));
    }

    @Test public void expiresOnBoundaryAndBlocksImmediateRetry() {
        assertEquals(OPENED, team.cast(a, true, 50));
        assertNull(team.tick(649));
        assertEquals(EXPIRED, team.cast(b, true, 650));
        assertEquals(REJECTED, team.cast(a, true, 1849));
        assertEquals(OPENED, team.cast(a, true, 1850));
        assertEquals(RECORDED, team.cast(b, false, 1851));
        assertEquals(FAILED, team.cast(c, false, 1852));
        assertEquals(REJECTED, team.cast(a, true, 1853));
    }

    @Test public void fourthDistinctDisconnectDrawsAndRejoiningRestoresSeat() {
        assertFalse(team.disconnect(a));
        assertFalse(team.disconnect(a));
        assertFalse(team.disconnect(outsider));
        assertFalse(team.disconnect(b));
        assertFalse(team.disconnect(c));
        team.reconnect(a);
        assertFalse(team.disconnect(d));
        assertTrue(team.disconnect(e));
    }

    @Test public void snapshotExcludesPreviouslyOfflinePeopleButKeepsTheThreshold() {
        team.disconnect(e);
        assertEquals(OPENED, team.cast(a, true, 40));
        team.disconnect(b);
        team.reconnect(e);
        assertEquals(REJECTED, team.cast(e, true, 41));
        assertEquals(REJECTED, team.cast(b, true, 42));
        var view = new JsonObject();
        team.write(view, c, 60);
        var vote = view.getAsJsonObject("vote");
        assertEquals(4, vote.get("needed").getAsInt());
        assertEquals(4, vote.get("voters").getAsInt());
        assertEquals(29, vote.get("seconds").getAsInt());
        assertEquals("", vote.get("mine").getAsString());
        team.reconnect(b);
        assertEquals(RECORDED, team.cast(b, true, 61));
        assertEquals(RECORDED, team.cast(c, true, 62));
        assertEquals(PASSED, team.cast(d, true, 63));
    }

    @Test public void independentTeamsDoNotShareBallotsOrCooldowns() {
        var enemy = new MatchBallot(Set.of(outsider));
        assertEquals(OPENED, team.cast(a, true, 10));
        assertEquals(REJECTED, enemy.cast(a, true, 11));
        assertEquals(PASSED, enemy.cast(outsider, true, 12));
        var view = new JsonObject();
        team.write(view, outsider, 13);
        assertFalse(view.has("vote"));
        assertEquals(RECORDED, team.cast(b, true, 14));
    }
}
