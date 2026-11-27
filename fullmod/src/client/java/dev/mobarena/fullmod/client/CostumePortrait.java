package dev.mobarena.fullmod.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Circular costume snapshot with a clockwise experience arc starting at twelve o'clock. */
final class CostumePortrait {
    static final int SIZE = 62;
    private static final int TEXTURE_SIZE = 192;
    private static final float[][] PIXELS = ringPixels();

    private CostumePortrait() {}

    static Identifier texture(String style) {
        return Identifier.fromNamespaceAndPath("mobarena", "textures/gui/costume_portrait/" + style + ".png");
    }

    static void drawHead(GuiGraphics graphics, Identifier portrait, int x, int y) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, portrait, x, y, 0, 0,
                SIZE, SIZE, TEXTURE_SIZE, TEXTURE_SIZE, TEXTURE_SIZE, TEXTURE_SIZE);
    }

    static void drawBackground(GuiGraphics graphics, int x, int y) {
        for (int row = 0; row < SIZE; row++) {
            float dy = row + .5f - SIZE / 2f;
            if (Math.abs(dy) >= 28) continue;
            int span = (int)Math.floor(Math.sqrt(28 * 28 - dy * dy));
            graphics.fill(x + SIZE / 2 - span, y + row, x + SIZE / 2 + span, y + row + 1, 0xff19292f);
        }
    }

    static void drawExperience(GuiGraphics graphics, int x, int y, float progress) {
        for (int row = 0; row < SIZE; row++) {
            int start = 0;
            int previous = 0;
            for (int column = 0; column <= SIZE; column++) {
                float angle = column == SIZE ? -1 : PIXELS[row][column];
                int color = angle < 0 ? 0 : angle < progress ? 0xffbe86ef : 0xff57416a;
                if (color == previous) continue;
                if (previous != 0) graphics.fill(x + start, y + row, x + column, y + row + 1, previous);
                start = column;
                previous = color;
            }
        }
    }

    private static float[][] ringPixels() {
        float[][] pixels = new float[SIZE][SIZE];
        for (int row = 0; row < SIZE; row++) for (int column = 0; column < SIZE; column++) {
            double dx = column + .5 - SIZE / 2.0;
            double dy = SIZE / 2.0 - row - .5;
            double radiusSquared = dx * dx + dy * dy;
            double angle = Math.atan2(dx, dy) / (2 * Math.PI);
            pixels[row][column] = radiusSquared >= 28 * 28 && radiusSquared < 31 * 31
                    ? (float)(angle < 0 ? 1 + angle : angle) : -1;
        }
        return pixels;
    }
}
