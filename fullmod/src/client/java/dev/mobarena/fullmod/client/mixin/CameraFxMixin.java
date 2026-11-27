package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.ClientMotion;
import dev.mobarena.fullmod.client.CameraOcclusion;
import dev.mobarena.fullmod.client.MobaCamera;
import dev.mobarena.fullmod.visual.CameraImpact;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraFxMixin {
    @Shadow public abstract Entity entity();
    @Shadow public abstract Vec3 position();
    @Shadow protected abstract void setPosition(Vec3 position);
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Shadow protected abstract void move(float forward, float up, float left);

    @Inject(method = "setup", at = @At("TAIL"))
    private void mobarena$visualCamera(Level world, Entity entity, boolean detached, boolean mirrored,
                                       float partialTick, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (MobaCamera.active() && detached && entity == client.player && world == client.level) {
            Vec3 pivot = MobaCamera.pivot(client, partialTick);
            setPosition(pivot);
            setRotation(MobaCamera.yaw(), MobaCamera.pitch());
            move(-MobaCamera.distance(), 0, 0);
            Vec3 impact = client.screen == null && client.getOverlay() == null && client.player != null
                    && client.player.isAlive() && !client.player.isSpectator() ? CameraImpact.offset() : Vec3.ZERO;
            setPosition(CameraOcclusion.resolve(client, pivot, position().add(impact), partialTick));
            return;
        }
        if (world != client.level || entity != client.player || client.player == null || !client.player.isAlive()
                || client.player.isSpectator() || client.screen != null || client.getOverlay() != null) return;
        Vec3 offset = ClientMotion.cameraOffset().add(CameraImpact.offset());
        if (offset.lengthSqr() > 0) setPosition(position().add(offset));
    }
}
