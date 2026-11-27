package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.ArenaGeometryPackets;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.CombatRadii;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;

/** Sends surface and radius changes to viewers who are eligible to select the unit. */
final class ArenaGeometrySync {
    private static final int MAX_TARGETS = 192;
    private static final double TRACK_DISTANCE_SQUARED = 72 * 72;
    private static final Map<ServerPlayer, Set<LivingEntity>> TRACKED = new HashMap<>();
    private static final Map<ServerPlayer, Viewer> SENT = new HashMap<>();
    private record Viewer(ServerLevel level, long revision, Map<Integer, ArenaGeometryPackets.Actor> actors) {}

    private ArenaGeometrySync() {}

    static void track(ServerPlayer viewer, LivingEntity entity) {
        if (!(entity instanceof ArmorStand) && ServerPlayNetworking.canSend(viewer, ArenaGeometryPackets.Actor.TYPE))
            TRACKED.computeIfAbsent(viewer, ignored -> new HashSet<>()).add(entity);
    }

    static void untrack(ServerPlayer viewer, LivingEntity entity) {
        Set<LivingEntity> entries = TRACKED.get(viewer);
        if (entries != null) entries.remove(entity);
        Viewer sent = SENT.get(viewer);
        if (sent != null && sent.actors.remove(entity.getId()) != null) remove(viewer, entity.getId());
    }

    static void forget(ServerPlayer viewer) { TRACKED.remove(viewer); SENT.remove(viewer); }
    static void clear() { TRACKED.clear(); SENT.clear(); }

    static void flush(MinecraftServer server) {
        long revision = ArenaCatalog.snapshot().revision();
        for (ServerPlayer viewer : server.getPlayerList().getPlayers()) {
            if (!ServerPlayNetworking.canSend(viewer, ArenaGeometryPackets.Actor.TYPE)) continue;
            Viewer previous = SENT.get(viewer);
            CombatRadii own = ArenaRadii.configured(viewer);
            if (own == null || !viewer.isAlive() || viewer.isSpectator()) {
                if (previous != null) previous.actors.keySet().forEach(id -> remove(viewer, id));
                SENT.remove(viewer);
                continue;
            }
            // Respawn replaces ServerPlayer while the connection's native entity
            // tracking can survive. Rebuild from that authority instead of waiting
            // for START_TRACKING events that need not be replayed for the new body.
            if (previous == null || previous.level != viewer.level()) refreshTracking(viewer, server.getPlayerList().getViewDistance());
            var current = new Viewer(viewer.level(), revision, new HashMap<>());
            add(current, viewer, own);
            Set<LivingEntity> tracked = TRACKED.computeIfAbsent(viewer, ignored -> new HashSet<>());
            tracked.removeIf(target -> target.isRemoved() || target.level() != viewer.level()
                    || !PlayerLookup.tracking(target).contains(viewer));
            tracked.stream()
                    .filter(target -> target != viewer && target.level() == viewer.level() && target.isAlive()
                            && !target.isSpectator() && !target.isRemoved()
                            && (!target.isInvisibleTo(viewer) || PillagerRuntime.revealed(viewer, target))
                            && horizontalDistanceSquared(viewer, target) <= TRACK_DISTANCE_SQUARED && CombatVision.entity(viewer, target))
                    .sorted(Comparator.<LivingEntity>comparingDouble(target -> horizontalDistanceSquared(viewer, target))
                            .thenComparingInt(LivingEntity::getId))
                    .limit(MAX_TARGETS)
                    .forEach(target -> add(current, target, ArenaRadii.configured(target)));
            Map<Integer, ArenaGeometryPackets.Actor> old = previous != null && previous.level == current.level && previous.revision == revision
                    ? previous.actors : Map.of();
            current.actors.values().forEach(actor -> {
                if (!actor.equals(old.get(actor.entity()))) ServerPlayNetworking.send(viewer, actor);
            });
            old.keySet().forEach(id -> { if (!current.actors.containsKey(id)) remove(viewer, id); });
            SENT.put(viewer, current);
        }
    }

    private static void refreshTracking(ServerPlayer viewer, int viewDistance) {
        // Keep native trackers outside the 72-block projection audience as well:
        // moving into that audience does not necessarily start native tracking again.
        double distance = Math.max(Math.sqrt(TRACK_DISTANCE_SQUARED), (viewDistance + 1.0) * 16);
        var level = viewer.level();
        var box = new AABB(viewer.getX() - distance, level.getMinY(), viewer.getZ() - distance,
                viewer.getX() + distance, level.getMinY() + level.getHeight(), viewer.getZ() + distance);
        var tracked = new HashSet<>(level.getEntitiesOfClass(LivingEntity.class, box,
                target -> target != viewer && !(target instanceof ArmorStand) && PlayerLookup.tracking(target).contains(viewer)));
        TRACKED.put(viewer, tracked);
    }

    private static double horizontalDistanceSquared(LivingEntity first, LivingEntity second) {
        return first.position().subtract(second.position()).horizontalDistanceSqr();
    }

    private static void add(Viewer viewer, LivingEntity target, CombatRadii radii) {
        var data = new ArenaGeometryPackets.Actor(target.getId(), ArenaCombatLayers.surface(target),
                (float)(radii == null ? ArenaRadii.nativeRadius(target) : radii.hit()),
                (float)(radii == null ? ArenaRadii.selection(target) : radii.selection()));
        viewer.actors.put(target.getId(), data);
    }

    private static void remove(ServerPlayer viewer, int entity) {
        ServerPlayNetworking.send(viewer, new ArenaGeometryPackets.Actor(entity, 0, 0, 0));
    }
}
