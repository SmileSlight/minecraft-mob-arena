package dev.mobarena.fullmod.client;

import java.util.BitSet;
import java.util.Random;
import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

public final class FogShadeTest {
    @Test public void exteriorCellsStayDarkEvenAtFullyVisibleEdges() {
        int width = 225;
        var cells = new BitSet();
        compare(cells, width);
        cells.set(0, width * width + 7); // Padding bits are outside the map.
        compare(cells, width);
        for (int i : new int[]{0, width - 1, width * (width - 1), width * width - 1}) {
            cells.clear();
            cells.set(i);
            compare(cells, width);
        }
    }

    @Test public void rollingRowsMatchTheFourCellReference() {
        var random = new Random(0x5eed);
        for (int width : new int[]{1, 2, 3, 63, 64, 65, 225}) {
            byte[] data = new byte[(width * width + 7) / 8];
            for (int i = 0; i < 8; i++) {
                random.nextBytes(data);
                compare(BitSet.valueOf(data), width);
            }
        }
    }

    private static void compare(BitSet bits, int width) {
        var original = (BitSet) bits.clone();
        var shade = new FogShade(bits, width);
        int[] alpha = {0, 10, 39, 68, 78};
        int[] actual = new int[width + 1], expected = new int[width + 1];
        for (int z = 0; z <= width; z++) {
            shade.nextRow(actual);
            for (int x = 0; x <= width; x++) {
                int cover = 0;
                for (int j = z - 1; j <= z; j++) {
                    for (int i = x - 1; i <= x; i++) {
                        if (i < 0 || j < 0 || i >= width || j >= width || !bits.get(j * width + i)) cover++;
                    }
                }
                expected[x] = alpha[cover];
            }
            assertArrayEquals("row " + z + " of width " + width, expected, actual);
        }
        assertEquals(original, bits);
    }
}
