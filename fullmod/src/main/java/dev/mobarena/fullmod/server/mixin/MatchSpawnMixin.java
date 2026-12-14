package dev.mobarena.fullmod.server.mixin;

import dev.mobarena.fullmod.server.MatchTerrain;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Reject vanilla spawn candidates before creation, independently from match units and summons. */
@Mixin(NaturalSpawner.class)
abstract class MatchSpawnMixin {
    @Inject(method = "isRightDistanceToPlayerAndSpawnPoint", at = @At("HEAD"), cancellable = true)
    private static void mobarena$noAmbientPacks(ServerLevel world, ChunkAccess chunk,
                                                BlockPos.MutableBlockPos pos, double distance,
                                                CallbackInfoReturnable<Boolean> cir) {
        if (MatchTerrain.protectedAt(world, pos)) cir.setReturnValue(false);
    }

    // Patrol, phantom and wandering-trader spawners check the candidate cell outside the pack loop.
    @Inject(method = "isValidEmptySpawnBlock", at = @At("HEAD"), cancellable = true)
    private static void mobarena$noWanderingSpawns(BlockGetter view, BlockPos pos, BlockState state,
                                                   FluidState fluid, EntityType<?> type,
                                                   CallbackInfoReturnable<Boolean> cir) {
        if (view instanceof ServerLevel world && MatchTerrain.protectedAt(world, pos))
            cir.setReturnValue(false);
    }
}
