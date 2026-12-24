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
        assertEquals(1, effects.size());
        assertEquals("jockey_pounce_net", str(effects.get(0).getAsJsonObject(), "type", ""));
    }

    @Test public void webDoesNotRequireAnOwnedTrapMarkOrRefreshOnRepeatContact() throws IOException {
        var spells = skills();
        assertEquals("jockey_web_swing", str(array(obj(spells, "shaft"), "effects").get(0).getAsJsonObject(), "type", ""));
        assertEquals("jockey_wall_perch", str(array(obj(spells, "shove"), "effects").get(0).getAsJsonObject(), "type", ""));
        assertEquals("jockey_pounce_net", str(array(obj(spells, "draw"), "effects").get(0).getAsJsonObject(), "type", ""));
        assertEquals("jockey_hunt_field", str(array(obj(spells, "palisade"), "effects").get(0).getAsJsonObject(), "type", ""));
        assertEquals("once", str(obj(obj(spells, "draw"), "area"), "hit", ""));
    }
}
