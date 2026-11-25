package dev.mobarena.fullmod.client.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(RenderPipelines.class)
public interface CombatPipelineAccess {
    @Invoker("register")
    static RenderPipeline mobarena$register(RenderPipeline pipeline) {
        throw new AssertionError("Mixin invoker");
    }
}
