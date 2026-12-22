package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.match.MatchBuilds;
import dev.mobarena.fullmod.match.MatchItems;
import dev.mobarena.fullmod.server.MatchBotLoadout.Fight;
import dev.mobarena.fullmod.server.MatchBotLoadout.Focus;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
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
            // Some casters start at zero AP yet all of their spells scale with it.
            boolean physical = kit.getAsJsonObject("skills").entrySet().stream()
                    .flatMap(pair -> pair.getValue().getAsJsonObject().getAsJsonArray("effects").asList().stream())
                    .map(row -> row.getAsJsonObject())
                    .noneMatch(effect -> effect.has("apRatio") && effect.get("apRatio").getAsDouble() > 0);
            for (String lane : MatchDraft.LANES) {
                var build = MatchBotLoadout.build(hero, lane);
                var advice = MatchBuilds.recommend(hero, lane, empty, 500, 0);
                String seat = hero + "/" + lane;
                assertEquals(seat, advice.core().stream().map(MatchItems.Item::id).toList(), build);
                assertEquals(seat, MatchItems.SLOTS, new HashSet<>(build).size());
                assertEquals(seat, "鞋靴", MatchItems.find(build.get(1)).category());
                for (String id : build) {
                    var stats = MatchItems.find(id).stats();
                    if (!mana) assertFalse(seat + "/" + id, stats.containsKey("mana") || stats.containsKey("mana_regen")
                            || stats.containsKey("mana_regen_percent"));
                    if (physical) assertFalse(seat + "/" + id, stats.containsKey("ability_power") || stats.containsKey("magic_penetration"));
                }
            }
        }
    }

    @Test public void theNewSpellAndWeaponKitsDoNotSpendGoldOnTheWrongScaling() {
        for (String hero : List.of("drowned", "magma_cube", "cave_spider", "silverfish", "vex", "creeper")) {
            var build = MatchBotLoadout.build(hero, "jungle").stream().map(MatchItems::find).toList();
            assertTrue(hero, build.stream().anyMatch(i -> i.stats().containsKey("ability_power")));
            assertFalse(hero, build.stream().anyMatch(i -> i.stats().containsKey("attack_damage")));
        }
        for (String hero : List.of("panda", "stray", "illusioner", "parched", "bogged", "charged_creeper", "piglin", "phantom", "spider", "wither_skeleton")) {
            assertTrue(hero, MatchBotLoadout.build(hero, "mid").stream().map(MatchItems::find)
                    .anyMatch(i -> i.stats().containsKey("attack_damage")));
        }
        assertEquals("rylai", MatchBotLoadout.build("silverfish", "support").getFirst());
        assertEquals("locket", MatchBotLoadout.build("ravager", "support").getFirst());
        assertEquals("locket", MatchBotLoadout.build("drowned", "support").getFirst());
    }

    @Test public void allSeatsCanFinishTheRouteWithSmallBudgetsAndMidgameQuestTransitions() throws IOException {
        for (String hero : read("catalog/default").getAsJsonObject("professions").keySet())
            for (String lane : MatchDraft.LANES) simulate(hero, lane);
    }

    private static void simulate(String hero, String lane) {
        String seat = hero + "/" + lane;
        var items = new ArrayList<>(Collections.nCopies(MatchItems.SLOTS, ""));
        int gold = 500, sales = 0;
        for (int visit = 0; visit < 60; visit++) {
            if (visit > 0) gold += 425;
            // Mirror the three changes that arrive between shop visits, independently of purchases.
            if ("support".equals(lane) && visit == 5) items.set(items.indexOf("atlas"), "compass");
            if ("support".equals(lane) && visit == 10) items.set(items.indexOf("compass"), "bounty_world");
            if ("bot".equals(lane) && visit == 6) {
                items.add("");
                for (int i = 0; i < MatchItems.SLOTS; i++) if (MatchItems.boot(items.get(i))) {
                    items.set(MatchItems.BOOT_SLOT, items.get(i));
                    items.set(i, "");
                }
            }
            boolean petDone = "jungle".equals(lane) && visit >= 12;
            if (petDone && visit == 12)
                items.set(items.indexOf(items.stream().filter(MatchItems::pet).findFirst().orElseThrow()), "");
            boolean bootSlot = items.size() == MatchItems.TOTAL_SLOTS;
            int attempts = 0;
            while (true) {
                var bag = new MatchBotLoadout.Bag(List.copyOf(items.subList(0, MatchItems.SLOTS)), gold,
                        bootSlot ? items.get(MatchItems.BOOT_SLOT) : "", bootSlot, petDone);
                assertEquals(seat, items, bag.inventory());
                var order = MatchBotLoadout.order(hero, lane, bag);
                if (order == null) break;
                assertTrue(seat + " repeated purchase " + order, ++attempts <= MatchItems.TOTAL_SLOTS + 3);
                if ("sell".equals(order.action())) {
                    int slot = Integer.parseInt(order.value());
                    var sold = MatchItems.find(items.get(slot));
                    assertEquals(seat, "出门", sold.category());
                    assertTrue(seat, ++sales <= 1);
                    gold += MatchItems.sellPrice(sold);
                    items.set(slot, "");
                    continue;
                }
                assertEquals("buy", order.action());
                assertEquals(seat + "/" + order.value(), "", MatchItems.restriction(order.value(), items, lane));
                assertFalse(seat, petDone && MatchItems.pet(order.value()));
                var recipe = MatchItems.recipe(MatchItems.find(order.value()), items);
                if ("support".equals(lane) && visit == 10 && attempts == 1) {
                    assertEquals(0, recipe.cost());
                    assertTrue(MatchItems.support(order.value()));
                }
                gold -= recipe.cost();
                assertTrue(seat, gold >= 0);
                for (int slot : recipe.consumed()) items.set(slot, "");
                int slot = MatchItems.boot(order.value()) && bootSlot ? MatchItems.BOOT_SLOT : items.indexOf("");
                assertTrue(seat, slot >= 0 && (slot < MatchItems.SLOTS || MatchItems.boot(order.value())));
                items.set(slot, order.value());
            }
            if (visit == 0) assertEquals(seat, MatchBuilds.recommend(hero, lane,
                    Collections.nCopies(MatchItems.SLOTS, ""), 500, 0).selection().id(), items.getFirst());
        }
        var expected = new HashSet<>(MatchBotLoadout.build(hero, lane));
        if ("bot".equals(lane)) expected.add(MatchBuilds.recommend(hero, lane,
                Collections.nCopies(MatchItems.SLOTS, ""), 500, 0).alternatives().getFirst().id());
        assertEquals(seat, expected, new HashSet<>(items));
        assertEquals(seat, 1, items.stream().filter(MatchItems::boot).count());
    }

    @Test public void keepsStarterUntilSaleCanPayForTheFinalCompletedItem() {
        var owned = List.of("doran_blade", "kraken", "berserker", "phantom_dancer", "infinity", "dominik");
        int budget = MatchItems.find("bloodthirster").price() - MatchItems.sellPrice(MatchItems.find("doran_blade"));
        var poor = new MatchBotLoadout.Bag(owned, budget - 1, "", false, false);
        assertNull(MatchBotLoadout.order("skeleton", "mid", poor));
        var rich = new MatchBotLoadout.Bag(owned, budget, "", false, false);
        assertEquals(new MatchBotLoadout.Order("sell", "0"), MatchBotLoadout.order("skeleton", "mid", rich));
    }

    @Test public void manualOffenseUsesReachAndDoesNotDashBackIntoPursuersOrBurnCooldownsOnTowers() {
        var duel = new Fight(Focus.HERO, 3.5, true, false, .8, Double.POSITIVE_INFINITY, false);
        var chase = new Fight(Focus.HERO, 4.6, false, false, .8, Double.POSITIVE_INFINITY, false);
        var retreat = new Fight(Focus.HERO, 4, false, true, .2, Double.POSITIVE_INFINITY, false);
        var tower = new Fight(Focus.TOWER, 2, true, false, .8, .9, false);
        for (var id : List.of("ravenous", "profane", "titanic", "stride")) {
            assertTrue(id, duel.use(id));
            assertFalse(id, chase.use(id));
            assertFalse(id, tower.use(id));
        }
        assertTrue(chase.use("rocketbelt"));
        assertFalse(retreat.use("rocketbelt"));
        assertTrue(chase.use("randuin"));
        assertTrue(chase.use("youmuu"));
        assertFalse(duel.use("youmuu"));
        assertTrue(retreat.use("youmuu"));
        assertTrue(retreat.use("zhonya"));
        assertFalse(chase.use("zhonya"));
    }

    @Test public void activeProtectionNeedsAnAllyOrAnActualThreat() {
        var alone = new Fight(Focus.NONE, Double.POSITIVE_INFINITY, false, false, 1, Double.POSITIVE_INFINITY, false);
        var save = new Fight(Focus.HERO, 4, false, true, 1, .4, true);
        for (var id : List.of("mikael", "vow", "redemption", "locket", "shurelya")) {
            assertTrue(id, MatchItems.find(id).cooldownSeconds() > 0);
            assertTrue(id, save.use(id));
            assertFalse(id, alone.use(id));
        }
        var heal = new Fight(Focus.NONE, Double.POSITIVE_INFINITY, false, false, 1, .41, false);
        assertTrue(heal.use("redemption"));
        assertFalse(heal.use("locket"));
        assertFalse(heal.use("mikael"));
    }
}
