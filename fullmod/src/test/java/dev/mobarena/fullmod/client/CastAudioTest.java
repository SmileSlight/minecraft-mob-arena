package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.*;

public final class CastAudioTest {
    private static JsonObject read(String file) throws IOException {
        try (var in = CastAudioTest.class.getResourceAsStream("/data/mobarena/mobarena/" + file + ".json")) {
            assertNotNull(file, in);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test public void customServerAudioSuppressesDefaultLocalLayersOnAllHeroesAndSkills() throws IOException {
        int skills = 0;
        for (String hero : read("catalog/default").getAsJsonObject("professions").keySet()) {
            var definition = read("professions/" + hero);
            assertTrue(hero, CastAudio.serverVoice(definition, "release"));
            assertTrue(hero, CastAudio.serverVoice(definition, "hit"));
            for (var row : definition.getAsJsonObject("skills").entrySet()) {
                var action = row.getValue().getAsJsonObject();
                if (!action.has("sounds")) continue;
                skills++;
                assertTrue(hero + "/" + row.getKey(), CastAudio.serverVoice(action, "release"));
                for (String key : action.getAsJsonObject("sounds").keySet())
                    assertTrue(hero + "/" + row.getKey() + "/" + key, CastAudio.serverVoice(action, key));
            }
        }
        assertEquals(218, skills);
    }

    @Test public void nonCustomAndUnspecifiedPhasesKeepTheirOriginalFallback() {
        var action = JsonParser.parseString("""
                {"sounds":{"cast":{"sound":"mobarena:bee.r.release"},"hit":"minecraft:block.glass.hit","windup":""}}
                """).getAsJsonObject();
        assertTrue(CastAudio.serverVoice(action, "release"));
        assertFalse(CastAudio.serverVoice(action, "hit"));
        assertFalse(CastAudio.serverVoice(action, "windup"));
        assertFalse(CastAudio.serverVoice(action, "end"));
        assertFalse(CastAudio.serverVoice(null, "hit"));
    }
}
