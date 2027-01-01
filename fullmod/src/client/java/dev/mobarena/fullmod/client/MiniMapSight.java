package dev.mobarena.fullmod.client;

import java.util.BitSet;

/** Tracks the last successful texture upload, even when several snapshots arrive between draws. */
final class MiniMapSight {
    interface Pixel {
        void set(int index, boolean visible);
    }

    private final int width;
    private final BitSet changed;
    private BitSet previous;
    private int dx, dz;
    private boolean ready;

    MiniMapSight(int width) {
        this.width = width;
        changed = new BitSet(width * width);
    }

    void reset() {
        ready = false;
        previous = null;
    }

    // MatchFog publishes a new, immutable-in-use BitSet per field. Null means no active fog.
    void redraw(BitSet bits, int offsetX, int offsetZ, Pixel pixels, Runnable upload) {
        boolean sameOrigin = ready && dx == offsetX && dz == offsetZ;
        if (sameOrigin && previous == bits) return;
        int size = width * width;
        if (sameOrigin && offsetX == 0 && offsetZ == 0 && previous != null && bits != null) {
            changed.clear();
            changed.or(previous);
            changed.xor(bits);
            int i = changed.nextSetBit(0);
            if (i < 0 || i >= size) {
                previous = bits;
                return;
            }
            ready = false;
            // A dense transition (e.g. revealing the whole map) is cheaper to scan in order.
            if (changed.cardinality() > size / 2) {
                for (int cell = 0; cell < size; cell++) pixels.set(cell, bits.get(cell));
            } else {
                for (; i >= 0 && i < size; i = changed.nextSetBit(i + 1))
                    pixels.set(i, bits.get(i));
            }
        } else {
            // Rebuild on a new texture, map or origin. Clip shifted masks just like MatchFog.visible.
            ready = false;
            for (int i = 0; i < size; i++) {
                int x = i % width + offsetX, z = i / width + offsetZ;
                boolean inside = x >= 0 && z >= 0 && x < width && z < width;
                pixels.set(i, bits == null || (inside && bits.get(z * width + x)));
            }
        }
        upload.run();
        previous = bits;
        dx = offsetX;
        dz = offsetZ;
        ready = true;
    }
}
