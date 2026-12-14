package dev.mobarena.fullmod.match;

import java.util.Base64;
import java.util.BitSet;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/** One bit per map column. Send the union of friendly sight, never opposing sources. */
public final class SightMask {
    public static final int WIDTH = 2 * MatchMap.HALF + 1;
    public static final int CELLS = WIDTH * WIDTH;
    private static final int BYTES = (CELLS + 7) / 8;

    private SightMask() {}

    public static int index(int x, int z) {
        return x >= 0 && z >= 0 && x < WIDTH && z < WIDTH ? z * WIDTH + x : -1;
    }

    public static String encode(BitSet mask) {
        var codec = new Deflater(Deflater.BEST_SPEED);
        try {
            codec.setInput(mask.toByteArray());
            codec.finish();
            byte[] encoded = new byte[BYTES + 128];
            int length = codec.deflate(encoded);
            if (!codec.finished()) throw new IllegalArgumentException("Oversized team sight mask");
            return Base64.getEncoder().encodeToString(java.util.Arrays.copyOf(encoded, length));
        } finally {
            codec.end();
        }
    }

    public static BitSet decode(String wire) {
        if (wire.length() > (BYTES + 128) * 2) return new BitSet();
        var codec = new Inflater();
        try {
            codec.setInput(Base64.getDecoder().decode(wire));
            byte[] decoded = new byte[BYTES + 1];
            int length = codec.inflate(decoded);
            if (length > BYTES || !codec.finished() || codec.getRemaining() != 0) return new BitSet();
            return BitSet.valueOf(decoded);
        } catch (DataFormatException | IllegalArgumentException invalid) {
            return new BitSet();
        } finally {
            codec.end();
        }
    }
}
