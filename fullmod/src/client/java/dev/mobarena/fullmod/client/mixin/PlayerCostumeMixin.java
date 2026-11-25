package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.HeroAppearance;
import dev.mobarena.fullmod.client.PlayerActions;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
abstract class PlayerCostumeMixin {
    @Unique private boolean[] mobarena$visibility;
    @Unique private PartPose[] mobarena$poses;

    @Unique private ModelPart[] mobarena$parts() {
        PlayerModel model = (PlayerModel)(Object)this;
        return new ModelPart[] {model.head, model.hat, model.body, model.leftArm, model.rightArm,
                model.leftLeg, model.rightLeg, model.jacket, model.leftSleeve, model.rightSleeve,
                model.leftPants, model.rightPants};
    }

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("HEAD"))
    private void mobarena$restoreVisibility(AvatarRenderState state, CallbackInfo ci) {
        ModelPart[] parts = mobarena$parts();
        // Restore before PlayerModel applies this avatar's spectator and skin-layer flags.
        for (int i = 0; i < parts.length; i++) {
            if (mobarena$visibility != null) parts[i].visible = mobarena$visibility[i];
            if (mobarena$poses != null) parts[i].loadPose(mobarena$poses[i]);
        }
        mobarena$visibility = null;
        mobarena$poses = null;
    }

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
    private void mobarena$hideHumanoid(AvatarRenderState state, CallbackInfo ci) {
        ModelPart[] parts = mobarena$parts();
        mobarena$poses = new PartPose[parts.length];
        for (int i = 0; i < parts.length; i++) mobarena$poses[i] = parts[i].storePose();
        PlayerActions.apply((PlayerModel)(Object)this, state);
        if (!HeroAppearance.disguised(state)) return;
        mobarena$visibility = new boolean[parts.length];
        for (int i = 0; i < parts.length; i++) {
            mobarena$visibility[i] = parts[i].visible;
            parts[i].visible = false;
        }
    }
}
