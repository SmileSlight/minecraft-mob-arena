package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillPresentation;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.movement.MotionCurve;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public class UndeadAndBruteReworkTest {
    private static JsonObject load(String path) throws IOException {
        try (var stream = UndeadAndBruteReworkTest.class.getResourceAsStream("/data/mobarena/mobarena/" + path + ".json")) {
            assertNotNull(path, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject at(JsonObject skill, int index) {
        return arr(skill, "effects").get(index).getAsJsonObject();
    }

    @Test public void bruteBuildsEnoughRageForAnImmediateCleanseAndDash() throws IOException {
        var hero = load("professions/piglin_brute");
        assertEquals(120, integer(obj(hero, "resource"), "decayAfterCombatTicks", 0));
        assertEquals(-2, integer(obj(hero, "resource"), "regen", 0));
        var skills = obj(hero, "skills");
        var stamp = obj(skills, "stamp");
        var axe = obj(skills, "axe");
        var stride = obj(skills, "stride");
        var shout = obj(skills, "fervor");
        for (var skill : new JsonObject[]{stamp, axe, shout}) assertEquals(0, integer(skill, "cost", -1));
        for (var reward : new JsonObject[]{at(axe, 4), at(axe, 5), at(stamp, 2)}) {
            assertTrue(bool(reward, "requireHit", false));
            assertTrue(bool(reward, "oncePerCast", false));
        }
        assertEquals(20, integer(at(stamp, 2), "amount", -2));
        assertEquals(15, integer(stride, "cost", -1));
        assertTrue(SkillPresentation.selfCleanse(stride));
        assertEquals("cleanse", str(at(stride, 0), "type", ""));
        assertEquals("dash", str(at(stride, 1), "type", ""));
        assertEquals(5, MotionCurve.dashDistance(num(at(stride, 1), "amount", 0) * SkillValues.movementScale(stride)), .01);
        assertEquals(5, SkillPresentation.castWindup(shout));
        assertEquals(250, FrameProfile.of(shout).windupMs());
        var guard = at(shout, 6);
        assertEquals("shield", str(guard, "type", ""));
        assertEquals(.08, num(obj(guard, "scaling"), "ownerMaxHealth", 0), .001);
        assertEquals(200, SkillValues.baseMagnitude(hero, "piglin_brute", "fervor", guard, 3), .001);
        assertEquals(integer(obj(hero, "resource"), "max", -1), integer(at(shout, 0), "amount", 0));
        assertEquals(70, integer(obj(at(axe, 3), "condition"), "value", 0));
        assertEquals(70, integer(obj(obj(skills, "full_anger"), "condition"), "value", 0));
    }

    @Test public void chainPullsWithoutAnExistingMarkAndBloodRingTicksFourTimes() throws IOException {
        var skills = obj(load("professions/zombified_piglin"), "skills");
        var chain = obj(skills, "drag");
        assertTrue(TargetCastRules.pointTarget(chain));
        assertFalse(chain.has("condition") || chain.has("initialTargetCondition"));
        assertEquals(8.5, num(chain, "targetRange", 0), .001);
        var pull = at(chain, 1);
        assertEquals("pull", str(pull, "type", ""));
        assertTrue(bool(pull, "pullToCaster", false));
        assertFalse(pull.has("condition"));
        assertEquals(8, integer(pull, "duration", 0));
        assertEquals("grounded", str(at(chain, 2), "key", ""));
        assertEquals(20, integer(at(chain, 2), "duration", 0));
        assertEquals("zombified_piglin_grudge", str(at(chain, 3), "key", ""));
        assertTrue(bool(at(chain, 2), "requireHit", false));
        assertTrue(bool(at(chain, 3), "requireHit", false));
        var marked = obj(at(obj(skills, "sword"), 2), "condition");
        assertEquals("owned_buff", str(marked, "type", ""));
        assertEquals("zombified_piglin_grudge", str(marked, "key", ""));
        var ring = obj(skills, "warrant");
        var area = obj(ring, "area");
        assertEquals("follow", str(area, "anchor", ""));
        assertEquals("repeat", str(area, "hit", ""));
        assertEquals(0, integer(area, "delay", -1));
        assertEquals(80, integer(area, "duration", -1));
        assertEquals(20, integer(area, "every", -1));
        assertEquals(marked, obj(at(ring, 0), "condition"));
        assertEquals("zombified_piglin_grudge", str(at(ring, 2), "key", ""));
        assertEquals(30, integer(at(obj(skills, "feud_return"), 4), "amount", -1));
    }

    @Test public void zombieHealingScalesPerCompleteTenthAndSummonsUseAttackDamage() throws IOException {
        var hero = load("professions/zombie");
        var skills = obj(hero, "skills");
        var heal = at(obj(skills, "frenzy"), 0);
        var unit = SkillValues.baseMagnitude(hero, "zombie", "frenzy", heal, 1)
                + num(obj(heal, "scaling"), "ownerMaxHealth", 0) * 1000;
        assertEquals(0, ArenaSkills.zombieFrenzyHeal(99, 1000, unit), .0001);
        assertEquals(7, ArenaSkills.zombieFrenzyHeal(100, 1000, unit), .0001);
        assertEquals(35, ArenaSkills.zombieFrenzyHeal(599, 1000, unit), .0001);
        var guard = obj(skills, "ironhide");
        assertEquals("devour", str(at(guard, 0), "mode", ""));
        assertEquals(140, FrameProfile.of(guard).windupMs());
        var claws = obj(skills, "rend");
        assertEquals(500, FrameProfile.of(claws).windupMs());
        assertEquals(10, integer(obj(claws, "area"), "delay", -1));
        var wave = obj(skills, "carrion");
        assertEquals(13, integer(obj(wave, "channel"), "durationTicks", 0));
        assertEquals(13, integer(obj(wave, "area"), "delay", 0));
        assertEquals(14, integer(obj(wave, "area"), "duration", 0));
        var summon = at(wave, 1);
        assertEquals(260, integer(obj(summon, "summon"), "health", 0));
        assertTrue(bool(obj(summon, "summon"), "fireImmune", false));
        assertEquals(48, SkillValues.baseMagnitude(hero, "zombie", "carrion", summon, 3)
                + 100 * num(summon, "adRatio", 0), .001);
    }

    @Test public void hammerReachesFartherButNarrowsWhenHeldAndQuarterSecondWindupPrecedesJumps() throws IOException {
        var skills = obj(load("professions/mutant_zombie"), "skills");
        var hammer = obj(skills, "lunge");
        var airborne = obj(at(hammer, 2), "condition");
        assertEquals("airborne", str(at(hammer, 2), "key", ""));
        assertEquals("cast_time_at_least", str(airborne, "type", ""));
        assertEquals(11, integer(airborne, "value", -1));
        assertEquals(15, integer(at(hammer, 2), "duration", -1));
        assertEquals(26, integer(obj(hammer, "charge"), "maxTicks", -1));
        var tap = SkillShapeGeometry.resolveArea(hammer, 1);
        var full = SkillShapeGeometry.resolveArea(hammer, 1.45);
        assertEquals(3.6, num(tap, "length", 0), .001);
        assertEquals(5.8, num(full, "length", 0), .001);
        var dir = new Vec3(0, 0, 1);
        assertTrue(PlanarGeometry.inside(tap, Vec3.ZERO, Vec3.ZERO, dir, new Vec3(1.3, 0, 3.6), 0));
        assertFalse(PlanarGeometry.inside(full, Vec3.ZERO, Vec3.ZERO, dir, new Vec3(1.3, 0, 3.6), 0));
        assertTrue(PlanarGeometry.inside(full, Vec3.ZERO, Vec3.ZERO, dir, new Vec3(1.1, 0, 5.8), 0));
        assertFalse(PlanarGeometry.inside(tap, Vec3.ZERO, Vec3.ZERO, dir, new Vec3(1.1, 0, 5.8), .5));
        var regen = obj(skills, "ironhide");
        assertEquals(18, integer(obj(regen, "channel"), "durationTicks", -1));
        assertTrue(integer(obj(regen, "startBuff"), "duration", 0) > 18);
        assertEquals(obj(regen, "channel").get("endBuff"), obj(regen, "startBuff").get("key"));
        var slam = obj(skills, "carrion");
        assertEquals(8, integer(obj(obj(slam, "v9"), "jumpChain"), "landingPauseTicks", 0));
        assertEquals(250, FrameProfile.of(slam).windupMs());
        assertEquals(.35, num(at(slam, 0), "centerDamageBonus", 0), 0);
        assertEquals("slow", str(at(slam, 1), "key", ""));
        assertTrue(bool(at(slam, 1), "requireHit", false));
        assertEquals(.35, num(at(slam, 1), "amount", 0), 0);
    }
}
