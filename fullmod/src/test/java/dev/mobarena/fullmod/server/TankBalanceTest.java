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
        assertTrue(num(obj(fuse, "condition"), "value", 0) >= num(shield, "cost", 0) + num(storm, "cost", 0));
        assertTrue(arr(shield, "effects").asList().stream()
                .noneMatch(el -> str(el.getAsJsonObject(), "type", "").equals("resource")));
        var magic = effect(storm, "magic");
        var bonus = effect(storm, "true");
        assertFalse(obj(magic, "scaling").has("ownerMaxHealth"));
        assertTrue(num(obj(bonus, "scaling"), "ownerMaxHealth", 1) <= .03);
        assertEquals("all", str(obj(bonus, "condition"), "type", ""));
        var arc = arr(obj(skills, "spark"), "effects").get(2).getAsJsonObject();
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
        int[] expectedPulses = {2, 6, 11, 2};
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
        assertEquals(65 + 30 + 30, V8RoleERuntime.ravagerDamage(damage, 1, 100, 2000), .001);
        double high = V8RoleERuntime.ravagerDamage(damage, 3, 140, 3000);
        double both = high * 2 + V8RoleERuntime.ravagerDamage(pinch, 3, 140, 3000);
        double full = both + V8RoleERuntime.ravagerDamage(strike, 4, 140, 3000);
        // One dodgeable full combo should not take 40% of a 1300 HP / 50 armor victim.
        assertTrue(full / 1.5 < 1300 * .4);
        assertEquals(547, both, .001);
    }
}
