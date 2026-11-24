package dev.mobarena.wardrobe;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class MobWardrobePlugin extends JavaPlugin implements Listener {
    private ModelCatalog catalog;
    private RenderEngine renderer;
    private WardrobeCommand editor;
    private Path selectionsFile;
    private YamlConfiguration selections;

    @Override
    public void onEnable() {
        Path root = getDataFolder().toPath();
        saveDefaultConfig();
        try {
            Path models = root.resolve("models");
            Files.createDirectories(models);
            var originals = List.of("zombie", "ender_dragon", "wither", "skeleton", "creeper", "elder_guardian", "warden");
            for (String id : originals) {
                String file = id + ".yml";
                if (Files.notExists(models.resolve(file))) {
                    saveResource("models/" + file, false);
                }
            }
            upgradeBindings(root.resolve("config.yml"));
            catalog = new ModelCatalog(root, this, originals);
            catalog.reload();
            selectionsFile = root.resolve("equipped.yml");
            selections = Files.exists(selectionsFile) ? WardrobeFiles.read(selectionsFile) : new YamlConfiguration();
        } catch (IOException | IllegalArgumentException ex) {
            getLogger().log(Level.SEVERE, "无法加载时装工坊，请修正文件后重新启用插件。", ex);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        try {
            renderer = new RenderEngine(this);
            editor = new WardrobeCommand(this, catalog, renderer);
            var command = Objects.requireNonNull(getCommand("wardrobe"));
            command.setExecutor(editor);
            command.setTabCompleter(editor);
            getServer().getPluginManager().registerEvents(this, this);
            refresh();
        } catch (RuntimeException | LinkageError failure) {
            getLogger().log(Level.SEVERE, "MobWardrobe 表示层初始化失败，请检查配套 MobPlatform 与 ProtocolLib。", failure);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    private static void upgradeBindings(Path path) throws IOException {
        var yaml = WardrobeFiles.read(path);
        if (yaml.getInt("roster-generation") >= 3) return;
        if (yaml.contains("professions") && !yaml.isConfigurationSection("professions"))
            throw new IOException("config.yml 的 professions 必须是职业 ID 到模型列表的映射。");
        for (String id : List.of("skeleton", "creeper", "elder_guardian", "warden")) {
            String field = "professions." + id;
            if (!yaml.contains(field)) yaml.set(field, List.of(id));
        }
        yaml.set("roster-generation", 3);
        WardrobeFiles.write(path, yaml);
    }

    @Override
    public void onDisable() {
        if (renderer != null) {
            renderer.close();
        }
    }

    @FunctionalInterface
    public interface BindingEditor {
        void bind(String profession, String model, boolean makeDefault) throws IOException;
    }

    /** Validate replacements as a group before swapping any active model. */
    public void setCombatCatalog(java.util.Map<String,String> models, java.util.Map<String,List<String>> bindings,
                                 java.util.Set<String> managed, BindingEditor editor) {
        requireMainThread();
        setCombatCatalog(models, bindings, managed, editor, java.util.Set.of());
    }

    public void setCombatCatalog(java.util.Map<String,String> models, java.util.Map<String,List<String>> bindings,
                                 java.util.Set<String> managed, BindingEditor editor, java.util.Set<String> stockCostumes) {
        requireMainThread();
        catalog.overlay(models, bindings, managed, editor, stockCostumes);
        refresh();
    }

    /** Observer-only combat concealment; never changes the saved outfit or vanilla potion state. */
    public void setCombatVisibility(Player player, boolean concealed, boolean revealed) {
        requireMainThread();
        if (renderer != null) renderer.setCombatVisibility(player, concealed, revealed);
    }

    /** Administrative model bindings, with the default skin first. Call on the server thread. */
    public List<String> modelsForProfession(String professionId) {
        return catalog.skins(professionId);
    }

    /** Temporary dressing-room preview. It does not change ownership or the saved outfit. */
    public boolean previewForProfession(Player player, String professionId, String modelId) {
        requireMainThread();
        List<String> skins = catalog.skins(professionId);
        if (!player.isOnline() || player.isDead() || skins.isEmpty()) {
            return false;
        }
        String model = modelId == null || modelId.isBlank() ? skins.getFirst() : modelId;
        if (!skins.contains(model)) {
            return false;
        }
        renderer.preview(player, catalog.get(model));
        return true;
    }

    /** Apply the configured default. On an unknown profession or save failure, preserve the previous outfit. */
    public boolean equipForProfession(Player player, String professionId) {
        List<String> skins = catalog.skins(professionId);
        return !skins.isEmpty() && equip(player, professionId, null, skins.getFirst());
    }

    /** Restore a saved skin for the same profession, including a custom model override. */
    public boolean restoreForProfession(Player player, String professionId) {
        requireMainThread();
        String current = selections.getString(player.getUniqueId() + ".profession");
        if (!professionId.equals(current)) return equipForProfession(player, professionId);
        if (catalog.skins(professionId).isEmpty()) return false;
        restore(player);
        return true;
    }

    /** Clear only the outfit belonging to the removed combat profession. */
    public void clearForProfession(Player player, String professionId) {
        requireMainThread();
        if (!professionId.isEmpty() && professionId.equals(selections.getString(player.getUniqueId() + ".profession")))
            clearOutfit(player);
    }

    /** Only a model bound to this profession may be applied. The caller owns entitlement checks. */
    public boolean equipForProfession(Player player, String professionId, String modelId) {
        if (modelId == null || !catalog.skins(professionId).contains(modelId)) {
            return false;
        }
        return equip(player, professionId, modelId, modelId);
    }

    private boolean equip(Player player, String profession, String override, String actual) {
        requireMainThread();
        if (!player.isOnline()) {
            return false;
        }
        String key = player.getUniqueId().toString();
        String oldProfession = selections.getString(key + ".profession");
        String oldOverride = selections.getString(key + ".model");
        try {
            if (!player.isDead()) {
                renderer.show(player, catalog.get(actual));
            }
        } catch (RuntimeException failure) {
            recoverOutfit(player, failure);
            return false;
        }
        if (!Objects.equals(profession, oldProfession) || !Objects.equals(override, oldOverride)) {
            selections.set(key + ".profession", profession);
            selections.set(key + ".model", override);
            try {
                WardrobeFiles.write(selectionsFile, selections);
            } catch (IOException ex) {
                selections.set(key, null);
                if (oldProfession != null) {
                    selections.set(key + ".profession", oldProfession);
                    selections.set(key + ".model", oldOverride);
                }
                recoverOutfit(player, ex);
                return false;
            }
        }
        return true;
    }

    private void recoverOutfit(Player player, Exception failure) {
        try {
            restore(player);
        } catch (RuntimeException restoreFailure) {
            failure.addSuppressed(restoreFailure);
        }
        getLogger().log(Level.SEVERE, "无法更换玩家 " + player.getUniqueId() + " 的职业外观。", failure);
    }

    public void clearOutfit(Player player) {
        requireMainThread();
        String key = player.getUniqueId().toString();
        Object previous = selections.get(key);
        if (previous != null) {
            selections.set(key, null);
            try {
                WardrobeFiles.write(selectionsFile, selections);
            } catch (IOException ex) {
                selections.set(key, previous);
                throw new IllegalStateException("清空职业外观时写盘失败。", ex);
            }
        }
        renderer.clear(player);
    }

    void refresh() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            restore(player);
        }
    }

    private void restore(Player player) {
        if (!player.isOnline() || player.isDead()) {
            return;
        }
        String key = player.getUniqueId().toString();
        String profession = selections.getString(key + ".profession");
        List<String> skins = profession == null ? List.of() : catalog.skins(profession);
        if (skins.isEmpty()) {
            renderer.clear(player);
            return;
        }
        String choice = selections.getString(key + ".model", "");
        renderer.show(player, catalog.get(skins.contains(choice) ? choice : skins.getFirst()));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        getServer().getScheduler().runTask(this, () -> restore(player));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        editor.dropSelection(player);
        renderer.clear(player);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        renderer.clear(event.getEntity());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        getServer().getScheduler().runTask(this, () -> restore(player));
    }

    private static void requireMainThread() {
        if (!Bukkit.isPrimaryThread()) {
            throw new IllegalStateException("时装 API 必须由服务器主线程调用。");
        }
    }
}
