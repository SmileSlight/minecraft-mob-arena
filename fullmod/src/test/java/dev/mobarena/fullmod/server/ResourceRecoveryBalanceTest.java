package dev.mobarena.fullmod.server;

import com.google.gson.JsonParser;
import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.api.stat.SourceKey;
import dev.mobarena.combat.api.stat.StatKey;
import dev.mobarena.combat.api.stat.StatModifier;
import dev.mobarena.combat.engine.stat.DirtyStatBlock;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.match.MatchItems;
import dev.mobarena.fullmod.match.RuneBook;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import org.junit.Test;

import static org.junit.Assert.*;

public class ResourceRecoveryBalanceTest {
    private static final double EPS = 1e-8;
    private static final StatKey MANA_REGEN = new StatKey("mana_regen");

    private record Rate(String type, double perSecond) {}

    // Fixed per-second rates, independent of engine TPS. Piglin uses energy for battle gold.
    private static Rate expected(String hero) {
        return switch (hero) {
            case "bee", "breeze", "charged_creeper", "creeper", "drowned", "evoker", "guardian",
                    "illusioner", "parched", "shulker", "stray", "witch", "wither", "zombie_horse" ->
                    new Rate("mana", 2.6);
            case "bogged", "elder_guardian", "ghast", "vindicator", "zombie_nautilus", "zombie_villager" ->
                    new Rate("mana", 2.5);
            case "camel_husk", "ender_dragon", "giant", "iron_golem", "zombie" ->
                    new Rate("mana", 2.4);
            case "cave_spider" -> new Rate("energy", 3.4);
            case "enderman", "phantom", "silverfish", "vex" -> new Rate("energy", 3.2);
            case "endermite", "skeleton", "spider", "wither_skeleton" -> new Rate("energy", 3.0);
            case "piglin" -> new Rate("energy", 1.5);
            case "blaze" -> new Rate("heat", -8);
            case "piglin_brute" -> new Rate("rage", -2);
            case "zombified_piglin" -> new Rate("rage", -3);
            case "creaking", "hoglin", "husk", "killer_rabbit", "magma_cube", "mutant_zombie",
                    "panda", "pillager", "ravager", "skeleton_horse_rider", "slime",
                    "spider_jockey", "warden", "zoglin" -> new Rate("none", 0);
            default -> throw new AssertionError("Missing recovery baseline for " + hero);
        };
    }

    @Test public void naturalRatesAgreeAcrossProfessionFilesAndTheBuiltInCatalog() throws IOException {
        var catalog = ArenaCatalog.snapshot();
        assertEquals(52, catalog.heroIds().size());
        for (String id : catalog.heroIds()) {
            Rate rate = expected(id);
            var resource = catalog.hero(id).getAsJsonObject("resource");
            try (var in = getClass().getResourceAsStream("/data/mobarena/mobarena/professions/" + id + ".json")) {
                assertNotNull(id, in);
                var file = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                assertEquals(id, file.get("resource"), resource);
            }
            assertEquals(id, rate.type(), resource.get("type").getAsString());
            assertEquals(id, rate.perSecond(), resource.get("regen").getAsDouble(), EPS);
            if ("mana".equals(rate.type())) {
                for (int level = 1; level <= 18; level++)
                    assertEquals(id + "@" + level, rate.perSecond(), catalog.stat(id, "mana_regen", level), EPS);
            } else if (rate.perSecond() < 0) {
                assertEquals(id, 120, resource.get("decayAfterCombatTicks").getAsInt());
            }
        }
    }

    @Test public void blueBlessingPaysOnePercentAndCapsAtTwoPerSecond() {
        assertEquals(0, MatchEconomy.blueRecovery(-20), EPS);
        assertEquals(0, MatchEconomy.blueRecovery(0), EPS);
        assertEquals(.85, MatchEconomy.blueRecovery(85), EPS);
        assertEquals(1.995, MatchEconomy.blueRecovery(199.5), EPS);
        assertEquals(2, MatchEconomy.blueRecovery(200), EPS);
        assertEquals(2, MatchEconomy.blueRecovery(200.5), EPS);
        assertEquals(2, MatchEconomy.blueRecovery(600), EPS);
    }

    @Test public void shopKeepsFlatAndPercentageRegenerationSeparate() {
        var bonuses = new HashMap<String, Double>();
        for (var item : MatchItems.ALL) {
            Double bonus = item.stats().get("mana_regen");
            if (bonus == null) continue;
            bonuses.put(item.id(), bonus);
            String shown = bonus == 1d ? "1" : bonus.toString();
            assertTrue(item.id(), Arrays.asList(MatchItems.statText(item).split(" · ")).contains("每秒回蓝 +" + shown));
        }
        assertEquals(Map.of("spring", .5, "doran_ring", 1.25), bonuses);
        assertEquals(1.25, MatchItems.find("mandate").stats().get("mana_regen_percent"), EPS);
        assertEquals(.8, MatchItems.find("doran_shield").stats().get("health_regen"), EPS);
        assertEquals(1.5, MatchItems.find("spring").stats().get("health_regen"), EPS);
    }

    @Test public void manaflowDoesNotGrantUnconditionalPassiveRegeneration() {
        var stats = new DirtyStatBlock(MainThreadGuard.ownerThread());
        double base = ArenaCatalog.snapshot().stat("witch", "mana_regen", 1);
        stats.setBase(MANA_REGEN, base);
        var equipment = new SourceKey("match/economy/slot/0");
        stats.put(new StatModifier(equipment, MANA_REGEN, StatModifier.Operation.FLAT,
                MatchItems.find("doran_ring").stats().get("mana_regen")));
        // Manaflow works through capped charges and missing mana. It never adds permanent flat regeneration.
        var code = "202001110000";
        assertTrue(new RuneEffects(code).has("manaflow"));
        for (var rune : RuneBook.chosen(code)) assertFalse(rune.stats().containsKey("mana_regen"));
        assertEquals(base + 1.25, stats.value(MANA_REGEN), EPS);
        stats.clearSourcePrefix(new SourceKey("match/economy"));
        assertEquals(base, stats.value(MANA_REGEN), EPS);
    }
}
