package dev.mobarena.core;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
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
    private static final Material CARD = Material.KNOWLEDGE_BOOK;
    private final MobCorePlugin core;
    final HeroSelection heroes;
    private final NamespacedKey focus, selected, binding, appearance, localPack, handWeapon;
    private final Set<String> models, handWeapons;
    // A status can arrive during login before PlayerJoinEvent, or on a connection that never joins.
    private final Map<UUID, WeakReference<Player>> loaded = new WeakHashMap<>();
    private final Set<Player> firstEquip = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<Player> changed = Collections.newSetFromMap(new IdentityHashMap<>());
    private final FixedHotbar bar;

    private record Aim(int slot, String id, AimOverlay overlay, long started) {}

    private record Selection(int cell, boolean sprintKey, boolean clicked) {}

    private final Map<Player, Selection> selections = new IdentityHashMap<>();

    private final Map<Player, Aim> aiming = new IdentityHashMap<>();
    private final Map<Player, Long> nextDigit = new IdentityHashMap<>();
    private final Map<Player, Integer> lastConfirm = new IdentityHashMap<>();
    private final Map<Player, Long> swingUntil = new IdentityHashMap<>();
    private final Map<Player, Boolean> operatorState = new IdentityHashMap<>();
    private final Set<Player> checkingPermissions = Collections.newSetFromMap(new IdentityHashMap<>());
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
        heroes = new HeroSelection(core, this);
        handWeapon = new NamespacedKey(core, "hand-weapon");
        models = index(core, "skill-icons.txt");
        handWeapons = index(core, "hand-weapons.txt");
        Bukkit.getPluginManager().registerEvents(this, core);
        Bukkit.getScheduler().runTaskTimer(core, this::tick, 1L, 1L);
    }

    private static Set<String> index(MobCorePlugin core, String name) throws IOException {
        try (var stream = Objects.requireNonNull(core.getResource(name), name);
             var input = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            return Set.copyOf(input.lines().filter(line -> !line.isBlank()).toList());
        }
    }

    void changed(Player player) {
        changed.add(player);
    }

    void equipped(Player p) {
        operatorState.putIfAbsent(p, p.isOp());
        swingUntil.remove(p);
        selections.remove(p);
        changed(p);
        firstEquip.add(p);
        cancelAim(p);
    }

    boolean checkPermissionChanges(Player player) {
        // Shop equip events are synchronous; an external listener may query this guard again.
        if (!checkingPermissions.add(player)) return false;
        try {
            boolean operator = player.isOp();
            Boolean previous = operatorState.get(player);
            if (previous != null && previous != operator) {
                clearInput(player);
                heroes.permissionsChanged(player);
                if (!operator) core.revalidateSelection(player);
                changed(player);
            }
            operatorState.put(player, operator);
            return core.state().definition(player) != null;
        } finally {
            checkingPermissions.remove(player);
        }
    }

    private void tick() {
        // Shop equips can fire from an inventory click. Apply grants only after the transaction
        // returns.
        ticks++;
        swingUntil.entrySet().removeIf(entry -> {
            if (entry.getValue() > ticks) return false;
            changed.add(entry.getKey());
            return true;
        });
        for (Player p : List.copyOf(selections.keySet())) {
            var input = selections.remove(p);
            if (input != null && p.isOnline() && !p.isDead()
                    && p.getInventory().getHeldItemSlot() == input.cell()
                    && core.state().definition(p) != null && bar.reserved(p)) {
                handleSelection(p, input);
            }
        }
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
            // Stagger four-tick samples by the frame where each player armed their card.
            // Slot, death, world and disconnect events cancel their overlay immediately.
            if (aim == null || ticks == aim.started() || (ticks - aim.started()) % 4 != 0) continue;
            if (!p.isOnline() || p.isDead() || p.getInventory().getHeldItemSlot() != aim.slot()) {
                cancelAim(p);
            } else if (!aim.id().equals(core.engine().activeSkillId(p, aim.slot()))) {
                back(p);
            } else repaintAim(p, aim);
        }
        nextDigit.forEach(
                (p, time) -> {
                    if (time <= ticks) changed.add(p);
                });
        var players = List.copyOf(ticks % 20 == 0 ? Bukkit.getOnlinePlayers() : changed);
        changed.clear();
        for (Player p : players) if (p.isOnline() && !p.isDead()) refresh(p);
    }

    private Aim cancelAim(Player player) {
        Aim aim = aiming.remove(player);
        if (aim != null) aim.overlay().close();
        return aim;
    }

    private void repaintAim(Player player, Aim aim) {
        aim.overlay().begin(packed(player));
        try {
            core.engine().previewAim(player, aim.id(), aim.overlay());
        } finally {
            aim.overlay().finish();
        }
    }

    private void back(Player player) {
        cancelAim(player);
        player.getInventory().setHeldItemSlot(0);
    }

    boolean storedSelector(Player player) { return bar.stores(player, heroes::isSelector); }

    boolean stockHero(String id) {
        var hero = core.catalog().professions().get(id);
        return hero != null && hero.skills().keySet().stream().anyMatch(skill -> models.contains(id + "/" + skill));
    }

    NamespacedKey menuSkillModel(String hero, String skill) {
        String path = hero + "/" + skill;
        return new NamespacedKey("mobarena", models.contains(path) ? "skill/" + path : "hud/skill");
    }

    boolean packed(Player p) {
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
        operatorState.remove(p);
        checkingPermissions.remove(p);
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
        ItemStack item = new ItemStack(position == FixedHotbar.TRAINING_SLOT ? Material.AMETHYST_SHARD
                : position == FixedHotbar.EXIT_SLOT ? Material.OAK_DOOR : position == 0 ? Material.STICK : CARD);
        item.editMeta(
                meta -> {
                    meta.getPersistentDataContainer()
                            .set(bar.position, PersistentDataType.INTEGER, position);
                    meta.setMaxStackSize(1);
                });
        return item;
    }

    private static Component trainingLine(String text, int color) {
        return Component.text(text, TextColor.color(color)).decoration(TextDecoration.ITALIC, false);
    }

    void refresh(Player player) {
        checkPermissionChanges(player);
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
            cancelAim(player);
            bar.release(player);
            return;
        }
        boolean first = bar.ensure(player, this::shell);
        if (first) {
            back(player);
            player.sendMessage("职业栏已装备。1 普攻，2–5 主动技能，6 被动。原栏物品已暂存，卸职时归还。");
        }
        boolean pack = packed(player);
        if (player.isOp()) {
            ItemStack token = inventory.getItem(FixedHotbar.TRAINING_SLOT);
            String stamp = revision + "/training/" + pack;
            if (!stamp.equals(token.getPersistentDataContainer().get(appearance, PersistentDataType.STRING))) {
                token.editMeta(meta -> {
                    meta.displayName(trainingLine("晋阶徽印", 0xF4CF75));
                    meta.lore(List.of(trainingLine("训练道具  ·  OP 专用", 0x83C7BC),
                            trainingLine("右键打开英雄面板，可浏览或提升当前英雄等级。", 0xE3DDD0),
                            trainingLine("按住疾跑键（默认 Ctrl）切换技能格加点。", 0xB9B2A3)));
                    meta.setItemModel(pack ? new NamespacedKey("mobarena", "hud/level_token")
                            : NamespacedKey.minecraft("amethyst_shard"));
                    meta.getPersistentDataContainer().set(appearance, PersistentDataType.STRING, stamp);
                });
                inventory.setItem(FixedHotbar.TRAINING_SLOT, token);
            }
            ItemStack exit = inventory.getItem(FixedHotbar.EXIT_SLOT);
            String exitStamp = revision + "/exit/" + pack;
            if (!exitStamp.equals(exit.getPersistentDataContainer().get(appearance, PersistentDataType.STRING))) {
                exit.editMeta(meta -> {
                    meta.displayName(trainingLine("退出英雄", 0xE7B090));
                    meta.lore(List.of(trainingLine("右键卸下英雄，取回之前的快捷栏物品。", 0xC4CFCA)));
                    meta.setItemModel(pack ? new NamespacedKey("mobarena", "roster/exit") : NamespacedKey.minecraft("oak_door"));
                    meta.getPersistentDataContainer().set(appearance, PersistentDataType.STRING, exitStamp);
                });
                inventory.setItem(FixedHotbar.EXIT_SLOT, exit);
            }
        }
        ItemStack weapon = inventory.getItem(0);
        Model.Weapon configured = def.weapon();
        double reach = core.state().attackRange(player);
        String vanillaModel = configured == null ? weaponModel(profession) : configured.model();
        String hand = weaponArt(profession, vanillaModel);
        String phase = weaponPhase(player);
        String weaponStamp = revision + "/weapon/" + profession + "/" + reach;
        List<String> appearanceState = List.of(hand, phase);
        if (!weaponStamp.equals(
                weapon.getPersistentDataContainer().get(appearance, PersistentDataType.STRING))) {
            weapon.editMeta(
                    meta -> {
                        meta.setItemModel(NamespacedKey.minecraft(vanillaModel));
                        setHand(meta, appearanceState);
                        meta.displayName(Component.text((configured == null ? weaponName(profession) : configured.name()) + " · 普通攻击"));
                        meta.lore(
                                List.of(
                                        Component.text(
                                                core.state().ranged(player)
                                                        ? "右键直射 · 无需弹药"
                                                        : "左键近战"),
                                        Component.text("攻击范围  " + java.math.BigDecimal.valueOf(reach)
                                                .setScale(2, java.math.RoundingMode.HALF_UP)
                                                .stripTrailingZeros().toPlainString() + " 格")));
                        meta.getPersistentDataContainer()
                                .set(appearance, PersistentDataType.STRING, weaponStamp);
                    });
            inventory.setItem(0, weapon);
        } else if (updateHand(weapon, appearanceState)) {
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
            if ((i == FixedHotbar.TRAINING_SLOT || i == FixedHotbar.EXIT_SLOT) && player.isOp() && bar.position(item) == i) continue;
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
                            draw(meta, profession, id, skill, slot, rank, pack, wand, seconds, phase);
                            // Old 0.3.1 cards used the native grey cooldown overlay.
                            meta.setUseCooldown(null);
                            meta.getPersistentDataContainer()
                                    .set(appearance, PersistentDataType.STRING, stamp);
                        });
                inventory.setItem(i, item);
            } else if (updateHand(item, appearanceState)) {
                inventory.setItem(i, item);
            }
        }
    }

    private String weaponArt(String profession, String vanillaModel) {
        return handWeapons.contains(profession + "/" + vanillaModel)
                ? "mobarena:weapon/" + profession : vanillaModel;
    }

    private String weaponPhase(Player player) {
        boolean charged = core.engine().weaponEmpowered(player);
        if (swingUntil.containsKey(player)) return charged ? "charged_attack" : "attack";
        return charged ? "charged" : "idle";
    }

    private static void setHand(ItemMeta meta, List<String> state) {
        var data = meta.getCustomModelDataComponent();
        data.setStrings(state);
        meta.setCustomModelDataComponent(data);
    }

    private static boolean updateHand(ItemStack item, List<String> state) {
        var data = item.getData(io.papermc.paper.datacomponent.DataComponentTypes.CUSTOM_MODEL_DATA);
        if (data != null && data.strings().equals(state)) return false;
        item.editMeta(meta -> setHand(meta, state));
        return true;
    }

    private void attackFlash(Player player) {
        swingUntil.put(player, ticks + 6);
        changed(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void meleeSwing(PlayerAnimationEvent event) {
        Player p = event.getPlayer();
        if (event.getAnimationType() == PlayerAnimationType.ARM_SWING
                && p.getInventory().getHeldItemSlot() == 0 && bar.reserved(p)
                && !core.state().ranged(p)) attackFlash(p);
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
            int seconds, String weaponPhase) {
        String path = profession + "/" + id;
        var def = core.catalog().professions().get(profession);
        String hand = def.weapon() == null ? weaponModel(profession) : def.weapon().model();
        // A map may introduce a vanilla weapon outside the bundled hand-model index.
        // Its native item model still gives it the same hand as the basic attack.
        boolean styled = pack && handWeapons.contains(hand);
        NamespacedKey model;
        if (styled && seconds > 0) model = new NamespacedKey("mobarena", "hud/cooldown");
        else if (styled && skill != null)
            model =
                    new NamespacedKey(
                            "mobarena", models.contains(path) ? "skill/" + path : "hud/skill");
        else model = NamespacedKey.minecraft(hand);
        meta.setItemModel(model);
        var data = meta.getCustomModelDataComponent();
        data.setStrings(List.of(weaponArt(profession, hand), weaponPhase));
        meta.getPersistentDataContainer().set(handWeapon, PersistentDataType.STRING, hand);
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
        SkillTooltip.render(meta, core.catalog().professions().get(profession), skill, slot,
                rank, pack, wand, seconds);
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
                                        0, "idle"));
                inventory.setItem(i, item);
            }
        }

        public Inventory getInventory() {
            return inventory;
        }
    }

    void close() {
        heroes.close();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof Gallery)
                player.closeInventory();
            bar.release(player);
        }
        for (Player player : List.copyOf(aiming.keySet())) cancelAim(player);
        selections.clear();
        nextDigit.clear();
        lastConfirm.clear();
        operatorState.clear();
        checkingPermissions.clear();
        loaded.clear();
        firstEquip.clear();
        changed.clear();
    }

    private void clearInput(Player p) {
        cancelAim(p);
        selections.remove(p);
        nextDigit.remove(p);
        lastConfirm.remove(p);
        swingUntil.remove(p);
        changed.remove(p);
        firstEquip.remove(p);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void select(PlayerItemHeldEvent e) {
        Player p = e.getPlayer();
        cancelAim(p);
        selections.remove(p);
        int cell = e.getNewSlot();
        if (!bar.reserved(p)
                || core.state().definition(p) == null
                || cell == 0
                || cell >= FixedHotbar.SIZE) return;
        if (bar.position(p.getInventory().getItem(cell)) != cell) return;
        // Input and held-slot updates are separate packets. Wait one server tick so a sprint-key
        // packet sent in the same client tick can arrive even when the player is standing still.
        selections.put(p, new Selection(cell, p.getCurrentInput().isSprint(), false));
    }

    @EventHandler
    public void inputChanged(PlayerInputEvent event) {
        if (event.getInput().isSprint()) selections.computeIfPresent(event.getPlayer(),
                (p, selection) -> new Selection(selection.cell(), true, selection.clicked()));
    }

    private void handleSelection(Player p, Selection input) {
        if (!checkPermissionChanges(p)) return;
        int cell = input.cell();
        if (input.sprintKey() || p.getCurrentInput().isSprint()) {
            var kit = core.state().definition(p);
            String id = cell == 5 ? kit.skills().entrySet().stream()
                    .filter(entry -> entry.getValue().slot() == 0).map(Map.Entry::getKey).findFirst().orElse(null)
                    : core.engine().activeSkillId(p, cell);
            String result = id == null ? "此栏没有技能。" : core.state().upgrade(p, id);
            core.hint(p, result);
            changed(p);
            back(p);
            return;
        }
        if (cell == 5) {
            back(p);
            core.hint(p, "被动自动触发，打开背包查看说明。");
            return;
        }
        String id = core.engine().activeSkillId(p, cell);
        var skill = id == null ? null : core.state().definition(p).skills().get(id);
        if (skill == null) {
            back(p);
            return;
        }
        var aim = new Aim(cell, id, new AimOverlay(core, p), ticks);
        aiming.put(p, aim);
        repaintAim(p, aim);
        core.hint(p, skill.name() + " · 右键施放，切换栏位取消");
        if (input.clicked()) confirm(p, cell);
    }


    private void confirm(Player p, int cell) {
        if (!checkPermissionChanges(p)) return;
        Selection pending = selections.get(p);
        if (pending != null && pending.cell() == cell) {
            selections.put(p, new Selection(cell, pending.sprintKey(), true));
            return;
        }
        if (cell == FixedHotbar.TRAINING_SLOT || cell == FixedHotbar.EXIT_SLOT) {
            if (p.isOp() && core.state().definition(p) != null
                    && !Objects.equals(lastConfirm.put(p, Bukkit.getCurrentTick()), Bukkit.getCurrentTick())) {
                if (cell == FixedHotbar.TRAINING_SLOT) heroes.open(p, true);
                else {
                    core.chooseHero(p, "");
                    p.sendMessage("已退出英雄，已归还原快捷栏物品。");
                }
            }
            return;
        }
        if (cell == 0) {
            if (!core.state().ranged(p)) return;
            if (Objects.equals(
                    lastConfirm.put(p, Bukkit.getCurrentTick()), Bukkit.getCurrentTick())) return;
            if (core.combat().shootBasic(p)) attackFlash(p);
            return;
        }
        Aim aim = aiming.get(p);
        if (aim != null
                && aim.slot() == cell
                && aim.id().equals(core.engine().activeSkillId(p, cell))) {
            int now = Bukkit.getCurrentTick();
            if (Objects.equals(lastConfirm.put(p, now), now)) return;
            var cast = core.engine().tryCast(p, Integer.toString(cell));
            if (cast.spent()) back(p);
            core.hint(p, cast.message());
        }
    }

    @EventHandler
    public void use(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK)
            return;
        Player p = e.getPlayer();
        if (heroes.isSelector(e.getItem())) {
            e.setCancelled(true);
            if (e.getHand() == EquipmentSlot.HAND) heroes.open(p, false);
            return;
        }
        int cell = bar.position(e.getItem());
        if (cell < 0) return;
        if (e.getHand() != EquipmentSlot.HAND
                || !bar.reserved(p)
                || p.getInventory().getHeldItemSlot() != cell) {
            e.setUseItemInHand(Event.Result.DENY);
            return;
        }
        if (cell == 0 && !core.state().ranged(p)) {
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
        if (heroes.isSelector(p.getInventory().getItem(e.getHand()))) {
            e.setCancelled(true);
            if (e.getHand() == EquipmentSlot.HAND) heroes.open(p, false);
            return;
        }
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
        selections.remove(player);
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
        if (bar.locked(p, hotkey)
                || (p.getInventory().equals(e.getClickedInventory())
                        && bar.locked(p, e.getSlot()))) e.setCancelled(true);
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
                    && bar.locked(p, e.getView().convertSlot(raw))) {
                e.setCancelled(true);
                return;
            }
        }
    }
}
