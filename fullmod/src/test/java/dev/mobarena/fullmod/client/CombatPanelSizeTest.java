package dev.mobarena.fullmod.client;

import java.nio.file.Files;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class CombatPanelSizeTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();

    @Test public void localPreferenceClampsAndRecoversFromInvalidData() throws Exception {
        var file = temporary.getRoot().toPath().resolve("config/mobarena-hud.json");
        assertEquals(50, CombatPanelSize.read(file));
        CombatPanelSize.write(file, 82);
        assertEquals(82, CombatPanelSize.read(file));
        CombatPanelSize.write(file, 150);
        assertEquals(125, CombatPanelSize.read(file));
        Files.writeString(file, "{\"combat_panel_percent\":-2}");
        assertEquals(40, CombatPanelSize.read(file));
        for (String bad : new String[]{"not-json", "[]", "null", "{}", "{\"combat_panel_percent\":1e500}",
                "{\"combat_panel_percent\":true}", "{\"combat_panel_percent\":\"NaN\"}"}) {
            Files.writeString(file, bad);
            assertEquals(50, CombatPanelSize.read(file));
        }
        CombatPanelSize.write(file, CombatPanelSize.DEFAULT);
        assertEquals(50, CombatPanelSize.read(file));
    }

    @Test public void overheadDefaultsToHalfAndFirstPersonIgnoresThePreference() {
        var combat = CombatPanels.layout(960, 540, 125, true, false, CombatPanelSize.DEFAULT, null);
        assertEquals(.84f * 1.15f / 2, combat.scale(), .0001f);
        assertEquals(480, combat.left() + (72 + 588) * .5 * combat.scale(), .001);
        assertEquals(536, combat.top() + combat.height() * combat.scale(), .001);
        var normal = CombatPanels.layout(960, 540, 125, false, true, 50, null);
        assertEquals(1.15f, normal.scale(), .0001f);
        assertFalse(normal.expanded());
        assertFalse(normal.grip(normal.gripX() + 3, normal.gripY() + 3));
    }

    @Test public void gripFollowsDragWithoutJumpOrAccumulatedRounding() {
        var panel = CombatPanels.layout(960, 540, 125, true, false, 50, null);
        int x = panel.gripX() + 5, y = panel.gripY() + 8;
        assertTrue(panel.grip(x, y));
        assertTrue(panel.contains(x, y));
        var drag = panel.drag(x, y, 960, 540);
        assertEquals(50, drag.percent(x, y));
        assertTrue(drag.percent(x + 30, y) > 50);
        assertTrue(drag.percent(x, y - 30) > 50);
        assertEquals(100, drag.percent(x + drag.halfWidth() / 2, y - drag.panelHeight() / 2));
        assertEquals(125, drag.percent(x + 9000, y));
        assertEquals(40, drag.percent(x - 9000, y));
        assertEquals(50, drag.percent(x, y));
        assertEquals(50, drag.percent(Double.NaN, y));
    }

    @Test public void compactLabelsUsePanelPaddingWithoutOverflow() {
        assertEquals(1.9f, CombatPanels.labelScale(.966f, 36, 76, 1.9f), .0001f);
        assertEquals(1.25f, CombatPanels.labelScale(.966f, 114, 192, 1.25f), .0001f);
        assertEquals(1f, CombatPanels.labelScale(2.4f, 36, 76, 1.9f), .0001f);
        assertEquals(.75f, CombatPanels.labelScale(.75f, 80, 60, 1.9f), .0001f);
    }

    @Test public void fractionalBuffHitTestsRespectPartialLastRows() {
        var buffs = new StatusStrip.HudBounds(30, 90, 6, 7, 3, 4);
        assertTrue(buffs.contains(47.9, 89.9));
        assertTrue(buffs.contains(47.9, 83));
        assertFalse(buffs.contains(47.9, 82.9));
        assertTrue(buffs.contains(30, 82.9));
        assertTrue(buffs.contains(30, 76));
        assertFalse(buffs.contains(30, 75.9));
        assertFalse(buffs.contains(48, 89));
        assertFalse(buffs.contains(30, 90));
    }

    @Test public void scaledInputsAndClippingAgreeOnSmallAndWideScreens() {
        for (int width : new int[]{320, 360, 427, 480, 512, 540, 640, 960, 1280, 1920})
            for (int height : new int[]{240, 270, 320, 360, 540, 720, 1080})
                for (int panelHeight : new int[]{125, 136, 158})
                    for (int percent : new int[]{40, 50, 75, 100, 125}) {
                        var map = MatchHud.Layout.of(width, height);
                        var panel = CombatPanels.layout(width, height, panelHeight, true, true, percent, map);
                        var closed = CombatPanels.layout(width, height, panelHeight, true, false, percent, map);
                        assertEquals(panel.scale(), closed.scale(), 0);
                        assertEquals(panel.left(), closed.left(), 0);
                        assertEquals(panel.top(), closed.top(), 0);
                        if (percent == 50) assertEquals(50, panel.percent());
                        assertTrue(panel.left() + 72 * panel.scale() >= 4);
                        assertTrue(panel.gripX() + 12 <= width);
                        assertTrue(panel.top() - 153 * panel.scale() >= 4);
                        assertFalse(map.contains(panel.gripX() + 11, panel.gripY()));
                        assertTrue(panel.top() >= Math.max(map.row() + map.buttonHeight(),
                                map.decisionY() + MatchHud.Layout.DECISION_HEIGHT)
                                || panel.gripX() + 12 <= Math.min(map.left() - 2, map.decisionX()));
                        assertTrue(panel.stripBottom() - panel.stripCeiling()
                                >= Math.round(26 * panel.scale()) * 2 + 3 + CastProgressBar.height(panel.scale()));
                        assertTrue(panel.stripLeft() >= panel.left() + (72 + 194) * panel.scale());
                        double left = panel.left() + 84 * panel.scale();
                        double y = panel.top() - 30 * panel.scale();
                        assertTrue(panel.contains(left, y));
                        assertFalse(closed.contains(left, y));
                        assertTrue(panel.summary(panel.x(left), panel.y(panel.top() + 20 * panel.scale())));
                        for (int slot = 2; slot <= 5; slot++) {
                            double sx = panel.left() + (291 + (slot - 2) * 37) * panel.scale();
                            double sy = panel.top() + 50 * panel.scale();
                            assertTrue(panel.contains(sx, sy));
                            assertEquals(slot, CombatPanels.skillAt(panel.x(sx), panel.y(sy)));
                        }
                    }
    }
}
