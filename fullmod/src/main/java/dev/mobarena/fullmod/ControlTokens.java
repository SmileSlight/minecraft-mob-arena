package dev.mobarena.fullmod;

import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Retired inventory models. Keep their slots and IDs for restoring pre-layout saves. */
public enum ControlTokens {
    LEAGUE(17, "league", "类英雄联盟控制"),
    CAMERA_UNLOCK(16, "camera_unlock", "俯视镜头解锁"),
    CAMERA_SIDE(15, "camera_side", "俯视镜头侧向"),
    DETAILS(27, "details", "详细战斗界面");

    public final int slot;
    public final String key, label;
    public final Identifier on, off;

    ControlTokens(int slot, String key, String label) {
        this.slot = slot; this.key = key; this.label = label;
        on = Identifier.fromNamespaceAndPath("mobarena", "controls/" + key + "_on");
        off = Identifier.fromNamespaceAndPath("mobarena", "controls/" + key + "_off");
    }

    public boolean matches(ItemStack stack) {
        var model = stack.get(DataComponents.ITEM_MODEL);
        return on.equals(model) || off.equals(model);
    }

    public static ControlTokens of(ItemStack stack) {
        for (var token : values()) if (token.matches(stack)) return token;
        return null;
    }
}
