package dev.mobarena.fullmod;

import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** The two fixed slots are inventory indices, immediately after the nine-slot hotbar. */
public enum TrainingTokens {
    COOLDOWN(9, Wire.TEST_COOLDOWN, "cooldown_normal", "cooldown_free"),
    LEVEL(10, Wire.TEST_LEVEL, "level_max", "level_zero");

    public final int index;
    public final int action;
    private final List<String> models;

    TrainingTokens(int index, int action, String first, String second) {
        this.index = index;
        this.action = action;
        this.models = List.of("training/" + first, "training/" + second);
    }

    public String model(boolean alternate) { return models.get(alternate ? 1 : 0); }

    public static TrainingTokens of(ItemStack stack) {
        Identifier id = stack.get(DataComponents.ITEM_MODEL);
        if (id == null || !id.getNamespace().equals("mobarena")) return null;
        for (var token : values()) if (token.models.contains(id.getPath())) return token;
        return null;
    }
}
