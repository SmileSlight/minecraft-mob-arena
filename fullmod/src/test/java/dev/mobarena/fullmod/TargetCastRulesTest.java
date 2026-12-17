package dev.mobarena.fullmod;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.CaveSpiderBite;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.TargetCastRules;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class TargetCastRulesTest {
    private static final Map<String, Double> LANDINGS = Map.of(
            "bee/wingbeat", 3.2, "killer_rabbit/roll", 3.8, "magma_cube/spring", 7.15,
            "spider/pounce", 3.8, "wither_skeleton/scabbard", 4.2, "zoglin/e", 5.0);

    private static JsonObject skill(String hero, String id) throws IOException {
        String path = "/data/mobarena/mobarena/professions/" + hero + ".json";
        try (var stream = TargetCastRulesTest.class.getResourceAsStream(path)) {
            assertNotNull(path, stream);
            var reader = new InputStreamReader(stream, StandardCharsets.UTF_8);
            return JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("skills").getAsJsonObject(id);
        }
    }

    @Test public void onlyFixedCircularJumpsInTheCatalogSwitchToCursorPlacement() throws IOException {
        var actual = new HashMap<String, Double>();
        try (var stream = getClass().getResourceAsStream("/data/mobarena/mobarena/catalog/default.json")) {
            assertNotNull(stream);
            var root = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            for (var hero : root.getAsJsonObject("professions").entrySet()) {
                for (var row : hero.getValue().getAsJsonObject().getAsJsonObject("skills").entrySet()) {
                    var skill = row.getValue().getAsJsonObject();
                    if (TargetCastRules.cursorLanding(skill)) {
                        assertFalse(TargetCastRules.groundPoint(skill));
                        assertFalse(TargetCastRules.pointTarget(skill));
                        actual.put(hero.getKey() + "/" + row.getKey(), TargetCastRules.landingDistance(skill));
                    }
                }
            }
        }
        // This also excludes the bite cone, takeoff zones, charges, lock-ons, missiles and ordinary ground picks.
        assertEquals(LANDINGS.keySet(), actual.keySet());
        LANDINGS.forEach((id, range) -> assertEquals(id, range, actual.get(id), 1e-8));
        assertTrue(TargetCastRules.groundPoint(skill("phantom", "dive")));
        assertTrue(TargetCastRules.groundPoint(skill("slime", "body_slam")));
        assertNull(TargetCastRules.landingPoint(skill("cave_spider", "pinch"), Vec3.ZERO, Vec3.ZERO));
    }

    @Test public void cursorLandingsRespectNearbyPicksAndOnlyClampBeyondPlanarReach() throws IOException {
        Vec3 feet = new Vec3(15, 68.5, -8);
        for (var row : LANDINGS.entrySet()) {
            var key = row.getKey().split("/");
            var jump = skill(key[0], key[1]);
            assertTrue(row.getKey(), TargetCastRules.cursorLanding(jump));
            assertEquals(feet, TargetCastRules.landingPoint(jump, feet, feet.add(0, 20, 0)));
            assertEquals(feet.add(-.125, 0, .25), TargetCastRules.landingPoint(jump, feet, feet.add(-.125, -40, .25)));
            assertEquals(feet.add(2, 0, 0), TargetCastRules.landingPoint(jump, feet, feet.add(2, 0, 0)));
            var far = TargetCastRules.landingPoint(jump, feet, feet.add(-30, 50, 40));
            var expected = feet.add(-.6 * row.getValue(), 0, .8 * row.getValue());
            assertEquals(row.getKey(), 0, expected.distanceTo(far), 1e-8);
        }
    }

    @Test public void firstPersonLooksTowardTheFeetPlaneOrTheRangeLimit() throws IOException {
        Vec3 feet = new Vec3(-4, 10, 5), eyes = feet.add(0, 1.5, 0);
        for (var row : LANDINGS.entrySet()) {
            var key = row.getKey().split("/");
            var jump = skill(key[0], key[1]);
            assertEquals(feet, TargetCastRules.landingRay(jump, feet, eyes, new Vec3(0, -1, 0)));
            var close = TargetCastRules.landingRay(jump, feet, eyes, new Vec3(0, -.6, -.8));
            assertEquals(0, feet.add(0, 0, -2).distanceTo(close), 1e-8);
            for (double y : new double[]{-.05, 0, .5}) {
                var far = TargetCastRules.landingRay(jump, feet, eyes, new Vec3(1, y, 0).normalize());
                assertEquals(row.getKey(), 0, feet.add(row.getValue(), 0, 0).distanceTo(far), 1e-8);
            }
        }
    }

    @Test public void badCursorAndRayInputsDoNotTurnIntoFullRangeJumps() throws IOException {
        var jump = skill("magma_cube", "spring");
        Vec3 feet = Vec3.ZERO, eyes = new Vec3(0, 1.625, 0), look = new Vec3(1, 0, 0);
        for (Vec3 bad : new Vec3[]{null, new Vec3(Double.NaN, 0, 0), new Vec3(0, Double.POSITIVE_INFINITY, 0),
                new Vec3(0, 0, Double.NEGATIVE_INFINITY), new Vec3(-30_000_001, 0, 0)}) {
            assertNull(TargetCastRules.landingPoint(jump, feet, bad));
            assertNull(TargetCastRules.landingPoint(jump, bad, feet));
            assertNull(TargetCastRules.landingRay(jump, feet, bad, look));
            assertNull(TargetCastRules.landingRay(jump, feet, eyes, bad));
        }
        assertNull(TargetCastRules.landingRay(jump, feet, eyes, Vec3.ZERO));
        assertNull(TargetCastRules.landingPoint(null, feet, feet));
    }

    @Test public void onlyNondirectionalSelfEffectsFireOnPress() throws IOException {
        assertTrue(TargetCastRules.instantSelf(skill("blaze", "stoke")));
        assertTrue(TargetCastRules.instantSelf(skill("ghast", "updraft")));
        assertFalse(TargetCastRules.instantSelf(skill("piglin_brute", "stride")));
        assertFalse(TargetCastRules.instantSelf(skill("phantom", "climb")));
        assertFalse(TargetCastRules.instantSelf(skill("wither_skeleton", "sidestep")));
        assertFalse(TargetCastRules.instantSelf(skill("stray", "iceblind")));
        assertFalse(TargetCastRules.instantSelf(skill("ghast", "tear")));
    }

    @Test public void takeoffEffectsDoNotRedirectEscapeOrLockOntoVictims() throws IOException {
        var kick = skill("killer_rabbit", "sneeze");
        assertTrue(TargetCastRules.freeTakeoff(kick));
        assertFalse(TargetCastRules.pointTarget(kick));
        assertFalse(TargetCastRules.groundPoint(kick));
        assertEquals(0, TargetCastRules.landingDistance(kick), 0);
        assertTrue(TargetCastRules.freeTakeoff(skill("spider_jockey", "draw")));
        assertFalse(TargetCastRules.freeTakeoff(skill("drowned", "riptide")));
        assertEquals(3.8, TargetCastRules.landingDistance(skill("killer_rabbit", "roll")), 1e-8);
        assertEquals(7.15, TargetCastRules.landingDistance(skill("magma_cube", "spring")), 1e-8);
        assertEquals(0, TargetCastRules.landingDistance(skill("slime", "body_slam")), 0);
    }

    @Test public void biteConeStartsAfterThePounceAndCanMoveBackIntoContact() throws IOException {
        var bite = skill("cave_spider", "pinch");
        var area = bite.getAsJsonObject("area");
        double distance = TargetCastRules.landingDistance(bite);
        assertEquals(2.5, distance, 0);
        Vec3 forward = new Vec3(0, 0, 1), landing = forward.scale(distance);
        assertTrue(PlanarGeometry.inside(area, landing, landing, forward, forward.scale(5.89), 0));
        assertFalse(PlanarGeometry.inside(area, landing, landing, forward, forward.scale(5.91), 0));
        assertFalse(PlanarGeometry.inside(area, landing, landing, forward, forward, 0));
        assertEquals(0, CaveSpiderBite.limit(Vec3.ZERO, forward, distance, forward, .65), 0);
        assertTrue(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, forward, forward, 0));
    }

    @Test public void marksGatePursuitButDoNotGateSonicOrTheFirstGrudge() throws IOException {
        var pursue = skill("warden", "pursue");
        assertTrue(TargetCastRules.pointTarget(pursue));
        assertEquals(1, pursue.getAsJsonObject("condition").get("value").getAsInt());
        var sonic = skill("warden", "sonic");
        assertFalse(TargetCastRules.pointTarget(sonic));
        assertFalse(sonic.has("requireInitialTarget") && sonic.get("requireInitialTarget").getAsBoolean());
        assertEquals("ignore", sonic.getAsJsonObject("area").get("occlusion").getAsString());
        var drag = skill("zombified_piglin", "drag");
        assertTrue(TargetCastRules.pointTarget(drag));
        assertFalse(drag.has("condition"));
    }

    @Test public void filledIceFieldKeepsItsAimPointWhileHollowRingsUseTheirBand() throws IOException {
        var ice = skill("stray", "thaw");
        assertTrue(TargetCastRules.groundPoint(ice));
        var area = ice.getAsJsonObject("area");
        assertEquals(0, TargetCastRules.groundAimOffset(area), 0);
        area.addProperty("shape", "ring");
        area.addProperty("innerRadius", 0);
        assertEquals(0, TargetCastRules.groundAimOffset(area), 0);
        area.addProperty("innerRadius", 2);
        assertEquals(3, TargetCastRules.groundAimOffset(area), 0);
        area.addProperty("centerRadius", 1);
        assertEquals(0, TargetCastRules.groundAimOffset(area), 0);
    }

    @Test public void salvoUsesMissileReachIndependentlyOfItsOpeningKnockback() throws IOException {
        var salvo = skill("ghast", "salvo");
        assertEquals(3, salvo.getAsJsonObject("area").get("radius").getAsDouble(), 0);
        assertEquals(24, salvo.getAsJsonArray("effects").asList().stream()
                .mapToDouble(effect -> TargetCastRules.missileRange(effect.getAsJsonObject())).max().orElseThrow(), 0);
        assertEquals(10, TargetCastRules.missileRange(skill("ghast", "tear").getAsJsonArray("effects").get(0).getAsJsonObject()), 0);
    }
}
