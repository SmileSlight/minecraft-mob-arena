package dev.mobarena.fullmod.movement;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.match.MatchMap;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;
import static org.junit.Assert.*;

public final class ArenaLandingTest {
    private static final MatchMap RIFT = new MatchMap(128, 180, -192, "rift");
    private static final MatchMap ABYSS = new MatchMap(-512, 200, 256, "abyss");

    /** Choose a real wall by thickness. The new rift moved the old jungle landmarks. */
    private static Vec3 beforeWall(int thickness) {
        for (int z = -MatchMap.HALF + 1; z < MatchMap.HALF; z++) {
            for (int x = -MatchMap.HALF + 1; x + thickness + 1 < MatchMap.HALF; x++) {
                Vec3 from = RIFT.at(x, z);
                if (!RIFT.inside(from) || RIFT.wall(from) || RIFT.wall(from.add(0, 0, 1))) continue;
                int width = 0;
                while (width <= thickness && RIFT.wall(from.add(width + 1, 0, 0))) width++;
                if (width == thickness && RIFT.inside(from.add(width + 1, 0, 0))
                        && !RIFT.wall(from.add(width + 2, 0, 0))) return from;
            }
        }
        throw new AssertionError("Missing rift wall of width " + thickness);
    }

    private static Vec3 east(MatchMap map, Vec3 from, double distance) {
        assertTrue(ArenaLanding.clear(map, from, .3));
        Vec3 result = ArenaLanding.find(map, from, from.add(42, 100, 0), distance, .3, p -> true, p -> true);
        if (result != null) {
            assertEquals(map.groundY(), result.y, .01);
            assertEquals(from.z, result.z, 1e-6);
            assertTrue(ArenaLanding.clear(map,result,.3));
        }
        return result;
    }

    @Test public void realThickWallsCanBeCrossedToGroundBehindThem() {
        Vec3 four = beforeWall(4), three = beforeWall(3), six = beforeWall(6);
        assertEquals(5, east(RIFT, four, 5).x - four.x, .001);
        assertEquals(4.2, east(RIFT, three, 4.2).x - three.x, .001);
        assertEquals(7, east(RIFT, six, 7).x - six.x, .001);
        assertEquals(5, east(ABYSS, ABYSS.at(16,-35), 5).x - ABYSS.at(16,-35).x, .001);
        assertEquals(4.2, east(ABYSS, ABYSS.at(-2,16), 4.2).x - ABYSS.at(-2,16).x, .001);
    }

    @Test public void destinationPastTheMidpointClearsTheFarFaceWithTheWholeBody() {
        Vec3 six = beforeWall(6), five = beforeWall(5);
        assertEquals(6.9, east(RIFT, six, 5).x - six.x, .11);
        assertEquals(5.9, east(RIFT, five, 4.2).x - five.x, .11);
        assertNull(east(RIFT, beforeWall(10), 5));
    }

    @Test public void rimAndBridgeNeverYieldAHiddenLandingBeyondTheBoundary() {
        assertNull(east(ABYSS, ABYSS.at(11,11), 10));
        int edge = MatchMap.HALF - 1;
        while (edge > 0 && !ArenaLanding.clear(RIFT, RIFT.at(edge, 0), .3)) edge--;
        assertTrue(edge > 0);
        assertNull(east(RIFT, RIFT.at(edge, 0), 13));
        Vec3 from = beforeWall(4);
        assertNull(ArenaLanding.find(RIFT,from,from.add(5,0,0),5,.3, p -> p.x < from.x + 3, p -> true));
    }

    @Test public void nearSideFallbackAndShortCastsRetainTheirIntendedDirection() {
        Vec3 from = RIFT.at(-1,1), east = from.add(5,0,0);
        var result = ArenaLanding.find(RIFT,from,east,5,.3,p -> true,p -> p.x < from.x + 3);
        assertNotNull(result);
        assertTrue(result.x > from.x + 2.7 && result.x < from.x + 3);
        var close = ArenaLanding.find(RIFT,from,from.add(.25,50,0),8,.3,p -> true,p -> true);
        assertEquals(from.x + .25, close.x, 1e-6);
        assertEquals(RIFT.groundY(), close.y, .01);
        assertNull(ArenaLanding.find(RIFT,from,null,8,.3,p -> true,p -> true));
        assertNull(ArenaLanding.find(RIFT,from,from.add(Double.NaN,0,0),8,.3,p -> true,p -> true));
    }

    @Test public void rearStrikeMovesToFlankAtACliffAndNeverIgnoresARejectedRoute() {
        Vec3 target = beforeWall(4), forward = new Vec3(-1, 0, 0);
        assertTrue(RIFT.wall(target.add(1.5, 0, 0)));
        var fallback = ArenaLanding.rearPoint(RIFT, target, forward, .3, p -> true);
        assertNotNull(fallback);
        assertTrue(ArenaLanding.clear(RIFT, fallback, .3));
        assertTrue(fallback.distanceTo(target) > .74 && fallback.distanceTo(target) <= 1.501);
        assertNull(ArenaLanding.rearPoint(RIFT, target, forward, .3, p -> false));
    }

    @Test public void openGroundAtTheEdgeNeverCreatesExtraRangeOrAnAccidentalSelfBlink() {
        Vec3 from = RIFT.at(0,0);
        Vec3 requested = from.add(-20, 90, 20);
        Vec3 end = ArenaLanding.find(RIFT, from, requested, 5, .3, p -> true, p -> true);
        assertNotNull(end);
        assertEquals(5, end.subtract(from).horizontalDistance(), 1e-8);
        assertNull(ArenaLanding.find(RIFT, from, requested, 5, .3, p -> p.distanceTo(from) < .2, p -> true));
        assertNull(ArenaLanding.find(RIFT, from, requested, 5, .3, p -> true, p -> false));
    }

    private static JsonObject skill(String hero, String id) throws IOException {
        String path = "/data/mobarena/mobarena/professions/" + hero + ".json";
        try (var stream = ArenaLandingTest.class.getResourceAsStream(path)) {
            assertNotNull(path, stream);
            var skills = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("skills");
            assertTrue(hero + "/" + id, skills.has(id));
            return skills.getAsJsonObject(id);
        }
    }

    @Test public void groundMovementIsIndependentOfLocksAndOrdinaryCharges() throws IOException {
        assertTrue(TargetCastRules.groundVault(skill("phantom","dive")));
        assertTrue(TargetCastRules.groundVault(skill("slime","body_slam")));
        assertTrue(TargetCastRules.groundVault(skill("slime","quiver")));
        assertTrue(TargetCastRules.groundVault(skill("camel_husk","r")));
        assertTrue(TargetCastRules.groundVault(skill("mutant_zombie","carrion")));
        assertTrue(TargetCastRules.cursorLanding(skill("magma_cube","spring")));
        assertTrue(TargetCastRules.directionOnlyMove(skill("enderman","afterimage")));
        assertFalse(TargetCastRules.directionOnlyMove(skill("enderman","return_image")));
        assertTrue(TargetCastRules.directionOnlyMove(skill("killer_rabbit","sneeze")));
        assertFalse(TargetCastRules.directionOnlyMove(skill("enderman","ambush")));
        assertFalse(TargetCastRules.directionOnlyMove(skill("endermite","r")));
        for (var skill : new JsonObject[]{skill("panda","roll"), skill("drowned","riptide"),
                skill("skeleton_horse_rider","sentence"), skill("breeze","e"), skill("hoglin","e")}) {
            assertFalse(TargetCastRules.cursorLanding(skill));
            assertFalse(TargetCastRules.groundVault(skill));
            assertFalse(TargetCastRules.freeTakeoff(skill));
        }
    }
}
