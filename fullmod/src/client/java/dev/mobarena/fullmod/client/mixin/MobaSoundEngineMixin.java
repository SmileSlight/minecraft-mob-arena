package dev.mobarena.fullmod.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.mobarena.fullmod.client.MobaCamera;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SoundEngine.class)
public abstract class MobaSoundEngineMixin {
    // The overhead lens can be 24 blocks away. Keep its stereo axes, but listen at
    // the hero, including while panning. Never move the actual camera or emitter.
    @ModifyExpressionValue(method = "updateSource", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Camera;position()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 mobarena$listenAtHero(Vec3 original, Camera camera) {
        if (!MobaCamera.active() || !camera.isDetached()) return original;
        var client = Minecraft.getInstance();
        if (client.player == null || camera.entity() != client.player || client.level != client.player.level())
            return original;
        return client.player.getEyePosition(camera.getPartialTickTime());
    }
}
