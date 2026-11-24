package dev.mobarena.core;

import dev.mobarena.shop.MobShopPlugin;
import dev.mobarena.shop.ProfessionEquipEvent;
import dev.mobarena.wardrobe.MobWardrobePlugin;

import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.*;
import java.util.*;

/**
 * Keep optional plugin classes in isolated adapters so independent installations can load MobCore.
 */
final class PluginLinks {
    interface Shop {
        String selected(Player player);
        boolean canSelect(Player player, String id);
        void select(Player player, String id);

        void publish(Model.Catalog catalog, Set<String> managed);
    }

    interface Wardrobe {
        List<String> originalSkins(String id);

        void publish(Model.Catalog catalog, Set<String> managed);

        void wear(Player p, String profession);
        void restore(Player p, String profession);
        void clear(Player p, String profession);
        default boolean supportsVisibility() { return false; }
        default void visibility(Player p, boolean concealed, boolean revealed) {}
    }

    static Shop shop(MobCorePlugin core, Plugin plugin) {
        return plugin == null ? null : new ShopAdapter(core, (MobShopPlugin) plugin);
    }

    static Wardrobe wardrobe(MobCorePlugin core, Plugin plugin) {
        if (plugin == null) return null;
        boolean visibility;
        try {
            plugin.getClass().getMethod("setCombatVisibility", Player.class, boolean.class, boolean.class);
            visibility = true;
        } catch (NoSuchMethodException olderVersion) {
            visibility = false;
        }
        return new WardrobeAdapter(core, (MobWardrobePlugin) plugin, visibility);
    }

    private record ShopAdapter(MobCorePlugin core, MobShopPlugin shop) implements Shop, Listener {
        public boolean canSelect(Player p, String id) { return shop.canSelectHero(p, id); }
        public void select(Player p, String id) { shop.selectHero(p, id); }

        public String selected(Player p) {
            return shop.getPermittedEquippedProfession(p);
        }

        public void publish(Model.Catalog catalog, Set<String> managed) {
            var rows = new LinkedHashMap<String, Map<String, String>>();
            if (catalog != null)
                catalog.professions()
                        .forEach(
                                (id, p) ->
                                        rows.put(
                                                id,
                                                Map.of(
                                                        "name",
                                                        p.name(),
                                                        "description",
                                                        p.description(),
                                                        "icon",
                                                        p.icon(),
                                                        "hidden",
                                                        String.valueOf(p.hidden()))));
            shop.setCombatCatalog(rows, managed);
        }

        @EventHandler
        public void equip(ProfessionEquipEvent e) {
            core.select(e.getPlayer(), e.getProfessionId());
        }
    }

    private record WardrobeAdapter(MobCorePlugin core, MobWardrobePlugin wardrobe, boolean supportsVisibility)
            implements Wardrobe {
        public List<String> originalSkins(String id) {
            return wardrobe.modelsForProfession(id);
        }

        public void publish(Model.Catalog catalog, Set<String> managed) {
            var models = new LinkedHashMap<String, String>();
            var bindings = new LinkedHashMap<String, List<String>>();
            var stockCostumes = new java.util.HashSet<String>();
            if (catalog != null) {
                catalog.models().forEach((id, model) -> {
                    models.put(id, model.toString());
                    if (catalog.professions().containsKey(id) && core.shippedOutfit(id, model)) stockCostumes.add(id);
                });
                catalog.professions().forEach((id, p) -> bindings.put(id, p.skins()));
            }
            wardrobe.setCombatCatalog(models, bindings, managed, core::bindSkin, stockCostumes);
        }

        public void wear(Player player, String id) {
            if (id.isEmpty() || !wardrobe.equipForProfession(player, id))
                wardrobe.clearOutfit(player);
        }

        public void restore(Player player, String id) {
            wardrobe.restoreForProfession(player, id);
        }

        public void clear(Player player, String id) {
            wardrobe.clearForProfession(player, id);
        }

        public void visibility(Player player, boolean concealed, boolean revealed) {
            if (supportsVisibility) wardrobe.setCombatVisibility(player, concealed, revealed);
        }
    }

    /**
     * Fabled#getData(OfflinePlayer) and PlayerData#cast(PlayerSkill) preserve Fabled's learned
     * skill checks.
     */
    static final class Fabled {
        private final Method data, getSkill, cast;

        Fabled(Plugin plugin) throws ReflectiveOperationException {
            var loader = plugin.getClass().getClassLoader();
            var api = loader.loadClass("studio.magemonkey.fabled.Fabled");
            data = api.getMethod("getData", OfflinePlayer.class);
            getSkill = data.getReturnType().getMethod("getSkill", String.class);
            cast = data.getReturnType().getMethod("cast", getSkill.getReturnType());
        }

        boolean cast(Player p, String key) throws ReflectiveOperationException {
            Object actor = data.invoke(null, p);
            Object skill = actor == null ? null : getSkill.invoke(actor, key);
            return skill != null && Boolean.TRUE.equals(cast.invoke(actor, skill));
        }
    }

    private PluginLinks() {}
}
