package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.BasicAttackTiming;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.data.DataJson.*;
import static org.junit.Assert.*;

public final class ExpansionBeastsTest {
    private static JsonObject hero(String id) throws IOException {
        String path = "/data/mobarena/mobarena/professions/" + id + ".json";
        try (var stream = ExpansionBeastsTest.class.getResourceAsStream(path)) {
            assertNotNull(path, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject effect(JsonObject skills, String slot, int index) {
        return array(obj(skills, slot), "effects").get(index).getAsJsonObject();
    }

    private static int pulses(JsonObject skill) {
        var area = obj(skill, "area");
        assertEquals("repeat", str(area, "hit", ""));
        int duration = integer(area, "duration", 0) - integer(area, "delay", 0);
        return Math.ceilDiv(duration, integer(area, "every", 0));
    }

    @Test public void fourKitsHaveFourRankPassivesAndASeparateActionClock() throws IOException {
        for (String id : List.of("hoglin", "zoglin", "giant", "zombie_villager")) {
            var hero = hero(id);
            var skills = obj(hero, "skills");
            assertEquals(5, skills.size());
            var passive = obj(skills, str(hero, "passiveId", ""));
            assertEquals(4, integer(passive, "maxRank", -1));
            assertEquals(5, integer(passive, "levelStep", -1));
            assertEquals(!id.equals("zombie_villager"), bool(obj(hero, "weapon"), "unarmed", false));
            int slot = 0;
            for (String key : List.of("q", "w", "e", "r")) {
                var skill = obj(skills, key);
                assertEquals(++slot, integer(skill, "slot", -1));
                var frame = FrameProfile.of(skill);
                assertNotNull(frame);
                assertTrue(frame.animRecoveryMs() > frame.logicRecoveryMs());
                int delay = integer(obj(skill, "area"), "delay", 0);
                // A leap starts immediately and spends its windup in the air.
                if (TargetCastRules.cursorLanding(skill)) {
                    assertEquals(0, integer(obj(skill, "presentation"), "castWindup", -1));
                    assertEquals(delay * 50, frame.windupMs());
                    assertEquals(delay, frame.activeTicks());
                } else assertTrue(frame.windupMs() > 0);
                if (frame.windupSource().equals("area")) {
                    assertEquals(delay, frame.windupTicks());
                    assertEquals(0, integer(obj(skill, "presentation"), "castWindup", -1));
                } else assertEquals(frame.windupTicks(), integer(obj(skill, "presentation"), "castWindup", -1));
            }
            var ult = obj(skills, "r");
            assertEquals(3, SkillValues.learnedMaxRank(3, ult));
            for (int rank = 1; rank <= 3; rank++) assertEquals(1 + 5 * rank, SkillValues.requiredLevel(3, rank, ult));
        }
    }

    @Test public void hoglinFirstContactChasesAndTossesEnemiesBehindTheCaster() throws IOException {
        var skills = obj(hero("hoglin"), "skills");
        var dash = obj(skills, "e");
        var area = obj(dash, "area");
        assertEquals("follow", str(area, "anchor", ""));
        assertEquals("once", str(area, "hit", ""));
        assertEquals(6.5, num(obj(dash, "travel"), "distance", 0), 0);
        assertTrue(integer(area, "duration", 0) > integer(obj(dash, "travel"), "ticks", 0));
        assertEquals("hoglin_ram_push", str(effect(skills, "e", 0), "type", ""));
        var toss = effect(skills, "w", 0);
        assertEquals("skewer_toss", str(toss, "type", ""));
        assertTrue(V19SignatureMechanics.EFFECT_TYPES.contains("skewer_toss"));
        assertEquals("enemy", str(toss, "target", ""));
        assertEquals(2.5, num(toss, "throwDistance", 0), 0);
        assertEquals("physical", str(toss, "damageKey", ""));
        assertEquals(229, ranked(toss, 5, 100, 0), .001);
        assertEquals("slow", str(toss, "statusKey", ""));
        assertEquals(30, integer(toss, "statusDuration", 0));
        assertEquals(10, integer(toss, "duration", 0));
        var shred = effect(skills, "q", 1);
        assertEquals("armor_break", str(shred, "key", ""));
        assertTrue(bool(shred, "requireHit", false));
        var gate = obj(obj(skills, "passive"), "condition");
        assertEquals("buff", str(gate, "type", ""));
        assertEquals("target", str(gate, "subject", ""));
        assertEquals(shred.get("key"), gate.get("key"));
    }

    @Test public void zoglinShortLeapRespectsCursorAndBloodMistHasSixPulses() throws IOException {
        var zoglin = hero("zoglin");
        var skills = obj(zoglin, "skills");
        var leap = obj(skills, "e");
        assertTrue(TargetCastRules.cursorLanding(leap));
        assertEquals(2, TargetCastRules.landingPoint(leap, Vec3.ZERO, new Vec3(0, 4, 2)).z, .001);
        assertEquals(5, TargetCastRules.landingPoint(leap, Vec3.ZERO, new Vec3(0, 1, 20)).z, .001);
        assertEquals(integer(obj(leap, "travel"), "ticks", -1), integer(obj(leap, "area"), "delay", 0));
        var heal = effect(skills, "q", 1);
        assertFalse(ArenaSkills.EffectTarget.impactMark(heal));
        assertTrue(bool(heal, "requireHit", false));
        assertTrue(bool(heal, "oncePerCast", false));
        var state = new SkillLifecycle();
        state.accepted("e", leap, 0, false);
        long end = EngineClock.legacyTicksToEngine(60);
        assertTrue(state.recast("e", end - 1));
        assertFalse(state.recast("e", end));
        state.accepted("e", leap, end - 1, false);
        assertFalse(state.recast("e", end - 1));
        int count = pulses(obj(skills, "r"));
        assertEquals(6, count);
        assertEquals("cleanse", str(effect(skills, "r", 0), "type", ""));
        assertEquals("zoglin_undying_rage", str(effect(skills, "r", 1), "type", ""));
        for (String slot : List.of("passive", "q", "w", "e"))
            assertFalse(obj(skills, slot).has("nonHeroVampMultiplier"));
    }

    @Test public void giantEarnsATimedAntiProjectileShieldOnAnUnprimedBasic() throws IOException {
        var giant = hero("giant");
        var skills = obj(giant, "skills");
        var passive = obj(skills, "passive");
        assertEquals("attack", str(passive, "trigger", ""));
        assertTrue(bool(passive, "hostileTrigger", false));
        assertFalse(passive.has("condition"));
        assertEquals(1, array(passive, "effects").size());
        var plate = effect(skills, "passive", 0);
        assertTrue(bool(plate, "projectileOnly", false));
        assertEquals("physical", str(plate, "shieldType", ""));
        assertEquals("timed", str(plate, "shieldMode", ""));
        assertEquals("replace", str(plate, "stackPolicy", ""));
        var stats = obj(giant, "stats");
        int tps = EngineClock.targetTps();
        int period = (int) (tps / num(stats, "attack_speed", 0));
        int swing = BasicAttackTiming.ofEngine(period, false, obj(giant, "weapon"), false).windupTicks();
        assertEquals("giant_rock_ridge", str(effect(skills, "q", 0), "type", ""));
        assertEquals("giant_rock_door", str(effect(skills, "w", 0), "type", ""));
        assertEquals("giant_titan_clap", str(effect(skills, "e", 0), "type", ""));
        var control = effect(skills, "r", 1);
        assertEquals("airborne", str(control, "key", ""));
        var frame = FrameProfile.of(obj(skills, "r"));
        assertTrue(frame.activeEngineTicks() + frame.logicRecoveryEngineTicks() + swing
                < EngineClock.legacyTicksToEngine(integer(control, "duration", 0)));
        assertEquals(6 * tps, SkillValues.cooldownTicks(passive, 1, 0, tps));
        var shield = effect(skills, "passive", 0);
        assertEquals("shield", str(shield, "type", ""));
        assertEquals("self", str(shield, "target", ""));
        assertEquals(70, integer(shield, "duration", 0));
        double ratio = num(obj(shield, "scaling"), "ownerMaxHealth", 0);
        double hp = num(stats, "health", 0);
        assertEquals(80 + .08 * hp, ranked(shield, 1, 0, 0) + ratio * hp, .001);
        hp += 17 * num(obj(giant, "growth"), "health", 0);
        assertEquals(170 + .08 * hp, ranked(shield, 4, 0, 0) + ratio * hp, .001);
    }

    @Test public void giantSlowsAttackSpeedOnHitAndLeavesAVisibleEscapeWindow() throws IOException {
        var giant = hero("giant");
        var skills = obj(giant, "skills");
        assertEquals("giant_rock_ridge", str(effect(skills, "q", 0), "type", ""));
        var ult = obj(skills, "r");
        assertEquals(700, FrameProfile.of(ult).windupMs());
        var area = obj(ult, "area");
        Vec3 forward = new Vec3(0, 0, 1);
        assertTrue(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, forward, forward.scale(8), .65));
        assertFalse(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, forward, new Vec3(7, 0, 1), .65));
        assertEquals(280, ranked(effect(skills, "r", 0), 3, 0, 0), 0);
    }

    @Test public void villagerPaysForTwoTargetHealingAndCanSetUpOneRootPerFoe() throws IOException {
        var skills = obj(hero("zombie_villager"), "skills");
        assertEquals("support_hit", str(obj(skills, "passive"), "trigger", ""));
        assertEquals(32, num(obj(skills, "w"), "healthCost", 0), 0);
        assertEquals("villager_golden_apple", str(effect(skills, "w", 0), "type", ""));
        assertEquals("villager_tether_chain", str(effect(skills, "e", 0), "type", ""));
        assertEquals("villager_warning_bell", str(effect(skills, "r", 0), "type", ""));
        assertEquals(4, pulses(obj(skills, "r")));
    }
}
