package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.SkillPresentation;
import dev.mobarena.fullmod.engine.EngineClock;
import org.junit.Test;
import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class PreparationProgressTest {
    @Test public void crowstormShowsOnlyTheInterruptibleCastNotFourSecondsOfStorm() {
        var skill = ArenaCatalog.snapshot().skill("creeper", "creeper_crowstorm");
        int duration = FrameProfile.of(skill).windupEngineTicks();
        assertEquals(EngineClock.legacyTicksToEngine(27), duration);
        long end = 1000L + duration;
        var shown = ArenaSkills.preparationProgress(skill, "creeper_crowstorm", 123, 1000, end, 1001);
        assertEquals("channel", str(shown, "kind", ""));
        assertEquals("creeper_crowstorm", str(shown, "skill", ""));
        assertEquals(123, integer(shown, "serial", -1));
        assertEquals(1000, integer(shown, "startedTick", -1));
        assertEquals(end, integer(shown, "endTick", -1));
        assertEquals(1001, integer(shown, "serverTick", -1));
        assertNull(ArenaSkills.preparationProgress(skill, "creeper_crowstorm", 123, 1000, end, end));
        assertNull(ArenaSkills.preparationProgress(skill, "creeper_crowstorm", 0, 1000, end, 1001));
    }

    @Test public void markedPreparationsHaveLiveCastOrInterruptibleAreaWindows() {
        var catalog = ArenaCatalog.snapshot();
        int windups = 0, incantations = 0, charges = 0, channels = 0;
        for (String hero : catalog.heroIds()) {
            var skills = catalog.skills(hero);
            for (String id : skills.keySet()) {
                JsonObject skill = obj(skills, id);
                if (skill.has("charge")) charges++;
                if (skill.has("channel")) channels++;
                var bars = ArenaSkills.preparationProgress(skill, id, 5, 10, 20, 10);
                if (!obj(skill, "presentation").has("castProgress")) {
                    assertNull(hero + "/" + id, bars);
                    continue;
                }
                assertNotNull(hero + "/" + id, bars);
                var frame = FrameProfile.of(skill);
                assertNotNull(frame);
                assertFalse(skill.has("charge") || skill.has("channel"));
                assertNotEquals("NONE", frame.interruptibleBy());
                assertTrue(hero + "/" + id, SkillPresentation.castWindup(skill) > 0
                        || ArenaSkills.borrowsWindup(frame, skill));
                if (str(bars, "kind", "").equals("channel")) incantations++;
                else windups++;
            }
        }
        assertEquals(2, incantations);
        assertEquals(21, windups);
        assertEquals(7, charges);
        assertEquals(3, channels);
    }
}
