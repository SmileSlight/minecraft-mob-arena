package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Shared by gnaw/fault pulses and the scouting insects' contact strikes. */
final class SilverfishEffects {
    static final String DRAIN = "silverfish_resource_drain_v8";
    private SilverfishEffects() {}

    static boolean convertsDrain(JsonObject hero) {
        // An empty mana/energy bar still belongs to a resource user.
        return "none".equals(str(obj(hero, "resource"), "type", ""));
    }

    static void drain(ServerPlayer source, ServerPlayer victim, double amount) {
        var combat = ArenaServer.combat(victim);
        if (combat == null || !victim.isAlive() || amount <= 0) return;
        if (convertsDrain(combat.hero)) {
            ArenaServer.damage(source, victim, amount, "magic_periodic", false);
        } else {
            double before = combat.resource();
            combat.resource(-amount);
            ArenaHitFeedback.benefit(source, victim, victim, "resource", combat.resource() - before, "drain");
        }
    }

    /** Pull horizontally, stopping at the centre instead of throwing nearby targets across it. */
    static Vec3 upheavalOffset(Vec3 position, Vec3 center, double power) {
        Vec3 offset = center.subtract(position).multiply(1, 0, 1);
        double limit = dev.mobarena.fullmod.movement.MotionCurve.dashDistance(power);
        return offset.lengthSqr() > limit * limit ? offset.normalize().scale(limit) : offset;
    }
}
