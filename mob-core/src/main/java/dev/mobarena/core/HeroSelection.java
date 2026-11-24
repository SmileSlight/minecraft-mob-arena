package dev.mobarena.core;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;

final class HeroSelection implements Listener {
    private static final int[] PORTRAITS = {
            10,11,12,13,14,15,16, 19,20,21,22,23,24,25, 28,29,30,31,32,33,34, 37,38,39,40,41,42,43};
    private static final int PREVIOUS = 45, INDEX = 47, SELECT = 49, TRAIN = 51, NEXT = 53;
    private static final int GOLD = 0xECD39A, MUTED = 0xACC9C9;
    private static final Key FRAME_FONT = Key.key("mobarena:hero_roster");
    private final MobCorePlugin core;
    private final SkillItems items;
    private final NamespacedKey selector;

    HeroSelection(MobCorePlugin core, SkillItems items) {
        this.core = core;
        this.items = items;
        selector = new NamespacedKey(core, "hero-selector");
        Bukkit.getPluginManager().registerEvents(this, core);
    }

    boolean isSelector(ItemStack item) {
        return item != null && item.getPersistentDataContainer().has(selector, PersistentDataType.BYTE);
    }

    void give(Player player) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (isSelector(item)) {
                open(player, false);
                return;
            }
        }
        if (items.storedSelector(player)) {
            open(player, false);
            return;
        }
        ItemStack token = button(Material.COMPASS, "英雄名册", "右键浏览英雄、属性与技能。", null);
        token.editMeta(meta -> {
            meta.getPersistentDataContainer().set(selector, PersistentDataType.BYTE, (byte)1);
            meta.setMaxStackSize(1);
            if (items.packed(player)) meta.setItemModel(new NamespacedKey("mobarena", "roster/book"));
        });
        if (!player.getInventory().addItem(token).isEmpty()) {
            player.sendMessage("请先腾出一格物品栏，再领取英雄名册。");
            return;
        }
        player.sendMessage("已获得英雄名册。拿在主手右键打开。");
    }

    void open(Player p, boolean training) {
        items.checkPermissionChanges(p);
        List<String> ids = core.catalog().professions().entrySet().stream()
                .filter(e -> p.isOp() || !e.getValue().hidden() || core.canChooseHero(p, e.getKey()))
                .map(Map.Entry::getKey).toList();
        if (ids.isEmpty()) { p.sendMessage("当前没有可浏览的英雄。"); return; }
        int index = Math.max(0, ids.indexOf(core.state().profession(p)));
        new Page(p, ids, index, !training, training && p.isOp()).show();
    }

    private Component text(String s, int color) {
        return Component.text(s, TextColor.color(color)).decoration(TextDecoration.ITALIC, false);
    }

    private ItemStack button(Material material, String title, String hint, String model) {
        ItemStack item = new ItemStack(material);
        item.editMeta(meta -> {
            meta.displayName(text(title, GOLD));
            meta.lore(List.of(text(hint, MUTED)));
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
            if (model != null) meta.setItemModel(new NamespacedKey("mobarena", "roster/" + model));
        });
        return item;
    }

    private final class Page implements InventoryHolder {
        final Player viewer;
        final List<String> ids;
        final int index;
        final boolean grid, training, packed, operator;
        final Model.Catalog catalog;
        final Inventory inv;
        final Map<Integer, Integer> portraits = new HashMap<>();

        Page(Player p, List<String> ids, int index, boolean grid, boolean training) {
            this.viewer = p;
            this.ids = ids;
            this.index = Math.floorMod(index, ids.size());
            this.grid = grid;
            this.training = training;
            this.packed = items.packed(p);
            operator = p.isOp();
            catalog = core.catalog();
            String title = grid ? "选择英雄" : catalog.professions().get(ids.get(this.index)).name() + " · 英雄档案";
            Component name = text(title, packed ? 0xE8D7AB : 0x29454C);
            if (packed) {
                // The bitmap fills the chest's upper panel. Slot apertures remain transparent.
                name = Component.text(grid ? "\ue000\ue001\ue003" : "\ue000\ue002\ue003")
                        .font(FRAME_FONT).color(TextColor.color(0xFFFFFF)).append(name.font(Key.key("minecraft:default")));
            }
            inv = Bukkit.createInventory(this, 54, name);
        }
        public Inventory getInventory() { return inv; }
        void show() {
            if (grid) fillGrid(); else fillHero();
            viewer.openInventory(inv);
        }
        void control(int slot, Material material, String label, String tip, String icon) {
            inv.setItem(slot, button(material, label, tip, packed ? icon : null));
        }
        ItemStack portrait(String id, boolean owned) {
            var hero = catalog.professions().get(id);
            var material = Material.matchMaterial(hero.icon());
            ItemStack face = new ItemStack(material != null && material.isItem() ? material : Material.NAME_TAG);
            face.editMeta(meta -> {
                if (packed && items.stockHero(id)) meta.setItemModel(new NamespacedKey("mobarena", "roster/portrait/" + id));
                meta.displayName(text(hero.name(), owned ? GOLD : 0xA4AAAA));
                var lore = new ArrayList<Component>();
                String description = hero.description();
                for (int i=0; i<description.length(); i+=19)
                    lore.add(text(description.substring(i, Math.min(i+19, description.length())), MUTED));
                lore.add(text(id.equals(core.state().profession(viewer)) ? "已选择" : owned ? "可选择" : "尚未解锁 · 可查看技能", GOLD));
                meta.lore(lore);
                meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
            });
            return face;
        }
        void fillGrid() {
            int start = index / PORTRAITS.length * PORTRAITS.length;
            for (int i = 0; i < PORTRAITS.length && start+i < ids.size(); i++) {
                String id = ids.get(start+i);
                portraits.put(PORTRAITS[i], start+i);
                inv.setItem(PORTRAITS[i], portrait(id, core.canChooseHero(viewer,id)));
            }
            if (start>0) control(PREVIOUS,Material.ARROW,"上一页","浏览前一页英雄。","prev");
            if (start+PORTRAITS.length<ids.size()) control(NEXT,Material.ARROW,"下一页","浏览后一页英雄。","next");
        }
        void fillHero() {
            String id = ids.get(index);
            var hero = catalog.professions().get(id);
            boolean available = core.canChooseHero(viewer,id);
            boolean current = id.equals(core.state().profession(viewer));
            int level = core.state().level(viewer, id);
            inv.setItem(4, portrait(id,available));
            stats(11,Material.RED_DYE,"生命与防御",hero,level,List.of("health","health_regen","armor","magic_resist","tenacity"));
            stats(13,Material.IRON_SWORD,"攻击与施法",hero,level,List.of("attack_damage","attack_speed","attack_range","crit_chance","crit_multiplier","ability_power","ability_haste","armor_penetration","magic_penetration"));
            stats(15,Material.FEATHER,"机动与资源",hero,level,List.of("move_speed","mana","mana_regen","heal_shield_power"));
            int variant = 0;
            for (var entry : hero.skills().entrySet()) {
                var skill = entry.getValue();
                int cell = skill.trigger().equals("variant") ? 28 + variant++ : 20 + skill.slot();
                if (cell > 43) continue;
                int rank = core.state().rank(viewer,id,entry.getKey());
                ItemStack card = new ItemStack(Material.PAPER);
                card.editMeta(meta -> {
                    SkillTooltip.render(meta,hero,skill,skill.slot(),rank,packed,false,0);
                    if (packed) meta.setItemModel(items.menuSkillModel(id, entry.getKey()));
                });
                inv.setItem(cell,card);
            }
            control(PREVIOUS,Material.ARROW,"上一位英雄","查看上一位英雄的属性与技能。","prev");
            control(NEXT,Material.ARROW,"下一位英雄","查看下一位英雄的属性与技能。","next");
            control(INDEX,Material.BOOK,"英雄名册","返回全部英雄。","book");
            control(SELECT,available ? Material.LIME_DYE : Material.GRAY_DYE,
                    current ? "当前英雄" : available ? "选择 "+hero.name() : "尚未解锁",
                    current ? "点击返回对局。" : available ? "装备此英雄并进入对局。" : "可在职业商店解锁。",available ? "choose":"locked");
            if (training && viewer.isOp() && current) {
                control(TRAIN,Material.AMETHYST_SHARD,"训练升级 · 当前 "+level+" 级","提升当前英雄一级，随后可用 Ctrl 切格加点。","level");
            }
        }
        void stats(int slot, Material material, String label, Model.Profession hero, int level, List<String> keys) {
            var readout = new ArrayList<Component>();
            readout.add(text("等级 "+level+"   ·   裸属性", GOLD));
            for (String key : keys) {
                double base = hero.stats().getOrDefault(key,0d);
                double growth = hero.growth().getOrDefault(key,0d);
                if (base == 0 && growth == 0) continue;
                readout.add(text(CoreCommands.NAMES.getOrDefault(key,key)+"   "+number(base+growth*(level-1))
                        +(growth==0 ? "" : "   (每级 +"+number(growth)+")"),MUTED));
            }
            if (slot==15 && !hero.resource().type().equals("none")) readout.add(text(resourceName(hero.resource().type())+"   上限 "+number(hero.resource().max())+"   自然回复 "+number(hero.resource().regen()),MUTED));
            ItemStack item = button(material,label,"",null);
            item.editMeta(meta -> meta.lore(readout)); inv.setItem(slot,item);
        }
        void act(int slot) {
            if (catalog != core.catalog() || operator != viewer.isOp()) { open(viewer,false); return; }
            if (grid) {
                Integer to = portraits.get(slot);
                if (to != null) new Page(viewer,ids,to,false,training).show();
                else if ((slot==NEXT || slot==PREVIOUS) && inv.getItem(slot)!=null)
                    new Page(viewer,ids,(index/PORTRAITS.length+(slot==NEXT?1:-1))*PORTRAITS.length,true,training).show();
                return;
            }
            if (slot==INDEX) new Page(viewer,ids,index,true,training).show();
            else if (slot==PREVIOUS || slot==NEXT) new Page(viewer,ids,index+(slot==NEXT?1:-1),false,training).show();
            else if (slot==SELECT) {
                String id = ids.get(index);
                if (!core.canChooseHero(viewer,id)) {viewer.sendMessage("请先在职业商店解锁这个英雄。");return;}
                viewer.closeInventory();
                if (!id.equals(core.state().profession(viewer))) core.chooseHero(viewer,id);
            } else if (slot==TRAIN && training && viewer.isOp() && ids.get(index).equals(core.state().profession(viewer))) {
                viewer.sendMessage(core.state().nextLevel(viewer));
                items.changed(viewer);
                fillHero();
            }
        }
    }

    private static String resourceName(String kind) {
        return switch (kind) {
            case "energy" -> "能量"; case "mana" -> "法力"; case "rage" -> "怒气";
            case "none" -> "无消耗资源"; default -> "职业资源";
        };
    }

    private static String number(double d) {
        return java.math.BigDecimal.valueOf(d).setScale(2,java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    @EventHandler public void click(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Page page)) return;
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot<0 || slot>=54 || event.getWhoClicked()!=page.viewer
                || (event.getClick()!=ClickType.LEFT && event.getClick()!=ClickType.RIGHT)) return;
        core.loop().nextTick(() -> {
            if (page.viewer.isOnline() && page.viewer.getOpenInventory().getTopInventory().getHolder()==page) page.act(slot);
        });
    }
    @EventHandler public void drag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Page) event.setCancelled(true);
    }
    void permissionsChanged(Player player) {
        if (player.getOpenInventory().getTopInventory().getHolder() instanceof Page)
            player.closeInventory();
    }
    void appearanceChanged(Player player) {
        if (player.getOpenInventory().getTopInventory().getHolder() instanceof Page page
                && page.packed != items.packed(player)) {
            new Page(player, page.ids, page.index, page.grid, page.training).show();
        }
    }
    void close() {
        for (Player p : Bukkit.getOnlinePlayers())
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof Page) p.closeInventory();
        HandlerList.unregisterAll(this);
    }
}
