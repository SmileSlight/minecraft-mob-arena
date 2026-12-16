package dev.mobarena.fullmod.match;

import org.junit.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class MatchItemBalanceTest {
    @Test public void attackSpeedUpgradesKeepEveryPaidComponentIncludingDuplicates() {
        int upgrades = 0;
        for (var product : MatchItems.ALL) {
            double input = product.parts().stream().map(MatchItems::find)
                    .mapToDouble(item -> item.stats().getOrDefault("attack_speed", 0d)).sum();
            if (input == 0) continue;
            upgrades++;
            assertTrue(product.id(), product.stats().getOrDefault("attack_speed", 0d) >= input);
        }
        assertEquals(5, upgrades);
    }

    @Test public void shopListsFractionalSpeedAndSeparatesChanceFromCriticalDamage() {
        assertEquals("攻速 +7.5%", MatchItems.statText(MatchItems.find("spindle")));
        var sunwing = MatchItems.statText(MatchItems.find("sunwing"));
        assertTrue(sunwing.contains("攻速 +19%"));
        assertTrue(sunwing.contains("暴击率 +15%"));
        var falcon = MatchItems.find("falcon");
        assertTrue(MatchItems.statText(falcon).contains("暴击率 +20%"));
        assertTrue(MatchItems.statText(falcon).contains("暴击伤害 +20%"));
        assertTrue(falcon.description().contains("额外增加 20 个百分点"));
    }

    @Test public void recommendedBuildsReduceLateMultiplicationMoreThanFirstItemPower() {
        // Old bonus speed, crit chance and crit damage were taken from the same builds in 128177b.
        double total = 0;
        for (var hero : List.of("skeleton", "spider_jockey", "piglin", "stray")) {
            var build = MatchBuilds.recommend(hero, "bot", Collections.nCopies(MatchItems.SLOTS, ""), 0, 0).core();
            double oldFull = switch (hero) {
                case "piglin" -> 1.84 * (1 + .65 * .8);
                case "stray" -> 1.61 * (1 + .65 * .8);
                default -> 2.11 * (1 + .85 * .8);
            };
            double oldFirst = switch (hero) {
                case "piglin" -> 1.29;
                case "stray" -> 1;
                default -> 1.32 * (1 + .20 * .5);
            };
            double first = 1 - multiplier(build.subList(0, 1)) / oldFirst;
            double full = 1 - multiplier(build) / oldFull;
            assertTrue(hero, first >= 0 && first <= .12);
            assertTrue(hero, full >= .22 && full <= .30);
            total += full;
        }
        assertTrue(total / 4 >= .25 && total / 4 <= .30);
    }

    // The four sustained marksmen have no base chance and 150% base critical damage.
    // Pillager's fixed magazine cadence needs a separate model.
    private static double multiplier(List<MatchItems.Item> build) {
        double speed = 1, chance = 0, bonus = .5;
        for (var item : build) {
            speed += item.stats().getOrDefault("attack_speed", 0d);
            chance += item.stats().getOrDefault("crit_chance", 0d);
            bonus += item.stats().getOrDefault("crit_multiplier", 0d);
        }
        return speed * (1 + Math.min(1, chance) * bonus);
    }
}
