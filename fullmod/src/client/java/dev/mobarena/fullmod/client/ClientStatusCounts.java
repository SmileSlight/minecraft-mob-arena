package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.SceneStatusPackets;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.engine.EngineClock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;

/** Read-only authoritative tiers. A hit captures its own target; no nearest-entity guess is used. */
public final class ClientStatusCounts {
    private record Tier(int count, double until) {}
    private record State(long serverTick, Map<String, Tier> counts) {}
    private record Key(int actor, int serial) {}
    private record Hit(int target, Map<String, Tier> counts, double until) {}
    private record PrivateTier(int count, int maximum, double until) {}
    private record PrivateState(long serverTick, double received, Map<String, PrivateTier> counts) {}
    private static final Map<Integer, State> STATES = new LinkedHashMap<>();
    private static final Map<Key, Hit> HITS = new LinkedHashMap<>();
    private static final Map<Integer, PrivateState> PRIVATE = new LinkedHashMap<>();
    private static ClientLevel world;
    private static final int MAX_ACTORS = 512, MAX_HITS = 256;

    private ClientStatusCounts() {}

    public static void receive(SceneStatusPackets.Counts packet) {
        sameWorld();
        if (world == null || packet.entity() < 0 || packet.tick() < 0) return;
        State previous = STATES.get(packet.entity());
        if (previous != null && previous.serverTick > packet.tick()) return;
        Map<String, Tier> counts = decode(packet.json(), packet.tick(), false);
        if (counts == null) return;
        if (counts.isEmpty()) { STATES.remove(packet.entity()); return; }
        if (previous == null && STATES.size() >= MAX_ACTORS) STATES.remove(STATES.keySet().iterator().next());
        STATES.put(packet.entity(), new State(packet.tick(), counts));
    }

    public static void receive(SceneStatusPackets.Target packet) {
        sameWorld();
        if (world == null || packet.actor() < 0 || packet.target() < 0 || packet.serial() <= 0 || packet.tick() < 0) return;
        Map<String, Tier> counts = decode(packet.json(), packet.tick(), true);
        if (counts == null) return;
        Key key = new Key(packet.actor(), packet.serial());
        if (!HITS.containsKey(key) && HITS.size() >= MAX_HITS) HITS.remove(HITS.keySet().iterator().next());
        HITS.put(key, new Hit(packet.target(), counts, MatchClient.gameTime(world.getGameTime()) + EngineClock.legacyTicksToEngine(80, world)));
    }

    public static void receive(SceneStatusPackets.PrivateMarks packet) {
        sameWorld();
        if (world == null || packet.entity() < 0 || packet.tick() < 0) return;
        PrivateState previous = PRIVATE.get(packet.entity());
        if (previous != null && previous.serverTick > packet.tick()) return;
        Map<String, PrivateTier> counts = decodePrivate(packet.json(), packet.tick());
        if (counts == null) counts = Map.of();
        if (previous == null && PRIVATE.size() >= MAX_ACTORS) PRIVATE.remove(PRIVATE.keySet().iterator().next());
        // Retain a short tombstone for an empty authorization to reject older queued snapshots.
        PRIVATE.put(packet.entity(), new PrivateState(packet.tick(), MatchClient.gameTime(world.getGameTime()), counts));
    }

    public static int count(int target, String key) {
        sameWorld();
        State state = STATES.get(target);
        Tier value = state == null ? null : state.counts.get(key);
        return world != null && value != null && value.until > MatchClient.gameTime(world.getGameTime()) ? value.count : 0;
    }

    public static double remainingTicks(int target, String key) {
        sameWorld();
        State state = STATES.get(target);
        Tier value = state == null ? null : state.counts.get(key);
        return world == null || value == null ? 0 : Math.max(0, value.until - MatchClient.gameTime(world.getGameTime()));
    }

    public static Set<Integer> entities() { sameWorld(); return Set.copyOf(STATES.keySet()); }

    public static int privateCount(int target, String key) {
        PrivateTier value = privateTier(target, key);
        return value == null ? 0 : value.count;
    }

    public static int privateMaximum(int target, String key) {
        PrivateTier value = privateTier(target, key);
        return value == null ? 0 : value.maximum;
    }

    public static double privateRemainingTicks(int target, String key) {
        PrivateTier value = privateTier(target, key);
        return value == null ? 0 : Math.max(0, value.until - MatchClient.gameTime(world.getGameTime()));
    }

    /** Authorization is checked before native visibility so an owned reveal cannot recurse through target filtering. */
    static boolean privateOmenAuthorized(LivingEntity target) {
        sameWorld();
        var client = Minecraft.getInstance();
        if (world == null || client.player == null || !client.player.isAlive() || target.level() != world
                || target == client.player || !target.isAlive() || target.isRemoved() || target.isSpectator()
                || client.player.isAlliedTo(target)) return false;
        var state = PRIVATE.get(target.getId());
        var omen = state == null ? null : state.counts.get("pillager_omen");
        return omen != null && omen.count > 0 && omen.until > MatchClient.gameTime(world.getGameTime());
    }

    public static Set<Integer> privateEntities() {
        sameWorld();
        prunePrivate();
        if (world == null) return Set.of();
        return PRIVATE.entrySet().stream().filter(entry -> entry.getValue().counts.values().stream()
                        .anyMatch(value -> value.until > MatchClient.gameTime(world.getGameTime())))
                .map(Map.Entry::getKey).collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    public static Set<String> privateKeys(int target) {
        sameWorld();
        if (world == null || !privateTargetValid(target)) return Set.of();
        PrivateState state = PRIVATE.get(target);
        if (state == null) return Set.of();
        return state.counts.entrySet().stream().filter(entry -> entry.getValue().until > MatchClient.gameTime(world.getGameTime()))
                .map(Map.Entry::getKey).collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    public static void clearPrivate() { PRIVATE.clear(); }

    private static PrivateTier privateTier(int target, String key) {
        sameWorld();
        if (world == null || !privateTargetValid(target)) {
            return null;
        }
        PrivateState state = PRIVATE.get(target);
        PrivateTier value = state == null ? null : state.counts.get(key);
        return value != null && value.until > MatchClient.gameTime(world.getGameTime()) ? value : null;
    }

    private static boolean privateTargetValid(int target) {
        var client = Minecraft.getInstance();
        return client.player != null && client.player.isAlive() && world != null
                && world.getEntity(target) instanceof LivingEntity entity && entity != client.player
                && !client.player.isAlliedTo(entity) && CombatVisibility.entity(client, entity);
    }

    private static void prunePrivate() {
        if (world == null) { PRIVATE.clear(); return; }
        var client = Minecraft.getInstance();
        if (client.player == null || !client.player.isAlive()) { PRIVATE.clear(); return; }
        double now = MatchClient.gameTime(world.getGameTime());
        PRIVATE.entrySet().removeIf(entry -> {
            var target = world.getEntity(entry.getKey());
            if (target instanceof LivingEntity entity && (!entity.isAlive() || entity.isRemoved())) return true;
            if (target == null && now - entry.getValue().received > EngineClock.legacyTicksToEngine(200, world)) return true;
            return now - entry.getValue().received > EngineClock.legacyTicksToEngine(80, world)
                    && entry.getValue().counts.values().stream().noneMatch(value -> value.until > now);
        });
    }

    public static int cueTarget(int actor, int serial, int fallback) {
        sameWorld();
        Hit hit = HITS.get(new Key(actor, serial));
        return world == null || hit == null || hit.until <= MatchClient.gameTime(world.getGameTime()) ? fallback : hit.target;
    }

    public static int impactCount(int actor, int serial, String key) {
        sameWorld();
        Hit hit = HITS.get(new Key(actor, serial));
        Tier value = hit == null ? null : hit.counts.get(key);
        // A confirmed hit's captured tiers stay fixed even when that hit consumes or removes the live status.
        return world != null && hit != null && hit.until > MatchClient.gameTime(world.getGameTime()) && value != null ? value.count : 0;
    }

    public static void tick() {
        sameWorld();
        if (world == null) return;
        double now = MatchClient.gameTime(world.getGameTime());
        HITS.values().removeIf(value -> value.until <= now);
        STATES.values().removeIf(value -> value.counts.values().stream().noneMatch(tier -> tier.until > now));
        prunePrivate();
    }

    public static void clear(int actor) {
        STATES.remove(actor);
        PRIVATE.remove(actor);
        var client = Minecraft.getInstance();
        if (client.player != null && client.player.getId() == actor) PRIVATE.clear();
        HITS.entrySet().removeIf(value -> value.getKey().actor == actor || value.getValue().target == actor);
    }

    public static void clear() { STATES.clear(); HITS.clear(); PRIVATE.clear(); }

    private static void sameWorld() {
        ClientLevel next = Minecraft.getInstance().level;
        if (next == world) return;
        clear(); world = next;
    }

    private static Map<String, Tier> decode(String json, long serverTick, boolean contact) {
        if (json.length() > 32768) return null;
        try {
            JsonObject object = JsonParser.parseString(json).getAsJsonObject();
            JsonObject counts = ClientRoster.object(object, "counts"), until = ClientRoster.object(object, "until");
            if (counts.size() > 128) return null;
            Map<String, Tier> result = new LinkedHashMap<>();
            double now = MatchClient.gameTime(world.getGameTime());
            for (var entry : counts.entrySet()) {
                String key = entry.getKey();
                if (!ArenaCatalog.clientSnapshot().buffs().containsKey(key) || !until.has(key)) continue;
                double raw = entry.getValue().getAsDouble(), remaining = until.get(key).getAsDouble() - serverTick;
                if (!Double.isFinite(raw) || !Double.isFinite(remaining) || raw <= 0 || raw > 256 || raw != Math.rint(raw)) continue;
                result.put(key, new Tier((int)raw, now + Math.clamp(remaining, 0, 12000.0 * EngineClock.scale(world))));
            }
            if (contact) {
                JsonObject recent = ClientRoster.object(object, "recentCounts"), expiry = ClientRoster.object(object, "recentUntil");
                if (recent.size() > 128) return null;
                for (var entry : recent.entrySet()) {
                    String key = entry.getKey();
                    if (result.containsKey(key) || !ArenaCatalog.clientSnapshot().buffs().containsKey(key) || !expiry.has(key)) continue;
                    double raw = entry.getValue().getAsDouble(), remaining = expiry.get(key).getAsDouble() - serverTick;
                    if (!Double.isFinite(raw) || !Double.isFinite(remaining) || raw <= 0 || raw > 256 || raw != Math.rint(raw) || remaining <= 0) continue;
                    result.put(key, new Tier((int)raw, now + Math.min(EngineClock.legacyTicksToEngine(4, world), remaining)));
                }
            }
            return Map.copyOf(result);
        } catch (RuntimeException invalid) { return null; }
    }

    private static Map<String, PrivateTier> decodePrivate(String json, long serverTick) {
        if (json.length() > 32768) return null;
        try {
            JsonObject object = JsonParser.parseString(json).getAsJsonObject();
            if (!object.has("counts") || !object.has("until") || !object.has("maximum")
                    || !object.get("counts").isJsonObject() || !object.get("until").isJsonObject()
                    || !object.get("maximum").isJsonObject()) return null;
            JsonObject counts = object.getAsJsonObject("counts"), until = object.getAsJsonObject("until"),
                    maximum = object.getAsJsonObject("maximum");
            if (counts.size() > 128 || until.size() > 128 || maximum.size() > 128) return null;
            Map<String, PrivateTier> result = new LinkedHashMap<>();
            double now = MatchClient.gameTime(world.getGameTime());
            for (var entry : counts.entrySet()) {
                String key = entry.getKey();
                if (!ArenaCatalog.clientSnapshot().buffs().containsKey(key) || !until.has(key) || !maximum.has(key)) continue;
                double raw = entry.getValue().getAsDouble(), limit = maximum.get(key).getAsDouble(),
                        remaining = until.get(key).getAsDouble() - serverTick;
                if (!Double.isFinite(raw) || !Double.isFinite(limit) || !Double.isFinite(remaining)
                        || raw <= 0 || raw > 4096 || limit < 1 || limit == 1 && !ClientRoster.flag(ArenaCatalog.clientSnapshot().buff(key), "privateMark") || limit > 4096
                        || raw != Math.rint(raw) || limit != Math.rint(limit) || remaining <= 0) continue;
                result.put(key, new PrivateTier((int)raw, (int)limit, now + Math.min(remaining, 12000.0 * EngineClock.scale(world))));
            }
            return Map.copyOf(result);
        } catch (RuntimeException invalid) { return null; }
    }
}
