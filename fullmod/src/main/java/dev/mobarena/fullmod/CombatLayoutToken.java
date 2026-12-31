package dev.mobarena.fullmod;

import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Last cell of the player's 3x9 main storage, above the hotbar. */
public final class CombatLayoutToken {
    public static final int SLOT = 35;
    public static final String LABEL = "操作方式";
    public static final Identifier ON = Identifier.fromNamespaceAndPath("mobarena", "controls/layout_on");
    public static final Identifier OFF = Identifier.fromNamespaceAndPath("mobarena", "controls/layout_off");

    private CombatLayoutToken() {}

    // The old auto-aim item owned the same cell. Never save or return it as player loot.
    public static boolean reserved(ItemStack stack) {
        var model = stack.get(DataComponents.ITEM_MODEL);
        return matches(stack) || model != null && model.getNamespace().equals("mobarena")
                && (model.getPath().equals("controls/auto_aim_on") || model.getPath().equals("controls/auto_aim_off"));
    }

    public static boolean matches(ItemStack stack) {
        var model = stack.get(DataComponents.ITEM_MODEL);
        return ON.equals(model) || OFF.equals(model);
    }
}
