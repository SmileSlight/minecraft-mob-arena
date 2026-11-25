package dev.mobarena.fullmod.movement;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.TridentItem;

/** Disarm blocks offensive item use, not eating, potions, defensive shields or old projectiles. */
public final class NativeAttackItems {
    private static final TagKey<Item> EXTRA = TagKey.create(Registries.ITEM,
            Identifier.fromNamespaceAndPath("mobarena", "offensive_use"));
    private NativeAttackItems() {}

    public static boolean offensive(ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem() instanceof ProjectileWeaponItem || stack.getItem() instanceof TridentItem
                || stack.has(DataComponents.KINETIC_WEAPON) || stack.has(DataComponents.PIERCING_WEAPON) || stack.is(EXTRA));
    }
}
