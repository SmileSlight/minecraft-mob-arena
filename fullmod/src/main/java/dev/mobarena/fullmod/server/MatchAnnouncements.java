package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.UUID;

/** Match-local kill credit and a short replay window for the four-tick room snapshots. */
final class MatchAnnouncements {
    static final int BASE = 300, FIRST = 100, ASSIST = 75;
    private static final int MAX_EVENTS = 12, REPLAY_TICKS = 24;
    private final ArrayDeque<Event> recent = new ArrayDeque<>();
    private int sequence;
    private boolean firstClaimed;

    static int bounty(int streak) {
        if (streak < 2) return 0;
        return streak == 2 ? 150 : Math.min(7, streak) * 100;
    }

    record Kill(boolean first, int bonus, int streak, int combo) {
        int gold() { return BASE + (first ? FIRST : 0) + bonus; }
    }

    Kill down(MatchDraft.Seat killer, MatchDraft.Seat victim, int tick) {
        int bonus = bounty(victim.streak);
        victim.streak = victim.combo = 0;
        if (killer == null || killer.side == victim.side) return null;
        boolean first = !firstClaimed;
        firstClaimed = true;
        // Delayed damage still earns the kill, but cannot build a bounty while dead.
        if (killer.reviveAt == 0) {
            killer.streak++;
            killer.combo = killer.combo > 0 && tick - killer.lastKillTick <= 10 * MatchPhaseClock.SECOND
                    ? Math.min(5, killer.combo + 1) : 1;
            killer.lastKillTick = tick;
        }
        return new Kill(first, bonus, killer.streak, killer.combo);
    }

    void hero(int now, MatchDraft.Seat source, MatchDraft.Seat victim, Kill kill, Map<UUID, Integer> receipts) {
        add(new Event(++sequence, now, kill == null ? "death" : "kill", 1 - victim.side,
                source == null ? "" : source.hero, victim.hero,
                source == null ? null : source.id, victim.id, kill, -1, -1, Map.copyOf(receipts)));
    }

    void structure(int now, int side, boolean tower, int lane, int tier, MatchDraft.Seat source, Map<UUID, Integer> receipts) {
        add(new Event(++sequence, now, tower ? "tower" : "inhibitor", side,
                source == null ? "" : source.hero, "", source == null ? null : source.id,
                null, null, lane, tier, Map.copyOf(receipts)));
    }

    private void add(Event event) {
        if (recent.size() >= MAX_EVENTS) recent.removeFirst();
        recent.add(event);
    }

    void write(JsonObject state, UUID viewer, int now) {
        while (!recent.isEmpty() && now - recent.getFirst().time() >= REPLAY_TICKS) recent.removeFirst();
        if (recent.isEmpty()) return;
        var events = new JsonArray();
        for (Event e : recent) events.add(e.view(viewer));
        state.add("announcements", events);
    }

    // No positions, equipment or another player's balance in public announcements.
    private record Event(int seq, int time, String kind, int side, String actor, String target, UUID killer,
                         UUID dead, Kill reward, int lane, int tier, Map<UUID, Integer> receipts) {
        JsonObject view(UUID viewer) {
            var out = new JsonObject();
            out.addProperty("seq", seq);
            out.addProperty("kind", kind);
            out.addProperty("side", side);
            out.addProperty("actor", actor);
            out.addProperty("target", target);
            out.addProperty("mine", viewer.equals(killer));
            out.addProperty("victim", viewer.equals(dead));
            out.addProperty("paid", receipts.getOrDefault(viewer, 0));
            out.addProperty("lane", lane);
            out.addProperty("tier", tier);
            out.addProperty("first", reward != null && reward.first);
            out.addProperty("bonus", reward == null ? 0 : reward.bonus);
            out.addProperty("streak", reward == null ? 0 : reward.streak);
            out.addProperty("combo", reward == null ? 0 : reward.combo);
            return out;
        }
    }
}
