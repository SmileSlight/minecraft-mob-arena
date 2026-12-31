package dev.mobarena.fullmod.server;

import com.mojang.serialization.Codec;
import dev.mobarena.fullmod.CombatLayoutToken;
import dev.mobarena.fullmod.ControlTokens;
import dev.mobarena.fullmod.MobArena;
import java.util.EnumMap;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/** One owner-only layout preference. Hero switches and match snapshots retain the original slot escrow. */
public final class CombatSettings {
    private static final EnumMap<ControlTokens, AttachmentType<ItemStack>> RETIRED = new EnumMap<>(ControlTokens.class);
    private static AttachmentType<ItemStack> original;
    private CombatSettings() {}

    static void register() {
        for (var token : ControlTokens.values()) {
            RETIRED.put(token, savedSlot("preference_inventory_" + token.key));
            registerLegacyFlag("preference_" + token.key);
        }
        // An older world may still have a real item behind the retired auto-aim switch in slot 35.
        original = savedSlot("auto_aim_inventory");
        registerLegacyFlag("auto_aim");
    }

    private static AttachmentType<ItemStack> savedSlot(String key) {
        return AttachmentRegistry.create(HeroKit.id(key),
                builder -> builder.persistent(ItemStack.OPTIONAL_CODEC).copyOnDeath());
    }

    private static void registerLegacyFlag(String key) {
        AttachmentRegistry.<Boolean>create(HeroKit.id(key), builder -> builder.persistent(Codec.BOOL).copyOnDeath());
    }

    public static boolean classic(ServerPlayer player) {
        return player.getAttachedOrElse(MobArena.CLASSIC_CONTROLS, false);
    }

    static ItemStack layoutItem(boolean classic) {
        var model = classic ? CombatLayoutToken.ON : CombatLayoutToken.OFF;
        var item = HeroKit.item(model.getPath(), CombatLayoutToken.LABEL + (classic ? " · 传统 MOBA" : " · WASD"));
        item.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal(classic ? "右键移动，左键攻击，Shift + 右键查看英雄" : "WASD 移动，左键攻击，右键查看英雄"),
                Component.literal(classic ? "英雄 QWER · 召唤师 DF · 装备 1–6" : "英雄 1–4 · 召唤师 QE · 装备 RTFGVB"),
                Component.literal(classic ? "点击切回 WASD" : "点击切换至传统 MOBA"))));
        return item;
    }

    static void ensure(ServerPlayer player) {
        releaseRetired(player);
        var inv = player.getInventory();
        var current = inv.getItem(CombatLayoutToken.SLOT);
        boolean first = !player.hasAttached(original);
        if (first) player.setAttached(original, CombatLayoutToken.reserved(current) ? ItemStack.EMPTY : current.copy());
        var replacement = layoutItem(classic(player));
        if (ItemStack.matches(current, replacement)) return;
        inv.setItem(CombatLayoutToken.SLOT, replacement);
        if (!first && !current.isEmpty() && !CombatLayoutToken.reserved(current)) HeroKit.relocate(player, current);
    }

    static void toggleLayout(ServerPlayer player) {
        if (player.containerMenu != player.inventoryMenu || !player.inventoryMenu.getCarried().isEmpty()
                || !CombatLayoutToken.matches(player.getInventory().getItem(CombatLayoutToken.SLOT))) return;
        var combat = ArenaServer.combat(player);
        if (combat != null) combat.stop();
        player.setAttached(MobArena.CLASSIC_CONTROLS, !classic(player));
        ensure(player);
        player.inventoryMenu.broadcastChanges();
    }

    /** Restore a retired cell once, without treating ordinary items in those cells as buttons. */
    private static void releaseRetired(ServerPlayer player) {
        var inv = player.getInventory();
        for (var token : ControlTokens.values()) {
            var type = RETIRED.get(token);
            var saved = player.getAttached(type);
            var current = inv.getItem(token.slot);
            boolean button = token.matches(current);
            if (saved == null && !button) continue;
            if (saved != null) player.removeAttached(type);
            if (!button && (saved == null || saved.isEmpty())) continue;
            inv.setItem(token.slot, saved == null ? ItemStack.EMPTY : saved.copy());
            if (!button && !current.isEmpty()) HeroKit.relocate(player, current);
        }
    }

    static void restore(ServerPlayer player) {
        releaseRetired(player);
        var saved = player.getAttached(original);
        var inv = player.getInventory();
        var current = inv.getItem(CombatLayoutToken.SLOT);
        if (saved == null && !CombatLayoutToken.reserved(current)) return;
        player.removeAttached(original);
        inv.setItem(CombatLayoutToken.SLOT, saved == null ? ItemStack.EMPTY : saved.copy());
        if (!current.isEmpty() && !CombatLayoutToken.reserved(current)) inv.placeItemBackInInventory(current);
    }

    /** A match started with an empty inventory. Its slot ownership must end before restoring the outside snapshot. */
    static void discardMatchEscrow(ServerPlayer player) {
        player.removeAttached(original);
        for (var old : RETIRED.values()) player.removeAttached(old);
    }
}
