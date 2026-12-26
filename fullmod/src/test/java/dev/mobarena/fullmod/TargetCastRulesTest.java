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
            "killer_rabbit/roll", 3.8,
            "spider/pounce", 5.6, "wither_skeleton/scabbard", 5.25);

    private static JsonObject skill(String hero, String id) throws IOException {
        String path = "/data/mobarena/mobarena/professions/" + hero + ".json";
        try (var stream = TargetCastRulesTest.class.getResourceAsStream(path)) {
            assertNotNull(path, stream);
            var reader = new InputStreamReader(stream, StandardCharsets.UTF_8);
            var skill = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("skills").getAsJsonObject(id);
            assertNotNull(hero + "/" + id, skill);
            return skill;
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
        assertFalse(TargetCastRules.cursorLanding(skill("bee", "wingbeat")));
        assertFalse(TargetCastRules.cursorLanding(skill("zoglin", "e")));
    }

    @Test public void cursorLandingsRespectNearbyPicksAndOnlyClampBeyondPlanarReach() throws IOException {
        Vec3 feet = new Vec3(15, 68.5, -8);
        for (var row : LANDINGS.entrySet()) {
            var key = row.getKey().split("/");
            var jump = skill(key[0], key[1]);
            assertTrue(row.getKey(), TargetCastRules.cursorLanding(jump));
            var area = jump.getAsJsonObject("area");
            if (area.has("range")) assertEquals(row.getKey(), row.getValue(), area.get("range").getAsDouble(), 1e-8);
            // Spring briefly settles before its hit at tick nine. The other jumps hit on arrival.
            int landingTick = jump.getAsJsonObject("travel").get("ticks").getAsInt();
            int delay = area.get("delay").getAsInt();
            assertEquals(row.getKey(), landingTick + (row.getKey().equals("magma_cube/spring") ? 1 : 0), delay);
            assertTrue(row.getKey(), area.get("duration").getAsInt() > delay);
            assertEquals(feet, TargetCastRules.landingPoint(jump, feet, feet.add(0, 20, 0)));
            assertEquals(feet.add(-.125, 0, .25), TargetCastRules.landingPoint(jump, feet, feet.add(-.125, -40, .25)));
            assertEquals(feet.add(2, 0, 0), TargetCastRules.landingPoint(jump, feet, feet.add(2, 0, 0)));
            for (double distance : new double[]{row.getValue() - .01, row.getValue(), row.getValue() + .01}) {
                var landing = TargetCastRules.landingPoint(jump, feet, feet.add(distance, 0, 0));
                assertEquals(row.getKey(), Math.min(row.getValue(), distance), landing.x - feet.x, 1e-8);
            }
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
        var jump = skill("spider", "pounce");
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
        assertTrue(TargetCastRules.instantSelf(skill("vex", "w")));
        assertTrue(TargetCastRules.previewSelf(skill("blaze", "stoke")));
        assertFalse(TargetCastRules.instantSelf(skill("ghast", "updraft")));
        assertTrue(TargetCastRules.directionalCursor(skill("panda", "sneeze")));
        for (var value : new String[][]{{"zombie", "ironhide"}, {"camel_husk", "w"},
                {"silverfish", "sidetrack"}, {"iron_golem", "poppy"}}) {
            var pulse = skill(value[0], value[1]);
            assertFalse(TargetCastRules.instantSelf(pulse));
            assertTrue(TargetCastRules.previewSelf(pulse));
            assertFalse(TargetCastRules.directionalCursor(pulse));
            assertFalse(TargetCastRules.pointTarget(pulse));
        }
        assertFalse(TargetCastRules.instantSelf(skill("piglin_brute", "stride")));
        assertFalse(TargetCastRules.instantSelf(skill("phantom", "climb")));
        assertFalse(TargetCastRules.instantSelf(skill("wither_skeleton", "sidestep")));
        assertFalse(TargetCastRules.instantSelf(skill("stray", "pierce_lance")));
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
        var spring = skill("magma_cube", "spring");
        assertTrue(spring.has("charge"));
        assertEquals("magma_slingshot", spring.getAsJsonArray("effects").get(0).getAsJsonObject().get("type").getAsString());
        assertEquals(0, TargetCastRules.landingDistance(skill("slime", "body_slam")), 0);
    }

    @Test public void biteConeStartsAfterThePounceAndCanMoveBackIntoContact() throws IOException {
        var bite = skill("cave_spider", "pinch");
        var area = bite.getAsJsonObject("area");
        // Cave Spider Q is stationary Twin Fang in 0.24.0; CaveSpiderBite.limit still guards short-stop geometry.
        assertEquals(0.0, TargetCastRules.landingDistance(bite), 0);
        Vec3 forward = new Vec3(0, 0, 1);
        assertTrue(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, forward, forward.scale(3.39), 0));
        assertFalse(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, forward, forward.scale(3.41), 0));
        assertEquals(0, CaveSpiderBite.limit(Vec3.ZERO, forward, 2.5, forward, .65), 0);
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

    @Test public void directionalShotsGroundFieldsAndSelfCenteredSpellsChooseDistinctInputs() throws IOException {
        for (String[] pair : new String[][]{{"creeper", "phosphor_reap"}, {"creeper", "creeper_crowstorm"},
                {"charged_creeper", "sky_splitter"}, {"charged_creeper", "stormbringer_leap"},
                {"ender_dragon", "breath"}, {"ender_dragon", "glide"}, {"parched", "mirage_strut"},
                {"bogged", "bog_ambush"}, {"bogged", "piercing_barrage"}, {"stray", "icicle_hail"}}) {
            var value = skill(pair[0], pair[1]);
            assertTrue(pair[0] + pair[1], TargetCastRules.groundPoint(value));
            assertEquals(pair[1].equals("creeper_crowstorm") || pair[1].equals("stormbringer_leap")
                    || pair[1].equals("glide"), TargetCastRules.groundVault(value));
            assertFalse(TargetCastRules.directionalCursor(value));
            assertFalse(TargetCastRules.heldCharge(value));
        }
        for (String[] pair : new String[][]{{"creeper", "gunpowder_siphon"}, {"illusioner", "phantom_rend"},
                {"ender_dragon", "perch_cataclysm"}}) {
            var value = skill(pair[0], pair[1]);
            assertTrue(pair[0] + pair[1], TargetCastRules.previewSelf(value));
            assertFalse(TargetCastRules.directionalCursor(value));
        }
        assertTrue(TargetCastRules.directionalCursor(skill("bogged", "mire_flask")));
        assertTrue(TargetCastRules.directionalCursor(skill("bogged", "toxic_expunge")));
        assertFalse(TargetCastRules.heldCharge(skill("illusioner", "mirror_sentinel")));
        assertTrue(TargetCastRules.groundPoint(skill("illusioner", "magic_box_call")));
        assertTrue(TargetCastRules.pointTarget(skill("creeper", "terrify_hiss")));
        assertTrue(TargetCastRules.pointTarget(skill("charged_creeper", "frenzied_maul")));
        assertTrue(TargetCastRules.directionalCursor(skill("ender_dragon", "landed_jaws")));
        assertFalse(TargetCastRules.directionalCursor(skill("ender_dragon", "seam")));
        assertTrue(TargetCastRules.heldCharge(skill("stray", "pierce_lance")));
        assertTrue(TargetCastRules.directionalCursor(skill("parched", "solar_barrage")));
    }

    @Test public void filledIceFieldKeepsItsAimPointWhileHollowRingsUseTheirBand() throws IOException {
        var ice = skill("stray", "icicle_hail");
        assertTrue(TargetCastRules.groundPoint(ice));
        var area = ice.getAsJsonObject("area");
        assertEquals("sphere", area.get("shape").getAsString());
        assertEquals(3.1, area.get("radius").getAsDouble(), 0);
        assertEquals(0, TargetCastRules.groundAimOffset(area), 0);
        // A hypothetical hollow version should aim halfway between the two actual hit boundaries.
        area.addProperty("shape", "ring");
        area.addProperty("innerRadius", 0);
        assertEquals(0, TargetCastRules.groundAimOffset(area), 0);
        area.addProperty("innerRadius", 2);
        double band = TargetCastRules.groundAimOffset(area);
        assertEquals(2.55, band, 1e-8);
        Vec3 along = new Vec3(0, 0, 1);
        assertFalse(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, along, along.scale(1.99), .65));
        assertTrue(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, along, along.scale(band), .65));
        assertFalse(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, along, along.scale(3.11), .65));
        area.addProperty("centerRadius", 1);
        assertEquals(0, TargetCastRules.groundAimOffset(area), 0);
    }

    @Test public void salvoUsesMissileReachIndependentlyOfItsOpeningKnockback() throws IOException {
        var salvo = skill("ghast", "salvo");
        assertEquals(2.8, salvo.getAsJsonObject("area").get("radius").getAsDouble(), 0.001);
        assertEquals(20.0, salvo.getAsJsonObject("area").get("range").getAsDouble(), 0.001);
        assertEquals("ghast_artillery_ritual", salvo.getAsJsonArray("effects").get(0).getAsJsonObject().get("type").getAsString());
        var tear = skill("ghast", "tear").getAsJsonArray("effects").get(0).getAsJsonObject();
        assertEquals("ghast_pingpong_fireball", tear.get("type").getAsString());
    }
}
