package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.AutoAimToken;
import dev.mobarena.fullmod.TrainingTokens;
import dev.mobarena.fullmod.ControlTokens;
import dev.mobarena.fullmod.data.ArenaCatalog;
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
    static final String[] NAMES = {"白骨战弓","白骨回锋","断弦脱身","急弦","白骨猎场","猎手步伐","技能点","训练徽记","管理员调试退出"};
    static Identifier id(String path) { return Identifier.fromNamespaceAndPath("mobarena",path); }
    public static boolean op(ServerPlayer p) { return p.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER); }
    public static int reservedSlots(ServerPlayer p) { return OpTraining.allowed(p) ? 9 : 7; }
    static ItemStack item(String model, String name) {
        var s = new ItemStack(Items.PAPER);
        s.set(DataComponents.ITEM_MODEL,id(model));
        s.set(DataComponents.ITEM_NAME,Component.literal(name));
        s.set(DataComponents.MAX_STACK_SIZE,1);
        return s;
    }
    public static boolean isKit(ItemStack item) {
        var id = item.get(DataComponents.ITEM_MODEL);
        return Wardrobe.isCostume(item) || TrainingTokens.of(item) != null || AutoAimToken.matches(item) || ControlTokens.of(item) != null
                || id != null && id.getNamespace().equals("mobarena")
                && (List.of(IDS).contains(id.getPath()) || id.getPath().startsWith("kit/"));
    }
    static void giveSelector(ServerPlayer p) {
        if (!OpTraining.allowed(p) || HubTraining.enrolled(p)) return;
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
        HeroProfile.get(p).equip(escrow,inv.getSelectedSlot()).save(p);
        for (int i=0; i<9; i++) inv.setItem(i, ItemStack.EMPTY);
        repair(p);
        selectWeapon(p,0);
    }
    static void repair(ServerPlayer p) {
        Inventory inv = p.getInventory();
        String hero = HeroProfile.get(p).hero();
        var definition = ArenaCatalog.snapshot().hero(hero);
        int count = reservedSlots(p);
        for (int i=0; i<9; i++) {
            var s = inv.getItem(i);
            if (i == 0 && dev.mobarena.fullmod.data.BasicAttackRules.unarmed(definition)) {
                if (!s.isEmpty()) {
                    inv.setItem(0,ItemStack.EMPTY);
                    if (!isKit(s)) relocate(p,s);
                }
                continue;
            }
            String model = i < 6 ? "kit/" + hero.replace(':', '/') + "/" + IDS[i] : IDS[i];
            String name = NAMES[i];
            if (i == 8 && HubTraining.enrolled(p)) name = "退出训练 · 返回大厅";
            if (i == 0) name = ArenaJson.str(ArenaJson.obj(definition, "weapon"), "name", hero);
            else if (i < 6) {
                var combat = ArenaServer.combat(p);
                String skillId = i == 5 ? ArenaJson.str(definition, "passiveId", "") : combat != null ? combat.skills().activeSkill(i - 1) : null;
                if (skillId == null) {
                    for (var entry : ArenaJson.obj(definition, "skills").entrySet()) {
                        var skill = entry.getValue().getAsJsonObject();
                        if (ArenaJson.integer(skill, "slot", -1) == i && ArenaJson.str(skill, "trigger", "cast").equals("cast")) { skillId = entry.getKey(); break; }
                    }
                }
                name = ArenaJson.str(ArenaCatalog.snapshot().skill(hero, skillId == null ? "" : skillId), "name", name);
            }
            if (i < count && id(model).equals(s.get(DataComponents.ITEM_MODEL))
                    && s.get(DataComponents.ITEM_NAME) != null && name.equals(s.get(DataComponents.ITEM_NAME).getString())) continue;
            if (i >= count && !isKit(s)) continue;
            var replacement = i < count ? item(model, name) : ItemStack.EMPTY;
            if (i == 8 && !replacement.isEmpty() && HubTraining.enrolled(p)) TrainingTokens.markCourtExit(replacement);
            inv.setItem(i, replacement);
            if (!s.isEmpty() && !isKit(s)) relocate(p,s);
        }
        OpTraining.ensure(p);
        AutoAimControl.ensure(p);
        CombatSettings.ensure(p);
        Wardrobe.ensure(p);
    }
    static void relocate(ServerPlayer p, ItemStack item) {
        // Only use non-reserved slots while equipped. Never overwrite picked-up items.
        var inv = p.getInventory();
        for (int i=OpTraining.allowed(p) ? TrainingTokens.RESOURCE.index + 1 : 9; i<AutoAimToken.SLOT && !item.isEmpty(); i++) {
            if (CombatSettings.ownsSlot(p, i)) continue;
            var current=inv.getItem(i);
            if (current.isEmpty() || ItemStack.isSameItemSameComponents(item,current) && current.getCount()<current.getMaxStackSize())
                inv.add(i,item);
        }
        if (!item.isEmpty()) p.drop(item,false);
    }
    static void restore(ServerPlayer p) {
        var profile = HeroProfile.get(p);
        var inv = p.getInventory();
        var extras = new ArrayList<ItemStack>();
        for (int i=0; i<9; i++) {
            var s = inv.getItem(i);
            if (!s.isEmpty() && !isKit(s)) extras.add(s);
            inv.setItem(i,profile.escrow().get(i).copy());
        }
        profile.unequip().save(p);
        OpTraining.restore(p);
        AutoAimControl.restore(p);
        CombatSettings.restore(p);
        for (var item : extras) inv.placeItemBackInInventory(item);
        selectWeapon(p,profile.originalSlot());
        Wardrobe.restore(p);
        inv.setChanged();
        p.containerMenu.broadcastChanges();
    }
}
