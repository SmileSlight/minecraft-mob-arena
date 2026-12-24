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

    @Test public void devourAndOneSprintLeaseLeaveTimeForTheGraveClaw() throws IOException {
        var hero = data("professions/zombie");
        var skills = obj(hero, "skills");
        var sprint = obj(skills, "ironhide");
        var devour = arr(sprint, "effects").get(0).getAsJsonObject();
        var boost = arr(sprint, "effects").get(1).getAsJsonObject();
        assertEquals("consume_summon_blast", str(devour, "type", ""));
        assertTrue(V19SignatureMechanics.EFFECT_TYPES.contains(str(devour, "type", "")));
        assertEquals("devour", str(devour, "mode", ""));
        assertEquals(4, integer(devour, "maxCount", 0));
        assertEquals(3.4, num(devour, "radius", 0), 0);
        assertEquals("physical", str(devour, "damageKey", ""));
        assertEquals("slow", str(devour, "statusKey", ""));
        assertEquals(28, integer(devour, "statusDuration", 0));
        assertEquals(.30, num(data("statuses/" + str(devour, "statusKey", "")), "strength", 0), 0);
        assertEquals(362.6, SkillValues.baseMagnitude(hero, "zombie", "ironhide", devour, 5)
                + num(devour, "adRatio", 0) * 100 + num(obj(devour, "scaling"), "ownerMaxHealth", 0) * 1910, .001);
        assertEquals("zombie_rush", str(boost, "key", ""));
        assertEquals(60, integer(boost, "duration", 0));
        for (int rank = 1; rank <= 5; rank++) assertEquals(.28 + rank * .02,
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

    @Test public void infectionBypassesDistanceButNeverTheArenaTeamOrWalkerCap() throws IOException {
        assertEquals("zombie_flesh_abomination", str(arr(obj(obj(data("professions/zombie"), "skills"), "carrion"), "effects")
                .get(0).getAsJsonObject(), "type", ""));
        int initial = 3;
        assertTrue(V19SignatureMechanics.eligiblePlague(true, true, true, false, 8 * 8, initial));
        assertFalse(V19SignatureMechanics.eligiblePlague(true, true, true, false, Math.nextUp(64d), initial));
        assertTrue(V19SignatureMechanics.eligiblePlague(true, true, true, true, 20 * 20, initial));
        for (boolean infected : new boolean[]{false, true}) {
            assertFalse(V19SignatureMechanics.eligiblePlague(false, true, true, infected, 1, 0));
            assertFalse(V19SignatureMechanics.eligiblePlague(true, false, true, infected, 1, 0));
            assertFalse(V19SignatureMechanics.eligiblePlague(true, true, false, infected, 1, 0));
            assertFalse(V19SignatureMechanics.eligiblePlague(true, true, true, infected, 1, initial + 1));
        }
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
