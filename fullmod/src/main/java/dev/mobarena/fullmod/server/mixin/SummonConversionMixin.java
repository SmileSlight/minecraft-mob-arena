package dev.mobarena.fullmod.server.mixin;

import dev.mobarena.fullmod.server.ArenaSummons;
import net.minecraft.world.entity.ConversionParams;
import net.minecraft.world.entity.ConversionType;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A temporary slime must not escape its owner/lifetime by splitting during native removal. */
@Mixin(Mob.class)
abstract class SummonConversionMixin {
    @Inject(method = "convertTo(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/entity/ConversionParams;Lnet/minecraft/world/entity/EntitySpawnReason;Lnet/minecraft/world/entity/ConversionParams$AfterConversion;)Lnet/minecraft/world/entity/Mob;",
            at = @At("HEAD"), cancellable = true, require = 1)
    private void mobarena$keepTemporarySplitOwned(EntityType<?> type, ConversionParams parameters,
                                                  EntitySpawnReason reason, ConversionParams.AfterConversion<?> after,
                                                  CallbackInfoReturnable<Mob> result) {
        if (parameters.type() == ConversionType.SPLIT_ON_DEATH && ArenaSummons.temporary((Mob)(Object)this))
            result.setReturnValue(null);
    }
}
