package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.CatalogValidator;
import dev.mobarena.fullmod.data.SkillValues;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public class ZombieRushTest {
    private static JsonObject data(String id) throws IOException {
        try (var stream = ZombieRushTest.class.getResourceAsStream("/data/mobarena/mobarena/" + id + ".json")) {
            assertNotNull(id, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test public void independentShieldAndOneSprintLeaseLeaveTimeForTheGraveClaw() throws IOException {
        var hero = data("professions/zombie");
        var skills = obj(hero, "skills");
        var sprint = obj(skills, "ironhide");
        var guard = arr(sprint, "effects").get(0).getAsJsonObject();
        var boost = arr(sprint, "effects").get(1).getAsJsonObject();
        assertEquals("shield", str(guard, "type", ""));
        assertEquals("universal", str(guard, "shieldType", ""));
        assertEquals(60, integer(guard, "duration", 0));
        assertEquals(255.05, SkillValues.baseMagnitude(hero, "zombie", "ironhide", guard, 5)
                + num(obj(guard, "scaling"), "ownerMaxHealth", 0) * 1910, .001);
        assertEquals("zombie_rush", str(boost, "key", ""));
        assertEquals(60, integer(boost, "duration", 0));
        for (int rank = 1; rank <= 5; rank++) assertEquals(.26 + rank * .02,
                SkillValues.baseMagnitude(hero, "zombie", "ironhide", boost, rank), .001);
        var state = data("statuses/zombie_rush");
        assertEquals("haste", str(state, "mechanic", ""));
        assertEquals(1, integer(state, "maxStacks", 0));
        var strike = obj(sprint, "rushContact");
        assertEquals(.35, num(strike, "amount", 0), .001);
        assertEquals(16, integer(strike, "duration", 0));
        assertTrue(integer(strike, "duration", 0) > integer(obj(obj(skills, "rend"), "area"), "delay", 0));
        assertFalse(strike.has("damage"));
    }

    @Test public void aiCanChaseWithoutRefreshingAnArmedClawOrSprintingForever() {
        assertEquals(0, MatchBotCombat.zombieRushPriority(3, false));
        assertEquals(0, MatchBotCombat.zombieRushPriority(5, true));
        assertTrue(MatchBotCombat.zombieRushPriority(7.5, false) > 77);
        assertEquals(0, MatchBotCombat.zombieRushPriority(7.51, false));
    }

    @Test public void invalidSlowIsRejectedAtCatalogLoad() throws IOException {
        var catalog = data("catalog/default");
        var hero = obj(obj(catalog, "professions"), "zombie");
        var strike = obj(obj(obj(hero, "skills"), "ironhide"), "rushContact");
        strike.addProperty("amount", 1.1);
        var error = assertThrows(IllegalArgumentException.class, () -> CatalogValidator.validate(catalog));
        assertTrue(error.getMessage(), error.getMessage().contains("rushContact"));
    }
}
