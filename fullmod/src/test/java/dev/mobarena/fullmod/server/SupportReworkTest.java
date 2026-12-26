package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.movement.MotionCurve;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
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
        var frames = FrameProfile.of(sting);
        assertEquals(250, frames.windupMs());
        assertEquals("HARD_CC_ONLY", frames.interruptibleBy());
        assertEquals(150, frames.activeMs());
        assertEquals(330, frames.activeMs() + frames.logicRecoveryMs());
        assertEquals(340, frames.animRecoveryMs() - frames.logicRecoveryMs());
        assertEquals(5, integer(obj(sting, "presentation"), "castWindup", 0));
        assertEquals(0, integer(sting, "healthCost", 0));
        assertEquals(45, integer(sting, "cost", 0));
        assertEquals("line", str(obj(sting, "area"), "shape", ""));
        assertEquals(11.5, num(obj(sting, "area"), "length", 0), EPS);
        assertEquals(6.2, num(obj(sting, "area"), "width", 0), EPS);
        assertEquals("bee_berserk_cloud", str(effect(sting, "bee_berserk_cloud", "self"), "type", ""));
    }

    @Test public void drownedUsesMagicDamageOnBothEngagesAndOneDelayedStorm() throws IOException {
        var skills = obj(hero("drowned"), "skills");
        var tines = obj(skills, "tines");
        var swim = obj(skills, "riptide");
        assertEquals("drowned_harpoon_pull", str(effect(tines, "drowned_harpoon_pull", "self"), "type", ""));
        assertTrue(tines.has("charge"));
        assertEquals(9.8, num(obj(tines, "area"), "length", 0), EPS);
        assertEquals("drowned_tidal_swim", str(effect(swim, "drowned_tidal_swim", "self"), "type", ""));
        assertFalse(swim.has("travel"));
        assertEquals("instant_buff", str(swim, "input", ""));
        var shore = obj(skills, "shore");
        assertEquals("line", str(obj(shore, "area"), "shape", ""));
        assertEquals(5.2, num(obj(shore, "area"), "length", 0), EPS);
        assertEquals("drowned_phantom_dash", str(effect(shore, "drowned_phantom_dash", "self"), "type", ""));
        assertEquals(1, arr(shore, "effects").size());
        var surge = obj(skills, "surge");
        assertFalse(surge.has("channel"));
        assertEquals(450, FrameProfile.of(surge).windupMs());
        var area = obj(surge, "area");
        assertEquals("ground", str(area, "anchor", ""));
        assertEquals(7.5, num(area, "range", 0), EPS);
        assertEquals(2.8, num(area, "radius", 0), EPS);
        assertEquals("once", str(area, "hit", ""));
        assertEquals(0, integer(obj(surge, "presentation"), "castWindup", -1));
        assertEquals("drowned_x_execute", str(effect(surge, "drowned_x_execute", "self"), "type", ""));
    }

    @Test public void tideWardProtectsTwoLowestAlliesByRatioWithDeterministicTies() throws IOException {
        var tide = obj(obj(hero("elder_guardian"), "skills"), "warding_tide");
        assertEquals("elder_bullet_time", str(effect(tide, "elder_bullet_time", "self"), "type", ""));
        var scope = AllyPulse.scope("elder_guardian", "warding_tide");
        var caster = new AllyPulse.Candidate<>("caster", 1, .01, 0);
        var ordered = AllyPulse.order(List.of(
                new AllyPulse.Candidate<>("close", 30, 60. / 100, 1),
                new AllyPulse.Candidate<>("tied", 20, 200. / 1000, 2),
                new AllyPulse.Candidate<>("first", 10, 100. / 500, 3),
                new AllyPulse.Candidate<>("critical", 40, .1, 4)), caster, scope, false);
        int limit = AllyPulse.limit(scope, 2);
        assertEquals(List.of("critical", "first"), ordered.stream().limit(limit).map(AllyPulse.Candidate::target).toList());
    }

    @Test public void elderGuardianCastTimingsAndTargetRangeAgreeWithEffects() throws IOException {
        var skills = obj(hero("elder_guardian"), "skills");
        var ray = obj(skills, "ray");
        var area = obj(ray, "area");
        assertFalse(ray.has("channel"));
        assertEquals("line_fan", str(area, "shape", ""));
        assertEquals(450, FrameProfile.of(ray).windupMs());
        assertEquals(9, integer(area, "delay", 0));
        assertEquals(13, integer(area, "duration", 0));
        assertEquals("once", str(area, "hit", ""));
        assertEquals(8.2, num(area, "length", 0), EPS);
        assertEquals(3.4, num(area, "endLength", 0), EPS);
        assertEquals(95, integer(area, "endAngle", 0));
        var reef = obj(skills, "reef");
        assertEquals(9, integer(reef, "targetRange", 0));
        assertEquals(9, integer(obj(reef, "area"), "range", 0));
        var vortex = obj(skills, "sanctum");
        assertEquals(9.5, num(obj(vortex, "area"), "range", 0), EPS);
        assertEquals(3.5, num(obj(vortex, "area"), "radius", 0), EPS);
        assertEquals(550, FrameProfile.of(vortex).windupMs());
        assertEquals(11, integer(obj(vortex, "presentation"), "castWindup", 0));
    }
}
