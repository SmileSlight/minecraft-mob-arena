package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.data.CombatRadii;
import dev.mobarena.fullmod.visual.MatchDistantUnits;
import dev.mobarena.fullmod.visual.MatchDistantUnits.HeroPoint;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Read-only hero picking. A teammate's sight can reveal a hero far outside the local attack envelope. */
final class InspectionTarget {
    private InspectionTarget() {}

    static int pick(Minecraft mc) {
        if (mc.level == null || mc.player == null || !CombatPanels.cursorAvailable()
                || CombatPanels.pointerOverPanel()) return -1;
        Vec3 ray = MobaCamera.pointerRay(mc);
        if (ray == null) return -1;
        Vec3 eye = mc.gameRenderer.getMainCamera().position();
        Vec3 end = CameraOcclusion.clipCursor(mc, eye, eye.add(ray.scale(96))).getLocation();
        ClientArenaGeometry.CursorHit best = null;
        if (MatchClient.playing()) {
            var points = ClientRoster.object(MatchClient.state(), "units").getAsJsonArray("points");
            if (points == null) return -1;
            for (var raw : points) {
                var point = raw.getAsJsonObject();
                if (!"hero".equals(ClientRoster.string(point, "k", ""))) continue;
                int id = (int) ClientRoster.number(point, "id", -1);
                best = consider(mc, eye, end, id, best);
            }
        } else {
            for (var player : mc.level.players()) best = consider(mc, eye, end, player.getId(), best);
        }
        return best == null ? -1 : best.id();
    }

    static boolean visible(Minecraft mc, int id, String uuid) {
        HeroPoint point = hero(mc, id);
        return point != null && (uuid.isEmpty() || uuid.equals(point.uuid()));
    }

    private static HeroPoint hero(Minecraft mc, int id) {
        if (id <= 0 || mc.level == null || mc.player == null || !MobaCamera.active()) return null;
        if (MatchClient.playing()) return MatchFog.active() ? MatchDistantUnits.heroPoint(mc, id) : null;
        if (!(mc.level.getEntity(id) instanceof Player player) || !CombatVisibility.entity(mc, player)) return null;
        String hero = player == mc.player && SkeletonClient.active() ? SkeletonClient.hero() : HeroAppearance.all().get(id);
        if (hero == null || hero.isEmpty()) return null;
        return new HeroPoint(hero, player.getStringUUID(), player.getPosition(mc.gameRenderer.getMainCamera().getPartialTickTime()));
    }

    private static ClientArenaGeometry.CursorHit consider(Minecraft mc, Vec3 eye, Vec3 end, int id,
                                                          ClientArenaGeometry.CursorHit best) {
        HeroPoint point = hero(mc, id);
        if (point == null) return best;
        var body = mc.level.getEntity(id);
        var actor = ClientArenaGeometry.actor(body);
        double radius;
        if (actor != null) radius = actor.selectionRadius();
        else {
            var radii = CombatRadii.of(ClientRoster.hero(point.hero()));
            radius = radii == null ? 1 : radii.selection();
        }
        double height = body == null ? EntityType.PLAYER.getHeight() : body.getBbHeight();
        double surface = actor == null ? point.feet().y : actor.surfaceY();
        var hit = ClientArenaGeometry.cursorHit(eye, end, id, point.feet(), height, surface, radius);
        return hit != null && hit.beats(best) ? hit : best;
    }
}
