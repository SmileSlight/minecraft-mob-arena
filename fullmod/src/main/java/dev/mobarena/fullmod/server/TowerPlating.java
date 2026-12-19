package dev.mobarena.fullmod.server;

/** A tower's high-water mark is tied to its lane slot, not to the lifetime of its anchor entity. */
final class TowerPlating {
    static final int COUNT = 5;
    static final int RADIUS = 14;
    private int remaining = COUNT;

    int remaining() { return remaining; }

    /** Consume the crossed segments even when no attackers are close enough to collect gold. */
    int breakThrough(float health, float maximum) {
        if (!(maximum > 0) || !Float.isFinite(health) || !Float.isFinite(maximum)) return 0;
        int prior = remaining;
        // Compare in health units to avoid rounding a threshold up after a division.
        while (remaining > 0 && health <= maximum * (remaining - 1) / COUNT) remaining--;
        return prior - remaining;
    }

    static int price(int lane, int tier) {
        if (lane < 0) return 50;
        return tier == 0 ? 125 : tier == 1 ? 75 : 50;
    }

    /** Recipients are sorted by distance. A simultaneous multi-plate hit pays as individual hits. */
    static int share(int price, int broken, int count, int index) {
        if (count <= 0 || index < 0 || index >= count) return 0;
        return broken * (price / count + (index < price % count ? 1 : 0));
    }
}
