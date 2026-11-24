package dev.mobarena.shop;

import java.util.List;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

final class WardrobeBridge {
    private final JavaPlugin owner;
    WardrobeBridge(JavaPlugin owner) { this.owner = owner; }

    private Plugin wardrobe() {
        Plugin plugin = owner.getServer().getPluginManager().getPlugin("MobWardrobe");
        return plugin != null && plugin.isEnabled() ? plugin : null;
    }

    List<String> models(String profession) {
        Plugin plugin = wardrobe();
        if (plugin == null) return List.of();
        try {
            Object value = plugin.getClass().getMethod("modelsForProfession", String.class).invoke(plugin, profession);
            if (value instanceof List<?> list) return list.stream().filter(String.class::isInstance).map(String.class::cast).toList();
            return List.of();
        } catch (ReflectiveOperationException ex) {
            owner.getLogger().warning("读取外观绑定失败：" + ex);
            return List.of();
        }
    }

    boolean preview(Player player, String profession, String model) {
        Plugin plugin = wardrobe();
        if (plugin == null) return false;
        try {
            return Boolean.TRUE.equals(plugin.getClass().getMethod("previewForProfession", Player.class, String.class, String.class)
                    .invoke(plugin, player, profession, model));
        } catch (ReflectiveOperationException ex) {
            owner.getLogger().warning("预览职业外观失败：" + ex);
            return false;
        }
    }

    boolean equip(Player player, String profession, String model) {
        Plugin plugin = wardrobe();
        if (plugin == null) return false;
        try {
            if (model.isEmpty()) {
                return Boolean.TRUE.equals(plugin.getClass().getMethod("equipForProfession", Player.class, String.class)
                        .invoke(plugin, player, profession));
            }
            return Boolean.TRUE.equals(plugin.getClass().getMethod("equipForProfession", Player.class, String.class, String.class)
                    .invoke(plugin, player, profession, model));
        } catch (ReflectiveOperationException ex) {
            owner.getLogger().warning("应用职业外观失败：" + ex);
            return false;
        }
    }

    boolean restore(Player player, String profession) {
        Plugin plugin = wardrobe();
        if (plugin == null) return false;
        try {
            return Boolean.TRUE.equals(plugin.getClass().getMethod("restoreForProfession", Player.class, String.class)
                    .invoke(plugin, player, profession));
        } catch (ReflectiveOperationException ex) {
            owner.getLogger().warning("恢复职业外观失败：" + ex);
            return false;
        }
    }

    void clearForProfession(Player player, String profession) {
        if (profession.isEmpty()) return;
        Plugin plugin = wardrobe();
        if (plugin == null) return;
        try {
            plugin.getClass().getMethod("clearForProfession", Player.class, String.class)
                    .invoke(plugin, player, profession);
        } catch (ReflectiveOperationException ex) {
            owner.getLogger().warning("清除已卸下职业的外观失败：" + ex);
        }
    }

    void clear(Player player) {
        Plugin plugin = wardrobe();
        if (plugin == null) return;
        try {
            plugin.getClass().getMethod("clearOutfit", Player.class).invoke(plugin, player);
        } catch (ReflectiveOperationException ex) {
            owner.getLogger().warning("清除职业外观失败：" + ex);
        }
    }
}
