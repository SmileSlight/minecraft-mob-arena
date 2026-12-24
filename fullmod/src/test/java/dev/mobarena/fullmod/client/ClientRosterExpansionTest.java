package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.match.HeroRoles;
import dev.mobarena.fullmod.match.HubCatalog;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.Test;

import static org.junit.Assert.*;

public final class ClientRosterExpansionTest {
    private static Map<String, JsonObject> catalog() throws IOException {
        var result = new LinkedHashMap<String, JsonObject>();
        try (var in = ClientRosterExpansionTest.class.getResourceAsStream("/data/mobarena/mobarena/catalog/default.json")) {
            assertNotNull(in);
            var catalog = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            catalog.getAsJsonObject("professions").entrySet().forEach(e -> result.put(e.getKey(), e.getValue().getAsJsonObject()));
        }
        return result;
    }

    @Test public void trainingPickerKeepsEveryHeroAvailableAndFiltersOnlyByLane() throws IOException {
        var heroes = ClientRoster.orderedHeroes(catalog());
        assertEquals(heroes, TrainingHeroPanel.filter(heroes, 0));
        var lanes = List.of("top", "jungle", "mid", "bot", "support");
        var union = new HashSet<String>();
        for (int i = 0; i < lanes.size(); i++) {
            String lane = lanes.get(i);
            var picks = TrainingHeroPanel.filter(heroes, i + 1);
            assertEquals(heroes.stream().filter(id -> HeroRoles.lanes(id).contains(lane)).toList(), picks);
            union.addAll(picks);
        }
        assertEquals(new HashSet<>(heroes), union);
    }

    @Test public void trainingPickerHitsEachCardOnceAndMissesEmptySlotsAcrossGuiScales() {
        for (int[] size : new int[][]{{320, 240}, {427, 240}, {640, 360}, {854, 480}, {1920, 1080}}) {
            var compact = TrainingHeroPanel.bounds(size[0], size[1], false);
            var open = TrainingHeroPanel.bounds(size[0], size[1], true);
            assertTrue(compact.contains(32, 15));
            assertFalse(compact.contains(32, compact.bottom() + 1));
            assertTrue(open.right() < size[0] / 2 && open.bottom() < size[1] * .68);
            assertFalse(open.contains(5.99, 6));
            assertFalse(open.contains(open.right(), 6));
            for (int i = 0; i < 60; i++) {
                double x = 6 + (32 + (i % 4) * 56) * open.scale();
                double y = 6 + (70 + (i % 12) / 4 * 42) * open.scale();
                assertTrue(open.contains(x, y));
                assertEquals(i < 52 ? i : -1, TrainingHeroPanel.tile(open.local(x), open.local(y), i / 12, 52));
            }
            assertEquals(-1, TrainingHeroPanel.tile(58, 51, 0, 52));
            assertEquals(-1, TrainingHeroPanel.tile(32, 91, 0, 52));
            assertEquals(-1, TrainingHeroPanel.tile(32, 41, 0, 52));
            assertEquals(-1, TrainingHeroPanel.tile(32, 181, 0, 52));
        }
    }

    @Test public void fullGridAndNewHeroFilterReachTheLastCard() throws IOException {
        var heroes = ClientRoster.orderedHeroes(catalog());
        assertEquals(52, heroes.size());
        assertEquals(52, new HashSet<>(heroes).size());
        assertEquals(3, ClientRoster.pageCount(heroes.size(), ClientRoster.GRID_PAGE_SIZE));
        assertEquals("wither_skeleton", heroes.getFirst());
        assertEquals("elder_guardian", heroes.get(32));
        var arrivals = heroes.stream().filter(id -> ClientRoster.matches(id, "auto", "", true)).toList();
        assertEquals(heroes.subList(33, 52), arrivals);
        assertEquals("shulker", arrivals.getFirst());
        assertEquals(2, ClientRoster.pageCount(arrivals.size(), ClientRoster.GRID_PAGE_SIZE));
        assertEquals(List.of("zombie_nautilus"), arrivals.subList(ClientRoster.GRID_PAGE_SIZE, arrivals.size()));
        assertEquals(7, ClientRoster.pageCount(heroes.size(), 8));
        assertEquals(1, ClientRoster.pageCount(0, 18));
    }

    @Test public void serverCanHideAndAddHeroesWithoutChangingTheExpansionFilter() {
        var catalog = new LinkedHashMap<String, JsonObject>();
        catalog.put("custom:guest", new JsonObject());
        catalog.put("breeze", new JsonObject());
        var hidden = new JsonObject();
        hidden.addProperty("hidden", true);
        catalog.put("shulker", hidden);
        catalog.put("zombie", new JsonObject());
        assertEquals(List.of("zombie", "breeze", "custom:guest"), ClientRoster.orderedHeroes(catalog));
        assertFalse(ClientRoster.matches("custom:guest", "", "", true));
        assertTrue(ClientRoster.matches("custom:guest", "", "", false));
        assertFalse(ClientRoster.matches("zombie", "top", "战士", true));
    }

    @Test public void expandedHeroPoolsHonorLaneProfessionAndPriceTiers() throws IOException {
        var heroes = ClientRoster.orderedHeroes(catalog());
        var arrivals = heroes.stream().filter(id -> ClientRoster.matches(id, "", "", true)).toList();
        for (String hero : arrivals) {
            String lane = HeroRoles.lanes(hero).getFirst();
            assertTrue(hero, ClientRoster.matches(hero, lane, HeroRoles.profession(hero), true));
            assertFalse(hero, ClientRoster.matches(hero, lane, "自由", true));
            assertFalse(hero, ClientRoster.matches(hero, "unknown", "", true));
            var colors = HubCatalog.SKINS.stream().map(s -> HeroSkins.color(hero, s)).collect(Collectors.toSet());
            assertEquals(hero, 4, colors.size());
        }
        assertEquals(Map.of(1500, 5L, 4500, 8L, 7000, 6L),
                arrivals.stream().collect(Collectors.groupingBy(HubCatalog::heroPrice, Collectors.counting())));
        assertEquals(Map.of(0, 5L, 1500, 8L, 4500, 10L, 7000, 10L),
                heroes.subList(0, 33).stream().collect(Collectors.groupingBy(HubCatalog::heroPrice, Collectors.counting())));
        assertEquals(Set.of("zombie", "ravager", "ghast", "skeleton", "bee"), HubCatalog.STARTERS);
    }
}
