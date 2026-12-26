package dev.mobarena.fullmod.server;

import com.google.gson.*;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.engine.EnginePhysics;
import dev.mobarena.fullmod.SceneStatusPackets;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Shared geometry and crash-recoverable, compare-before-restore temporary terrain. */
public final class ArenaFields {
    private record Cell(ServerLevel world, BlockPos pos, BlockState before, BlockState placed, ServerPlayer caster, long wall, long until) {
        UUID owner() { return caster.getUUID(); }
    }
    private static final Map<String, Cell> CELLS = new LinkedHashMap<>();
    private static final Map<Long, TerrainScene> TERRAIN_SCENES = new LinkedHashMap<>();
    private static final int MAX_CELLS = 384, MAX_JOURNAL_BYTES = 1_048_576;
    private static final int MAX_TERRAIN_VIEWERS = 128, TERRAIN_AUDIENCE_INTERVAL = 10;
    private static final String EMPTY_TERRAIN = "{\"cells\":[]}";
    private static final Set<String> COVER = Set.of("prismarine", "dark_prismarine", "packed_ice", "obsidian", "cracked_stone_bricks", "stone_brick_wall");
    private static volatile java.util.function.BiPredicate<net.minecraft.world.entity.Entity, BlockPos> clientWallPass;
    private static MinecraftServer server;
    private static Path journal;
    private static long wallSequence;

    public static void setClientWallPass(java.util.function.BiPredicate<net.minecraft.world.entity.Entity, BlockPos> predicate) {
        clientWallPass = predicate;
    }

    public static boolean clientOwnWallPassThrough(net.minecraft.world.entity.Entity entity, BlockPos pos) {
        var pred = clientWallPass;
        return pred != null && pred.test(entity, pos);
    }

    /** True when the given entity is the owning Elder Guardian of a temporary stone_brick_wall at pos. */
    public static boolean ownWallPassThrough(ServerLevel level, net.minecraft.world.entity.Entity entity, BlockPos pos) {
        if (level == null || entity == null || pos == null || CELLS.isEmpty()) return false;
        Cell cell = CELLS.get(key(level, pos));
        if (cell == null || !cell.owner().equals(entity.getUUID())) return false;
        return cell.placed.is(net.minecraft.world.level.block.Blocks.STONE_BRICK_WALL) && cell.until > ArenaServer.now(cell.caster);
    }

    /** Presentation leases only; actual surviving geometry always comes from CELLS. */
    private static final class TerrainScene {
        final ServerLevel world;
        final UUID owner;
        final int actor;
        final long serial, born, until;
        final String hero, skill, material;
        final Vec3 direction;
        final ServerPlayer caster;
        final ArenaCatalog.Snapshot generation;
        final JsonArray contactBuffs;
        final Set<UUID> silenced = new HashSet<>();
        final Set<ServerPlayer> viewers = new LinkedHashSet<>();
        Vec3 origin;
        List<BlockPos> cells;
        String json;
        long nextAudience, nextContact;

        TerrainScene(ServerPlayer owner, String skill, String material, Cell first, List<BlockPos> cells, Vec3 direction,
                     JsonObject options, long now) {
            this.world = first.world; this.owner = owner.getUUID(); this.actor = owner.getId();
            this.serial = first.wall; this.born = now; this.until = first.until;
            this.hero = ArenaServer.heroId(owner); this.skill = skill; this.material = material;
            this.caster = owner; this.generation = ArenaCatalog.snapshot();
            this.contactBuffs = arr(options, "contactBuffs").deepCopy();
            this.direction = Double.isFinite(direction.lengthSqr()) && direction.lengthSqr() > .000001
                    ? direction.normalize() : new Vec3(0, 0, 1);
            this.origin = terrainCenter(cells); this.cells = List.copyOf(cells); this.nextAudience = now;
            this.json = terrainJson(this);
        }
    }
    private ArenaFields() {}

    public static boolean candidate(ServerPlayer owner, LivingEntity target) {
        return aimCandidate(owner, target)
                && (!(target instanceof Player p) || !p.getAbilities().invulnerable && owner.canHarmPlayer(p));
    }
    private static boolean aimCandidate(ServerPlayer owner, LivingEntity target) {
        return target != owner && target.isAlive() && !target.isRemoved() && !target.isSpectator()
                && !(target instanceof ArmorStand) && !MatchVision.isWard(target) && !MatchUnits.building(target);
    }
    public static boolean recipient(ServerPlayer owner, LivingEntity target, String selection) {
        if (selection.equals("self")) return true;
        if (target == null || !target.isAlive() || target.isSpectator() || target.level() != owner.level()
                || target instanceof ServerPlayer p && MatchParticipant.waiting(p)
                || MatchVision.isWard(target) || MatchUnits.building(target)) return false;
        if (selection.equals("target")) return target == owner || candidate(owner, target);
        boolean ally = target == owner || owner.isAlliedTo(target) || ArenaSummons.allied(owner, target);
        return selection.equals("ally") ? target != owner && ally : !ally && candidate(owner, target);
    }
    public static BlockHitResult clip(ServerPlayer owner, Vec3 from, Vec3 to) {
        return owner.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
    }
    public static boolean sight(ServerPlayer owner, Vec3 from, Vec3 to) {
        return clip(owner, from, to).getType() == HitResult.Type.MISS;
    }
    /** Same optical solver and support-height samples as the local ricochet preview. */
    static dev.mobarena.fullmod.data.SkillShapeGeometry.Path v9GuardianRicochet(ServerPlayer owner,
                                                                               JsonObject area, Vec3 direction) {
        var options = obj(area, "ricochet");
        double height = num(options, "originHeight", 1), length = num(options, "totalLength", 14);
        Vec3 origin = new Vec3(owner.getX(), ArenaCombatLayers.surface(owner) + height, owner.getZ());
        boolean crossLayers = bool(area, "crossLayers", false);
        var candidates = new ArrayList<dev.mobarena.fullmod.data.SkillShapeGeometry.Candidate>();
        for (LivingEntity target : owner.level().getEntitiesOfClass(LivingEntity.class,
                ArenaGeometry.searchBox(owner, origin, origin, length), enemy -> recipient(owner, enemy, "enemy"))) {
            if (!ArenaGeometry.centerInRange(owner, target, length, crossLayers)
                    || target.isInvisibleTo(owner) && !PillagerRuntime.revealed(owner, target)
                    || !CombatVision.entity(owner, target)) continue;
            candidates.add(new dev.mobarena.fullmod.data.SkillShapeGeometry.Candidate(target.getId(),
                    new Vec3(target.getX(), ArenaCombatLayers.surface(target) + height, target.getZ()), ArenaRadii.hit(target)));
        }
        return dev.mobarena.fullmod.data.SkillShapeGeometry.ricochet(origin, direction.multiply(1, 0, 1),
                area, candidates, (from, to) -> {
                    if (!owner.level().hasChunkAt(BlockPos.containing(from)) || !owner.level().hasChunkAt(BlockPos.containing(to)))
                        return new dev.mobarena.fullmod.data.SkillShapeGeometry.Clip(from, Vec3.ZERO, true);
                    BlockHitResult hit = clip(owner, from, to);
                    if (hit.getType() == HitResult.Type.MISS) return dev.mobarena.fullmod.data.SkillShapeGeometry.Clip.miss(to);
                    Direction face = hit.getDirection();
                    return new dev.mobarena.fullmod.data.SkillShapeGeometry.Clip(hit.getLocation(),
                            new Vec3(face.getStepX(), face.getStepY(), face.getStepZ()), true);
                });
    }
    public static LivingEntity aim(ServerPlayer owner, double range) {
        return aim(owner, range, false);
    }
    static LivingEntity aim(ServerPlayer owner, double range, boolean crossLayers) {
        if (ArenaGeometry.usePlanar(owner)) return planarAim(owner, range, crossLayers);
        Vec3 from = owner.getEyePosition(), to = from.add(owner.getLookAngle().scale(range));
        var block = clip(owner, from, to); if (block.getType() != HitResult.Type.MISS) to = block.getLocation();
        final Vec3 end = to;
        return owner.level().getEntitiesOfClass(LivingEntity.class, new AABB(from, end).inflate(.35), t -> recipient(owner, t, "enemy"))
                .stream().map(t -> Map.entry(t, t.getBoundingBox().inflate(.15).contains(from) ? Optional.of(from) : t.getBoundingBox().inflate(.15).clip(from, end)))
                .filter(e -> e.getValue().isPresent()).min(Comparator.comparingDouble(e -> from.distanceToSqr(e.getValue().orElseThrow())))
                .map(Map.Entry::getKey).orElse(null);
    }
    private record Selection(LivingEntity target, double contact) {}

    private static LivingEntity planarAim(ServerPlayer owner, double range, boolean crossLayers) {
        Vec3 forward = owner.getLookAngle().multiply(1, 0, 1).normalize();
        if (forward.horizontalDistanceSqr() < .000001) return null;
        Vec3 from = owner.position();
        Vec3 end = from.add(forward.scale(range));
        return owner.level().getEntitiesOfClass(LivingEntity.class, ArenaGeometry.searchBox(owner, from, end, 0),
                        target -> recipient(owner, target, "enemy") && ArenaGeometry.centerInRange(owner, target, range, crossLayers)
                                && (!target.isInvisibleTo(owner) || PillagerRuntime.revealed(owner, target)) && CombatVision.entity(owner, target))
                .stream().map(target -> new Selection(target, ArenaGeometry.contactFraction(owner, target, from, end, 0, true)))
                .filter(pick -> Double.isFinite(pick.contact)
                        && sight(owner, owner.getEyePosition(), ArenaGeometry.actorCenter(owner, pick.target)))
                .min(Comparator.comparingDouble(Selection::contact).thenComparingInt(pick -> pick.target.getId()))
                .map(Selection::target).orElse(null);
    }
    public static Vec3 ground(ServerPlayer owner, double range) {
        Vec3 from = owner.getEyePosition(), to = from.add(owner.getLookAngle().scale(range));
        var hit = clip(owner, from, to);
        if (hit.getType() != HitResult.Type.MISS) to = hit.getLocation().subtract(owner.getLookAngle().scale(.02));
        var floor = clip(owner, to.add(0, .05, 0), to.add(0, -8, 0));
        return floor.getType() != HitResult.Type.MISS && floor.getDirection() == Direction.UP ? floor.getLocation().add(0, .015, 0) : null;
    }

    public static final double CURSOR_FLOOR_LIFT = .015;

    /** Resolve an explicit cursor sample on the native world's actual collision surface. */
    public static Vec3 cursorGround(Player owner, Vec3 requested, double range, double casterSurface, boolean crossLayers) {
        return cursorGround(owner, owner.position(), owner.getEyePosition(), requested, range, casterSurface, crossLayers);
    }

    public static Vec3 dragEnd(Player owner, Vec3 start, Vec3 requested, double length, boolean crossLayers) {
        if (start == null) return null;
        return cursorGround(owner, start, start.add(0, .2, 0), requested, length, start.y - CURSOR_FLOOR_LIFT, crossLayers);
    }

    private static Vec3 cursorGround(Player owner, Vec3 origin, Vec3 eye, Vec3 requested, double range, double support, boolean crossLayers) {
        return cursorGround(owner, origin, eye, requested, range, support, crossLayers, false);
    }

    /** Phantom can aim at the ground behind a wall. Only the flight planner can approve the crossing. */
    public static Vec3 flybyGround(Player owner, Vec3 origin, Vec3 requested, double range, double support, boolean crossLayers) {
        return cursorGround(owner, origin, origin.add(0, .2, 0), requested, range, support, crossLayers, true);
    }

    private static Vec3 cursorGround(Player owner, Vec3 origin, Vec3 eye, Vec3 requested, double range,
                                     double support, boolean crossLayers, boolean flyby) {
        Vec3 point = TargetCastRules.groundProbe(origin, requested, range, support, crossLayers);
        var level = owner.level();
        if (point == null || point.y < level.getMinY() - 1 || point.y > level.getMinY() + level.getHeight() + 1)
            return null;
        BlockPos column = BlockPos.containing(point);
        if (!level.hasChunkAt(column) || !level.getWorldBorder().isWithinBounds(column)) return null;
        // Visit each crossed column, including short diagonal crossings at a chunk corner.
        boolean loaded = BlockGetter.traverseBlocks(eye.multiply(1, 0, 1), point.multiply(1, 0, 1), level,
                (world, pos) -> world.hasChunkAt(pos) && world.getWorldBorder().isWithinBounds(pos) ? null : Boolean.FALSE,
                world -> Boolean.TRUE);
        if (!loaded) return null;
        double above = point.equals(requested) ? .15 : dev.mobarena.fullmod.ArenaGeometryPackets.LAYER_TOLERANCE + .15;
        var floor = level.clip(new ClipContext(point.add(0, above, 0), point.add(0, -2.1, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
        if (floor.getType() == HitResult.Type.MISS || floor.isInside() || floor.getDirection() != Direction.UP) return null;
        Vec3 foot = floor.getLocation();
        if (flyby) return foot.add(0, CURSOR_FLOOR_LIFT, 0);
        var sight = level.clip(new ClipContext(eye, foot.add(0, .15, 0), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, owner));
        return sight.getType() == HitResult.Type.MISS ? foot.add(0, CURSOR_FLOOR_LIFT, 0) : null;
    }
    public static boolean onSurface(LivingEntity target, String tag) {
        return target.level().getBlockState(BlockPos.containing(target.position().add(0, -.05, 0)))
                .is(TagKey.create(Registries.BLOCK, Identifier.parse(tag)));
    }
    public static Vec3 heading(ServerPlayer owner, JsonObject area) {
        if (ArenaGeometry.usePlanar(owner)) return ArenaGeometry.basicHeading(owner, owner.getLookAngle());
        return num(area, "originHeight", -1) >= 0 ? owner.getLookAngle().normalize() : owner.getLookAngle().multiply(1, 0, 1).normalize();
    }
    static boolean nearTaggedWall(LivingEntity owner, String id) {
        if (id.isEmpty()) return false;
        var tag = TagKey.create(Registries.BLOCK, Identifier.parse(id));
        Vec3 body = owner.position().add(0, .5, 0);
        return Direction.Plane.HORIZONTAL.stream().anyMatch(direction -> {
            var face = direction.getUnitVec3();
            return owner.level().getBlockState(BlockPos.containing(body.add(face.scale(.55)))).is(tag);
        });
    }
    static boolean nearSolidWall(LivingEntity entity, double range) {
        var body = entity.getBoundingBox();
        double padding = Math.clamp(range, .1, 1);
        var sideProbe = new AABB(body.minX - padding, body.minY + .1, body.minZ - padding,
                body.maxX + padding, body.minY + 1, body.maxZ + padding);
        // The broad-phase square also reaches diagonal corners outside a circular
        // range. Test actual voxel faces (including temporary barrier walls).
        for (var shape : entity.level().getBlockCollisions(entity, sideProbe.inflate(1e-6)))
            for (var obstacle : shape.toAabbs())
                if (SkillContactRules.wallWithin(body, obstacle, padding)) return true;
        return false;
    }
    public static Vec3 origin(ServerPlayer owner, JsonObject area, LivingEntity lock, Vec3 heading) {
        String anchor = str(area, "anchor", "fixed");
        if (anchor.equals("ground")) return ground(owner, num(area, "range", 10));
        if (anchor.equals("lock")) return lock == null ? null : lock.position();
        Vec3 base = owner.position().add(0, num(area, "originHeight", 0), 0);
        if (!area.has("forwardOffset")) return base;
        Vec3 center = SkillShapeGeometry.fixedCenter(area, base, heading);
        // A forward field cannot start behind cover and then test sight from the far side.
        if (!owner.level().hasChunkAt(BlockPos.containing(center))
                || !str(area, "occlusion", "sight").equals("ignore") && !sight(owner, base, center)) return null;
        return center;
    }
    public static boolean inside(JsonObject area, Vec3 center, Vec3 previous, Vec3 dir, LivingEntity entity) {
        var b = entity.getBoundingBox(); Vec3 p = b.getCenter();
        String shape = str(area, "shape", "sphere"); double r = num(area, "radius", 2.5), length = num(area, "length", 5);
        if (shape.equals("sphere")) {
            Vec3 closest = new Vec3(Math.clamp(center.x, b.minX, b.maxX), Math.clamp(center.y, b.minY, b.maxY), Math.clamp(center.z, b.minZ, b.maxZ));
            if (center.distanceToSqr(previous) > .000001) {
                Vec3 delta = center.subtract(previous);
                double t = Math.clamp(closest.subtract(previous).dot(delta) / delta.lengthSqr(), 0, 1);
                Vec3 point = previous.add(delta.scale(t));
                closest = new Vec3(Math.clamp(point.x, b.minX, b.maxX), Math.clamp(point.y, b.minY, b.maxY), Math.clamp(point.z, b.minZ, b.maxZ));
                return point.distanceToSqr(closest) <= r * r;
            }
            return center.distanceToSqr(closest) <= r * r;
        }
        if (b.maxY < center.y - .3 || b.minY > center.y + num(area, "height", 2.5)) return false;
        Vec3 delta = p.subtract(center).multiply(1, 0, 1), forward = dir.multiply(1, 0, 1).normalize();
        if (forward.lengthSqr() < 1e-8) forward = new Vec3(0, 0, 1);
        if (shape.equals("cross"))
            forward = SkillShapeGeometry.footprintHeading(area, forward);
        double along = delta.dot(forward), across = delta.dot(new Vec3(forward.z, 0, -forward.x));
        double extent = Math.max(b.getXsize(), b.getZsize()) / 2;
        if (shape.equals("ellipse") || shape.equals("line_fan"))
            return PlanarGeometry.inside(area,center,previous,dir,entity.position(),extent);
        if (PlanarGeometry.startContact(area, along, across, extent)) return true;
        if (shape.equals("ring")) {
            double nearX = Math.max(0, Math.max(b.minX - center.x, center.x - b.maxX));
            double nearZ = Math.max(0, Math.max(b.minZ - center.z, center.z - b.maxZ));
            double farX = Math.max(Math.abs(b.minX - center.x), Math.abs(b.maxX - center.x));
            double farZ = Math.max(Math.abs(b.minZ - center.z), Math.abs(b.maxZ - center.z));
            double near = nearX * nearX + nearZ * nearZ, far = farX * farX + farZ * farZ;
            double inner = num(area, "innerRadius", r * .5), core = num(area, "centerRadius", 0);
            return core > 0 && near <= core * core || near <= r * r && far >= inner * inner;
        }
        if (shape.equals("cross")) return Math.abs(along) <= length + extent && Math.abs(across) <= r + extent || Math.abs(across) <= length + extent && Math.abs(along) <= r + extent;
        if (shape.equals("line")) return along >= -extent && along <= length + extent && Math.abs(across) <= r + extent;
        if (shape.equals("box")) return Math.abs(across) <= num(area, "width", r * 2) / 2 + extent && along >= -extent && along <= length + extent;
        if (shape.equals("cone")) {
            if (PlanarGeometry.sweepContact(delta.lengthSqr(), num(area, "endSweepRadius", 0), extent)) return true;
            double distance = delta.length();
            return distance <= length + extent && (distance < extent || along / distance >= Math.cos(Math.toRadians(num(area, "angle", 70) / 2)) - extent / Math.max(1, distance));
        }
        return false;
    }
    static boolean inside(ServerPlayer owner, JsonObject area, Vec3 center, Vec3 previous, Vec3 dir, LivingEntity target, double surface) {
        if (!ArenaGeometry.usePlanar(owner)) return inside(area, center, previous, dir, target);
        return (bool(area, "crossLayers", false) || ArenaCombatLayers.same(surface, target))
                && ArenaGeometry.inside(area, center, previous, dir, target);
    }
    public static List<LivingEntity> targets(ServerPlayer owner, JsonObject area, Vec3 center, Vec3 previous, Vec3 dir) {
        return targets(owner, area, center, previous, dir, target -> true);
    }
    static List<LivingEntity> targets(ServerPlayer owner, JsonObject area, Vec3 center, Vec3 previous, Vec3 dir,
                                      java.util.function.Predicate<LivingEntity> eligible) {
        return targets(owner, area, center, previous, dir, ArenaCombatLayers.surface(owner), eligible);
    }
    static List<LivingEntity> targets(ServerPlayer owner, JsonObject area, Vec3 center, Vec3 previous, Vec3 dir,
                                      double surface, java.util.function.Predicate<LivingEntity> eligible) {
        double extent = Math.max(num(area, "radius", 2.5), num(area, "length", 0));
        if (str(area,"shape","").equals("line_fan")) extent += num(area,"endLength",0);
        if (str(area,"shape","").equals("ellipse"))
            extent = Math.max(num(area,"length",0),num(area,"width",0))*.5;
        if (str(area, "shape", "sphere").equals("box")) extent = Math.max(extent, num(area, "width", 0) / 2);
        if (area.has("startSweepRadius"))
            extent = Math.max(extent, num(area,"forwardOffset",0) + num(area,"startSweepRadius",0));
        double vertical = Math.max(num(area, "radius", 2.5), num(area, "height", 2.5));
        boolean planar = ArenaGeometry.usePlanar(owner);
        var box = planar ? ArenaGeometry.searchBox(owner, center, previous, extent)
                : new AABB(center, previous).inflate(extent + 1, vertical + 1, extent + 1);
        int maximum = Math.clamp(integer(area, "maxTargets", 64), 1, 64);
        var sorted = owner.level().getEntitiesOfClass(LivingEntity.class, box, t -> t.isAlive() && !t.isSpectator() && !(t instanceof ArmorStand))
                .stream().filter(t -> eligible.test(t) && inside(owner, area, center, previous, dir, t, surface))
                .sorted(Comparator.<LivingEntity>comparingDouble(t -> planar ? t.position().subtract(center).horizontalDistanceSqr() : t.distanceToSqr(center))
                        .thenComparingInt(LivingEntity::getId)).limit(maximum + 1L).toList();
        var result = new ArrayList<LivingEntity>();
        int others = 0;
        for (LivingEntity target : sorted) {
            if (target == owner) result.add(target);
            else if (others < maximum) { result.add(target); others++; }
        }
        return result;
    }
    public static boolean move(ServerPlayer owner, Vec3 to) {
        return ServerMotion.move(owner, to, 0, 0, ArenaServer.inputSequence(owner), true);
    }
    private static String key(ServerLevel level, BlockPos pos) { return level.dimension().identifier() + "/" + pos.asLong(); }
    public static void init(MinecraftServer running) {
        if (server != running) TERRAIN_SCENES.clear();
        server = running; journal = server.getWorldPath(LevelResource.ROOT).resolve("mobarena-temporary-cover.json");
        if (!Files.exists(journal)) return;
        try {
            byte[] bytes;
            try (var input = Files.newInputStream(journal)) { bytes = input.readNBytes(MAX_JOURNAL_BYTES + 1); }
            if (bytes.length > MAX_JOURNAL_BYTES) throw new IOException("Temporary arena terrain journal exceeds size limit");
            var rows = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonArray();
            if (rows.size() > MAX_CELLS) throw new IOException("Temporary arena terrain journal exceeds cell limit");
            for (var value : rows) {
                var row = value.getAsJsonObject(); String dimension = str(row, "dimension", "");
                for (var level : server.getAllLevels()) if (level.dimension().identifier().toString().equals(dimension)) {
                    BlockPos pos = new BlockPos(integer(row, "x", 0), integer(row, "y", 0), integer(row, "z", 0));
                    String placedId = str(row, "placed", "air"); if (!COVER.contains(placedId) && !placedId.equals("barrier")) continue;
                    var placed = BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(placedId)).defaultBlockState();
                    // Load only journalled cells on recovery, never chunks while ordinary skills scan.
                    if (level.getBlockState(pos).is(placed.getBlock())) level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                }
            }
            Files.deleteIfExists(journal);
        } catch (IOException | RuntimeException error) { throw new IllegalStateException("Cannot recover temporary arena terrain", error); }
    }
    private static boolean persist() {
        if (journal == null) return false; var rows = new JsonArray();
        for (var cell : CELLS.values()) {
            var row = new JsonObject(); row.addProperty("dimension", cell.world.dimension().identifier().toString());
            row.addProperty("x", cell.pos.getX()); row.addProperty("y", cell.pos.getY()); row.addProperty("z", cell.pos.getZ());
            row.addProperty("placed", BuiltInRegistries.BLOCK.getKey(cell.placed.getBlock()).getPath()); rows.add(row);
        }
        try {
            var temp = journal.resolveSibling(journal.getFileName() + ".tmp"); Files.writeString(temp, rows.toString(), StandardCharsets.UTF_8);
            try { Files.move(temp, journal, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException unsupported) { Files.move(temp, journal, StandardCopyOption.REPLACE_EXISTING); }
            return true;
        } catch (IOException error) { return false; }
    }
    public static Vec3 terrain(ServerPlayer owner, String material, int duration, long now) {
        return terrain(owner, material, duration, now, "");
    }
    public static Vec3 terrain(ServerPlayer owner, String material, int duration, long now, String skill) {
        return terrain(owner, material, owner.position(), duration, now, skill, new JsonObject());
    }
    /** Authored grid walls retain the journal, occupancy and surviving-CELL visual contract. */
    public static Vec3 terrain(ServerPlayer owner, String material, Vec3 center, int duration, long now,
                               String skill, JsonObject options) {
        if (journal == null) init(owner.level().getServer());
        material = material.replace("minecraft:", "").toLowerCase(Locale.ROOT);
        if (!COVER.contains(material)) return null;
        int rank = 1;
        if (num(options, "wallWidthPerRank", 0) > 0 && skill != null && !skill.isEmpty()) {
            var heroDef = ArenaServer.definition(owner);
            var skillDef = obj(obj(heroDef, "skills"), skill);
            int slot = integer(skillDef, "slot", 0);
            if (slot > 0) rank = ArenaServer.rank(owner, slot - 1);
        }
        int width = SkillShapeGeometry.wallWidth(options, rank);
        int height = Math.clamp(integer(options, "wallHeight", 2), 1, 4);
        boolean square = str(options, "wallShape", "line").equals("square");
        var level = owner.level();
        Direction front = owner.getDirection(), side = front.getClockWise();
        BlockPos base = bool(options, "atCenter", false) ? BlockPos.containing(center) : owner.blockPosition().relative(front, 3);
        Vec3 releaseDirection = owner.getLookAngle();
        var planned = new ArrayList<Cell>(); long wall = ++wallSequence;
        // Custom packed-ice walls provide their own mesh over an invisible collider.
        BlockState placed = material.equals("packed_ice")
                ? net.minecraft.world.level.block.Blocks.BARRIER.defaultBlockState()
                : BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(material)).defaultBlockState();
        var columns = new LinkedHashSet<BlockPos>();
        int first = -(width / 2);
        if (square) {
            for (int x = 0; x < width; x++) for (int z = 0; z < width; z++)
                if (x == 0 || z == 0 || x == width - 1 || z == width - 1)
                    columns.add(base.offset(first + x, 0, first + z));
        } else for (int x = 0; x < width; x++) columns.add(base.relative(side, first + x));
        boolean pushUnits = "packed_ice".equals(material);
        for (BlockPos low : columns) {
            if (!level.hasChunkAt(low) || level.getBlockState(low.below()).isAir()) continue;
            // Leave the column clear if the wall cannot legally move its occupant.
            var column = new AABB(low).expandTowards(0, height - 1, 0);
            if (!level.getEntitiesOfClass(LivingEntity.class, column, body -> !pushUnits
                    || !ArenaStatuses.canDisplace(body)).isEmpty()) continue;
            boolean valid = true;
            for (int y = 0; y < height; y++) {
                BlockPos pos = low.above(y);
                BlockState current = level.getBlockState(pos);
                boolean open = pushUnits ? (current.isAir() || current.canBeReplaced()) : current.isAir();
                if (!level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos)
                        || server.isUnderSpawnProtection(level, pos, owner) || CELLS.containsKey(key(level, pos))
                        || !open) { valid = false; break; }
            }
            if (!valid) continue;
            for (int y = 0; y < height; y++) {
                BlockPos pos = low.above(y).immutable();
                planned.add(new Cell(level, pos, level.getBlockState(pos), placed, owner, wall, now + Math.max(1, EngineClock.legacyTicksToEngine(duration))));
            }
        }
        long owned = CELLS.values().stream().filter(c -> c.owner().equals(owner.getUUID())).count();
        if (planned.isEmpty() || CELLS.size() + planned.size() > MAX_CELLS || owned + planned.size() > 64) return null;
        for (var cell : planned) CELLS.put(key(level, cell.pos), cell);
        if (!persist()) { for (var cell : planned) CELLS.remove(key(level, cell.pos)); return null; }
        if (pushUnits) pushEntitiesOutOfWall(owner, planned, front);
        for (var cell : planned) level.setBlock(cell.pos, placed, 3);
        terrainScene(owner, skill, material, planned, releaseDirection, options, now);
        return Vec3.atBottomCenterOf(base);
    }

    /** Displaces any living units overlapping planned wall cells along the shortest unobstructed horizontal path. */
    private static void pushEntitiesOutOfWall(ServerPlayer owner, List<Cell> planned, Direction front) {
        if (planned.isEmpty()) return;
        ServerLevel level = owner.level();
        var room = MatchRooms.room(owner);
        final double skin = 0.12;
        var wallBoxes = new ArrayList<AABB>(planned.size());
        var skinBoxes = new ArrayList<AABB>(planned.size());
        AABB union = new AABB(planned.getFirst().pos);
        for (Cell cell : planned) {
            AABB b = new AABB(cell.pos);
            wallBoxes.add(b);
            skinBoxes.add(b.inflate(skin, 0.0, skin));
            union = union.minmax(b);
        }
        Vec3 frontDir = new Vec3(front.getStepX(), 0, front.getStepZ());
        Vec3[] dirs = {
                frontDir, frontDir.scale(-1),
                new Vec3(1, 0, 0), new Vec3(-1, 0, 0), new Vec3(0, 0, 1), new Vec3(0, 0, -1),
                new Vec3(1, 0, 1).normalize(), new Vec3(-1, 0, 1).normalize(),
                new Vec3(1, 0, -1).normalize(), new Vec3(-1, 0, -1).normalize()
        };
        var entities = level.getEntitiesOfClass(LivingEntity.class, union.inflate(1.5, 0.25, 1.5),
                e -> e.isAlive() && !e.isSpectator() && !(e instanceof ArmorStand));
        for (LivingEntity entity : entities) {
            if (!ArenaStatuses.canDisplace(entity)) continue;
            AABB box = entity.getBoundingBox();
            AABB overlapCheck = box.inflate(0.02, -0.01, 0.02);
            BlockPos nearestCell = null;
            double nearestDistSqr = Double.POSITIVE_INFINITY;
            for (int i = 0; i < wallBoxes.size(); i++) {
                if (!overlapCheck.intersects(wallBoxes.get(i))) continue;
                BlockPos p = planned.get(i).pos;
                double d = entity.position().subtract(p.getX() + 0.5, entity.getY(), p.getZ() + 0.5).horizontalDistanceSqr();
                if (d < nearestDistSqr) { nearestDistSqr = d; nearestCell = p; }
            }
            if (nearestCell == null) continue;
            var lane = MatchUnits.laneMotion(owner, entity);
            Vec3 fromCenter = new Vec3(entity.getX() - (nearestCell.getX() + 0.5), 0, entity.getZ() - (nearestCell.getZ() + 0.5));
            Vec3 bestDest = null;
            Vec3 bestDir = frontDir;
            double bestScore = Double.POSITIVE_INFINITY;
            for (Vec3 dir : dirs) {
                double dist = clearWallDistance(box, skinBoxes, dir);
                if (!Double.isFinite(dist) || dist > 12.0) continue;
                Vec3 dest = entity.position().add(dir.x * dist, 0, dir.z * dist);
                AABB destBox = box.move(dir.x * dist, 0, dir.z * dist);
                BlockPos destPos = BlockPos.containing(dest);
                if (!level.hasChunkAt(destPos) || !level.getWorldBorder().isWithinBounds(destBox)) continue;
                if (!level.noCollision(entity, destBox)) continue;
                if (room != null && room.units().clipTowerMotion(entity, entity.position(), dest)
                        .distanceToSqr(dest) > 1e-8) continue;
                boolean supported = !level.getBlockState(BlockPos.containing(dest.x, dest.y - 0.1, dest.z)).isAir()
                        || !level.getBlockState(BlockPos.containing(dest.x, dest.y - 1.1, dest.z)).isAir();
                double bias = fromCenter.dot(dir) > 0.001 ? -0.02 : (frontDir.dot(dir) > 0.5 ? -0.005 : 0.0);
                double score = dist + (supported ? 0.0 : 4.0) + bias;
                if (score < bestScore) { bestScore = score; bestDest = dest; bestDir = dir; }
            }
            if (bestDest == null) continue;
            if (lane != null) {
                lane.carry(bestDest);
            } else if (entity instanceof ServerPlayer player) {
                if (!ServerMotion.nudgeOutOfWall(player, bestDest, bestDir)) {
                    player.setPos(bestDest.x, bestDest.y, bestDest.z);
                    player.setDeltaMovement(bestDir.scale(EngineClock.perLegacyTickToEngine(0.18))
                            .add(0, EnginePhysics.scaleJumpPower(player.level(), 0.06F), 0));
                    player.hurtMarked = true;
                }
            } else {
                entity.setPos(bestDest.x, bestDest.y, bestDest.z);
                entity.setDeltaMovement(bestDir.scale(EngineClock.perLegacyTickToEngine(0.18))
                        .add(0, EnginePhysics.scaleJumpPower(entity.level(), 0.06F), 0));
                entity.hurtMarked = true;
            }
        }
    }

    private static double clearWallDistance(AABB box, List<AABB> skinBoxes, Vec3 dir) {
        double dist = 0.0;
        for (int iter = 0; iter < 24; iter++) {
            AABB moved = box.move(dir.x * dist, 0, dir.z * dist);
            AABB trim = new AABB(moved.minX, moved.minY + 0.01, moved.minZ, moved.maxX, moved.maxY - 0.01, moved.maxZ);
            AABB hit = null;
            for (AABB sb : skinBoxes) {
                if (trim.intersects(sb)) { hit = sb; break; }
            }
            if (hit == null) return dist;
            double stepX = dir.x > 1e-4 ? (hit.maxX - moved.minX) / dir.x
                    : dir.x < -1e-4 ? (moved.maxX - hit.minX) / (-dir.x) : Double.POSITIVE_INFINITY;
            double stepZ = dir.z > 1e-4 ? (hit.maxZ - moved.minZ) / dir.z
                    : dir.z < -1e-4 ? (moved.maxZ - hit.minZ) / (-dir.z) : Double.POSITIVE_INFINITY;
            double step = Math.min(stepX, stepZ);
            if (!Double.isFinite(step) || step < 0) return Double.POSITIVE_INFINITY;
            dist += step + 0.005;
        }
        return Double.POSITIVE_INFINITY;
    }
    public static Vec3 terrainRing(ServerPlayer owner, String material, Vec3 center, double radius, int duration, long now) {
        return terrainRing(owner, material, center, radius, duration, now, "");
    }
    public static Vec3 terrainRing(ServerPlayer owner, String material, Vec3 center, double radius, int duration, long now, String skill) {
        if (!material.equals("bamboo_block")) return null;
        if (journal == null) init(owner.level().getServer());
        var level = owner.level();
        Vec3 releaseDirection = owner.getLookAngle();
        BlockState bamboo = BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(material)).defaultBlockState();
        var positions = new LinkedHashSet<BlockPos>();
        int samples = Math.clamp((int)Math.ceil(10 * radius), 16, 64);
        for (int i = 0; i < samples; i++) {
            double angle = Math.PI * 2 * i / samples;
            positions.add(BlockPos.containing(center.add(radius * Math.cos(angle), .1, radius * Math.sin(angle))));
        }
        long wall = ++wallSequence, until = now + Math.max(1, EngineClock.legacyTicksToEngine(duration));
        var planned = new ArrayList<Cell>();
        for (var low : positions) {
            var high = low.above();
            if (!level.hasChunkAt(low) || !level.getWorldBorder().isWithinBounds(low)
                    || server.isUnderSpawnProtection(level, low, owner) || server.isUnderSpawnProtection(level, high, owner)
                    || CELLS.containsKey(key(level, low)) || CELLS.containsKey(key(level, high))) continue;
            var base = level.getBlockState(low);
            var top = level.getBlockState(high);
            if (!base.canBeReplaced() || !top.canBeReplaced() || level.getBlockState(low.below()).isAir()
                    || !level.getEntitiesOfClass(LivingEntity.class, new AABB(low).expandTowards(0, 1, 0)).isEmpty()) continue;
            planned.add(new Cell(level, low, base, bamboo, owner, wall, until));
            planned.add(new Cell(level, high, top, bamboo, owner, wall, until));
        }
        long owned = CELLS.values().stream().filter(cell -> cell.owner().equals(owner.getUUID())).count();
        if (planned.isEmpty() || CELLS.size() + planned.size() > MAX_CELLS || owned + planned.size() > 64) return null;
        for (Cell cell : planned) CELLS.put(key(level, cell.pos), cell);
        if (!persist()) {
            for (Cell cell : planned) CELLS.remove(key(level, cell.pos));
            return null;
        }
        for (Cell cell : planned) level.setBlock(cell.pos, cell.placed, 3);
        terrainScene(owner, skill, material, planned, releaseDirection, new JsonObject(), now);
        return center;
    }

    private static void terrainScene(ServerPlayer owner, String skill, String material, List<Cell> planned,
                                     Vec3 direction, JsonObject options, long now) {
        if (skill == null || skill.isEmpty()) return;
        refreshTerrain(ArenaServer.now());
        List<BlockPos> actual = planned.stream().filter(cell -> CELLS.get(key(cell.world, cell.pos)) == cell && cell.world.hasChunkAt(cell.pos)
                && cell.world.getBlockState(cell.pos).is(cell.placed.getBlock())).map(cell -> cell.pos).toList();
        if (actual.isEmpty()) return;
        if (TERRAIN_SCENES.size() >= MAX_CELLS) {
            var eldest = TERRAIN_SCENES.entrySet().iterator().next();
            endTerrain(eldest.getValue(), ArenaServer.now(eldest.getValue().caster)); TERRAIN_SCENES.remove(eldest.getKey());
        }
        var scene = new TerrainScene(owner, skill, material, planned.getFirst(), actual, direction, options, now);
        TERRAIN_SCENES.put(scene.serial, scene);
        terrainAudience(scene, now, true);
    }

    private static Vec3 terrainCenter(List<BlockPos> cells) {
        Vec3 sum = Vec3.ZERO;
        for (BlockPos pos : cells) sum = sum.add(Vec3.atCenterOf(pos));
        return sum.scale(1.0 / Math.max(1, cells.size()));
    }

    private static JsonArray terrainVector(Vec3 value) {
        var out = new JsonArray(); out.add(value.x); out.add(value.y); out.add(value.z); return out;
    }

    private static String terrainJson(TerrainScene scene) {
        if (scene.cells.isEmpty()) return EMPTY_TERRAIN;
        var out = new JsonObject();
        out.addProperty("hero", scene.hero); out.addProperty("skill", scene.skill); out.addProperty("material", scene.material);
        out.addProperty("born", scene.born); out.addProperty("until", scene.until);
        out.add("origin", terrainVector(scene.origin)); out.add("direction", terrainVector(scene.direction));
        var positions = new JsonArray();
        for (BlockPos pos : scene.cells) {
            var row = new JsonArray(); row.add(pos.getX()); row.add(pos.getY()); row.add(pos.getZ()); positions.add(row);
        }
        out.add("cells", positions); return out.toString();
    }

    private static boolean terrainViewer(TerrainScene scene, ServerPlayer viewer) {
        return !viewer.isRemoved() && viewer.level() == scene.world && viewer.distanceToSqr(scene.origin) < 96 * 96
                && CombatVision.region(viewer, scene.origin)
                && ServerPlayNetworking.canSend(viewer, SceneStatusPackets.Terrain.TYPE);
    }

    private static void sendTerrain(TerrainScene scene, ServerPlayer viewer, long now, boolean clear) {
        if (viewer.isRemoved() || viewer.level() != scene.world || !ServerPlayNetworking.canSend(viewer, SceneStatusPackets.Terrain.TYPE)) return;
        ServerPlayNetworking.send(viewer, new SceneStatusPackets.Terrain(scene.actor, scene.serial, now, clear ? EMPTY_TERRAIN : scene.json));
    }

    private static void terrainAudience(TerrainScene scene, long now, boolean changed) {
        List<ServerPlayer> nearby = scene.world.players().stream().filter(viewer -> terrainViewer(scene, viewer))
                .sorted(Comparator.comparingDouble(viewer -> viewer.distanceToSqr(scene.origin))).limit(MAX_TERRAIN_VIEWERS).toList();
        var wanted = new HashSet<>(nearby);
        for (ServerPlayer viewer : List.copyOf(scene.viewers)) if (!wanted.contains(viewer)) {
            sendTerrain(scene, viewer, now, true); scene.viewers.remove(viewer);
        }
        var cue = new SceneStatusPackets.Terrain(scene.actor, scene.serial, now, scene.json);
        for (ServerPlayer viewer : nearby) {
            boolean added = scene.viewers.add(viewer);
            if (changed || added) ServerPlayNetworking.send(viewer, cue);
        }
        scene.nextAudience = now + EngineClock.legacyTicksToEngine(TERRAIN_AUDIENCE_INTERVAL);
    }

    private static void endTerrain(TerrainScene scene, long now) {
        for (ServerPlayer viewer : List.copyOf(scene.viewers)) sendTerrain(scene, viewer, now, true);
        scene.viewers.clear();
        scene.silenced.clear();
    }

    /** Contact is measured against actual surviving wall cells, never its enclosed interior. */
    private static void wallContacts(TerrainScene scene, long now) {
        if (scene.contactBuffs.isEmpty() || now < scene.nextContact) return;
        scene.nextContact = now + EngineClock.legacyTicksToEngine(4);
        ServerPlayer caster = scene.caster;
        if (scene.generation != ArenaCatalog.snapshot() || caster.isRemoved() || !caster.isAlive()
                || caster.hasDisconnected() || caster.level() != scene.world
                || MatchRooms.actor(scene.world.getServer(), scene.owner) != caster
                || !scene.hero.equals(ArenaServer.heroId(caster))) return;
        var live = scene.cells.stream().filter(pos -> {
            Cell cell = CELLS.get(key(scene.world, pos));
            return cell != null && cell.wall == scene.serial && cell.until > now
                    && scene.world.hasChunkAt(pos) && scene.world.getBlockState(pos).is(cell.placed.getBlock());
        }).toList();
        if (live.isEmpty()) return;
        AABB bounds = new AABB(live.getFirst());
        for (BlockPos pos : live) bounds = bounds.minmax(new AABB(pos));
        final AABB search = bounds.inflate(.2);
        var enemies = scene.world.getEntitiesOfClass(LivingEntity.class, search,
                target -> recipient(caster, target, "enemy")).stream()
                .sorted(Comparator.comparingDouble(target -> target.distanceToSqr(scene.origin))).limit(64).toList();
        for (LivingEntity target : enemies) {
            AABB contact = target.getBoundingBox().inflate(.12, .05, .12);
            if (live.stream().noneMatch(pos -> contact.intersects(new AABB(pos)))) continue;
            for (JsonElement row : scene.contactBuffs) {
                JsonObject rule = row.getAsJsonObject(); String key = str(rule, "key", "");
                JsonObject status = scene.generation.buff(key);
                boolean silence = status != null && str(status, "mechanic", "none").equals("silence");
                if (silence && (scene.silenced.contains(target.getUUID()) || scene.silenced.size() >= 256)) continue;
                if (ArenaStatuses.apply(caster, target, key, num(rule, "amount", 0), integer(rule, "duration", 20),
                        1, "", 1, false, now) && silence) scene.silenced.add(target.getUUID());
            }
        }
    }

    private static void refreshTerrain(long raw) {
        if (TERRAIN_SCENES.isEmpty()) return;
        var known = new HashSet<Long>();
        Map<Long, List<BlockPos>> actual = new HashMap<>();
        for (Cell cell : CELLS.values()) if (TERRAIN_SCENES.containsKey(cell.wall)) {
            known.add(cell.wall);
            // Never discover geometry by scanning natural blocks or load a chunk for a visual check.
            if (cell.world.hasChunkAt(cell.pos) && cell.world.getBlockState(cell.pos).is(cell.placed.getBlock()))
                actual.computeIfAbsent(cell.wall, ignored -> new ArrayList<>()).add(cell.pos);
        }
        for (var row : List.copyOf(TERRAIN_SCENES.entrySet())) {
            TerrainScene scene = row.getValue();
            long now = MatchRooms.localTime(scene.caster, raw);
            if (!known.contains(row.getKey()) || scene.until <= now && !MatchRooms.paused(scene.caster)) {
                endTerrain(scene, now); TERRAIN_SCENES.remove(row.getKey()); continue;
            }
            var cells = List.copyOf(actual.getOrDefault(row.getKey(), List.of()));
            if (!cells.equals(scene.cells)) {
                scene.cells = cells;
                if (!cells.isEmpty()) scene.origin = terrainCenter(cells);
                scene.json = terrainJson(scene);
                terrainAudience(scene, now, true);
            }
        }
    }

    public static void replayTerrain(LivingEntity actor, ServerPlayer viewer) {
        if (TERRAIN_SCENES.values().stream().noneMatch(scene -> scene.owner.equals(actor.getUUID()) && scene.world == actor.level())) return;
        refreshTerrain(ArenaServer.now());
        for (TerrainScene scene : List.copyOf(TERRAIN_SCENES.values()))
            if (scene.owner.equals(actor.getUUID()) && scene.world == actor.level()) replayTerrain(scene, viewer);
    }

    public static void replayTerrain(ServerPlayer viewer) {
        refreshTerrain(ArenaServer.now());
        for (TerrainScene scene : List.copyOf(TERRAIN_SCENES.values())) replayTerrain(scene, viewer);
    }

    private static void replayTerrain(TerrainScene scene, ServerPlayer viewer) {
        if (!terrainViewer(scene, viewer) || !scene.viewers.contains(viewer) && scene.viewers.size() >= MAX_TERRAIN_VIEWERS) return;
        scene.viewers.add(viewer); sendTerrain(scene, viewer, ArenaServer.now(scene.caster), false);
    }
    public static Vec3 breakWall(ServerPlayer owner) {
        var hit = clip(owner, owner.getEyePosition(), owner.getEyePosition().add(owner.getLookAngle().scale(4)));
        if (hit.getType() == HitResult.Type.MISS) return null;
        return breakWallAt(owner, hit.getBlockPos());
    }
    /** The mutant hammer strikes its entire box, including cover off the centerline. */
    static boolean breakMutantCover(ServerPlayer owner, JsonObject area, Vec3 origin) {
        if (CELLS.isEmpty()) return false;
        Vec3 direction = heading(owner, area);
        Map<Long, BlockPos> hits = new LinkedHashMap<>();
        for (Cell cell : CELLS.values()) {
            if (cell.world != owner.level() || hits.containsKey(cell.wall)
                    || cell.pos.getY() + 1 <= origin.y - .3 || cell.pos.getY() > origin.y + num(area, "height", 2.5))
                continue;
            Vec3 point = Vec3.atCenterOf(cell.pos);
            if (!dev.mobarena.fullmod.data.PlanarGeometry.inside(area, origin, origin, direction, point, .5)) continue;
            var hit = clip(owner, origin, point);
            if (hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(cell.pos))
                hits.put(cell.wall, cell.pos);
        }
        // Collect visible walls before restoration so the blow cannot tunnel through cover.
        boolean broken = false;
        for (BlockPos pos : hits.values()) broken |= breakWallAt(owner, pos) != null;
        return broken;
    }
    /** Removes only an actual surviving enemy temporary-wall lease at this impact cell. */
    public static Vec3 breakWallAt(ServerPlayer owner, BlockPos pos) {
        var first = CELLS.get(key(owner.level(), pos));
        if (first == null || first.owner().equals(owner.getUUID()) || MatchRooms.paused(first.caster)
                || !owner.level().getBlockState(first.pos).is(first.placed.getBlock())) return null;
        // Stray W glacier wall (BARRIER collision cells) is unbreakable.
        if (first.placed.is(net.minecraft.world.level.block.Blocks.BARRIER)) return null;
        var other = MatchRooms.actor(owner.level().getServer(), first.owner());
        if (other != null && owner.isAlliedTo(other)) return null;
        restore(c -> c.wall == first.wall); return Vec3.atCenterOf(first.pos);
    }
    /** Removes all surviving enemy temporary walls within horizontal radius of {@code center}. */
    public static boolean breakWallsInRadius(ServerPlayer owner, Vec3 center, double radius) {
        if (CELLS.isEmpty()) return false;
        double r2 = radius * radius;
        List<BlockPos> targets = new ArrayList<>();
        for (Cell cell : CELLS.values()) {
            if (cell.world != owner.level()) continue;
            Vec3 p = Vec3.atCenterOf(cell.pos);
            if (p.subtract(center).horizontalDistanceSqr() <= r2) targets.add(cell.pos);
        }
        boolean broken = false;
        for (BlockPos pos : targets) broken |= breakWallAt(owner, pos) != null;
        return broken;
    }
    private static void restore(java.util.function.Predicate<Cell> predicate) {
        for (var cell : List.copyOf(CELLS.values())) if (predicate.test(cell)) {
            if (cell.world.getBlockState(cell.pos).is(cell.placed.getBlock())) cell.world.setBlock(cell.pos, cell.before, 3);
            CELLS.remove(key(cell.world, cell.pos));
        }
        persist();
        refreshTerrain(ArenaServer.now());
    }
    public static void tick(long raw) {
        if (CELLS.isEmpty() && TERRAIN_SCENES.isEmpty()) return;
        // Every cell in a wall shares its caster and expiry. Walls without a scene still have a lease.
        long previous = Long.MIN_VALUE;
        Set<Long> expired = new HashSet<>();
        for (Cell cell : CELLS.values()) {
            if (cell.wall == previous) continue;
            previous = cell.wall;
            if (cell.until <= MatchRooms.localTime(cell.caster, raw) && !MatchRooms.paused(cell.caster)) expired.add(cell.wall);
        }
        if (!expired.isEmpty()) restore(c -> expired.contains(c.wall));
        else refreshTerrain(raw);
        for (TerrainScene scene : List.copyOf(TERRAIN_SCENES.values())) {
            if (MatchRooms.paused(scene.caster)) continue;
            long now = MatchRooms.localTime(scene.caster, raw);
            if (now >= scene.nextAudience) terrainAudience(scene, now, false);
            wallContacts(scene, now);
        }
    }
    public static void clearSource(ServerPlayer owner) { restore(c -> c.owner().equals(owner.getUUID())); }
    public static void reset() { restore(c -> true); }
}
