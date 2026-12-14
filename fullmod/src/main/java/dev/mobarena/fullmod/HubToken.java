package dev.mobarena.fullmod;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Only the temporary lobby copy of the compass is bound. The practice copy stays portable. */
public enum HubToken {
    SOCIAL(0, "hub_social"),
    BATTLE(1, "match_ticket");

    private static final CustomData BINDING;
    static {
        var tag = new CompoundTag();
        tag.putBoolean("mobarena_hub", true);
        BINDING = CustomData.of(tag);
    }

    public final int slot;
    public final Identifier model;

    HubToken(int slot, String path) {
        this.slot = slot;
        this.model = Identifier.fromNamespaceAndPath("mobarena", path);
    }

    public void bind(ItemStack stack) {
        stack.set(DataComponents.ITEM_MODEL, model);
        stack.set(DataComponents.CUSTOM_DATA, BINDING);
    }

    public static HubToken of(ItemStack stack) {
        if (stack.isEmpty() || !BINDING.equals(stack.get(DataComponents.CUSTOM_DATA))) return null;
        Identifier model = stack.get(DataComponents.ITEM_MODEL);
        return SOCIAL.model.equals(model) ? SOCIAL : BATTLE.model.equals(model) ? BATTLE : null;
    }
}
