package dev.mobarena.fullmod;

import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Fixed personal-inventory switches, immediately after the nine-slot hotbar. */
public enum TrainingTokens {
    COOLDOWN(9, Wire.TEST_COOLDOWN, "cooldown_normal", "cooldown_free"),
    LEVEL(10, Wire.TEST_LEVEL, "level_max", "level_zero"),
    RESOURCE(11, Wire.TEST_RESOURCE, "minecraft:lapis_lazuli", "minecraft:diamond");

    public final int index;
    public final int action;
    private final List<String> models;

    TrainingTokens(int index, int action, String first, String second) {
        this.index = index;
        this.action = action;
        this.models = List.of(first.contains(":") ? first : "training/" + first,
                second.contains(":") ? second : "training/" + second);
    }

    public String model(boolean alternate) { return models.get(alternate ? 1 : 0); }
    public Identifier modelId(boolean alternate) {
        String model = model(alternate);
        return model.contains(":") ? Identifier.parse(model) : Identifier.fromNamespaceAndPath("mobarena", model);
    }

    /** Client presentation only. The server checks the player's saved training session. */
    public static void markCourtExit(ItemStack exit) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("mobarena_court_exit", true);
        exit.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    public static boolean courtExit(ItemStack item) {
        var data = item.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().getBooleanOr("mobarena_court_exit", false);
    }

    public void mark(ItemStack stack) {
        if (this != RESOURCE) return;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = data == null ? new CompoundTag() : data.copyTag();
        tag.putString("mobarena_training", "resource");
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    public static TrainingTokens of(ItemStack stack) {
        Identifier id = stack.get(DataComponents.ITEM_MODEL);
        if (id == null) return null;
        for (var token : values()) {
            if (!id.equals(token.modelId(false)) && !id.equals(token.modelId(true))) continue;
            if (token == RESOURCE) {
                var data = stack.get(DataComponents.CUSTOM_DATA);
                if (data == null || !data.copyTag().getStringOr("mobarena_training", "").equals("resource")) continue;
            }
            return token;
        }
        return null;
    }
}
