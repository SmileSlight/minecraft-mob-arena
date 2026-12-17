package dev.mobarena.fullmod.data;

import java.nio.charset.StandardCharsets;

/** Shared wire and authoring limits without initializing Minecraft registries. */
public final class CatalogLimits {
    // Wire.Catalog is one UTF-8 string. Leave 64 KiB below the 1.21.11 clientbound
    // custom payload ceiling even before Minecraft's transport compression.
    public static final int MAX_SYNC_CHARACTERS = 896 * 1024;
    public static final int MAX_SYNC_BYTES = 960 * 1024;
    // The bundled/CLI catalog contains the entire pretty-printed roster. Data pack
    // entries are separate files and keep their original per-entry limit.
    public static final int MAX_FILE_CHARACTERS = 2 * 1024 * 1024;
    public static final int MAX_ENTRY_CHARACTERS = 1024 * 1024;

    static int requireSyncBudget(String json) {
        if (json.length() > MAX_SYNC_CHARACTERS)
            throw new IllegalArgumentException("Catalog exceeds sync budget: " + json.length()
                    + "/" + MAX_SYNC_CHARACTERS + " characters");
        int bytes = json.getBytes(StandardCharsets.UTF_8).length;
        if (bytes > MAX_SYNC_BYTES)
            throw new IllegalArgumentException("Catalog exceeds sync budget: " + bytes
                    + "/" + MAX_SYNC_BYTES + " UTF-8 bytes");
        return bytes;
    }

    private CatalogLimits() {}
}
