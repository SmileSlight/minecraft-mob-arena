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
    private static final ItemLore LEAGUE_LORE = lore("WASD 移动，停步左键普攻，施法后续打原目标。右键查看英雄。详细面板 M、简版 C 打开背包。",
            "1–4 英雄技能，Q/E 召唤师技能，R/T/F/G/V/B 装备技能。");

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
        if (matchSetting(player, token)) return true;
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
            var room = token == ControlTokens.CAMERA_SIDE ? MatchRooms.room(player) : null;
            boolean matchCamera = room != null && room.active();
            String value = token == ControlTokens.CAMERA_SIDE
                    ? (matchCamera ? List.of("正北", "左侧", "右侧").get(room.viewAngle(player)) : on ? "右侧" : "左侧")
                    : (on ? "已开启" : "已关闭");
            String title = token.label + " · " + value;
            if (model.equals(current.get(DataComponents.ITEM_MODEL))
                    && (!matchCamera || current.getHoverName().getString().equals(title))
                    && (token != ControlTokens.LEAGUE || LEAGUE_LORE.equals(current.get(DataComponents.LORE)))) continue;
            var item = HeroKit.item(model.getPath(), title);
            item.set(DataComponents.LORE, switch (token) {
                case LEAGUE -> LEAGUE_LORE;
                case CAMERA_UNLOCK -> lore("开启后将鼠标靠近屏幕边缘平移镜头。", "对局中左键点击小地图查看战场，按空格返回。");
                case CAMERA_SIDE -> matchCamera ? lore("正北 → 左侧 → 右侧。本局独立设置。", "正北时蓝方在左下，红方在右上。")
                        : lore("左侧与右侧使用固定的俯视方向。", "人物转身与施法时，镜头保留选择的侧向。");
                case DETAILS -> lore("查看英雄属性、金币、装备与召唤师技能。", "对局中按 P 打开商店，H 回城，Z 和 X 放置守卫。");
            });
            player.getInventory().setItem(token.slot, item);
            if (!first && !current.isEmpty() && !token.matches(current)) HeroKit.relocate(player, current);
        }
    }

    private static ItemLore lore(String first, String second) {
        return new ItemLore(List.of(Component.literal("点击切换 · 个人偏好"), Component.literal(first), Component.literal(second)));
    }

    private static boolean matchSetting(ServerPlayer player, ControlTokens token) {
        return (token == ControlTokens.LEAGUE || token == ControlTokens.DETAILS) && MatchParticipant.saved(player);
    }

    static void toggle(ServerPlayer player, ControlTokens token) {
        if (matchSetting(player, token)) return;
        if (player.containerMenu != player.inventoryMenu || !player.inventoryMenu.getCarried().isEmpty()
                || token == ControlTokens.CAMERA_UNLOCK && !leagueControls(player)
                || !token.matches(player.getInventory().getItem(token.slot))) return;
        if (token == ControlTokens.CAMERA_SIDE && MatchParticipant.saved(player)) {
            var room = MatchRooms.room(player);
            if (room != null) room.rotate(player);
            ensure(player);
            player.inventoryMenu.broadcastChanges();
            return;
        }
        boolean on = !enabled(player, token);
        player.setAttached(FLAGS.get(token), on);
        if (token == ControlTokens.LEAGUE) {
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
