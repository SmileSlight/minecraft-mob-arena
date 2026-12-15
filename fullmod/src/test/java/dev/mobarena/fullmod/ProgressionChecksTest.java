package dev.mobarena.fullmod;

import com.google.gson.JsonParser;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.SkillValues;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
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
        require(oldMax.points() == 3 && oldMax.ranks().equals(List.of(4, 4, 4, 3)), "preserve legal investments");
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
            require(p.points() == 0, "one assignable point per level");
            if (level == 18) require(p.equals(Progression.trainingFull()), "endgame");
            p = p.gain(p.xpNeeded());
        }

    }

    @Test public void bankedPointsNeverBypassUltimateGates() {
        var p = Progression.trainingZero();
        for (int level = 0; level <= 18; level++) {
            int permitted = level < 6 ? 0 : level < 11 ? 1 : level < 16 ? 2 : 3;
            for (int press = 0; press < 5; press++) p = p.learn(3);
            require(p.ranks().get(3) == permitted && p.points() == level - permitted, "R gate at " + level);
            require(p.learn(3) == p, "repeated Ctrl upgrade must be a no-op");
            p = p.gain(p.xpNeeded());
        }
        require(new Progression(18, 0, List.of(5, 5, 5, 0)).learn(3).learn(3).learn(3)
                .equals(Progression.trainingFull()), "deferred investment");
    }

    @Test public void savedBuildsRefundOnlyThePointsStillInBudget() {
        var early = new Progression(3, 39, List.of(1, 1, 0, 1));
        require(early.points() == 1 && early.xp() == 39 && early.ranks().get(3) == 0, "early R refunded");
        var mid = new Progression(10, 89, List.of(4, 2, 1, 3));
        require(mid.ranks().equals(List.of(4, 2, 1, 1)) && mid.points() == 2, "only R1 before level 11");
        var old17 = new Progression(17, 322, List.of(5, 5, 5, 3)).fitBudget(17);
        require(old17.ranks().equals(List.of(5, 5, 4, 3)) && old17.points() == 0, "old level 17 bonus");
        require(old17.fitBudget(17) == old17, "idempotent repair");
        require(old17.gain(old17.xpNeeded() - old17.xp()).learn(2).equals(Progression.trainingFull()), "last basic rank");
        var old18 = new Progression(18, 0, List.of(5, 5, 5, 5));
        require(old18.equals(Progression.trainingFull()) && old18.points() == 0, "remove obsolete bonus ranks");
    }

    @Test public void clientsAndServersCapLegacyRulesAndLeaveBasicSkillsIndependent() {
        var legacy = JsonParser.parseString("{\"maxRank\":5,\"requiredLevel\":3,\"levelStep\":3}").getAsJsonObject();
        require(SkillValues.learnedMaxRank(3, legacy) == 3, "old catalog cap");
        for (int rank = 1; rank <= 3; rank++)
            require(SkillValues.requiredLevel(3, rank, legacy) == 6 + (rank - 1) * 5, "old catalog gate");
        require(SkillValues.requiredLevel(3, 4, legacy) > 18, "fourth R blocked");
        require(SkillValues.requiredLevel(0, 2, legacy) == 6, "custom basic skill gate preserved");
        for (int slot = 0; slot < 3; slot++) {
            require(SkillValues.learnedMaxRank(slot, null) == 5, "basic cap");
            for (int rank = 1; rank <= 5; rank++)
                require(SkillValues.requiredLevel(slot, rank, null) == rank * 2 - 1, "basic gate");
        }
    }

    @Test public void everyShippedHeroAndVariantUsesTheSamePointSchedule() throws Exception {
        var builtin = resource("catalog/default.json").getAsJsonObject("professions");
        for (String id : builtin.keySet()) {
            for (var hero : List.of(builtin.getAsJsonObject(id), resource("professions/" + id + ".json"))) {
                var progress = hero.getAsJsonObject("progression");
                require(progress.get("pointsPerLevel").getAsInt() == 1 && progress.get("maxLevel").getAsInt() == 18,
                        id + " level budget");
                require(!progress.has("bonusPointLevels") || progress.getAsJsonArray("bonusPointLevels").isEmpty(),
                        id + " obsolete bonus points");
                int slots = 0;
                for (var entry : hero.getAsJsonObject("skills").entrySet()) {
                    var skill = entry.getValue().getAsJsonObject();
                    if (!skill.has("slot") || skill.get("slot").getAsInt() == 0) continue;
                    int slot = skill.get("slot").getAsInt() - 1;
                    if (skill.get("trigger").getAsString().equals("cast")) slots |= 1 << slot;
                    require(skill.get("maxRank").getAsInt() == Progression.maxRank(slot)
                            && skill.get("requiredLevel").getAsInt() == Progression.requiredLevel(slot, 1)
                            && skill.get("levelStep").getAsInt() == (slot == 3 ? 5 : 2), id + "/" + entry.getKey());
                }
                require(slots == 15, id + " must offer four active skills");
            }
        }
    }

    private static JsonObject resource(String file) throws Exception {
        var data = ProgressionChecksTest.class.getResourceAsStream("/data/mobarena/mobarena/" + file);
        try (var reader = new InputStreamReader(data, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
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
