package dev.mobarena.fullmod.server;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.server.ArenaStatuses.SourceStacks;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public class OwnedStatusTest {
    private static void collect(JsonElement node, Set<String> keys) {
        if (node.isJsonArray()) node.getAsJsonArray().forEach(child -> collect(child, keys));
        if (!node.isJsonObject()) return;
        var row = node.getAsJsonObject();
        if ("owned_buff".equals(str(row, "type", ""))) keys.add(str(row, "key", ""));
        row.entrySet().forEach(e -> collect(e.getValue(), keys));
    }

    @Test public void strongerAlliedDebuffsNeverDiscardAnotherCastersFollowup() throws IOException {
        try (var stream = getClass().getResourceAsStream("/data/mobarena/mobarena/catalog/default.json")) {
            assertNotNull(stream);
            var catalog = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            var keys = new HashSet<String>();
            collect(obj(catalog, "professions"), keys);
            assertTrue(keys.containsAll(Set.of("armor_break", "airborne", "mr_break", "weaken", "slow")));
            for (var key : keys) {
                var status = obj(obj(catalog, "buffs"), key);
                if (key.equals("poison") || bool(status, "independentStacks", false)) continue;
                assertEquals(key, 1, integer(status, "maxStacks", 1));
                var layers = new ArrayList<SourceStacks<Object>>();
                Object a = new Object(), b = new Object();
                var first = new SourceStacks<>(a, .2, 1, "", 80);
                layers.add(first);
                assertTrue(key, ArenaStatuses.reserveSingle(layers, key, b, .4, 100));
                assertTrue(key, layers.contains(first));
                layers.add(new SourceStacks<>(b, .4, 1, "", 100));
                assertTrue(key, ArenaStatuses.reserveSingle(layers, key, a, .3, 90));
                assertFalse(key, layers.contains(first));
                assertFalse(key, ArenaStatuses.reserveSingle(layers, key, b, .2, 50));
            }
        }
    }
}
