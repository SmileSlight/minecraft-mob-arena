package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.CatalogValidator;
import dev.mobarena.fullmod.data.SkillValues;
import org.junit.BeforeClass;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class MotionEffectTest {
    private static JsonObject catalog;

    @BeforeClass public static void loadCatalog() throws IOException {
        try (var stream = MotionEffectTest.class.getResourceAsStream("/data/mobarena/mobarena/catalog/default.json")) {
            assertNotNull(stream);
            catalog = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        CatalogValidator.validate(catalog);
    }

    private static JsonObject skill(JsonObject source, String hero, String id) {
        return obj(obj(obj(obj(source, "professions"), hero), "skills"), id);
    }

    private static JsonObject contact(String hero, String id) {
        return obj(skill(catalog, hero, id), "motionEffect");
    }

    private static JsonObject effect(JsonObject parent, int index) {
        return arr(parent, "effects").get(index).getAsJsonObject();
    }

    @Test public void nightFeathersPreserveSleepAndPearlChoosesOnePursuerAtTheOrigin() {
        var night = contact("phantom", "climb");
        assertEquals("arrival", str(night, "anchor", ""));
        assertEquals(4, integer(night, "delay", -1));
        assertEquals(2.35, num(night, "radius", 0), .001);
        assertEquals(1, arr(night, "effects").size());
        var mark = effect(night, 0);
        assertEquals("buff", str(mark, "type", ""));
        assertEquals("mark", str(mark, "key", ""));
        assertEquals(50, integer(mark, "duration", 0));
        assertFalse(bool(mark, "requireHit", false));
        var pearl = contact("piglin", "bargain_pearl");
        assertEquals("departure", str(pearl, "anchor", ""));
        assertEquals(10, integer(pearl, "delay", -1));
        assertTrue(bool(pearl, "preferHero", false));
        assertEquals("piglin_wanted_060", str(effect(pearl, 0), "key", ""));
    }

    @Test public void dragonChecksExistingCrystalBeforeApplyingItsOwnMark() {
        var hero = obj(obj(catalog, "professions"), "ender_dragon");
        var path = contact("ender_dragon", "sweep");
        assertEquals("path", str(path, "anchor", ""));
        assertEquals(2.7, 2 * num(path, "radius", 0), .001);
        assertEquals(3, arr(path, "effects").size());
        var strike = effect(path, 0);
        var bonus = effect(path, 1);
        var mark = effect(path, 2);
        assertEquals("dragon_crack", str(path, "empowerMark", ""));
        assertFalse(strike.has("condition"));
        assertEquals("magic", str(strike, "key", ""));
        assertEquals("magic", str(bonus, "key", ""));
        assertEquals("buff", str(obj(bonus, "condition"), "type", ""));
        assertEquals("target", str(obj(bonus, "condition"), "subject", ""));
        assertEquals("dragon_crack", str(obj(bonus, "condition"), "key", ""));
        assertEquals(143.2, SkillValues.baseMagnitude(hero, "ender_dragon", "sweep", strike, 5)
                + 160 * num(strike, "apRatio", 0), .001);
        assertEquals(79.6, SkillValues.baseMagnitude(hero, "ender_dragon", "sweep", bonus, 5)
                + 160 * num(bonus, "apRatio", 0), .001);
        assertEquals("buff", str(mark, "type", ""));
        assertEquals("dragon_crack", str(mark, "key", ""));
        assertEquals(85, integer(mark, "duration", 0));
    }

    @Test public void arrivalBonusesRespectExistingArmorBreakAndKeepHasteAllyOnly() {
        var stride = contact("piglin_brute", "stride");
        assertEquals("arrival", str(stride, "anchor", ""));
        var gate = obj(effect(stride, 0), "condition");
        assertEquals("not", str(gate, "type", ""));
        assertEquals("armor_break", str(arr(gate, "children").get(0).getAsJsonObject(), "key", ""));
        var bee = skill(catalog, "bee", "wingbeat");
        assertEquals(.5, num(effect(bee, 1), "soloShieldScale", 0), .001);
        assertFalse(effect(bee, 2).has("soloShieldScale"));
        for (int i = 1; i <= 2; i++) {
            assertEquals(1, integer(effect(bee, i), "allyCount", 0));
            assertEquals(3, num(effect(bee, i), "allyRadius", 0), .001);
        }
    }

    private static void reject(String hero, String id, Consumer<JsonObject> change) {
        var edited = catalog.deepCopy();
        change.accept(skill(edited, hero, id));
        var error = assertThrows(IllegalArgumentException.class, () -> CatalogValidator.validate(edited));
        assertTrue(error.getMessage(), error.getMessage().contains(id));
    }

    @Test public void invalidAnchorsAndNonForwardBlinksFailBeforeDeployment() {
        reject("phantom", "climb", s -> obj(s, "motionEffect").addProperty("anchor", "path"));
        reject("phantom", "climb", s -> effect(s, 0).addProperty("key", "return"));
        reject("ender_dragon", "sweep", s -> effect(s, 1).addProperty("target", "enemy"));
        reject("ender_dragon", "sweep", s -> obj(s, "motionEffect").addProperty("delay", 1));
        reject("piglin_brute", "stride", s -> arr(s, "effects").add(effect(s, 1).deepCopy()));
    }

    @Test public void unsafeContactsAndSoloHasteAreRejected() {
        reject("phantom", "climb", s -> obj(s, "motionEffect").addProperty("radius", -1));
        reject("phantom", "climb", s -> effect(obj(s, "motionEffect"), 0).addProperty("key", "missing_buff"));
        reject("piglin", "bargain_pearl", s -> effect(obj(s, "motionEffect"), 0).add("motionEffect", new JsonObject()));
        reject("bee", "wingbeat", s -> effect(s, 2).addProperty("soloShieldScale", .5));
    }
}
