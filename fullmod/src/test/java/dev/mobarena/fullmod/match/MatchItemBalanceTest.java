package dev.mobarena.fullmod.match;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

import static org.junit.Assert.*;

public class MatchItemBalanceTest {
    @Test public void newSeasonReplacesOnlyTheOldFinishedGear() {
        var counts = new HashMap<String, Integer>();
        for (var item : MatchItems.ALL) {
            counts.merge(item.category(), 1, Integer::sum);
            assertSame(item.id(), item, MatchItems.find(item.id()));
            assertFalse(item.id(), item.description().isBlank());
            assertEquals(item.id(), item.id().equals("biscuit") ? 5 : item.price() * 7 / 10, MatchItems.sellPrice(item));
            assertEquals(item.id(), item.category().equals("鞋靴"), MatchItems.boot(item.id()));
            assertEquals(item.id(), item.category().equals("打野"), MatchItems.pet(item.id()));
            assertEquals(item.id(), item.category().equals("工资"), MatchItems.support(item.id()));
            if (item.cooldownSeconds() > 0) assertTrue(item.id(), item.description().contains("主动"));
        }
        assertEquals(Map.ofEntries(Map.entry("基础", 15), Map.entry("出门", 6), Map.entry("打野", 3),
                Map.entry("工资", 8), Map.entry("鞋靴", 8), Map.entry("战士", 15), Map.entry("射手", 15),
                Map.entry("刺客", 11), Map.entry("法师", 18), Map.entry("坦克", 15), Map.entry("辅助", 11)), counts);
        for (var id : List.of("sunwing", "falcon", "quiver", "rime", "moonpool", "reef", "runner")) {
            assertNull(id, MatchItems.find(id));
            assertFalse(id, MatchItems.restriction(id, List.of(), "").isEmpty());
        }
        assertEquals(List.of("blink", "teleport", "ignite", "barrier", "heal", "exhaust", "cleanse", "ghost", "smite", "hexflash"),
                MatchItems.SPELLS.stream().map(MatchItems.Item::id).toList());
        for (var spell : MatchItems.SPELLS) {
            assertSame(spell, MatchItems.find(spell.id()));
            assertFalse(spell.id(), spell.description().isBlank());
            assertFalse(MatchItems.restriction(spell.id(), List.of(), "").isEmpty());
        }
    }

    @Test public void componentsRemainStackableAndOnlyRequiredCopiesAreConsumed() {
        var owned = List.of("shard", "spindle", "spindle", "spindle", "dial", "boots");
        var kraken = MatchItems.find("kraken");
        assertEquals(3100, kraken.price());
        assertEquals(new MatchItems.Recipe(2150, List.of(0, 1, 2)), MatchItems.recipe(kraken, owned));
        assertEquals("", MatchItems.restriction("kraken", owned, "bot"));
        assertEquals("", MatchItems.restriction("spindle", List.of("spindle"), "bot"));
        assertFalse(MatchItems.restriction("kraken", List.of("kraken", "shard"), "bot").isEmpty());
        assertFalse(MatchItems.restriction("spark", owned, "bot").isEmpty());
        assertEquals("", MatchItems.restriction(MatchItems.CONTROL_WARD, owned, "bot"));
        for (var product : MatchItems.ALL) {
            double input = product.parts().stream().map(MatchItems::find)
                    .mapToDouble(item -> item.stats().getOrDefault("attack_speed", 0d)).sum();
            assertTrue(product.id(), product.stats().getOrDefault("attack_speed", 0d) >= input);
        }
    }

    @Test public void shopDistinguishesFlatBonusesFromPercentagesAndHasteTypes() {
        check("spindle", "attack_speed", .075, "攻速 +7.5%");
        check("trinity", "attack_speed", .30, "攻速 +30%");
        check("infinity", "crit_chance", .25, "暴击率 +25%");
        check("infinity", "crit_multiplier", .4, "暴击伤害 +40%");
        check("dominik", "armor_penetration_percent", .35, "护甲穿透 +35%");
        check("collector", "armor_penetration", 10, "穿甲 +10");
        check("void_staff", "magic_penetration_percent", .4, "法术穿透 +40%");
        check("sorcerer", "magic_penetration", 12, "法穿 +12");
        check("swift", "flat_move_speed", 60, "固定移速 +60");
        check("swift", "slow_resist", .25, "减速抗性 +25%");
        check("phantom_dancer", "move_speed", .1, "移速 +10%");
        check("shojin", "basic_haste", 25, "基础技能急速 +25");
        check("hexplate", "ultimate_haste", 30, "大招急速 +30");
        check("lucidity", "summoner_haste", 10, "召唤师技能急速 +10");
        check("heartsteel", "health_regen_percent", 1, "基础生命回复 +100%");
        check("mandate", "mana_regen_percent", 1.25, "基础法力回复 +125%");
        check("seraph", "mana", 1000, "法力 +1000");
        check("fimbulwinter", "mana", 860, "法力 +860");
        assertEquals(3333, MatchItems.find("trinity").price());
        assertEquals(2333, MatchItems.sellPrice(MatchItems.find("trinity")));
        assertEquals(120, MatchItems.find("zhonya").cooldownSeconds());
        assertEquals(0, MatchItems.find("guardian_angel").cooldownSeconds());
    }

    private static void check(String id, String key, double value, String expected) {
        var item = MatchItems.find(id);
        assertEquals(id, value, item.stats().get(key), 1e-9);
        assertTrue(id, List.of(MatchItems.statText(item).split(" · ")).contains(expected));
    }

    @Test public void footwearAndLaneRestrictionsAreCheckedAfterComponentConsumption() {
        var full = List.of("shard", "boots", "heart", "plate", "spark", "dial");
        assertEquals("", MatchItems.restriction("steelcaps", full, "top"));
        assertEquals(500, MatchItems.cost(MatchItems.find("steelcaps"), full));
        assertFalse(MatchItems.restriction("boots", List.of("boots"), "").isEmpty());
        assertFalse(MatchItems.restriction("lucidity", List.of("swift"), "").isEmpty());
        assertEquals("", MatchItems.restriction("pet_green", List.of(), "jungle"));
        assertEquals("", MatchItems.restriction("pet_green", List.of(), ""));
        assertFalse(MatchItems.restriction("pet_red", List.of(), "support").isEmpty());
        assertFalse(MatchItems.restriction("pet_red", List.of("pet_blue"), "jungle").isEmpty());
        assertFalse(MatchItems.restriction("pet_red", List.of("atlas"), null).isEmpty());
        assertFalse(MatchItems.restriction("atlas", List.of(), "jungle").isEmpty());
        assertEquals("", MatchItems.restriction("atlas", List.of(), "support"));
        assertEquals("", MatchItems.restriction("ardent", List.of("atlas"), "mid"));
    }

    @Test public void dedicatedBootSlotNeverTakesARegularEquipmentSlotOrContributesUnrelatedParts() {
        var emptyBoots = List.of("shard", "heart", "veil", "plate", "spark", "dial", "");
        assertEquals("", MatchItems.restriction("boots", emptyBoots, "top"));
        assertFalse(MatchItems.restriction("spindle", emptyBoots, "top").isEmpty());
        var basicBoots = List.of("shard", "heart", "veil", "plate", "spark", "dial", "boots");
        assertEquals("", MatchItems.restriction("steelcaps", basicBoots, "top"));
        assertEquals(new MatchItems.Recipe(500, List.of(6, 3)),
                MatchItems.recipe(MatchItems.find("steelcaps"), basicBoots));
        var oneFree = List.of("shard", "heart", "veil", "plate", "spark", "", "swift");
        assertEquals("", MatchItems.restriction("spindle", oneFree, "top"));
        assertFalse(MatchItems.restriction("berserker", oneFree, "top").isEmpty());
        var displacedPart = List.of("", "", "", "", "", "", "shard");
        assertEquals(3100, MatchItems.cost(MatchItems.find("kraken"), displacedPart));
    }

    @Test public void onlyWorldMapCanBeExchangedAndOnlyOnceEvenWithSixOccupiedSlots() {
        var full = List.of("boots", "spark", "bounty_world", "plate", "heart", "dial");
        assertFalse(MatchItems.restriction("compass", List.of("atlas"), "support").isEmpty());
        assertFalse(MatchItems.restriction("bounty_world", List.of("compass"), "support").isEmpty());
        for (String id : List.of("celestial", "bloodsong", "sleigh", "dreammaker", "zaz")) {
            assertFalse(id, MatchItems.restriction(id, List.of("compass"), "support").isEmpty());
            assertFalse(id, MatchItems.restriction(id, List.of(), "").isEmpty());
            assertEquals(id, "", MatchItems.restriction(id, full, "support"));
            assertEquals(id, new MatchItems.Recipe(0, List.of(2)), MatchItems.recipe(MatchItems.find(id), full));
            assertEquals(id, 280, MatchItems.sellPrice(MatchItems.find(id)));
            assertFalse(id, MatchItems.restriction("atlas", List.of(id), "support").isEmpty());
            assertFalse(id, MatchItems.restriction("celestial", List.of(id), "support").isEmpty());
        }
    }
}
