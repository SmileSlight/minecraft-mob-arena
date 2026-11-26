package dev.mobarena.fullmod.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mobarena.fullmod.client.ClientHover;
import dev.mobarena.fullmod.client.ClientMotion;
import dev.mobarena.fullmod.client.HeroAppearance;
import dev.mobarena.fullmod.client.PlayerActions;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
abstract class PlayerActionRootMixin {
    @Inject(method = "setupRotations(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V", at = @At("HEAD"))
    private void mobarena$predictionOffset(AvatarRenderState state, PoseStack pose, float yaw, float scale, CallbackInfo ci) {
        if (HeroAppearance.inventoryState(state)) return;
        var offset = ClientMotion.visualOffset(state.id);
        pose.translate(offset.x, offset.y + ClientHover.offset(state.id), offset.z);
    }

    @Inject(method = "setupRotations(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V", at = @At("TAIL"))
    private void mobarena$wholeBodyPose(AvatarRenderState state, PoseStack pose, float yaw, float scale, CallbackInfo ci) {
        PlayerActions.root(state, pose);
    }
}
