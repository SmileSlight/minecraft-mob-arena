package dev.mobarena.fullmod.server;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** A tower's high-water mark is tied to its lane slot, not to the lifetime of its anchor entity. */
final class TowerPlating {
    static final int COUNT = 5;
    static final int RADIUS = 12;
    static final int TEAM_GOLD = 50, FIRST_TOWER = 300;
    private static final int SECOND = MatchPhaseClock.SECOND;
    private final Map<UUID, Integer> contributors = new HashMap<>();
    private int remaining;

    TowerPlating() { this(true); }
    TowerPlating(boolean laneTower) { remaining = laneTower ? COUNT : 0; }

    void hit(UUID id, int now) {
        if (remaining > 0) contributors.put(id, now);
    }

    boolean eligible(UUID id, int now, boolean activeNearby, double distanceSqr) {
        if (activeNearby && distanceSqr <= RADIUS * RADIUS) return true;
        Integer tick = contributors.get(id);
        return tick != null && tick <= now && now - tick <= 10 * SECOND;
    }

    int remaining() { return remaining; }

    /** Consume the crossed segments even when no attackers are close enough to collect gold. */
    int breakThrough(float health, float maximum) {
        if (!(maximum > 0) || !Float.isFinite(health) || !Float.isFinite(maximum)) return 0;
        int prior = remaining;
        // Compare in health units to avoid rounding a threshold up after a division.
        while (remaining > 0 && health <= maximum * (remaining - 1) / COUNT) remaining--;
        return prior - remaining;
    }

    // Four full minutes of decay, 11:00 through 15:00. The plate count itself never expires.
    static int decay(int age) {
        return Math.clamp(age / (60 * SECOND) - 11, 0, 4);
    }

    static int price(int lane, int tier, int age) {
        if (lane < 0) return 0;
        return tier == 0 ? 120 - 10 * decay(age) : 120;
    }

    /** Extra outer-tower resistance applies to either damage school and falls by 15 per step. */
    static double resistanceMultiplier(int lane, int tier, int age) {
        int extra = lane >= 0 && tier == 0 ? 60 - 15 * decay(age) : 0;
        return 100.0 / (100 + extra);
    }

    /** Recipients are sorted by distance. A simultaneous multi-plate hit pays as individual hits. */
    static int share(int price, int broken, int count, int index) {
        if (count <= 0 || index < 0 || index >= count) return 0;
        return broken * (price / count + (index < price % count ? 1 : 0));
    }
}
