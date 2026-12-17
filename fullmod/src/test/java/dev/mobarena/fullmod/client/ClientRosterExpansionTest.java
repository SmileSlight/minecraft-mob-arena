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
