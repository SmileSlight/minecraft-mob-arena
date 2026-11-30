package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.engine.EngineClock;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Per-class charge/recast leases; only server tick time determines availability. */
final class SkillLifecycle {
    private record Recast(int remaining, long until) {}
    private final Map<String, ArrayDeque<Long>> spent = new HashMap<>();
    private final Map<String, Recast> recasts = new HashMap<>();

    static int maxCharges(JsonObject skill, int rank) {
        var config = obj(skill, "charges");
        if (config.has("maxByRank") && config.get("maxByRank").isJsonArray()) {
            var arr = config.getAsJsonArray("maxByRank");
            if (!arr.isEmpty()) {
                int idx = Math.clamp(rank - 1, 0, arr.size() - 1);
                return Math.max(1, arr.get(idx).getAsInt());
            }
        }
        return integer(config, "max", 1);
    }
    int charges(String id, JsonObject skill, int rank, long now) {
        var queue = spent.get(id);
        if (queue != null) while (!queue.isEmpty() && queue.peekFirst() <= now) queue.removeFirst();
        return Math.max(0, maxCharges(skill, rank) - (queue == null ? 0 : queue.size()));
    }
    int charges(String id, JsonObject skill, long now) {
        return charges(id, skill, 5, now);
    }
    long ready(String id, long now) {
        var queue = spent.get(id); return queue == null || queue.isEmpty() ? now : queue.peekFirst();
    }
    boolean recast(String id, long now) {
        Recast lease = recasts.get(id); return lease != null && lease.remaining > 0 && lease.until > now;
    }
    void accepted(String id, JsonObject skill, long now, boolean freeCooldown) {
        if (!freeCooldown && skill.has("charges")) {
            var queue = spent.computeIfAbsent(id, ignored -> new ArrayDeque<>());
            long after = queue.isEmpty() ? now : Math.max(now, queue.peekLast());
            queue.addLast(after + Math.max(1, (long)Math.ceil(num(obj(skill, "charges"), "rechargeSeconds", 1) * EngineClock.targetTps())));
        }
        Recast lease = recasts.get(id);
        if (recast(id, now)) {
            if (lease.remaining > 1) recasts.put(id, new Recast(lease.remaining - 1, lease.until));
            else recasts.remove(id);
        } else {
            var config = obj(skill, "recast");
            int count = integer(config, "count", 1);
            if (count > 1) recasts.put(id, new Recast(count - 1, now + Math.max(1, EngineClock.legacyTicksToEngine(integer(config, "windowTicks", 1)))));
        }
    }
    void save(JsonObject out) {
        for (var row : spent.entrySet()) {
            int index = 0;
            for (long ready : row.getValue()) out.addProperty("@charge/" + row.getKey() + "/" + index++, ready);
        }
    }
    void restore(JsonObject saved, JsonObject skills) {
        spent.clear();
        for (var row : saved.entrySet()) {
            String key = row.getKey();
            int delimiter = key.lastIndexOf('/');
            if (!key.startsWith("@charge/") || delimiter <= 8 || delimiter == key.length() - 1
                    || !row.getValue().isJsonPrimitive() || !row.getValue().getAsJsonPrimitive().isNumber()) continue;
            String id = key.substring(8, delimiter);
            if (!skills.has(id) || !skills.getAsJsonObject(id).has("charges")) continue;
            int maximum = integer(obj(skills.getAsJsonObject(id), "charges"), "max", 1);
            try {
                int index = Integer.parseInt(key.substring(delimiter + 1));
                double ready = row.getValue().getAsDouble();
                if (index < 0 || index >= maximum || !Double.isFinite(ready) || ready < 0 || ready >= Long.MAX_VALUE) continue;
                var queue = spent.computeIfAbsent(id, ignored -> new ArrayDeque<>());
                if (queue.size() < maximum) queue.addLast(row.getValue().getAsLong());
            } catch (NumberFormatException ignored) { }
        }
        spent.replaceAll((id, queue) -> new ArrayDeque<>(queue.stream().sorted().toList()));
    }
    boolean reduce(String id, long ticks, double percent, long now) {
        var queue = spent.get(id);
        if (queue == null) return false;
        var next = new ArrayDeque<Long>();
        boolean changed = false;
        for (long ready : queue) {
            long after = now + Math.max(0, (long)Math.ceil(Math.max(0, ready - now) * (1 - percent)) - ticks);
            next.addLast(after); changed |= after < ready;
        }
        spent.put(id, next);
        return changed;
    }
    boolean refillCharge(String id, long now) {
        var queue = spent.get(id);
        if (queue == null) return false;
        while (!queue.isEmpty() && queue.peekFirst() <= now) queue.removeFirst();
        if (queue.isEmpty()) return false;
        long elapsed = queue.removeFirst() - now;
        spent.put(id, new ArrayDeque<>(queue.stream().map(ready -> ready - elapsed).toList()));
        return true;
    }
    void clear() { spent.clear(); recasts.clear(); }
}
