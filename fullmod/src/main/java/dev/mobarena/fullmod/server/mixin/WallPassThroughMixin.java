package dev.mobarena.fullmod.server.mixin;

import dev.mobarena.fullmod.server.ArenaFields;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Allows Elder Guardian to pass freely through its own temporary stone_brick_wall (W reef). */
@Mixin(WallBlock.class)
abstract class WallPassThroughMixin {
    @Inject(method = "getCollisionShape", at = @At("HEAD"), cancellable = true)
    private void mobarena$ownWallPassThrough(BlockState state, BlockGetter level, BlockPos pos,
                                             CollisionContext context, CallbackInfoReturnable<VoxelShape> cir) {
        if (!state.is(Blocks.STONE_BRICK_WALL)) return;
        if (!(context instanceof EntityCollisionContext entityContext)) return;
        var entity = entityContext.getEntity();
        if (entity == null) return;
        boolean serverPhase = level instanceof ServerLevel && dev.mobarena.fullmod.server.EngineV2Mechanics.wallPhasing(entity);
        if (serverPhase) {
            cir.setReturnValue(Shapes.empty());
            return;
        }
        boolean pass = level instanceof ServerLevel serverLevel
                ? ArenaFields.ownWallPassThrough(serverLevel, entity, pos)
                : ArenaFields.clientOwnWallPassThrough(entity, pos);
        if (pass) cir.setReturnValue(Shapes.empty());
    }
}
