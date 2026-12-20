package dev.mobarena.fullmod.server;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/** Owned by a single cannon minion. Only actual health loss updates the last contact time. */
final class CannonAssists {
    static final int WINDOW = 10 * MatchPhaseClock.SECOND;
    private final Map<UUID, Integer> hits = new LinkedHashMap<>();

    void hit(UUID player, int tick) {
        hits.put(player, tick);
    }

    // An execute already paid its support separately and transferred the kill to their ally.
    void remove(UUID player) { hits.remove(player); }

    // Split half the cannon's value without reducing the killer's reward. A friendly tower or
    // minion may secure the last hit. Only connected, participating champions share the pool.
    Map<UUID, Integer> split(int tick, int gold, UUID killer, Predicate<UUID> teammate) {
        var contributors = hits.entrySet().stream()
                .filter(entry -> entry.getValue() <= tick && tick - entry.getValue() <= WINDOW)
                .map(Map.Entry::getKey)
                .filter(id -> !id.equals(killer) && teammate.test(id)).toList();
        if (contributors.isEmpty()) return Map.of();
        int pool = gold / 2;
        var awards = new HashMap<UUID, Integer>();
        for (int i = 0; i < contributors.size(); i++) {
            // Give the indivisible remainder to the earliest contributors in a stable order.
            awards.put(contributors.get(i), pool / contributors.size() + (i < pool % contributors.size() ? 1 : 0));
        }
        return awards;
    }
}
