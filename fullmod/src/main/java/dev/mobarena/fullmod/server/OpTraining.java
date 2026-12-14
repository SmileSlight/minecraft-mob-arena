package dev.mobarena.fullmod.server;

import com.mojang.serialization.Codec;
import dev.mobarena.fullmod.TrainingTokens;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

public final class OpTraining {
    private static AttachmentType<List<ItemStack>> escrow;
    private static AttachmentType<Boolean> free;
    private static AttachmentType<Boolean> freeResource;

    private OpTraining() {}

    static void register() {
        escrow = AttachmentRegistry.create(HeroKit.id("training_inventory"),
                builder -> builder.persistent(ItemStack.OPTIONAL_CODEC.listOf(2, TrainingTokens.values().length)).copyOnDeath());
        free = AttachmentRegistry.create(HeroKit.id("free_cooldown"),
                builder -> builder.persistent(Codec.BOOL).copyOnDeath());
        freeResource = AttachmentRegistry.create(HeroKit.id("free_resource"),
                builder -> builder.persistent(Codec.BOOL).copyOnDeath());
        UseItemCallback.EVENT.register((player, level, hand) -> {
            var token = TrainingTokens.of(player.getItemInHand(hand));
            if (token == null) return InteractionResult.PASS;
            if (player instanceof ServerPlayer p) use(p, token);
            return InteractionResult.SUCCESS;
        });
    }

    /** Training privileges never grant administrator commands or carry into a match. */
    public static boolean allowed(ServerPlayer p) {
        return !MatchParticipant.saved(p) && (HubTraining.enrolled(p) || HeroKit.op(p));
    }

    static boolean freeCooldown(ServerPlayer p) {
        return allowed(p) && ArenaServer.active(p) && p.getAttachedOrElse(free, false);
    }

    public static boolean freeResource(ServerPlayer p) {
        return allowed(p) && ArenaServer.active(p) && p.getAttachedOrElse(freeResource, false);
    }

    static void restorePreferences(ServerPlayer player, boolean cooldown, boolean resource) {
        if (!allowed(player)) return;
        player.setAttached(free, cooldown);
        player.setAttached(freeResource, resource);
    }

    /** Auto-enable all three OP sandbox toggles (No-CD, Max-Level, Free-Resource) upon hero selection. */
    static void enableAllDefaults(ServerPlayer p) {
        if (!allowed(p)) return;
        p.setAttached(free, true);
        p.setAttached(freeResource, true);
        var profile = HeroProfile.get(p);
        if (profile.level() < profile.maxLevel()) {
            profile.toggleTraining().save(p);
        }
    }

    public static void use(ServerPlayer p, TrainingTokens token) {
        if (!allowed(p) || !p.isAlive() || p.isSpectator() || !ArenaServer.active(p)
                || p.containerMenu != p.inventoryMenu || !p.containerMenu.getCarried().isEmpty()) return;
        if (TrainingTokens.of(p.getInventory().getItem(token.index)) != token) return;
        if (token == TrainingTokens.COOLDOWN) {
            boolean next = !freeCooldown(p);
            if (next) p.setAttached(free, true);
            else p.removeAttached(free);
            ArenaServer.tip(p, next ? "训练 · 主动技能无冷却" : "训练 · 已恢复正常冷却");
        } else if (token == TrainingTokens.RESOURCE) {
            boolean next = !freeResource(p);
            if (next) p.setAttached(freeResource, true);
            else p.removeAttached(freeResource);
            ArenaServer.tip(p, next ? "训练 · 主动资源消耗为0" : "训练 · 已恢复正常资源消耗");
        } else {
            ArenaServer.toggleTrainingLevel(p);
        }
        ensure(p);
        ArenaServer.sync(p);
        p.containerMenu.broadcastChanges();
    }

    static void ensure(ServerPlayer p) {
        if (!allowed(p)) { restore(p); return; }
        var inv = p.getInventory();
        boolean first = !p.hasAttached(escrow);
        int previouslyEscrowed = first ? 0 : p.getAttached(escrow).size();
        if (first) {
            var originals = new ArrayList<ItemStack>(TrainingTokens.values().length);
            for (var token : TrainingTokens.values()) {
                var original = inv.getItem(token.index);
                originals.add(TrainingTokens.of(original) == null ? original.copy() : ItemStack.EMPTY);
            }
            p.setAttached(escrow, List.copyOf(originals));
        } else if (p.getAttached(escrow).size() < TrainingTokens.values().length) {
            // Existing saves escrowed only slots9/10. Capture the newly reserved slot11 before replacing it.
            var originals = new ArrayList<>(p.getAttached(escrow));
            for (var token : TrainingTokens.values()) if (token.ordinal() >= originals.size()) {
                var original = inv.getItem(token.index);
                originals.add(TrainingTokens.of(original) == null ? original.copy() : ItemStack.EMPTY);
            }
            p.setAttached(escrow, List.copyOf(originals));
        }
        for (var token : TrainingTokens.values()) {
            var current = inv.getItem(token.index);
            var profile = HeroProfile.get(p);
            boolean alternate = switch (token) {
                case COOLDOWN -> freeCooldown(p);
                case LEVEL -> profile.level() >= profile.maxLevel();
                case RESOURCE -> freeResource(p);
            };
            String name = switch (token) {
                case COOLDOWN -> alternate ? "冷却沙漏 · 无冷却" : "冷却沙漏 · 正常冷却";
                case LEVEL -> alternate ? "等级刻盘 · 切换到0级" : "等级刻盘 · 切换到满级";
                case RESOURCE -> alternate ? "灵能棱晶 · 无限资源" : "灵能棱晶 · 正常资源";
            };
            var replacement = new ItemStack(Items.PAPER);
            replacement.set(DataComponents.ITEM_MODEL, token.modelId(alternate));
            replacement.set(DataComponents.MAX_STACK_SIZE, 1);
            replacement.set(DataComponents.ITEM_NAME, Component.literal(name).withStyle(ChatFormatting.BOLD,
                    alternate ? ChatFormatting.AQUA : ChatFormatting.GOLD));
            token.mark(replacement);
            String detail = switch (token) {
                case COOLDOWN -> "仅取消主动技能冷却，仍按资源开关结算消耗。";
                case LEVEL -> "保留原养成，退出英雄后恢复。";
                case RESOURCE -> "主动资源消耗为0；生命代价/独立充能仍有效。";
            };
            replacement.set(DataComponents.LORE, new ItemLore(List.of(
                    Component.literal("演武训练 · 在背包中点击切换").withStyle(ChatFormatting.YELLOW),
                    Component.literal(detail).withStyle(ChatFormatting.AQUA),
                    Component.literal(token == TrainingTokens.RESOURCE ? "不改变怒气/热量机制、弹仓或独立层数。" : "仅服务器确认后生效。")
                            .withStyle(ChatFormatting.GRAY),
                    Component.literal("训练场内开放，正式对局禁用。").withStyle(ChatFormatting.DARK_GRAY))));
            if (ItemStack.isSameItemSameComponents(current, replacement) && current.getCount() == 1) continue;
            inv.setItem(token.index, replacement);
            if (!first && token.ordinal() < previouslyEscrowed && !current.isEmpty() && TrainingTokens.of(current) == null)
                HeroKit.relocate(p, current);
        }
    }

    static void restore(ServerPlayer p) {
        var originals = p.getAttached(escrow);
        p.removeAttached(free);
        p.removeAttached(freeResource);
        if (originals == null) return;
        p.removeAttached(escrow);
        var inv = p.getInventory();
        var extras = new ArrayList<ItemStack>();
        for (var token : TrainingTokens.values()) {
            var current = inv.getItem(token.index);
            if (!current.isEmpty() && TrainingTokens.of(current) == null) extras.add(current);
            inv.setItem(token.index, token.ordinal() < originals.size() ? originals.get(token.ordinal()).copy() : ItemStack.EMPTY);
        }
        for (var item : extras) inv.placeItemBackInInventory(item);
    }
}
