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
    private static final String[] ROSTER = """
            bee blaze cave_spider charged_creeper creeper drowned elder_guardian ender_dragon enderman ghast
            guardian iron_golem killer_rabbit magma_cube mutant_zombie panda phantom piglin piglin_brute pillager
            ravager silverfish skeleton skeleton_horse_rider slime spider spider_jockey stray warden wither
            wither_skeleton zombie zombified_piglin
            """.strip().split("\\s+");

    private static JsonObject hero(String id) throws IOException {
        try (var stream = MatchBotCombatReworkTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/professions/" + id + ".json")) {
            assertNotNull(id, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject skill(String key) throws IOException {
        String[] parts = key.split("/");
        var skill = obj(obj(hero(parts[0]), "skills"), parts[1]);
        assertFalse(key, skill.isEmpty());
        return skill;
    }

    @Test public void allBuildsLearnThreeDistinctBasicSkillsAndUseValidCastRanges() throws IOException {
        assertEquals(33, Arrays.stream(ROSTER).distinct().count());
        for (String id : ROSTER) {
            var data = hero(id);
            assertArrayEquals(id, new int[]{0, 1, 2}, Arrays.stream(buildOrder(id)).sorted().toArray());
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
        for (String key : new String[]{"killer_rabbit/sneeze", "piglin_brute/stride", "pillager/quick_slide"}) {
            assertTrue(key, movesCaster(skill(key)));
            assertEquals(key, -1, aimHeading(from, pursuer, Vec3.ZERO, forwardEscape(key)).dot(toward), 1e-6);
        }
        for (String key : new String[]{"wither_skeleton/sidestep", "spider/molt"})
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
        assertEquals(4.15, minimumReach(skill("magma_cube/spring")), .001);
        assertEquals(0, minimumReach(skill("slime/body_slam")), .001);
        assertEquals(14, reach(skill("skeleton_horse_rider/sentence"), 3.5), .001);
    }

    @Test public void healersAndShieldsUseTheirOwnAllyReach() throws IOException {
        assertEquals(Aid.HEAL, aid("elder_guardian/sanctum"));
        assertEquals(Aid.HEAL, aid("drowned/shore"));
        assertEquals(Aid.PROTECT, aid("slime/springboard"));
        assertEquals(Aid.PROTECT, aid("silverfish/sidetrack"));
        var silverfish = skill("silverfish/sidetrack");
        assertEquals(12, reach(silverfish, 2.4), .001);
        assertEquals(5.5, aidRange(silverfish, reach(silverfish, 2.4)), .001);
        var pad = skill("slime/springboard");
        assertEquals(8, aidRange(pad, reach(pad, 2.8)), .001);
    }

    @Test public void chargesMeetControlAndReachThresholdsAtEveryDifficulty() throws IOException {
        for (double prediction : new double[]{0, .4, .85}) {
            assertEquals(20, chargeTicks("silverfish/gnaw", skill("silverfish/gnaw"), 1, prediction));
            assertTrue(chargeTicks("mutant_zombie/lunge", skill("mutant_zombie/lunge"), 3, prediction) >= 13);
            assertTrue(chargeTicks("panda/roll", skill("panda/roll"), 2, prediction) >= 14);
            assertEquals(25, chargeTicks("creeper/spark", skill("creeper/spark"), 3.45, prediction));
        }
        assertEquals(3.45, reach(skill("creeper/spark"), 2.8), .001);
        assertEquals(2.6, reach(skill("charged_creeper/spark"), 2.8), .001);
        assertFalse(fuseReady(skill("creeper/defuse"), 64));
        assertTrue(fuseReady(skill("creeper/defuse"), 65));
        assertFalse(fuseReady(skill("charged_creeper/defuse"), 59));
        assertTrue(fuseReady(skill("charged_creeper/defuse"), 60));
    }
}
