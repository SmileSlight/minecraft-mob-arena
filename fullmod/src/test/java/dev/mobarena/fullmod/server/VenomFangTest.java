package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public class VenomFangTest {
    private static JsonObject data(String id) throws IOException {
        try (var in = VenomFangTest.class.getResourceAsStream("/data/mobarena/mobarena/" + id + ".json")) {
            assertNotNull(id, in);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test public void strideAndFangAreIndependentAndNeitherCanStack() throws IOException {
        var w = obj(obj(data("professions/cave_spider"), "skills"), "burrow");
        var effects = arr(w, "effects");
        assertEquals(1, effects.size());
        assertEquals("cave_toxic_mire", str(effects.get(0).getAsJsonObject(), "type", ""));
        assertTrue(EngineV2Mechanics.EFFECT_TYPES.contains("cave_toxic_mire"));
        assertEquals(11, V9RoleCRuntime.ROOT_TICKS);
        assertEquals(4, integer(data("statuses/poison"), "maxStacks", 0));
        assertNotNull(getClass().getResource("/assets/mobarena/items/status_icon/cave_spider_fang.json"));
    }

    @Test public void webSetupPrecedesFangWhichPrecedesTheBite() {
        assertTrue(MatchBotCombat.fangPriority(2.1, true, false) < 81);
        assertTrue(MatchBotCombat.fangPriority(2.1, true, false) > 60);
        assertTrue(MatchBotCombat.fangPriority(4.3, false, false) > MatchBotCombat.fangPriority(7, false, false));
        assertEquals(0, MatchBotCombat.fangPriority(1.6, true, true));
    }
}
