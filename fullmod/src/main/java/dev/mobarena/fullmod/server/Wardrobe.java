package dev.mobarena.fullmod.server;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;

import java.util.List;

/** Decorative equipment with a separate, persistent four-slot escrow. */
public final class Wardrobe {
    private record Part(EquipmentSlot slot, String model, String name) {
        ItemStack make() {
            var item = HeroKit.item(model,name);
            item.set(DataComponents.EQUIPPABLE,Equippable.builder(slot).setAsset(ASSET)
                    .setSwappable(false).setDamageOnHurt(false).setDispensable(false).build());
            return item;
        }
    }
    private static final ResourceKey<EquipmentAsset> ASSET =
            ResourceKey.create(EquipmentAssets.ROOT_ID,HeroKit.id("marrow_ranger"));
    // Save order belongs to the attachment format.
    private static final List<Part> PARTS = List.of(
            new Part(EquipmentSlot.HEAD,"costume/cowl","猎骸 · 颅面"),
            new Part(EquipmentSlot.CHEST,"costume/harness","猎骸 · 肋甲"),
            new Part(EquipmentSlot.LEGS,"costume/greaves","猎骸 · 骨胫"),
            new Part(EquipmentSlot.FEET,"costume/boots","猎骸 · 静步"));
    private static AttachmentType<List<ItemStack>> escrow;

    private Wardrobe() {}

    static void register() {
        escrow = AttachmentRegistry.create(HeroKit.id("wardrobe"),
                builder -> builder.persistent(ItemStack.OPTIONAL_CODEC.listOf(4,4)).copyOnDeath());
        // Prevent right-clicking a normal helmet or elytra over a reserved armor slot.
        UseItemCallback.EVENT.register((player,level,hand) -> {
            if (player instanceof ServerPlayer p && ArenaServer.active(p)) {
                var equippable = p.getItemInHand(hand).get(DataComponents.EQUIPPABLE);
                if (equippable != null && isCostume(p.getItemBySlot(equippable.slot()))) {
                    p.containerMenu.sendAllDataToRemote();
                    return InteractionResult.FAIL;
                }
            }
            return InteractionResult.PASS;
        });
    }

    public static boolean isCostume(ItemStack item) {
        var eq = item.get(DataComponents.EQUIPPABLE);
        return eq != null && eq.assetId().filter(ASSET::equals).isPresent();
    }

    static void ensure(ServerPlayer p) {
        if (!ArenaServer.heroId(p).equals("skeleton")) { restore(p); return; }
        boolean first = !p.hasAttached(escrow);
        if (first) {
            p.setAttached(escrow,PARTS.stream().map(part -> {
                var previous = p.getItemBySlot(part.slot);
                return isCostume(previous) ? ItemStack.EMPTY : previous.copy();
            }).toList());
        }
        for (Part part : PARTS) {
            ItemStack current = p.getItemBySlot(part.slot);
            if (isCostume(current) && HeroKit.id(part.model).equals(current.get(DataComponents.ITEM_MODEL))) continue;
            p.setItemSlot(part.slot,part.make());
            if (!first && !current.isEmpty() && !isCostume(current)) HeroKit.relocate(p,current);
        }
    }

    static void restore(ServerPlayer p) {
        var saved = p.getAttached(escrow);
        if (saved == null) return;
        for (int i=0;i<PARTS.size();i++) {
            var slot = PARTS.get(i).slot;
            var current = p.getItemBySlot(slot);
            p.setItemSlot(slot,saved.get(i).copy());
            if (!current.isEmpty() && !isCostume(current)) p.getInventory().placeItemBackInInventory(current);
        }
        p.removeAttached(escrow);
    }
}
