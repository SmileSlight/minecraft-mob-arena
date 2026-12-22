package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.DataJson;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillPresentation;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public class ArcherReworkTest {
    private static JsonObject skills(String hero) throws IOException {
        try (var stream = ArcherReworkTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/professions/" + hero + ".json")) {
            assertNotNull(hero, stream);
            return obj(JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject(), "skills");
        }
    }

    private static JsonObject effect(JsonObject spell, String key) {
        for (var element : arr(spell, "effects")) {
            var row = element.getAsJsonObject();
            if (key.equals(str(row, "key", "")) || key.equals(str(row, "type", ""))) return row;
        }
        throw new AssertionError("Missing effect " + key);
    }

    private static void checkField(JsonObject spell, int telegraph, int active) {
        var area = obj(spell, "area");
        var frame = FrameProfile.of(spell);
        assertEquals(0, SkillPresentation.castWindup(spell));
        assertEquals("area", frame.windupSource());
        assertEquals(telegraph, integer(area, "delay", 0));
        assertEquals(telegraph * 50, frame.windupMs());
        assertEquals(active, integer(area, "duration", 0) - telegraph);
    }

    @Test public void skeletonReactionsUseTheLearnedRankAndTheBlockWindow() throws IOException {
        var spells = skills("skeleton");
        var block = effect(obj(spells, "shove"), "shield");
        var counter = obj(spells, str(block, "shieldKey", ""));
        assertEquals(900, integer(block, "duration", 0) * EngineClock.LEGACY_MS_PER_TICK, 0);
        assertEquals(2, integer(counter, "learnedRankSlot", 0));
        assertEquals(8.5, num(obj(counter, "condition"), "value", 0), 0);
        assertEquals(169, DataJson.ranked(effect(counter, "physical"), 5, 100, 0), 1e-6);
        assertEquals(.35, num(effect(counter, "cooldown"), "percent", 0), 1e-6);
        assertTrue(bool(effect(counter, "cooldown"), "requireHit", false));
        var slide = obj(spells, "draw");
        assertEquals(2.2, dev.mobarena.fullmod.movement.MotionCurve.dashDistance(
                num(effect(slide, "recoil"), "amount", 0) * SkillValues.movementScale(slide)), 1e-6);
        assertEquals(50, integer(effect(slide, "void_phase_v18"), "duration", 0));
        var haste = effect(slide, "skeleton_draw");
        assertEquals(50, integer(haste, "duration", 0));
        assertEquals(.34, DataJson.ranked(haste, 1, 0, 0), 1e-6);
        assertEquals(.58, DataJson.ranked(haste, 5, 0, 0), 1e-6);
        var arrow = obj(spells, "draw_impact");
        var gate = obj(arrow, "condition");
        assertEquals("self", str(gate, "subject", ""));
        assertEquals("skeleton_draw", str(gate, "key", ""));
        assertEquals(str(haste, "key", ""), str(gate, "key", ""));
        assertEquals(3, integer(arrow, "learnedRankSlot", 0));
        assertEquals(82, DataJson.ranked(effect(arrow, "physical"), 5, 100, 0), 1e-6);
        checkField(obj(spells, "palisade"), 8, 38);
    }

    @Test public void webTrapArmsForTwelveSecondsAndCorridorHitsThreeTimes() throws IOException {
        var spells = skills("spider_jockey");
        var trap = obj(spells, "shove");
        checkField(trap, 6, 240);
        assertTrue(bool(obj(trap, "area"), "consumeOnHit", false));
        assertEquals(80, integer(effect(trap, "mark"), "duration", 0));
        assertEquals(14, integer(effect(trap, "tether"), "duration", 0));
        for (int rank = 1; rank <= 5; rank++) {
            assertEquals(rank < 4 ? 2 : 3, SkillLifecycle.maxCharges(trap, rank));
        }
        assertEquals(15, num(obj(trap, "charges"), "rechargeSeconds", 0), 0);
        var jump = obj(spells, "draw");
        assertEquals(36, integer(obj(jump, "area"), "duration", 0));
        assertEquals(.35, DataJson.ranked(effect(jump, "slow"), 5, 0, 0), 1e-6);
        var web = obj(spells, "palisade");
        checkField(web, 4, 60);
        var area = obj(web, "area");
        assertEquals(20, integer(area, "every", 0));
        assertEquals("repeat", str(area, "hit", ""));
        var forward = new Vec3(0, 0, 1);
        assertTrue(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, forward, new Vec3(1.3, 0, 12), 0));
        assertFalse(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, forward, new Vec3(1.31, 0, 12), 0));
        assertEquals(238, DataJson.ranked(effect(web, "physical"), 3, 100, 0), 1e-6);
        var mark = effect(web, "mark");
        assertFalse(bool(mark, "oncePerCast", false));
        assertFalse(bool(mark, "onceAcrossTargets", false));
        assertTrue(bool(mark, "requireHit", false));
        assertEquals(80, integer(mark, "duration", 0));
    }

    @Test public void boneAndWebArrowsGainCooldownRanks() throws IOException {
        var bone = obj(skills("skeleton"), "shaft");
        assertEquals(7.25, SkillValues.cooldownSeconds(bone, 1), 0);
        assertEquals(5.25, SkillValues.cooldownSeconds(bone, 5), 0);
        assertEquals(8, SkillValues.cooldownSeconds(obj(skills("stray"), "pierce_lance"), 5), 0);
        assertEquals(7.5, SkillValues.cooldownSeconds(obj(skills("spider_jockey"), "shaft"), 5), 0);
    }

    @Test public void bowAndCrossbowUsersKeepOneWarningClockPerLearnedSkill() throws IOException {
        for (var hero : new String[]{"skeleton", "spider_jockey", "pillager"}) {
            int count = 0;
            for (var row : skills(hero).entrySet()) {
                var skill = row.getValue().getAsJsonObject();
                int slot = integer(skill, "slot", 0);
                if (slot == 0) continue;
                count++;
                String id = hero + "/" + row.getKey();
                var frame = FrameProfile.of(skill);
                int delay = integer(obj(skill, "area"), "delay", 0);
                int cast = SkillPresentation.castWindup(skill);
                assertEquals(id, delay > 0 ? "area" : "cast", frame.windupSource());
                assertEquals(id, delay + cast, frame.windupTicks());
                int releaseMs = switch (id) {
                    // These clips have authored muzzle events between legacy ticks.
                    case "skeleton/draw" -> 60;
                    case "pillager/powder_bolt" -> 190;
                    case "pillager/quick_slide" -> 40;
                    default -> (delay + cast) * 50;
                };
                assertEquals(id, releaseMs, frame.windupMs());
                assertTrue(id, frame.animRecoveryMs() > frame.logicRecoveryMs());
                assertEquals(id, slot == 4 ? 3 : 5, SkillValues.learnedMaxRank(slot - 1, skill));
            }
            assertEquals(hero, 4, count);
        }
    }
}
