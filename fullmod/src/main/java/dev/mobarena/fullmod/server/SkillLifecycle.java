package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.engine.EngineClock;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Per-class charge/recast leases; only server tick time determines availability. */
final class SkillLifecycle {
    record Recast(int remaining, long until) {}
    /** A pending refill is a cast lock only if the last stored use has been spent. */
    record ChargeState(int available, int maximum, long nextAt) {
        int cooldownTicks(long now) {
            return available > 0 ? 0 : (int)Math.clamp(nextAt - now, 0L, Integer.MAX_VALUE);
        }
    }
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
    ChargeState chargeState(String id, JsonObject skill, int rank, long now) {
        var queue = spent.get(id);
        if (queue != null) while (!queue.isEmpty() && queue.peekFirst() <= now) queue.removeFirst();
        int maximum = maxCharges(skill, rank);
        if (queue == null || queue.isEmpty()) return new ChargeState(maximum, maximum, 0);
        return new ChargeState(Math.max(0, maximum - queue.size()), maximum, queue.peekFirst());
    }
    int charges(String id, JsonObject skill, int rank, long now) {
        return chargeState(id, skill, rank, now).available();
    }
    int charges(String id, JsonObject skill, long now) {
        return charges(id, skill, 5, now);
    }
    long ready(String id, long now) {
        var queue = spent.get(id); return queue == null || queue.isEmpty() ? now : queue.peekFirst();
    }
    Recast recastState(String id, long now) {
        Recast lease = recasts.get(id);
        return lease != null && lease.remaining > 0 && lease.until > now ? lease : null;
    }
    boolean recast(String id, long now) { return recastState(id, now) != null; }
    void endRecast(String id) { recasts.remove(id); }
    /** A bite opens the window. Only the second press consumes the graves. */
    static boolean prepareBite(JsonObject privateCopy, boolean recast) {
        var effects = arr(privateCopy, "effects");
        effects.asList().removeIf(row -> recast != "zombie_grave_raise".equals(str(row.getAsJsonObject(), "type", "")));
        if (recast) privateCopy.remove("area");
        return recast;
    }
    /** Only the detach/swap belongs to the second press. Never replay entry buffs or enemy targeting. */
    static boolean prepareLinkedRecast(JsonObject privateCopy) {
        for (var row : arr(privateCopy, "effects")) {
            JsonObject effect = row.getAsJsonObject();
            String type = str(effect, "type", "");
            if (!type.equals("parasite_attach") && !type.equals("swap_decoy")) continue;
            effect.addProperty("mode", type.equals("parasite_attach") ? "detach" : "swap");
            effect.addProperty("target", "self");
            var only = new com.google.gson.JsonArray();
            only.add(effect);
            privateCopy.add("effects", only);
            privateCopy.remove("requireInitialTarget");
            privateCopy.remove("targetRange");
            return true;
        }
        return false;
    }
    static double cost(JsonObject skill, String field, boolean recasting) {
        return recasting ? 0 : num(skill, field, 0);
    }
    static boolean atLanding(Vec3 feet, Vec3 destination) {
        return destination != null && feet.distanceToSqr(destination) <= .35 * .35;
    }
    void accepted(String id, JsonObject skill, long now, boolean freeCooldown) {
        accepted(id, skill, now, freeCooldown, recast(id, now));
    }
    void accepted(String id, JsonObject skill, long now, boolean freeCooldown, boolean recasting) {
        if (!freeCooldown && skill.has("charges")) {
            var queue = spent.computeIfAbsent(id, ignored -> new ArrayDeque<>());
            long after = queue.isEmpty() ? now : Math.max(now, queue.peekLast());
            queue.addLast(after + Math.max(1, (long)Math.ceil(num(obj(skill, "charges"), "rechargeSeconds", 1) * EngineClock.targetTps())));
        }
        if (recasting) {
            // The press used a live window. A late windup may finish, but never start a new chain.
            Recast lease = recastState(id, now);
            if (lease != null && lease.remaining > 1) recasts.put(id, new Recast(lease.remaining - 1, lease.until));
            else recasts.remove(id);
        } else {
            var config = obj(skill, "recast");
            int count = integer(config, "count", integer(config, "maxUses", 1));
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
        clear();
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
    boolean refillAllCharges(String id, long now) {
        var queue = spent.remove(id);
        return queue != null && !queue.isEmpty() && queue.peekLast() > now;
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
