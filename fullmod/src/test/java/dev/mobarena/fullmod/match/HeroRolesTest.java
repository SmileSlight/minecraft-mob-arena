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
                // The transforming dragon is a top-lane battlemage rather than a mid-lane artillery pick.
                assertTrue(id, allowed.get(lanes.getFirst()).contains(role)
                        || id.equals("ender_dragon") && role.equals("法师") && lanes.getFirst().equals("top"));
                assertEquals(id, lanes.size(), new HashSet<>(lanes).size());
                assertTrue(id, specialties.add(HeroRoles.specialty(id)));
                // Longer kit summaries also appear in the full draft tooltip.
                assertTrue(id, !HeroRoles.specialty(id).isBlank() && HeroRoles.specialty(id).length() <= 21);
            }
        }
        assertEquals(Map.of("法师", 9, "射手", 7, "刺客", 7, "辅助", 9, "战士", 10, "坦克", 10), counts);
    }

    @Test public void redesignedKitsOfferPrimaryLaneBeforeFlexChoices() {
        assertEquals(List.of("top", "mid", "jungle"), HeroRoles.lanes("ender_dragon"));
        assertEquals(List.of("jungle", "support", "top"), HeroRoles.lanes("ravager"));
        assertEquals("辅助·地脉", HeroRoles.role("silverfish"));
        assertEquals("辅助·开团", HeroRoles.role("drowned"));
        assertEquals(List.of("support", "top"), HeroRoles.lanes("shulker"));
        assertEquals(List.of("support", "mid"), HeroRoles.lanes("zombie_nautilus"));
        assertEquals(List.of("mid", "bot"), HeroRoles.lanes("illusioner"));
        assertEquals(List.of("jungle", "mid"), HeroRoles.lanes("vex"));
        assertEquals("自由", HeroRoles.role(null));
        assertTrue(HeroRoles.lanes("unregistered").isEmpty());
    }
}
