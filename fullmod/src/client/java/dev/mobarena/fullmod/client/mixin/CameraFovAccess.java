package dev.mobarena.fullmod.client.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(GameRenderer.class)
public interface CameraFovAccess {
    @Invoker("getFov")
    float mobarena$fov(Camera camera, float partialTick, boolean useSettings);
}
