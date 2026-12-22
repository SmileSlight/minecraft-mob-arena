package dev.mobarena.fullmod.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class HeroRevivalTest {
    private static final UUID PLAYER = new UUID(1, 2);
    private static final UUID BOT = new UUID(3, 4);
    private final HeroRevival revival = new HeroRevival();
    private final List<UUID> played = new ArrayList<>();

    private JsonObject view(int room, int round, int respawn) {
        var state = new JsonObject();
        state.addProperty("phase", "playing");
        state.addProperty("room", room);
        state.addProperty("round", round);
        var players = new JsonArray();
        for (UUID id : List.of(PLAYER, BOT)) {
            var row = new JsonObject();
            row.addProperty("id", id.toString());
            if (respawn > 0) row.addProperty("respawn", respawn);
            if (id.equals(BOT)) row.addProperty("bot", true);
            players.add(row);
        }
        state.add("players", players);
        return state;
    }

    @Test public void playsOncePerCountdownIncludingBotsWithLateCostume() {
        revival.update(view(1, 1, 0), 0, played::add);
        revival.update(view(1, 1, 2), 1, played::add);
        revival.update(view(1, 1, 1), 2, played::add);
        assertTrue(played.isEmpty());
        var alive = view(1, 1, 0);
        revival.update(alive, 3, id -> id.equals(PLAYER) && played.add(id));
        assertEquals(List.of(PLAYER), played);
        revival.update(alive, 100_000_000, played::add);
        revival.update(view(1, 1, 0), 200_000_000, played::add);
        assertEquals(List.of(PLAYER, BOT), played);
    }

    @Test public void doesNotReplayAfterReturningToVisionOrDeath() {
        revival.update(view(1, 1, 1), 0, played::add);
        var alive = view(1, 1, 0);
        revival.update(alive, 1, id -> false);
        revival.update(alive, 600_000_000, played::add);
        revival.update(view(1, 1, 1), 610_000_000, played::add);
        revival.update(view(1, 1, 0), 620_000_000, id -> false);
        revival.update(view(1, 1, 1), 630_000_000, played::add);
        assertTrue(played.isEmpty());
    }

    @Test public void roundRoomOfflineAndRosterChangesCannotCauseRevival() {
        revival.update(view(1, 1, 1), 0, played::add);
        revival.update(view(2, 1, 0), 1, played::add);
        revival.update(view(2, 1, 1), 2, played::add);
        revival.update(view(2, 2, 0), 3, played::add);
        revival.update(view(2, 2, 1), 4, played::add);
        var changed = view(2, 2, 0);
        var rows = changed.getAsJsonArray("players");
        rows.get(0).getAsJsonObject().addProperty("offline", true);
        rows.remove(1);
        revival.update(changed, 5, played::add);
        revival.update(view(2, 2, 0), 6, played::add);
        revival.update(view(2, 2, 1), 7, played::add);
        revival.clear();
        revival.update(view(2, 2, 0), 8, played::add);
        assertTrue(played.isEmpty());
    }
}
