package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillPresentation;
import dev.mobarena.fullmod.data.SkillValues;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public class ExpansionBowTest {
    private static JsonObject hero(String id) throws IOException {
        try (var stream = ExpansionBowTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/professions/" + id + ".json")) {
            assertNotNull(id, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject effect(JsonObject skill, String type, String key) {
        return arr(skill, "effects").asList().stream().map(row -> row.getAsJsonObject())
                .filter(row -> str(row, "type", "").equals(type) && str(row, "key", "").equals(key))
                .findFirst().orElseThrow();
    }

    private static void reward(JsonObject effect, String condition) {
        assertEquals("self", str(effect, "target", ""));
        assertTrue(bool(effect, "oncePerCast", false));
        assertFalse(ArenaSkills.EffectTarget.eligible(effect, true, false));
        assertTrue(ArenaSkills.EffectTarget.eligible(effect, false, true));
        assertFalse(ArenaSkills.EffectTarget.impactMark(effect));
        assertEquals(condition, str(obj(effect, "condition"), "type", ""));
    }

    @Test public void castFramesAndTelegraphsUseOneWindup() throws IOException {
        for (String id : List.of("vindicator", "husk")) {
            var h = hero(id);
            var skills = obj(h, "skills");
            assertEquals(5, skills.size());
            var passive = obj(skills, "passive");
            assertEquals("attack", str(passive, "trigger", ""));
            assertTrue(bool(passive, "hostileTrigger", false));
            assertEquals(4, integer(passive, "maxRank", 0));
            double cost = 0;
            for (String name : List.of("q", "w", "e", "r")) {
                var skill = obj(skills, name);
                var frame = FrameProfile.of(skill);
                assertNotNull(id + "/" + name, frame);
                int delay = integer(obj(skill, "area"), "delay", 0);
                String source = id + "/" + name;
                int windupTicks = delay + SkillPresentation.castWindup(skill);
                assertEquals(source, windupTicks, frame.windupTicks());
                int windupMs = switch (source) {
                    case "vindicator/q" -> 220;
                    case "husk/q" -> 190;
                    case "husk/e" -> 160;
                    default -> windupTicks * 50;
                };
                assertEquals(source, windupMs, frame.windupMs());
                assertEquals(source, delay > 0 ? "area" : "cast", frame.windupSource());
                assertTrue(frame.animRecoveryMs() > frame.logicRecoveryMs());
                cost += num(skill, "cost", 0);
            }
            assertTrue(cost <= num(obj(h, "resource"), "max", 0));
            for (int rank = 1; rank <= 3; rank++)
                assertEquals(1 + rank * 5, SkillValues.requiredLevel(3, rank, obj(skills, "r")));
        }
    }

    private static boolean inside(JsonObject area, double along, double side) {
        return PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, new Vec3(1, 0, 0), new Vec3(along, 0, side), 0);
    }

    @Test public void vindicatorRewardsOuterAxeHitsAndExecutesOnlyLowHealthTargets() throws IOException {
        var s = obj(hero("vindicator"), "skills");
        var passive = obj(s, "passive");
        // The first axe must not proc its own chase bonus.
        assertEquals("haste", str(arr(passive, "effects").get(0).getAsJsonObject(), "key", ""));
        assertEquals("armor_break", str(obj(effect(passive, "buff", "haste"), "condition"), "key", ""));
        assertEquals("armor_break", str(arr(passive, "effects").get(1).getAsJsonObject(), "key", ""));
        var axe = obj(s, "q");
        var heal = effect(axe, "heal", "");
        reward(heal, "distance_at_least");
        assertEquals(2.2, num(obj(heal, "condition"), "value", 0), 0);
        assertEquals(obj(heal, "condition"), obj(arr(axe, "effects").get(1).getAsJsonObject(), "condition"));
        var damage = effect(obj(s, "r"), "damage", "true");
        assertEquals("health_below", str(obj(damage, "condition"), "type", ""));
        assertEquals(.35, num(obj(damage, "condition"), "value", 0), 0);
        double missing = 2000 * num(obj(damage, "scaling"), "targetMissingHealth", 0);
        assertEquals(240, ArenaSkills.capMonsterScaling(damage, false, missing), 0);
        var capped = damage.deepCopy();
        capped.addProperty("monsterPercentCap", 125);
        assertEquals(125, ArenaSkills.capMonsterScaling(capped, false, missing), 0);
        assertEquals(240, ArenaSkills.capMonsterScaling(capped, true, missing), 0);
        var refund = effect(obj(s, "r"), "cooldown", "r");
        reward(refund, "health_below");
        assertEquals(.22, num(obj(refund, "condition"), "value", 0), 0);
        assertEquals(.70, num(refund, "percent", 0), 0);
    }

    @Test public void huskGatesSustainAndChecksWoundsBeforeRefreshingThem() throws IOException {
        var h = hero("husk");
        assertTrue(bool(obj(h, "weapon"), "unarmed", false));
        var s = obj(h, "skills");
        var bite = arr(obj(s, "q"), "effects");
        var heal = bite.get(1).getAsJsonObject();
        var enhanced = bite.get(3).getAsJsonObject();
        assertEquals("heal", str(heal, "type", ""));
        assertEquals("heal", str(enhanced, "type", ""));
        reward(heal, "");
        reward(enhanced, "own_area");
        assertEquals("w", str(obj(enhanced, "condition"), "key", ""));
        assertEquals(obj(enhanced, "condition"), obj(bite.get(2).getAsJsonObject(), "condition"));
        var pool = obj(s, "w");
        var root = effect(pool, "buff", "root");
        assertEquals("grievous", str(obj(root, "condition"), "key", ""));
        var effects = arr(pool, "effects").asList();
        assertTrue(effects.indexOf(root) < effects.indexOf(effect(pool, "buff", "grievous")));
        var storm = obj(s, "r");
        assertEquals("follow", str(obj(storm, "area"), "anchor", ""));
        assertTrue(bool(effect(storm, "buff", "weaken"), "requireHit", false));
        assertTrue(bool(effect(storm, "buff", "grievous"), "requireHit", false));
    }

    @Test public void sandstormPulsesFiveTimesInsideItsVisibleBounds() throws IOException {
        var area = obj(obj(obj(hero("husk"), "skills"), "r"), "area");
        assertEquals("repeat", str(area, "hit", ""));
        int duration = integer(area, "duration", 0) - integer(area, "delay", 0);
        assertEquals(80, duration);
        assertEquals(16, integer(area, "every", -1));
        assertEquals(5, duration / integer(area, "every", -1));
        assertTrue(inside(area, 4.4, 0));
        assertFalse(inside(area, 4.41, 0));
    }
}
