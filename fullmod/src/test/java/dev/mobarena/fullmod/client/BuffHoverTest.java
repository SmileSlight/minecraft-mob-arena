package dev.mobarena.fullmod.client;

import com.google.gson.JsonParser;
import org.junit.Test;
import static org.junit.Assert.*;

public class BuffHoverTest {
    private static BuffHover.Key key(BuffHover.Panel panel, String owner, int slot, String json) {
        return new BuffHover.Key(panel, owner, slot, BuffHover.identity(JsonParser.parseString(json).getAsJsonObject()));
    }

    @Test public void dwellSurvivesCountdownAndStackRefreshAndClearsOnExit() {
        for (var panel : BuffHover.Panel.values()) {
            var timer = new BuffHover.Dwell();
            var first = key(panel, "self", 0, "{'id':'slow','stacks':2,'remaining':274}");
            var update = key(panel, "self", 0, "{'id':'slow','stacks':1,'remaining':247}");
            assertFalse(timer.ready(first, 0));
            assertFalse(timer.ready(update, 449_999_999L));
            assertTrue(timer.ready(update, 450_000_000L));
            assertFalse(timer.ready(null, 450_000_001L));
            assertFalse(timer.ready(update, 500_000_000L));
        }
    }

    @Test public void movingToAnotherIconPlayerOrPanelNeedsNewDwell() {
        var timer = new BuffHover.Dwell();
        var p = BuffHover.Panel.TARGET;
        String slow = "{'id':'slow'}";
        var a = key(p,"a",0,slow);
        assertFalse(timer.ready(a, 0));
        assertTrue(timer.ready(a, 500_000_000L));
        assertFalse(timer.ready(key(p,"b",0,slow), 1_000_000_000L));
        assertFalse(timer.ready(key(p,"b",1,slow), 1_500_000_000L));
        assertFalse(timer.ready(key(p,"b",1,"{'id':'stun'}"), 2_000_000_000L));
        assertFalse(timer.ready(key(BuffHover.Panel.TAB,"b",1,"{'id':'stun'}"), 2_500_000_000L));
    }

    @Test public void cardsStayInsideSmallWindowEvenAtCorners() {
        for (int x : new int[]{2, 170, 318}) for (int y : new int[]{2, 127, 178}) {
            var at = BuffHover.position(320, 180, x, y, 218, 68);
            assertTrue(at.x >= 8 && at.x + 218 <= 312);
            assertTrue(at.y >= 8 && at.y + 68 <= 172);
            assertTrue(x < at.x || x > at.x + 218 || y < at.y || y > at.y + 68);
        }
    }

    @Test public void inspectedPageHitAreaExcludesEdgesEmptyCellsAndPager() {
        assertEquals(0, HeroInspection.effectIndex(0, 9, 4, 2));
        assertEquals(6, HeroInspection.effectIndex(0, 9, 171.9, 30.9));
        assertEquals(7, HeroInspection.effectIndex(1, 9, 27.9, 10));
        assertEquals(8, HeroInspection.effectIndex(1, 9, 28, 10));
        assertEquals(-1, HeroInspection.effectIndex(1, 9, 52, 10));
        assertEquals(-1, HeroInspection.effectIndex(0, 9, 172, 10));
        assertEquals(-1, HeroInspection.effectIndex(0, 9, 10, 31));
        assertEquals(-1, HeroInspection.effectIndex(0, 9, 3.99, 15));
    }
}
