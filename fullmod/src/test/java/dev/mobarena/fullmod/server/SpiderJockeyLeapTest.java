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

    @Test public void webIsLeftAtTakeoffAndSlowsOnceOnDamage() throws IOException {
        JsonObject leap = obj(skills(), "draw"), area = obj(leap, "area");
        assertTrue(TargetCastRules.freeTakeoff(leap));
        assertEquals(36, integer(area, "duration", 0));
        assertEquals("once", str(area, "hit", ""));
        Vec3 forward = new Vec3(0, 0, 1);
        double distance = num(obj(leap, "travel"), "distance", 0);
        assertEquals(5, distance, 0);
        assertTrue(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, forward, forward.scale(1.79), 0));
        assertFalse(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, forward, forward.scale(1.81), 0));
        assertFalse(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, forward, forward.scale(distance), 0));
        var effects = array(leap, "effects");
        assertEquals(2, effects.size());
        var slow = effects.get(1).getAsJsonObject();
        assertEquals("slow", str(slow, "key", ""));
        assertFalse(bool(slow, "oncePerCast", false));
        assertTrue(bool(slow, "requireHit", false));
        assertEquals(28, integer(slow, "duration", 0));
        assertEquals(.35, ranked(slow, 5, 0, 0), 1e-6);
    }

    @Test public void webDoesNotRequireAnOwnedTrapMarkOrRefreshOnRepeatContact() throws IOException {
        var spells = skills();
        var effects = array(obj(spells, "draw"), "effects");
        var damage = effects.get(0).getAsJsonObject();
        var slow = effects.get(1).getAsJsonObject();
        assertEquals("damage", str(damage, "type", ""));
        assertEquals("physical", str(damage, "key", ""));
        assertEquals(93, ranked(damage, 1, 100, 0), 1e-6);
        assertEquals(157, ranked(damage, 5, 100, 0), 1e-6);
        assertEquals("slow", str(slow, "key", ""));
        assertTrue(bool(slow, "requireHit", false));
        assertFalse(slow.has("condition"));
        assertTrue(array(obj(spells, "shove"), "effects").asList().stream()
                .anyMatch(e -> "mark".equals(str(e.getAsJsonObject(), "key", ""))));
        assertTrue(effects.asList().stream().noneMatch(e -> "mark".equals(str(e.getAsJsonObject(), "key", ""))));
        assertEquals("once", str(obj(obj(spells, "draw"), "area"), "hit", ""));
        UUID owner = new UUID(0, 1), first = new UUID(0, 2), second = new UUID(0, 3);
        var completed = new HashSet<ArenaSkills.EffectTarget>();
        for (int i = 0; i < 2; i++) {
            var effect = effects.get(i).getAsJsonObject();
            assertEquals("enemy", str(effect, "target", ""));
            assertFalse(bool(effect, "onceAcrossTargets", false));
            assertTrue(completed.add(ArenaSkills.EffectTarget.once(effect, i, owner, first)));
            assertFalse(completed.add(ArenaSkills.EffectTarget.once(effect, i, owner, first)));
            assertTrue(completed.add(ArenaSkills.EffectTarget.once(effect, i, owner, second)));
        }
    }
}
