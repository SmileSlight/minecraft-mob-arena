package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.TargetCastRules;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.UUID;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.data.DataJson.*;
import static org.junit.Assert.*;

public class SpiderJockeyLeapTest {
    private static JsonObject skills() throws IOException {
        try (var file = SpiderJockeyLeapTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/professions/spider_jockey.json")) {
            assertNotNull(file);
            return obj(JsonParser.parseReader(new InputStreamReader(file, StandardCharsets.UTF_8))
                    .getAsJsonObject(), "skills");
        }
    }

    @Test public void webIsLeftAtTakeoffAndOnlySlowRefreshes() throws IOException {
        JsonObject leap = obj(skills(), "draw"), area = obj(leap, "area");
        assertTrue(TargetCastRules.freeTakeoff(leap));
        assertEquals(36, integer(area, "duration", 0));
        assertEquals("repeat", str(area, "hit", ""));
        Vec3 forward = new Vec3(0, 0, 1);
        double distance = num(obj(leap, "travel"), "distance", 0);
        assertEquals(5, distance, 0);
        assertTrue(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, forward, forward.scale(1.79), 0));
        assertFalse(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, forward, forward.scale(1.81), 0));
        assertFalse(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, forward, forward.scale(distance), 0));
        var effects = array(leap, "effects");
        var slow = effects.get(2).getAsJsonObject();
        assertEquals("slow", str(slow, "key", ""));
        assertFalse(bool(slow, "oncePerCast", false));
        assertFalse(bool(slow, "requireHit", false));
        assertEquals(8, integer(slow, "duration", 0));
        assertEquals(.32, ranked(slow, 5, 0, 0), 1e-6);
    }

    @Test public void trapOwnerAndFirstDamageGateTheSnareSeparatelyForEachEnemy() throws IOException {
        var spells = skills();
        var effects = array(obj(spells, "draw"), "effects");
        var damage = effects.get(0).getAsJsonObject();
        var snare = effects.get(1).getAsJsonObject();
        assertEquals("damage", str(damage, "type", ""));
        assertEquals("physical", str(damage, "key", ""));
        assertEquals(45, ranked(damage, 1, 100, 0), 1e-6);
        assertEquals(85, ranked(damage, 5, 100, 0), 1e-6);
        assertEquals("root", str(snare, "key", ""));
        assertEquals(13, integer(snare, "duration", 0));
        assertTrue(bool(snare, "requireHit", false));
        var condition = obj(snare, "condition");
        assertEquals("target", str(condition, "subject", ""));
        assertEquals("owned_buff", str(condition, "type", ""));
        String key = str(condition, "key", "");
        assertEquals("mark", key);
        assertTrue(array(obj(spells, "shove"), "effects").asList().stream()
                .anyMatch(e -> key.equals(str(e.getAsJsonObject(), "key", ""))));
        assertTrue(effects.asList().stream().noneMatch(e -> key.equals(str(e.getAsJsonObject(), "key", ""))));
        UUID owner = new UUID(0, 1), first = new UUID(0, 2), second = new UUID(0, 3);
        var completed = new HashSet<ArenaSkills.EffectTarget>();
        for (int i = 0; i < 2; i++) {
            var effect = effects.get(i).getAsJsonObject();
            assertEquals("enemy", str(effect, "target", ""));
            assertTrue(bool(effect, "oncePerCast", false));
            assertTrue(completed.add(ArenaSkills.EffectTarget.once(effect, i, owner, first)));
            assertFalse(completed.add(ArenaSkills.EffectTarget.once(effect, i, owner, first)));
            assertTrue(completed.add(ArenaSkills.EffectTarget.once(effect, i, owner, second)));
        }
    }
}
