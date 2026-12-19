package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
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
                                    && ("ally".equals(str(e, "target", "")) || e.has("allyRadius"))));
                }
            }
            assertEquals(id, 15, slots);
        }
    }

    @Test public void forwardEscapesFaceAwayFromPursuersWhileRecoilsFaceThem() throws IOException {
        Vec3 from = new Vec3(12, 3, -4), pursuer = new Vec3(14, 7, 0);
        Vec3 toward = pursuer.subtract(from).multiply(1, 0, 1).normalize();
        for (String key : new String[]{"killer_rabbit/sneeze", "piglin_brute/stride", "pillager/quick_slide",
                "endermite/w", "breeze/e", "creaking/e", "vex/q", "hoglin/e", "zoglin/e", "camel_husk/q", "zombie_horse/w"}) {
            assertTrue(key, movesCaster(skill(key)));
            assertEquals(key, -1, aimHeading(from, pursuer, Vec3.ZERO, forwardEscape(key)).dot(toward), 1e-6);
        }
        for (String key : new String[]{"wither_skeleton/sidestep", "spider/molt", "breeze/w", "illusioner/e"})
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
        assertEquals(14, reach(skill("skeleton_horse_rider/sentence"), 3.5), .001);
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
        assertEquals(Aid.HEAL, aid("elder_guardian/sanctum"));
        assertEquals(Aid.HEAL, aid("drowned/shore"));
        assertEquals(Aid.PROTECT, aid("slime/springboard"));
        assertEquals(Aid.PROTECT, aid("silverfish/sidetrack"));
        var silverfish = skill("silverfish/sidetrack");
        assertEquals(10, reach(silverfish, 2.4), .001);
        assertEquals(5.5, aidRange(silverfish, reach(silverfish, 2.4)), .001);
        var pad = skill("slime/springboard");
        assertEquals(8, aidRange(pad, reach(pad, 2.8)), .001);
        groundHeal("witch/w", 8.5, 2.5, true);
        groundHeal("zombie_nautilus/w", 9, 2.75, false);
        groundHeal("zombie_villager/w", 8, 2.75, false);
        assertEquals(.35, aidThreshold("witch/r", true), 0);
        assertEquals(.35, aidThreshold("zombie_villager/r", true), 0);
        assertEquals(4, reach(skill("shulker/e"), 6.8), .001);
        assertEquals(4.6, reach(skill("camel_husk/w"), 3.35), .001);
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
            assertEquals(25, chargeTicks("creeper/spark", skill("creeper/spark"), 4.2, prediction));
        }
        assertEquals(4.2, reach(skill("creeper/spark"), 2.8), .001);
        assertEquals(2.6, reach(skill("charged_creeper/spark"), 2.8), .001);
        assertFalse(fuseReady(skill("creeper/defuse"), 64));
        assertTrue(fuseReady(skill("creeper/defuse"), 65));
        assertFalse(fuseReady(skill("charged_creeper/defuse"), 59));
        assertTrue(fuseReady(skill("charged_creeper/defuse"), 60));
    }

    @Test public void supportsOpenWithAnAttackBeforePrioritizingTheLanePartner() {
        for (String id : new String[]{"camel_husk", "witch", "zombie_nautilus", "zombie_villager", "shulker"}) {
            int supportMax = buildOrder(id, true)[0];
            assertEquals(id, 0, openingSlot(id, supportMax));
            assertEquals(id, 0, buildOrder(id, false)[0]);
            assertEquals(id, id.equals("shulker") ? 2 : 1, supportMax);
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

    @Test public void controllersSetUpTheHitThenTakeThePrimedBonusBeforeOtherActions() throws IOException {
        for (String pair : new String[]{"creaking/w q", "zoglin/w q", "hoglin/w q", "giant/w q", "vex/q r", "vex/w e",
                "shulker/q w", "illusioner/e q", "endermite/e q", "zombie_villager/q r", "camel_husk/q e",
                "zombie_horse/w q", "parched/w q"}) {
            var keys = pair.split(" ");
            var id = keys[0].split("/")[0];
            var follow = id + "/" + keys[1];
            assertTrue(pair, MatchBotCombos.quickFollow(id, integer(skill(keys[0]), "slot", 0) - 1));
            int opener = MatchBotCombos.priority(keys[0], 3.6, true, true, .9, .9, false);
            assertTrue(pair, opener > MatchBotCombos.priority(follow, 3, true, true, .9, .9, false));
            assertTrue(pair, opener < MatchBotCombos.priority(follow, 3, true, true, .9, .9, true));
        }
    }

    @Test public void attackOpenersYieldToPrimedHitsAndEmergencyDefense() {
        for (String id : new String[]{"bogged", "breeze", "evoker", "husk", "vindicator", "zombie_nautilus"}) {
            assertTrue(id, MatchBotCombos.primesWithBasic(id));
            assertTrue(id, MatchBotCombos.priority(id + "/q", 3, true, true, .8, .7, false) < MatchBotCombos.OPENER);
            assertTrue(id, MatchBotCombos.priority(id + "/q", 3, true, true, .8, .7, true) > MatchBotCombos.OPENER);
        }
        assertTrue(MatchBotCombos.priority("bogged/e", 2, true, true, .4, .8, false) > MatchBotCombos.OPENER);
        assertEquals(0, MatchBotCombos.priority("bogged/e", 2, true, false, .4, .8, false));
    }

    @Test public void holdTheFinisherAndReservePureAidEvenIfTheEnemyIsInRange() {
        for (String key : new String[]{"vindicator/r", "endermite/r"}) {
            assertEquals(0, MatchBotCombos.priority(key, 3, true, true, .7, 1, false));
            assertTrue(MatchBotCombos.priority(key, 3, true, true, .7, .24, false) > 100);
        }
        assertEquals(0, MatchBotCombos.priority("vex/r", 3, true, true, .7, .24, false));
        for (String key : new String[]{"witch/w", "shulker/e", "illusioner/w"})
            assertEquals(key, 0, MatchBotCombos.priority(key, 3, true, true, .7, .7, false));
        assertEquals(0, MatchBotCombos.priority("zombie_villager/w", 3, true, true, .4, .15, false));
    }
}
