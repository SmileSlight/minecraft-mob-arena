package dev.mobarena.fullmod.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.SceneStatusPackets;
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
                         Vec3 direction, List<Vec3> cells, double age, double remaining) {}
    private record Key(int actor, long serial) {}
    private record Wall(Sample sample, long tick, double born, double until) {}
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
            if (ClientRoster.skill(hero, skill).isEmpty() || !List.of("prismarine", "dark_prismarine", "packed_ice", "obsidian", "bamboo_block").contains(material))
                throw new IllegalArgumentException("Unknown temporary terrain binding");
            long born = data.get("born").getAsLong(), until = data.get("until").getAsLong();
            if (born > cue.tick() || until <= cue.tick() || until - born > 12000) throw new IllegalArgumentException("Invalid terrain lease");
            Vec3 origin = vector(data.get("origin")), direction = vector(data.get("direction")).normalize();
            List<Vec3> positions = new ArrayList<>(cells.size());
            for (var cell : cells) {
                Vec3 point = vector(cell);
                if (point.x != Math.rint(point.x) || point.y != Math.rint(point.y) || point.z != Math.rint(point.z))
                    throw new IllegalArgumentException("Terrain cell is not a block coordinate");
                positions.add(point.add(.5, .5, .5));
            }
            double now = world.getGameTime();
            Sample sample = new Sample(cue.actor(), cue.serial(), hero, skill, material, origin, direction, List.copyOf(positions), 0, 0);
            if (WALLS.size() >= 256 && before == null) WALLS.remove(WALLS.keySet().iterator().next());
            WALLS.put(key, new Wall(sample, cue.tick(), now - (cue.tick() - born), now + (until - cue.tick())));
        } catch (RuntimeException invalid) {
            WALLS.remove(key);
        }
    }

    public static void clear() { WALLS.clear(); world = Minecraft.getInstance().level; }
    public static void clear(int actor) { WALLS.keySet().removeIf(key -> key.actor == actor); }
    public static void tick() {
        sameWorld();
        if (world != null) WALLS.values().removeIf(wall -> wall.until <= world.getGameTime());
    }

    public static List<Sample> sample(double frameTick) {
        sameWorld();
        if (world == null || !Double.isFinite(frameTick)) return List.of();
        List<Sample> result = new ArrayList<>(WALLS.size());
        for (Wall wall : WALLS.values()) {
            if (wall.until <= frameTick) continue;
            Sample source = wall.sample;
            result.add(new Sample(source.actor, source.serial, source.hero, source.skill, source.material, source.origin,
                    source.direction, source.cells, Math.max(0, frameTick - wall.born), wall.until - frameTick));
        }
        return result;
    }

    public static List<Vec3> cells(int actor, long serial, String material) {
        sameWorld();
        Wall wall = WALLS.get(new Key(actor, serial));
        if (world == null || wall == null || wall.until <= world.getGameTime() || !wall.sample.material.equals(material)) return List.of();
        return wall.sample.cells.stream().filter(point -> {
            BlockPos pos = BlockPos.containing(point);
            return world.hasChunkAt(pos) && BuiltInRegistries.BLOCK.getKey(world.getBlockState(pos).getBlock()).getPath().equals(material);
        }).toList();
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
