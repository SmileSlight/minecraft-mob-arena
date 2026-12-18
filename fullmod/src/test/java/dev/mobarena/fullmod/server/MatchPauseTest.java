package dev.mobarena.fullmod.server;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import static dev.mobarena.fullmod.server.MatchPauseVote.Result.*;
import static org.junit.Assert.*;

public class MatchPauseTest {
    private final UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID(), d = UUID.randomUUID();
    private final Set<UUID> online = Set.of(a, b, c);
    private final MatchPauseVote vote = new MatchPauseVote();
    private final MatchPauseClock clock = new MatchPauseClock();
    private final MatchVacancy vacancy = new MatchVacancy();
    private static final long GRACE = TimeUnit.SECONDS.toNanos(180);

    @Test public void passesPreciselyAtTwoThirdsRoundedUpForEveryRoomSize() {
        int[] required = {0, 1, 2, 2, 3, 4, 4, 5, 6, 6, 7};
        var voters = new HashSet<UUID>();
        assertEquals(REJECTED, vote.cast(a, true, voters));
        for (int count = 1; count <= 10; count++) {
            voters.add(new UUID(0, count));
            assertEquals(required[count], vote.view(a, count).get("needed").getAsInt());
            var it = voters.iterator();
            for (int yes = 1; yes < required[count]; yes++) {
                assertEquals(yes == 1 ? OPENED : RECORDED, vote.cast(it.next(), true, voters));
                assertTrue(vote.open());
            }
            assertEquals(PASSED, vote.cast(it.next(), true, voters));
            assertFalse(vote.open());
        }
    }

    @Test public void onlyOnlineHumansVoteOnceAndTheLastDecidingVoteMayStillPass() {
        assertEquals(REJECTED, vote.cast(d, true, online));
        assertEquals(REJECTED, vote.cast(a, false, online));
        assertEquals(OPENED, vote.cast(a, true, online));
        assertEquals(REJECTED, vote.cast(a, true, online));
        assertEquals(REJECTED, vote.cast(a, false, online));
        assertEquals(REJECTED, vote.cast(d, true, online));
        assertEquals(RECORDED, vote.cast(b, false, online));
        var view = vote.view(a, 3);
        assertEquals(3, view.get("voters").getAsInt());
        assertEquals(1, view.get("yes").getAsInt());
        assertEquals(1, view.get("no").getAsInt());
        assertEquals("yes", view.get("mine").getAsString());
        assertEquals("no", vote.view(b, 3).get("mine").getAsString());
        assertEquals("", vote.view(c, 3).get("mine").getAsString());
        assertEquals(PASSED, vote.cast(c, true, online));
        assertEquals(0, vote.view(a, 3).get("seconds").getAsInt());
    }

    @Test public void failsAsSoonAsRemainingVotesCannotReachThresholdAndClearsTheBallot() {
        var four = Set.of(a, b, c, d);
        assertEquals(OPENED, vote.cast(a, true, four));
        assertEquals(RECORDED, vote.cast(b, false, four));
        assertEquals(FAILED, vote.cast(c, false, four));
        assertFalse(vote.open());
        assertEquals(OPENED, vote.cast(b, true, four));
        assertEquals(0, vote.view(a, 4).get("no").getAsInt());
        assertEquals("", vote.view(a, 4).get("mine").getAsString());
    }

    @Test public void changingParticipantsCancelsInsteadOfPassingWithALowerThreshold() {
        var four = new HashSet<>(Set.of(a, b, c, d));
        assertEquals(OPENED, vote.cast(a, true, four));
        assertEquals(RECORDED, vote.cast(b, true, four));
        four.remove(d);
        assertEquals(ROSTER_CHANGED, vote.tick(four));
        assertFalse(vote.open());
        assertEquals(OPENED, vote.cast(b, true, online));
        assertEquals(ROSTER_CHANGED, vote.cast(d, true, Set.of(a, b, c, d)));
        assertEquals(OPENED, vote.cast(a, true, online));
        assertEquals(ROSTER_CHANGED, vote.tick(Set.of(a, b, d)));
        assertEquals(0, vote.view(a, 3).get("yes").getAsInt());
    }

    @Test public void resumeBallotExpiresAfterThirtySecondsEvenWhileMatchIsFrozen() {
        clock.setPaused(true, 500);
        assertEquals(OPENED, vote.cast(a, true, online));
        for (int i = 0; i < 30 * 20; i++) {
            assertEquals(30 - i / 20, vote.view(a, 3).get("seconds").getAsInt());
            assertEquals(i == 599 ? EXPIRED : RECORDED, vote.tick(online));
            assertEquals(500, clock.localTime(500 + 3L * i));
        }
        assertFalse(vote.open());
        assertEquals(OPENED, vote.cast(a, true, online));
        assertEquals(PASSED, vote.cast(c, true, online));
    }

    @Test public void pausesAccumulateOnceWithoutAffectingOtherRoomsOrOverflowingAnInt() {
        var other = new MatchPauseClock();
        long start = (long) Integer.MAX_VALUE + 42;
        clock.setPaused(true, start);
        clock.setPaused(true, start + 7);
        assertEquals(start, clock.localTime(start + 9));
        assertEquals(9, clock.offset(start + 9));
        clock.setPaused(false, start + 10);
        clock.setPaused(false, start + 12);
        clock.setPaused(true, start + 13);
        clock.setPaused(false, start + 50);
        assertEquals(47, clock.offset(start + 51));
        assertEquals(start + 4, clock.localTime(start + 51));
        assertEquals(start + 51, other.localTime(start + 51));
        assertFalse(clock.paused());
        clock.setPaused(true, start + 52);
        clock.setPaused(false, start + 51);
        assertEquals(47, clock.offset(start + 52));
    }

    @Test public void emptyPausedRoomExpiresAtThreeMinutesOfManagementTicks() {
        clock.setPaused(true, 1);
        for (int i = 1; i < 180 * 20; i++) assertFalse(vacancy.tick(false, i));
        assertTrue(vacancy.tick(false, 180 * 20));
        assertEquals(1, clock.localTime(1 + 180 * 60));
    }

    @Test public void sleepingServerUsesMonotonicElapsedTimeEvenAcrossNanoTimeWraparound() {
        long start = Long.MAX_VALUE - GRACE / 2;
        assertFalse(vacancy.expired(start));
        assertFalse(vacancy.tick(false, start));
        assertFalse(vacancy.expired(start + GRACE - 1));
        assertTrue(vacancy.expired(start + GRACE));
    }

    @Test public void returningPlayerResetsBothDeadlinesAndAnIdleHumanKeepsTheRoom() {
        for (int i = 0; i < 3599; i++) assertFalse(vacancy.tick(false, i));
        vacancy.occupied();
        assertFalse(vacancy.expired(2 * GRACE));
        assertFalse(vacancy.tick(false, 2 * GRACE));
        assertFalse(vacancy.tick(true, 3 * GRACE - 1));
        for (int i = 0; i < 4000; i++) assertFalse(vacancy.tick(true, 4 * GRACE + i));
        assertFalse(vacancy.tick(false, 5 * GRACE));
        assertFalse(vacancy.expired(6 * GRACE - 1));
        assertTrue(vacancy.expired(6 * GRACE));
    }
}
