package dev.mobarena.fullmod.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mobarena.fullmod.client.SkeletonClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
abstract class BowHandMixin {
    @Inject(method = "swingArm", at = @At("HEAD"), cancellable = true)
    private void mobarena$release(float progress, PoseStack pose, int side, HumanoidArm arm, CallbackInfo ci) {
        var player = Minecraft.getInstance().player;
        if (player == null || arm != player.getMainArm() || !SkeletonClient.model(player.getMainHandItem()).equals("basic")) return;
        // The string kicks the bow forward quickly, then the hand settles back onto the aim line.
        float recoil = (float)(Math.sin(progress * Math.PI) * Math.exp(-progress * 2.4));
        pose.translate(side * -0.035F * recoil, 0.06F * recoil, -0.28F * recoil);
        pose.mulPose(Axis.XP.rotationDegrees(-13.0F * recoil));
        pose.mulPose(Axis.ZP.rotationDegrees(side * 6.0F * recoil));
        ci.cancel();
    }
}
