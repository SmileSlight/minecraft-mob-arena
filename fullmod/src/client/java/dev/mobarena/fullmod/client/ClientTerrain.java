package dev.mobarena.fullmod.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.SceneStatusPackets;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.engine.EngineClock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.phys.Vec3;

/** Exact server-owned temporary cells. Decorative seams never infer ownership from nearby blocks. */
public final class ClientTerrain {
    public record Sample(int actor, long serial, String hero, String skill, String material, Vec3 origin,
                         Vec3 direction, List<Vec3> cells, double age, double remaining, double radius) {
        public Sample(int actor, long serial, String hero, String skill, String material, Vec3 origin,
                      Vec3 direction, List<Vec3> cells, double age, double remaining) {
            this(actor, serial, hero, skill, material, origin, direction, cells, age, remaining, 0);
        }
        public boolean web() { return material.equals("cave_web"); }
    }
    private record Key(int actor, long serial) {}
    private record Wall(Sample sample, JsonObject webArea, long tick, double born, double until) {}
    private static final Map<Key, Wall> WALLS = new LinkedHashMap<>();
    private static ClientLevel world;
    private ClientTerrain() {}

    public static void receive(SceneStatusPackets.Terrain cue) {
        sameWorld();
        if (world == null || cue.json().length() > 32768 || cue.serial() < 0) return;
        Key key = new Key(cue.actor(), cue.serial());
        Wall before = WALLS.get(key);
        if (before != null && cue.tick() < before.tick) return;
        try {
            JsonObject data = JsonParser.parseString(cue.json()).getAsJsonObject();
            JsonArray cells = data.getAsJsonArray("cells");
            if (cells.isEmpty()) { WALLS.remove(key); return; }
            if (cells.size() > 384) throw new IllegalArgumentException("Too many temporary cells");
            String hero = data.get("hero").getAsString(), skill = data.get("skill").getAsString();
            String material = data.get("material").getAsString();
            JsonObject definition = ClientRoster.skill(hero, skill);
            boolean web = material.equals("cave_web") && hero.equals("cave_spider") && skill.equals("mine");
            if (definition.isEmpty() || !web && !List.of("prismarine", "dark_prismarine", "packed_ice", "obsidian", "bamboo_block", "cracked_stone_bricks", "stone_brick_wall").contains(material))
                throw new IllegalArgumentException("Unknown temporary terrain binding");
            double radius = web ? data.get("radius").getAsDouble() : 0;
            if (web && (!Double.isFinite(radius) || radius <= 0 || radius > 64)) throw new IllegalArgumentException("Invalid web radius");
            long born = data.get("born").getAsLong(), until = data.get("until").getAsLong();
            if (born > cue.tick() || until <= cue.tick() || until - born > 12000L * EngineClock.scale(world)) throw new IllegalArgumentException("Invalid terrain lease");
            Vec3 origin = vector(data.get("origin")), direction = vector(data.get("direction")).normalize();
            List<Vec3> positions = new ArrayList<>(cells.size());
            for (var cell : cells) {
                Vec3 point = vector(cell);
                if (point.x != Math.rint(point.x) || !web && point.y != Math.rint(point.y) || point.z != Math.rint(point.z))
                    throw new IllegalArgumentException("Terrain cell is not a block coordinate");
                positions.add(point.add(.5, web ? .016 : .5, .5));
            }
            double now = MatchClient.gameTime(world.getGameTime());
            Sample sample = new Sample(cue.actor(), cue.serial(), hero, skill, material, origin, direction, List.copyOf(positions), 0, 0, radius);
            if (WALLS.size() >= 256 && before == null) WALLS.remove(WALLS.keySet().iterator().next());
            WALLS.put(key, new Wall(sample, web ? ClientRoster.object(definition, "area") : null,
                    cue.tick(), now - (cue.tick() - born), now + (until - cue.tick())));
        } catch (RuntimeException invalid) {
            WALLS.remove(key);
        }
    }

    public static void clear() { WALLS.clear(); world = Minecraft.getInstance().level; }
    public static void clear(int actor) { WALLS.keySet().removeIf(key -> key.actor == actor); }
    public static void tick() {
        sameWorld();
        if (world != null) WALLS.values().removeIf(wall -> wall.until <= MatchClient.gameTime(world.getGameTime()));
    }

    public static List<Sample> sample(double frameTick) {
        sameWorld();
        if (world == null || !Double.isFinite(frameTick)) return List.of();
        List<Sample> result = new ArrayList<>(WALLS.size());
        for (Wall wall : WALLS.values()) {
            if (wall.until <= frameTick) continue;
            Sample sample = sample(wall, frameTick);
            if (!sample.cells.isEmpty()) result.add(sample);
        }
        return result;
    }

    public static List<Vec3> cells(int actor, long serial, String material) {
        sameWorld();
        Wall wall = WALLS.get(new Key(actor, serial));
        if (world == null || wall == null || wall.until <= MatchClient.gameTime(world.getGameTime()) || !wall.sample.material.equals(material)) return List.of();
        return sample(wall, MatchClient.gameTime(world.getGameTime())).cells;
    }

    /** Returns true if pos is a server-owned temporary skill obstacle/wall (e.g. Stray ice wall, Elder Guardian wall). */
    public static boolean isSkillObstacle(BlockPos pos) {
        if (world == null || pos == null || WALLS.isEmpty()) return false;
        double now = MatchClient.gameTime(world.getGameTime());
        for (Wall wall : WALLS.values()) {
            if (wall.until <= now || wall.sample.web()) continue;
            for (Vec3 pt : wall.sample.cells) {
                if ((int) Math.floor(pt.x) == pos.getX()
                        && (int) Math.floor(pt.y) == pos.getY()
                        && (int) Math.floor(pt.z) == pos.getZ()) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Client-side prediction match for Elder Guardian passing through its own temporary stone_brick_wall. */
    public static boolean ownWallPassThrough(net.minecraft.world.entity.Entity entity, BlockPos pos) {
        if (world == null || entity == null || pos == null || WALLS.isEmpty()) return false;
        int actor = entity.getId();
        double now = MatchClient.gameTime(world.getGameTime());
        for (Wall wall : WALLS.values()) {
            if (wall.until <= now || wall.sample.actor != actor) continue;
            if (!wall.sample.material.equals("stone_brick_wall")) continue;
            for (Vec3 pt : wall.sample.cells) {
                if ((int) Math.floor(pt.x) == pos.getX()
                        && (int) Math.floor(pt.y) == pos.getY()
                        && (int) Math.floor(pt.z) == pos.getZ()) {
                    return true;
                }
            }
        }
        return false;
    }

    private static Sample sample(Wall wall, double frameTick) {
        Sample source = wall.sample;
        double age = EngineClock.engineTicksToLegacy(Math.max(0, frameTick - wall.born), world);
        Vec3 center = source.web() ? SkillShapeGeometry.advanceCenter(wall.webArea, source.origin, source.direction, age) : source.origin;
        List<Vec3> live = source.cells.stream().filter(point -> {
            if (source.web()) {
                double dx = point.x - center.x, dz = point.z - center.z;
                if (dx * dx + dz * dz > source.radius * source.radius) return false;
                BlockPos floor = BlockPos.containing(point.x, point.y - .018, point.z);
                return world.hasChunkAt(floor) && !world.getBlockState(floor).isAir()
                        && CombatVisibility.region(Minecraft.getInstance(), point);
            }
            BlockPos pos = BlockPos.containing(point);
            if (!world.hasChunkAt(pos)) return false;
            String blockPath = BuiltInRegistries.BLOCK.getKey(world.getBlockState(pos).getBlock()).getPath();
            return blockPath.equals(source.material)
                    || (source.material.equals("packed_ice") && blockPath.equals("barrier"));
        }).toList();
        return new Sample(source.actor, source.serial, source.hero, source.skill, source.material, center,
                source.direction, live, age, EngineClock.engineTicksToLegacy(wall.until - frameTick, world), source.radius);
    }

    private static Vec3 vector(JsonElement value) {
        JsonArray array = value.getAsJsonArray();
        if (array.size() != 3) throw new IllegalArgumentException("Expected three terrain coordinates");
        Vec3 point = new Vec3(array.get(0).getAsDouble(), array.get(1).getAsDouble(), array.get(2).getAsDouble());
        if (!Double.isFinite(point.x) || !Double.isFinite(point.y) || !Double.isFinite(point.z)
                || Math.abs(point.x) > 30000000 || Math.abs(point.y) > 30000000 || Math.abs(point.z) > 30000000)
            throw new IllegalArgumentException("Invalid terrain coordinate");
        return point;
    }

    private static void sameWorld() { if (world != Minecraft.getInstance().level) clear(); }
}
