package dev.mobarena.fullmod.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.fabric.api.resource.v1.reloader.ResourceReloaderKeys;
import net.fabricmc.fabric.api.resource.v1.reloader.SimpleResourceReloader;
import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import static dev.mobarena.fullmod.data.DataJson.*;

/** Data-pack rules are prepared off-thread and installed as a single immutable-generation snapshot. */
public final class ArenaCatalog {
    public static final int MAX_SYNC_CHARACTERS = CatalogLimits.MAX_SYNC_CHARACTERS;
    public static final int MAX_SYNC_BYTES = CatalogLimits.MAX_SYNC_BYTES;
    private static final Logger LOG = LoggerFactory.getLogger("MobArena/Catalog");
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final Identifier RELOADER = Identifier.fromNamespaceAndPath("mobarena", "catalog");
    private static final JsonObject DEFAULT = defaults();
    private static final Snapshot BUILTIN = new Snapshot(DEFAULT, 0);
    private static final CopyOnWriteArrayList<Consumer<Snapshot>> LISTENERS = new CopyOnWriteArrayList<>();
    private static volatile Snapshot current = BUILTIN;
    private static volatile Snapshot client;
    private static boolean registered;

    private ArenaCatalog() {}

    public static void register() {
        if (registered) return;
        registered = true;
        ResourceLoader loader = ResourceLoader.get(PackType.SERVER_DATA);
        loader.registerReloader(RELOADER, new SimpleResourceReloader<Snapshot>() {
            @Override
            protected Snapshot prepare(PreparableReloadListener.SharedState store) {
                try {
                    JsonObject next = read(store.resourceManager());
                    CatalogValidator.validate(next);
                    validateResourceReferences(next, store.resourceManager());
                    // Build, serialize and check the full roster off the server thread.
                    return new Snapshot(next, current.revision() + 1);
                } catch (RuntimeException failure) {
                    LOG.error("MobArena catalog reload rejected; previous generation stays active", failure);
                    throw failure;
                }
            }

            @Override
            protected void apply(Snapshot prepared, PreparableReloadListener.SharedState store) {
                long revision = current.revision() + 1;
                Snapshot next = prepared.revision() == revision ? prepared : new Snapshot(prepared.root, revision);
                current = next;
                LOG.info("Loaded MobArena generation {}: {} professions and {} statuses",
                        next.revision(), next.professions().size(), next.buffs().size());
                for (Consumer<Snapshot> listener : LISTENERS) {
                    try { listener.accept(next); }
                    catch (RuntimeException failure) { LOG.error("MobArena catalog rebind callback failed", failure); }
                }
            }
        });
        loader.addReloaderOrdering(ResourceReloaderKeys.Server.FUNCTIONS, RELOADER);
    }

    public static Snapshot snapshot() { return current; }
    public static Snapshot clientSnapshot() { return client == null ? BUILTIN : client; }

    public static void installClientJson(String json) {
        // Respawn replays the catalog. Match the actual contents, not just the revision,
        // which may also exist on another server.
        Snapshot installed = client;
        if (installed != null && (installed.json().equals(json) || installed.wireJson().equals(json))) return;
        CatalogLimits.requireSyncBudget(json);
        JsonElement value = JsonParser.parseString(json);
        if (!value.isJsonObject()) throw new IllegalArgumentException("Catalog must be a JSON object");
        JsonObject data = value.getAsJsonObject();
        CatalogV9.restore(data);
        CatalogValidator.validate(data);
        long revision = data.has("revision") ? data.get("revision").getAsLong() : 0;
        client = new Snapshot(data, revision);
    }

    public static void clearClient() { client = null; }
    public static void onChange(Consumer<Snapshot> listener) { LISTENERS.add(Objects.requireNonNull(listener)); }

    /** Json objects in a published snapshot are read-only; mutate a deep copy when authoring. */
    public static final class Snapshot {
        private final Map<String, JsonObject> professions;
        private final Map<String, JsonObject> buffs;
        private final List<String> heroIds;
        private final Map<String, List<String>> skillIds;
        private final JsonObject visuals;
        private final JsonObject models;
        private final JsonObject root;
        private final String json;
        private final String wireJson;
        private final long revision;

        private Snapshot(JsonObject data, long revision) {
            root = data.deepCopy();
            root.addProperty("revision", revision);
            this.revision = revision;
            professions = entries(obj(root, "professions"));
            buffs = entries(obj(root, "buffs"));
            heroIds = professions.keySet().stream().sorted().toList();
            Map<String, List<String>> dictionary = new LinkedHashMap<>();
            professions.forEach((id, hero) -> dictionary.put(id, obj(hero, "skills").keySet().stream().sorted().toList()));
            skillIds = Collections.unmodifiableMap(dictionary);
            visuals = obj(root, "visuals");
            models = obj(root, "models");
            json = GSON.toJson(root);
            CatalogLimits.requireSyncBudget(json);
            // Share the presentation payload across joins and respawns, never across generations.
            wireJson = GSON.toJson(CatalogV9.presentation(root));
            CatalogLimits.requireSyncBudget(wireJson);
        }

        public Map<String, JsonObject> professions() { return professions; }
        public Map<String, JsonObject> buffs() { return buffs; }
        public List<String> heroIds() { return heroIds; }
        public List<String> skillIds(String hero) { return skillIds.getOrDefault(hero, List.of()); }
        public JsonObject visuals() { return visuals; }
        public JsonObject models() { return models; }
        public JsonObject hero(String id) { return professions.get(id); }
        public JsonObject buff(String id) { return buffs.get(id); }
        public JsonObject skills(String hero) { return obj(professions.get(hero), "skills"); }
        public JsonObject skill(String hero, String skill) {
            JsonElement value = skills(hero).get(skill);
            return value != null && value.isJsonObject() ? value.getAsJsonObject() : null;
        }
        public JsonObject extensions() { return root.deepCopy(); }
        public String json() { return json; }
        public String wireJson() { return wireJson; }
        public long revision() { return revision; }

        public double stat(String heroId, String key, int level) {
            JsonObject hero = hero(heroId);
            return num(obj(hero, "stats"), key, 0) + num(obj(hero, "growth"), key, 0) * Math.max(0, level - 1);
        }

        private static Map<String, JsonObject> entries(JsonObject object) {
            Map<String, JsonObject> result = new LinkedHashMap<>();
            object.entrySet().forEach(entry -> result.put(entry.getKey(), entry.getValue().getAsJsonObject()));
            return Collections.unmodifiableMap(result);
        }
    }

    private static JsonObject read(ResourceManager manager) {
        Identifier configId = Identifier.fromNamespaceAndPath("mobarena", "mobarena/catalog/config.json");
        JsonObject next = manager.getResource(configId).map(resource -> readJson(resource, configId.toString()))
                .orElseGet(() -> {
                    JsonObject extras = DEFAULT.deepCopy();
                    for (String key : new String[]{"professions", "buffs", "visuals", "models"}) extras.remove(key);
                    return extras;
                });
        next.add("professions", readGroup(manager, "professions"));
        next.add("buffs", readGroup(manager, "statuses"));
        next.add("visuals", readGroup(manager, "visuals"));
        next.add("models", readGroup(manager, "models"));
        return next;
    }

    private static JsonObject readGroup(ResourceManager manager, String group) {
        JsonObject result = new JsonObject();
        Set<String> identities = new HashSet<>();
        String directory = "mobarena/" + group;
        Map<Identifier, Resource> resources = manager.listResources(directory, id -> id.getPath().endsWith(".json"));
        resources.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            Identifier file = entry.getKey();
            JsonObject value = readJson(entry.getValue(), file.toString());
            String path = file.getPath().substring(directory.length() + 1, file.getPath().length() - 5);
            String inferred = file.getNamespace().equals("mobarena") ? path : file.getNamespace() + ":" + path;
            String id = str(value, "id", inferred);
            if (!identities.add(id)) throw new IllegalArgumentException(file + ": duplicate stable ID " + id
                    + "; override the same namespaced resource path instead");
            if (!bool(value, "deleted", false)) result.add(id, value);
        });
        return result;
    }

    private static JsonObject readJson(Resource resource, String name) {
        try (Reader reader = resource.openAsReader()) { return parse(reader, name, CatalogLimits.MAX_ENTRY_CHARACTERS); }
        catch (IOException failure) { throw new IllegalArgumentException("Cannot read " + name, failure); }
    }

    private static JsonObject parse(Reader reader, String name, int limit) throws IOException {
        StringBuilder text = new StringBuilder();
        char[] buffer = new char[4096];
        int read;
        while ((read = reader.read(buffer)) != -1) {
            text.append(buffer, 0, read);
            if (text.length() > limit) throw new IllegalArgumentException(name + ": file is too large");
        }
        JsonElement value = JsonParser.parseString(text.toString());
        if (!value.isJsonObject()) throw new IllegalArgumentException(name + ": expected a JSON object");
        return value.getAsJsonObject();
    }

    private static JsonObject defaults() {
        String path = "/data/mobarena/mobarena/catalog/default.json";
        var stream = Objects.requireNonNull(ArenaCatalog.class.getResourceAsStream(path), "Missing built-in catalog");
        try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            JsonObject data = parse(reader, path, CatalogLimits.MAX_FILE_CHARACTERS);
            CatalogValidator.validate(data);
            return data;
        } catch (IOException failure) { throw new IllegalStateException("Cannot load built-in catalog", failure); }
    }

    private static void validateResourceReferences(JsonElement value, ResourceManager manager) {
        if (value.isJsonObject()) {
            JsonObject object = value.getAsJsonObject();
            String type = str(object, "type", "");
            String key = str(object, "key", "");
            if (type.equals("function") || type.equals("surface_tag")) {
                Identifier id = Identifier.tryParse(key);
                if (id == null) throw new IllegalArgumentException("Invalid resource reference " + key);
                String path = type.equals("function") ? "function/" + id.getPath() + ".mcfunction"
                        : "tags/block/" + id.getPath() + ".json";
                Identifier resource = Identifier.fromNamespaceAndPath(id.getNamespace(), path);
                if (manager.getResource(resource).isEmpty()) throw new IllegalArgumentException("Missing data resource " + resource);
            }
            for (var cue : obj(object, "sounds").entrySet()) {
                if (cue.getKey().equals("volume") || cue.getKey().equals("pitch")) continue;
                String sound = cue.getValue().isJsonPrimitive() ? cue.getValue().getAsString()
                        : str(cue.getValue().getAsJsonObject(), "sound", "");
                if (!sound.isEmpty()) {
                    Identifier id = Identifier.tryParse(sound);
                    if (id == null || id.getNamespace().equals("minecraft") && !BuiltInRegistries.SOUND_EVENT.containsKey(id))
                        throw new IllegalArgumentException("Unknown sound event " + sound + " in stage " + cue.getKey());
                }
            }
            for (var entry : object.entrySet()) validateResourceReferences(entry.getValue(), manager);
        } else if (value.isJsonArray()) {
            for (JsonElement child : value.getAsJsonArray()) validateResourceReferences(child, manager);
        }
    }
}
