package dev.mobarena.fullmod.server.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mobarena.fullmod.server.MatchVision;
import dev.mobarena.fullmod.server.MatchBot;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Use vanilla pairing/removal so hidden actors send neither spawn nor movement packets. */
@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
abstract class MatchTrackingMixin {
    @WrapOperation(method = "updatePlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;broadcastToPlayer(Lnet/minecraft/server/level/ServerPlayer;)Z"))
    private boolean mobarena$withinTeamSight(Entity target, ServerPlayer viewer, Operation<Boolean> original) {
        return !MatchBot.isBot(viewer) && original.call(target, viewer) && MatchVision.allowTracking(viewer, target);
    }
}
