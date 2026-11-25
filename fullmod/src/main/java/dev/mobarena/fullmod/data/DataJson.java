package dev.mobarena.fullmod.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** Read helpers keep optional configuration fields out of runtime control flow. */
public final class DataJson {
    private DataJson() {}

    public static JsonObject obj(JsonObject object, String key) {
        JsonElement value = object == null ? null : object.get(key);
        return value != null && value.isJsonObject() ? value.getAsJsonObject() : new JsonObject();
    }

    public static JsonArray array(JsonObject object, String key) {
        JsonElement value = object == null ? null : object.get(key);
        return value != null && value.isJsonArray() ? value.getAsJsonArray() : new JsonArray();
    }

    public static String str(JsonObject object, String key, String fallback) {
        JsonElement value = object == null ? null : object.get(key);
        return value == null || value.isJsonNull() ? fallback : value.getAsString();
    }

    public static double num(JsonObject object, String key, double fallback) {
        JsonElement value = object == null ? null : object.get(key);
        return value == null || value.isJsonNull() ? fallback : value.getAsDouble();
    }

    public static int integer(JsonObject object, String key, int fallback) {
        JsonElement value = object == null ? null : object.get(key);
        return value == null || value.isJsonNull() ? fallback : value.getAsInt();
    }

    public static boolean bool(JsonObject object, String key, boolean fallback) {
        JsonElement value = object == null ? null : object.get(key);
        return value == null || value.isJsonNull() ? fallback : value.getAsBoolean();
    }

    public static double ranked(JsonObject effect, int rank, double ad, double ap) {
        return num(effect, "amount", 0) + num(effect, "perRank", 0) * Math.max(0, rank - 1)
                + num(effect, "adRatio", 0) * ad + num(effect, "apRatio", 0) * ap;
    }
}
