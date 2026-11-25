package dev.mobarena.fullmod.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mobarena.fullmod.client.DefaultCostumes;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
abstract class PlayerCostumeHandMixin {
    @Inject(method = "renderRightHand", at = @At("HEAD"), cancellable = true)
    private void mobarena$rightCostume(PoseStack pose, SubmitNodeCollector collector, int light,
                                        Identifier texture, boolean sleeve, CallbackInfo ci) {
        if (DefaultCostumes.hand(pose, collector, light, HumanoidArm.RIGHT)) ci.cancel();
    }

    @Inject(method = "renderLeftHand", at = @At("HEAD"), cancellable = true)
    private void mobarena$leftCostume(PoseStack pose, SubmitNodeCollector collector, int light,
                                       Identifier texture, boolean sleeve, CallbackInfo ci) {
        if (DefaultCostumes.hand(pose, collector, light, HumanoidArm.LEFT)) ci.cancel();
    }
}
