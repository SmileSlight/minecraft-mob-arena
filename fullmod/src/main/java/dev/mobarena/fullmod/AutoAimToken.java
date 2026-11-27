package dev.mobarena.fullmod;

import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Last cell of the player's 3x9 main storage, above the hotbar. */
public final class AutoAimToken {
    public static final int SLOT = 35;
    public static final String LABEL = "技能自动瞄准";
    public static final Identifier ON = Identifier.fromNamespaceAndPath("mobarena", "controls/auto_aim_on");
    public static final Identifier OFF = Identifier.fromNamespaceAndPath("mobarena", "controls/auto_aim_off");

    private AutoAimToken() {}

    public static boolean matches(ItemStack stack) {
        var model = stack.get(DataComponents.ITEM_MODEL);
        return ON.equals(model) || OFF.equals(model);
    }
}
