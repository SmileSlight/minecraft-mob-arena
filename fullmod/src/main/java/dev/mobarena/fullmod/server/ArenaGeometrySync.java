package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.ArenaGeometryPackets;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.CombatRadii;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;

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
            var current = new Viewer(viewer.level(), revision, new HashMap<>());
            add(current, viewer, own);
            TRACKED.getOrDefault(viewer, Set.of()).stream()
                    .filter(target -> target != viewer && target.level() == viewer.level() && target.isAlive()
                            && !target.isSpectator() && !target.isRemoved() && !target.isInvisibleTo(viewer)
                            && viewer.distanceToSqr(target) <= TRACK_DISTANCE_SQUARED && CombatVision.entity(viewer, target))
                    .sorted(Comparator.<LivingEntity>comparingDouble(viewer::distanceToSqr).thenComparingInt(LivingEntity::getId))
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
