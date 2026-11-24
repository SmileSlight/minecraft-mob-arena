package dev.mobarena.fullmod;

import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.Test;

/** Handoff regression fixture for the 0.1.1 save migration and shared roster. */
public final class ProgressionChecksTest {
    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    @Test public void preserveLearnedBuildsAndEnforceLevelGates() {
        var oldMax = Progression.fromLegacy(18, 0, List.of(4, 4, 4, 4));
        require(oldMax.points() == 0 && oldMax.ranks().equals(List.of(4, 4, 4, 4)), "preserve full build");
        var oldStarter = Progression.fromLegacy(1, 37, List.of(1, 1, 1, 1));
        require(oldStarter.points() == 1 && oldStarter.ranks().equals(List.of(0, 0, 0, 0))
                && oldStarter.xp() == 37, "free legacy starters must not choose the first skill");
        var p = Progression.trainingZero();
        require(p.points() == 0 && p.learn(0).equals(p), "training level zero");
        p = p.gain(12);
        require(p.equals(Progression.fresh()), "first kill unlocks one free choice");
        require(p.learn(3).equals(p) && p.learn(2).ranks().equals(List.of(0, 0, 1, 0)), "choice and R gate");
        for (int level = 1; level <= 18; level++) {
            for (int skill = 0; skill < 4; skill++) {
                while (!p.learn(skill).equals(p)) p = p.learn(skill);
                int rank = p.ranks().get(skill);
                require(rank == 0 || level >= Progression.requiredLevel(skill, rank), "rank gate");
            }
            require(p.level() == level && p.points() >= 0, "level budget");
            if (level >= 16) require(p.ranks().equals(List.of(4, 4, 4, 4)) && p.points() == 0, "endgame");
            p = p.gain(p.xpNeeded());
        }

    }

    @Test public void sharedRosterMatchesAllProfessionIdsAndAttackStats() throws Exception {
        var source = JsonParser.parseString(Files.readString(Path.of(System.getProperty("mobarena.catalog")))).getAsJsonObject()
                .getAsJsonObject("professions");
        for (var entry : source.entrySet()) {
            String id = entry.getKey();
            var ref = entry.getValue().getAsJsonObject();
            var hero = HeroRoster.hero(id);
            var stats = ref.getAsJsonObject("stats");
            var growth = ref.getAsJsonObject("growth");
            double speedGrowth = growth.has("attack_speed") ? growth.get("attack_speed").getAsDouble() : 0;
            require(hero.ranged() == ref.getAsJsonObject("weapon").get("mode").getAsString().equals("ranged")
                    && hero.attackRange() == stats.get("attack_range").getAsDouble()
                    && hero.attackSpeed(1) == stats.get("attack_speed").getAsDouble()
                    && hero.attackSpeedGrowth() == speedGrowth, id + " basic attack");
            require(ref.getAsJsonObject("skills").has(hero.passive()), id + " passive ID");
            require(hero.passiveRank(0) == 0 && hero.passiveRank(1) == 1, id + " passive unlock");
            if (!hero.passiveValues().isEmpty()) {
                require(hero.passiveRank(5) == 1 && hero.passiveRank(6) == 2 && hero.passiveRank(11) == 3
                        && hero.passiveRank(16) == 4, id + " automatic ranks");
            }
        }
    }
}
