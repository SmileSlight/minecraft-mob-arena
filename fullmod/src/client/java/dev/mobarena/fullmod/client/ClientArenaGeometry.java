package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.ArenaGeometryPackets;
import dev.mobarena.fullmod.MobArena;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.CaveSpiderBite;
import dev.mobarena.fullmod.data.CombatRadii;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.movement.ArenaLanding;
import dev.mobarena.fullmod.movement.MotionCurve;
import dev.mobarena.fullmod.visual.MatchStructureArt;
import java.util.ArrayList;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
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

    /** Same eye and weapon rays as ServerAutoTarget and ArenaCombat. Only native collision shapes block them. */
    static boolean basicSight(Player source, LivingEntity target) {
        var local = actor(source);
        var other = actor(target);
        if (local != null && other != null && !sameLayer(local, other)) return false;
        Vec3 aim = local == null ? target.getBoundingBox().getCenter() : aimPoint(target);
        Vec3 eye = source.getEyePosition();
        Vec3 launch = local == null ? eye.add(0, -.18, 0)
                : new Vec3(source.getX(), local.surfaceY() + Math.min(1.05, source.getEyeHeight() * .65), source.getZ());
        return source.level().clip(new ClipContext(eye, aim, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, source))
                .getType() == HitResult.Type.MISS
                && source.level().clip(new ClipContext(launch, aim, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, source))
                .getType() == HitResult.Type.MISS;
    }

    public static Vec3 groundAnchor(Entity entity, Vec3 position) {
        var actor = actor(entity);
        return actor == null ? position : new Vec3(position.x, actor.surfaceY(), position.z);
    }

    public static Vec3 groundCastPoint(Player owner, Vec3 requested, double range, boolean crossLayers) {
        var footprint = actor(owner);
        double surface = footprint == null ? owner.getY() : footprint.surfaceY();
        Vec3 point = ArenaFields.cursorGround(owner, requested, range, surface, crossLayers || footprint == null);
        return visibleGround(owner, point, crossLayers) ? point : null;
    }

    /** A movement command can aim at unexplored terrain. Do not make the shared attack cursor valid. */
    public static Vec3 moveCursor() {
        var cursor = MobaCamera.skillTarget();
        if (!MatchClient.playing() || !MobaCamera.active() || cursor.entity() >= 0)
            return cursor.valid() ? cursor.ground() : null;
        Vec3 point = MobaCamera.skillGround();
        return point != null && PillagerClient.visible(Minecraft.getInstance(), point, null) ? point : null;
    }

    public static Vec3 groundCursor(JsonObject skill) {
        return MatchClient.playing() && (TargetCastRules.groundVault(skill) || flyby(skill)) ? moveCursor() : MobaCamera.dragGround(skill);
    }

    public static boolean arenaVault(JsonObject skill) {
        return MatchClient.playing() && (TargetCastRules.groundVault(skill) || TargetCastRules.freeTakeoff(skill));
    }

    private static Vec3 arenaGround(Player player, Vec3 from, Vec3 request, double range) {
        Vec3 end = ArenaLanding.resolve(player, ClientMatchMap.from(MatchClient.state()), from, request, range,
                at -> ClientTowers.clear(player, at));
        return flybyPoint(player, end, false) ? end : null;
    }

    public static Vec3 groundSkillPreview(Player player, JsonObject skill, double range, boolean crossLayers) {
        Vec3 cursor = groundCursor(skill);
        if (cursor == null) return null;
        return MatchClient.playing() && TargetCastRules.groundVault(skill)
                ? arenaGround(player, player.position(), cursor, range)
                : groundCastPoint(player, cursor, range, crossLayers);
    }

    public record Drag(Vec3 start, Vec3 end) {}

    static boolean flyby(JsonObject skill) {
        return skill != null && skill.has("drag") && ClientRoster.flag(skill, "blinkOverWall")
                && "line".equals(ClientRoster.string(ClientRoster.object(skill, "travel"), "impact", ""));
    }

    public static Drag drag(Player owner, JsonObject skill, Vec3 requestedStart, Vec3 requestedEnd) {
        var options = ClientRoster.object(skill, "drag");
        boolean cross = ClientRoster.flag(ClientRoster.object(skill, "area"), "crossLayers");
        if (flyby(skill)) {
            if (MatchClient.playing()) {
                Vec3 start = arenaGround(owner, owner.position(), requestedStart, ClientRoster.number(options, "startRange", 9));
                if (start == null || requestedEnd == null) return null;
                Vec3 end = arenaGround(owner, start, requestedEnd, ClientRoster.number(options, "maxLength", 14));
                return end != null && end.subtract(start).horizontalDistanceSqr() >= .01 ? new Drag(start, end) : null;
            }
            var footprint = actor(owner);
            double surface = footprint == null ? owner.getY() : footprint.surfaceY();
            Vec3 start = ArenaFields.flybyGround(owner, owner.position(), requestedStart,
                    ClientRoster.number(options, "startRange", 9), surface, cross || footprint == null);
            if (!flybyPoint(owner, start, cross) || requestedEnd == null) return null;
            Vec3 end = ArenaFields.flybyGround(owner, start, requestedEnd, ClientRoster.number(options, "maxLength", 14),
                    start.y - ArenaFields.CURSOR_FLOOR_LIFT, cross || footprint == null);
            return flybyPoint(owner, end, cross) && end.subtract(start).horizontalDistanceSqr() >= .01 ? new Drag(start, end) : null;
        }
        Vec3 start = groundCastPoint(owner, requestedStart, ClientRoster.number(options, "startRange", 10), cross);
        if (start == null || requestedEnd == null) return null;
        Vec3 end = ArenaFields.dragEnd(owner, start, requestedEnd, ClientRoster.number(options, "maxLength", 12),
                cross || actor(owner) == null);
        return visibleGround(owner, end, cross) && end.subtract(start).horizontalDistanceSqr() >= .01 ? new Drag(start, end) : null;
    }

    private static boolean visibleGround(Player owner, Vec3 point, boolean crossLayers) {
        var footprint = actor(owner);
        return point != null && CombatVisibility.region(Minecraft.getInstance(), point)
                && (footprint == null || crossLayers
                || Math.abs(footprint.surfaceY() - (point.y - ArenaFields.CURSOR_FLOOR_LIFT)) <= ArenaGeometryPackets.LAYER_TOLERANCE);
    }

    private static boolean flybyPoint(Player owner, Vec3 point, boolean crossLayers) {
        if (!MatchFog.active()) return visibleGround(owner, point, crossLayers);
        var footprint = actor(owner);
        return point != null && MatchFog.flybyPoint(point) && PillagerClient.visible(Minecraft.getInstance(), point, null)
                && (footprint == null || crossLayers
                || Math.abs(footprint.surfaceY() - (point.y - ArenaFields.CURSOR_FLOOR_LIFT)) <= ArenaGeometryPackets.LAYER_TOLERANCE);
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

    /** Read-only destination estimate matching ServerMotion.travel's native body/arc checks. */
    public static Vec3 previewTravel(Player player, Vec3 direction, double distance, double arc) {
        Vec3 from = player.position(), heading = direction.multiply(1, 0, 1).normalize();
        if (heading.lengthSqr() < .0001 || !Double.isFinite(distance) || !Double.isFinite(arc)
                || !player.isAlive() || player.isSpectator() || player.isPassenger()) return from;
        double boundedArc = Math.clamp(arc, 0, 16);
        for (double reach = Math.min(32, distance); reach >= .5; reach -= .5) {
            Vec3 guess = from.add(heading.scale(reach));
            if (!player.level().hasChunkAt(BlockPos.containing(guess))) continue;
            var ground = player.level().clip(new ClipContext(guess.add(0, 1.1, 0), guess.add(0, -1.1, 0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (ground.getType() == HitResult.Type.MISS || ground.getDirection() != Direction.UP) continue;
            Vec3 destination = new Vec3(guess.x, ground.getLocation().y, guess.z);
            if (!ClientMotion.reachesOnGround(player, from, destination)) continue;
            int samples = Math.clamp((int)Math.ceil((from.distanceTo(destination) + boundedArc * 2) / .25), 1, 256);
            boolean free = true;
            for (int i = 1; i <= samples; i++) {
                Vec3 point = MotionCurve.sample(from, destination, i / (double)samples, boundedArc);
                var box = player.getBoundingBox().move(point.subtract(from));
                if (point.y < player.level().getMinY() || point.y + player.getBbHeight() >= player.level().getMaxY()
                        || !player.level().hasChunkAt(BlockPos.containing(point))
                        || !player.level().getWorldBorder().isWithinBounds(box)) { free = false; break; }
                for (int x = ((int)Math.floor(box.minX)) >> 4; x <= ((int)Math.floor(box.maxX)) >> 4 && free; x++)
                    for (int z = ((int)Math.floor(box.minZ)) >> 4; z <= ((int)Math.floor(box.maxZ)) >> 4; z++)
                        if (!player.level().hasChunk(x, z)) { free = false; break; }
                if (!free || !player.level().noCollision(player, box)) { free = false; break; }
            }
            if (free) return destination;
        }
        return from;
    }

    public static Vec3 landingCursor(Player player, JsonObject skill) {
        if (MobaCamera.active()) return moveCursor();
        return TargetCastRules.landingRay(skill, player.position(), player.getEyePosition(), player.getLookAngle());
    }

    public static Vec3 pickedLanding(Player player, JsonObject skill, Vec3 cursor) {
        Vec3 point = TargetCastRules.landingPoint(skill, player.position(), cursor);
        if (MatchClient.playing()) return ArenaLanding.resolve(player, ClientMatchMap.from(MatchClient.state()),
                player.position(), point, TargetCastRules.landingDistance(skill), at -> ClientTowers.clear(player, at));
        float arc = (float) ClientRoster.number(ClientRoster.object(skill, "travel"), "arc", .45);
        return dev.mobarena.fullmod.movement.LandingPath.resolve(player, point,
                end -> ClientMotion.canLand(player, end, arc, false));
    }

    /** The bite can finish in place. Other landing attacks require an accepted movement. */
    public static Vec3 previewLanding(Player player, Vec3 direction, JsonObject skill, boolean bite) {
        double distance = TargetCastRules.landingDistance(skill);
        Vec3 heading = direction.multiply(1, 0, 1).normalize();
        if (bite) distance = biteDistance(player, heading, distance);
        Vec3 destination = previewTravel(player, heading, distance,
                ClientRoster.number(ClientRoster.object(skill, "travel"), "arc", .45));
        return bite || !destination.equals(player.position()) ? destination : null;
    }

    private static double biteDistance(Player player, Vec3 heading, double reach) {
        var client = Minecraft.getInstance();
        var owner = actor(player);
        double search = reach + 1.5, limit = reach;
        var bounds = player.getBoundingBox().inflate(search);
        if (owner != null) bounds = new AABB(bounds.minX, player.level().getMinY(), bounds.minZ,
                bounds.maxX, player.level().getMaxY(), bounds.maxZ);
        for (LivingEntity target : player.level().getEntitiesOfClass(LivingEntity.class, bounds)) {
            if (centerDistanceSquared(player, target) > search * search || !AutoCastTarget.eligible(client, player, target, false)) continue;
            var projection = actor(target);
            if (owner != null && !sameLayer(owner, projection)) continue;
            if (player.level().clip(new ClipContext(player.getEyePosition(), aimPoint(target), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS) continue;
            double radius = projection == null ? target.getBbWidth() * .5 : projection.hitRadius();
            limit = CaveSpiderBite.limit(player.position(), heading, limit, target.position(), radius);
            if (limit == 0) break;
        }
        return limit;
    }

    /** The first contact must be visible to the viewer and eligible for the spell. */
    public static SkillShapeGeometry.Path contactPath(Player player, Vec3 foot, double height,
                                                      double halfWidth, boolean heroesOnly) {
        Vec3 start = groundAnchor(player, player.position()).add(0, height, 0);
        Vec3 end = new Vec3(foot.x, start.y, foot.z);
        var owner = actor(player);
        var client = Minecraft.getInstance();
        var candidates = new ArrayList<SkillShapeGeometry.Candidate>();
        double margin = halfWidth + CombatRadii.MAX_RADIUS;
        AABB search = new AABB(start, end).inflate(margin, 4, margin);
        if (owner != null) search = new AABB(search.minX, player.level().getMinY(), search.minZ,
                search.maxX, player.level().getMaxY(), search.maxZ);
        for (LivingEntity entity : player.level().getEntitiesOfClass(LivingEntity.class, search)) {
            if (MatchStructureArt.anchor(entity) || heroesOnly && !(entity instanceof Player)) continue;
            if (!hostileAimCandidate(player, entity) || !CombatVisibility.entity(client, entity)) continue;
            var target = actor(entity);
            if (owner != null && (target == null || !sameLayer(owner, target))) continue;
            double radius = target == null ? entity.getBbWidth() * .5 : target.hitRadius();
            candidates.add(new SkillShapeGeometry.Candidate(entity.getId(),
                    new Vec3(entity.getX(), start.y, entity.getZ()), radius));
        }
        return SkillShapeGeometry.contactPath(start, end, halfWidth, 0, candidates, (from, to) -> {
            if (!player.level().hasChunkAt(BlockPos.containing(to))) return new SkillShapeGeometry.Clip(from, Vec3.ZERO, true);
            var hit = player.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            return hit.getType() == HitResult.Type.MISS ? SkillShapeGeometry.Clip.miss(to)
                    : new SkillShapeGeometry.Clip(hit.getLocation(), Vec3.ZERO, true);
        });
    }

    /** Prediction uses only already authorized geometry, never hidden/untracked units. */
    public static SkillShapeGeometry.Path ricochet(Player player, JsonObject area, Vec3 direction) {
        var local = actor(player);
        if (world == null || local == null) return new SkillShapeGeometry.Path(java.util.List.of());
        var options = dev.mobarena.fullmod.data.DataJson.obj(area, "ricochet");
        double height = dev.mobarena.fullmod.data.DataJson.num(options, "originHeight", 1);
        Vec3 origin = groundAnchor(player, player.position()).add(0, height, 0);
        double length = dev.mobarena.fullmod.data.DataJson.num(options, "totalLength", 14);
        boolean crossLayers = dev.mobarena.fullmod.data.DataJson.bool(area, "crossLayers", false);
        var candidates = new ArrayList<SkillShapeGeometry.Candidate>();
        var client = Minecraft.getInstance();
        for (Projection projection : projections.values()) {
            var footprint = projection.actor;
            if (footprint.entity() == player.getId() || !crossLayers && !sameLayer(local, footprint)) continue;
            if (!(world.getEntity(footprint.entity()) instanceof LivingEntity entity) || !hostileAimCandidate(player, entity)
                    || !CombatVisibility.entity(client, entity)
                    || centerDistanceSquared(player, entity) > length * length) continue;
            candidates.add(new SkillShapeGeometry.Candidate(entity.getId(),
                    groundAnchor(entity, entity.position()).add(0, height, 0), footprint.hitRadius()));
        }
        return SkillShapeGeometry.ricochet(origin, direction.multiply(1, 0, 1), area, candidates, (from, to) -> {
                    if (!world.hasChunkAt(BlockPos.containing(from)) || !world.hasChunkAt(BlockPos.containing(to)))
                        return new SkillShapeGeometry.Clip(from, Vec3.ZERO, true);
                    var hit = world.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
                    if (hit.getType() == HitResult.Type.MISS) return SkillShapeGeometry.Clip.miss(to);
                    var normal = hit.getDirection();
                    return new SkillShapeGeometry.Clip(hit.getLocation(),
                            new Vec3(normal.getStepX(), normal.getStepY(), normal.getStepZ()), true);
                });
    }

    // Temporary summons inherit their owner's team even when the owner is outside tracking range.
    public static boolean allied(Player viewer, LivingEntity target) {
        if (viewer == target || viewer.isAlliedTo(target) || target.isAlliedTo(viewer)) return true;
        String owner = target.getAttached(MobArena.SUMMON_OWNER);
        return owner != null && (viewer.getScoreboardName().equals(owner)
                || viewer.isAlliedTo(viewer.level().getScoreboard().getPlayersTeam(owner)));
    }

    public static boolean hostileAimCandidate(Player owner, LivingEntity target) {
        return target.isAlive() && !target.isRemoved() && !target.isSpectator() && !(target instanceof ArmorStand)
                && !allied(owner, target) && !ClientDecoys.isAlliedDecoy(owner, target.getId())
                && (!(target instanceof Player other) || !other.getAbilities().invulnerable && owner.canHarmPlayer(other));
    }

    public static LivingEntity pickThroughAim(Minecraft client, Vec3 from, Vec3 to, double reach, boolean crossLayers) {
        var local = actor(client.player);
        if (local == null) return null;
        LivingEntity winner = null;
        double best = Double.POSITIVE_INFINITY;
        for (Projection projection : projections.values()) {
            var candidate = projection.actor;
            if (candidate.entity() == local.entity() || !crossLayers && !sameLayer(local, candidate)) continue;
            if (!(world.getEntity(candidate.entity()) instanceof LivingEntity entity) || !hostileAimCandidate(client.player, entity)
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

    static LivingEntity pickThroughCursor(Minecraft client, Vec3 from, Vec3 blockHit, boolean attacking) {
        var local = actor(client.player);
        if (local == null) return null;
        LivingEntity winner = null;
        CursorHit best = null;
        float partial = client.gameRenderer.getMainCamera().getPartialTickTime();
        for (Projection projection : projections.values()) {
            var candidate = projection.actor;
            if (candidate.entity() == local.entity() || !sameLayer(local, candidate)) continue;
            if (!(world.getEntity(candidate.entity()) instanceof LivingEntity entity) || !entity.isPickable()
                    || entity instanceof ArmorStand || ClientDecoys.isAlliedDecoy(client.player, entity.getId())) continue;
            if (attacking && (MatchStructureArt.anchor(entity) || !hostileAimCandidate(client.player, entity))) continue;
            CursorHit hit = cursorHit(from, blockHit, entity.getId(), entity.getPosition(partial),
                    entity.getBbHeight(), candidate.surfaceY(), candidate.selectionRadius());
            if (hit == null || !hit.beats(best) || !CombatVisibility.entity(client, entity)) continue;
            if (world.clip(new ClipContext(client.player.getEyePosition(), aimPoint(entity), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, client.player)).getType() != HitResult.Type.MISS) continue;
            winner = entity;
            best = hit;
        }
        return winner;
    }

    record CursorHit(int id, double distance, double time) {
        boolean beats(CursorHit best) {
            if (best == null || distance < best.distance - PICK_EPSILON) return true;
            if (distance > best.distance + PICK_EPSILON) return false;
            return time < best.time - PICK_EPSILON || Math.abs(time - best.time) <= PICK_EPSILON && id < best.id;
        }
    }

    // At an oblique camera angle a click on a humanoid's chest intersects the ground behind its feet.
    static CursorHit cursorHit(Vec3 from, Vec3 end, int id, Vec3 position, double height, double surfaceY, double radius) {
        double time = PlanarGeometry.cursorBodyTime(from, end, position.x, position.z, position.y, position.y + height);
        double distance = cursorDistance(from, end, time, position);
        if (Math.abs(position.y - surfaceY) > .001) {
            // Jumping keeps the original support circle available without making the gap pickable.
            double footTime = PlanarGeometry.cursorBodyTime(from, end, position.x, position.z, surfaceY, surfaceY);
            double footDistance = cursorDistance(from, end, footTime, position);
            if (footDistance < distance) { time = footTime; distance = footDistance; }
        }
        return distance <= radius * radius + PICK_EPSILON ? new CursorHit(id, distance, time) : null;
    }

    private static double cursorDistance(Vec3 from, Vec3 to, double time, Vec3 position) {
        if (!Double.isFinite(time)) return Double.POSITIVE_INFINITY;
        double dx = position.x - Math.fma(to.x - from.x, time, from.x);
        double dz = position.z - Math.fma(to.z - from.z, time, from.z);
        return dx * dx + dz * dz;
    }
}
