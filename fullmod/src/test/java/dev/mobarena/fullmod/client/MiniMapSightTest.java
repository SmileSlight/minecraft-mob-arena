package dev.mobarena.fullmod.client;

import java.util.BitSet;
import java.util.Random;
import org.junit.Test;

import static org.junit.Assert.*;

public final class MiniMapSightTest {
    private static final int W = 225, N = W * W;
    private final MiniMapSight sight = new MiniMapSight(W);
    private final boolean[] image = new boolean[N];
    private int writes, uploads;

    private void draw(BitSet bits, int dx, int dz, int expectedWrites) {
        BitSet original = bits == null ? null : (BitSet) bits.clone();
        writes = uploads = 0;
        sight.redraw(bits, dx, dz, (i, visible) -> {
            image[i] = visible;
            writes++;
        }, () -> uploads++);
        assertEquals(original, bits);
        assertEquals(expectedWrites, writes);
        assertEquals(expectedWrites == 0 ? 0 : 1, uploads);
        for (int i = 0; i < N; i++) {
            int x = i % W + dx, z = i / W + dz;
            boolean valid = x >= 0 && z >= 0 && x < W && z < W;
            assertEquals(bits == null || (valid && bits.get(z * W + x)), image[i]);
        }
    }

    @Test public void onlyDifferencesSinceTheLastDrawAreWritten() {
        var mask = new BitSet();
        draw(mask, 0, 0, N);
        draw(mask, 0, 0, 0);
        draw(new BitSet(), 0, 0, 0);
        var next = new BitSet();
        next.set(0);
        next.set(N - 1);
        next.set(N, N + 7); // unused padding in the wire format
        draw(next, 0, 0, 2);
        var last = (BitSet) next.clone();
        last.clear(N, N + 7);
        draw(last, 0, 0, 0);
        // Multiple snapshots can arrive before the next frame.
        last = (BitSet) last.clone();
        last.flip(0, N);
        last.flip(1, N);
        draw(last, 0, 0, 1);
        var inverted = (BitSet) last.clone();
        inverted.flip(0, N);
        draw(inverted, 0, 0, N);
        var dense = (BitSet) inverted.clone();
        dense.flip(0, N / 2 + 1);
        draw(dense, 0, 0, N);
        draw(dense, 0, 0, 0);
    }

    @Test public void resetOriginAndMissingSightRequireFullRefresh() {
        var bits = new BitSet();
        bits.set(0, N);
        draw(bits, 0, 0, N);
        sight.reset();
        draw(bits, 0, 0, N);
        draw(bits, 1, -1, N);
        draw(bits, 1, -1, 0);
        draw(bits, -1, 1, N);
        draw(bits, 0, 0, N);
        draw(null, 0, 0, N);
        draw(new BitSet(), 0, 0, N);
        draw(null, 0, 0, N);
    }

    @Test public void failedUploadCannotPoisonTheNextDelta() {
        var first = new BitSet();
        draw(first, 0, 0, N);
        var next = new BitSet();
        next.set(17);
        assertThrows(IllegalStateException.class, () -> sight.redraw(next, 0, 0,
                (i, seen) -> image[i] = seen, () -> { throw new IllegalStateException(); }));
        draw(first, 0, 0, N);
    }

    @Test public void randomUpdatesMatchFullRaster() {
        var random = new Random(417);
        var bits = new BitSet();
        draw(bits, 0, 0, N);
        for (int frame = 0; frame < 80; frame++) {
            var delta = new BitSet();
            for (int i = 0; i < frame * 19; i++) delta.flip(random.nextInt(N));
            bits = (BitSet) bits.clone();
            bits.xor(delta);
            draw(bits, 0, 0, delta.cardinality());
        }
    }
}
