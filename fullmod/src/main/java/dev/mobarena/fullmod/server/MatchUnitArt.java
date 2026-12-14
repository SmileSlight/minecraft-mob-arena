package dev.mobarena.fullmod.server;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/** Team uniforms and a client-readable marker on each attackable building anchor. */
final class MatchUnitArt {
    private static final String STRUCTURE = "mobarena.object.structure";

    private MatchUnitArt() {}

    static void uniform(Mob mob, int side, boolean heavy, Item hand) {
        int dye = side == 0 ? 0x34a7ff : 0xed4337;
        equip(mob, EquipmentSlot.HEAD, heavy ? (side == 0 ? Items.DIAMOND_HELMET : Items.GOLDEN_HELMET)
                : Items.LEATHER_HELMET, heavy ? 0 : dye);
        equip(mob, EquipmentSlot.CHEST, Items.LEATHER_CHESTPLATE, dye);
        if (heavy) equip(mob, EquipmentSlot.LEGS, Items.IRON_LEGGINGS, 0);
        equip(mob, EquipmentSlot.MAINHAND, hand, 0);
    }

    private static void equip(Mob mob, EquipmentSlot slot, Item item, int dye) {
        ItemStack stack = new ItemStack(item);
        // Team colours must never give one wave a higher physical resistance.
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        if (dye != 0) stack.set(DataComponents.DYED_COLOR, new DyedItemColor(dye));
        mob.setItemSlot(slot, stack);
        mob.setDropChance(slot, 0);
    }

    // Keep the anchor visible to targeting, combat and overhead HP. The client suppresses only
    // its vanilla body, even when the first unit snapshot arrives after the spawn packet.
    static void anchor(Mob mob) {
        Component title = mob.getCustomName();
        if (title != null) mob.setCustomName(anchorTitle(title));
    }

    static Component anchorTitle(Component title) {
        if (title.getContents() instanceof TranslatableContents text && text.getKey().equals(STRUCTURE)) return title;
        return Component.translatableWithFallback(STRUCTURE, "%s", title);
    }
}
