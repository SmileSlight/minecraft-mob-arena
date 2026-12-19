package dev.mobarena.fullmod.match;

import java.util.Base64;
import java.util.BitSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/** One bit per map column. Send the union of friendly sight, never opposing sources. */
public final class SightMask {
    public static final int WIDTH = 2 * MatchMap.HALF + 1;
    public static final int CELLS = WIDTH * WIDTH;
    private static final int BYTES = (CELLS + 7) / 8;
    private static final ConcurrentHashMap<Integer, Terrain> TERRAINS = new ConcurrentHashMap<>();

    private SightMask() {}

    /** Shared only by translated instances of the same layout. Contains no players or team sight. */
    public static Terrain terrain(MatchMap map) {
        return TERRAINS.computeIfAbsent(map.layoutVersion(), ignored -> new Terrain(map));
    }

    public static final class Terrain {
        private final short[] brush = new short[CELLS];
        private final BitSet rock = new BitSet(CELLS);

        private Terrain(MatchMap map) {
            for (int z = 0; z < WIDTH; z++) {
                for (int x = 0; x < WIDTH; x++) {
                    int id = index(x, z);
                    var at = map.at(x - MatchMap.HALF, z - MatchMap.HALF);
                    brush[id] = (short) map.brushId(at);
                    if (!map.inside(at) || map.wall(at)) rock.set(id);
                }
            }
        }

        public int brush(int cell) { return brush[cell]; }
        public boolean wall(int cell) { return rock.get(cell); }
    }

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
