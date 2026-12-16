package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.client.MatchClient;
import dev.mobarena.fullmod.match.BasinWater;
import dev.mobarena.fullmod.match.MatchMap;
import net.minecraft.world.entity.LivingEntity;

public final class DrownedWater {
    private static MatchMap map;
    private DrownedWater() {}

    public static boolean active(LivingEntity actor) {
        if (actor.isInWater()) return true;
        var view = MatchClient.state();
        if (!view.has("phase") || !view.get("phase").getAsString().equals("playing")
                || !view.has("centerX") || !view.has("groundY") || !view.has("centerZ")) return false;
        int x = view.get("centerX").getAsInt(), y = view.get("groundY").getAsInt(), z = view.get("centerZ").getAsInt();
        if (map == null || map.centerX() != x || map.groundY() != y || map.centerZ() != z)
            map = new MatchMap(x, y, z);
        return BasinWater.onRiver(actor, map);
    }
}
