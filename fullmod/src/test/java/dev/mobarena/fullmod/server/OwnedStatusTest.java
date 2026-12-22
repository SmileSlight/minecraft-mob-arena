package dev.mobarena.fullmod.server;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.server.ArenaStatuses.SourceStacks;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public class OwnedStatusTest {
    private static JsonObject resource(String path) throws IOException {
        try (var stream = OwnedStatusTest.class.getResourceAsStream("/data/mobarena/mobarena/" + path + ".json")) {
            assertNotNull(path, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test public void salvoPreservesTheLatestOmenExpiryForEachShooter() throws IOException {
        String key = "pillager_omen";
        var status = resource("statuses/" + key);
        assertTrue(bool(status, "privateMark", false));
        assertEquals(1, integer(status, "maxStacks", 0));
        assertFalse(bool(status, "independentStacks", false));
        var skills = obj(resource("professions/pillager"), "skills");
        var salvo = obj(obj(skills, "curtain_salvo"), "salvo");
        var shot = arr(salvo, "onShot").asList().stream()
                .map(JsonElement::getAsJsonObject).filter(e -> key.equals(str(e, "key", ""))).findFirst().orElseThrow();
        // Seed a longer existing lease; the redesigned smoke itself no longer applies omen.
        int priorTicks = 60, shotTicks = integer(shot, "duration", 0);
        int interval = integer(salvo, "shotPeriodTicks", 0);
        assertEquals(23, shotTicks);
        Object a = new Object(), b = new Object();
        var layers = new ArrayList<SourceStacks<Object>>();
        var longMark = new SourceStacks<>(a, 0, 1, "", priorTicks);
        layers.add(longMark);
        // The second shooter fires on the same tick. Neither shot may replace A's longer mark.
        assertTrue(ArenaStatuses.reserveSingle(layers, key, b, 0, shotTicks));
        layers.add(new SourceStacks<>(b, 0, 1, "", shotTicks));
        assertFalse(ArenaStatuses.reserveSingle(layers, key, a, 0, shotTicks));
        assertFalse(ArenaStatuses.reserveSingle(layers, key, a, 0, interval + shotTicks));
        assertEquals(2, layers.size());
        var views = new HashMap<Object, JsonObject>();
        for (var layer : layers) ArenaStatuses.projectPrivateLayer(views, key, 1, layer);
        assertEquals(2, views.size());
        for (var view : views.values()) {
            assertEquals(1, integer(obj(view, "counts"), key, 0));
            assertEquals(1, integer(obj(view, "maximum"), key, 0));
        }
        assertEquals(priorTicks, integer(obj(views.get(a), "until"), key, 0));
        assertEquals(shotTicks, integer(obj(views.get(b), "until"), key, 0));
        // With one intervening miss, the last shot alone would have expired by round four.
        assertTrue(interval + shotTicks < 3 * interval && 3 * interval < longMark.until);
        layers.removeIf(layer -> layer.until <= 3 * interval);
        assertEquals(List.of(longMark), layers);
        assertTrue(ArenaStatuses.reserveSingle(layers, key, a, 0, 3 * interval + shotTicks));
        assertTrue(layers.isEmpty());
    }

    @Test public void privateCountsRespectEachStatusCapAndKeepTheLatestExpiry() {
        var views = new HashMap<Object, JsonObject>();
        var owner = new Object();
        for (long end : List.of(90L, 60L)) {
            var layer = new SourceStacks<>(owner, 0, 1, "", end);
            ArenaStatuses.projectPrivateLayer(views, "pillager_omen", 1, layer);
            ArenaStatuses.projectPrivateLayer(views, "poison", 4, layer);
        }
        var view = views.get(owner);
        assertEquals(1, integer(obj(view, "counts"), "pillager_omen", 0));
        assertEquals(2, integer(obj(view, "counts"), "poison", 0));
        assertEquals(90, integer(obj(view, "until"), "pillager_omen", 0));
        assertEquals(90, integer(obj(view, "until"), "poison", 0));
    }

    @Test public void iceVenomAndPrismCountsStayWithTheirCasterAtEachAuthoredCap() throws IOException {
        var limits = java.util.Map.of("stray_blight_v20", 3, "bogged_venom_v20", 5, "illusion_spear_v20", 20);
        for (var entry : limits.entrySet()) {
            String key = entry.getKey();
            int maximum = entry.getValue();
            assertEquals(key, maximum, integer(resource("statuses/" + key), "maxStacks", 1));
            var views = new HashMap<Object, JsonObject>();
            var first = new Object();
            var second = new Object();
            ArenaStatuses.projectPrivateLayer(views, key, maximum, new SourceStacks<>(first, 0, maximum, "", 90));
            ArenaStatuses.projectPrivateLayer(views, key, maximum, new SourceStacks<>(second, 0, 1, "", 108));
            ArenaStatuses.projectPrivateLayer(views, key, maximum, new SourceStacks<>(first, 0, 1, "", 75));
            assertEquals(key, maximum, integer(obj(views.get(first), "counts"), key, 0));
            assertEquals(key, 1, integer(obj(views.get(second), "counts"), key, 0));
            assertEquals(key, 90, integer(obj(views.get(first), "until"), key, 0));
            assertEquals(key, 108, integer(obj(views.get(second), "until"), key, 0));
        }
    }

    @Test public void overlappingCloudsAndRiftMarksKeepEveryCaster() throws IOException {
        for (String key : List.of("pillager_smoke_blind", "enderman_offended_060")) {
            var status = resource("statuses/" + key);
            assertEquals(1, integer(status, "maxStacks", 1));
            assertFalse(bool(status, "independentStacks", false));
            var layers = new ArrayList<SourceStacks<Object>>();
            Object a = new Object(), b = new Object();
            layers.add(new SourceStacks<>(a, 0, 1, "", 80));
            assertTrue(key, ArenaStatuses.reserveSingle(layers, key, b, 0, 80));
            layers.add(new SourceStacks<>(b, 0, 1, "", 80));
            assertTrue(key, ArenaStatuses.reserveSingle(layers, key, a, 0, 90));
            assertEquals(1, layers.size());
            assertSame(b, layers.getFirst().source);
        }
    }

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
            var signatures = java.util.Map.of(
                    "enderman", "enderman_offended_060",
                    "killer_rabbit", "killer_rabbit_laceration_v6", "spider", "mark",
                    "wither", "wither", "wither_skeleton", "wither", "zombified_piglin", "zombified_piglin_grudge",
                    "witch", "poison");
            var heroes = obj(catalog, "professions");
            assertTrue(heroes.keySet().containsAll(signatures.keySet()));
            for (var hero : heroes.entrySet()) {
                var owned = new HashSet<String>();
                collect(hero.getValue(), owned);
                String signature = signatures.get(hero.getKey());
                assertEquals(hero.getKey(), signature == null ? Set.of() : Set.of(signature), owned);
                keys.addAll(owned);
            }
            // Legacy sources can still supply ordinary debuffs without replacing
            // another caster's layer. These no longer gate the new hero combos.
            keys.addAll(Set.of("armor_break", "airborne", "mr_break", "weaken", "slow"));
            for (var key : keys) {
                var status = obj(obj(catalog, "buffs"), key);
                if (key.equals("poison")) {
                    // Multi-stack ownership is exercised by PoisonAttributionTest.
                    assertEquals(4, integer(status, "maxStacks", 1));
                    continue;
                }
                assertFalse(key, ArenaStatuses.independentPool(status));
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
