package dev.mobarena.core;

import net.kyori.adventure.text.Component;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;

import java.io.IOException;
import java.util.*;
import java.util.stream.Stream;

final class CoreCommands implements TabExecutor, Listener {
    private final MobCorePlugin core;
    private final NamespacedKey focus, slot;
    private static final Map<String, String> NAMES =
            Map.ofEntries(
                    Map.entry("attack_damage", "攻击力"),
                    Map.entry("ability_power", "法术强度"),
                    Map.entry("armor", "护甲"),
                    Map.entry("magic_resist", "魔抗"),
                    Map.entry("attack_speed", "攻速"),
                    Map.entry("health", "生命上限"),
                    Map.entry("crit_chance", "暴击率"),
                    Map.entry("crit_multiplier", "暴击倍率"),
                    Map.entry("health_regen", "生命恢复"),
                    Map.entry("mana", "法力上限"),
                    Map.entry("mana_regen", "法力恢复"),
                    Map.entry("ability_haste", "技能急速"),
                    Map.entry("armor_penetration", "物穿"),
                    Map.entry("life_steal", "生命偷取"),
                    Map.entry("spell_vamp", "法术吸血"),
                    Map.entry("tenacity", "韧性"),
                    Map.entry("heal_shield_power", "治疗与护盾加成"),
                    Map.entry("attack_range", "攻击距离"),
                    Map.entry("move_speed", "移速"));

    CoreCommands(MobCorePlugin core) {
        this.core = core;
        focus = new NamespacedKey(core, "focus");
        slot = new NamespacedKey(core, "active-slot");
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String alias, String[] args) {
        try {
            String action = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
            switch (action) {
                case "help" -> {
                    s.sendMessage(
                            "/mobcore status | stats | skills | cast <1–4 或技能ID> | upgrade <技能ID> |"
                                    + " focus");
                    if (s.hasPermission("mobcore.admin"))
                        s.sendMessage(
                                "/mobcore reload | xp <在线玩家> <数量> | assign <在线玩家>"
                                        + " <职业ID|none>（独立模式）| visual <特效ID>");
                }
                case "reload" -> {
                    admin(s);
                    core.reloadCatalog();
                    s.sendMessage("已加载 " + core.catalog().professions().size() + " 个职业。");
                }
                case "xp" -> {
                    admin(s);
                    require(args, 3, "xp <在线玩家> <正整数>");
                    Player player = online(args[1]);
                    s.sendMessage(core.state().addXp(player, Integer.parseInt(args[2])));
                }
                case "assign" -> {
                    admin(s);
                    require(args, 3, "assign <在线玩家> <职业ID|none>");
                    Player player = online(args[1]);
                    core.assign(player, args[2].equals("none") ? "" : args[2]);
                    s.sendMessage("已更新 " + player.getName() + " 的职业。");
                }
                case "visual" -> {
                    admin(s);
                    require(args, 2, "visual <特效ID>");
                    s.sendMessage(
                            core.engine().previewVisual(player(s), args[1])
                                    ? "正在预览特效。"
                                    : "无法预览该特效。");
                }
                case "status", "stats", "skills", "cast", "upgrade", "focus" -> {
                    Player p = player(s);
                    var state = core.state();
                    Model.Profession def = state.definition(p);
                    if (def == null)
                        throw new IllegalArgumentException(
                                core.usesShop()
                                        ? "请先用 /mobshop mine 装备一个职业。"
                                        : "请管理员通过 /mobcore assign 分配职业。");
                    switch (action) {
                        case "status" -> {
                            int level = state.level(p);
                            var g = def.progression();
                            String xp =
                                    level >= g.maxLevel()
                                            ? "已满级"
                                            : state.xp(p)
                                                    + "/"
                                                    + (g.xpBase()
                                                            + (long) (level - 1) * g.xpStep());
                            s.sendMessage(
                                    def.name()
                                            + " · 等级 "
                                            + level
                                            + " · 经验 "
                                            + xp
                                            + " · 技能点 "
                                            + state.points(p));
                            if (!def.resource().type().equals("none"))
                                s.sendMessage(
                                        "资源 "
                                                + format(state.resource(p))
                                                + " / "
                                                + format(state.maxResource(p)));
                        }
                        case "stats" -> {
                            Set<String> ids = new TreeSet<>(NAMES.keySet());
                            ids.addAll(def.stats().keySet());
                            ids.addAll(def.growth().keySet());
                            var line = new StringJoiner("   ");
                            int count = 0;
                            for (String id : ids) {
                                line.add(
                                        NAMES.getOrDefault(id, id)
                                                + " "
                                                + format(state.stat(p, id)));
                                if (++count % 4 == 0) {
                                    s.sendMessage(line.toString());
                                    line = new StringJoiner("   ");
                                }
                            }
                            if (line.length() > 0) s.sendMessage(line.toString());
                        }
                        case "skills" ->
                                def.skills()
                                        .forEach(
                                                (id, sk) -> {
                                                    String displayId =
                                                            sk.trigger().equals("cast")
                                                                    ? core.engine()
                                                                            .activeSkillId(
                                                                                    p, sk.slot())
                                                                    : id;
                                                    if (sk.trigger().equals("variant")) return;
                                                    var shown = def.skills().get(displayId);
                                                    s.sendMessage(
                                                            (sk.slot() > 0
                                                                            ? "[" + sk.slot() + "]"
                                                                            : "[被动]")
                                                                    + " "
                                                                    + shown.name()
                                                                    + " ("
                                                                    + displayId
                                                                    + ") "
                                                                    + state.rank(p, id)
                                                                    + "/"
                                                                    + sk.maxRank()
                                                                    + " 阶 · "
                                                                    + shown.description()
                                                                    + "　基础冷却 "
                                                                    + format(shown.cooldown())
                                                                    + " 秒 · 消耗 "
                                                                    + format(shown.cost()));
                                                });
                        case "cast" -> {
                            require(args, 2, "cast <1–4 或技能ID>");
                            s.sendMessage(core.engine().cast(p, args[1]));
                        }
                        case "upgrade" -> {
                            require(args, 2, "upgrade <技能ID>");
                            s.sendMessage(state.upgrade(p, args[1]));
                        }
                        case "focus" -> giveFocus(p);
                    }
                }
                default -> throw new IllegalArgumentException("未知命令，请使用 /mobcore help。");
            }
        } catch (IOException | RuntimeException ex) {
            s.sendMessage("§c" + Objects.toString(ex.getMessage(), ex.getClass().getSimpleName()));
        }
        return true;
    }

    private static void admin(CommandSender s) {
        if (!s.hasPermission("mobcore.admin"))
            throw new IllegalArgumentException("需要 mobcore.admin 权限。");
    }

    private static void require(String[] args, int count, String syntax) {
        if (args.length != count) throw new IllegalArgumentException("用法 /mobcore " + syntax);
    }

    private static String format(double d) {
        return String.format(Locale.ROOT, "%.2f", d).replaceAll("\\.00$", "");
    }

    private static Player player(CommandSender s) {
        if (s instanceof Player p) return p;
        throw new IllegalArgumentException("请在游戏中使用此命令。");
    }

    private static Player online(String name) {
        Player p = Bukkit.getPlayerExact(name);
        if (p == null) throw new IllegalArgumentException("玩家未在线。");
        return p;
    }

    private int active(Player p) {
        return Math.clamp(
                p.getPersistentDataContainer().getOrDefault(slot, PersistentDataType.INTEGER, 1),
                1,
                4);
    }

    private boolean isFocus(ItemStack item) {
        return item != null
                && item.getType() == Material.BLAZE_ROD
                && item.hasItemMeta()
                && item.getItemMeta()
                        .getPersistentDataContainer()
                        .has(focus, PersistentDataType.BYTE);
    }

    private void giveFocus(Player p) {
        for (ItemStack item : p.getInventory().getContents())
            if (isFocus(item)) {
                p.sendMessage("背包中已有职业施法杖。");
                return;
            }
        if (p.getInventory().firstEmpty() < 0) throw new IllegalArgumentException("请先腾出一格背包。");
        ItemStack wand = new ItemStack(Material.BLAZE_ROD);
        wand.editMeta(
                meta -> {
                    meta.displayName(Component.text("职业施法杖"));
                    meta.lore(
                            List.of(
                                    Component.text("主手持杖：F 切换技能，右键施放"),
                                    Component.text("潜行 + F 反向切换")));
                    meta.getPersistentDataContainer().set(focus, PersistentDataType.BYTE, (byte) 1);
                });
        p.getInventory().addItem(wand);
        p.sendMessage("已领取施法杖。主手持杖按 F 选择技能，右键施放。");
    }

    @EventHandler(ignoreCancelled = true)
    public void swap(PlayerSwapHandItemsEvent e) {
        Player p = e.getPlayer();
        if (!isFocus(p.getInventory().getItemInMainHand())) return;
        e.setCancelled(true);
        int current = Math.floorMod(active(p) - 1 + (p.isSneaking() ? -1 : 1), 4) + 1;
        p.getPersistentDataContainer().set(slot, PersistentDataType.INTEGER, current);
        var def = core.state().definition(p);
        String id = core.engine().activeSkillId(p, current);
        String name = def == null ? "未装备职业" : id == null ? "空槽" : def.skills().get(id).name();
        p.sendActionBar(Component.text("技能 " + current + " · " + name));
    }

    @EventHandler
    public void use(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND
                || !isFocus(e.getItem())
                || (e.getAction() != Action.RIGHT_CLICK_AIR
                        && e.getAction() != Action.RIGHT_CLICK_BLOCK)) return;
        if (e.getAction() == Action.RIGHT_CLICK_BLOCK && e.useItemInHand() == Event.Result.DENY)
            return;
        e.setCancelled(true);
        useFocus(e.getPlayer());
    }

    @EventHandler(ignoreCancelled = true)
    public void useOnEntity(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND
                || !isFocus(e.getPlayer().getInventory().getItemInMainHand())) return;
        e.setCancelled(true);
        useFocus(e.getPlayer());
    }

    private final Map<UUID, Integer> lastUse = new HashMap<>();

    @EventHandler
    public void quit(PlayerQuitEvent e) {
        lastUse.remove(e.getPlayer().getUniqueId());
    }

    private void useFocus(Player p) {
        int tick = Bukkit.getCurrentTick();
        if (Objects.equals(lastUse.put(p.getUniqueId(), tick), tick)) return;
        p.sendActionBar(Component.text(core.engine().cast(p, Integer.toString(active(p)))));
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] args) {
        Stream<String> options = Stream.empty();
        if (args.length == 1)
            options =
                    s.hasPermission("mobcore.admin")
                            ? Stream.of(
                                    "help", "status", "stats", "skills", "cast", "focus", "upgrade",
                                    "reload", "assign", "xp", "visual")
                            : Stream.of(
                                    "help", "status", "stats", "skills", "cast", "focus",
                                    "upgrade");
        if (args.length == 2
                && Set.of("cast", "upgrade").contains(args[0])
                && s instanceof Player p
                && core.state().definition(p) != null)
            options =
                    args[0].equals("cast")
                            ? java.util.stream.IntStream.rangeClosed(1, 4)
                                    .mapToObj(n -> core.engine().activeSkillId(p, n))
                                    .filter(Objects::nonNull)
                            : core.state().definition(p).skills().entrySet().stream()
                                    .filter(e -> !e.getValue().trigger().equals("variant"))
                                    .map(Map.Entry::getKey);
        if (s.hasPermission("mobcore.admin")
                && args.length == 2
                && Set.of("assign", "xp").contains(args[0]))
            options = Bukkit.getOnlinePlayers().stream().map(Player::getName);
        if (s.hasPermission("mobcore.admin") && args.length == 3 && args[0].equals("assign"))
            options = core.catalog().professions().keySet().stream();
        if (s.hasPermission("mobcore.admin") && args.length == 2 && args[0].equals("visual"))
            options = core.catalog().visuals().keySet().stream();
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.filter(v -> v.toLowerCase(Locale.ROOT).startsWith(prefix)).sorted().toList();
    }
}
