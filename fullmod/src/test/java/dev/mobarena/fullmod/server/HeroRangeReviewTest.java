package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.data.TargetCastRules;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public class HeroRangeReviewTest {
    private static final Vec3 FORWARD = new Vec3(0, 0, 1);
    private static final double STANDARD_HIT = .65;

    private static JsonObject read(String file) throws IOException {
        try (var stream = HeroRangeReviewTest.class.getResourceAsStream("/data/mobarena/mobarena/" + file + ".json")) {
            assertNotNull(file, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject skill(String hero, String name) throws IOException {
        return obj(obj(read("professions/" + hero), "skills"), name);
    }

    @Test public void catalogMatchesAllSkillsAndPreviewWidths() throws IOException {
        var heroes = obj(read("catalog/default"), "professions");
        assertEquals(52, heroes.size());
        int casts = 0, variants = 0;
        for (String hero : heroes.keySet()) {
            var slots = obj(read("professions/" + hero), "skills");
            assertEquals(hero, slots, obj(obj(heroes, hero), "skills"));
            for (String name : slots.keySet()) {
                var spell = obj(slots, name);
                String trigger = str(spell, "trigger", "");
                if (trigger.equals("cast")) casts++;
                else if (trigger.equals("variant")) variants++;
                else continue;
                var area = obj(spell, "area");
                if (area.has("width") && Set.of("line", "line_fan", "cross").contains(str(area, "shape", "")))
                    assertEquals(hero + "/" + name, num(area, "width", 0), 2 * num(area, "radius", -1), 1e-6);
            }
        }
        assertEquals(4 * heroes.size(), casts);
        assertEquals(10, variants);
        var groundedR = skill("ender_dragon", "perch_cataclysm");
        assertEquals("variant", str(groundedR, "trigger", ""));
        assertEquals("dragon_grounded", str(groundedR, "activationBuff", ""));
        assertEquals(4, integer(groundedR, "slot", 0));
    }

    private static JsonObject reach(String id, String name, double expected) throws IOException {
        var hero = read("professions/" + id);
        var spell = obj(obj(hero, "skills"), name);
        assertEquals(id + "/" + name, expected,
                MatchBotCombat.reach(spell, num(obj(hero, "stats"), "attack_range", 0)), 1e-6);
        return spell;
    }

    private static boolean hit(JsonObject area, double x, double z) {
        return PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, FORWARD, new Vec3(x, 0, z), STANDARD_HIT);
    }

    private static void circle(String hero, String key, double reach, double radius) throws IOException {
        var spell = reach(hero, key, reach);
        var area = SkillShapeGeometry.resolveArea(spell, num(obj(spell, "charge"), "maxMultiplier", 1));
        assertTrue(hero, hit(area, 0, radius));
        assertFalse(hero, hit(area, 0, radius + .01));
    }

    @Test public void groundAndSelfCirclesCheckFeetWithoutAddingTheVictimsRadius() throws IOException {
        circle("zombie", "lunge", 3.6, 3.6);
        circle("warden", "tap", 4.1, 4.1);
        circle("warden", "listen", 9, 3);
        circle("enderman", "court", 5.5, 5.5);
        circle("spider", "snare", 4.75, 4.75);
        circle("phantom", "bank", 9, 2.25);
        circle("ghast", "feint", 12.5, 2.75);
        circle("magma_cube", "caldera", 9.5, 4);
        circle("elder_guardian", "sanctum", 9.5, 3.5);
        circle("silverfish", "gnaw", 3.78, 3.78);
        assertEquals(2.8, num(SkillShapeGeometry.resolveArea(skill("silverfish", "gnaw"), 1), "radius", 0), 1e-6);
        circle("stray", "icicle_hail", 9, 3.1);
        circle("bogged", "mire_flask", 8.8, 3);
        circle("parched", "vitrified_rain", 9.2, 3.4);
        circle("charged_creeper", "sky_splitter", 8.5, 3.4);
    }

    @Test public void palisadePulsesUseTheForwardBoxAndActualContactRadius() throws IOException {
        var area = obj(reach("skeleton", "palisade", 11.7), "area");
        assertEquals(44, SkillShapeGeometry.lastFieldPulse(area));
        for (int i = 0; i < 4; i++) {
            Vec3 rear = SkillShapeGeometry.advanceCenter(area, Vec3.ZERO, FORWARD, 8 + 12 * i);
            assertEquals(i * 2.5, rear.z, 1e-6);
            assertTrue(PlanarGeometry.inside(area, rear, rear, FORWARD, rear.add(1.8, 0, 4.2), 0));
            assertFalse(PlanarGeometry.inside(area, rear, rear, FORWARD, rear.add(1.81, 0, 4.2), 0));
        }
        assertTrue(SkillShapeGeometry.advanceCanHit(area, Vec3.ZERO, FORWARD.scale(11.7)));
        assertFalse(SkillShapeGeometry.advanceCanHit(area, Vec3.ZERO, FORWARD.scale(11.71)));
        assertTrue(SkillShapeGeometry.advanceCanHit(area, Vec3.ZERO, FORWARD.scale(12.35), STANDARD_HIT));
        assertFalse(SkillShapeGeometry.advanceCanHit(area, Vec3.ZERO, FORWARD.scale(12.36), STANDARD_HIT));
    }

    @Test public void rabbitCrossIsDirectionalButExecutionStillRequiresALock() throws IOException {
        var rabbit = reach("killer_rabbit", "nap", 3.4);
        assertFalse(TargetCastRules.pointTarget(rabbit));
        var cross = obj(rabbit, "area");
        assertTrue(hit(cross, 2.4, 2.4));
        assertTrue(hit(cross, -2.4, 2.4));
        assertFalse(hit(cross, 0, 3));
        assertFalse(hit(cross, 3, 3));
        var sentence = reach("wither_skeleton", "sentence", 5);
        assertTrue(TargetCastRules.pointTarget(sentence));
        assertTrue(bool(obj(sentence, "area"), "lockedTargetOnly", false));
    }

    private static void corridor(JsonObject spell, double length, double halfWidth) {
        var area = obj(spell, "area");
        assertTrue(hit(area, halfWidth + STANDARD_HIT, length));
        assertFalse(hit(area, halfWidth + STANDARD_HIT + .01, length));
        assertTrue(hit(area, 0, length + STANDARD_HIT));
        assertFalse(hit(area, 0, length + STANDARD_HIT + .01));
    }

    @Test public void hooksWavesAndCrossArmsAllowGrazingContact() throws IOException {
        corridor(reach("zombie", "carrion", 6.5), 6.5, 1.1);
        corridor(reach("drowned", "tines", 9.5), 9.5, .75);
        var stamp = reach("piglin_brute", "stamp", 5.5);
        assertTrue(TargetCastRules.groundPoint(stamp));
        corridor(stamp, 3, .75);
        var cross = obj(stamp, "area");
        for (int sign : new int[]{-1, 1}) {
            assertTrue(hit(cross, sign * (3 + STANDARD_HIT), 0));
            assertFalse(hit(cross, sign * (3.01 + STANDARD_HIT), 0));
            assertTrue(hit(cross, 0, sign * (3 + STANDARD_HIT)));
            assertFalse(hit(cross, 0, sign * (3.01 + STANDARD_HIT)));
        }
        assertFalse(hit(cross, 1.41, 1.41));
    }

    @Test public void boneBoomerangRetainsItsSpeedAndWallReturn() throws IOException {
        var area = obj(reach("skeleton", "shaft", 9.6), "area");
        var path = arr(area, "path");
        assertEquals(3, path.size());
        for (int i = 0; i < path.size(); i++) {
            var node = path.get(i).getAsJsonObject();
            assertEquals(i * 11, integer(node, "tick", -1));
            assertEquals(i == 1 ? 8.8 : 0, num(node, "z", -1), 1e-6);
        }
        assertEquals(23, integer(area, "duration", 0));
        assertEquals("return", str(area, "obstacle", ""));
        assertTrue(ProjectileRules.of(area, false).blockByWalls());
        for (double z : new double[]{10.24, 10.26}) {
            assertEquals(z < 10.25, PlanarGeometry.inside(area, FORWARD.scale(8.8), FORWARD.scale(8),
                    FORWARD, FORWARD.scale(z), STANDARD_HIT));
        }
    }

    @Test public void spearDescriptionUsesFlightDistanceBeforeAddingTheContactRadii() throws IOException {
        var spear = reach("skeleton_horse_rider", "scabbard", 10.8);
        var area = obj(spear, "area");
        assertEquals(10.15, num(area, "speed", 0) * (ProjectileRules.flightTicks(integer(area, "duration", 0), 1) - 1), 1e-6);
        assertEquals(.65, num(area, "radius", 0), 1e-6);
        assertEquals("rider_lightning_ring", str(arr(spear, "effects").get(0).getAsJsonObject(), "type", ""));
        assertFalse(ProjectileRules.of(area, false).stopsAfter(1));
    }

    @Test public void hoglinTerminalFanExtendsTheChargeAndVexCrossFollowsTheDiagonal() throws IOException {
        var fan = obj(reach("hoglin", "r", 13.2), "area");
        assertTrue(hit(fan, 0, 13.2 + STANDARD_HIT));
        assertFalse(hit(fan, 0, 13.21 + STANDARD_HIT));
        assertTrue(hit(fan, 2.5, 11));
        assertFalse(hit(fan, 2.5, 7));
        var cross = obj(reach("vex", "e", 4.4), "area");
        assertTrue(hit(cross, 3, 3));
        assertTrue(hit(cross, -3, 3));
        assertFalse(hit(cross, 0, 3));
    }
}
