package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;

/** Per-view lookup. Visibility is decided by the unit/ward writer before it decorates a row. */
final class TeleportMarkers {
    private record Timing(long began, long end) {}
    private final long now;
    private Map<Integer, Timing> arrivals;

    TeleportMarkers(long now) { this.now = now; }

    void add(int target, long began, long end) {
        if (now < began || now >= end) return;
        if (arrivals == null) arrivals = new HashMap<>();
        var first = arrivals.get(target);
        if (first == null || end < first.end) arrivals.put(target, new Timing(began, end));
    }

    void write(int target, JsonObject visibleRow) {
        if (arrivals == null) return;
        var first = arrivals.get(target);
        if (first == null) return;
        visibleRow.addProperty("tpRemaining", first.end - now);
        visibleRow.addProperty("tpTotal", first.end - first.began);
    }
}
