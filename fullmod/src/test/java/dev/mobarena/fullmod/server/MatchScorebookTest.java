package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.Test;

import static org.junit.Assert.*;

public class MatchScorebookTest {
    private static JsonObject loadout(int level, String item) {
        var data = new JsonObject();
        data.addProperty("level", level);
        var equipment = new JsonArray();
        equipment.add(item);
        data.add("equipment", equipment);
        data.add("effects", new JsonArray());
        return data;
    }

    @Test public void concealedUpgradesAreNotRevealedUntilSeenAgain() {
        var player = new MatchScorebook.History();
        var initial = loadout(1, "shard");
        player.update(2, false, initial);
        assertNull(player.read(false));
        assertSame(initial, player.read(true));
        initial.addProperty("boots", "swift");
        initial.addProperty("bootSlot", true);
        initial.addProperty("gearInfo", "private");
        initial.addProperty("laneTask", 31);
        player.update(8, true, initial);
        assertSame(initial, player.read(false));

        var upgraded = loadout(3, "bastion");
        player.update(19, false, upgraded);
        var last = player.read(false);
        assertEquals(8, last.get("seen").getAsInt());
        assertEquals(1, last.get("level").getAsInt());
        assertEquals("shard", last.getAsJsonArray("equipment").get(0).getAsString());
        assertFalse(last.has("effects"));
        assertEquals("swift", last.get("boots").getAsString());
        assertTrue(last.get("bootSlot").getAsBoolean());
        assertFalse(last.has("laneTask"));
        assertFalse(last.has("gearInfo"));
        assertSame(upgraded, player.read(true));

        player.update(22, true, upgraded);
        assertSame(upgraded, player.read(false));
    }

    @Test public void disconnectedSeatsKeepOnlyTheirTeamsPreviousKnowledge() {
        var player = new MatchScorebook.History();
        player.update(4, true, loadout(2, "shard"));
        player.update(9, false, loadout(4, "bastion"));
        player.update(10, false, null);
        assertEquals(2, player.read(false).get("level").getAsInt());
        assertEquals(4, player.read(true).get("level").getAsInt());
        assertFalse(player.read(true).has("effects"));
        var neverSeen = new MatchScorebook.History();
        neverSeen.update(10, false, null);
        assertNull(neverSeen.read(false));
        assertNull(neverSeen.read(true));
    }
}
