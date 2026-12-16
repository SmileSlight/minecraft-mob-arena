package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.movement.MotionCurve;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public class SupportReworkTest {
    private static final double EPS = 1e-8;

    private static JsonObject hero(String id) throws IOException {
        try (var in = SupportReworkTest.class.getResourceAsStream("/data/mobarena/mobarena/professions/" + id + ".json")) {
            assertNotNull(id, in);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject effect(JsonObject skill, String type, String target) {
        for (var row : arr(skill, "effects")) {
            var entry = row.getAsJsonObject();
            if (type.equals(str(entry, "type", "")) && target.equals(str(entry, "target", ""))) return entry;
        }
        throw new AssertionError(type + " / " + target);
    }

    @Test public void beeShootsFromRangeAndRetreatsAfterTheDedicatedWindup() throws IOException {
        var bee = hero("bee");
        var weapon = obj(bee, "weapon");
        assertEquals("ranged", str(weapon, "mode", ""));
        assertEquals(6.5, num(obj(bee, "stats"), "attack_range", 0), EPS);
        assertEquals(2.5, num(weapon, "projectileSpeed", 0), EPS);
        assertTrue(bool(obj(weapon, "projectile"), "blockByWalls", false));
        var sting = obj(obj(bee, "skills"), "sting");
        assertNull(FrameProfile.of(sting));
        assertEquals(5, integer(obj(sting, "presentation"), "castWindup", 0));
        assertEquals(0, integer(sting, "healthCost", 0));
        assertEquals(24, integer(sting, "cost", 0));
        assertEquals(5.5, num(obj(sting, "area"), "length", 0), EPS);
        assertEquals(75, integer(obj(sting, "area"), "angle", 0));
        assertEquals(6, integer(effect(sting, "shield", "self"), "allyRadius", 0));
        double impulse = num(effect(sting, "recoil", "self"), "amount", 0) * SkillValues.movementScale(sting);
        assertEquals(3, MotionCurve.dashDistance(impulse), EPS);
        var venom = effect(sting, "buff", "enemy");
        assertEquals("poison", str(venom, "key", ""));
        assertEquals(2, integer(venom, "stacks", 0));
        assertEquals(60, integer(venom, "duration", 0));
        assertEquals(8, num(venom, "amount", 0), EPS);
        assertEquals(.03, num(venom, "apRatio", 0), EPS);
    }

    @Test public void drownedUsesMagicDamageOnBothEngagesAndHasFourChannelPulses() throws IOException {
        var skills = obj(hero("drowned"), "skills");
        var tines = obj(skills, "tines");
        var dash = obj(skills, "riptide");
        var anchor = effect(tines, "damage", "enemy");
        assertEquals("magic", str(anchor, "key", ""));
        assertEquals(0, num(anchor, "adRatio", 0), EPS);
        assertEquals(.42, num(anchor, "apRatio", 0), EPS);
        assertEquals(2, integer(obj(tines, "area"), "maxTargets", 0));
        assertEquals("magic", str(effect(dash, "damage", "enemy"), "key", ""));
        assertTrue(bool(effect(dash, "shield", "self"), "oncePerCast", false));
        assertTrue(bool(obj(dash, "travel"), "stopOnEnemy", false));
        var shore = obj(skills, "shore");
        assertEquals(3.2, num(obj(shore, "area"), "radius", 0), EPS);
        assertEquals(3.2, num(effect(shore, "shield", "self"), "allyRadius", 0), EPS);
        var surge = obj(skills, "surge");
        var channel = obj(surge, "channel");
        assertEquals(10, FrameProfile.of(surge).windupTicks());
        assertEquals(10, integer(channel, "intervalTicks", 0));
        assertEquals(40, integer(channel, "durationTicks", 0));
        assertEquals(0, integer(obj(surge, "presentation"), "castWindup", -1));
    }

    @Test public void tideWardReservesBlackForOneAllyByRatioWithDeterministicTies() throws IOException {
        var ward = new ElderTideWard();
        assertFalse(ward.accepts(0, "black"));
        assertTrue(ward.accepts(0, "universal"));
        ward.consider(30, 60, 100);
        ward.consider(20, 200, 1000);
        ward.consider(10, 100, 500);
        ward.consider(5, 0, 600);
        var tide = obj(obj(hero("elder_guardian"), "skills"), "warding_tide");
        assertEquals("black", str(effect(tide, "shield", "self"), "shieldType", ""));
        for (int id : new int[] { 30, 20, 10, 40 }) {
            int count = 0;
            for (var row : arr(tide, "effects")) {
                var e = row.getAsJsonObject();
                if (!"ally".equals(str(e, "target", "")) || !"shield".equals(str(e, "type", ""))) continue;
                var type = str(e, "shieldType", "");
                if (ward.accepts(id, type)) {
                    count++;
                    assertEquals(id == 10 ? "black" : "universal", type);
                    assertEquals(id == 10 ? 30 : 35, integer(e, "duration", 0));
                }
            }
            assertEquals(1, count);
        }
    }

    @Test public void elderGuardianCastTimingsAndTargetRangeAgreeWithEffects() throws IOException {
        var skills = obj(hero("elder_guardian"), "skills");
        var ray = obj(skills, "ray");
        var area = obj(ray, "area");
        assertEquals(30, integer(obj(ray, "channel"), "durationTicks", 0));
        assertEquals(10, integer(area, "delay", 0));
        assertEquals(10, integer(area, "every", 0));
        assertEquals(31, integer(area, "duration", 0));
        var reef = obj(skills, "reef");
        assertEquals(9, integer(reef, "targetRange", 0));
        assertEquals(9, integer(obj(reef, "area"), "range", 0));
        var vortex = obj(skills, "sanctum");
        assertEquals(9.5, num(obj(vortex, "area"), "range", 0), EPS);
        assertEquals(3.5, num(obj(vortex, "area"), "radius", 0), EPS);
        assertEquals(450, FrameProfile.of(vortex).windupMs());
        assertEquals(9, integer(obj(vortex, "presentation"), "castWindup", 0));
    }
}
