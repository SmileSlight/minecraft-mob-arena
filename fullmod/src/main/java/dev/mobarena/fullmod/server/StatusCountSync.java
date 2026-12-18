package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.SceneStatusPackets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** Exact presentation counts and confirmed hit targets; never a second gameplay state store. */
public final class StatusCountSync {
    private static final int RECENT_TICKS = 4;
    private static final Map<LivingEntity, Tracked> TRACKED = new LinkedHashMap<>();
    private static final int MAX_PRIVATE_MARKS = 4096;
    private static final String EMPTY_PRIVATE_MARKS = "{\"counts\":{},\"until\":{},\"maximum\":{}}";
    private static final Map<PrivateKey, PrivateSent> PRIVATE_MARKS = new LinkedHashMap<>();
    private static final Map<LivingEntity, Set<ServerPlayer>> PRIVATE_OWNERS = new LinkedHashMap<>();
    private record PrivateKey(ServerPlayer source, LivingEntity target) {}
    private record PrivateSent(ServerLevel world, int entity, String hero, String json) {}
    private record Ended(int count, long until) {}
    private static final class Tracked {
        JsonObject counts = new JsonObject();
        final Map<String, Ended> recent = new HashMap<>();
        String sent = "";
    }
    private StatusCountSync() {}

    static void present(LivingEntity target) {
        long now = ArenaServer.now(target);
        presentPrivate(target, now);
        var projection = ArenaStatuses.countProjection(target);
        var counts = projection.getAsJsonObject("counts");
        var tracked = TRACKED.get(target);
        if (tracked == null) {
            if (counts.isEmpty() || TRACKED.size() >= 1024) return;
            tracked = new Tracked();
            TRACKED.put(target, tracked);
        }
        for (var prior : tracked.counts.entrySet()) if (!counts.has(prior.getKey()))
            tracked.recent.put(prior.getKey(), new Ended(prior.getValue().getAsInt(), now + RECENT_TICKS));
        for (String key : counts.keySet()) tracked.recent.remove(key);
        tracked.recent.entrySet().removeIf(row -> row.getValue().until <= now);
        tracked.counts = counts.deepCopy();
        addRecent(projection, tracked, now);
        String json = projection.toString();
        if (!json.equals(tracked.sent)) {
            tracked.sent = json;
            broadcast(target, new SceneStatusPackets.Counts(target.getId(), now, json));
        }
        if (counts.isEmpty() && tracked.recent.isEmpty()) TRACKED.remove(target);
    }

    private static void addRecent(JsonObject projection, Tracked tracked, long now) {
        var recent = new JsonObject();
        var until = new JsonObject();
        if (tracked != null) for (var row : tracked.recent.entrySet()) if (row.getValue().until > now) {
            recent.addProperty(row.getKey(), row.getValue().count);
            until.addProperty(row.getKey(), row.getValue().until);
        }
        projection.add("recentCounts", recent);
        projection.add("recentUntil", until);
    }

    /** Captured before native damage so a lethal hit cannot erase its tier metadata. */
    static JsonObject snapshot(LivingEntity target) {
        var projection = ArenaStatuses.countProjection(target);
        addRecent(projection, TRACKED.get(target), ArenaServer.now(target));
        return projection;
    }

    static void confirmed(ServerPlayer source, int serial, LivingEntity target, JsonObject snapshot) {
        ServerLevel level = source.level();
        var cue = new SceneStatusPackets.Target(source.getId(), serial, target.getId(), ArenaServer.now(target), snapshot.toString());
        for (ServerPlayer viewer : level.players()) if ((viewer.distanceToSqr(source) < 96 * 96
                || viewer.distanceToSqr(target) < 96 * 96) && MatchVision.allowTracking(viewer, source)
                && MatchVision.allowTracking(viewer, target) && ServerPlayNetworking.canSend(viewer, SceneStatusPackets.Target.TYPE))
            ServerPlayNetworking.send(viewer, cue);
    }

    static void replayTarget(ServerPlayer source, int serial, LivingEntity target, ServerPlayer viewer) {
        if (target == null || !MatchVision.allowTracking(viewer, source) || !MatchVision.allowTracking(viewer, target)
                || !ServerPlayNetworking.canSend(viewer, SceneStatusPackets.Target.TYPE)) return;
        ServerPlayNetworking.send(viewer, new SceneStatusPackets.Target(source.getId(), serial, target.getId(),
                ArenaServer.now(target), snapshot(target).toString()));
    }

    static void replay(LivingEntity target, ServerPlayer viewer) {
        long now = ArenaServer.now(target);
        if (ServerPlayNetworking.canSend(viewer, SceneStatusPackets.Counts.TYPE))
            ServerPlayNetworking.send(viewer, new SceneStatusPackets.Counts(target.getId(), now, snapshot(target).toString()));
        syncPrivate(viewer, target, ArenaStatuses.privateMarkProjection(target).get(viewer), now, true);
    }

    private static void presentPrivate(LivingEntity target, long now) {
        var projections = ArenaStatuses.privateMarkProjection(target);
        var previous = PRIVATE_OWNERS.get(target);
        if (previous != null) for (ServerPlayer source : List.copyOf(previous)) if (!projections.containsKey(source))
            syncPrivate(source, target, null, now, false);
        for (var row : projections.entrySet()) syncPrivate(row.getKey(), target, row.getValue(), now, false);
    }

    private static boolean privateVisible(ServerPlayer source, LivingEntity target) {
        return source.isAlive() && !source.isRemoved() && !source.isSpectator() && ArenaServer.active(source)
                && source.level() == target.level() && target.isAlive() && !target.isRemoved() && !target.isSpectator()
                && source.distanceToSqr(target) < 96 * 96 && source.level().hasChunkAt(target.blockPosition())
                && ArenaFields.recipient(source, target, "enemy")
                && (!target.isInvisibleTo(source) || PillagerRuntime.revealed(source, target))
                && CombatVision.entity(source, target);
    }

    private static boolean canPrivate(ServerPlayer source, ServerLevel world) {
        return !source.isRemoved() && source.level() == world
                && ServerPlayNetworking.canSend(source, SceneStatusPackets.PrivateMarks.TYPE);
    }

    private static void syncPrivate(ServerPlayer source, LivingEntity target, JsonObject projection, long now, boolean replay) {
        var key = new PrivateKey(source, target);
        var previous = PRIVATE_MARKS.get(key);
        if (projection == null || projection.getAsJsonObject("counts").isEmpty() || !privateVisible(source, target)
                || !canPrivate(source, source.level())) {
            if (previous != null) removePrivate(key, previous);
            return;
        }
        String json = projection.toString();
        if (json.length() > 32768) {
            if (previous != null) removePrivate(key, previous);
            return;
        }
        String hero = ArenaServer.heroId(source);
        if (!replay && previous != null && previous.world == source.level() && previous.entity == target.getId()
                && previous.hero.equals(hero) && previous.json.equals(json)) return;
        if (previous == null && PRIVATE_MARKS.size() >= MAX_PRIVATE_MARKS) {
            var eldest = PRIVATE_MARKS.entrySet().iterator().next();
            removePrivate(eldest.getKey(), eldest.getValue());
        }
        // Replays are forced: a client may have unloaded this target while its server layers continued.
        ServerPlayNetworking.send(source, new SceneStatusPackets.PrivateMarks(target.getId(), now, json));
        PRIVATE_MARKS.put(key, new PrivateSent(source.level(), target.getId(), hero, json));
        PRIVATE_OWNERS.computeIfAbsent(target, ignored -> new LinkedHashSet<>()).add(source);
    }

    private static void removePrivate(PrivateKey key, PrivateSent previous) {
        PRIVATE_MARKS.remove(key);
        var owners = PRIVATE_OWNERS.get(key.target);
        if (owners != null) {
            owners.remove(key.source);
            if (owners.isEmpty()) PRIVATE_OWNERS.remove(key.target);
        }
        // Never clear an old dimension's entity ID inside the caster's new client world.
        if (canPrivate(key.source, previous.world))
            ServerPlayNetworking.send(key.source, new SceneStatusPackets.PrivateMarks(previous.entity, ArenaServer.now(key.target), EMPTY_PRIVATE_MARKS));
    }

    private static void broadcast(LivingEntity target, SceneStatusPackets.Counts cue) {
        if (!(target.level() instanceof ServerLevel level)) return;
        for (ServerPlayer viewer : level.players()) if (viewer.distanceToSqr(target) < 96 * 96 && MatchVision.allowTracking(viewer, target)
                && ServerPlayNetworking.canSend(viewer, SceneStatusPackets.Counts.TYPE)) ServerPlayNetworking.send(viewer, cue);
    }

    static void tick(long raw) {
        for (var target : List.copyOf(TRACKED.keySet())) {
            var tracked = TRACKED.get(target);
            if (!target.isAlive() || target.isRemoved()) { TRACKED.remove(target); continue; }
            if (tracked.recent.isEmpty()) continue;
            long now = MatchRooms.localTime(target, raw);
            if (tracked.recent.values().stream().anyMatch(row -> row.until <= now)) present(target);
        }
        for (var row : List.copyOf(PRIVATE_MARKS.entrySet())) {
            var key = row.getKey(); var previous = row.getValue();
            if (key.source.level() != previous.world || !previous.hero.equals(ArenaServer.heroId(key.source))
                    || !privateVisible(key.source, key.target)) removePrivate(key, previous);
        }
    }

    static void reset() {
        for (var row : List.copyOf(PRIVATE_MARKS.entrySet())) removePrivate(row.getKey(), row.getValue());
        PRIVATE_MARKS.clear(); PRIVATE_OWNERS.clear(); TRACKED.clear();
    }
}
