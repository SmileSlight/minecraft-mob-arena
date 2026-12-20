package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;
import static dev.mobarena.fullmod.server.ArenaJson.*;

public final class TankBalanceTest {
    private JsonObject skills(String hero) throws IOException {
        try (var stream = getClass().getResourceAsStream(
                "/data/mobarena/mobarena/professions/" + hero + ".json")) {
            assertNotNull(hero, stream);
            var data = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            return obj(data, "skills");
        }
    }

    private static JsonObject effect(JsonObject skill, String key) {
        for (var row : arr(skill, "effects")) {
            var value = row.getAsJsonObject();
            if (key.equals(str(value, "key", str(value, "type", "")))) return value;
        }
        throw new AssertionError("Missing effect " + key);
    }

    @Test public void chargedCreeperHasIndependentArcPullAndStormRangesWithoutFuseCosts() throws IOException {
        var skills = skills("charged_creeper");
        var shield = obj(skills, "defuse");
        var storm = obj(skills, "overload");
        var pull = effect(shield, "magnetic_ion_field");
        var cloud = effect(storm, "living_thunderstorm");
        var arc = effect(obj(skills, "spark"), "ball_lightning_arc");
        assertEquals(4.4, num(pull, "radius", 0), .001);
        assertEquals(4.6, num(cloud, "radius", 0), .001);
        assertEquals(80, integer(cloud, "duration", 0));
        assertEquals(8.2, num(arc, "length", 0), .001);
        assertEquals(4.6, num(arc, "radius", 0), .001);
        for (var spell : List.of(obj(skills, "spark"), shield, storm)) {
            assertFalse(spell.has("consumeBuff"));
            assertEquals(0, num(spell, "cost", -1), 0);
            assertEquals(1, arr(spell, "effects").size());
            var payload = arr(spell, "effects").get(0).getAsJsonObject();
            assertEquals("self", str(payload, "target", ""));
            assertFalse(payload.has("condition"));
            assertTrue(ArenaSkills.EffectTarget.eligible(payload, true, false));
            assertFalse(ArenaSkills.EffectTarget.eligible(payload, false, true));
        }
    }

    @Test public void oneCastCannotChainHardControlOnTheSameVictim() throws IOException {
        var shock = obj(skills("magma_cube"), "splash");
        assertFalse(bool(shock, "echoOnHit", false));
        assertEquals("once", str(obj(shock, "area"), "hit", ""));
        assertTrue(bool(effect(shock, "stun"), "requireHit", false));
        assertEquals(13, integer(effect(shock, "stun"), "duration", 0));
        var chain = obj(skills("mutant_zombie"), "carrion");
        assertEquals(3, integer(obj(obj(chain, "v9"), "jumpChain"), "count", 0));
        assertEquals(List.of("physical", "slow"), arr(chain, "effects").asList().stream()
                .map(el -> str(el.getAsJsonObject(), "key", "")).toList());
        var slow = effect(chain, "slow");
        assertEquals(.35, num(slow, "amount", 0), .001);
        assertEquals(28, integer(slow, "duration", 0));
        assertTrue(bool(slow, "requireHit", false));
        var jump = obj(skills("creeper"), "leap");
        assertEquals(1, arr(jump, "effects").size());
        var blast = effect(jump, "blast_jump_charge");
        assertEquals(2.8, num(blast, "radius", 0), .001);
        assertFalse(jump.has("travel")); // Only the dedicated jump handler should move the caster.
        assertEquals(2.6, num(obj(jump, "area"), "radius", 0), .001);
        var caldera = obj(skills("magma_cube"), "caldera");
        assertEquals("once", str(obj(caldera, "area"), "hit", ""));
        assertTrue(bool(effect(caldera, "ignite"), "requireHit", false));
        assertTrue(bool(effect(caldera, "split_rebirth"), "oncePerCast", false));
        assertTrue(V19SignatureMechanics.EFFECT_TYPES.contains("split_rebirth"));
    }

    @Test public void durationIncludesTelegraphAndExcludesFinalBoundary() throws IOException {
        var magma = skills("magma_cube");
        var spells = List.of(obj(magma, "splash"), obj(magma, "caldera"),
                obj(skills("charged_creeper"), "leap"), obj(skills("warden"), "listen"));
        int[] expectedPulses = {1, 6, 8, 2};
        var hitModes = List.of("once", "once", "once", "repeat");
        for (int i = 0; i < spells.size(); i++) {
            var area = obj(spells.get(i), "area");
            assertEquals(hitModes.get(i), str(area, "hit", ""));
            int first = integer(area, "delay", 0), end = integer(area, "duration", 0);
            int step = integer(area, "every", 0);
            assertTrue(first > 0 && end > first && step > 0);
            assertEquals(expectedPulses[i], (end - first + step - 1) / step);
        }
    }

    @Test public void ravagerPinchAndMomentumStayWithinTheHealthScalingBudget() throws IOException {
        var spells = skills("ravager");
        var strike = obj(obj(spells, "cracks"), "momentumHit");
        var watch = obj(spells, "watch");
        var damage = effect(watch, "physical");
        var pinch = obj(watch, "pincer");
        assertFalse(strike.isEmpty() || pinch.isEmpty());
        assertEquals(135 + .80 * 100 + .04 * 2000, V8RoleERuntime.ravagerDamage(damage, 1, 100, 2000), .001);
        assertEquals(.30, num(effect(watch, "slow"), "amount", 0), .001);
        assertEquals(35, integer(effect(watch, "slow"), "duration", 0));
        assertEquals(.35, num(pinch, "slow", 0), .001);
        assertEquals(45, integer(pinch, "duration", 0));
        assertTrue(arr(watch, "effects").asList().stream()
                .noneMatch(el -> "airborne".equals(str(el.getAsJsonObject(), "key", ""))));
        double high = V8RoleERuntime.ravagerDamage(damage, 3, 140, 3000);
        double bonus = V8RoleERuntime.ravagerDamage(pinch, 3, 140, 3000);
        double momentum = V8RoleERuntime.ravagerDamage(strike, 4, 140, 3000);
        assertEquals(275 + .80 * 140 + .04 * 3000, high, .001);
        assertEquals(80 + .20 * 140, bonus, .001);
        assertEquals(84 + .04 * 3000, momentum, .001);
        double both = high * 2 + bonus;
        assertEquals(1122, both, .001);
        // Pincer shreds after both hits. Also check the upper bound with shred already active.
        double armorBreak = num(pinch, "armorBreak", 0);
        assertEquals(16, armorBreak, .001);
        assertEquals(900.239, both * 100 / 150 + momentum * 100 / (150 - armorBreak), .001);
        assertEquals(989.552, (both + momentum) * 100 / (150 - armorBreak), .001);
    }
}
