package dev.mobarena.fullmod.server.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mobarena.fullmod.server.ArenaSummons;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Ravager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Ravager leaf crushing is outside its NoAI gate. Temporary summons cannot edit terrain. */
@Mixin(Ravager.class)
abstract class SummonRavagerMixin {
    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;destroyBlock(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;)Z"),
            require = 1)
    private boolean mobarena$preserveLeaves(ServerLevel level, BlockPos position, boolean drops,
                                            Entity breaker, Operation<Boolean> original) {
        return !ArenaSummons.temporary((Ravager)(Object)this) && original.call(level, position, drops, breaker);
    }
}
