package dev.mobarena.fullmod.server;

import com.mojang.serialization.Codec;
import dev.mobarena.fullmod.AutoAimToken;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

public final class AutoAimControl {
    private static final Component ON_NAME = Component.literal(AutoAimToken.LABEL + " · 已开启");
    private static final Component OFF_NAME = Component.literal(AutoAimToken.LABEL + " · 已关闭");
    private static final ItemLore LORE = new ItemLore(List.of(Component.literal("点击切换 · 个人偏好"),
            Component.literal("轻点进攻技能键时，优先瞄准最近的可见敌方玩家，其次怪物。"),
            Component.literal("按住技能键可预览范围，松开时按鼠标方向施放。")));
    private static AttachmentType<Boolean> enabled;
    private static AttachmentType<ItemStack> original;

    private AutoAimControl() {}

    static void register() {
        enabled = AttachmentRegistry.create(HeroKit.id("auto_aim"),
                builder -> builder.persistent(Codec.BOOL).copyOnDeath());
        original = AttachmentRegistry.create(HeroKit.id("auto_aim_inventory"),
                builder -> builder.persistent(ItemStack.OPTIONAL_CODEC).copyOnDeath());
    }

    public static boolean enabled(ServerPlayer player) {
        return enabled != null && player.getAttachedOrElse(enabled, false);
    }

    static void ensure(ServerPlayer player) {
        var inventory = player.getInventory();
        var current = inventory.getItem(AutoAimToken.SLOT);
        boolean first = !player.hasAttached(original);
        if (first) player.setAttached(original, AutoAimToken.matches(current) ? ItemStack.EMPTY : current.copy());

        boolean on = enabled(player);
        var model = on ? AutoAimToken.ON : AutoAimToken.OFF;
        var name = on ? ON_NAME : OFF_NAME;
        if (model.equals(current.get(DataComponents.ITEM_MODEL)) && name.equals(current.get(DataComponents.ITEM_NAME))
                && LORE.equals(current.get(DataComponents.LORE))) return;
        var item = HeroKit.item(model.getPath(), name.getString());
        item.set(DataComponents.LORE, LORE);
        inventory.setItem(AutoAimToken.SLOT, item);
        if (!first && !current.isEmpty() && !AutoAimToken.matches(current)) HeroKit.relocate(player, current);
    }

    static void toggle(ServerPlayer player) {
        if (player.containerMenu != player.inventoryMenu || !player.inventoryMenu.getCarried().isEmpty()
                || !AutoAimToken.matches(player.getInventory().getItem(AutoAimToken.SLOT))) return;
        if (player.getAttachedOrElse(enabled, false)) player.removeAttached(enabled);
        else player.setAttached(enabled, true);
        ensure(player);
        player.inventoryMenu.broadcastChanges();
    }

    static void restore(ServerPlayer player) {
        var saved = player.getAttached(original);
        if (saved == null) return;
        var inventory = player.getInventory();
        var current = inventory.getItem(AutoAimToken.SLOT);
        inventory.setItem(AutoAimToken.SLOT, saved.copy());
        player.removeAttached(original);
        if (!current.isEmpty() && !AutoAimToken.matches(current)) inventory.placeItemBackInInventory(current);
    }
}
