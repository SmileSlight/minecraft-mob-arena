package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.match.MatchMap;

/** The same immutable map anchors drive the minimap, world art, navigation and shop hit test. */
public final class ClientMatchMap {
    private static MatchMap current;

    private ClientMatchMap() {}

    public static MatchMap from(JsonObject state) {
        int x = (int) ClientRoster.number(state, "centerX", 0);
        int y = (int) ClientRoster.number(state, "groundY", 0);
        int z = (int) ClientRoster.number(state, "centerZ", 0);
        String key = "abyss".equals(ClientRoster.string(state, "mapId", "")) ? "abyss" : "rift";
        if (current == null || current.centerX() != x || current.groundY() != y || current.centerZ() != z
                || !key.equals(current.key())) current = new MatchMap(x, y, z, key);
        return current;
    }

    // Both axes are north-up. The first and last texels sit on the outermost block centres.
    static double world(double fraction, int center) {
        return center + .5 + (2 * fraction - 1) * MatchMap.HALF;
    }

    static int screen(int origin, int size, double value, int center) {
        double fraction = (value - center - .5 + MatchMap.HALF) / (2 * MatchMap.HALF);
        return origin + Math.clamp((int) Math.round(fraction * (size - 1)), 0, size - 1);
    }
}
