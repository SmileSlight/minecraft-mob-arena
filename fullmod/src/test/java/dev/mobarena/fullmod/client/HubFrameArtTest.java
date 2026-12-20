package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.match.HubCatalog;
import java.awt.image.BufferedImage;
import java.util.HashSet;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.Test;
import static org.junit.Assert.*;

public final class HubFrameArtTest {
    @Test public void allFramesHaveAnUnbrokenCenteredRimInEveryAtlasBand() throws Exception {
        BufferedImage atlas;
        try (var stream = getClass().getResourceAsStream("/assets/mobarena/textures/gui/hub/frames.png")) {
            assertNotNull(stream);
            atlas = ImageIO.read(stream);
        }
        var used = new HashSet<HubFrameArt.Region>();
        for (var frame : HubCatalog.FRAMES) {
            for (int pixels : new int[]{29, 56, 124, 125}) {
                var src = HubFrameArt.source(frame.id(), pixels);
                String what = frame.id() + " at " + pixels + "px";
                assertTrue(what, used.add(src));
                int x = src.u(), y = src.v(), n = src.size();
                // Bilinear reads outside a tile must only encounter the transparent gutter.
                for (int i = -1; i <= n; i++) {
                    assertEquals(what, 0, atlas.getRGB(x + i, y - 1) >>> 24);
                    assertEquals(what, 0, atlas.getRGB(x + i, y + n) >>> 24);
                    assertEquals(what, 0, atlas.getRGB(x - 1, y + i) >>> 24);
                    assertEquals(what, 0, atlas.getRGB(x + n, y + i) >>> 24);
                }
                // All designs share a clear opening and a metal band at 44.5% of the tile width.
                assertEquals(what, 0, atlas.getRGB(x + n / 2, y + n / 2) >>> 24);
                for (int angle = 0; angle < 360; angle += 10) {
                    int u = x + (int)(n * (.5 + .445 * Math.cos(Math.toRadians(angle))));
                    int v = y + (int)(n * (.5 + .445 * Math.sin(Math.toRadians(angle))));
                    assertTrue(what + " angle " + angle, (atlas.getRGB(u, v) >>> 24) > 128);
                }
            }
        }
    }

    @Test public void mediumBandWrapsAfterElevenFramesAndRetainsTheChosenStyle() {
        assertEquals(new HubFrameArt.Region(921, 777, 90), HubFrameArt.source("moon", 120));
        assertEquals(new HubFrameArt.Region(1, 869, 90), HubFrameArt.source("orchid", 120));
        assertEquals(new HubFrameArt.Region(369, 869, 90), HubFrameArt.source("obsidian", 120));
        assertEquals(new HubFrameArt.Region(461, 869, 90), HubFrameArt.source("aurora", 120));
        assertEquals(HubFrameArt.source("default", 120), HubFrameArt.source("unknown", 120));
    }

    @Test public void panelScalingDoesNotDriftTheFrameAwayFromTheHeadOrExperienceRing() {
        for (int width : new int[]{360, 640, 960, 1280}) {
            int height = Math.max(240, width * 9 / 16);
            for (int percent : new int[]{40, 50, 75, 100, 125}) {
                var layout = CombatPanels.layout(width, height, 125, true, false, percent, MatchHud.Layout.of(width, height));
                var head = CombatPanels.HEAD;
                for (var layer : List.of(CombatPanels.RIM, CombatPanels.XP_RING)) {
                    assertEquals(layout.left() + (head.x() + head.size() / 2f) * layout.scale(),
                            layout.left() + (layer.x() + layer.size() / 2f) * layout.scale(), .001);
                    assertEquals(layout.top() + (head.y() + head.size() / 2f) * layout.scale(),
                            layout.top() + (layer.y() + layer.size() / 2f) * layout.scale(), .001);
                }
            }
        }
    }
}
