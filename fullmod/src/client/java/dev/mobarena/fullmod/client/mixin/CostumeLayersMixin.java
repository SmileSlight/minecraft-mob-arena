package dev.mobarena.fullmod.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mobarena.fullmod.client.HeroAppearance;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.layers.Deadmau5EarsLayer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ParrotOnShoulderLayer;
import net.minecraft.client.renderer.entity.layers.SpinAttackEffectLayer;
import net.minecraft.client.renderer.entity.layers.StuckInBodyLayer;
import net.minecraft.client.renderer.entity.layers.WingsLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({HumanoidArmorLayer.class, WingsLayer.class, CapeLayer.class, CustomHeadLayer.class,
        ParrotOnShoulderLayer.class, Deadmau5EarsLayer.class, SpinAttackEffectLayer.class, StuckInBodyLayer.class})
abstract class CostumeLayersMixin {
    @Inject(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/EntityRenderState;FF)V",
            at = @At("HEAD"), cancellable = true)
    private void mobarena$hidePlayerLayers(PoseStack pose, SubmitNodeCollector collector, int light,
                                         EntityRenderState state, float yaw, float pitch, CallbackInfo ci) {
        if (state instanceof AvatarRenderState avatar && (HeroAppearance.disguised(avatar) || HeroAppearance.concealed(avatar)))
            ci.cancel();
    }
}
