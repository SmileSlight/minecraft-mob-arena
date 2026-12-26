package dev.mobarena.fullmod.anim.clip;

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
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Zero-dependency Gson parser for Blockbench Bedrock {@code .animation.json} (format {@code 1.8.0+}).
 * Parses all clips inside {@code animations}, independent {@code rotation}/{@code position}/{@code scale}
 * keyframe tracks ({@code linear}, {@code step}, {@code catmullrom}), {@code loop} / {@code hold_on_last_frame},
 * and {@code timeline} / {@code sound_effects} / {@code particle_effects} events.
 */
public final class BedrockAnimLoader {
    private static final Map<String, Map<String, AnimationClip>> CACHE = new ConcurrentHashMap<>();

    private BedrockAnimLoader() {}

    public static void clearCache() {
        CACHE.clear();
    }

    /** Loads all clips from {@code assets/mobarena/animations/<name>.animation.json}, or empty map if absent. */
    public static Map<String, AnimationClip> loadResource(String name) {
        if (name == null || name.isEmpty()) return Map.of();
        return CACHE.computeIfAbsent(name, key -> {
            Identifier id = Identifier.fromNamespaceAndPath("mobarena", "animations/" + key + ".animation.json");
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.getResourceManager() != null) {
                var opt = mc.getResourceManager().getResource(id);
                if (opt.isPresent()) {
                    try (var reader = new InputStreamReader(opt.get().open(), StandardCharsets.UTF_8)) {
                        return parse(JsonParser.parseReader(reader).getAsJsonObject());
                    } catch (Exception ignored) {
                        return Map.of();
                    }
                }
            }
            String cp = "/assets/mobarena/animations/" + key + ".animation.json";
            try (var stream = BedrockAnimLoader.class.getResourceAsStream(cp)) {
                if (stream == null) return Map.of();
                try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                    return parse(JsonParser.parseReader(reader).getAsJsonObject());
                }
            } catch (Exception ignored) {
                return Map.of();
            }
        });
    }

    public static Map<String, AnimationClip> parse(String jsonText) {
        return parse(JsonParser.parseString(jsonText).getAsJsonObject());
    }

    public static Map<String, AnimationClip> parse(JsonObject root) {
        if (root == null || !root.has("animations") || !root.get("animations").isJsonObject()) {
            return Map.of();
        }
        Map<String, AnimationClip> result = new LinkedHashMap<>();
        for (var entry : root.getAsJsonObject("animations").entrySet()) {
            if (!entry.getValue().isJsonObject()) continue;
            AnimationClip clip = parseClip(entry.getKey(), entry.getValue().getAsJsonObject());
            result.put(clip.name(), clip);
        }
        return Collections.unmodifiableMap(result);
    }

    private static AnimationClip parseClip(String rawName, JsonObject obj) {
        // Normalize "animation.hero.run" -> keep exact key AND support short suffix lookups cleanly
        String name = rawName;
        float length = obj.has("animation_length") ? obj.get("animation_length").getAsFloat() : 0.0F;
        AnimationClip.LoopMode loopMode = parseLoopMode(obj.get("loop"));

        Map<String, BoneChannel> channels = new LinkedHashMap<>();
        float maxTime = length;
        if (obj.has("bones") && obj.get("bones").isJsonObject()) {
            for (var boneEntry : obj.getAsJsonObject("bones").entrySet()) {
                if (!boneEntry.getValue().isJsonObject()) continue;
                JsonObject boneObj = boneEntry.getValue().getAsJsonObject();
                List<Keyframe> pos = parseTrack(boneObj.get("position"));
                List<Keyframe> rot = parseTrack(boneObj.get("rotation"));
                List<Keyframe> scl = parseTrack(boneObj.get("scale"));
                maxTime = Math.max(maxTime, maxTimestamp(pos));
                maxTime = Math.max(maxTime, maxTimestamp(rot));
                maxTime = Math.max(maxTime, maxTimestamp(scl));
                channels.put(boneEntry.getKey(), new BoneChannel(pos, rot, scl));
            }
        }

        List<AnimEvent> events = new ArrayList<>();
        parseEventMap(obj.get("timeline"), "", events);
        parseEventMap(obj.get("sound_effects"), "sfx:", events);
        parseEventMap(obj.get("particle_effects"), "vfx:", events);
        for (AnimEvent ev : events) {
            if (ev.timestamp() > maxTime) maxTime = ev.timestamp();
        }
        if (maxTime <= 0.0F) maxTime = 0.05F;
        return new AnimationClip(name, maxTime, loopMode, channels, events, Set.of());
    }

    private static AnimationClip.LoopMode parseLoopMode(JsonElement el) {
        if (el == null || el.isJsonNull()) return AnimationClip.LoopMode.ONCE;
        if (el.isJsonPrimitive()) {
            var p = el.getAsJsonPrimitive();
            if (p.isBoolean()) return p.getAsBoolean() ? AnimationClip.LoopMode.LOOP : AnimationClip.LoopMode.ONCE;
            if (p.isString()) {
                String s = p.getAsString().toLowerCase();
                if ("hold_on_last_frame".equals(s)) return AnimationClip.LoopMode.HOLD_ON_LAST_FRAME;
                if ("true".equals(s) || "loop".equals(s)) return AnimationClip.LoopMode.LOOP;
            }
        }
        return AnimationClip.LoopMode.ONCE;
    }

    private static List<Keyframe> parseTrack(JsonElement trackEl) {
        if (trackEl == null || trackEl.isJsonNull()) return List.of();
        List<Keyframe> keys = new ArrayList<>();
        if (trackEl.isJsonArray()) {
            Vec3 v = readVec3(trackEl);
            if (v != null) keys.add(new Keyframe(0.0F, v, Keyframe.InterpolationMode.LINEAR));
            return keys;
        }
        if (trackEl.isJsonPrimitive()) {
            double s = parseScalar(trackEl);
            keys.add(new Keyframe(0.0F, new Vec3(s, s, s), Keyframe.InterpolationMode.LINEAR));
            return keys;
        }
        if (!trackEl.isJsonObject()) return keys;
        for (var entry : trackEl.getAsJsonObject().entrySet()) {
            float ts;
            try {
                ts = Float.parseFloat(entry.getKey());
            } catch (NumberFormatException ignored) {
                continue;
            }
            JsonElement val = entry.getValue();
            if (val.isJsonArray()) {
                Vec3 v = readVec3(val);
                if (v != null) keys.add(new Keyframe(ts, v, Keyframe.InterpolationMode.LINEAR));
            } else if (val.isJsonPrimitive()) {
                double s = parseScalar(val);
                keys.add(new Keyframe(ts, new Vec3(s, s, s), Keyframe.InterpolationMode.LINEAR));
            } else if (val.isJsonObject()) {
                JsonObject kObj = val.getAsJsonObject();
                Vec3 v = kObj.has("vector") ? readVec3(kObj.get("vector"))
                        : (kObj.has("post") ? readVec3(kObj.get("post")) : readVec3(kObj.get("pre")));
                if (v == null) continue;
                Keyframe.InterpolationMode mode = Keyframe.InterpolationMode.LINEAR;
                if (kObj.has("lerp_mode")) {
                    String lm = kObj.get("lerp_mode").getAsString().toLowerCase();
                    if ("catmullrom".equals(lm)) mode = Keyframe.InterpolationMode.CATMULLROM;
                    else if ("step".equals(lm)) mode = Keyframe.InterpolationMode.STEP;
                }
                keys.add(new Keyframe(ts, v, mode));
            }
        }
        Collections.sort(keys);
        return keys;
    }

    private static void parseEventMap(JsonElement el, String prefix, List<AnimEvent> out) {
        if (el == null || !el.isJsonObject()) return;
        for (var entry : el.getAsJsonObject().entrySet()) {
            float ts;
            try {
                ts = Float.parseFloat(entry.getKey());
            } catch (NumberFormatException ignored) {
                continue;
            }
            JsonElement val = entry.getValue();
            if (val.isJsonPrimitive()) {
                String raw = val.getAsString().trim();
                if (!raw.isEmpty()) out.add(new AnimEvent(ts, prefix.isEmpty() ? raw : prefix + raw, ""));
            } else if (val.isJsonArray()) {
                for (JsonElement item : val.getAsJsonArray()) {
                    if (item.isJsonPrimitive()) {
                        String raw = item.getAsString().trim();
                        if (!raw.isEmpty()) out.add(new AnimEvent(ts, prefix.isEmpty() ? raw : prefix + raw, ""));
                    }
                }
            } else if (val.isJsonObject()) {
                JsonObject o = val.getAsJsonObject();
                String effect = o.has("effect") ? o.get("effect").getAsString() : "";
                String locator = o.has("locator") ? o.get("locator").getAsString() : "";
                if (!effect.isEmpty()) {
                    out.add(new AnimEvent(ts, prefix + effect, locator));
                }
            }
        }
    }

    private static Vec3 readVec3(JsonElement el) {
        if (el == null) return null;
        if (el.isJsonPrimitive()) {
            double s = parseScalar(el);
            return new Vec3(s, s, s);
        }
        if (!el.isJsonArray()) return null;
        JsonArray arr = el.getAsJsonArray();
        if (arr.size() < 3) return null;
        return new Vec3(parseScalar(arr.get(0)), parseScalar(arr.get(1)), parseScalar(arr.get(2)));
    }

    private static double parseScalar(JsonElement el) {
        if (el == null || !el.isJsonPrimitive()) return 0.0;
        var p = el.getAsJsonPrimitive();
        if (p.isNumber()) return p.getAsDouble();
        try {
            return Double.parseDouble(p.getAsString().trim());
        } catch (NumberFormatException ignored) {
            return 0.0;
        }
    }

    private static float maxTimestamp(List<Keyframe> keys) {
        return keys.isEmpty() ? 0.0F : keys.getLast().timestamp();
    }
}
