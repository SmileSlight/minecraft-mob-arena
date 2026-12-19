package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

/** Client-only preference. 100% always means the previous size for this window. */
final class CombatPanelSize {
    static final int DEFAULT = 50, MIN = 40, MAX = 125;
    private static final String KEY = "combat_panel_percent";

    private CombatPanelSize() {}

    private static class Local {
        static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("mobarena-hud.json");
        static int percent = read(FILE);
    }

    static int percent() { return Local.percent; }

    static void save(int percent) {
        Local.percent = Math.clamp(percent, MIN, MAX);
        write(Local.FILE, Local.percent);
    }

    static int read(Path file) {
        if (!Files.isRegularFile(file)) return DEFAULT;
        try {
            var value = JsonParser.parseString(Files.readString(file)).getAsJsonObject().get(KEY);
            if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) return DEFAULT;
            double percent = value.getAsDouble();
            return Double.isFinite(percent) ? (int)Math.round(Math.clamp(percent, MIN, MAX)) : DEFAULT;
        } catch (IOException | RuntimeException ignored) {
            return DEFAULT;
        }
    }

    static void write(Path file, int percent) {
        var settings = new JsonObject();
        settings.addProperty(KEY, Math.clamp(percent, MIN, MAX));
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, settings + System.lineSeparator());
        } catch (IOException | SecurityException ignored) {
            // Keep the in-memory preference on read-only installations.
        }
    }

    /** Move the top-right corner while the bottom centre remains fixed. */
    record Drag(double x, double y, int width, int height, int start, int limit, float halfWidth, float panelHeight) {
        int percent(double pointerX, double pointerY) {
            double movement = (pointerX - x) * halfWidth + (y - pointerY) * panelHeight;
            double distanceSquared = halfWidth * halfWidth + panelHeight * panelHeight;
            if (!Double.isFinite(movement) || distanceSquared <= 0) return start;
            return (int)Math.round(Math.clamp(start + 100 * movement / distanceSquared, MIN, limit));
        }
    }
}
