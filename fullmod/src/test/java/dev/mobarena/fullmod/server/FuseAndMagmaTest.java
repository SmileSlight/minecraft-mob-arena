package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.SkillValues;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class FuseAndMagmaTest {
    private static JsonObject hero(String id) throws IOException {
        try (var stream = FuseAndMagmaTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/professions/" + id + ".json")) {
            assertNotNull(id, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject effect(JsonObject skill, String type, String key) {
        return arr(skill, "effects").asList().stream().map(e -> e.getAsJsonObject())
                .filter(e -> type.equals(str(e, "type", "")) && key.equals(str(e, "key", "")))
                .findFirst().orElseThrow(() -> new AssertionError(type + " " + key));
    }

    @Test public void magmaSplitRequiresALethalHitAndReformsOnlyFromSurvivingCores() {
        assertFalse(V19SignatureMechanics.lethal(149.9, 120, 30, false));
        assertTrue(V19SignatureMechanics.lethal(150, 120, 30, false));
        assertTrue(V19SignatureMechanics.lethal(120, 120, 30, true));
        assertFalse(V19SignatureMechanics.lethal(119.9, 120, 30, true));
        assertFalse(V19SignatureMechanics.lethal(10, 0, 0, false));
        for (int survivors = 0; survivors <= 3; survivors++) {
            assertEquals(200 * survivors, V19SignatureMechanics.rebirthHealth(1250, survivors), .001f);
        }
        assertEquals(600, V19SignatureMechanics.rebirthHealth(1250, 4), .001f);
    }

    @Test public void magmaJumpArrivesBeforeLandingCheckAndBothHitsDealMagicDamage() throws IOException {
        var skills = obj(hero("magma_cube"), "skills");
        var jump = obj(skills, "spring");
        var travel = obj(jump, "travel");
        var landing = obj(jump, "area");
        assertEquals(4.6, num(travel, "distance", 0) * SkillValues.movementScale(jump), .001);
        assertEquals(8, integer(travel, "ticks", 0));
        assertEquals(9, integer(landing, "delay", -1));
        assertEquals(450, FrameProfile.of(jump).windupMs());
        assertEquals(.34, num(effect(jump, "damage", "magic"), "apRatio", 0), .001);
        assertTrue(integer(landing, "duration", 0) > integer(landing, "delay", 0));
        var smash = obj(skills, "splash");
        assertEquals(jump.get("linkedPassive"), smash.get("linkedPassive"));
        var wave = effect(smash, "damage", "magic");
        assertEquals(.03, num(obj(wave, "scaling"), "ownerMaxHealth", 0), .0001);
        assertEquals(.52, num(wave, "apRatio", 0), .0001);
        assertEquals("once", str(obj(smash, "area"), "hit", ""));
        assertEquals(13, integer(effect(smash, "buff", "stun"), "duration", 0));
        assertEquals(0, integer(obj(skills, "vent"), "healthCost", 0));
        var pool = obj(skills, "caldera");
        assertEquals("once", str(obj(pool, "area"), "hit", ""));
        assertEquals(145, integer(effect(pool, "damage", "magic"), "amount", 0));
        assertEquals(60, integer(effect(pool, "buff", "exposed"), "duration", 0));
        var split = effect(pool, "split_rebirth", "");
        assertTrue(V19SignatureMechanics.EFFECT_TYPES.contains("split_rebirth"));
        assertTrue(bool(split, "oncePerCast", false));
        assertEquals("self", str(split, "target", ""));
    }
}
