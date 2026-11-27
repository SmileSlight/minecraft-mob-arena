package dev.mobarena.fullmod.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;
import static dev.mobarena.fullmod.data.DataJson.*;

/** Offline configuration diagnostics; no Minecraft bootstrap, world or server is created. */
public final class CatalogCheck {
    private static final String DEFAULT = "/data/mobarena/mobarena/catalog/default.json";
    private static final Pattern RESOURCE_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private final Path dataRoot;
    private final Set<String> functions = new HashSet<>();
    private final Set<String> tags = new HashSet<>();
    private int objects;

    private CatalogCheck(Path dataRoot) {
        this.dataRoot = dataRoot;
        if (dataRoot != null && !Files.isDirectory(dataRoot))
            throw new IllegalArgumentException("Data root must be a directory: " + dataRoot);
    }

    public static void main(String[] args) {
        if (args.length == 1 && args[0].equals("--help")) {
            System.out.println("Usage: CatalogCheck [catalog.json|-|--default] [datapack/data]");
            return;
        }
        try {
            if (args.length > 2) throw new IllegalArgumentException("Expected at most catalog and data-root arguments; use --help");
            String input = args.length == 0 ? "--default" : args[0];
            Path root = args.length < 2 ? null : Path.of(args[1]).toAbsolutePath().normalize();
            CatalogCheck check = new CatalogCheck(root);
            JsonObject catalog = readCatalog(input);
            CatalogValidator.validate(catalog);
            check.references(catalog, "$", 0);
            // Reserve the longest revision field used by the synchronized snapshot.
            JsonObject wire = catalog.deepCopy();
            wire.addProperty("revision", Long.MAX_VALUE);
            String compact = GSON.toJson(wire);
            int bytes = compact.getBytes(StandardCharsets.UTF_8).length;
            if (compact.length() > CatalogLimits.MAX_SYNC_CHARACTERS || bytes > CatalogLimits.MAX_SYNC_BYTES)
                throw new IllegalArgumentException("Catalog exceeds sync budget: " + compact.length() + " characters, " + bytes + " UTF-8 bytes");
            JsonObject heroes = obj(catalog, "professions");
            int skills = heroes.entrySet().stream().mapToInt(entry -> obj(entry.getValue().getAsJsonObject(), "skills").size()).sum();
            System.out.printf("Catalog validation OK: %d heroes, %d skills, %d statuses%n", heroes.size(), skills, obj(catalog, "buffs").size());
            System.out.printf("Reference closure: %d unique functions, %d unique block tags, %d object effects%n", check.functions.size(), check.tags.size(), check.objects);
            System.out.printf("Compact sync budget (including maximum revision): %d/%d characters, %d/%d UTF-8 bytes%n",
                    compact.length(), CatalogLimits.MAX_SYNC_CHARACTERS, bytes, CatalogLimits.MAX_SYNC_BYTES);
            System.out.println("Configuration/reference diagnostics only; Minecraft commands, sound registries and game behavior were not executed.");
        } catch (IOException | RuntimeException failure) {
            System.err.println("Catalog validation FAILED: " + failure.getMessage());
            System.exit(1);
        }
    }

    private static JsonObject readCatalog(String input) throws IOException {
        if (input.equals("-")) return parse(new InputStreamReader(System.in, StandardCharsets.UTF_8), "stdin");
        if (input.equals("--default")) {
            InputStream stream = CatalogCheck.class.getResourceAsStream(DEFAULT);
            if (stream == null) throw new IllegalArgumentException("Missing built-in catalog: " + DEFAULT);
            try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) { return parse(reader, DEFAULT); }
        }
        try (Reader reader = Files.newBufferedReader(Path.of(input), StandardCharsets.UTF_8)) { return parse(reader, input); }
    }

    private static JsonObject parse(Reader reader, String name) throws IOException {
        StringBuilder text = new StringBuilder();
        char[] buffer = new char[4096];
        int count;
        while ((count = reader.read(buffer)) != -1) {
            text.append(buffer, 0, count);
            if (text.length() > CatalogLimits.MAX_FILE_CHARACTERS)
                throw new IllegalArgumentException(name + ": file exceeds authoring size limit");
        }
        JsonElement parsed = JsonParser.parseString(text.toString());
        if (!parsed.isJsonObject()) throw new IllegalArgumentException(name + ": requires a full catalog JSON object");
        return parsed.getAsJsonObject();
    }

    private void references(JsonElement value, String path, int depth) throws IOException {
        if (depth > 64) throw new IllegalArgumentException(path + ": reference nesting exceeds 64");
        if (value.isJsonObject()) {
            JsonObject record = value.getAsJsonObject();
            String type = str(record, "type", "");
            if (type.equals("function") || type.equals("surface_tag") || type.equals("wall_nearby")) {
                String id = str(record, "key", "");
                id = id.contains(":") ? id : "minecraft:" + id;
                if (!RESOURCE_ID.matcher(id).matches()) throw new IllegalArgumentException(path + ".key: invalid resource identifier " + id);
                String[] parts = id.split(":", 2);
                String relative = parts[0] + (type.equals("function") ? "/function/" : "/tags/block/") + parts[1]
                        + (type.equals("function") ? ".mcfunction" : ".json");
                Set<String> seen = type.equals("function") ? functions : tags;
                if (seen.add(id) && !resourceExists(relative))
                    throw new IllegalArgumentException(path + ".key: missing data resource data/" + relative);
            } else if (type.equals("object")) objects++;
            for (var entry : record.entrySet()) references(entry.getValue(), path + "." + entry.getKey(), depth + 1);
        } else if (value.isJsonArray()) {
            int index = 0;
            for (JsonElement child : value.getAsJsonArray()) references(child, path + "[" + index++ + "]", depth + 1);
        }
    }

    private boolean resourceExists(String relative) throws IOException {
        if (dataRoot != null) {
            Path file = dataRoot.resolve(relative).normalize();
            if (!file.startsWith(dataRoot)) throw new IllegalArgumentException("Resource escapes data root: " + relative);
            if (Files.isRegularFile(file)) return true;
        }
        try (InputStream stream = CatalogCheck.class.getResourceAsStream("/data/" + relative)) { return stream != null; }
    }
}
