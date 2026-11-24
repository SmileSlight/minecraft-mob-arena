package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.SkeletonClient;
import dev.mobarena.fullmod.client.BowCycle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ItemModelResolver.class)
abstract class BowModelMixin {
    @Unique private static final Identifier mobarena$basic = Identifier.fromNamespaceAndPath("mobarena", "basic");
    @Unique private static final Identifier mobarena$charged = Identifier.fromNamespaceAndPath("mobarena", "bow/charged");
    @Unique private static final Identifier[][] mobarena$frames = mobarena$makeFrames();

    @Unique private static Identifier[][] mobarena$makeFrames() {
        Identifier[][] result = new Identifier[2][6];
        for (int i = 0; i < 6; i++) {
            result[0][i] = Identifier.fromNamespaceAndPath("mobarena", "bow/attack_" + i);
            result[1][i] = Identifier.fromNamespaceAndPath("mobarena", "bow/charged_attack_" + i);
        }
        return result;
    }

    @ModifyVariable(method = "appendItemLayers", at = @At("STORE"), ordinal = 0)
    private Identifier mobarena$model(Identifier model, ItemStackRenderState state, ItemStack stack,
                                     ItemDisplayContext display, Level level, ItemOwner owner, int seed) {
        if (!mobarena$basic.equals(model) || owner == null) return model;
        LivingEntity living = owner.asLivingEntity();
        if (living == null) return model;
        boolean charged = SkeletonClient.charged(living.getId());
        if (display.firstPerson() || display == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                || display == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND) {
            int frame = BowCycle.pose(living.getId(), Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false)).frame();
            if (frame >= 0) return mobarena$frames[charged ? 1 : 0][frame];
        }
        return charged ? mobarena$charged : model;
    }
}
