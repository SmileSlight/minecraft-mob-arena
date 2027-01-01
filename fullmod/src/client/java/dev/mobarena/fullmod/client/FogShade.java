package dev.mobarena.fullmod.client;

import java.util.BitSet;

/** Converts one square sight mask to vertex alpha, in row order, without changing visibility. */
final class FogShade {
    private static final int[] DENSITY = {0, 10, 39, 68, 78};
    private final BitSet visible;
    private final int[] above;
    private int z;

    FogShade(BitSet visible, int width) {
        this.visible = visible;
        above = new int[width];
    }

    void nextRow(int[] row) {
        // A vertex touches two adjacent columns of two cells each. The previous
        // row and column supply three of them. Treat all exterior cells as dark.
        int width = above.length;
        int left = 0;
        for (int x = 0; x < width; x++) {
            int below = z < width && visible.get(z * width + x) ? 1 : 0;
            int right = above[x] + below;
            above[x] = below;
            row[x] = DENSITY[4 - left - right];
            left = right;
        }
        row[width] = DENSITY[4 - left];
        z++;
    }
}
