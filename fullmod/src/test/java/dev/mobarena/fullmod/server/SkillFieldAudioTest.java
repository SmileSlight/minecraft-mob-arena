package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.junit.Test;
import static org.junit.Assert.*;

public final class SkillFieldAudioTest {
    private static JsonObject skill(String id) throws IOException {
        String[] path = id.split("/");
        try (var in = SkillFieldAudioTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/professions/" + path[0] + ".json")) {
            assertNotNull(id, in);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("skills").getAsJsonObject(path[1]);
        }
    }

    @Test public void actualFieldHasOneImpactAndOneTailEvenIfEmptyOrScannedTwice() throws IOException {
        for (String id : new String[]{"bee/flower", "pillager/smokescreen", "ender_dragon/cloud",
                "wither/storm", "magma_cube/caldera", "guardian/thread"}) {
            var bed = SkillFieldAudio.of(skill(id));
            assertNotNull(id, bed);
            assertFalse(id, bed.loopDue(99));
            assertFalse(id, bed.finish()); // An interrupted warning never opens a field.
            assertTrue(id, bed.begin());
            assertFalse(id, bed.begin());
            assertTrue(id, bed.loopDue(100));
            assertFalse(id, bed.loopDue(100)); // Pause or another damage scan at the same instant.
            int interval = EngineClock.msToTicks(800);
            assertFalse(id, bed.loopDue(100 + interval - 1));
            assertTrue(id, bed.loopDue(100 + interval));
            assertTrue(id, bed.finish());
            assertFalse(id, bed.finish());
            assertFalse(id, bed.loopDue(100 + 2L * interval));
        }
    }

    @Test public void targetSelectorsNeverPlayTheirOwnPhantomImpactOrTail() throws IOException {
        for (String id : new String[]{"creeper/spark", "creeper/leap", "ender_dragon/breath",
                "ender_dragon/glide", "illusioner/q", "bogged/w", "bogged/r", "parched/w",
                "wither_skeleton/sentence"})
            assertNull(id, SkillFieldAudio.of(skill(id)));
    }

    @Test public void oneShotAndPersistentFieldsKeepOnlyTheAuthoredStages() throws IOException {
        var arrow = SkillFieldAudio.of(skill("parched/r"));
        assertTrue(arrow.begin());
        assertFalse(arrow.loopDue(0));
        assertFalse(arrow.finish());
        var frost = SkillFieldAudio.of(skill("stray/thaw"));
        assertFalse(frost.begin());
        assertTrue(frost.loopDue(0));
        assertTrue(frost.finish());
        var wing = SkillFieldAudio.of(skill("ender_dragon/landed_jaws"));
        assertFalse(wing.begin());
        assertFalse(wing.loopDue(0));
        assertTrue(wing.finish());
    }
}
