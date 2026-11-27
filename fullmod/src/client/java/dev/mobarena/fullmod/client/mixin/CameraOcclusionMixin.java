package dev.mobarena.fullmod.client.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderPass;
import dev.mobarena.fullmod.client.CameraOcclusion;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Only the existing terrain draw receives the roof mask; meshes and vanilla resource names stay intact. */
@Mixin(ChunkSectionsToRender.class)
abstract class CameraOcclusionMixin {
    @Redirect(method = "renderGroup", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderPass;setPipeline(Lcom/mojang/blaze3d/pipeline/RenderPipeline;)V"))
    private void mobarena$localRoofPipeline(RenderPass pass, RenderPipeline pipeline) {
        CameraOcclusion.bind(pass, pipeline);
    }
}
