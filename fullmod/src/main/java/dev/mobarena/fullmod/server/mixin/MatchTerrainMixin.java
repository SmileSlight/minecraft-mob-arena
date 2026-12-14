package dev.mobarena.fullmod.server.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mobarena.fullmod.server.MatchTerrain;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Preserve the lane surface without changing the server's weather or the blocks below the arena. */
@Mixin(ServerLevel.class)
abstract class MatchTerrainMixin {
    @Inject(method = "tickPrecipitation(Lnet/minecraft/core/BlockPos;)V", at = @At("HEAD"), cancellable = true)
    private void mobarena$noSnowOnBasin(BlockPos pos, CallbackInfo ci) {
        if (MatchTerrain.protectsSurface((ServerLevel) (Object) this, pos)) ci.cancel();
    }

    @WrapOperation(method = "tickThunder(Lnet/minecraft/world/level/chunk/LevelChunk;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;isRainingAt(Lnet/minecraft/core/BlockPos;)Z"))
    private boolean mobarena$shelterMatch(ServerLevel world, BlockPos target, Operation<Boolean> original) {
        return !MatchTerrain.protectedAt(world, target) && original.call(world, target);
    }
}
