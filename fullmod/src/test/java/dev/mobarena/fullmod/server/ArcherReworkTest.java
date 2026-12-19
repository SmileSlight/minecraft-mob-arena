package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.DataJson;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillPresentation;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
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
        var draw = effect(obj(spells, "draw"), "skeleton_draw");
        assertEquals(70, integer(draw, "duration", 0));
        assertEquals(.56, DataJson.ranked(draw, 5, 0, 0), 1e-6);
        var arrow = obj(spells, "draw_impact");
        assertEquals(3, integer(arrow, "learnedRankSlot", 0));
        assertEquals(32, DataJson.ranked(effect(arrow, "physical"), 5, 100, 0), 1e-6);
        checkField(obj(spells, "palisade"), 10, 1);
    }

    @Test public void strayWallScalesOnTheGridAndTheIceTombHasNoSafeCore() throws IOException {
        var spells = skills("stray");
        var wall = obj(spells, "iceblind");
        assertEquals(150, FrameProfile.of(wall).windupMs());
        assertEquals(3, SkillPresentation.castWindup(wall));
        int[] widths = {4, 5, 5, 6, 6};
        for (int rank = 1; rank <= 5; rank++)
            assertEquals(widths[rank - 1], SkillShapeGeometry.wallWidth(effect(wall, "terrain"), rank));
        var tomb = obj(spells, "thaw");
        checkField(tomb, 11, 1);
        var area = obj(tomb, "area");
        var forward = new Vec3(0, 0, 1);
        assertTrue(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, forward, Vec3.ZERO, .65));
        assertTrue(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, forward, forward.scale(3.25), .65));
        assertFalse(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, forward, forward.scale(3.26), .65));
        assertEquals(.25, num(effect(tomb, "attack_slow"), "amount", 0), 1e-6);
        assertEquals(337, DataJson.ranked(effect(tomb, "magic"), 3, 100, 300), 1e-6);
    }

    @Test public void frostArrowRequiresAnExistingSlowAndStopsAfterThreeHits() throws IOException {
        var spells = skills("stray");
        var shot = obj(spells, "fletch");
        var area = obj(shot, "area");
        var rules = ProjectileRules.of(area, false);
        assertEquals(24, num(area, "speed", 0) * EngineClock.LEGACY_TPS, 1e-6);
        assertFalse(rules.stopsAfter(1));
        assertTrue(rules.stopsAfter(2));
        var effects = arr(shot, "effects").asList();
        for (String key : new String[]{"magic", "grounded"}) {
            var effect = effect(shot, key);
            assertEquals("slow", str(obj(effect, "condition"), "key", ""));
            assertTrue(effects.indexOf(effect) < effects.indexOf(effect(shot, "slow")));
        }
        assertEquals(15, integer(effect(shot, "grounded"), "duration", 0));
        var snare = effect(shot, "root");
        assertTrue(bool(snare, "requireHit", false));
        assertTrue(effects.indexOf(snare) < effects.indexOf(effect(shot, "slow")));
        var gate = obj(snare, "condition");
        assertEquals("all", str(gate, "type", ""));
        assertEquals(obj(effect(shot, "grounded"), "condition"), arr(gate, "children").get(0));
        var wall = arr(gate, "children").get(1).getAsJsonObject();
        assertEquals("solid_wall_nearby", str(wall, "type", ""));
        assertEquals("target", str(wall, "subject", ""));
        assertEquals(.65, num(wall, "value", 0), 1e-6);
        assertEquals(15, integer(snare, "duration", 0));
        assertEquals(3, integer(obj(spells, "frost_third_hit"), "attackEvery", 0));
        assertEquals(2, SkillValues.cooldownSeconds(obj(spells, "rime"), 1), 0);
    }

    @Test public void webTrapArmsForTwelveSecondsAndCorridorHitsThreeTimes() throws IOException {
        var spells = skills("spider_jockey");
        var trap = obj(spells, "shove");
        checkField(trap, 6, 240);
        assertTrue(bool(obj(trap, "area"), "consumeOnHit", false));
        assertEquals(60, integer(effect(trap, "mark"), "duration", 0));
        assertEquals(18, integer(effect(trap, "tether"), "duration", 0));
        var jump = obj(spells, "draw");
        assertEquals(36, integer(obj(jump, "area"), "duration", 0));
        assertEquals(.32, DataJson.ranked(effect(jump, "slow"), 5, 0, 0), 1e-6);
        var web = obj(spells, "palisade");
        checkField(web, 4, 60);
        var area = obj(web, "area");
        assertEquals(20, integer(area, "every", 0));
        assertEquals("repeat", str(area, "hit", ""));
        var forward = new Vec3(0, 0, 1);
        assertTrue(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, forward, new Vec3(1.3, 0, 12), 0));
        assertFalse(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, forward, new Vec3(1.31, 0, 12), 0));
        assertEquals(.34, num(effect(web, "slow"), "amount", 0), 1e-6);
        var mark = effect(web, "mark");
        assertTrue(bool(mark, "oncePerCast", false));
        assertFalse(bool(mark, "onceAcrossTargets", false));
        assertTrue(bool(mark, "requireHit", false));
        assertEquals(50, integer(mark, "duration", 0));
    }

    @Test public void allThreeArrowsGainCooldownRanks() throws IOException {
        var bone = obj(skills("skeleton"), "shaft");
        assertEquals(7.25, SkillValues.cooldownSeconds(bone, 1), 0);
        assertEquals(5.25, SkillValues.cooldownSeconds(bone, 5), 0);
        assertEquals(5, SkillValues.cooldownSeconds(obj(skills("stray"), "fletch"), 5), 0);
        assertEquals(6, SkillValues.cooldownSeconds(obj(skills("spider_jockey"), "shaft"), 5), 0);
    }

    @Test public void allSixBowsUseOneWarningClockPerLearnedSkill() throws IOException {
        for (var hero : new String[]{"skeleton", "stray", "spider_jockey", "pillager", "bogged", "parched"}) {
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
                    case "stray/fletch" -> 280;
                    case "stray/snowshoe" -> 260;
                    case "pillager/powder_bolt" -> 175;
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
