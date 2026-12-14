package dev.mobarena.fullmod.server.mixin;

import dev.mobarena.fullmod.server.MatchVision;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.waypoints.WaypointTransmitter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The locator bar can disclose a world position even after native entity tracking stops.
 * Vanilla calls this check both to create waypoints and to revoke existing connections. */
@Mixin(WaypointTransmitter.class)
interface MatchWaypointMixin {
    @Inject(method = "doesSourceIgnoreReceiver", at = @At("HEAD"), cancellable = true)
    private static void mobarena$concealWaypoint(LivingEntity source, ServerPlayer viewer,
                                                CallbackInfoReturnable<Boolean> result) {
        if (!MatchVision.allowTracking(viewer, source)) result.setReturnValue(true);
    }
}
