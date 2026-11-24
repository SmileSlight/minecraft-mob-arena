package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.SkeletonClient;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
abstract class BowPoseMixin {
    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;
    @Shadow @Final public ModelPart head;

    @Inject(method = "setupAttackAnimation", at = @At("HEAD"), cancellable = true)
    private void mobarena$bowPose(HumanoidRenderState state, CallbackInfo ci) {
        if (!(state instanceof AvatarRenderState) || state.attackTime <= 0
                || !SkeletonClient.model(state.getMainHandItemStack()).equals("basic")) return;
        boolean right = state.mainArm == HumanoidArm.RIGHT;
        ModelPart bow = right ? rightArm : leftArm;
        ModelPart string = right ? leftArm : rightArm;
        float amount = (float)Math.sin(Math.PI * state.attackTime);
        float side = right ? 1 : -1;
        bow.xRot += amount * (head.xRot - 1.48F - bow.xRot);
        bow.yRot += amount * (head.yRot - side * 0.12F - bow.yRot);
        string.xRot += amount * (head.xRot - 1.37F - string.xRot);
        string.yRot += amount * (head.yRot + side * (0.65F - 0.25F * state.attackTime) - string.yRot);
        ci.cancel();
    }
}
