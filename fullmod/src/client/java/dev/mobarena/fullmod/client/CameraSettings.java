package dev.mobarena.fullmod.client;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

/** Local presentation only; changing these values cannot grant combat range or server visibility. */
final class CameraSettings {
    static final float MIN_DISTANCE = 6, MAX_DISTANCE = 24;
    private static final int VIEW_VERSION = 3;
    static float pitch = 56, fov = 42, distance = MAX_DISTANCE;
    static double panSpeed = 12, panLimit = 24, edgeMargin = 20;

    private CameraSettings() {}

    static void load() {
        load(FabricLoader.getInstance().getConfigDir().resolve("mobarena-camera.json"));
    }

    static void load(Path file) {
        try {
            boolean fresh = Files.notExists(file);
            var json = fresh ? new JsonObject()
                    : JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            double version = value(json, "view_version", 1, 1, VIEW_VERSION);
            pitch = (float)value(json, "pitch", 56, 20, 70);
            if (version < 2 && pitch == 45) pitch = 56;
            fov = (float)value(json, "moba_fov", 42, 40, 45);
            distance = (float)value(json, "distance", MAX_DISTANCE, MIN_DISTANCE, MAX_DISTANCE);
            // Versions 1 and 2 wrote 11 on first launch. A later explicit 11 is a user preference.
            if (version < 3 && distance == 11) distance = MAX_DISTANCE;
            panSpeed = value(json, "edge_pan_speed", 12, 1, 32);
            panLimit = value(json, "max_pan_distance", 24, 4, 32);
            edgeMargin = value(json, "edge_margin_pixels", 20, 4, 64);
            if (version < VIEW_VERSION) {
                json.addProperty("pitch", pitch);
                json.addProperty("distance", distance);
                json.addProperty("moba_fov", fov);
                json.addProperty("view_version", VIEW_VERSION);
                if (fresh) {
                    json.addProperty("edge_pan_speed", panSpeed);
                    json.addProperty("max_pan_distance", panLimit);
                    json.addProperty("edge_margin_pixels", edgeMargin);
                }
                Files.createDirectories(file.getParent());
                Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(json), StandardCharsets.UTF_8);
            }
        } catch (java.io.IOException | RuntimeException ignored) { }
    }

    private static double value(JsonObject json, String key, double fallback, double min, double max) {
        var element = json.get(key);
        if (element == null || !element.isJsonPrimitive()) return fallback;
        try {
            double value = element.getAsDouble();
            return Double.isFinite(value) ? Math.clamp(value, min, max) : fallback;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }
}
