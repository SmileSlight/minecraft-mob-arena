package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.HubToken;
import java.util.List;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/** Temporary hotbar, owned exclusively by a free-roaming hub visitor. */
public final class HubItems {
    private static final int MINT = 0x74F0D3, GOLD = 0xF7CE80, INK = 0xD4E4EF, MUTED = 0x8CA5BB;
    private static final ItemStack SOCIAL = token(HubToken.SOCIAL, "星缘徽章", "社交", MINT, List.of(
            text("好友名册   ·   好友申请", MUTED),
            Component.empty(),
            hint("右键", "查看好友与申请", MINT),
            hint("左键", "瞄准玩家发送好友申请", MINT),
            hint("空挥", "打开社交界面选择玩家", MINT),
            hint("潜行 + 右键", "打开主菜单", GOLD)));
    private static final ItemStack BATTLE = token(HubToken.BATTLE, "对战罗盘", "5 对 5", GOLD, List.of(
            text("裂晶峡谷   ·   三路推塔", MUTED),
            text("春日深渊   ·   单路大乱斗", MUTED),
            Component.empty(),
            hint("左键 / 右键", "进入对战大厅", GOLD),
            hint("潜行 + 右键", "配置符文页和默认搭配", GOLD),
            hint("组队", "队长选择房间，整队加入同一阵营", MINT),
            hint("禁选", "禁用英雄，锁定出战角色", MINT)));

    private HubItems() {}

    private static MutableComponent text(String message, int color) {
        return Component.literal(message).withStyle(s -> s.withColor(color).withItalic(false));
    }

    private static Component hint(String key, String action, int color) {
        return text(key, color).append(text("   " + action, INK));
    }

    private static ItemStack token(HubToken kind, String title, String group, int accent, List<Component> lore) {
        ItemStack item = HeroKit.item(kind.model.getPath(), title);
        kind.bind(item);
        item.set(DataComponents.ITEM_NAME, text(title, accent).withStyle(s -> s.withBold(true))
                .append(text("   ·   " + group, INK).withStyle(s -> s.withBold(false))));
        item.set(DataComponents.LORE, new ItemLore(lore));
        return item;
    }

    static void register() {
        // A modded client consumes the original click. These callbacks cover vanilla packets
        // and must run before the portable compass callback in MatchRooms.
        UseItemCallback.EVENT.register((player, level, hand) -> use(player, hand));
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> use(player, hand));
        UseEntityCallback.EVENT.register((player, level, hand, target, hit) -> use(player, hand));
        AttackEntityCallback.EVENT.register((player, level, hand, target, hit) -> {
            if (!(player instanceof ServerPlayer p) || !locked(p)) return InteractionResult.PASS;
            var token = HubToken.of(p.getItemInHand(hand));
            if (token == HubToken.SOCIAL && target instanceof ServerPlayer other && other != p
                    && locked(other) && !other.isInvisibleTo(p) && p.hasLineOfSight(other)) {
                HubServer.addFriend(p, other);
            } else if (token != null) {
                HubServer.open(p, token == HubToken.BATTLE ? "battle" : "social");
            }
            return InteractionResult.FAIL;
        });
        // HubServer.allowDamage protects visitors. Also suppress any lingering outgoing hit.
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((target, source, amount) ->
                !(source.getEntity() instanceof ServerPlayer attacker && locked(attacker)));
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof ItemEntity item && HubToken.of(item.getItem()) != null) item.discard();
        });
    }

    private static InteractionResult use(Player player, InteractionHand hand) {
        if (!(player instanceof ServerPlayer p)) return InteractionResult.PASS;
        var token = HubToken.of(p.getItemInHand(hand));
        if (token == null) return InteractionResult.PASS;
        if (!locked(p) || hand != InteractionHand.MAIN_HAND) return InteractionResult.FAIL;
        boolean shortcut = p.isShiftKeyDown();
        if (token == HubToken.BATTLE) HubServer.open(p, shortcut ? "runes" : "battle");
        else HubServer.open(p, shortcut ? "menu" : "social");
        return InteractionResult.SUCCESS;
    }

    public static boolean locked(ServerPlayer player) {
        return HubServer.free(player);
    }

    /** HubProfile has already saved the practice bag. Never clear a live or restored bag. */
    static void ensure(ServerPlayer player) {
        if (!locked(player)) return;
        var inventory = player.getInventory();
        boolean changed = false;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var wanted = slot == HubToken.SOCIAL.slot ? SOCIAL
                    : slot == HubToken.BATTLE.slot ? BATTLE : ItemStack.EMPTY;
            if (ItemStack.matches(inventory.getItem(slot), wanted)) continue;
            inventory.setItem(slot, wanted.copy());
            changed = true;
        }
        if (HubToken.of(player.containerMenu.getCarried()) != null) {
            player.containerMenu.setCarried(ItemStack.EMPTY);
            changed = true;
        }
        if (changed) {
            inventory.setChanged();
            player.containerMenu.broadcastChanges();
        }
    }
}
