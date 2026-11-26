package dev.mobarena.fullmod.server;

import com.mojang.serialization.Codec;
import dev.mobarena.fullmod.ControlTokens;
import java.util.EnumMap;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/** Persistent preferences and independent escrow, without changing the nine-cell hero save format. */
public final class CombatSettings {
    private static final EnumMap<ControlTokens, AttachmentType<Boolean>> FLAGS = new EnumMap<>(ControlTokens.class);
    private static final EnumMap<ControlTokens, AttachmentType<ItemStack>> SAVED = new EnumMap<>(ControlTokens.class);

    private CombatSettings() {}

    static void register() {
        for (var token : ControlTokens.values()) {
            FLAGS.put(token, AttachmentRegistry.create(HeroKit.id("preference_" + token.key),
                    builder -> builder.persistent(Codec.BOOL).copyOnDeath()));
            SAVED.put(token, AttachmentRegistry.create(HeroKit.id("preference_inventory_" + token.key),
                    builder -> builder.persistent(ItemStack.OPTIONAL_CODEC).copyOnDeath()));
        }
    }

    public static boolean enabled(ServerPlayer player, ControlTokens token) {
        var type = FLAGS.get(token);
        return type != null && player.getAttachedOrElse(type, false);
    }

    public static boolean leagueControls(ServerPlayer player) { return enabled(player, ControlTokens.LEAGUE); }

    public static boolean ownsSlot(ServerPlayer player, int slot) {
        for (var token : ControlTokens.values()) if (token.slot == slot)
            return token != ControlTokens.CAMERA_UNLOCK || leagueControls(player);
        return false;
    }

    static void ensure(ServerPlayer player) {
        for (var token : ControlTokens.values()) {
            if (token == ControlTokens.CAMERA_UNLOCK && !leagueControls(player)) { restore(player, token); continue; }
            var current = player.getInventory().getItem(token.slot);
            var original = SAVED.get(token);
            boolean first = !player.hasAttached(original);
            if (first) player.setAttached(original, token.matches(current) ? ItemStack.EMPTY : current.copy());
            boolean on = enabled(player, token);
            var model = on ? token.on : token.off;
            if (model.equals(current.get(DataComponents.ITEM_MODEL))) continue;
            var item = HeroKit.item(model.getPath(), token.label + (on ? " · 已开启" : " · 已关闭"));
            var description = switch (token) {
                case LEAGUE -> List.of("默认关闭；点击地面攻击移动，点击敌人追近并循环普攻。", "开启后禁用 WASD；QWER 即施法，C 打开背包。");
                case CAMERA_UNLOCK -> List.of("仅类英雄联盟控制下可用，默认关闭。", "开启后鼠标靠近屏幕边缘平移镜头，始终限制在已加载区域。");
                case DETAILS -> List.of("默认关闭；开启额外的属性、金币、装备与召唤师技能面板。", "金币、装备和召唤师技能当前为平台接口，不凭图标授予能力。");
            };
            var lore = new java.util.ArrayList<Component>();
            lore.add(Component.literal("点击切换 · 个人偏好"));
            for (var line : description) lore.add(Component.literal(line));
            item.set(DataComponents.LORE, new ItemLore(lore));
            player.getInventory().setItem(token.slot, item);
            if (!first && !current.isEmpty() && !token.matches(current)) HeroKit.relocate(player, current);
        }
    }

    static void toggle(ServerPlayer player, ControlTokens token) {
        if (player.containerMenu != player.inventoryMenu || !player.inventoryMenu.getCarried().isEmpty()
                || token == ControlTokens.CAMERA_UNLOCK && !leagueControls(player)
                || !token.matches(player.getInventory().getItem(token.slot))) return;
        boolean on = !enabled(player, token);
        player.setAttached(FLAGS.get(token), on);
        if (token == ControlTokens.LEAGUE) {
            ServerNavigation.cancel(player);
            var combat = ArenaServer.combat(player); if (combat != null) combat.stop();
            if (!on) player.setAttached(FLAGS.get(ControlTokens.CAMERA_UNLOCK), false);
        }
        ensure(player);
        player.inventoryMenu.broadcastChanges();
    }

    static void restore(ServerPlayer player) {
        for (var token : ControlTokens.values()) restore(player, token);
    }

    private static void restore(ServerPlayer player, ControlTokens token) {
        var original = SAVED.get(token);
        var saved = player.getAttached(original);
        if (saved == null) return;
        var current = player.getInventory().getItem(token.slot);
        player.getInventory().setItem(token.slot, saved.copy());
        player.removeAttached(original);
        if (!current.isEmpty() && !token.matches(current)) player.getInventory().placeItemBackInInventory(current);
    }
}
