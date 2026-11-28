package dev.mobarena.fullmod.visual;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Set;

/** Validate resource-pack meshes once, before any untrusted fields reach frame extraction. */
final class NativeSceneSchema {
    private static final Set<String> STAGES = Set.of("windup", "cast", "warning", "field", "projectile", "impact");
    private static final Set<String> SPACES = Set.of("unit", "actor", "target", "fit", "field", "ground", "path", "link", "terrain");
    private static final Set<String> MOTIONS = Set.of("still", "spin", "orbit", "coil", "pulse", "grow", "rise", "shatter",
            "sweep", "wave", "fall", "flicker", "billow", "ripple", "flutter", "recoil");
    private static final Set<String> KINDS = Set.of("box", "shard", "spike", "sphere", "ring", "arc", "line", "tube");
    private static final Set<String> MATERIALS = Set.of("solid", "glass", "energy", "smoke", "rune");
    private static final Set<String> ROLES = Set.of("attack","control","benefit");
    private static final Set<String> SOCKETS = Set.of("mouth","eye","tail","claw","weapon","core","feet","body","wing");
    private static final Set<String> PATTERNS = Set.of("ripple","hex","fracture","weave","current","ember");
    private NativeSceneSchema() {}

    static void check(JsonObject root) {
        require(root != null, "Missing scene object");
        bounded(root, 0, new int[1]);
        require(number(root, "schema", 0) == 1, "Unsupported scene schema");
        JsonObject skills = object(root.get("skills"));
        require(skills.size() <= 256, "Too many heroes");
        int count = 0;
        for (var hero : skills.entrySet()) for (var skill : object(hero.getValue()).entrySet()) {
            require(++count <= 4096, "Too many skills");
            scene(object(skill.getValue()));
        }
        for (String key : Set.of("statuses", "shields")) {
            JsonObject entries = object(root.get(key));
            require(entries.size() <= 1024, "Too many attached scenes");
            for (var entry : entries.entrySet()) scene(object(entry.getValue()));
        }
        if (root.has("heroShields")) {
            JsonObject heroes = object(root.get("heroShields"));
            require(heroes.size() <= 256, "Too many shield source heroes");
            for (var hero : heroes.entrySet()) {
                JsonObject entries = object(hero.getValue());
                require(entries.size() <= 6, "Too many source shield types");
                for (var entry : entries.entrySet()) {
                    require(object(root.get("shields")).has(entry.getKey()), "Unknown source shield type");
                    scene(object(entry.getValue()));
                }
            }
        }
        for (String key : Set.of("objects", "visuals")) {
            JsonObject entries = object(root.get(key));
            require(entries.size() <= 256, "Too many scene bindings");
            for (var entry : entries.entrySet()) {
                JsonObject binding = object(entry.getValue());
                binding(binding);
                if (binding.has("byHero")) for (var override : object(binding.get("byHero")).entrySet()) binding(object(override.getValue()));
            }
        }
    }

    private static void bounded(JsonElement value, int depth, int[] nodes) {
        require(value != null && !value.isJsonNull() && depth <= 24 && ++nodes[0] <= 500000, "Unbounded scene structure");
        if (value.isJsonObject()) {
            require(value.getAsJsonObject().size() <= 4096, "Unbounded scene object");
            for (var field : value.getAsJsonObject().entrySet()) bounded(field.getValue(), depth + 1, nodes);
        } else if (value.isJsonArray()) {
            require(value.getAsJsonArray().size() <= 4096, "Unbounded scene array");
            for (var item : value.getAsJsonArray()) bounded(item, depth + 1, nodes);
        } else if (value.getAsJsonPrimitive().isNumber()) {
            double number = value.getAsDouble();
            require(Double.isFinite(number) && Math.abs(number) <= 10000, "Nonfinite scene number");
        }
    }

    private static void binding(JsonObject value) {
        string(value, "hero", ""); string(value, "skill", "");
        for (String key : Set.of("stage", "windup")) if (value.has(key)) require(STAGES.contains(string(value, key, "")), "Invalid binding stage");
        number(value, "radius", 1);
        flag(value, "empowered");
    }

    private static void scene(JsonObject value) {
        for (String key : Set.of("hidden", "facing", "casterOnlyStacks")) flag(value, key);
        string(value, "placement", "body");
        if (value.has("visual")) {
            JsonObject visual = object(value.get("visual"));
            if (visual.has("groundFx")) {
                JsonObject style = object(visual.get("groundFx"));
                require(SOCKETS.contains(string(style,"socket","")) && ROLES.contains(string(style,"role",""))
                        && PATTERNS.contains(string(style,"pattern","")), "Invalid page skill material");
                for (String role : ROLES) require(string(style,role,"").matches("#[0-9a-fA-F]{6}"), "Invalid semantic color");
                double budget = number(style,"budget",0);
                require(budget == 24 || budget == 48, "Invalid page skill particle budget");
            }
        }
        if (flag(value, "hidden")) return;
        JsonObject stages = object(value.get("stages"));
        require(STAGES.equals(stages.keySet()), "Missing or unknown scene stage");
        for (var stage : stages.entrySet()) {
            JsonArray layers = array(stage.getValue(), 0, 12);
            int faces = 0;
            for (var item : layers) {
                JsonObject layer = object(item);
                require(SPACES.contains(string(layer, "space", "")) && MOTIONS.contains(string(layer, "motion", "")), "Invalid scene space or motion");
                require(Set.of("x", "y", "z").contains(string(layer, "axis", "y")), "Invalid spin axis");
                for (String key : Set.of("id", "whenBuff", "whenConsumedBuff", "subject", "terrain")) string(layer, key, "");
                for (String key : Set.of("pitch", "forward", "billboard", "boundary", "whenEmpowered", "fromDragonMouth", "sourceSocket")) flag(layer, key);
                if (layer.has("role")) require(ROLES.contains(string(layer,"role","")), "Invalid layer semantic color");
                for (String key : Set.of("scale", "offset", "rotation")) if (layer.has(key)) vector(layer.get(key), key.equals("scale"));
                double alpha = number(layer, "alpha", 1), delay = number(layer, "delay", 0), duration = number(layer, "duration", 1);
                require(alpha >= 0 && alpha <= 1 && delay >= 0 && duration > 0 && delay + duration <= 1.001, "Invalid layer timing or alpha");
                require(number(layer, "speed", 1) >= 0, "Negative layer speed");
                number(layer, "minStacks", 1); number(layer, "maxStacks", 128);
                int layerFaces = 0;
                for (var part : array(layer.get("mesh"), 1, 256)) layerFaces += primitive(object(part));
                require(layerFaces <= 1536, "Layer face budget exceeded");
                faces += layerFaces;
            }
            require(faces <= 2048, "Stage face budget exceeded");
        }
    }

    private static int primitive(JsonObject value) {
        String kind = string(value, "kind", "");
        require(KINDS.contains(kind) && MATERIALS.contains(string(value, "material", "solid")), "Invalid primitive or material");
        require(string(value, "color", "#FFFFFF").matches("#[0-9a-fA-F]{6}"), "Invalid primitive color");
        double alpha = number(value, "alpha", 1);
        require(alpha >= 0 && alpha <= 1, "Invalid primitive alpha");
        for (String key : Set.of("center", "rotation", "size")) if (value.has(key)) vector(value.get(key), key.equals("size"));
        if (kind.equals("box")) return 6;
        if (kind.equals("shard") || kind.equals("spike")) return kind.equals("shard") ? 8 : 4;
        double width = number(value, "width", .025), radius = number(value, "radius", .5);
        require(radius > 0 && radius <= 64 && width > 0 && width <= 4, "Invalid radius or width");
        if (kind.equals("line") || kind.equals("tube")) {
            JsonArray points = array(value.get("points"), 2, 128);
            for (var point : points) vector(point, false);
            return (points.size() - 1) * (kind.equals("tube") ? 4 : 2);
        }
        int segments = (int)number(value, "segments", kind.equals("sphere") ? 12 : 24);
        require(segments >= (kind.equals("sphere") ? 4 : 3) && segments <= (kind.equals("sphere") ? 24 : 64), "Invalid segment count");
        if (kind.equals("sphere")) {
            int rings = (int)number(value, "rings", 6);
            require(rings >= 3 && rings <= 12, "Invalid sphere rings");
            return segments * rings;
        }
        require(width <= radius && Set.of("x", "y", "z").contains(string(value, "axis", "y")), "Invalid annulus");
        number(value, "start", 0); number(value, "end", 360);
        return segments;
    }

    private static void vector(JsonElement value, boolean positive) {
        for (var item : array(value, 3, 3)) {
            require(item.isJsonPrimitive() && item.getAsJsonPrimitive().isNumber(), "Invalid coordinate");
            double coordinate = item.getAsDouble();
            require(Double.isFinite(coordinate) && Math.abs(coordinate) <= (positive ? 64 : 720) && (!positive || coordinate > 0), "Unbounded coordinate");
        }
    }

    private static double number(JsonObject value, String key, double fallback) {
        if (!value.has(key)) return fallback;
        var item = value.get(key);
        require(item.isJsonPrimitive() && item.getAsJsonPrimitive().isNumber(), "Expected number: " + key);
        return item.getAsDouble();
    }

    private static String string(JsonObject value, String key, String fallback) {
        if (!value.has(key)) return fallback;
        var item = value.get(key);
        require(item.isJsonPrimitive() && item.getAsJsonPrimitive().isString(), "Expected string: " + key);
        return item.getAsString();
    }

    private static boolean flag(JsonObject value, String key) {
        if (!value.has(key)) return false;
        var item = value.get(key);
        require(item.isJsonPrimitive() && item.getAsJsonPrimitive().isBoolean(), "Expected flag: " + key);
        return item.getAsBoolean();
    }

    private static JsonObject object(JsonElement value) { require(value != null && value.isJsonObject(), "Expected scene object"); return value.getAsJsonObject(); }
    private static JsonArray array(JsonElement value, int min, int max) {
        require(value != null && value.isJsonArray() && value.getAsJsonArray().size() >= min && value.getAsJsonArray().size() <= max, "Invalid scene array");
        return value.getAsJsonArray();
    }
    private static void require(boolean condition, String message) { if (!condition) throw new IllegalArgumentException(message); }
}
