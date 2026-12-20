package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.data.SkillPresentation;
import dev.mobarena.fullmod.data.TargetCastRules;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static dev.mobarena.fullmod.server.MatchBotCombat.*;
import static org.junit.Assert.*;

public class MatchBotCombatReworkTest {
    private static JsonObject read(String path) throws IOException {
        try (var stream = MatchBotCombatReworkTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/" + path + ".json")) {
            assertNotNull(path, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject hero(String id) throws IOException {
        return read("professions/" + id);
    }

    private static JsonObject skill(String key) throws IOException {
        String[] parts = key.split("/");
        var skill = obj(obj(hero(parts[0]), "skills"), parts[1]);
        assertFalse(key, skill.isEmpty());
        return skill;
    }

    @Test public void allBuildsLearnThreeDistinctBasicSkillsAndUseValidCastRanges() throws IOException {
        var roster = obj(read("catalog/default"), "professions").keySet();
        assertEquals(52, roster.size());
        for (String id : roster) {
            var data = hero(id);
            assertArrayEquals(id, new int[]{0, 1, 2}, Arrays.stream(buildOrder(id)).sorted().toArray());
            assertArrayEquals(id, new int[]{0, 1, 2}, Arrays.stream(buildOrder(id, true)).sorted().toArray());
            if (obj(data, "skills").has("q")) assertTrue(id, MatchBotCombos.supports(id));
            int slots = 0;
            for (var row : obj(data, "skills").entrySet()) {
                var skill = row.getValue().getAsJsonObject();
                String trigger = str(skill, "trigger", "");
                if ("cast".equals(trigger)) slots |= 1 << (integer(skill, "slot", 0) - 1);
                if (!"cast".equals(trigger) && !"variant".equals(trigger)) continue;
                double distance = reach(skill, num(obj(data, "stats"), "attack_range", 0));
                String key = id + "/" + row.getKey();
                assertTrue(key, Double.isFinite(distance) && distance > minimumReach(skill));
                if (forwardEscape(key)) assertFalse(key, TargetCastRules.pointTarget(skill));
                if (aid(key) != Aid.NONE) {
                    String type = aid(key) == Aid.HEAL ? "heal" : "shield";
                    assertTrue(key, arr(skill, "effects").asList().stream().map(e -> e.getAsJsonObject())
                            .anyMatch(e -> type.equals(str(e, "type", ""))
                                    && ("ally".equals(str(e, "target", "")) || e.has("allyRadius"))
                                    || aid(key) == Aid.PROTECT && switch (str(e, "type", "")) {
                                        case "caravan_mount", "undying_pact", "bodyguard_bond" -> e.has("radius");
                                        default -> false;
                                    }));
                }
            }
            assertEquals(id, 15, slots);
        }
    }

    @Test public void forwardEscapesFaceAwayFromPursuersWhileRecoilsFaceThem() throws IOException {
        Vec3 from = new Vec3(12, 3, -4), pursuer = new Vec3(14, 7, 0);
        Vec3 toward = pursuer.subtract(from).multiply(1, 0, 1).normalize();
        for (String key : new String[]{"killer_rabbit/sneeze", "piglin_brute/stride", "pillager/quick_slide", "stray/snowshoe", "illusioner/e",
                "breeze/e", "creaking/e", "vex/q", "hoglin/e", "zoglin/e", "camel_husk/q", "zombie_horse/w"}) {
            assertTrue(key, movesCaster(skill(key)));
            assertEquals(key, -1, aimHeading(from, pursuer, Vec3.ZERO, forwardEscape(key)).dot(toward), 1e-6);
        }
        for (String key : new String[]{"wither_skeleton/sidestep", "spider/molt", "breeze/w", "parched/e"})
            assertEquals(key, 1, aimHeading(from, pursuer, Vec3.ZERO, forwardEscape(key)).dot(toward), 1e-6);
        assertTrue(SkillPresentation.selfCleanse(skill("piglin_brute/stride")));
    }

    @Test public void oneEchoEnablesPursueAndAnUnmarkedTargetStillAllowsAnOpeningChain() throws IOException {
        var pursue = skill("warden/pursue");
        assertFalse(markReady(pursue, 0));
        assertTrue(markReady(pursue, 1));
        assertEquals(7.5, reach(pursue, 3), .001);
        var chain = skill("zombified_piglin/drag");
        assertTrue(markReady(chain, 0));
        assertEquals(8.5, reach(chain, 3), .001);
        assertTrue(chainPriority(8.5, false) > 0);
        assertTrue(chainPriority(3, true) > chainPriority(3, false));
        assertEquals(2, buildOrder("zombified_piglin")[0]);
    }

    @Test public void travelAndSummonsDoNotInflateTheOpeningHit() throws IOException {
        assertEquals(16, reach(skill("pillager/curtain_salvo"), 7.5), .001);
        assertEquals(6.5, reach(skill("zombie/carrion"), 3), .001);
        assertEquals(14, reach(skill("wither/chorus_skull"), 8), .001);
        assertEquals(0, minimumReach(skill("magma_cube/spring")), .001);
        assertEquals(0, minimumReach(skill("slime/body_slam")), .001);
        assertEquals(17.9, reach(skill("skeleton_horse_rider/sentence"), 3.5), .001); // 14 charge + 3.9 fan
        assertEquals(13.2, reach(skill("hoglin/r"), 3), .001);
        assertEquals(9.5, reach(skill("illusioner/q"), 7.9), .001);
        assertEquals(8.8, reach(skill("endermite/e"), 1.9), .001);
        assertEquals(9.92, reach(skill("breeze/q"), 7), .001);
        assertEquals(6, reach(skill("camel_husk/q"), 3.35), .001);
        var dash = skill("zombie_horse/w");
        assertEquals("line", str(obj(dash, "travel"), "impact", ""));
        assertEquals(7.5, num(obj(dash, "travel"), "distance", 0), .001);
        assertEquals(.85, num(obj(dash, "area"), "radius", 0), .001);
        assertEquals(7.5, reach(dash, 3.1), .001); // Width may not extend the dash.
        assertEquals(7.5, reach(skill("camel_husk/r"), 3.35), .001);
        assertEquals(8.5, reach(skill("evoker/w"), 7.8), .001);
        assertEquals(7.5, reach(skill("vex/r"), 2.85), .001);
        assertEquals(7, reach(skill("endermite/r"), 2.55), .001);
    }

    @Test public void healersAndShieldsUseTheirOwnAllyReach() throws IOException {
        assertEquals(Aid.NONE, aid("elder_guardian/sanctum"));
        assertEquals(Aid.PROTECT, aid("drowned/shore"));
        assertEquals(3.5, aidRange(skill("drowned/shore"), 3.2), .001);
        assertEquals(Aid.NONE, aid("bee/dust"));
        assertEquals(Aid.PROTECT, aid("evoker/r"));
        assertEquals(7.5, aidRange(skill("evoker/r"), 10), .001);
        assertEquals(6.5, aidRange(skill("iron_golem/poppy"), 8), .001);
        assertEquals(4.5, aidRange(skill("camel_husk/w"), 8), .001);
        assertEquals(.4, aidThreshold("camel_husk/w", false), 0);
        assertEquals(.35, aidThreshold("evoker/r", true), 0);
        assertTrue(canHealSelf("evoker/r", skill("evoker/r")));
        assertEquals(Aid.PROTECT, aid("zombie_horse/r"));
        assertEquals(5, aidRange(skill("zombie_horse/r"), 3.4), .001);
        assertEquals(Aid.PROTECT, aid("slime/springboard"));
        assertEquals(Aid.NONE, aid("silverfish/sidetrack"));
        var silverfish = skill("silverfish/sidetrack");
        assertEquals(10, reach(silverfish, 2.4), .001);
        assertEquals(2, integer(obj(silverfish, "charges"), "max", 0));
        var pad = skill("slime/springboard");
        assertEquals(8, aidRange(pad, reach(pad, 2.8)), .001);
        groundHeal("witch/w", 8.5, 2.6, false);
        groundHeal("zombie_nautilus/w", 9, 2.75, false);
        groundHeal("zombie_villager/w", 8, 2.75, false);
        assertEquals(.35, aidThreshold("witch/r", true), 0);
        assertEquals(.35, aidThreshold("zombie_villager/r", true), 0);
        assertEquals(4, reach(skill("shulker/e"), 6.8), .001);
        assertEquals(4.5, reach(skill("camel_husk/w"), 3.35), .001);
        assertEquals(6, reach(skill("zombie_villager/e"), 6.75), .001);
    }

    private static void groundHeal(String key, double cast, double radius, boolean self) throws IOException {
        var heal = skill(key);
        assertEquals(key, Aid.HEAL, aid(key));
        assertTrue(key, TargetCastRules.groundPoint(heal));
        assertEquals(key, radius, num(obj(heal, "area"), "radius", 0), .001);
        assertEquals(key, cast, reach(heal, 7), .001);
        assertEquals(key, cast, aidRange(heal, reach(heal, 7)), .001);
        assertEquals(key, self, canHealSelf(key, heal));
    }

    @Test public void chargesMeetControlAndReachThresholdsAtEveryDifficulty() throws IOException {
        for (double prediction : new double[]{0, .4, .85}) {
            assertEquals(20, chargeTicks("silverfish/gnaw", skill("silverfish/gnaw"), 1, prediction));
            assertTrue(chargeTicks("mutant_zombie/lunge", skill("mutant_zombie/lunge"), 3, prediction) >= 13);
            assertTrue(chargeTicks("panda/roll", skill("panda/roll"), 2, prediction) >= 14);
            var rifle = skill("parched/q");
            assertTrue(chargeTicks("parched/q", rifle, 8.5, prediction) >= 9);
            assertTrue(chargeTicks("parched/q", rifle, 7, prediction) < 9);
            assertEquals(26, chargeTicks("parched/q", rifle, 16.5, prediction));
        }
        var progress = new JsonObject();
        progress.addProperty("startedTick", 1100L);
        progress.addProperty("endTick", 1100L + EngineClock.legacyTicksToEngine(26));
        long earliest = 1100L + EngineClock.legacyTicksToEngine(9);
        assertFalse(chargeReady(progress, earliest - 1, 9));
        assertTrue(chargeReady(progress, earliest, 9));
        assertEquals(16.5, reach(skill("parched/q"), 8.8), .001);
        assertEquals(19, reach(skill("parched/r"), 8.8), .001);
        assertEquals(3, integer(obj(skill("parched/r"), "recast"), "count", 0));
        assertTrue(affordable(skill("parched/r"), true, 0, 1));
    }

    @Test public void explosivesAreInstantAndUseSeparateProjectileAndImpactRanges() throws IOException {
        assertEquals(7.8, reach(skill("creeper/spark"), 2.8), .001);
        assertEquals(8.2, reach(skill("charged_creeper/spark"), 2.8), .001);
        assertEquals(4.4, reach(skill("charged_creeper/defuse"), 2.8), .001);
        assertEquals(4.6, reach(skill("charged_creeper/overload"), 2.8), .001);
        for (String id : new String[]{"creeper", "charged_creeper"})
            for (String slot : new String[]{"spark", "leap", "defuse", "overload"}) {
                var skill = skill(id + "/" + slot);
                assertFalse(TargetCastRules.heldCharge(skill));
                assertTrue(affordable(skill, false, 0, 100));
            }
        assertTrue(movesCaster(skill("creeper/leap")));
        assertTrue(movesCaster(skill("ender_dragon/glide")));
    }

    @Test public void dragonMarksBeforeLandingAndTakesOffToEscapeOrCloseTheGap() throws IOException {
        assertEquals(9.5, reach(skill("ender_dragon/breath"), 7.4), .001);
        assertEquals(5.2, reach(skill("ender_dragon/glide"), 7.4), .001);
        assertEquals(4.8, reach(skill("ender_dragon/perch_cataclysm"), 3.1), .001);
        assertEquals(0, dragonShiftPriority(false, false, 5, .8));
        assertTrue(dragonShiftPriority(false, true, 5, .8) > 0);
        assertEquals(0, dragonShiftPriority(false, true, 5, .25));
        assertEquals(0, dragonShiftPriority(true, false, 3, .8));
        assertTrue(dragonShiftPriority(true, false, 3, .25) > 0);
        assertTrue(dragonShiftPriority(true, false, 7, .8) > 0);
    }

    @Test public void mushroomsCoverSeparateApproachesAndDetonateOnlyOnPoisonedTargets() throws IOException {
        assertEquals(8.5, reach(skill("bogged/w"), 7.4), .001);
        assertEquals(8.5, reach(skill("bogged/e"), 7.4), .001);
        assertEquals(9.5, reach(skill("bogged/r"), 7.4), .001);
        assertFalse(canPlant(false, 19));
        assertTrue(canPlant(false, 20));
        assertFalse(canPlant(true, 50));
        assertTrue(canPlant(false, 50));
        assertEquals(0, MatchBotCombos.expungePriority(0, .1, 2));
        assertEquals(0, MatchBotCombos.expungePriority(3, .6, 2));
        assertTrue(MatchBotCombos.expungePriority(4, .6, 2) > 100);
        assertTrue(MatchBotCombos.expungePriority(2, .1, 2) > 0);
        assertTrue(MatchBotCombos.expungePriority(2, .6, 8.4) > 0);
        assertEquals(0, MatchBotCombos.expungePriority(4, .6, 8.6));
        assertTrue(TargetCastRules.pointTarget(skill("illusioner/r")));
        assertEquals(8.5, reach(skill("illusioner/r"), 7.9), .001);
        assertTrue(MatchBotCombos.priority("illusioner/r", 6, true, true, .7, .9, false)
                > MatchBotCombos.priority("illusioner/q", 6, true, true, .7, .9, false));
    }

    @Test public void supportsOpenWithAnAttackBeforePrioritizingTheLanePartner() {
        for (String id : new String[]{"camel_husk", "witch", "zombie_villager", "shulker", "drowned", "iron_golem"}) {
            int supportMax = buildOrder(id, true)[0];
            assertEquals(id, 0, openingSlot(id, supportMax));
            assertEquals(id, 0, buildOrder(id, false)[0]);
            assertEquals(id, id.equals("shulker") || id.equals("drowned") ? 2 : 1, supportMax);
        }
    }

    @Test public void meleeApproachesPutTheTargetsFeetInsideTheSelfCenteredControl() throws IOException {
        for (String key : new String[]{"creaking/w", "hoglin/w", "giant/w", "zoglin/w", "vindicator/e", "husk/e",
                "zombie_horse/r"}) {
            String id = key.split("/")[0];
            var radius = MatchBotCombos.contactRadius(id, obj(hero(id), "skills"));
            assertTrue(key, Double.isFinite(radius));
            assertEquals(key, num(obj(skill(key), "area"), "radius", 0), radius, 0);
        }
        assertTrue(Double.isInfinite(MatchBotCombos.contactRadius("witch", obj(hero("witch"), "skills"))));
    }

    @Test public void attachmentIsATargetedEngageAndOnlyTheEjectionIsAnEscape() throws IOException {
        var latch = skill("endermite/w");
        assertTrue(TargetCastRules.pointTarget(latch));
        assertTrue(movesCaster(latch));
        assertEquals(4.5, reach(latch, 2.55), .001);
        assertFalse(useEscape("endermite/w", false));
        assertTrue(useEscape("endermite/w", true));
        assertTrue(MatchBotCombos.priority("endermite/w", 2, true, true, .8, .7, false) > 0);
        for (String key : new String[]{"illusioner/w", "spider/molt"}) {
            var skill = skill(key);
            int window = integer(obj(skill, "recast"), "windowTicks", 0);
            assertTrue(movesCaster(skill));
            assertTrue(window >= 40);
            assertTrue(swapReady(false, 0, window, 6, 2.7));
            assertFalse(swapReady(true, EngineClock.legacyTicksToEngine(window - 5), window, 2, 2.7));
            assertFalse(swapReady(true, 1, window, 3, 2.7));
            assertTrue(swapReady(true, 1, window, 2, 2.7));
        }
    }

    @Test public void signatureReachAndBrewSelectionsAreSpecificToTheCurrentKit() throws IOException {
        assertEquals(4.8, reach(skill("panda/sneeze"), 3), .001);
        assertEquals(3.4, reach(skill("zombie/ironhide"), 3), .001);
        assertEquals(2.8, reach(skill("illusioner/w"), 7.9), .001);
        assertEquals(2.7, reach(skill("spider/molt"), 3), .001);
        assertEquals(0, MatchBotCombos.priority("camel_husk/w", 2, true, true, .4, .6, false));
        assertEquals(2.8, detonationRadius(skill("evoker/e")), .001);
        assertEquals(0, brewPriority(false, false, false, false, 12));
        assertEquals(0, brewPriority(false, false, false, true, 8));
        assertTrue(brewPriority(false, false, false, true, 3) > MatchBotCombos.OPENER);
        assertEquals(0, brewPriority(true, false, false, true, 3));
        assertTrue(brewPriority(true, false, true, true, 6) > 100);
        assertEquals(0, brewPriority(false, true, true, true, 6));
        assertTrue(brewPriority(false, true, false, true, 6) > 0);
        groundHeal("bee/flower", 11, 3.4, false);
    }

    @Test public void activeRecastsRemainAvailableEvenIfTheFirstCastEmptiedTheResourceBar() throws IOException {
        int paid = 0;
        for (String key : new String[]{"magma_cube/spring", "breeze/e", "endermite/q", "zoglin/e"}) {
            var skill = skill(key);
            assertTrue(key, integer(obj(skill, "recast"), "count", 0) >= 2);
            assertTrue(key, affordable(skill, true, 0, 1));
            if (num(skill, "cost", 0) > 0) {
                assertFalse(key, affordable(skill, false, 0, 1));
                paid++;
            }
        }
        assertTrue(paid > 0);
    }

    @Test public void onlyObservableBonusesCanBeConsideredBeforeCasting() throws IOException {
        for (String key : new String[]{"creaking/q", "husk/q", "camel_husk/e", "vindicator/q"}) {
            var effects = arr(skill(key), "effects");
            assertTrue(key, effects.asList().stream().anyMatch(row ->
                    MatchBotCombos.observable(obj(row.getAsJsonObject(), "condition"))));
            int basic = MatchBotCombos.priority(key, 3, true, true, .9, .9, false);
            assertTrue(key, basic < MatchBotCombos.priority(key, 3, true, true, .9, .9, true));
        }
        for (var row : arr(skill("breeze/q"), "effects"))
            assertFalse(MatchBotCombos.observable(obj(row.getAsJsonObject(), "condition")));
        assertEquals(0, MatchBotCombos.priority("parched/e", 8.5, true, true, .8, .7, false));
        assertTrue(MatchBotCombos.priority("parched/q", 8.5, true, true, .8, .7, true) > MatchBotCombos.OPENER);
    }

    @Test public void openingActionsUseCurrentKitsAndEmergencyDefense() {
        assertEquals(0, buildOrder("zombie_nautilus", true)[0]);
        assertFalse(MatchBotCombos.primesWithBasic("bogged"));
        assertTrue(MatchBotCombos.primesWithBasic("husk"));
        assertTrue(MatchBotCombos.quickFollow("vex", 1));
        assertTrue(MatchBotCombos.priority("vex/w", 3, true, true, .9, .9, false)
                < MatchBotCombos.priority("vex/e", 3, true, true, .9, .9, true));
        assertTrue(MatchBotCombos.priority("zombie_nautilus/q", 7, true, true, .9, .8, false)
                > MatchBotCombos.priority("zombie_nautilus/w", 7, true, true, .9, .8, false));
        assertTrue(MatchBotCombos.priority("parched/e", 2, true, true, .4, .8, false) > MatchBotCombos.OPENER);
        assertEquals(0, MatchBotCombos.priority("bogged/e", 2, true, false, .4, .8, false));
    }

    @Test public void holdTheFinisherAndReservePureAidEvenIfTheEnemyIsInRange() {
        for (String key : new String[]{"vindicator/r", "endermite/r"}) {
            assertEquals(0, MatchBotCombos.priority(key, 3, true, true, .7, 1, false));
            assertTrue(MatchBotCombos.priority(key, 3, true, true, .7, .24, false) > 100);
        }
        assertTrue(MatchBotCombos.priority("vex/r", 3, true, true, .7, .24, false) > 100);
        assertEquals(0, MatchBotCombos.priority("vex/r", 3, true, false, .7, .24, false));
        for (String key : new String[]{"witch/w", "shulker/e", "illusioner/w"})
            assertEquals(key, 0, MatchBotCombos.priority(key, 3, true, true, .7, .7, false));
        assertEquals(0, MatchBotCombos.priority("zombie_villager/w", 3, true, true, .4, .15, false));
    }
}
