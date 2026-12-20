package dev.mobarena.fullmod;

import com.google.gson.JsonParser;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.SkillValues;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Test;

/** Save migration, current Fabric professions and the compatibility roster. */
public final class ProgressionChecksTest {
    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    @Test public void seasonalXpCurveMatchesAllSeventeenLevelThresholds() {
        int[] cumulative = {280, 660, 1140, 1720, 2400, 3180, 4060, 5040, 6120, 7300,
                8580, 9960, 11440, 13020, 14700, 16480, 18360};
        for (int i = 0; i < cumulative.length; i++) {
            var before = Progression.fresh().gain(cumulative[i] - 1);
            require(before.level() == i + 1 && before.xp() == before.xpNeeded() - 1, "one XP short of " + (i + 2));
            var after = before.gain(1);
            require(after.level() == i + 2 && after.xp() == 0, "level " + (i + 2));
        }
        require(Progression.fresh().gain(18360).xpNeeded() == 0, "max level");
        require(Progression.fresh().gain(279).gain(62).equals(Progression.fresh().gain(341)), "first second-wave melee");
        require(Progression.fresh().gain(341).level() == 2, "first level-up");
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
                var curve = progress.getAsJsonArray("xpToNext");
                require(curve.size() == 17, id + " full XP curve");
                for (int level = 1; level <= 17; level++)
                    require(curve.get(level - 1).getAsInt() == Progression.xpToNext(level), id + " XP at " + level);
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

    @Test public void shippedAttackStatsAndPassivesMatchTheBundledFallback() throws Exception {
        var catalog = resource("catalog/default.json").getAsJsonObject("professions");
        for (var entry : catalog.entrySet()) {
            String id = entry.getKey();
            var fallback = entry.getValue().getAsJsonObject();
            var hero = resource("professions/" + id + ".json");
            for (String field : List.of("weapon", "stats", "growth", "passiveId"))
                require(hero.get(field).equals(fallback.get(field)), id + " mismatch in " + field);
            String passive = hero.get("passiveId").getAsString();
            require(hero.getAsJsonObject("skills").has(passive)
                    && fallback.getAsJsonObject("skills").has(passive), id + " passive ID");
        }
    }

    // Old saves use their own roster and tuning, independent of balance changes to live professions.
    @Test public void originalRosterRetainsItsAttackAndPassiveRules() {
        legacyHero("skeleton", true, 12, 1.0, .025, "notch");
        legacyHero("zombie", false, 2.8, 1.25, .023, "frenzy");
        legacyHero("creeper", false, 2.5, 1.45, 0, "fuse");
        legacyHero("ender_dragon", false, 3.8, 1.35, 0, "crystal");
        legacyHero("wither", true, 11.5, .91, .020, "armor");
        legacyHero("elder_guardian", true, 10.5, .80, .017, "spines");
        legacyHero("warden", false, 3.7, 1.10, 0, "vibration");
        legacyHero("stray", true, 13, .90, .027, "rime");
        legacyHero("wither_skeleton", false, 3.3, 1.20, 0, "soot");
        legacyHero("drowned", false, 3.6, 1.30, 0, "shoal");
        legacyHero("zombified_piglin", false, 3, 1.25, 0, "feud");
        legacyHero("spider", false, 2.7, 1.65, 0, "feet");
        legacyHero("cave_spider", false, 2.3, 1.72, 0, "poison");
        legacyHero("silverfish", false, 2.1, 1.70, 0, "hide");
        legacyHero("bee", false, 2.2, 1.55, 0, "nectar");
        legacyHero("magma_cube", false, 2.6, 1.15, 0, "hearth");
        legacyHero("blaze", true, 10.5, .86, .018, "cage");
        legacyHero("guardian", true, 11, .94, .019, "quill");
        legacyHero("piglin_brute", false, 3.2, 1.15, 0, "breach");
        legacyHero("phantom", false, 3.1, 1.55, 0, "nightfall");
        legacyHero("iron_golem", false, 3.8, 1.10, 0, "cracks");
        legacyHero("panda", false, 2.9, 1.25, 0, "belly");
        legacyHero("enderman", false, 3.4, 1.55, 0, "gaze");
        legacyHero("piglin", true, 11, 1.02, .023, "nugget");
        legacyHero("ghast", true, 11.5, .78, .017, "return_to_sender");
        legacyHero("slime", false, 2.4, 1.20, 0, "molt");
    }

    private static void legacyHero(String id, boolean ranged, double range, double speed, double growth, String passive) {
        var hero = HeroRoster.hero(id);
        require(hero.ranged() == ranged && hero.attackRange() == range && hero.attackSpeed(1) == speed
                && hero.attackSpeedGrowth() == growth, id + " basic attack");
        require(hero.passive().equals(passive), id + " passive ID");
        require(hero.passiveRank(0) == 0 && hero.passiveRank(1) == 1, id + " passive unlock");
        if (!hero.passiveValues().isEmpty()) {
            require(hero.passiveRank(5) == 1 && hero.passiveRank(6) == 2 && hero.passiveRank(11) == 3
                    && hero.passiveRank(16) == 4, id + " automatic ranks");
        }
    }
}
