package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.movement.MotionCurve;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Action noise is sampled at release, independently of the once-a-second footstep scan. */
final class WardenEcho {
    private WardenEcho() {}

    private static double pushRadius(LivingEntity entity) {
        var radii = ArenaRadii.configured(entity);
        return radii == null ? ArenaRadii.nativeRadius(entity) : radii.push();
    }

    static double pullPower(LivingEntity caster, LivingEntity target, double strength) {
        double gap = target.position().subtract(caster.position()).horizontalDistance()
                - pushRadius(caster) - pushRadius(target);
        return pullPower(gap, strength);
    }

    /** Stop at contact instead of pulling a close target through the Warden. */
    static double pullPower(double gap, double strength) {
        return Math.min(strength, Math.max(0, gap) / MotionCurve.dashDistance(1));
    }

    static void released(LivingEntity actor, long now) {
        if (!(actor.level() instanceof ServerLevel world) || !actor.isAlive() || actor.isSpectator()) return;
        for (var listener : world.players()) {
            if (listener == actor || !listener.isAlive() || listener.isSpectator()) continue;
            var combat = ArenaServer.combat(listener);
            if (combat == null || !combat.heroId.equals("warden") || combat.world != world
                    || !combat.skills().resourceSkillEnabled("vibration") || MatchParticipant.waiting(listener)) continue;
            JsonObject passive = obj(obj(combat.hero, "skills"), "vibration");
            var field = obj(passive, "area");
            if (!ArenaGeometry.centerInRange(listener, actor, num(field, "radius", 7), bool(field, "crossLayers", false))
                    || !ArenaFields.recipient(listener, actor, "enemy")) continue;
            // The movement gate caps footsteps at two. A committed action can reach or refresh
            // the third tier even while sneaking. Mark visibility is still enforced by StatusCountSync.
            for (var entry : arr(passive, "effects")) {
                var effect = entry.getAsJsonObject();
                if (!str(effect, "key", "").equals("sculk_echo")) continue;
                ArenaStatuses.apply(listener, actor, "sculk_echo", 0, integer(effect, "duration", 100),
                        1, "", 1, true, now);
                break;
            }
        }
    }

    /** Low three bits are rank, the next two hold the pre-impact tier for Warden E and R only. */
    static int tierFlags(JsonObject snapshot) {
        return Math.clamp(integer(obj(snapshot, "counts"), "sculk_echo", 0), 0, 3) << 3;
    }
}
