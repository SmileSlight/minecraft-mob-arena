package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/** Only a public respawn countdown ending in the same round starts a revival.
 * The live entity and costume may arrive a few ticks after the scoreboard. */
final class HeroRevival {
    private static final long GRACE_NANOS = 450_000_000L;
    private final Map<UUID, Long> pending = new HashMap<>();
    private final Set<UUID> waiting = new HashSet<>();
    private JsonObject previous;
    private int room, round;

    void clear() {
        previous = null;
        waiting.clear();
        pending.clear();
    }

    void update(JsonObject view, long now, Predicate<UUID> play) {
        if (view != previous) {
            previous = view;
            if (!view.has("phase") || !"playing".equals(view.get("phase").getAsString())
                    || !view.has("room") || !view.has("round") || !view.has("players")) {
                waiting.clear();
                pending.clear();
                return;
            }
            if (room != view.get("room").getAsInt() || round != view.get("round").getAsInt()) {
                room = view.get("room").getAsInt();
                round = view.get("round").getAsInt();
                waiting.clear();
                pending.clear();
            }
            var online = new HashSet<UUID>();
            for (var element : view.getAsJsonArray("players")) {
                var row = element.getAsJsonObject();
                if (!row.has("id") || row.has("offline") && row.get("offline").getAsBoolean()) continue;
                UUID id;
                try { id = UUID.fromString(row.get("id").getAsString()); }
                catch (IllegalArgumentException invalid) { continue; }
                online.add(id);
                if (row.has("respawn") && row.get("respawn").getAsInt() > 0) {
                    pending.remove(id);
                    waiting.add(id);
                } else if (waiting.remove(id)) {
                    pending.put(id, now + GRACE_NANOS);
                }
            }
            waiting.retainAll(online);
            pending.keySet().retainAll(online);
        }
        if (!pending.isEmpty()) pending.entrySet().removeIf(row -> now >= row.getValue() || play.test(row.getKey()));
    }
}
