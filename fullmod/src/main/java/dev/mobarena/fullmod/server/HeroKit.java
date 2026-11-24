package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.TrainingTokens;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.ArrayList;
import java.util.List;

public final class HeroKit {
    static final String[] IDS = {"basic","q","w","e","r","passive","points","upgrade","exit"};
    static final String[] NAMES = {"白骨战弓","白骨回锋","断弦脱身","急弦","白骨猎场","猎手步伐","技能点","训练徽记","退出英雄"};
    static Identifier id(String path) { return Identifier.fromNamespaceAndPath("mobarena",path); }
    public static boolean op(ServerPlayer p) { return p.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER); }
    static ItemStack item(String model, String name) {
        var s = new ItemStack(Items.PAPER);
        s.set(DataComponents.ITEM_MODEL,id(model));
        s.set(DataComponents.ITEM_NAME,Component.literal(name));
        s.set(DataComponents.MAX_STACK_SIZE,1);
        return s;
    }
    public static boolean isKit(ItemStack item) {
        var id = item.get(DataComponents.ITEM_MODEL);
        return Wardrobe.isCostume(item) || TrainingTokens.of(item) != null
                || id != null && id.getNamespace().equals("mobarena") && List.of(IDS).contains(id.getPath());
    }
    static void giveSelector(ServerPlayer p) {
        var inventory = p.getInventory();
        if (inventory.contains(s -> id("select").equals(s.get(DataComponents.ITEM_MODEL)))) return;
        inventory.placeItemBackInInventory(item("select","英雄名册"));
    }
    static void selectWeapon(ServerPlayer p, int slot) {
        p.getInventory().setSelectedSlot(slot);
        p.connection.send(new ClientboundSetHeldSlotPacket(slot));
    }
    static void equip(ServerPlayer p) {
        Inventory inv = p.getInventory();
        List<ItemStack> escrow = new ArrayList<>();
        for (int i=0; i<9; i++) escrow.add(inv.getItem(i).copy());
        SkeletonProfile.get(p).equip(escrow,inv.getSelectedSlot()).save(p);
        for (int i=0; i<9; i++) inv.setItem(i, ItemStack.EMPTY);
        repair(p);
        selectWeapon(p,0);
    }
    static void repair(ServerPlayer p) {
        Inventory inv = p.getInventory();
        int count = op(p) ? 9 : 7;
        for (int i=0; i<9; i++) {
            var s = inv.getItem(i);
            if (i < count && id(IDS[i]).equals(s.get(DataComponents.ITEM_MODEL))) continue;
            if (i >= count && !isKit(s)) continue;
            inv.setItem(i,i<count ? item(IDS[i],NAMES[i]) : ItemStack.EMPTY);
            if (!s.isEmpty() && !isKit(s)) relocate(p,s);
        }
        OpTraining.ensure(p);
        Wardrobe.ensure(p);
    }
    static void relocate(ServerPlayer p, ItemStack item) {
        // Only use non-reserved slots while equipped. Never overwrite picked-up items.
        var inv = p.getInventory();
        for (int i=op(p) ? 11 : 9; i<36 && !item.isEmpty(); i++) {
            var current=inv.getItem(i);
            if (current.isEmpty() || ItemStack.isSameItemSameComponents(item,current) && current.getCount()<current.getMaxStackSize())
                inv.add(i,item);
        }
        if (!item.isEmpty()) p.drop(item,false);
    }
    static void restore(ServerPlayer p) {
        var profile = SkeletonProfile.get(p);
        var inv = p.getInventory();
        var extras = new ArrayList<ItemStack>();
        for (int i=0; i<9; i++) {
            var s = inv.getItem(i);
            if (!s.isEmpty() && !isKit(s)) extras.add(s);
            inv.setItem(i,profile.escrow().get(i).copy());
        }
        profile.equip(List.of(),profile.originalSlot()).save(p);
        OpTraining.restore(p);
        for (var item : extras) inv.placeItemBackInInventory(item);
        selectWeapon(p,profile.originalSlot());
        Wardrobe.restore(p);
        inv.setChanged();
        p.containerMenu.broadcastChanges();
    }
}
