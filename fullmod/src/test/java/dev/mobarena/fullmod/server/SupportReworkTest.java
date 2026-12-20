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
        var workers = effect(sting, "summon", "self");
        assertEquals("minecraft:bee", str(workers, "key", ""));
        assertTrue(bool(workers, "oncePerCast", false));
        assertEquals(3, integer(workers, "count", 0));
        assertEquals(110, integer(workers, "duration", 0));
        var attack = obj(workers, "summon");
        assertTrue(bool(attack, "atCaster", false));
        assertEquals(16, integer(attack, "intervalTicks", 0));
        assertEquals("magic", str(attack, "damageType", ""));
    }

    @Test public void drownedUsesMagicDamageOnBothEngagesAndOneDelayedStorm() throws IOException {
        var skills = obj(hero("drowned"), "skills");
        var tines = obj(skills, "tines");
        var dash = obj(skills, "riptide");
        var anchor = effect(tines, "damage", "enemy");
        assertEquals("magic", str(anchor, "key", ""));
        assertEquals(0, num(anchor, "adRatio", 0), EPS);
        assertEquals(.62, num(anchor, "apRatio", 0), EPS);
        assertEquals(180, SkillValues.baseMagnitude(new JsonObject(), "", "", anchor, 5), EPS);
        assertEquals(17, integer(effect(tines, "buff", "enemy"), "duration", 0));
        assertEquals(2, integer(obj(tines, "area"), "maxTargets", 0));
        assertEquals("magic", str(effect(dash, "damage", "enemy"), "key", ""));
        assertFalse(arr(dash, "effects").asList().stream()
                .anyMatch(e -> "shield".equals(str(e.getAsJsonObject(), "type", ""))));
        assertEquals(6, num(obj(dash, "travel"), "distance", 0), EPS);
        assertEquals(10.5, num(obj(dash, "travel"), "tideDistance", 0), EPS);
        assertTrue(bool(obj(dash, "travel"), "stopOnEnemy", false));
        var shore = obj(skills, "shore");
        assertEquals(3.2, num(obj(shore, "area"), "radius", 0), EPS);
        assertEquals(3.5, num(effect(shore, "shield", "self"), "allyRadius", 0), EPS);
        var surge = obj(skills, "surge");
        assertFalse(surge.has("channel"));
        assertEquals(450, FrameProfile.of(surge).windupMs());
        var area = obj(surge, "area");
        assertEquals(9, integer(area, "delay", 0));
        assertEquals(4.8, num(area, "radius", 0), EPS);
        assertEquals("once", str(area, "hit", ""));
        assertEquals(0, integer(obj(surge, "presentation"), "castWindup", -1));
        var bolt = effect(surge, "chain_damage", "enemy");
        assertEquals(252, SkillValues.baseMagnitude(new JsonObject(), "", "", bolt, 3), EPS);
        assertEquals(.65, num(bolt, "apRatio", 0), EPS);
        var heal = effect(surge, "heal", "self");
        assertTrue(bool(heal, "oncePerCast", false));
        assertEquals(2, integer(heal, "allyCount", 0));
        assertEquals(5, num(heal, "allyRadius", 0), EPS);
    }

    @Test public void tideWardProtectsTwoLowestAlliesByRatioWithDeterministicTies() throws IOException {
        var tide = obj(obj(hero("elder_guardian"), "skills"), "warding_tide");
        var ward = effect(tide, "shield", "self");
        assertEquals("universal", str(ward, "shieldType", ""));
        assertEquals(50, integer(ward, "duration", 0));
        assertEquals(4.5, num(ward, "allyRadius", 0), EPS);
        assertEquals("lowest_health", str(ward, "allyOrder", ""));
        assertEquals("soft", str(effect(tide, "cleanse", "ally"), "key", ""));
        assertEquals(1, arr(tide, "effects").asList().stream()
                .filter(e -> "shield".equals(str(e.getAsJsonObject(), "type", ""))).count());
        var scope = AllyPulse.scope("elder_guardian", "warding_tide");
        var caster = new AllyPulse.Candidate<>("caster", 1, .01, 0);
        var ordered = AllyPulse.order(List.of(
                new AllyPulse.Candidate<>("close", 30, 60. / 100, 1),
                new AllyPulse.Candidate<>("tied", 20, 200. / 1000, 2),
                new AllyPulse.Candidate<>("first", 10, 100. / 500, 3),
                new AllyPulse.Candidate<>("critical", 40, .1, 4)), caster, scope, false);
        int limit = AllyPulse.limit(scope, integer(ward, "allyCount", 0));
        assertEquals(List.of("critical", "first"), ordered.stream().limit(limit).map(AllyPulse.Candidate::target).toList());
        double full = SkillValues.baseMagnitude(new JsonObject(), "", "", ward, 5) + 200 * num(ward, "apRatio", 0);
        assertEquals(220, full, EPS);
        assertEquals(165, full * num(ward, "soloShieldScale", 0), EPS);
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
