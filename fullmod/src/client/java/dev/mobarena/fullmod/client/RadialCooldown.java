package dev.mobarena.fullmod.client;

import net.minecraft.client.gui.GuiGraphics;

import java.util.HashMap;
import java.util.Map;

/** Uncover clockwise from twelve o'clock, batched into horizontal runs instead of one draw per pixel. */
final class RadialCooldown {
    private static final Map<Integer, float[][]> ANGLES = new HashMap<>();
    private RadialCooldown() {}

    static void draw(GuiGraphics graphics, int x, int y, int size, double remaining, int color) {
        float fraction = (float)Math.clamp(remaining, 0, 1);
        if (fraction <= 0 || size <= 0) return;
        if (fraction >= 1) {
            graphics.fill(x, y, x + size, y + size, color);
            return;
        }
        float[][] angles = ANGLES.computeIfAbsent(size, RadialCooldown::angles);
        for (int row = 0; row < size; row++) {
            int start = -1;
            for (int column = 0; column <= size; column++) {
                boolean masked = column < size && angles[row][column] >= 1 - fraction;
                if (masked && start < 0) start = column;
                if (!masked && start >= 0) {
                    graphics.fill(x + start, y + row, x + column, y + row + 1, color);
                    start = -1;
                }
            }
        }
    }

    private static float[][] angles(int size) {
        float[][] values = new float[size][size];
        for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) {
            double angle = Math.atan2(x + .5 - size / 2.0, size / 2.0 - y - .5);
            values[y][x] = (float)((angle + Math.PI * 2) % (Math.PI * 2) / (Math.PI * 2));
        }
        return values;
    }
}
