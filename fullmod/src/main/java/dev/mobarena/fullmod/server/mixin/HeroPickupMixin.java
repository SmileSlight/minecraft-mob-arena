package dev.mobarena.fullmod.server.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.mobarena.fullmod.server.ArenaServer;
import dev.mobarena.fullmod.server.HubItems;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
abstract class HeroPickupMixin {
    @Unique private static final TagKey<Item> mobarena$heroPickups = TagKey.create(Registries.ITEM,
            Identifier.fromNamespaceAndPath("mobarena", "hero_pickups"));

    @WrapWithCondition(method = "touch", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;playerTouch(Lnet/minecraft/world/entity/player/Player;)V"))
    private boolean mobarena$allowPickup(Entity entity, Player player) {
        if (!(player instanceof ServerPlayer recipient)) return true;
        ItemStack stack;
        if (entity instanceof ItemEntity drop) stack = drop.getItem();
        else if (entity instanceof AbstractArrow arrow) stack = arrow.getPickupItemStackOrigin();
        else return true;
        return !HubItems.locked(recipient) && (stack.is(mobarena$heroPickups) || !ArenaServer.active(recipient));
    }
}
