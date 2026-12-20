package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.Test;

import static org.junit.Assert.*;

public final class MatchAnnouncementsTest {
    private final MatchAnnouncements feed = new MatchAnnouncements();
    private final SeasonRewards season = new SeasonRewards();

    private final MatchDraft.Seat blue = seat(0, "mid", "phantom");
    private final MatchDraft.Seat red = seat(1, "mid", "enderman");
    private final MatchDraft.Seat support = seat(0, "support", "bee");

    private MatchAnnouncements.Kill down(MatchDraft.Seat killer, MatchDraft.Seat victim, int tick) {
        return feed.down(killer, victim, tick, season.price(victim.id, 1, tick, 0));
    }

    private static MatchDraft.Seat seat(int side, String lane, String hero) {
        var seat = new MatchDraft.Seat(0, side, lane);
        seat.hero = hero;
        return seat;
    }

    private JsonObject snapshot(MatchDraft.Seat viewer, int now) {
        var state = new JsonObject();
        feed.write(state, viewer.id, now);
        return state;
    }

    private JsonObject event(MatchDraft.Seat viewer, int now, int index) {
        return snapshot(viewer, now).getAsJsonArray("announcements").get(index).getAsJsonObject();
    }

    @Test public void onlyAnEnemyKillClaimsFirstBloodOncePerMatch() {
        red.streak = red.combo = 3;
        assertNull(down(null, red, 10));
        assertEquals(0, red.streak);
        assertEquals(0, red.combo);
        feed.hero(10, null, red, null, Map.of());
        var death = event(red, 10, 0);
        assertEquals("death", death.get("kind").getAsString());
        assertEquals("", death.get("actor").getAsString());
        assertTrue(death.get("victim").getAsBoolean());
        assertFalse(death.get("first").getAsBoolean());
        assertEquals(0, death.get("bonus").getAsInt());
        assertNull(down(blue, support, 11));
        var first = down(blue, red, 20);
        assertTrue(first.first());
        assertEquals(400, first.gold());
        var reply = down(red, blue, 40);
        assertFalse(reply.first());
        assertEquals(300, reply.gold());
        assertTrue(new MatchAnnouncements().down(red, blue, 40, season.price(blue.id, 1, 40, 0)).first());
    }

    @Test public void shutdownPaysTheDisplayedBountyAndRestartsBothCounters() {
        for (int i = 0; i < 8; i++) {
            var kill = down(blue, red, i * 20);
            season.takedown(blue.id, kill.gold());
            assertEquals(i + 1, kill.streak());
            // First blood is income too. The first 100 points stay hidden.
            assertEquals(Math.min(700, 33 + i * 100), season.bonus(blue.id, i * 20, 0));
            assertFalse(blue.json(false).has("bounty"));
        }
        var shutdown = down(red, blue, 160);
        assertEquals(700, shutdown.bonus());
        assertEquals(1000, shutdown.gold());
        season.death(blue.id, 1, shutdown.gold());
        assertEquals(33, season.bonus(blue.id, 161, 0));
        assertEquals(0, blue.streak);
        assertEquals(0, blue.combo);
        var restart = down(blue, red, 180);
        assertEquals(1, restart.streak());
        assertEquals(1, restart.combo());
        assertEquals(300, restart.gold());
    }

    @Test public void lateFirstBloodAppliesToTheVictimLevelAndUsesTheSuppressedTabValue() {
        season.takedown(red.id, 900);
        int tick = 360 * 20;
        int displayed = season.bonus(red.id, tick, 1500);
        var price = season.price(red.id, 18, tick, 1500);
        var payout = feed.down(blue, red, tick, price);
        assertEquals(100, displayed);
        assertEquals(displayed, payout.bonus());
        assertEquals(420 + 100 + displayed, payout.gold());
        assertEquals(210, price.assistPool(tick));
        feed.hero(tick, blue, red, payout, Map.of(blue.id, payout.gold(), support.id, price.assistPool(tick)));
        assertEquals(displayed, event(support, tick, 0).get("bonus").getAsInt());
        assertEquals(210, event(support, tick, 0).get("paid").getAsInt());
        assertEquals(620, event(blue, tick, 0).get("paid").getAsInt());
        assertEquals(0, event(red, tick, 0).get("paid").getAsInt());
    }

    @Test public void comboUsesARollingTenSecondRoomClockAndCapsAtFive() {
        // Room ticks stay at 20 Hz even when the combat engine runs at 60 or 120 Hz.
        for (int i = 1; i <= 6; i++) {
            var kill = down(blue, red, i * 200);
            assertEquals(Math.min(i, 5), kill.combo());
        }
        var later = down(blue, red, 6 * 200 + 201);
        assertEquals(1, later.combo());
        assertEquals(7, later.streak());
    }

    @Test public void delayedKillWhileDeadStillPaysWithoutStartingAnotherStreak() {
        down(blue, red, 10);
        blue.reviveAt = 500;
        down(red, blue, 20);
        var delayed = down(blue, red, 21);
        assertEquals(300, delayed.gold());
        assertEquals(0, delayed.streak());
        assertEquals(0, delayed.combo());
        blue.reviveAt = 0;
        var next = down(blue, red, 501);
        assertEquals(1, next.streak());
        assertEquals(1, next.combo());
    }

    @Test public void eachViewerSeesOnlyTheirActualReceiptEvenAfterTheMapIsReused() {
        var payouts = new HashMap<UUID, Integer>();
        payouts.put(blue.id, 415);
        payouts.put(support.id, season.price(red.id, 1, 100, 0).assistPool(100));
        feed.hero(100, blue, red, down(blue, red, 100), payouts);
        payouts.clear();
        payouts.put(blue.id, 180);
        payouts.put(support.id, 60);
        feed.structure(104, 0, true, 2, 1, blue, payouts);
        payouts.clear();
        var kill = event(blue, 104, 0);
        assertEquals("kill", kill.get("kind").getAsString());
        assertEquals(0, kill.get("side").getAsInt());
        assertEquals("phantom", kill.get("actor").getAsString());
        assertEquals("enderman", kill.get("target").getAsString());
        assertTrue(kill.get("first").getAsBoolean());
        assertEquals(1, kill.get("combo").getAsInt());
        assertEquals(1, kill.get("streak").getAsInt());
        assertReceipt(kill, true, false, 415);
        assertReceipt(event(support, 104, 0), false, false, 75);
        assertReceipt(event(red, 104, 0), false, true, 0);
        var tower = event(blue, 104, 1);
        assertEquals("tower", tower.get("kind").getAsString());
        assertEquals(2, tower.get("lane").getAsInt());
        assertEquals(1, tower.get("tier").getAsInt());
        assertReceipt(tower, true, false, 180);
        assertReceipt(event(support, 104, 1), false, false, 60);
        assertReceipt(event(red, 104, 1), false, false, 0);
    }

    private static void assertReceipt(JsonObject row, boolean mine, boolean victim, int paid) {
        assertEquals(mine, row.get("mine").getAsBoolean());
        assertEquals(victim, row.get("victim").getAsBoolean());
        assertEquals(paid, row.get("paid").getAsInt());
        assertFalse(row.has("receipts"));
    }

    @Test public void replayWindowKeepsTwelveEventsForLessThanTwentyFourTicks() {
        for (int i = 1; i <= 13; i++) feed.structure(i, 1, false, 1, -1, null, Map.of());
        var events = snapshot(blue, 13).getAsJsonArray("announcements");
        assertEquals(12, events.size());
        for (int i = 0; i < events.size(); i++)
            assertEquals(i + 2, events.get(i).getAsJsonObject().get("seq").getAsInt());
        assertEquals(2, event(red, 25, 0).get("seq").getAsInt());
        var next = event(red, 26, 0);
        assertEquals(3, next.get("seq").getAsInt());
        assertEquals("inhibitor", next.get("kind").getAsString());
        assertEquals(1, next.get("side").getAsInt());
        assertEquals("", next.get("actor").getAsString());
        assertFalse(snapshot(blue, 37).has("announcements"));
        feed.hero(38, null, red, null, Map.of());
        assertEquals(14, event(blue, 38, 0).get("seq").getAsInt());
    }
}
