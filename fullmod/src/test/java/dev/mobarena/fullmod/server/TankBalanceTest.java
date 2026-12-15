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
            if (key.equals(str(value, "key", ""))) return value;
        }
        throw new AssertionError("Missing effect " + key);
    }

    @Test public void chargedCreeperHasOneConditionalTrueHitAndEnoughChargeToUseIt() throws IOException {
        var skills = skills("charged_creeper");
        var shield = obj(skills, "defuse");
        var storm = obj(skills, "overload");
        var fuse = effect(shield, "charged_fuse_060");
        assertEquals("charged_fuse_060", str(storm, "consumeBuff", ""));
        double threshold = num(obj(fuse, "condition"), "value", 0);
        assertEquals(60, threshold, .001);
        assertEquals(10, threshold - num(shield, "cost", 0) - num(storm, "cost", 0), .001);
        assertTrue(arr(shield, "effects").asList().stream()
                .noneMatch(el -> str(el.getAsJsonObject(), "type", "").equals("resource")));
        var magic = effect(storm, "magic");
        var bonus = effect(storm, "true");
        assertFalse(obj(magic, "scaling").has("ownerMaxHealth"));
        assertEquals(1, arr(storm, "effects").asList().stream()
                .filter(el -> "true".equals(str(el.getAsJsonObject(), "key", ""))).count());
        assertEquals(.025, num(obj(bonus, "scaling"), "ownerMaxHealth", 0), .0001);
        assertEquals("all", str(obj(bonus, "condition"), "type", ""));
        var arcs = arr(obj(skills, "spark"), "effects").asList().stream().map(el -> el.getAsJsonObject())
                .filter(e -> "chain_damage".equals(str(e, "type", ""))).toList();
        assertEquals(1, arcs.size());
        var arc = arcs.getFirst();
        assertTrue(bool(arc, "requireHit", false) && bool(arc, "chainSecondaryOnly", false));
        assertTrue(bool(arc, "oncePerCast", false) && bool(arc, "onceAcrossTargets", false));
    }

    @Test public void oneCastCannotChainHardControlOnTheSameVictim() throws IOException {
        var shock = obj(skills("magma_cube"), "splash");
        assertFalse(bool(shock, "echoOnHit", false));
        assertTrue(bool(effect(shock, "stun"), "oncePerCast", false));
        assertTrue(bool(effect(obj(skills("mutant_zombie"), "carrion"), "fear"), "oncePerCast", false));
        assertTrue(bool(effect(obj(skills("warden"), "listen"), "blind"), "oncePerCast", false));
        assertTrue(bool(effect(obj(skills("magma_cube"), "caldera"), "ignite"), "oncePerCast", false));
    }

    @Test public void durationIncludesTelegraphAndExcludesFinalBoundary() throws IOException {
        var magma = skills("magma_cube");
        var spells = List.of(obj(magma, "splash"), obj(magma, "caldera"),
                obj(skills("creeper"), "leap"), obj(skills("warden"), "listen"));
        int[] expectedPulses = {2, 6, 12, 2};
        for (int i = 0; i < spells.size(); i++) {
            var area = obj(spells.get(i), "area");
            assertEquals("repeat", str(area, "hit", ""));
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
        assertEquals(40 + .15 * 100 + .012 * 2000, V8RoleERuntime.ravagerDamage(damage, 1, 100, 2000), .001);
        assertEquals(.25, num(effect(watch, "slow"), "amount", 0), .001);
        assertTrue(arr(watch, "effects").asList().stream()
                .noneMatch(el -> "airborne".equals(str(el.getAsJsonObject(), "key", ""))));
        double high = V8RoleERuntime.ravagerDamage(damage, 3, 140, 3000);
        double bonus = V8RoleERuntime.ravagerDamage(pinch, 3, 140, 3000);
        double momentum = V8RoleERuntime.ravagerDamage(strike, 4, 140, 3000);
        assertEquals(80 + .15 * 140 + .012 * 3000, high, .001);
        assertEquals(54 + .12 * 140, bonus, .001);
        assertEquals(72 + .03 * 3000, momentum, .001);
        double both = high * 2 + bonus;
        assertEquals(344.8, both, .001);
        // Even granting the pincer armor break to all hits, R plus one momentum proc stays below 30%.
        double armorBreak = num(pinch, "armorBreak", 0);
        assertEquals(12, armorBreak, .001);
        assertTrue((both + momentum) * 100 / (100 + 50 - armorBreak) < 1300 * .3);
    }
}
