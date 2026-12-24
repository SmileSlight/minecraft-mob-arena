package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.match.MatchMap;
import dev.mobarena.fullmod.match.StructureProfile;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/** The map and camera both select a friendly unit, never a patch of ground behind it. */
final class TeleportTargets {
    private TeleportTargets() {}

    record Anchor(int id, String kind, Vec3 foot) {}

    static List<Anchor> anchors(JsonObject state, List<MatchFog.Ward> wards, double ground) {
        int side = (int) ClientRoster.number(state, "side", -1);
        if (side < 0 || side > 1) return List.of();
        var result = new ArrayList<Anchor>();
        var points = ClientRoster.object(state, "units").getAsJsonArray("points");
        if (points != null) for (var entry : points) {
            if (!entry.isJsonObject()) continue;
            var p = entry.getAsJsonObject();
            String kind = ClientRoster.string(p, "k", "");
            int id = (int) ClientRoster.number(p, "id", -1);
            if (id < 0 || (!kind.equals("tower") && !kind.equals("minion"))
                    || ClientRoster.flag(p, "herald") || ClientRoster.number(p, "side", -1) != side) continue;
            double x = ClientRoster.number(p, "x", Double.NaN), z = ClientRoster.number(p, "z", Double.NaN);
            if (Double.isFinite(x) && Double.isFinite(z))
                result.add(new Anchor(id, kind, new Vec3(x, ground, z)));
        }
        for (var ward : wards) if (ward.id() >= 0 && ward.ally() && ward.hp() > 0)
            result.add(new Anchor(ward.id(), "ward", new Vec3(ward.x(), ground, ward.z())));
        return result;
    }

    static Anchor minimap(List<Anchor> anchors, MatchHud.Layout layout, MatchMap map, double x, double y) {
        Vec3 raw = SummonerHud.mapPoint(layout, map, x, y);
        if (raw == null) return null;
        Anchor best = null;
        int closestPixel = Integer.MAX_VALUE;
        double closest = Double.POSITIVE_INFINITY;
        for (var candidate : anchors) {
            Vec3 foot = candidate.foot;
            int dx = (int) x - ClientMatchMap.screen(layout.left(), layout.size(), foot.x, map.centerX());
            int dz = (int) y - ClientMatchMap.screen(layout.top(), layout.size(), foot.z, map.centerZ());
            if (Math.max(Math.abs(dx), Math.abs(dz)) > MatchMiniMap.MARKER_HOVER) continue;
            // Several marching minions can occupy the same pixel. Break ties with the exact pointer.
            int pixel = dx * dx + dz * dz;
            double distance = raw.distanceToSqr(foot);
            if (pixel < closestPixel || pixel == closestPixel && distance < closest) {
                closestPixel = pixel;
                closest = distance;
                best = candidate;
            }
        }
        return best;
    }

    static Anchor scene(List<Anchor> anchors, Vec3 from, Vec3 end) {
        if (end == null) return null;
        Anchor best = null;
        double first = Double.POSITIVE_INFINITY;
        for (var candidate : anchors) {
            Vec3 foot = candidate.foot;
            double time;
            if (candidate.kind.equals("tower")) {
                time = StructureProfile.TOWER.contact(from, end, foot);
            } else {
                var hit = ClientArenaGeometry.cursorHit(from, end, candidate.id, foot,
                        candidate.kind.equals("ward") ? 1.1 : 1.65, foot.y, .75);
                if (hit == null) continue;
                time = hit.time();
            }
            if (time < first) {
                first = time;
                best = candidate;
            }
        }
        return best;
    }

    static Anchor pick(Minecraft mc) {
        var state = MatchClient.state();
        var map = ClientMatchMap.from(state);
        var anchors = anchors(state, MatchFog.wards(), map.groundY());
        var camera = mc.gameRenderer.getMainCamera();
        if (MobaCamera.active()) {
            var window = mc.getWindow();
            int w = window.getGuiScaledWidth(), h = window.getGuiScaledHeight();
            var layout = MatchHud.Layout.of(w, h);
            double x = mc.mouseHandler.xpos() * w / Math.max(1, window.getScreenWidth());
            double y = mc.mouseHandler.ypos() * h / Math.max(1, window.getScreenHeight());
            if (layout.map(x, y)) return minimap(anchors, layout, map, x, y);
            if (CombatPanels.pointerOverPanel()) return null;
        } else if (mc.crosshairPickEntity != null) {
            for (var anchor : anchors) if (mc.crosshairPickEntity.getId() == anchor.id) return anchor;
        }
        // Use the rendered body where available. A panned camera can also see snapshot-only markers.
        if (mc.level != null) for (int i = 0; i < anchors.size(); i++) {
            var candidate = anchors.get(i);
            if (!candidate.kind.equals("minion")) continue;
            var body = mc.level.getEntity(candidate.id);
            if (body != null && body.isAlive())
                anchors.set(i, new Anchor(candidate.id, candidate.kind, body.getPosition(camera.getPartialTickTime())));
        }
        Vec3 end = MobaCamera.active() ? MobaCamera.skillGround()
                : mc.hitResult == null ? null : mc.hitResult.getLocation();
        return scene(anchors, camera.position(), end);
    }
}
