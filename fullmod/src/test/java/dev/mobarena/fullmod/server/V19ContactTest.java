package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.CatalogValidator;
import dev.mobarena.fullmod.data.SkillPresentation;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;
import static dev.mobarena.fullmod.server.ArenaJson.*;
import static dev.mobarena.fullmod.server.V19SignatureMechanics.*;
import static org.junit.Assert.*;

public final class V19ContactTest {
    private JsonObject skill(String hero, String name) throws IOException {
        try (var file = getClass().getResourceAsStream("/data/mobarena/mobarena/professions/" + hero + ".json")) {
            assertNotNull(hero, file);
            var data = JsonParser.parseReader(new InputStreamReader(file, StandardCharsets.UTF_8)).getAsJsonObject();
            return obj(obj(data, "skills"), name);
        }
    }

    private JsonObject effect(String hero, String name, String type) throws IOException {
        return arr(skill(hero, name), "effects").asList().stream().map(e -> e.getAsJsonObject())
                .filter(e -> type.equals(str(e, "type", ""))).findFirst().orElseThrow();
    }

    @Test public void gritTracksActualLossAndExpiresAfterSixSecondsWithoutRefresh() {
        GritPool pool = new GritPool();
        long lease = EngineClock.secondsToTicks(6);
        pool.receive(100, 1000, 0);
        assertEquals(48, pool.stored, .0001);
        pool.receive(0, 1000, lease - 1);
        assertFalse(pool.expired(lease - 1));
        assertTrue(pool.expired(lease));
        pool.receive(50, 1000, lease);
        assertEquals(24, pool.stored, .0001);
        pool.receive(1000, 1000, lease + 1);
        assertEquals(350, pool.stored, .0001);
        assertEquals(400, gritShield(1, pool.stored), .0001);
        assertEquals(460, gritShield(5, pool.stored), .0001);
    }

    @Test public void haymakerHasATrueCenterPhysicalSidesAndNoBackHit() throws IOException {
        var data = effect("panda", "sneeze", "damage_store_release");
        double length = num(data, "length", 0), width = num(data, "width", 0);
        Vec3 dir = new Vec3(-1, 0, 0);
        assertEquals("true", punchContact(dir, new Vec3(-4.8, .6, 0), length, width));
        assertEquals("physical", punchContact(dir, new Vec3(-3, 0, -1.4), length, width));
        assertNull(punchContact(dir, new Vec3(-4.81, 0, 0), length, width));
        assertNull(punchContact(dir, new Vec3(.01, 0, 0), length, width));
        assertNull(punchContact(dir, new Vec3(-3, 0, 1.41), length, width));
    }

    @Test public void acidIsDefaultAndFirstCycleChangesThePotionImmediately() throws IOException {
        assertEquals(BREW_FROST, nextBrew(false, false));
        assertEquals(BREW_NECTAR, nextBrew(true, false));
        assertEquals(BREW_ACID, nextBrew(false, true));
        assertEquals("toxic", str(effect("witch", "q", "witch_alch_puddle"), "element", ""));
        assertEquals("frost", str(effect("witch", "w", "witch_alch_puddle"), "element", ""));
        assertEquals("nectar", str(effect("witch", "e", "witch_alch_puddle"), "element", ""));
        assertEquals("witch_cauldron_brew", str(effect("witch", "r", "witch_cauldron_brew"), "type", ""));
        assertEquals("owned_buff", str(obj(skill("witch", "passive"), "condition"), "type", ""));
    }

    @Test public void coinPrioritizesTheOwnersWarrantThenEnemyHeroes() throws IOException {
        assertTrue(coinPriority(true, true) < coinPriority(true, false));
        assertTrue(coinPriority(true, false) < coinPriority(false, true));
        assertTrue(coinPriority(false, true) < coinPriority(false, false));
        var coin = effect("piglin", "warrant", "coin_toss");
        assertEquals(6.5, num(coin, "radius", 0), 1e-6);
        assertEquals(70, integer(coin, "duration", 0));
        assertEquals("piglin_coin_shred_v19", str(coin, "statusKey", ""));
        assertTrue(arr(skill("piglin", "warrant"), "effects").asList().stream()
                .anyMatch(e -> "piglin_wanted_060".equals(str(e.getAsJsonObject(), "key", ""))));
    }

    @Test public void alliedControlCleanseDoesNotMakeTheCasterAbleToBreakHardControl() throws IOException {
        assertTrue(CatalogValidator.NEARBY_ALLY_EFFECTS.contains("cleanse"));
        assertTrue(java.util.Collections.disjoint(EFFECT_TYPES, CatalogValidator.NEARBY_ALLY_EFFECTS));
        JsonObject rescue = skill("drowned", "shore");
        rescue.remove("area"); // Isolate recipient selection from the separate delay restriction.
        assertFalse(SkillPresentation.selfCleanse(rescue));
        var ally = arr(rescue, "effects").asList().stream().map(e -> e.getAsJsonObject())
                .filter(e -> "cleanse".equals(str(e, "type", "")) && e.has("allyRadius")).findFirst().orElseThrow();
        assertEquals("control", str(ally, "key", ""));
        ally.remove("allyRadius");
        assertTrue(SkillPresentation.selfCleanse(rescue));
    }
}
