package dev.mobarena.fullmod.server.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mobarena.fullmod.engine.EngineClock;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * Scales server-side movement validation budgets at 60Hz so legitimate high-rate
 * movement packets, dashes, and airborne trajectories are never falsely rubberbanded
 * or kicked for floating.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerMoveValidation60HzMixin {
    @Shadow public ServerPlayer player;

    @ModifyReturnValue(method = "getMaximumFlyingTicks(Lnet/minecraft/world/entity/Entity;)I", at = @At("RETURN"))
    private int mobarena$scaleFlyingKickLimit60Hz(int original) {
        if (original == Integer.MAX_VALUE || !EngineClock.is60Hz(this.player.level())) return original;
        return (int) Math.min(Integer.MAX_VALUE, (long) original * EngineClock.scale(this.player.level()));
    }

    @ModifyConstant(
            method = "handleMovePlayer(Lnet/minecraft/network/protocol/game/ServerboundMovePlayerPacket;)V",
            constant = @Constant(floatValue = 100.0F)
    )
    private float mobarena$scaleMoveSpeedLimit60Hz(float original) {
        return EngineClock.is60Hz(this.player.level()) ? original * 4.0F : original;
    }

    @ModifyConstant(
            method = "handleMovePlayer(Lnet/minecraft/network/protocol/game/ServerboundMovePlayerPacket;)V",
            constant = @Constant(floatValue = 300.0F)
    )
    private float mobarena$scaleFallFlySpeedLimit60Hz(float original) {
        return EngineClock.is60Hz(this.player.level()) ? original * 4.0F : original;
    }
}
