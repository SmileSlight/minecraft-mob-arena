package dev.mobarena.fullmod.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.regex.Pattern;

/** Optional avatar presentation; no physics or combat state is granted by this definition. */
public record HeroHover(boolean enabled, double height, double bobAmplitude, int bobPeriodTicks,
                        String requiredBuff, String disabledBuff) {
    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+(?::[a-z0-9_./-]+)?");
    private static final HeroHover DISABLED = new HeroHover(false, .35, .03, 72, "", "");

    public static HeroHover read(JsonObject hero) { return read(hero, "profession"); }

    static HeroHover read(JsonObject hero, String path) {
        if (hero == null || !hero.has("presentation")) return DISABLED;
        JsonObject presentation = object(hero.get("presentation"), path + ".presentation");
        if (!presentation.has("hover")) return DISABLED;
        path += ".presentation.hover";
        JsonObject hover = object(presentation.get("hover"), path);
        boolean enabled = bool(hover, "enabled", false, path);
        double height = scalar(hover, "height", .35, 0, .80, path);
        double amplitude = scalar(hover, "bobAmplitude", .03, 0, .08, path);
        require(amplitude <= height, path + ".bobAmplitude", "cannot exceed height");
        double period = scalar(hover, "bobPeriodTicks", 72, 20, 400, path);
        require(period == Math.rint(period), path + ".bobPeriodTicks", "requires an exact integer 20..400");
        return new HeroHover(enabled, height, amplitude, (int) period,
                gate(hover, "requiredBuff", path), gate(hover, "disabledBuff", path));
    }

    private static JsonObject object(JsonElement value, String path) {
        require(value != null && value.isJsonObject(), path, "requires JSON object");
        return value.getAsJsonObject();
    }

    private static boolean bool(JsonObject object, String key, boolean fallback, String path) {
        JsonElement value = object.get(key);
        if (value == null) return fallback;
        require(value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean(), path + "." + key, "requires boolean");
        return value.getAsBoolean();
    }

    private static double scalar(JsonObject object, String key, double fallback, double minimum, double maximum, String path) {
        JsonElement value = object.get(key);
        if (value == null) return fallback;
        require(value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber(), path + "." + key, "requires a number");
        double amount = value.getAsDouble();
        require(Double.isFinite(amount) && amount >= minimum && amount <= maximum, path + "." + key,
                "requires a finite number " + minimum + ".." + maximum);
        return amount;
    }

    private static String gate(JsonObject object, String key, String path) {
        JsonElement value = object.get(key);
        if (value == null) return "";
        require(value.isJsonPrimitive() && value.getAsJsonPrimitive().isString(), path + "." + key, "requires a status ID string");
        String id = value.getAsString();
        require(id.isEmpty() || id.length() <= 96 && ID.matcher(id).matches(), path + "." + key, "invalid stable status ID");
        return id;
    }

    private static void require(boolean valid, String path, String reason) {
        if (!valid) throw new IllegalArgumentException(path + ": " + reason);
    }
}
