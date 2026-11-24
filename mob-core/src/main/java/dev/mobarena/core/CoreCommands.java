package dev.mobarena.core;

import net.kyori.adventure.text.Component;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;

import java.io.IOException;
import java.util.*;
import java.util.stream.Stream;

final class CoreCommands implements TabExecutor, Listener {
    private final MobCorePlugin core;
    private final SkillItems items;
    static final Map<String, String> NAMES =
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
                    Map.entry("projectile_resist", "箭矢与三叉戟物理减伤"),
                    Map.entry("heal_shield_power", "治疗与护盾加成"),
                    Map.entry("attack_range", "攻击距离"),
                    Map.entry("move_speed", "移速"));

    CoreCommands(MobCorePlugin core, SkillItems items) {
        this.core = core;
        this.items = items;
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String alias, String[] args) {
        try {
            String action = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
            switch (action) {
                case "help" -> {
                    s.sendMessage(
                            "/mobcore selector（领取选英雄道具） | leave（退出英雄） | status | effects [页码|toggle] | stats | skills | cast <1–4 或技能ID> | upgrade <技能ID> |"
                                    + " focus | hotbar | icons [local|auto|页码]");
                    if (s.hasPermission("mobcore.admin"))
                        s.sendMessage(
                                "/mobcore datapack | reload | xp <在线玩家> <数量> | assign <在线玩家>"
                                        + " <职业ID|none>（独立模式）| visual <特效ID>");
                }
                case "datapack" -> {
                    admin(s);
                    s.sendMessage(core.engine().dataPackStatus());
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
                case "icons" -> items.icons(player(s), args);
                case "effects" -> {
                    Player p = player(s);
                    if (args.length > 1 && args[1].equalsIgnoreCase("toggle")) {
                        s.sendMessage(core.toggleStatusHud(p) ? "已开启状态计时面板。" : "已关闭状态计时面板；/mobcore effects 仍可查看完整列表。");
                    } else {
                        showEffects(p, args.length > 1 ? Integer.parseInt(args[1]) : 1);
                    }
                }
                case "selector" -> items.heroes.give(player(s));
                case "leave" -> {
                    Player p = player(s);
                    core.chooseHero(p, "");
                    p.sendMessage("已退出英雄，已归还原快捷栏物品。");
                }
                case "status", "stats", "skills", "cast", "upgrade", "focus", "hotbar" -> {
                    Player p = player(s);
                    items.checkPermissionChanges(p);
                    var state = core.state();
                    Model.Profession def = state.definition(p);
                    if (def == null && action.equals("status")) {
                        s.sendMessage("当前未装备职业。");
                        showEffects(p, 1);
                        break;
                    }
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
                                                    + g.requiredXp(level);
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
                            showEffects(p, 1);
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
                                                + format(id.equals("attack_range") ? state.attackRange(p) : state.stat(p, id)));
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
                            items.changed(p);
                        }
                        case "focus" -> items.giveFocus(p);
                        case "hotbar" -> items.hotbar(p);
                    }
                }
                default -> throw new IllegalArgumentException("未知命令，请使用 /mobcore help。");
            }
        } catch (IOException | RuntimeException ex) {
            s.sendMessage("§c" + Objects.toString(ex.getMessage(), ex.getClass().getSimpleName()));
        }
        return true;
    }

    private void showEffects(Player player, int page) {
        var states = StatusPresentation.reading(core, player);
        int pages = Math.max(1, (states.size() + 7) / 8);
        if (page < 1 || page > pages) throw new IllegalArgumentException("状态页码需为 1–" + pages + "。");
        player.sendMessage("当前状态 " + states.size() + " 项 · " + page + "/" + pages
                + (pages > 1 ? " · /mobcore effects <页码>" : ""));
        if (states.isEmpty()) {
            player.sendMessage("没有正在生效的职业状态、护盾或原版药水效果。");
            return;
        }
        for (var state : states.subList((page - 1) * 8, Math.min(page * 8, states.size()))) {
            String kind = StatusPresentation.harmful(state) ? "减益" : state.kind().equals("form") ? "形态" : "增益";
            String summary = StatusPresentation.brief(core.catalog(), state);
            player.sendMessage(Component.text("[" + kind + "] " + state.name() + " · "
                    + StatusPresentation.time(state.remainingTicks()) + (summary.isEmpty() ? "" : " · " + summary),
                    StatusPresentation.color(state)));
            if (!state.description().isBlank()) player.sendMessage(Component.text("  " + state.description()));
        }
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

    @EventHandler(ignoreCancelled = true)
    public void swap(PlayerSwapHandItemsEvent e) {
        Player p = e.getPlayer();
        if (!items.isFocus(p.getInventory().getItemInMainHand())) return;
        e.setCancelled(true);
        int current = items.cycle(p);
        var def = core.state().definition(p);
        String id = core.engine().activeSkillId(p, current);
        String name = def == null ? "未装备职业" : id == null ? "空槽" : def.skills().get(id).name();
        core.hint(p, "技能 " + current + " · " + name);
    }

    @EventHandler
    public void use(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK)
            return;
        Player p = e.getPlayer();
        int slot = items.input(p, e.getItem());
        if (slot == 0) return;
        // Suppress vanilla use of a card held in the offhand (e.g. opening a knowledge book).
        if (e.getHand() != EquipmentSlot.HAND) {
            e.setUseItemInHand(Event.Result.DENY);
            return;
        }
        if (e.getAction() == Action.RIGHT_CLICK_BLOCK && e.useItemInHand() == Event.Result.DENY)
            return;
        e.setCancelled(true);
        useSlot(p, slot);
    }

    @EventHandler(ignoreCancelled = true)
    public void useOnEntity(PlayerInteractEntityEvent e) {
        Player p = e.getPlayer();
        int slot = items.input(p, p.getInventory().getItem(e.getHand()));
        if (slot == 0) return;
        e.setCancelled(true);
        if (e.getHand() == EquipmentSlot.HAND) useSlot(p, slot);
    }

    private final Map<UUID, Integer> lastUse = new HashMap<>();

    @EventHandler
    public void quit(PlayerQuitEvent e) {
        lastUse.remove(e.getPlayer().getUniqueId());
    }

    private void useSlot(Player p, int slot) {
        int tick = Bukkit.getCurrentTick();
        if (Objects.equals(lastUse.put(p.getUniqueId(), tick), tick)) return;
        core.hint(p, core.engine().cast(p, Integer.toString(slot)));
        items.refresh(p);
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] args) {
        Stream<String> options = Stream.empty();
        if (args.length == 1)
            options =
                    s.hasPermission("mobcore.admin")
                            ? Stream.of(
                                    "help", "status", "effects", "stats", "skills", "cast", "focus", "hotbar",
                                    "icons", "upgrade", "selector", "leave", "datapack", "reload", "assign", "xp", "visual")
                            : Stream.of(
                                    "help", "status", "effects", "stats", "skills", "cast", "focus", "hotbar",
                                    "icons", "upgrade", "selector", "leave");
        if (args.length == 2 && args[0].equals("icons")) options = Stream.of("local", "auto");
        if (args.length == 2 && args[0].equals("effects")) options = Stream.of("toggle", "1", "2", "3");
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
