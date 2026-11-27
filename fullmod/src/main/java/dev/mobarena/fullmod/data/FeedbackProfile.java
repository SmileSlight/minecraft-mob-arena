package dev.mobarena.fullmod.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Strict hot-reloadable presentation settings. None of these fields grants movement or damage. */
public record FeedbackProfile(String archetype, String hurtProfile, String hurtMaterialSound, int hitstopMs,
                              CameraShake cameraShake, GroundAnchor groundAnchor, HitFlash hitFlash,
                              BenefitReturnVfx benefitReturnVfx, ShieldOverride shieldOverride, SoundLayers soundLayers) {
    public record CameraShake(double amplitude, double decay, double frequency, int durationMs, double falloffBlocks) {}
    public record GroundAnchor(String type, String color, double radiusScale, int decalDurationMs) {}
    public record HitFlash(String color, int durationMs, double scaleBump) {}
    public record BenefitReturnVfx(boolean enabled, String color, String audioCue) {}
    public record ShieldOverride(boolean absorbFlashOnly, int breakHitstopMs, int parryHitstopMs, String parrySound) {}
    public record SoundLayers(String cast, String transientSound, String sub, double pitchMin, double pitchMax) {}
    private static final Pattern SOUND = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final Pattern COLOR = Pattern.compile("#[0-9a-fA-F]{6}");
    private static final Map<String, String> ALIASES = Map.of("humanoid", "assassin", "melee", "assassin",
            "ranged", "shooter", "caster", "explosive", "tank", "heavy", "monster", "elastic");
    private static final Set<String> ARCHETYPES = Set.of("heavy", "assassin", "shooter", "explosive", "tidal", "elastic");
    public static final Set<String> HURT_PROFILES = Set.of("small_55", "std_65", "behemoth_80", "hover", "gel",
            "humanoid_agile_65", "humanoid_heavy_65", "humanoid_heavy_80", "humanoid_heavy_65_80", "mounted_duo",
            "quadruped_beast", "floating_hover", "arthropod_creeping", "elastic_cube_gel");

    public static void validate(JsonObject node, String path) { parse(node, path); }
    public static FeedbackProfile read(JsonObject node) { return parse(node, "presentation owner"); }

    /** Hero defaults with weapon/skill overrides, resolved from the same catalog snapshot. */
    public static FeedbackProfile read(JsonObject hero, JsonObject definition) {
        if (definition == null || definition == hero) return read(hero);
        var merged = hero == null ? new JsonObject() : hero.deepCopy();
        var presentation = merged.has("presentation") ? object(merged.get("presentation"), "presentation") : new JsonObject();
        if (definition.has("presentation")) merge(presentation, object(definition.get("presentation"), "presentation"));
        merged.add("presentation", presentation);
        return read(merged);
    }

    private static void merge(JsonObject destination, JsonObject source) {
        for (var entry : source.entrySet()) {
            if (entry.getValue().isJsonObject() && destination.has(entry.getKey()) && destination.get(entry.getKey()).isJsonObject())
                merge(destination.getAsJsonObject(entry.getKey()), entry.getValue().getAsJsonObject());
            else destination.add(entry.getKey(), entry.getValue().deepCopy());
        }
    }

    private static FeedbackProfile parse(JsonObject node, String path) {
        JsonObject p = node == null || !node.has("presentation") ? new JsonObject() : object(node.get("presentation"), path + ".presentation");
        path += ".presentation";
        String hurt = text(p, "hurtProfile", "std_65", path);
        require(HURT_PROFILES.contains(hurt), path + ".hurtProfile", "unknown hurt adaptation");
        String material = sound(p, "hurtMaterialSound", "", path);
        JsonObject f = child(p, "feedback", path);
        path += ".feedback";
        keys(f, Set.of("archetype", "hitstopMs", "cameraShake", "groundAnchor", "hitFlash", "knockback", "benefitReturnVfx", "shieldOverride", "soundLayers"), path);
        String archetype = text(f, "archetype", "humanoid", path);
        archetype = ALIASES.getOrDefault(archetype, archetype);
        require(ARCHETYPES.contains(archetype), path + ".archetype", "unknown feedback archetype or alias");
        int defaultStop = switch (archetype) { case "heavy", "explosive" -> 75; case "tidal" -> 0; case "elastic" -> 45; default -> 50; };
        double defaultAmplitude = switch (archetype) { case "heavy", "explosive" -> .12; case "tidal" -> .025; default -> .06; };
        var c = child(f, "cameraShake", path);
        keys(c, Set.of("amplitude", "decay", "frequency", "durationMs", "falloffBlocks"), path + ".cameraShake");
        var camera = new CameraShake(number(c, "amplitude", defaultAmplitude, 0, .35, path), number(c, "decay", 14, 1, 40, path),
                number(c, "frequency", 34, 1, 100, path), integer(c, "durationMs", 120, 0, 250, path), number(c, "falloffBlocks", 16, 1, 64, path));
        var g = child(f, "groundAnchor", path);
        keys(g, Set.of("type", "color", "radiusScale", "decalDurationMs"), path + ".groundAnchor");
        String anchor = text(g, "type", "shockwave_ring", path);
        require(Set.of("none", "shockwave_ring", "dust", "crack", "control_ring").contains(anchor), path + ".groundAnchor.type", "unknown ground anchor");
        var ground = new GroundAnchor(anchor, color(g, "color", "#FFAA66", path), number(g, "radiusScale", 1, .1, 3, path), integer(g, "decalDurationMs", 500, 0, 1000, path));
        var h = child(f, "hitFlash", path);
        keys(h, Set.of("color", "durationMs", "scaleBump"), path + ".hitFlash");
        var flash = new HitFlash(color(h, "color", "#FFFFFF", path), integer(h, "durationMs", 60, 0, 150, path), number(h, "scaleBump", .04, 0, .15, path));
        var b = child(f, "benefitReturnVfx", path);
        keys(b, Set.of("enabled", "color", "audioCue"), path + ".benefitReturnVfx");
        var benefit = new BenefitReturnVfx(bool(b, "enabled", true, path), color(b, "color", "#44FF88", path), sound(b, "audioCue", "", path));
        var s = child(f, "shieldOverride", path);
        keys(s, Set.of("absorbFlashOnly", "breakHitstopMs", "parryHitstopMs", "parrySound"), path + ".shieldOverride");
        var shield = new ShieldOverride(bool(s, "absorbFlashOnly", true, path), integer(s, "breakHitstopMs", 55, 0, 120, path),
                integer(s, "parryHitstopMs", 65, 0, 120, path), sound(s, "parrySound", "minecraft:item.shield.block", path));
        var l = child(f, "soundLayers", path);
        keys(l, Set.of("cast", "transient", "sub", "pitchVariance"), path + ".soundLayers");
        double pitchMin = .92, pitchMax = 1.08;
        if (l.has("pitchVariance")) {
            JsonElement pitches = l.get("pitchVariance");
            require(pitches.isJsonArray() && pitches.getAsJsonArray().size() == 2, path + ".soundLayers.pitchVariance", "requires [min,max]");
            pitchMin = scalar(pitches.getAsJsonArray().get(0), .92, 1.08, path + ".soundLayers.pitchVariance[0]");
            pitchMax = scalar(pitches.getAsJsonArray().get(1), .92, 1.08, path + ".soundLayers.pitchVariance[1]");
            require(pitchMin <= pitchMax, path + ".soundLayers.pitchVariance", "min cannot exceed max");
        }
        var sounds = new SoundLayers(sound(l, "cast", "", path), sound(l, "transient", "", path), sound(l, "sub", "", path), pitchMin, pitchMax);
        var k = child(f, "knockback", path);
        keys(k, Set.of("horizontal", "verticalLift", "wallSlamBonus"), path + ".knockback");
        number(k, "horizontal", 0, 0, 3.5, path); number(k, "verticalLift", 0, 0, 1.5, path);
        bool(k, "wallSlamBonus", false, path); // Legacy authoring hints; never applied to server physics.
        return new FeedbackProfile(archetype, hurt, material, integer(f, "hitstopMs", defaultStop, 0, 120, path), camera, ground, flash, benefit, shield, sounds);
    }

    private static JsonObject child(JsonObject parent, String key, String path) { return parent.has(key) ? object(parent.get(key), path + "." + key) : new JsonObject(); }
    private static JsonObject object(JsonElement element, String path) {
        require(element != null && element.isJsonObject(), path, "requires object"); return element.getAsJsonObject();
    }
    private static void keys(JsonObject node, Set<String> allowed, String path) { for (String key : node.keySet()) require(allowed.contains(key), path + "." + key, "unknown field"); }
    private static String text(JsonObject node, String key, String fallback, String path) {
        if (!node.has(key)) return fallback;
        var value = node.get(key); require(value.isJsonPrimitive() && value.getAsJsonPrimitive().isString(), path + "." + key, "requires string");
        String text = value.getAsString(); require(text.length() <= 128, path + "." + key, "too long"); return text;
    }
    private static String color(JsonObject node, String key, String fallback, String path) {
        String value = text(node, key, fallback, path); require(COLOR.matcher(value).matches(), path + "." + key, "requires #RRGGBB"); return value;
    }
    private static String sound(JsonObject node, String key, String fallback, String path) {
        String value = text(node, key, fallback, path); require(value.isEmpty() || SOUND.matcher(value).matches(), path + "." + key, "requires namespaced sound ID"); return value;
    }
    private static boolean bool(JsonObject node, String key, boolean fallback, String path) {
        if (!node.has(key)) return fallback;
        var value = node.get(key); require(value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean(), path + "." + key, "requires boolean"); return value.getAsBoolean();
    }
    private static double scalar(JsonElement value, double min, double max, String path) {
        require(value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber(), path, "requires number");
        double number = value.getAsDouble(); require(Double.isFinite(number) && number >= min && number <= max, path, "requires finite number " + min + ".." + max); return number;
    }
    private static double number(JsonObject node, String key, double fallback, double min, double max, String path) {
        return node.has(key) ? scalar(node.get(key), min, max, path + "." + key) : fallback;
    }
    private static int integer(JsonObject node, String key, int fallback, int min, int max, String path) {
        double value = number(node, key, fallback, min, max, path); require(value == Math.rint(value), path + "." + key, "requires exact integer"); return (int)value;
    }
    private static void require(boolean valid, String path, String reason) { if (!valid) throw new IllegalArgumentException(path + ": " + reason); }
}
