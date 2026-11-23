package dev.mobarena.shop;

import java.sql.SQLException;
import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;

final class ShopMenu implements InventoryHolder {
    @FunctionalInterface interface Action { void run() throws SQLException; }
    @FunctionalInterface interface Entry<T> { void put(ShopMenu menu, int slot, T value) throws SQLException; }
    @FunctionalInterface interface Page { void open(int number) throws SQLException; }

    final boolean admin;
    private final Inventory inventory;
    private final Map<Integer, Action> actions = new HashMap<>();

    ShopMenu(String title, boolean admin) {
        this.admin = admin;
        inventory = Bukkit.createInventory(this, 54, title);
    }
    @Override public Inventory getInventory() { return inventory; }

    void put(int slot, ItemStack item, Action action) {
        inventory.setItem(slot, item);
        actions.put(slot, action);
    }
    void click(int slot) throws SQLException {
        Action action = actions.get(slot);
        if (action != null) action.run();
    }
    void open(Player player) { player.openInventory(inventory); }

    static ItemStack icon(Material material, String name, String... lore) {
        return label(new ItemStack(material), name, lore);
    }
    static ItemStack label(ItemStack original, String name, String... lore) {
        ItemStack icon = original.clone();
        ItemMeta meta = icon.getItemMeta();
        meta.setDisplayName("§f" + name);
        List<String> lines = meta.hasLore() ? new ArrayList<>(Objects.requireNonNull(meta.getLore())) : new ArrayList<>();
        for (String line : lore) lines.add("§7" + line);
        meta.setLore(lines);
        icon.setItemMeta(meta);
        return icon;
    }

    <T> int page(List<T> values, int requested, Entry<T> draw, Page change) throws SQLException {
        int last = Math.max(0, (values.size() - 1) / 45);
        int page = Math.min(last, Math.max(0, requested));
        int from = page * 45;
        for (int i = from; i < Math.min(values.size(), from + 45); i++) draw.put(this, i - from, values.get(i));
        if (page > 0) put(45, icon(Material.ARROW, "上一页"), () -> change.open(page - 1));
        if (page < last) put(53, icon(Material.ARROW, "下一页"), () -> change.open(page + 1));
        return page;
    }
}
