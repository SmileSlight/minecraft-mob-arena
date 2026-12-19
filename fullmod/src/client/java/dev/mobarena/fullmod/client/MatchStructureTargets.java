package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.match.StructureProfile;
import dev.mobarena.fullmod.visual.MatchStructureArt;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Only visible, live structure points have clickable meshes. Landmarks in fog are never candidates. */
final class MatchStructureTargets {
    private static JsonObject last;
    private static final Map<Integer, StructureProfile> buildings = new HashMap<>();

    private MatchStructureTargets() {}

    static StructureProfile profile(JsonObject snapshot, int id) {
        update(snapshot);
        return buildings.get(id);
    }

    private static void update(JsonObject snapshot) {
        if (snapshot != last) {
            last = snapshot;
            buildings.clear();
            var points = ClientRoster.object(snapshot, "units").getAsJsonArray("points");
            if (points != null) for (var item : points) {
                var row = item.getAsJsonObject();
                var profile = StructureProfile.of(ClientRoster.string(row, "k", ""));
                int key = (int) ClientRoster.number(row, "id", -1);
                if (profile != null && key >= 0) buildings.put(key, profile);
            }
        }
    }

    // Called only after ordinary units miss the mouse ray. The camera ray stops at terrain;
    // the hero also needs an unobstructed shot to the real anchor, even on a crown click.
    static LivingEntity pick(Minecraft client, Vec3 from, Vec3 end) {
        update(MatchClient.state());
        double best = Double.POSITIVE_INFINITY;
        var self = ClientArenaGeometry.actor(client.player);
        LivingEntity selected = null;
        for (var entry : buildings.entrySet()) {
            if (!(client.level.getEntity(entry.getKey()) instanceof LivingEntity entity)
                    || !MatchStructureArt.anchor(entity) || !entity.isPickable()) continue;
            double t = entry.getValue().contact(from, end, entity.position());
            if (!Double.isFinite(t) || t > best || t == best && selected != null && entity.getId() > selected.getId()) continue;
            var actor = ClientArenaGeometry.actor(entity);
            if (actor != null && self != null && !ClientArenaGeometry.sameLayer(self, actor)) continue;
            if (!CombatVisibility.entity(client, entity)
                    || !CombatVisibility.region(client, entity.position())) continue;
            if (client.level.clip(new ClipContext(client.player.getEyePosition(), ClientArenaGeometry.aimPoint(entity),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, client.player)).getType() != HitResult.Type.MISS)
                continue;
            best = t;
            selected = entity;
        }
        return selected;
    }
}
