package dev.mobarena.core;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * The wand and cards are bound to a player's input slots, so a traded card cannot grant a skill.
 */
final class SkillItems implements Listener {
    static final UUID PACK_ID = UUID.fromString("07299f6b-110b-4c50-8f66-46bfa01c04ac");
    private static final String[] SLOTS = {"被动", "Q", "W", "E", "R"};
    private static final String[] VANILLA = {
        "book", "flint", "feather", "amethyst_shard", "nether_star"
    };
    private static final Material CARD = Material.KNOWLEDGE_BOOK;
    private final MobCorePlugin core;
    private final NamespacedKey focus, selected, binding, appearance, localPack, hotbarInitialized;
    private final Set<String> models;
    // A status can arrive during login before PlayerJoinEvent, or on a connection that never joins.
    private final Map<UUID, WeakReference<Player>> loaded = new WeakHashMap<>();
    private final Set<Player> firstEquip = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<Player> changed = Collections.newSetFromMap(new IdentityHashMap<>());
    private int ticks;
    private Model.Catalog lastCatalog;
    private String revision;

    SkillItems(MobCorePlugin core) throws IOException {
        this.core = core;
        focus = new NamespacedKey(core, "focus");
        selected = new NamespacedKey(core, "active-slot");
        binding = new NamespacedKey(core, "skill-slot");
        appearance = new NamespacedKey(core, "skill-appearance");
        localPack = new NamespacedKey(core, "local-skill-pack");
        hotbarInitialized = new NamespacedKey(core, "skill-hotbar-initialized");
        try (var stream =
                        Objects.requireNonNull(
                                core.getResource("skill-icons.txt"), "缺少内置图标索引 skill-icons.txt");
                var input =
                        new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            models = Set.copyOf(input.lines().filter(line -> !line.isBlank()).toList());
        }
        Bukkit.getPluginManager().registerEvents(this, core);
        Bukkit.getScheduler().runTaskTimer(core, this::tick, 1L, 1L);
    }

    void changed(Player player) {
        changed.add(player);
    }

    void equipped(Player p) {
        changed(p);
        if (!p.getPersistentDataContainer().has(hotbarInitialized, PersistentDataType.BYTE))
            firstEquip.add(p);
    }

    private void tick() {
        // Shop equips can fire from an inventory click. Apply grants only after the transaction
        // returns.
        if (!firstEquip.isEmpty()) {
            var pending = List.copyOf(firstEquip);
            firstEquip.clear();
            for (Player p : pending) {
                if (p.isOnline()
                        && !p.isDead()
                        && core.state().definition(p) != null
                        && !p.getPersistentDataContainer()
                                .has(hotbarInitialized, PersistentDataType.BYTE)) {
                    hotbar(p, true);
                }
            }
        }
        // A periodic pass also reconciles items transferred by other plugins, looted, or taken from
        // storage.
        boolean reconcile = ++ticks % 20 == 0;
        if (!reconcile && changed.isEmpty()) return;
        var players = List.copyOf(reconcile ? Bukkit.getOnlinePlayers() : changed);
        changed.clear();
        for (Player p : players) if (p.isOnline() && !p.isDead()) refresh(p);
    }

    private boolean packed(Player p) {
        var applied = loaded.get(p.getUniqueId());
        return (applied != null && applied.get() == p)
                || p.getPersistentDataContainer().has(localPack, PersistentDataType.BYTE);
    }

    @EventHandler
    public void packStatus(PlayerResourcePackStatusEvent event) {
        if (!PACK_ID.equals(event.getID())) return;
        var player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        loaded.remove(uuid);
        if (event.getStatus() == PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED)
            loaded.put(uuid, new WeakReference<>(player));
        if (!player.isOnline()) return;
        changed(player);
        if (player.getOpenInventory().getTopInventory().getHolder() instanceof Gallery gallery)
            gallery.fill(player);
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) {
        var p = event.getPlayer();
        var applied = loaded.get(p.getUniqueId());
        if (applied != null && applied.get() == p) loaded.remove(p.getUniqueId());
        changed.remove(p);
        firstEquip.remove(p);
    }

    boolean isFocus(ItemStack item) {
        return item != null
                && item.getType() == Material.BLAZE_ROD
                && item.getPersistentDataContainer().has(focus, PersistentDataType.BYTE);
    }

    private int cardSlot(ItemStack item) {
        if (item == null || item.getType() != CARD) return 0;
        int index =
                item.getPersistentDataContainer()
                        .getOrDefault(binding, PersistentDataType.INTEGER, 0);
        return index >= 1 && index <= 4 ? index : 0;
    }

    int input(Player p, ItemStack item) {
        return isFocus(item) ? selected(p) : cardSlot(item);
    }

    private int selected(Player p) {
        return Math.clamp(
                p.getPersistentDataContainer()
                        .getOrDefault(selected, PersistentDataType.INTEGER, 1),
                1,
                4);
    }

    int cycle(Player p) {
        int slot = Math.floorMod(selected(p) - 1 + (p.isSneaking() ? -1 : 1), 4) + 1;
        p.getPersistentDataContainer().set(selected, PersistentDataType.INTEGER, slot);
        refresh(p);
        return slot;
    }

    void giveFocus(Player p) {
        var inventory = p.getInventory();
        for (ItemStack item : inventory.getContents()) {
            if (isFocus(item)) {
                refresh(p);
                p.sendMessage("背包中已有职业施法杖。");
                return;
            }
        }
        if (inventory.firstEmpty() < 0) throw new IllegalArgumentException("请先腾出一格背包。");
        ItemStack wand = new ItemStack(Material.BLAZE_ROD);
        wand.editMeta(
                meta ->
                        meta.getPersistentDataContainer()
                                .set(focus, PersistentDataType.BYTE, (byte) 1));
        inventory.addItem(wand);
        refresh(p);
        p.sendMessage("已领取施法杖。主手持杖按 F 选择技能，右键施放。");
    }

    void hotbar(Player player, boolean automatic) {
        var inventory = player.getInventory();
        var definition = core.state().definition(player);
        if (definition.skills().values().stream()
                .noneMatch(skill -> skill.trigger().equals("cast"))) {
            if (!automatic) player.sendMessage("当前职业还没有配置主动技能。");
            return;
        }
        // Record even a full hotbar, so logging in never keeps trying to occupy a space the player
        // freed.
        player.getPersistentDataContainer()
                .set(hotbarInitialized, PersistentDataType.BYTE, (byte) 1);
        var empty = new ArrayList<Integer>();
        var locations = new HashMap<Integer, Integer>();
        // Prefer a card already on the hotbar when the player has more than one copy.
        for (int i = 0; i < inventory.getSize(); i++) {
            ItemStack item = inventory.getItem(i);
            if (i < 9 && (item == null || item.getType().isAir())) empty.add(i);
            int slot = cardSlot(item);
            if (slot != 0) locations.putIfAbsent(slot, i);
        }
        var missing = new ArrayList<Integer>();
        for (int slot = 1; slot <= 4; slot++) {
            if (definition.baseId(slot) != null && locations.getOrDefault(slot, 9) >= 9)
                missing.add(slot);
        }
        if (missing.size() > empty.size()) {
            player.sendMessage(
                    "请再腾出 " + (missing.size() - empty.size()) + " 格快捷栏，然后用 /mobcore hotbar 领取技能。");
            return;
        }
        for (int i = 0; i < missing.size(); i++) {
            int slot = missing.get(i);
            Integer existing = locations.get(slot);
            ItemStack card;
            if (existing == null) {
                card = new ItemStack(CARD);
                card.editMeta(
                        meta -> {
                            meta.getPersistentDataContainer()
                                    .set(binding, PersistentDataType.INTEGER, slot);
                            meta.setMaxStackSize(1);
                        });
            } else {
                card = inventory.getItem(existing);
                inventory.clear(existing);
            }
            inventory.setItem(empty.get(i), card);
        }
        refresh(player);
        player.sendMessage("快捷栏已就绪。选择技能物品并按右键施放。使用 /mobcore icons 查看被动和变招。");
    }

    void refresh(Player player) {
        if (core.catalog() != lastCatalog) {
            lastCatalog = core.catalog();
            revision = UUID.randomUUID().toString();
        }
        if (player.getOpenInventory().getTopInventory().getHolder() instanceof Gallery gallery
                && (!gallery.profession.equals(core.state().profession(player))
                        || gallery.catalog != lastCatalog)) player.closeInventory();
        var inventory = player.getInventory();
        var def = core.state().definition(player);
        var profession = core.state().profession(player);
        boolean pack = packed(player);
        for (int i = 0; i < inventory.getSize(); i++) {
            ItemStack item = inventory.getItem(i);
            int slot = input(player, item);
            if (slot == 0) continue;
            String id = core.engine().activeSkillId(player, slot);
            Model.Skill skill = id == null ? null : def.skills().get(id);
            int rank = id == null ? 0 : core.state().rank(player, id);
            boolean wand = isFocus(item);
            String stamp =
                    revision
                            + "/"
                            + profession
                            + "/"
                            + id
                            + "/"
                            + slot
                            + "/"
                            + rank
                            + "/"
                            + pack
                            + "/"
                            + wand;
            if (!stamp.equals(
                    item.getPersistentDataContainer().get(appearance, PersistentDataType.STRING))) {
                item.editMeta(
                        meta -> {
                            draw(meta, profession, id, skill, slot, rank, pack, wand);
                            if (skill != null) {
                                var cooldown = meta.getUseCooldown();
                                cooldown.setCooldownSeconds(1f);
                                cooldown.setCooldownGroup(
                                        new NamespacedKey(
                                                core, "cooldown/" + profession + "/" + id));
                                meta.setUseCooldown(cooldown);
                            } else meta.setUseCooldown(null);
                            meta.getPersistentDataContainer()
                                    .set(appearance, PersistentDataType.STRING, stamp);
                        });
                inventory.setItem(i, item);
            }
            if (skill != null) {
                int left = core.engine().cooldownTicks(player, id);
                if (Math.abs(player.getCooldown(item) - left) > 1) player.setCooldown(item, left);
            }
        }
    }

    private void draw(
            ItemMeta meta,
            String profession,
            String id,
            Model.Skill skill,
            int slot,
            int rank,
            boolean pack,
            boolean wand) {
        String path = profession + "/" + id;
        NamespacedKey model =
                pack && skill != null && models.contains(path)
                        ? new NamespacedKey("mobarena", "skill/" + path)
                        : NamespacedKey.minecraft(wand ? "blaze_rod" : VANILLA[slot]);
        meta.setItemModel(model);
        String name = skill == null ? "未配置技能" : skill.name();
        meta.displayName(Component.text((wand ? "施法杖 · " : "") + SLOTS[slot] + " · " + name));
        var lines = new ArrayList<Component>();
        if (skill != null) {
            lines.add(
                    Component.text(
                            skill.trigger().equals("variant")
                                    ? "状态变招"
                                    : (slot == 0 ? "被动技能" : "主动技能")));
            lines.add(Component.text(rank == 0 ? "尚未解锁" : "当前 " + rank + " 阶"));
            // Inventory tooltips do not wrap automatically in the vanilla client.
            int[] points = skill.description().codePoints().toArray();
            for (int i = 0; i < points.length; i += 24)
                lines.add(Component.text(new String(points, i, Math.min(24, points.length - i))));
            if (slot > 0)
                lines.add(Component.text("基础冷却 " + skill.cooldown() + " 秒 · 消耗 " + skill.cost()));
        }
        if (wand) lines.add(Component.text("F 切换，潜行 + F 反向切换，右键施放"));
        meta.lore(lines);
    }

    void icons(Player p, String[] args) {
        if (args.length > 2)
            throw new IllegalArgumentException("用法 /mobcore icons [local|auto|页码]");
        if (args.length == 2 && Set.of("local", "auto").contains(args[1])) {
            if (args[1].equals("local"))
                p.getPersistentDataContainer().set(localPack, PersistentDataType.BYTE, (byte) 1);
            else p.getPersistentDataContainer().remove(localPack);
            refresh(p);
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof Gallery gallery)
                gallery.fill(p);
            p.sendMessage(args[1].equals("local") ? "已使用本地安装的技能图标包。" : "已切回自动识别服务器图标包。");
            return;
        }
        var def = core.state().definition(p);
        if (def == null) throw new IllegalArgumentException("请先装备一个职业。");
        int page = 1;
        if (args.length == 2) {
            try {
                page = Integer.parseInt(args[1]);
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("用法 /mobcore icons [local|auto|页码]");
            }
        }
        var entries = new ArrayList<>(def.skills().entrySet());
        entries.sort(
                Comparator.comparingInt((Map.Entry<String, Model.Skill> e) -> e.getValue().slot())
                        .thenComparing(e -> e.getValue().trigger().equals("variant")));
        int pages = Math.max(1, (entries.size() + 53) / 54);
        if (page < 1 || page > pages) throw new IllegalArgumentException("图鉴页码范围 1–" + pages);
        var range = entries.subList((page - 1) * 54, Math.min(page * 54, entries.size()));
        Gallery gallery = new Gallery(core.state().profession(p), def.name(), List.copyOf(range));
        gallery.fill(p);
        p.openInventory(gallery.inventory);
        if (pages > 1) p.sendMessage("图鉴第 " + page + "/" + pages + " 页。使用 /mobcore icons <页码> 翻页。");
    }

    private final class Gallery implements InventoryHolder {
        private final String profession;
        private final Model.Catalog catalog = core.catalog();
        private final List<Map.Entry<String, Model.Skill>> entries;
        private final Inventory inventory;

        Gallery(String profession, String name, List<Map.Entry<String, Model.Skill>> entries) {
            this.profession = profession;
            this.entries = entries;
            int rows = Math.max(1, (entries.size() + 8) / 9);
            inventory = Bukkit.createInventory(this, rows * 9, Component.text(name + " · 技能图鉴"));
        }

        private void fill(Player p) {
            for (int i = 0; i < entries.size(); i++) {
                var entry = entries.get(i);
                var skill = entry.getValue();
                ItemStack item = new ItemStack(CARD);
                item.editMeta(
                        meta ->
                                draw(
                                        meta,
                                        profession,
                                        entry.getKey(),
                                        skill,
                                        skill.slot(),
                                        core.state().rank(p, entry.getKey()),
                                        packed(p),
                                        false));
                inventory.setItem(i, item);
            }
        }

        public Inventory getInventory() {
            return inventory;
        }
    }

    void close() {
        for (Player player : Bukkit.getOnlinePlayers())
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof Gallery)
                player.closeInventory();
        loaded.clear();
        firstEquip.clear();
        changed.clear();
    }

    @EventHandler
    public void galleryClick(InventoryClickEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Gallery)
            event.setCancelled(true);
    }

    @EventHandler
    public void galleryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Gallery)
            event.setCancelled(true);
    }
}
