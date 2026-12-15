package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.match.MatchBuilds;
import dev.mobarena.fullmod.match.MatchItems;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

public final class MatchBotLoadoutTest {
    private JsonObject read(String path) throws IOException {
        try (var stream = getClass().getResourceAsStream("/data/mobarena/mobarena/" + path + ".json")) {
            assertNotNull(path, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test public void botsCanBuyTheSameCompletedItemsAsEachHeroAndLaneInTheShop() throws IOException {
        var empty = Collections.nCopies(MatchItems.SLOTS, "");
        for (String hero : read("catalog/default").getAsJsonObject("professions").keySet()) {
            var kit = read("professions/" + hero);
            boolean mana = "mana".equals(kit.getAsJsonObject("resource").get("type").getAsString());
            boolean physical = kit.getAsJsonObject("stats").get("ability_power").getAsDouble() == 0;
            for (String lane : MatchDraft.LANES) {
                var build = MatchBotLoadout.build(hero, lane);
                var advice = MatchBuilds.recommend(hero, lane, empty, 500, 0);
                String seat = hero + "/" + lane;
                assertEquals(seat, advice.core().stream().map(MatchItems.Item::id).toList(), build);
                assertEquals(seat, MatchItems.SLOTS, new HashSet<>(build).size());
                assertEquals(seat, "鞋靴", MatchItems.find(build.get(1)).category());
                for (String id : build) {
                    var stats = MatchItems.find(id).stats();
                    if (!mana) assertFalse(seat + "/" + id, stats.containsKey("mana") || stats.containsKey("mana_regen"));
                    if (physical) assertFalse(seat + "/" + id, stats.containsKey("ability_power") || stats.containsKey("magic_penetration"));
                }
            }
        }
    }

    @Test public void theNewSpellAndWeaponKitsDoNotSpendGoldOnTheWrongScaling() {
        for (String hero : List.of("drowned", "magma_cube", "cave_spider", "silverfish")) {
            var build = MatchBotLoadout.build(hero, "jungle").stream().map(MatchItems::find).toList();
            assertTrue(hero, build.stream().anyMatch(i -> i.stats().containsKey("ability_power")));
            assertFalse(hero, build.stream().anyMatch(i -> i.stats().containsKey("attack_damage")));
        }
        for (String hero : List.of("panda", "stray", "piglin", "phantom", "spider", "wither_skeleton")) {
            assertTrue(hero, MatchBotLoadout.build(hero, "mid").stream().map(MatchItems::find)
                    .anyMatch(i -> i.stats().containsKey("attack_damage")));
        }
        assertEquals("beacon", MatchBotLoadout.build("silverfish", "support").getFirst());
        assertEquals("waystone", MatchBotLoadout.build("ravager", "support").getFirst());
        assertEquals("bloom", MatchBotLoadout.build("drowned", "support").getFirst());
    }
}
