package dev.mobarena.fullmod.data;

/** Shared wire and authoring limits without initializing Minecraft registries. */
public final class CatalogLimits {
    public static final int MAX_SYNC_CHARACTERS = 262144;
    public static final int MAX_SYNC_BYTES = 750 * 1024;
    public static final int MAX_FILE_CHARACTERS = 1024 * 1024;

    private CatalogLimits() {}
}
