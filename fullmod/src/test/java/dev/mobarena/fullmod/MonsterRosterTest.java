package dev.mobarena.fullmod;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.MobCategory;
import org.junit.Test;

import static org.junit.Assert.*;

public class MonsterRosterTest {
    @Test public void allVanillaMonstersAndTheEightExistingExtrasAreSelectable() throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var expected = new HashSet<String>();
        for (var type : BuiltInRegistries.ENTITY_TYPE) {
            var key = BuiltInRegistries.ENTITY_TYPE.getKey(type);
            if (key.getNamespace().equals("minecraft") && type.getCategory() == MobCategory.MONSTER)
                expected.add(key.getPath());
        }
        assertEquals(44, expected.size());
        expected.addAll(Set.of("bee", "panda", "iron_golem", "spider_jockey", "skeleton_horse_rider",
                "charged_creeper", "killer_rabbit", "mutant_zombie"));
        try (var in = getClass().getResourceAsStream("/data/mobarena/mobarena/catalog/default.json")) {
            assertNotNull(in);
            var root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            var heroes = root.getAsJsonObject("professions");
            assertEquals(expected, heroes.keySet());
            for (String id : expected) {
                var hero = heroes.getAsJsonObject(id);
                assertFalse(id, hero.has("hidden") && hero.get("hidden").getAsBoolean());
                assertFalse(id, hero.get("name").getAsString().isBlank());
                assertTrue(id, hero.has("weapon"));
            }
        }
    }
}
