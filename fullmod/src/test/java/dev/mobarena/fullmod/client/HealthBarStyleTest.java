package dev.mobarena.fullmod.client;

import java.io.IOException;
import javax.imageio.ImageIO;
import org.junit.Test;

import static dev.mobarena.fullmod.client.HealthBarStyle.*;
import static org.junit.Assert.*;

public final class HealthBarStyleTest {
    @Test public void redAndBluePlayersBothSeeTheirOwnUnitsInBlue() {
        for (int viewer : new int[]{0, 1}) {
            assertSame(ALLY, forUnit(viewer, viewer));
            assertSame(ENEMY, forUnit(viewer, 1 - viewer));
            assertSame(ENEMY, forUnit(viewer, -1)); // Jungle, including river and objectives.
        }
        assertSame(ENEMY, forUnit(-1, -1));
    }

    @Test public void inspectingSelfOverridesTheServerAllyFlag() {
        assertSame(SELF, relation(true, true));
        assertSame(SELF, relation(true, false));
        assertSame(ALLY, relation(false, true));
        assertSame(ENEMY, relation(false, false));
    }

    @Test public void nativeTextureRemoteBarsAndInspectionUseTheSameColorFamily() throws IOException {
        try (var in = getClass().getResourceAsStream("/assets/mobarena/textures/gui/overhead_health.png")) {
            assertNotNull(in);
            var texture = ImageIO.read(in);
            for (var style : HealthBarStyle.values()) {
                int y = (2 * style.textureRow + 1) * texture.getHeight() / 8;
                for (int color : new int[]{texture.getRGB(4, y), style.light, style.dark}) {
                    int red = color >> 16 & 255, green = color >> 8 & 255, blue = color & 255;
                    assertTrue(style + " " + Integer.toHexString(color), switch (style) {
                        case SELF -> green > Math.max(red, blue);
                        case ALLY -> blue > Math.max(red, green);
                        case ENEMY -> red > Math.max(green, blue);
                    });
                }
            }
        }
    }
}
