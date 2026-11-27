package dev.mobarena.fullmod.server;

import com.google.gson.*;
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
    private record Cell(ServerLevel world, BlockPos pos, BlockState before, BlockState placed, UUID owner, long wall, long until) {}
    private static final Map<String, Cell> CELLS = new LinkedHashMap<>();
    private static final Map<Long, TerrainScene> TERRAIN_SCENES = new LinkedHashMap<>();
    private static final int MAX_CELLS = 384, MAX_JOURNAL_BYTES = 1_048_576;
    private static final int MAX_TERRAIN_VIEWERS = 128, TERRAIN_AUDIENCE_INTERVAL = 10;
    private static final String EMPTY_TERRAIN = "{\"cells\":[]}";
    private static final Set<String> COVER = Set.of("prismarine", "dark_prismarine", "packed_ice", "obsidian");
    private static MinecraftServer server;
    private static Path journal;
    private static long wallSequence;

    /** Presentation leases only; actual surviving geometry always comes from CELLS. */
    private static final class TerrainScene {
        final ServerLevel world;
        final UUID owner;
        final int actor;
        final long serial, born, until;
        final String hero, skill, material;
        final Vec3 direction;
        final Set<ServerPlayer> viewers = new LinkedHashSet<>();
        Vec3 origin;
        List<BlockPos> cells;
        String json;
        long nextAudience;

        TerrainScene(ServerPlayer owner, String skill, String material, Cell first, List<BlockPos> cells, Vec3 direction, long now) {
            this.world = first.world; this.owner = owner.getUUID(); this.actor = owner.getId();
            this.serial = first.wall; this.born = now; this.until = first.until;
            this.hero = ArenaServer.heroId(owner); this.skill = skill; this.material = material;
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
        return target != owner && target.isAlive() && !target.isRemoved() && !target.isSpectator() && !(target instanceof ArmorStand);
    }
    public static boolean recipient(ServerPlayer owner, LivingEntity target, String selection) {
        if (selection.equals("self")) return true;
        if (target == null || !target.isAlive() || target.level() != owner.level()) return false;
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
    public static LivingEntity aim(ServerPlayer owner, double range) {
        return aim(owner, range, false);
    }
    static LivingEntity aim(ServerPlayer owner, double range, boolean crossLayers) {
        if (ArenaGeometry.usePlanar(owner)) return planarAim(owner, range, crossLayers);
        Vec3 from = owner.getEyePosition(), to = from.add(owner.getLookAngle().scale(range));
        var block = clip(owner, from, to); if (block.getType() != HitResult.Type.MISS) to = block.getLocation();
        final Vec3 end = to;
        return owner.level().getEntitiesOfClass(LivingEntity.class, new AABB(from, end).inflate(.35), t -> aimCandidate(owner, t))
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
                        target -> aimCandidate(owner, target) && ArenaGeometry.centerInRange(owner, target, range, crossLayers)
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
    public static boolean onSurface(LivingEntity target, String tag) {
        return target.level().getBlockState(BlockPos.containing(target.position().add(0, -.05, 0)))
                .is(TagKey.create(Registries.BLOCK, Identifier.parse(tag)));
    }
    public static Vec3 heading(ServerPlayer owner, JsonObject area) {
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
        return entity.level().getBlockCollisions(entity, sideProbe).iterator().hasNext();
    }
    public static Vec3 origin(ServerPlayer owner, JsonObject area, LivingEntity lock) {
        String anchor = str(area, "anchor", "fixed");
        if (anchor.equals("ground")) return ground(owner, num(area, "range", 10));
        if (anchor.equals("lock")) return lock == null ? null : lock.position();
        return owner.position().add(0, num(area, "originHeight", 0), 0);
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
        double along = delta.dot(forward), across = delta.dot(new Vec3(forward.z, 0, -forward.x));
        double extent = Math.max(b.getXsize(), b.getZsize()) / 2;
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
        if (str(area, "shape", "sphere").equals("box")) extent = Math.max(extent, num(area, "width", 0) / 2);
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
                    String placedId = str(row, "placed", "air"); if (!COVER.contains(placedId)) continue;
                    var placed = BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(placedId)).defaultBlockState();
                    // Load only journalled cells on recovery, never chunks while ordinary skills scan.
                    if (level.getBlockState(pos).equals(placed)) level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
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
        if (journal == null) init(owner.level().getServer());
        material = material.replace("minecraft:", "").toLowerCase(Locale.ROOT);
        if (!COVER.contains(material) || CELLS.size() + 6 > MAX_CELLS || CELLS.values().stream().filter(c -> c.owner.equals(owner.getUUID())).count() >= 24) return null;
        var level = owner.level(); var feet = owner.blockPosition(); Direction front = owner.getDirection(), side = front.getClockWise();
        Vec3 releaseDirection = owner.getLookAngle();
        var planned = new ArrayList<Cell>(); long wall = ++wallSequence;
        BlockState placed = BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(material)).defaultBlockState();
        for (int x = -1; x <= 1; x++) {
            var low = feet.relative(front, 3).relative(side, x); var high = low.above();
            if (!level.hasChunkAt(low) || !level.getWorldBorder().isWithinBounds(low) || server.isUnderSpawnProtection(level, low, owner)) continue;
            if (!level.getBlockState(low).isAir() || !level.getBlockState(high).isAir() || level.getBlockState(low.below()).isAir()) continue;
            if (!level.getEntitiesOfClass(LivingEntity.class, new AABB(low).expandTowards(0, 1, 0)).isEmpty()) continue;
            planned.add(new Cell(level, low.immutable(), level.getBlockState(low), placed, owner.getUUID(), wall, now + Math.max(1, duration)));
            planned.add(new Cell(level, high.immutable(), level.getBlockState(high), placed, owner.getUUID(), wall, now + Math.max(1, duration)));
        }
        if (planned.isEmpty()) return null;
        for (var cell : planned) CELLS.put(key(level, cell.pos), cell);
        if (!persist()) { for (var cell : planned) CELLS.remove(key(level, cell.pos)); return null; }
        for (var cell : planned) level.setBlock(cell.pos, placed, 3);
        terrainScene(owner, skill, material, planned, releaseDirection);
        var first = planned.getFirst().pos; return new Vec3(first.getX() + .5, first.getY(), first.getZ() + .5);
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
        long wall = ++wallSequence, until = now + Math.max(1, duration);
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
            planned.add(new Cell(level, low, base, bamboo, owner.getUUID(), wall, until));
            planned.add(new Cell(level, high, top, bamboo, owner.getUUID(), wall, until));
        }
        long owned = CELLS.values().stream().filter(cell -> cell.owner.equals(owner.getUUID())).count();
        if (planned.isEmpty() || CELLS.size() + planned.size() > MAX_CELLS || owned + planned.size() > 64) return null;
        for (Cell cell : planned) CELLS.put(key(level, cell.pos), cell);
        if (!persist()) {
            for (Cell cell : planned) CELLS.remove(key(level, cell.pos));
            return null;
        }
        for (Cell cell : planned) level.setBlock(cell.pos, cell.placed, 3);
        terrainScene(owner, skill, material, planned, releaseDirection);
        return center;
    }

    private static void terrainScene(ServerPlayer owner, String skill, String material, List<Cell> planned, Vec3 direction) {
        if (skill == null || skill.isEmpty()) return;
        long now = ArenaServer.now();
        refreshTerrain(now);
        List<BlockPos> actual = planned.stream().filter(cell -> CELLS.get(key(cell.world, cell.pos)) == cell && cell.world.hasChunkAt(cell.pos)
                && cell.world.getBlockState(cell.pos).equals(cell.placed)).map(cell -> cell.pos).toList();
        if (actual.isEmpty()) return;
        if (TERRAIN_SCENES.size() >= MAX_CELLS) {
            var eldest = TERRAIN_SCENES.entrySet().iterator().next();
            endTerrain(eldest.getValue(), now); TERRAIN_SCENES.remove(eldest.getKey());
        }
        var scene = new TerrainScene(owner, skill, material, planned.getFirst(), actual, direction, now);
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
        scene.nextAudience = now + TERRAIN_AUDIENCE_INTERVAL;
    }

    private static void endTerrain(TerrainScene scene, long now) {
        for (ServerPlayer viewer : List.copyOf(scene.viewers)) sendTerrain(scene, viewer, now, true);
        scene.viewers.clear();
    }

    private static void refreshTerrain(long now) {
        if (TERRAIN_SCENES.isEmpty()) return;
        var known = new HashSet<Long>();
        Map<Long, List<BlockPos>> actual = new HashMap<>();
        for (Cell cell : CELLS.values()) if (TERRAIN_SCENES.containsKey(cell.wall)) {
            known.add(cell.wall);
            // Never discover geometry by scanning natural blocks or load a chunk for a visual check.
            if (cell.until > now && cell.world.hasChunkAt(cell.pos) && cell.world.getBlockState(cell.pos).equals(cell.placed))
                actual.computeIfAbsent(cell.wall, ignored -> new ArrayList<>()).add(cell.pos);
        }
        for (var row : List.copyOf(TERRAIN_SCENES.entrySet())) {
            TerrainScene scene = row.getValue();
            if (scene.until <= now || !known.contains(row.getKey())) {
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
        scene.viewers.add(viewer); sendTerrain(scene, viewer, ArenaServer.now(), false);
    }
    public static Vec3 breakWall(ServerPlayer owner) {
        var hit = clip(owner, owner.getEyePosition(), owner.getEyePosition().add(owner.getLookAngle().scale(4)));
        if (hit.getType() == HitResult.Type.MISS) return null;
        return breakWallAt(owner, hit.getBlockPos());
    }
    /** Removes only an actual surviving enemy temporary-wall lease at this impact cell. */
    public static Vec3 breakWallAt(ServerPlayer owner, BlockPos pos) {
        var first = CELLS.get(key(owner.level(), pos));
        if (first == null || first.owner.equals(owner.getUUID()) || !owner.level().getBlockState(first.pos).equals(first.placed)) return null;
        var other = owner.level().getServer().getPlayerList().getPlayer(first.owner); if (other != null && owner.isAlliedTo(other)) return null;
        restore(c -> c.wall == first.wall); return Vec3.atCenterOf(first.pos);
    }
    private static void restore(java.util.function.Predicate<Cell> predicate) {
        for (var cell : List.copyOf(CELLS.values())) if (predicate.test(cell)) {
            if (cell.world.getBlockState(cell.pos).equals(cell.placed)) cell.world.setBlock(cell.pos, cell.before, 3);
            CELLS.remove(key(cell.world, cell.pos));
        }
        persist();
        refreshTerrain(ArenaServer.now());
    }
    public static void tick(long now) {
        if (CELLS.values().stream().anyMatch(c -> c.until <= now)) restore(c -> c.until <= now);
        refreshTerrain(now);
        for (TerrainScene scene : List.copyOf(TERRAIN_SCENES.values())) if (now >= scene.nextAudience) terrainAudience(scene, now, false);
    }
    public static void clearSource(ServerPlayer owner) { restore(c -> c.owner.equals(owner.getUUID())); }
    public static void reset() { restore(c -> true); }
}
