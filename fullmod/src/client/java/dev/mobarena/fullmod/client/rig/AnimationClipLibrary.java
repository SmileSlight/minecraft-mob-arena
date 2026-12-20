package dev.mobarena.fullmod.client.rig;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.Map;

/**
 * Loads and caches JSON {@link AnimationClip}s from {@code assets/mobarena/animations/**\/*.json}.
 *
 * <p>Supports live resource-pack reloads via {@link #reload()} and guarantees the 8 core template
 * clips are always available via classpath fallback even before the client resource manager runs.</p>
 */
public final class AnimationClipLibrary {
    private static final Logger LOG = LoggerFactory.getLogger("MobArena/RigClips");
    private static final String PREFIX = "animations/";
    private static final String SUFFIX = ".json";
    private static final List<String> BUILTIN_TEMPLATES = List.of(
            "templates/sweep",
            "templates/overhead_slam",
            "templates/thrust_charge",
            "templates/one_hand_cast",
            "templates/two_hand_channel",
            "templates/leap_land",
            "templates/quadruped_pounce",
            "templates/squash_flap"
    );

    private static final Map<String, AnimationClip> CLIPS = new LinkedHashMap<>();
    record Locomotion(AnimationClip idle, AnimationClip ready, AnimationClip move) {}
    private static final Map<String, Locomotion> LOCOMOTION = new LinkedHashMap<>();

    /** Optional additive tracks, including absent ones, are resolved once per pack generation. */
    static Locomotion locomotion(String style) {
        ensureLoaded();
        return LOCOMOTION.computeIfAbsent(style, key -> new Locomotion(
                CLIPS.get(key + "/idle"), CLIPS.get(key + "/ready"), CLIPS.get(key + "/move")));
    }
    private static final Set<String> FALLBACK_PROFILES = new HashSet<>();
    private static ResourceManager loadedFrom;
    private static boolean loaded;

    private AnimationClipLibrary() {}

    /** Returns the clip registered under {@code clipId} (e.g. {@code "templates/sweep"} or {@code "wither_skeleton/edge"}), or null. */
    public static AnimationClip get(String clipId) {
        if (clipId == null || clipId.isBlank()) return null;
        ensureLoaded();
        String norm = normalizeId(clipId);
        AnimationClip exact = CLIPS.get(norm);
        if (exact != null) return exact;
        if (!norm.contains("/")) {
            AnimationClip tpl = CLIPS.get("templates/" + norm);
            if (tpl != null) return tpl;
        }
        // Fallback to direct classpath lookup so hero clips work even before resource-pack scan completes.
        loadClasspath(norm);
        // Local previews and headless checks use the same profile binding as the game.
        int separator = norm.indexOf('/');
        if (loadedFrom == null && separator > 0) loadProfile(norm.substring(0, separator));
        return CLIPS.get(norm);
    }

    /**
     * Resolves a hero/skill clip with clean fallback to a reusable template clip:
     * tries {@code "<hero>/<skill>"}, then {@code "templates/<fallbackTemplate>"}.
     */
    public static AnimationClip resolve(String hero, String skill, String fallbackTemplate) {
        if (hero != null && !hero.isBlank() && skill != null && !skill.isBlank()) {
            AnimationClip specific = get(hero + "/" + skill);
            if (specific != null) return specific;
        }
        return get(fallbackTemplate);
    }

    /** Unmodifiable view of all loaded clips. */
    public static Map<String, AnimationClip> all() {
        ensureLoaded();
        return Collections.unmodifiableMap(CLIPS);
    }

    /** Forces a reload on the next lookup (called on resource reload / world change). */
    public static void reload() {
        loaded = false;
        loadedFrom = null;
        CLIPS.clear();
        LOCOMOTION.clear();
        FALLBACK_PROFILES.clear();
    }

    private static void ensureLoaded() {
        Minecraft mc = Minecraft.getInstance();
        ResourceManager rm = mc != null ? mc.getResourceManager() : null;
        if (loaded && rm == loadedFrom) return;
        CLIPS.clear();
        LOCOMOTION.clear();
        FALLBACK_PROFILES.clear();
        loadedFrom = rm;
        loaded = true;

        // 1. Always load built-in templates from classpath first as baseline.
        for (String templateId : BUILTIN_TEMPLATES) {
            loadClasspath(templateId);
        }

        // 2. Overlay all clips discovered in assets/mobarena/animations/**/*.json (supports resource packs!).
        if (rm != null) {
            try {
                Map<Identifier, Resource> found = rm.listResources("animations",
                        id -> "mobarena".equals(id.getNamespace()) && id.getPath().endsWith(SUFFIX));
                for (var entry : found.entrySet()) {
                    String path = entry.getKey().getPath();
                    if (!path.startsWith(PREFIX) || !path.endsWith(SUFFIX)) continue;
                    String clipId = path.substring(PREFIX.length(), path.length() - SUFFIX.length());
                    try (var reader = entry.getValue().openAsReader()) {
                        JsonElement parsed = JsonParser.parseReader(reader);
                        if (parsed != null && parsed.isJsonObject()) {
                            AnimationClip clip = AnimationClip.fromJson(clipId, parsed.getAsJsonObject());
                            if (clip != null) CLIPS.put(clipId, clip);
                        }
                    } catch (Exception ex) {
                        LOG.warn("Failed to parse animation clip {}: {}", entry.getKey(), ex.getMessage());
                    }
                }
                // Profiles are authored separately so custom limbs, mounts, trails and
                // looped guards survive changes to attack and cast timings.
                String prefix = "action_profiles/";
                var profiles = rm.listResources("action_profiles", id ->
                        "mobarena".equals(id.getNamespace()) && id.getPath().endsWith(SUFFIX));
                for (var entry : profiles.entrySet()) {
                    String path = entry.getKey().getPath();
                    String hero = path.substring(prefix.length(), path.length() - SUFFIX.length());
                    try (var reader = entry.getValue().openAsReader()) {
                        ActionProfile.install(hero, JsonParser.parseReader(reader).getAsJsonObject(), CLIPS);
                    } catch (Exception ex) {
                        LOG.warn("Keeping native clips for {}: {}", hero, ex.getMessage());
                    }
                }
            } catch (Exception ex) {
                LOG.warn("Failed to scan animations directory: {}", ex.getMessage());
            }
        }
    }

    private static void loadProfile(String hero) {
        if (!FALLBACK_PROFILES.add(hero)) return;
        String path = "/assets/mobarena/action_profiles/" + hero + SUFFIX;
        try (InputStream stream = AnimationClipLibrary.class.getResourceAsStream(path)) {
            if (stream == null) return;
            try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                var rows = JsonParser.parseReader(reader).getAsJsonObject();
                for (var action : rows.entrySet()) {
                    JsonObject row = action.getValue().getAsJsonObject();
                    String id = hero + "/" + (row.has("base") ? row.get("base").getAsString() : action.getKey());
                    if (!CLIPS.containsKey(id)) loadClasspath(id);
                }
                ActionProfile.install(hero, rows, CLIPS);
            }
        } catch (Exception ex) {
            LOG.warn("Keeping native clips for {}: {}", hero, ex.getMessage());
        }
    }

    private static void loadClasspath(String clipId) {
        String resource = "/assets/mobarena/" + PREFIX + clipId + SUFFIX;
        try (InputStream stream = AnimationClipLibrary.class.getResourceAsStream(resource)) {
            if (stream == null) return;
            try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                JsonElement parsed = JsonParser.parseReader(reader);
                if (parsed != null && parsed.isJsonObject()) {
                    AnimationClip clip = AnimationClip.fromJson(clipId, parsed.getAsJsonObject());
                    if (clip != null) CLIPS.put(clipId, clip);
                }
            }
        } catch (Exception ex) {
            LOG.warn("Failed to load classpath animation clip {}: {}", clipId, ex.getMessage());
        }
    }

    private static String normalizeId(String raw) {
        String s = raw.trim();
        if (s.startsWith("mobarena:")) s = s.substring("mobarena:".length());
        if (s.startsWith(PREFIX)) s = s.substring(PREFIX.length());
        if (s.endsWith(SUFFIX)) s = s.substring(0, s.length() - SUFFIX.length());
        return s;
    }
}
