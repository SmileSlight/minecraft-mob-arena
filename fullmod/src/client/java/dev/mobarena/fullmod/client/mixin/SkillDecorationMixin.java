package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.SkillBadges;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiGraphics.class)
abstract class SkillDecorationMixin {
    @Inject(method = "renderItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V", at = @At("TAIL"))
    private void showSkillState(Font font, ItemStack stack, int x, int y, String count, CallbackInfo ci) {
        SkillBadges.inventory((GuiGraphics)(Object)this, stack, x, y);
    }
}
