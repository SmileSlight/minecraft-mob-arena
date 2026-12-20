package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.match.MatchMap;
import dev.mobarena.fullmod.server.MatchRooms.MapChoice;
import java.util.HashSet;
import org.junit.Test;

import static org.junit.Assert.*;

public final class MatchRoomMapTest {
    @Test public void blankRequestsKeepTheCanyonAndUnknownMapsDoNotAllocateASlot() {
        assertSame(MapChoice.RIFT, MapChoice.resolve(""));
        assertSame(MapChoice.RIFT, MapChoice.resolve("rift"));
        assertSame(MapChoice.ABYSS, MapChoice.resolve("abyss"));
        assertNull(MapChoice.resolve("unknown"));
        assertNull(MapChoice.resolve("../rift"));
    }

    @Test public void aSlotReusedForTheOtherMapHasNoOverlappingColumns() {
        var rift = MapChoice.RIFT.layout(3);
        var bridge = MapChoice.ABYSS.layout(3);
        assertEquals("rift", rift.key());
        assertFalse(rift.singleLane());
        assertEquals(8192 + 3 * 512, rift.centerX());
        assertEquals(8192, rift.centerZ());
        assertEquals("abyss", bridge.key());
        assertTrue(bridge.singleLane());
        assertEquals(8704, bridge.centerZ());
        assertTrue(bridge.centerZ() - rift.centerZ() > 2 * MatchMap.HALF);
        assertTrue(MapChoice.ABYSS.layout(4).centerX() - bridge.centerX() > 2 * MatchMap.HALF);
    }

    @Test public void bridgeUsesOneCombatLaneButRetainsTenDistinctSeatsForTheScoreboard() {
        var draft = new MatchDraft(3, true);
        var seat = new MatchDraft.Seat(3, 0, "jungle");
        draft.seats.put(seat.id, seat);
        assertEquals("", draft.configure("bots", "on"));
        assertFalse(draft.lane(seat, "top").isEmpty());
        assertEquals("jungle", seat.lane);
        assertEquals("mid", draft.combatLane(seat));
        seat.hero = "illusioner";
        assertEquals("mid", draft.recommendedLane(seat));
        seat.hero = "zombie_horse";
        assertEquals("support", draft.recommendedLane(seat));
        seat.hero = "bee";
        assertEquals("support", draft.recommendedLane(seat));
        seat.hero = "iron_golem";
        assertEquals("support", draft.recommendedLane(seat));
        var view = new JsonObject();
        draft.write(view, seat, "lobby");
        var rows = view.getAsJsonArray("players");
        assertEquals(10, rows.size());
        var slots = new HashSet<String>();
        var ids = new HashSet<String>();
        for (var row : rows) {
            var player = row.getAsJsonObject();
            assertTrue(slots.add(player.get("side").getAsInt() + "/" + player.get("lane").getAsString()));
            assertTrue(ids.add(player.get("id").getAsString()));
        }
    }

    @Test public void riftKeepsManualLaneChoicesForCombatAndRecommendations() {
        var draft = new MatchDraft(0, false);
        var seat = new MatchDraft.Seat(0, 1, "top");
        seat.ready = false;
        assertEquals("", draft.lane(seat, "jungle"));
        assertEquals("jungle", draft.combatLane(seat));
        assertEquals("jungle", draft.recommendedLane(seat));
    }
}
