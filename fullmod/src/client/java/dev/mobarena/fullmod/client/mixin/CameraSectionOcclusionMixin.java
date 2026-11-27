package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.CameraOcclusion;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** A sealed roof must not discard the lower section before the GPU can draw through its cutaway. */
@Mixin(LevelRenderer.class)
abstract class CameraSectionOcclusionMixin {
    @ModifyArg(method = "cullTerrain", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/renderer/SectionOcclusionGraph;update(ZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/culling/Frustum;Ljava/util/List;Lit/unimi/dsi/fastutil/longs/LongOpenHashSet;)V"), index = 0)
    private boolean mobarena$visibleLowerSections(boolean smartCull) {
        return CameraOcclusion.smartCull(smartCull);
    }
}
