package dev.mobarena.fullmod.anim.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Zero-dependency Gson parser for Blockbench Bedrock Entity {@code .geo.json} (format {@code 1.12.0+}).
 * Loads automatically from {@code assets/mobarena/geo/<name>.geo.json}.
 */
public final class BedrockGeoLoader {
    private static final Map<String, GeoModel> CACHE = new ConcurrentHashMap<>();

    private BedrockGeoLoader() {}

    public static void clearCache() {
        CACHE.clear();
    }

    /** Loads and caches {@code assets/mobarena/geo/<name>.geo.json}, or returns {@code null} if absent. */
    public static GeoModel loadResource(String name) {
        if (name == null || name.isEmpty()) return null;
        return CACHE.computeIfAbsent(name, key -> {
            Identifier id = Identifier.fromNamespaceAndPath("mobarena", "geo/" + key + ".geo.json");
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.getResourceManager() != null) {
                var opt = mc.getResourceManager().getResource(id);
                if (opt.isPresent()) {
                    try (var reader = new InputStreamReader(opt.get().open(), StandardCharsets.UTF_8)) {
                        return parse(JsonParser.parseReader(reader).getAsJsonObject());
                    } catch (Exception ignored) {
                        return null;
                    }
                }
            }
            String cp = "/assets/mobarena/geo/" + key + ".geo.json";
            try (var stream = BedrockGeoLoader.class.getResourceAsStream(cp)) {
                if (stream == null) return null;
                try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                    return parse(JsonParser.parseReader(reader).getAsJsonObject());
                }
            } catch (Exception ignored) {
                return null;
            }
        });
    }

    public static GeoModel parse(String jsonText) {
        return parse(JsonParser.parseString(jsonText).getAsJsonObject());
    }

    public static GeoModel parse(JsonObject root) {
        if (root == null) throw new IllegalArgumentException("Geo JSON root is null");
        JsonObject geometry = null;
        if (root.has("minecraft:geometry") && root.get("minecraft:geometry").isJsonArray()) {
            JsonArray arr = root.getAsJsonArray("minecraft:geometry");
            if (!arr.isEmpty()) geometry = arr.get(0).getAsJsonObject();
        } else {
            // Support legacy 1.8.0 geometry.<name> top-level key fallback
            for (var entry : root.entrySet()) {
                if (entry.getKey().startsWith("geometry.") && entry.getValue().isJsonObject()) {
                    geometry = entry.getValue().getAsJsonObject();
                    break;
                }
            }
        }
        if (geometry == null) {
            throw new IllegalArgumentException("Missing minecraft:geometry definition in .geo.json");
        }

        String identifier = "geometry.mobarena";
        int texW = 64;
        int texH = 64;
        if (geometry.has("description") && geometry.get("description").isJsonObject()) {
            JsonObject desc = geometry.getAsJsonObject("description");
            if (desc.has("identifier")) identifier = desc.get("identifier").getAsString();
            if (desc.has("texture_width")) texW = desc.get("texture_width").getAsInt();
            if (desc.has("texture_height")) texH = desc.get("texture_height").getAsInt();
        } else {
            if (geometry.has("texturewidth")) texW = geometry.get("texturewidth").getAsInt();
            if (geometry.has("textureheight")) texH = geometry.get("textureheight").getAsInt();
        }

        List<GeoBone> bones = new ArrayList<>();
        if (geometry.has("bones") && geometry.get("bones").isJsonArray()) {
            for (JsonElement el : geometry.getAsJsonArray("bones")) {
                if (!el.isJsonObject()) continue;
                bones.add(parseBone(el.getAsJsonObject()));
            }
        }
        return new GeoModel(identifier, texW, texH, bones);
    }

    private static GeoBone parseBone(JsonObject obj) {
        String name = obj.has("name") ? obj.get("name").getAsString() : "bone";
        String parent = obj.has("parent") && !obj.get("parent").isJsonNull() ? obj.get("parent").getAsString() : null;
        Vec3 pivot = readVec3(obj.get("pivot"), Vec3.ZERO);
        Vec3 rot = readVec3(obj.get("rotation"), Vec3.ZERO);
        boolean mirror = obj.has("mirror") && obj.get("mirror").getAsBoolean();

        List<GeoCube> cubes = new ArrayList<>();
        if (obj.has("cubes") && obj.get("cubes").isJsonArray()) {
            for (JsonElement cEl : obj.getAsJsonArray("cubes")) {
                if (!cEl.isJsonObject()) continue;
                cubes.add(parseCube(cEl.getAsJsonObject(), mirror));
            }
        }

        Map<String, Vec3> locators = new LinkedHashMap<>();
        if (obj.has("locators") && obj.get("locators").isJsonObject()) {
            for (var entry : obj.getAsJsonObject("locators").entrySet()) {
                JsonElement lv = entry.getValue();
                if (lv.isJsonArray()) {
                    locators.put(entry.getKey(), readVec3(lv, pivot));
                } else if (lv.isJsonObject() && lv.getAsJsonObject().has("offset")) {
                    locators.put(entry.getKey(), readVec3(lv.getAsJsonObject().get("offset"), pivot));
                }
            }
        }

        boolean isLocator = cubes.isEmpty() && (!locators.isEmpty() || name.endsWith("_tip") || name.startsWith("locator_"));
        return new GeoBone(name, parent, pivot, rot, mirror, isLocator, cubes, locators);
    }

    private static GeoCube parseCube(JsonObject obj, boolean boneMirror) {
        Vec3 origin = readVec3(obj.get("origin"), Vec3.ZERO);
        Vec3 size = readVec3(obj.get("size"), Vec3.ZERO);
        float inflate = obj.has("inflate") ? obj.get("inflate").getAsFloat() : 0.0F;
        Vec3 pivot = readVec3(obj.get("pivot"), Vec3.ZERO);
        Vec3 rot = readVec3(obj.get("rotation"), Vec3.ZERO);
        boolean mirror = obj.has("mirror") ? obj.get("mirror").getAsBoolean() : boneMirror;

        float boxU = 0.0F;
        float boxV = 0.0F;
        Map<String, GeoCube.FaceUv> faceUvs = new LinkedHashMap<>();
        if (obj.has("uv")) {
            JsonElement uvEl = obj.get("uv");
            if (uvEl.isJsonArray()) {
                JsonArray arr = uvEl.getAsJsonArray();
                if (arr.size() >= 2) {
                    boxU = arr.get(0).getAsFloat();
                    boxV = arr.get(1).getAsFloat();
                }
            } else if (uvEl.isJsonObject()) {
                for (var entry : uvEl.getAsJsonObject().entrySet()) {
                    if (!entry.getValue().isJsonObject()) continue;
                    JsonObject f = entry.getValue().getAsJsonObject();
                    JsonArray uv = f.getAsJsonArray("uv");
                    JsonArray uvSize = f.getAsJsonArray("uv_size");
                    if (uv != null && uv.size() >= 2 && uvSize != null && uvSize.size() >= 2) {
                        faceUvs.put(entry.getKey(), new GeoCube.FaceUv(
                                uv.get(0).getAsFloat(), uv.get(1).getAsFloat(),
                                uvSize.get(0).getAsFloat(), uvSize.get(1).getAsFloat()));
                    }
                }
            }
        }
        return new GeoCube(origin, size, inflate, pivot, rot, boxU, boxV, faceUvs, mirror);
    }

    private static Vec3 readVec3(JsonElement el, Vec3 fallback) {
        if (el == null || !el.isJsonArray()) return fallback;
        JsonArray arr = el.getAsJsonArray();
        if (arr.size() < 3) return fallback;
        return new Vec3(arr.get(0).getAsDouble(), arr.get(1).getAsDouble(), arr.get(2).getAsDouble());
    }
}
