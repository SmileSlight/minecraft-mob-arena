package dev.mobarena.fullmod.server;

import com.google.gson.JsonParser;
import dev.mobarena.fullmod.match.MatchMap;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;
import static dev.mobarena.fullmod.server.ArenaJson.*;

public class RevealMarkTest {
    @Test public void onlyTheThreeAuthoredPublicMarksShareSightWithTheirOwnSide() throws IOException {
        record Source(String hero, String skill, int duration) {}
        for (var source : List.of(new Source("spider_jockey", "shove", 60),
                new Source("spider", "spool", 60), new Source("phantom", "nightfall", 50))) {
            try (var in = getClass().getResourceAsStream("/data/mobarena/mobarena/professions/" + source.hero + ".json")) {
                assertNotNull(in);
                var hero = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                var skill = obj(obj(hero, "skills"), source.skill);
                var mark = arr(skill, "effects").asList().stream().map(row -> row.getAsJsonObject())
                        .filter(row -> "mark".equals(str(row, "key", ""))).findFirst().orElseThrow();
                assertEquals(source.duration, integer(mark, "duration", 0));
                assertEquals("enemy", str(mark, "target", ""));
                assertTrue(RevealMark.shared("mark", false, source.hero, 0, 0));
                assertTrue(RevealMark.shared("mark", false, source.hero, 1, 1));
                assertFalse(RevealMark.shared("mark", false, source.hero, 0, 1));
                assertFalse(RevealMark.shared("mark", false, source.hero, -1, -1));
                assertFalse(RevealMark.shared("mark", true, source.hero, 0, 0));
            }
        }
    }

    @Test public void comboAndPrivateMarksDoNotGrantTeamVision() {
        for (String key : List.of("pillager_omen", "zombified_piglin_grudge", "sculk_echo",
                "dragon_crack", "piglin_wanted_060", "enderman_offended_060"))
            assertFalse(RevealMark.shared(key, false, "spider_jockey", 1, 1));
        assertFalse(RevealMark.shared("mark", false, "warden", 1, 1));
    }

    @Test public void seeingTheTrappedActorDoesNotRevealTheBrushOrOtherOccupants() {
        var map = new MatchMap(0, 0, 0);
        var sight = new MatchSightField(map);
        var brush = map.brushes().getFirst().center();
        assertTrue(map.brush(brush));
        String before = sight.encoded();
        assertFalse(sight.unitVisible(brush, false));
        assertTrue(sight.unitVisible(brush, false, true));
        assertFalse(sight.unitVisible(brush, false, false));
        assertFalse(sight.visible(brush));
        assertEquals(before, sight.encoded());
        assertFalse(sight.unitVisible(brush.add(500, 0, 0), false, true));
    }

    @Test public void fullInvisibilityWinsOverEveryCamouflageReveal() {
        assertTrue(RevealMark.concealed(true, true, true, true));
        assertTrue(RevealMark.concealed(true, false, false, true));
        assertTrue(RevealMark.concealed(false, true, false, false));
        assertFalse(RevealMark.concealed(false, true, true, false));
        assertFalse(RevealMark.concealed(false, true, false, true));
        assertFalse(RevealMark.concealed(false, false, false, false));
    }
}
