package dev.mobarena.fullmod.match;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.Test;

import static org.junit.Assert.*;

public final class HeroRolesTest {
    @Test public void visibleRosterHasSixProfessionsAndValidLanePreferences() throws IOException {
        var counts = new HashMap<String, Integer>();
        var specialties = new HashSet<String>();
        var allowed = Map.of("top", Set.of("战士", "坦克"), "jungle", Set.of("战士", "坦克", "刺客"),
                "mid", Set.of("法师", "刺客"), "bot", Set.of("射手"), "support", Set.of("辅助", "坦克"));
        try (var stream = getClass().getResourceAsStream("/data/mobarena/mobarena/catalog/default.json")) {
            assertNotNull(stream);
            var heroes = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("professions");
            for (var id : heroes.keySet()) {
                var lanes = HeroRoles.lanes(id);
                var role = HeroRoles.profession(id);
                counts.merge(role, 1, Integer::sum);
                assertFalse(id, lanes.isEmpty());
                assertTrue(id, allowed.keySet().containsAll(lanes));
                assertTrue(id, allowed.get(lanes.getFirst()).contains(role));
                assertEquals(id, lanes.size(), new HashSet<>(lanes).size());
                assertTrue(id, specialties.add(HeroRoles.specialty(id)));
                assertTrue(id, HeroRoles.specialty(id).length() <= 12);
            }
        }
        assertEquals(Map.of("法师", 8, "射手", 8, "刺客", 7, "辅助", 7, "战士", 11, "坦克", 11), counts);
    }

    @Test public void adjustedRolesKeepTheirOriginalFlexLanes() {
        assertEquals(List.of("mid", "top", "jungle"), HeroRoles.lanes("ender_dragon"));
        assertEquals(List.of("support", "jungle", "top"), HeroRoles.lanes("ravager"));
        assertEquals("辅助·干扰", HeroRoles.role("silverfish"));
        assertEquals("辅助·软辅", HeroRoles.role("drowned"));
        assertEquals(List.of("support", "top"), HeroRoles.lanes("shulker"));
        assertEquals(List.of("mid", "support"), HeroRoles.lanes("zombie_nautilus"));
        assertEquals(List.of("bot", "mid"), HeroRoles.lanes("illusioner"));
        assertEquals(List.of("jungle", "mid"), HeroRoles.lanes("vex"));
        assertEquals("自由", HeroRoles.role(null));
        assertTrue(HeroRoles.lanes("unregistered").isEmpty());
    }
}
