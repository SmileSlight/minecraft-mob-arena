package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.server.ArenaSkills.EffectTarget;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.UUID;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class HitRewardTest {
    @Test public void emptyOrBlockedFirstContactDoesNotWasteTheOnlyReward() throws Exception {
        try (var stream = getClass().getResourceAsStream("/data/mobarena/mobarena/catalog/default.json")) {
            assertNotNull(stream);
            var root = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            var owner = new UUID(0, 1);
            int rewards = 0;
            for (var hero : obj(root, "professions").entrySet()) {
                for (var skill : obj(hero.getValue().getAsJsonObject(), "skills").entrySet()) {
                    var completed = new HashSet<EffectTarget>();
                    var effects = arr(skill.getValue().getAsJsonObject(), "effects");
                    for (int i = 0; i < effects.size(); i++) {
                        var effect = effects.get(i).getAsJsonObject();
                        if (!str(effect, "target", "self").equals("self") || !bool(effect, "requireHit", false)
                                || str(effect, "type", "").equals("cooldown")) continue;
                        String source = hero.getKey() + "/" + skill.getKey();
                        assertFalse(source, EffectTarget.eligible(effect, true, false));
                        assertFalse(source, EffectTarget.eligible(effect, false, false));
                        assertTrue(source, EffectTarget.eligible(effect, false, true));
                        assertTrue(source, completed.add(EffectTarget.once(effect, i, owner, owner)));
                        assertFalse(source, completed.add(EffectTarget.once(effect, i, owner, owner)));
                        rewards++;
                    }
                }
            }
            assertTrue("Expected healing, resource and speed rewards in the production roster", rewards >= 7);
        }
    }

    @Test public void ordinarySelfEffectsAndPerEnemyFollowupsKeepTheirScope() {
        var effect = new JsonObject();
        effect.addProperty("oncePerCast", true);
        assertTrue(EffectTarget.eligible(effect, true, false));
        assertFalse(EffectTarget.eligible(effect, false, true));
        var owner = new UUID(0, 1);
        var a = new UUID(0, 2);
        var b = new UUID(0, 3);
        assertNotEquals(EffectTarget.once(effect, 0, owner, a), EffectTarget.once(effect, 0, owner, b));
        effect.addProperty("onceAcrossTargets", true);
        assertEquals(EffectTarget.once(effect, 0, owner, a), EffectTarget.once(effect, 0, owner, b));
    }
}
