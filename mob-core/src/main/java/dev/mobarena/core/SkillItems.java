package dev.mobarena.core;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;

import net.kyori.adventure.text.Component;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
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
    private final NamespacedKey focus, selected, binding, appearance, localPack;
    private final Set<String> models;
    // A status can arrive during login before PlayerJoinEvent, or on a connection that never joins.
    private final Map<UUID, WeakReference<Player>> loaded = new WeakHashMap<>();
    private final Set<Player> firstEquip = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<Player> changed = Collections.newSetFromMap(new IdentityHashMap<>());
    private final FixedHotbar bar;

    private record Aim(int slot, String id) {}

    private final Map<Player, Aim> aiming = new IdentityHashMap<>();
    private final Map<Player, Integer> returnAfterSelection = new IdentityHashMap<>();
    private final Map<Player, Long> nextDigit = new IdentityHashMap<>();
    private final Map<Player, Integer> lastConfirm = new IdentityHashMap<>();
    private long ticks;
    private Model.Catalog lastCatalog;
    private String revision;

    SkillItems(MobCorePlugin core) throws IOException {
        this.core = core;
        focus = new NamespacedKey(core, "focus");
        selected = new NamespacedKey(core, "active-slot");
        binding = new NamespacedKey(core, "skill-slot");
        appearance = new NamespacedKey(core, "skill-appearance");
        localPack = new NamespacedKey(core, "local-skill-pack");
        bar = new FixedHotbar(core);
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
        firstEquip.add(p);
        aiming.remove(p);
    }

    private void tick() {
        // Shop equips can fire from an inventory click. Apply grants only after the transaction
        // returns.
        ticks++;
        for (var row : List.copyOf(returnAfterSelection.entrySet())) {
            Player p = row.getKey();
            if (p.isOnline() && p.getInventory().getHeldItemSlot() == row.getValue()) back(p);
        }
        returnAfterSelection.clear();
        if (!firstEquip.isEmpty()) {
            var pending = List.copyOf(firstEquip);
            firstEquip.clear();
            for (Player p : pending) {
                if (p.isOnline() && !p.isDead()) {
                    refresh(p);
                    // A previously selected spell is never armed across class selection or respawn.
                    if (bar.reserved(p)) back(p);
                }
            }
        }
        for (Player p : List.copyOf(aiming.keySet())) {
            Aim aim = aiming.get(p);
            if (!p.isOnline() || p.isDead() || p.getInventory().getHeldItemSlot() != aim.slot()) {
                aiming.remove(p);
            } else if (!aim.id().equals(core.engine().activeSkillId(p, aim.slot()))
                    || core.engine().cooldownTicks(p, aim.id()) > 0) {
                back(p);
            } else if (ticks % 4 == 0) core.engine().previewAim(p, aim.slot());
        }
        nextDigit.forEach(
                (p, time) -> {
                    if (time <= ticks) changed.add(p);
                });
        var players = List.copyOf(ticks % 20 == 0 ? Bukkit.getOnlinePlayers() : changed);
        changed.clear();
        for (Player p : players) if (p.isOnline() && !p.isDead()) refresh(p);
    }

    private void back(Player player) {
        aiming.remove(player);
        player.getInventory().setHeldItemSlot(0);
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
        clearInput(p);
        bar.release(p);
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

    void hotbar(Player player) {
        refresh(player);
        back(player);
        player.sendMessage("固定职业栏已就绪。1 普攻，2–5 主动技能，6 被动。");
    }

    private static String weaponName(String id) {
        return switch (id) {
            case "skeleton" -> "白骨弓";
            case "zombie" -> "尸爪";
            case "creeper" -> "火药撞角";
            case "ender_dragon" -> "黑曜龙爪";
            case "wither" -> "凋骨爪";
            case "elder_guardian" -> "海晶棘";
            case "warden" -> "幽匿重爪";
            default -> "职业武器";
        };
    }

    private static String weaponModel(String id) {
        return switch (id) {
            case "skeleton" -> "bow";
            case "zombie" -> "rotten_flesh";
            case "creeper" -> "gunpowder";
            case "ender_dragon" -> "dragon_breath";
            case "wither" -> "wither_skeleton_skull";
            case "elder_guardian" -> "prismarine_shard";
            case "warden" -> "echo_shard";
            default -> "iron_sword";
        };
    }

    private ItemStack shell(int position) {
        ItemStack item = new ItemStack(position == 0 ? Material.STICK : CARD);
        item.editMeta(
                meta -> {
                    meta.getPersistentDataContainer()
                            .set(bar.position, PersistentDataType.INTEGER, position);
                    meta.setMaxStackSize(1);
                });
        return item;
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
        nextDigit.remove(player);
        if (def == null) {
            aiming.remove(player);
            bar.release(player);
            return;
        }
        boolean first = bar.ensure(player, this::shell);
        if (first) {
            back(player);
            player.sendMessage("职业栏已装备。1 普攻，2–5 主动技能，6 被动。原栏物品已暂存，卸职时归还。");
        }
        boolean pack = packed(player);
        ItemStack weapon = inventory.getItem(0);
        Model.Weapon configured = def.weapon();
        String weaponStamp = revision + "/weapon/" + profession;
        if (!weaponStamp.equals(
                weapon.getPersistentDataContainer().get(appearance, PersistentDataType.STRING))) {
            weapon.editMeta(
                    meta -> {
                        meta.setItemModel(NamespacedKey.minecraft(configured == null ? weaponModel(profession) : configured.model()));
                        meta.displayName(Component.text((configured == null ? weaponName(profession) : configured.name()) + " · 普通攻击"));
                        meta.lore(
                                List.of(
                                        Component.text(
                                                ranged(player)
                                                        ? "右键发射职业箭矢，无需弹药。"
                                                        : "左键近战，按职业攻击力与攻速结算。")));
                        meta.getPersistentDataContainer()
                                .set(appearance, PersistentDataType.STRING, weaponStamp);
                    });
            inventory.setItem(0, weapon);
        }
        String passive =
                def.skills().entrySet().stream()
                        .filter(e -> e.getValue().slot() == 0)
                        .map(Map.Entry::getKey)
                        .findFirst()
                        .orElse(null);
        // The wand and unbound 0.3.1 cards remain usable outside the dedicated six positions.
        for (int i = 1; i < inventory.getSize(); i++) {
            ItemStack item = inventory.getItem(i);
            if (i >= FixedHotbar.SIZE && bar.position(item) >= 0) {
                // A creative clone or a foreign plugin copied a transient kit item outside the bar.
                inventory.clear(i);
                continue;
            }
            int slot = i == 5 ? 0 : (i < FixedHotbar.SIZE ? i : input(player, item));
            if (i >= FixedHotbar.SIZE && slot == 0) continue;
            String id = slot == 0 ? passive : core.engine().activeSkillId(player, slot);
            Model.Skill skill = id == null ? null : def.skills().get(id);
            int rank = id == null ? 0 : core.state().rank(player, id);
            int left = id == null ? 0 : core.engine().cooldownTicks(player, id);
            int seconds = (int) ((left + 19L) / 20);
            if (left > 0) nextDigit.merge(player, ticks + (left - 1) % 20 + 1, Math::min);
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
                            + wand
                            + "/"
                            + seconds;
            if (!stamp.equals(
                    item.getPersistentDataContainer().get(appearance, PersistentDataType.STRING))) {
                item.editMeta(
                        meta -> {
                            draw(meta, profession, id, skill, slot, rank, pack, wand, seconds);
                            // Old 0.3.1 cards used the native grey cooldown overlay.
                            meta.setUseCooldown(null);
                            meta.getPersistentDataContainer()
                                    .set(appearance, PersistentDataType.STRING, stamp);
                        });
                inventory.setItem(i, item);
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
            boolean wand,
            int seconds) {
        String path = profession + "/" + id;
        NamespacedKey model;
        if (pack && seconds > 0) model = new NamespacedKey("mobarena", "hud/cooldown");
        else if (pack && skill != null)
            model =
                    new NamespacedKey(
                            "mobarena", models.contains(path) ? "skill/" + path : "hud/skill");
        else model = NamespacedKey.minecraft(wand ? "blaze_rod" : VANILLA[slot]);
        meta.setItemModel(model);
        var data = meta.getCustomModelDataComponent();
        data.setFloats(
                List.of(
                        (float) Math.clamp(rank - 1, 0, 3),
                        (float) seconds,
                        (float) (seconds % 10),
                        (float) (seconds / 10 % 10),
                        (float) (seconds / 100 % 10),
                        (float) (seconds / 1000 % 10),
                        (float) (seconds / 10000 % 10)));
        meta.setCustomModelDataComponent(data);
        String name = skill == null ? "未配置技能" : skill.name();
        meta.displayName(
                Component.text(
                        (wand ? "施法杖 · " : "")
                                + SLOTS[slot]
                                + " · "
                                + name
                                + (seconds > 0 ? " · " + seconds + " 秒" : "")));
        var lines = new ArrayList<Component>();
        if (skill != null) {
            lines.add(
                    Component.text(
                            slot == 0
                                    ? "被动技能"
                                    : switch (skill.input()) {
                                        case "instant_buff" -> "切换即施放 · 自身增益";
                                        case "instant_area" -> "切换即施放 · 范围或条件技能";
                                        default -> "切换瞄准 · 右键确认";
                                    }));
            lines.add(Component.text(rank == 0 ? "尚未解锁" : "当前 " + rank + " 阶"));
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
                                        false,
                                        0));
                inventory.setItem(i, item);
            }
        }

        public Inventory getInventory() {
            return inventory;
        }
    }

    void close() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof Gallery)
                player.closeInventory();
            bar.release(player);
        }
        aiming.clear();
        returnAfterSelection.clear();
        nextDigit.clear();
        lastConfirm.clear();
        loaded.clear();
        firstEquip.clear();
        changed.clear();
    }

    private void clearInput(Player p) {
        aiming.remove(p);
        returnAfterSelection.remove(p);
        nextDigit.remove(p);
        lastConfirm.remove(p);
        changed.remove(p);
        firstEquip.remove(p);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void select(PlayerItemHeldEvent e) {
        Player p = e.getPlayer();
        aiming.remove(p);
        returnAfterSelection.remove(p);
        int cell = e.getNewSlot();
        if (!bar.reserved(p)
                || core.state().definition(p) == null
                || cell == 0
                || cell >= FixedHotbar.SIZE) return;
        if (bar.position(p.getInventory().getItem(cell)) != cell) return;
        if (cell == 5) {
            returnAfterSelection.put(p, cell);
            p.sendActionBar(Component.text("被动自动触发，打开背包查看说明。"));
            return;
        }
        String id = core.engine().activeSkillId(p, cell);
        var skill = id == null ? null : core.state().definition(p).skills().get(id);
        if (skill != null
                && skill.input().equals("aimed")
                && core.state().rank(p, id) > 0
                && core.engine().cooldownTicks(p, id) == 0) {
            aiming.put(p, new Aim(cell, id));
            core.engine().previewAim(p, cell);
            p.sendActionBar(Component.text(skill.name() + " · 右键施放，切换栏位取消"));
            return;
        }
        // Bukkit installs the newly selected slot after returning from this event.
        // Return on the next tick only if the player hasn't made another selection.
        returnAfterSelection.put(p, cell);
        p.sendActionBar(Component.text(core.engine().cast(p, Integer.toString(cell))));
    }

    private boolean ranged(Player player) {
        var profession = core.state().definition(player);
        if (profession == null) return false;
        return profession.weapon() != null ? profession.weapon().mode().equals("arrow")
                : core.state().profession(player).equals("skeleton");
    }

    private void confirm(Player p, int cell) {
        if (cell == 0) {
            if (!ranged(p)) return;
            if (Objects.equals(
                    lastConfirm.put(p, Bukkit.getCurrentTick()), Bukkit.getCurrentTick())) return;
            p.launchProjectile(
                    Arrow.class,
                    p.getEyeLocation().getDirection().multiply(3),
                    arrow -> {
                        arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
                        arrow.setPersistent(false);
                    });
            return;
        }
        Aim aim = aiming.remove(p);
        if (aim != null
                && aim.slot() == cell
                && aim.id().equals(core.engine().activeSkillId(p, cell))) {
            lastConfirm.put(p, Bukkit.getCurrentTick());
            p.sendActionBar(Component.text(core.engine().cast(p, Integer.toString(cell))));
            back(p);
        }
    }

    @EventHandler
    public void use(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK)
            return;
        Player p = e.getPlayer();
        int cell = bar.position(e.getItem());
        if (cell < 0) return;
        if (e.getHand() != EquipmentSlot.HAND
                || !bar.reserved(p)
                || p.getInventory().getHeldItemSlot() != cell) {
            e.setUseItemInHand(Event.Result.DENY);
            return;
        }
        if (cell == 0 && !ranged(p)) {
            // A melee weapon can still open doors, chests, or a bound shop.
            e.setUseItemInHand(Event.Result.DENY);
            return;
        }
        if (e.getAction() == Action.RIGHT_CLICK_BLOCK && e.useItemInHand() == Event.Result.DENY)
            return;
        e.setCancelled(true);
        confirm(p, cell);
    }

    @EventHandler(ignoreCancelled = true)
    public void useEntity(PlayerInteractEntityEvent e) {
        Player p = e.getPlayer();
        int cell = bar.position(p.getInventory().getItem(e.getHand()));
        if (cell < 0) return;
        // Prevent a bound object being handed to an allay, stand, or item frame.
        e.setCancelled(true);
        if (e.getHand() == EquipmentSlot.HAND
                && bar.reserved(p)
                && p.getInventory().getHeldItemSlot() == cell) confirm(p, cell);
    }

    @EventHandler(ignoreCancelled = true)
    public void useAtEntity(PlayerInteractAtEntityEvent e) {
        useEntity(e);
    }

    @EventHandler(ignoreCancelled = true)
    public void giveArmorStand(PlayerArmorStandManipulateEvent e) {
        if (bar.position(e.getPlayerItem()) >= 0) e.setCancelled(true);
    }

    @EventHandler
    public void changeWorld(PlayerChangedWorldEvent e) {
        Player player = e.getPlayer();
        if (aiming.containsKey(player)) back(player);
        returnAfterSelection.remove(player);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void attackWithCard(PrePlayerAttackEntityEvent e) {
        int position = bar.position(e.getPlayer().getInventory().getItemInMainHand());
        if (position > 0) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void swap(PlayerSwapHandItemsEvent e) {
        if (bar.position(e.getMainHandItem()) >= 0 || bar.position(e.getOffHandItem()) >= 0)
            e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void drop(PlayerDropItemEvent e) {
        if (bar.position(e.getItemDrop().getItemStack()) >= 0) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void prepareDeath(PlayerDeathEvent e) {
        clearInput(e.getEntity());
        bar.prepareDeath(e);
        changed(e.getEntity());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void finishDeath(PlayerDeathEvent e) {
        bar.finishDeath(e);
    }

    @EventHandler
    public void galleryClick(InventoryClickEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Gallery
                || bar.position(e.getCurrentItem()) >= 0
                || bar.position(e.getCursor()) >= 0) {
            e.setCancelled(true);
            return;
        }
        if (!(e.getWhoClicked() instanceof Player p) || !bar.reserved(p)) return;
        int hotkey = e.getHotbarButton();
        if ((hotkey >= 0 && hotkey < FixedHotbar.SIZE)
                || (p.getInventory().equals(e.getClickedInventory())
                        && e.getSlot() >= 0
                        && e.getSlot() < FixedHotbar.SIZE)) e.setCancelled(true);
    }

    @EventHandler
    public void galleryDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Gallery
                || bar.position(e.getOldCursor()) >= 0) {
            e.setCancelled(true);
            return;
        }
        if (!(e.getWhoClicked() instanceof Player p) || !bar.reserved(p)) return;
        for (int raw : e.getRawSlots()) {
            if (p.getInventory().equals(e.getView().getInventory(raw))
                    && e.getView().convertSlot(raw) < FixedHotbar.SIZE) {
                e.setCancelled(true);
                return;
            }
        }
    }
}
