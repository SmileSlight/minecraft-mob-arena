package dev.mobarena.fullmod.server;

import com.mojang.serialization.Codec;
import dev.mobarena.fullmod.TrainingTokens;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

public final class OpTraining {
    private static AttachmentType<List<ItemStack>> escrow;
    private static AttachmentType<Boolean> free;

    private OpTraining() {}

    static void register() {
        escrow = AttachmentRegistry.create(HeroKit.id("training_inventory"),
                builder -> builder.persistent(ItemStack.OPTIONAL_CODEC.listOf(2, 2)).copyOnDeath());
        free = AttachmentRegistry.create(HeroKit.id("free_cooldown"),
                builder -> builder.persistent(Codec.BOOL).copyOnDeath());
        UseItemCallback.EVENT.register((player, level, hand) -> {
            var token = TrainingTokens.of(player.getItemInHand(hand));
            if (token == null) return InteractionResult.PASS;
            if (player instanceof ServerPlayer p) use(p, token);
            return InteractionResult.SUCCESS;
        });
    }

    static boolean freeCooldown(ServerPlayer p) {
        return HeroKit.op(p) && p.getAttachedOrElse(free, false);
    }

    public static void use(ServerPlayer p, TrainingTokens token) {
        if (!p.isAlive() || p.isSpectator() || !HeroKit.op(p) || !ArenaServer.active(p)) return;
        if (TrainingTokens.of(p.getInventory().getItem(token.index)) != token) return;
        if (token == TrainingTokens.COOLDOWN) {
            boolean next = !freeCooldown(p);
            if (next) p.setAttached(free, true);
            else p.removeAttached(free);
            ArenaServer.tip(p, next ? "训练 · 主动技能无冷却" : "训练 · 已恢复正常冷却");
        } else {
            ArenaServer.toggleTrainingLevel(p);
        }
        ensure(p);
        ArenaServer.sync(p);
        p.containerMenu.broadcastChanges();
    }

    static void ensure(ServerPlayer p) {
        if (!HeroKit.op(p)) { restore(p); return; }
        var inv = p.getInventory();
        boolean first = !p.hasAttached(escrow);
        if (first) {
            var originals = new ArrayList<ItemStack>(2);
            for (var token : TrainingTokens.values()) {
                var original = inv.getItem(token.index);
                originals.add(TrainingTokens.of(original) == null ? original.copy() : ItemStack.EMPTY);
            }
            p.setAttached(escrow, List.copyOf(originals));
        }
        for (var token : TrainingTokens.values()) {
            var current = inv.getItem(token.index);
            var profile = HeroProfile.get(p);
            boolean alternate = token == TrainingTokens.COOLDOWN ? freeCooldown(p) : profile.level() >= profile.maxLevel();
            String model = token.model(alternate);
            if (HeroKit.id(model).equals(current.get(DataComponents.ITEM_MODEL))) continue;
            var replacement = token == TrainingTokens.COOLDOWN
                    ? HeroKit.item(model, alternate ? "冷却沙漏 · 无冷却" : "冷却沙漏 · 正常冷却")
                    : HeroKit.item(model, alternate ? "等级刻盘 · 切换到 0 级" : "等级刻盘 · 切换到满级");
            String detail = token == TrainingTokens.COOLDOWN ? "仅影响主动技能，仍需消耗资源。"
                    : "保留原养成，退出英雄后恢复。";
            replacement.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("训练员 · 在背包内点击切换"),
                    Component.literal(detail))));
            inv.setItem(token.index, replacement);
            if (!first && !current.isEmpty() && TrainingTokens.of(current) == null) HeroKit.relocate(p, current);
        }
    }

    static void restore(ServerPlayer p) {
        var originals = p.getAttached(escrow);
        if (originals == null) return;
        p.removeAttached(free);
        p.removeAttached(escrow);
        var inv = p.getInventory();
        var extras = new ArrayList<ItemStack>();
        for (var token : TrainingTokens.values()) {
            var current = inv.getItem(token.index);
            if (!current.isEmpty() && TrainingTokens.of(current) == null) extras.add(current);
            inv.setItem(token.index, originals.get(token.ordinal()).copy());
        }
        for (var item : extras) inv.placeItemBackInInventory(item);
    }
}
