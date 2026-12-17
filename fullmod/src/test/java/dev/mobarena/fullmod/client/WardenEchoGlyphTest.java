package dev.mobarena.fullmod.client;

import org.junit.Test;

import static org.junit.Assert.*;

public final class WardenEchoGlyphTest {
    @Test public void eachTierLightsOneSymmetricPairAndOnlyFullChargeTurnsViolet() {
        for (int tier = 1; tier <= 3; tier++) {
            int lit = 0;
            for (int column = -2; column <= 2; column++) {
                float height = WardenEchoGlyph.halfHeight(tier, column, 0);
                assertEquals(height, WardenEchoGlyph.halfHeight(tier, -column, 0), 0);
                if (height > 1) lit++;
            }
            assertEquals(2 * tier - 1, lit);
            int color = WardenEchoGlyph.color(tier);
            assertEquals(tier == 3, ((color >>> 16) & 255) > ((color >>> 8) & 255));
        }
    }

    @Test public void refreshPulsesOnceFor350msWithoutAnimatingUnlitColumns() {
        assertEquals(0, WardenEchoGlyph.pulse(100), 0);
        assertEquals(1, WardenEchoGlyph.pulse(96.5), 1e-5);
        assertEquals(0, WardenEchoGlyph.pulse(93), 0);
        assertEquals(0, WardenEchoGlyph.pulse(5), 0);
        assertEquals(WardenEchoGlyph.halfHeight(2, 2, 0), WardenEchoGlyph.halfHeight(2, 2, 1), 0);
        assertTrue(WardenEchoGlyph.halfHeight(2, 1, 1) > WardenEchoGlyph.halfHeight(2, 1, 0));
    }
}
