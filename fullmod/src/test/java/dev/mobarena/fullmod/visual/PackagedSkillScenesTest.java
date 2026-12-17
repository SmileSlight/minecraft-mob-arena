package dev.mobarena.fullmod.visual;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

public class PackagedSkillScenesTest {
    @Test public void shippedScenesPassTheSameAllOrNothingCheckUsedOnClientReload() throws IOException {
        try (var input = PackagedSkillScenesTest.class.getResourceAsStream("/assets/mobarena/native_skill_scenes.json")) {
            assertNotNull(input);
            var art = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
            NativeSceneSchema.check(art);
            var statuses = art.getAsJsonObject("statuses");
            for (String id : List.of("zombie_rush", "stray_frost_step")) {
                assertTrue(id, statuses.has(id));
                var status = statuses.getAsJsonObject(id);
                assertFalse(id, status.has("hidden") && status.get("hidden").getAsBoolean());
                // Even procedural attachments need all six stage arrays, including the empty ones.
                var stages = status.getAsJsonObject("stages");
                var impact = stages.remove("impact");
                assertThrows(id, IllegalArgumentException.class, () -> NativeSceneSchema.check(art));
                stages.add("impact", impact);
            }
        }
    }
}
