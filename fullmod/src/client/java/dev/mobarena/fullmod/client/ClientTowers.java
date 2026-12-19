package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.match.TowerCollision;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Live public tower positions, independent of entity tracking and of the camera's vision. */
public final class ClientTowers {
    private static JsonObject last;
    private static List<Vec3> live = List.of();

    private ClientTowers() {}

    static List<Vec3> centers() {
        return centers(MatchClient.state());
    }

    static List<Vec3> centers(JsonObject state) {
        if (last == state) return live;
        last = state;
        if (!state.has("phase") || !"playing".equals(state.get("phase").getAsString()) || !state.has("units"))
            return live = List.of();
        JsonObject units = state.getAsJsonObject("units");
        int y = state.get("groundY").getAsInt();
        var next = new ArrayList<Vec3>(22);
        for (String key : List.of("points", "landmarks")) {
            var points = units.getAsJsonArray(key);
            if (points == null) continue;
            for (var item : points) {
                var p = item.getAsJsonObject();
                if ("tower".equals(p.get("k").getAsString()))
                    next.add(new Vec3(p.get("x").getAsDouble(), y, p.get("z").getAsDouble()));
            }
        }
        // Crossing the fog boundary only moves a tower between the two lists.
        next.sort(Comparator.comparingDouble((Vec3 v) -> v.x).thenComparingDouble(v -> v.z));
        if (!next.equals(live)) live = List.copyOf(next);
        return live;
    }

    public static Vec3 movement(Player actor, Vec3 delta) {
        if (!actor.isAlive() || actor.isSpectator()) return delta;
        return TowerCollision.nativeStep(centers(), actor, delta);
    }

    public static boolean clear(Player actor, Vec3 to) {
        return TowerCollision.clear(centers(), to, actor.getBbWidth() * .5);
    }

    public static Vec3 clip(Player actor, Vec3 from, Vec3 to) {
        return TowerCollision.clip(centers(), from, to, actor.getBbWidth() * .5);
    }
}
