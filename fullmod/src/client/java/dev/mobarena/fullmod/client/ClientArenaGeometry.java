package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.ArenaGeometryPackets;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.CombatRadii;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.server.ArenaFields;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Server footprints used for local aim feedback. Never derives a hero radius from costume geometry. */
public final class ClientArenaGeometry {
    private static final double PICK_EPSILON = 1.0e-9;
    private static final int MAX_TRACKED = 2048;
    private static final int PENDING_TICKS = 100;
    private static final Map<Integer, Projection> projections = new LinkedHashMap<>();
    private static ClientLevel world;
    private static ArenaCatalog.Snapshot catalog;

    private record Projection(ArenaGeometryPackets.Actor actor, long received) {}

    private ClientArenaGeometry() {}

    static void init() {
        ClientPlayNetworking.registerGlobalReceiver(ArenaGeometryPackets.Actor.TYPE, (actor, context) -> receive(context.client(), actor));
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((client, level) -> reset(level));
        ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            if (world == level) projections.remove(entity.getId());
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> reset(null)));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            bind(client.level);
            if (world == null || projections.isEmpty()) return;
            long now = world.getGameTime();
            projections.entrySet().removeIf(entry -> now - entry.getValue().received > PENDING_TICKS
                    && world.getEntity(entry.getKey()) == null);
        });
    }

    private static void bind(ClientLevel level) {
        if (world != level || catalog != ArenaCatalog.clientSnapshot()) reset(level);
    }

    private static void reset(ClientLevel level) {
        projections.clear();
        world = level;
        catalog = ArenaCatalog.clientSnapshot();
    }

    private static void receive(Minecraft client, ArenaGeometryPackets.Actor actor) {
        bind(client.level);
        if (world == null || actor.entity() <= 0) return;
        if (actor.hitRadius() == 0 && actor.selectionRadius() == 0) {
            projections.remove(actor.entity());
            return;
        }
        if (!Double.isFinite(actor.surfaceY()) || Math.abs(actor.surfaceY()) > 30_000_000
                || !validRadius(actor.hitRadius()) || !validRadius(actor.selectionRadius())) return;
        if (projections.size() >= MAX_TRACKED && !projections.containsKey(actor.entity())) {
            int local = client.player == null ? -1 : client.player.getId();
            for (var entries = projections.keySet().iterator(); entries.hasNext();) {
                if (entries.next() == local) continue;
                entries.remove();
                break;
            }
        }
        projections.put(actor.entity(), new Projection(actor, world.getGameTime()));
    }

    private static boolean validRadius(float radius) {
        return Float.isFinite(radius) && radius > 0 && radius <= CombatRadii.MAX_RADIUS;
    }

    public static ArenaGeometryPackets.Actor actor(Entity entity) {
        if (entity == null || world == null || world != entity.level()
                || catalog != ArenaCatalog.clientSnapshot()) return null;
        var projection = projections.get(entity.getId());
        return projection == null ? null : projection.actor;
    }

    public static boolean sameLayer(ArenaGeometryPackets.Actor first, ArenaGeometryPackets.Actor second) {
        return first != null && second != null
                && Math.abs(first.surfaceY() - second.surfaceY()) <= ArenaGeometryPackets.LAYER_TOLERANCE;
    }

    public static double centerDistanceSquared(Entity first, Entity second) {
        return actor(first) == null ? first.distanceToSqr(second) : first.position().subtract(second.position()).horizontalDistanceSqr();
    }

    public static Vec3 groundAnchor(Entity entity, Vec3 position) {
        var actor = actor(entity);
        return actor == null ? position : new Vec3(position.x, actor.surfaceY(), position.z);
    }

    public static Vec3 aimPoint(Entity entity) {
        var center = entity.getBoundingBox().getCenter();
        var actor = actor(entity);
        return actor == null ? center : new Vec3(center.x, actor.surfaceY() + entity.getBbHeight() * .5, center.z);
    }

    public static boolean inside(JsonObject area, Vec3 center, Vec3 previous, Vec3 direction, LivingEntity entity) {
        var actor = actor(entity);
        return actor == null ? ArenaFields.inside(area, center, previous, direction, entity)
                : PlanarGeometry.inside(area, center, previous, direction, entity.position(), actor.hitRadius());
    }

    public static LivingEntity pickThroughAim(Minecraft client, Vec3 from, Vec3 to, double reach, boolean crossLayers) {
        var local = actor(client.player);
        if (local == null) return null;
        LivingEntity winner = null;
        double best = Double.POSITIVE_INFINITY;
        for (Projection projection : projections.values()) {
            var candidate = projection.actor;
            if (candidate.entity() == local.entity() || !crossLayers && !sameLayer(local, candidate)) continue;
            if (!(world.getEntity(candidate.entity()) instanceof LivingEntity entity) || entity instanceof ArmorStand
                    || centerDistanceSquared(client.player, entity) > reach * reach || !CombatVisibility.entity(client, entity)) continue;
            double time = PlanarGeometry.segmentContact(from.x, from.z, to.x, to.z,
                    entity.getX(), entity.getZ(), candidate.selectionRadius());
            if (!Double.isFinite(time) || time > best || time == best && winner != null && entity.getId() >= winner.getId()) continue;
            if (world.clip(new ClipContext(client.player.getEyePosition(), aimPoint(entity), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, client.player)).getType() != HitResult.Type.MISS) continue;
            winner = entity;
            best = time;
        }
        return winner;
    }

    static LivingEntity pickThroughCursor(Minecraft client, Vec3 from, Vec3 blockHit) {
        var local = actor(client.player);
        double height = blockHit.y - from.y;
        if (local == null || Math.abs(height) < 1e-6) return null;
        LivingEntity winner = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        double bestTime = Double.POSITIVE_INFINITY;
        for (Projection projection : projections.values()) {
            var candidate = projection.actor;
            if (candidate.entity() == local.entity() || !sameLayer(local, candidate)) continue;
            double time = (candidate.surfaceY() - from.y) / height;
            if (time < 0 || time > 1 + 1e-6) continue;
            if (!(world.getEntity(candidate.entity()) instanceof LivingEntity entity) || !entity.isPickable()
                    || entity instanceof ArmorStand) continue;
            double dx = entity.getX() - Math.fma(blockHit.x - from.x, time, from.x);
            double dz = entity.getZ() - Math.fma(blockHit.z - from.z, time, from.z);
            double distance = dx * dx + dz * dz;
            if (distance > candidate.selectionRadius() * candidate.selectionRadius() + PICK_EPSILON || distance > bestDistance + PICK_EPSILON
                    || !CombatVisibility.entity(client, entity)) continue;
            if (Math.abs(distance - bestDistance) <= PICK_EPSILON && (time > bestTime + PICK_EPSILON
                    || Math.abs(time - bestTime) <= PICK_EPSILON && winner != null && entity.getId() >= winner.getId())) continue;
            if (world.clip(new ClipContext(client.player.getEyePosition(), aimPoint(entity), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, client.player)).getType() != HitResult.Type.MISS) continue;
            winner = entity;
            bestDistance = distance;
            bestTime = time;
        }
        return winner;
    }
}
