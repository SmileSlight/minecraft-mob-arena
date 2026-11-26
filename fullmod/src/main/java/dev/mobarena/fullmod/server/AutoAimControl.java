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
        if (model.equals(current.get(DataComponents.ITEM_MODEL))) return;
        var item = HeroKit.item(model.getPath(), on ? "自动瞄准 · 已开启" : "自动瞄准 · 已关闭");
        item.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("点击切换 · 个人偏好"),
                Component.literal("每次普攻出手和技能释放都重新寻找最近的可见敌方玩家，其次怪物。"),
                Component.literal("包含持住右键的循环普攻；找不到可命中目标时使用自己的瞄准。"))));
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
