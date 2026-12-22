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
                "wither/storm", "magma_cube/caldera", "guardian/thread",
                "stray/icicle_hail", "bogged/mire_flask", "parched/vitrified_rain"}) {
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
        for (String id : new String[]{"ender_dragon/breath", "ender_dragon/glide", "wither_skeleton/sentence",
                "stray/permafrost_chain", "bogged/bog_ambush", "bogged/toxic_expunge",
                "parched/ricochet_slug", "parched/solar_barrage",
                "illusioner/pierce_prism", "illusioner/phantom_rend", "illusioner/magic_box_call",
                "creeper/terrify_hiss", "creeper/gunpowder_siphon", "creeper/creeper_crowstorm",
                "charged_creeper/thundering_smash", "charged_creeper/frenzied_maul",
                "charged_creeper/sky_splitter", "charged_creeper/stormbringer_leap"})
            assertNull(id, SkillFieldAudio.of(skill(id)));
    }

    @Test public void damagePulsesDoNotReplayTheSiphonFinisherOrThunderSlam() throws IOException {
        for (String id : new String[]{"creeper/gunpowder_siphon", "charged_creeper/thundering_smash"}) {
            var source = skill(id);
            assertTrue(id, CombatSounds.custom(source, "impact"));
            assertNull(id, CombatSounds.hitPhase(source));
        }
        assertEquals("hit", CombatSounds.hitPhase(skill("charged_creeper/sky_splitter")));
        var legacy = JsonParser.parseString("{\"sounds\":{\"impact\":\"mobarena:test.impact\"}}").getAsJsonObject();
        assertEquals("impact", CombatSounds.hitPhase(legacy));
    }

    @Test public void oneShotAndPersistentFieldsKeepOnlyTheAuthoredStages() throws IOException {
        var arrow = SkillFieldAudio.of(skill("drowned/tines"));
        assertTrue(arrow.begin());
        assertFalse(arrow.loopDue(0));
        assertFalse(arrow.finish());
        var grove = SkillFieldAudio.of(skill("panda/grove"));
        assertFalse(grove.begin());
        assertTrue(grove.loopDue(0));
        assertTrue(grove.finish());
        var wing = SkillFieldAudio.of(skill("ender_dragon/landed_jaws"));
        assertFalse(wing.begin());
        assertFalse(wing.loopDue(0));
        assertTrue(wing.finish());
    }
}
