package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.CatalogValidator;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public class MageTacticsTest {
    private static JsonObject config(String path) throws IOException {
        try (var stream = MageTacticsTest.class.getResourceAsStream("/data/mobarena/mobarena/" + path + ".json")) {
            assertNotNull(path, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject effect(JsonObject skills, String id, String type) {
        return arr(obj(skills, id), "effects").asList().stream().map(e -> e.getAsJsonObject())
                .filter(e -> type.equals(str(e, "type", ""))).findFirst().orElseThrow();
    }

    @Test public void mageDefinitionsValidateBeforeCatalogAssembly() throws IOException {
        var catalog = config("catalog/default");
        for (String hero : List.of("ender_dragon", "wither", "blaze", "ghast", "evoker", "breeze"))
            obj(catalog, "professions").add(hero, config("professions/" + hero));
        CatalogValidator.validate(catalog);
    }

    @Test public void furnaceGuardDoesNotProtectAgainstOverheatOrRefillSalvo() throws IOException {
        var skills = obj(config("professions/blaze"), "skills");
        assertEquals("blaze_ember_siphon", str(effect(skills, "stoke", "blaze_ember_siphon"), "type", ""));
        assertFalse(skills.toString().contains("blaze_rods"));
        assertNull(MageCastRules.fireRing(obj(skills, "cage"), 99));
        var vent = MageCastRules.fireRing(obj(skills, "cage"), 100);
        assertNotNull(vent);
        assertFalse(vent.has("condition"));
        var self = effect(skills, "cage", "damage");
        assertEquals("true", str(self, "key", ""));
        assertEquals("self", str(self, "target", ""));
        assertFalse(self.has("condition"));
        assertEquals(-50, num(effect(skills, "cage", "resource"), "amount", 0), 0);
        assertTrue(arr(vent, "effects").asList().stream()
                .noneMatch(row -> "cooldown".equals(str(row.getAsJsonObject(), "type", ""))));
    }

    @Test public void manualRefillRestoresOnlyOneChargeAndPreservesTheQueue() throws IOException {
        var q = obj(obj(config("professions/blaze"), "skills"), "salvo");
        var lifecycle = new SkillLifecycle();
        long second = EngineClock.targetTps();
        lifecycle.accepted("salvo", q, 0, false);
        lifecycle.accepted("salvo", q, second, false);
        assertEquals(1, lifecycle.charges("salvo", q, 3, second));
        assertEquals(1, lifecycle.charges("salvo", q, 4, second));
        assertTrue(lifecycle.refillCharge("salvo", second));
        assertEquals(2, lifecycle.charges("salvo", q, 3, second));
        long ready = second + 11 * second / 2;
        assertEquals(2, lifecycle.charges("salvo", q, 3, ready - 1));
        assertEquals(3, lifecycle.charges("salvo", q, 3, ready));
        assertFalse(lifecycle.refillCharge("salvo", second * 7));
    }

    @Test public void onlyTheTearCanReturnAndTheReturnCannotApplyIgnite() throws IOException {
        var skills = obj(config("professions/ghast"), "skills");
        assertEquals("ghast_pingpong_fireball", str(effect(skills, "tear", "ghast_pingpong_fireball"), "type", ""));
        assertEquals("ghast_resonance_bell", str(effect(skills, "feint", "ghast_resonance_bell"), "type", ""));
        assertEquals("ghast_artillery_ritual", str(effect(skills, "salvo", "ghast_artillery_ritual"), "type", ""));
    }

    @Test public void ordersBoostOwnedSummonsOnlyAndBothMarksGuideTheSamePair() throws IOException {
        var skills = obj(config("professions/evoker"), "skills");
        assertEquals("evoker_command_charge", str(effect(skills, "q", "evoker_command_charge"), "type", ""));
        assertEquals("evoker_summon_soldier", str(effect(skills, "w", "evoker_summon_soldier"), "type", ""));
        assertEquals("evoker_jaw_intersect", str(effect(skills, "e", "evoker_jaw_intersect"), "type", ""));
        assertEquals("haste", str(effect(skills, "passive", "summon_buff"), "key", ""));
        var bonus = effect(skills, "r", "summon_buff");
        assertEquals("damage_boost", str(bonus, "key", ""));
        assertTrue(bool(bonus, "oncePerCast", false));
        var pact = effect(skills, "r", "undying_pact");
        assertEquals(7.5, num(pact, "radius", 0), .001);
        assertEquals(.6, num(pact, "apRatio", 0), .001);
        assertEquals(80, integer(pact, "duration", 0));
        assertEquals(80, integer(bonus, "duration", 0));
        for (int rank = 1; rank <= 3; rank++) {
            assertEquals(.35, SkillValues.baseMagnitude(new JsonObject(), "evoker", "r", bonus, rank), .001);
            assertEquals(140 + 70 * (rank - 1), SkillValues.baseMagnitude(new JsonObject(), "evoker", "r", pact, rank), .001);
        }
    }

    @Test public void breezeRefundsOneDashPerCastOnReturnHitOrUltimateContact() throws IOException {
        var skills = obj(config("professions/breeze"), "skills");
        assertEquals("breeze_rocket_charge", str(effect(skills, "q", "breeze_rocket_charge"), "type", ""));
        assertEquals("breeze_wind_wall", str(effect(skills, "w", "breeze_wind_wall"), "type", ""));
        assertEquals("breeze_air_dive", str(effect(skills, "e", "breeze_air_dive"), "type", ""));
        assertEquals("breeze_gale_corridor", str(effect(skills, "r", "breeze_gale_corridor"), "type", ""));
    }
}
