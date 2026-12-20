package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.BowCycle;
import dev.mobarena.fullmod.client.SkeletonClient;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.PlayerActions;
import net.minecraft.client.Minecraft;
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

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void mobarena$bowPose(HumanoidRenderState state, CallbackInfo ci) {
        String model = SkeletonClient.model(state.getMainHandItemStack());
        if (!(state instanceof AvatarRenderState avatar) || !ClientRoster.basic(model)) return;
        if (PlayerActions.active(avatar.id)) return;
        var shot = BowCycle.pose(avatar.id, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
        boolean right = state.mainArm == HumanoidArm.RIGHT;
        ModelPart bow = right ? rightArm : leftArm;
        float side = right ? 1 : -1;
        String hero = ClientRoster.heroOfModel(model);
        if (shot.frame() < 0) {
            if (hero.equals("skeleton") && !state.isUsingItem && !state.isFallFlying
                    && state.swimAmount == 0 && !state.isPassenger) {
                // Lift the palm and hold the bow clear of the costume while walking.
                bow.xRot = -.44F;
                bow.yRot = 0;
                bow.zRot = side * .19F;
            }
            return;
        }
        ModelPart string = right ? leftArm : rightArm;
        float amount = shot.raise();
        if (!ClientRoster.bow(hero)) {
            bow.xRot += amount * (head.xRot - (ClientRoster.ranged(hero, avatar.id) ? 1.35F : .95F) - bow.xRot);
            bow.yRot += amount * (head.yRot - side * .12F - bow.yRot);
            bow.zRot += side * .12F * amount;
            return;
        }
        bow.xRot += amount * (head.xRot - 1.55F - .14F * shot.recoil() - bow.xRot);
        bow.yRot += amount * (head.yRot - side * 0.12F - bow.yRot);
        string.xRot += amount * (head.xRot - 1.42F - .12F * shot.draw() - string.xRot);
        string.yRot += amount * (head.yRot + side * (.90F - .47F * shot.draw()) - string.yRot);
        string.z += 2.2F * shot.draw() * amount;
    }
}
