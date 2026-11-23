package dev.mobarena.wardrobe;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

final class WardrobeCommand implements TabExecutor {
    private static final List<String> ACTIONS = List.of("help", "list", "mark", "save", "animate",
            "preview", "bind", "addskin", "wear", "clear", "reload");
    private static final List<String> MARKS = List.of("1", "2", "origin", "pivot");
    private final MobWardrobePlugin plugin;
    private final ModelCatalog catalog;
    private final RenderEngine renderer;
    private final Map<UUID, Map<String, Location>> marks = new HashMap<>();

    WardrobeCommand(MobWardrobePlugin plugin, ModelCatalog catalog, RenderEngine renderer) {
        this.plugin = plugin;
        this.catalog = catalog;
        this.renderer = renderer;
    }

    void dropSelection(Player player) {
        marks.remove(player.getUniqueId());
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("mobwardrobe.admin")) {
            sender.sendMessage("你没有管理职业时装的权限。");
            return true;
        }
        try {
            execute(sender, args);
        } catch (IllegalArgumentException | IOException ex) {
            sender.sendMessage("§c时装工坊：" + ex.getMessage());
        }
        return true;
    }

    private void execute(CommandSender sender, String[] args) throws IOException {
        String action = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
        switch (action) {
            case "help" -> help(sender);
            case "list" -> {
                sender.sendMessage("模型：" + String.join("、", catalog.ids()));
                for (String p : catalog.professions()) {
                    sender.sendMessage(p + " → " + String.join("、", catalog.skins(p)));
                }
            }
            case "mark" -> mark(asPlayer(sender), args);
            case "save" -> save(asPlayer(sender), args);
            case "animate" -> animate(sender, args);
            case "preview" -> {
                usage(args, 2, 2, "preview <模型>");
                renderer.preview(asPlayer(sender), catalog.get(args[1]));
                sender.sendMessage("已在你的前方展示模型。");
            }
            case "bind", "addskin" -> {
                usage(args, 3, 3, action + " <职业> <模型>");
                catalog.bind(args[1], args[2], action.equals("bind"));
                plugin.refresh();
                sender.sendMessage("已绑定，职业 " + args[1] + " 的外观为 " + String.join("、", catalog.skins(args[1])) + "。");
            }
            case "wear" -> {
                usage(args, 2, 3, "wear <职业> [模型]");
                Player player = asPlayer(sender);
                boolean done = args.length == 2 ? plugin.equipForProfession(player, args[1]) :
                        plugin.equipForProfession(player, args[1], args[2]);
                sender.sendMessage(done ? "已装备并保存。" : "无法装备。请确认职业和模型已绑定，并检查服务器日志。");
            }
            case "clear" -> {
                usage(args, 1, 1, "clear");
                plugin.clearOutfit(asPlayer(sender));
                sender.sendMessage("已卸下职业外观。");
            }
            case "reload" -> {
                usage(args, 1, 1, "reload");
                catalog.reload();
                plugin.refresh();
                sender.sendMessage("已载入 " + catalog.ids().size() + " 个模型，并刷新在线外观。");
            }
            default -> help(sender);
        }
    }

    private static void help(CommandSender target) {
        target.sendMessage("§6职业时装工坊 §7模型正面朝世界 +Z；坐标相对玩家脚底。");
        target.sendMessage("/wardrobe mark <1|2|origin|pivot> [here] — 看向方块打点，here 使用脚下所在格。");
        target.sendMessage("/wardrobe save <模型> <部件> [每块尺寸] — 截取两点间的方块，替换同名部件。");
        target.sendMessage("/wardrobe animate <模型> <部件> <x|y|z> <摆角> <周期tick> [相位] — 绕轴正弦摆动。");
        target.sendMessage("/wardrobe preview <模型> — 在前方查看限时预览。");
        target.sendMessage("/wardrobe bind <职业> <模型> — 设置默认；/wardrobe addskin <职业> <模型> — 添加可选款。");
        target.sendMessage("/wardrobe wear <职业> [模型]、/wardrobe clear — 管理员试穿和卸下。");
        target.sendMessage("/wardrobe list、/wardrobe reload — 列出或导入 models/*.yml 与职业绑定。");
    }

    private void mark(Player player, String[] args) {
        usage(args, 2, 3, "mark <1|2|origin|pivot> [here]");
        String key = args[1].toLowerCase(Locale.ROOT);
        if (!MARKS.contains(key) || (args.length == 3 && !args[2].equalsIgnoreCase("here"))) {
            throw new IllegalArgumentException("用法：/wardrobe mark <1|2|origin|pivot> [here]");
        }
        Block block = args.length == 3 ? player.getLocation().getBlock() : player.getTargetBlockExact(48);
        if (block == null) {
            throw new IllegalArgumentException("请在 48 格内看向要标记的方块，或加 here 使用自身位置。");
        }
        Map<String, Location> selection = marks.computeIfAbsent(player.getUniqueId(), ignored -> new HashMap<>());
        if (selection.values().stream().anyMatch(loc -> !block.getWorld().equals(loc.getWorld()))) {
            selection.clear();
            player.sendMessage("已切换建模世界，先前的标记已清空。");
        }
        selection.put(key, block.getLocation());
        player.sendMessage(String.format("已标记 %s 于 (%d, %d, %d)。", key, block.getX(), block.getY(), block.getZ()));
    }

    private void save(Player player, String[] args) throws IOException {
        usage(args, 3, 4, "save <模型> <部件> [每块尺寸，默认 0.125]");
        String model = ModelCatalog.id(args[1]);
        String part = ModelCatalog.id(args[2]);
        double size = args.length == 4 ? decimal(args[3], "每块尺寸", 0.015625, 4) : 0.125;
        Map<String, Location> points = marks.getOrDefault(player.getUniqueId(), Map.of());
        Location a = requiredMark(points, "1"), b = requiredMark(points, "2"), origin = requiredMark(points, "origin");
        Location pivot = points.get("pivot");
        World world = origin.getWorld();
        if (world == null || !world.equals(player.getWorld())) {
            throw new IllegalArgumentException("请返回标记所在的世界，或重新打点。");
        }
        int minX = Math.min(a.getBlockX(), b.getBlockX()), maxX = Math.max(a.getBlockX(), b.getBlockX());
        int minY = Math.min(a.getBlockY(), b.getBlockY()), maxY = Math.max(a.getBlockY(), b.getBlockY());
        int minZ = Math.min(a.getBlockZ(), b.getBlockZ()), maxZ = Math.max(a.getBlockZ(), b.getBlockZ());
        int width = maxX - minX + 1, height = maxY - minY + 1, depth = maxZ - minZ + 1;
        if (width > 32 || height > 32 || depth > 32 || width * height * depth > 4096) {
            throw new IllegalArgumentException("单部件选区每边最多 32 格，总体积最多 4096 格。");
        }
        List<Map<String, Object>> voxels = new ArrayList<>();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                if (!world.isChunkLoaded(x >> 4, z >> 4)) {
                    throw new IllegalArgumentException("选区跨越未加载区块，请靠近选区后重试。");
                }
                for (int y = minY; y <= maxY; y++) {
                    Block block = world.getBlockAt(x, y, z);
                    if (block.getType().isAir()) {
                        continue;
                    }
                    voxels.add(Map.of("at", coords(x, y, z, origin, size), "block", block.getBlockData().getAsString(), "size", size));
                    if (voxels.size() > ModelCatalog.MAX_VOXELS) {
                        throw new IllegalArgumentException("每个模型最多 " + ModelCatalog.MAX_VOXELS + " 个非空气方块。");
                    }
                }
            }
        }
        if (voxels.isEmpty()) {
            throw new IllegalArgumentException("选区只有空气。");
        }
        YamlConfiguration yaml = catalog.readModelForEdit(model);
        String prefix = "parts." + part + ".";
        yaml.set(prefix + "voxels", voxels);
        if (pivot != null) {
            yaml.set(prefix + "pivot", coords(pivot.getX() + 0.5, pivot.getY() + 0.5, pivot.getZ() + 0.5, origin, size));
        } else if (!yaml.contains(prefix + "pivot")) {
            yaml.set(prefix + "pivot", List.of(0, 0, 0));
        }
        catalog.writeModel(model, yaml);
        plugin.refresh();
        player.sendMessage("已保存 " + model + "/" + part + "，共 " + voxels.size() + " 块。");
    }

    private void animate(CommandSender sender, String[] args) throws IOException {
        usage(args, 6, 7, "animate <模型> <部件> <x|y|z> <摆角> <周期tick> [相位]");
        String model = ModelCatalog.id(args[1]), part = ModelCatalog.id(args[2]);
        YamlConfiguration yaml = catalog.readModelForEdit(model);
        if (!yaml.isConfigurationSection("parts." + part)) {
            throw new IllegalArgumentException("未找到该部件，先用 save 保存一次。");
        }
        String motion = "parts." + part + ".motion.";
        yaml.set(motion + "axis", args[3].toLowerCase(Locale.ROOT));
        yaml.set(motion + "degrees", decimal(args[4], "摆角", -180, 180));
        try {
            yaml.set(motion + "period", Integer.parseInt(args[5]));
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("周期须为整数 tick。");
        }
        yaml.set(motion + "phase", args.length == 7 ? decimal(args[6], "相位", -360, 360) : 0);
        catalog.writeModel(model, yaml);
        plugin.refresh();
        sender.sendMessage("已更新 " + model + "/" + part + " 的动作。");
    }

    private static List<Double> coords(double x, double y, double z, Location origin, double size) {
        return List.of((x - origin.getX()) * size, (y - origin.getY()) * size, (z - origin.getZ()) * size);
    }

    private static Location requiredMark(Map<String, Location> marks, String key) {
        Location value = marks.get(key);
        if (value == null) {
            throw new IllegalArgumentException("请先使用 /wardrobe mark " + key + "。");
        }
        return value;
    }

    private static double decimal(String value, String name, double min, double max) {
        try {
            return ModelCatalog.number(Double.parseDouble(value), name, min, max);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(name + " 必须是数字。");
        }
    }

    private static Player asPlayer(CommandSender sender) {
        if (sender instanceof Player player) {
            return player;
        }
        throw new IllegalArgumentException("此操作需要玩家在游戏内执行。");
    }

    private static void usage(String[] args, int min, int max, String syntax) {
        if (args.length < min || args.length > max) {
            throw new IllegalArgumentException("用法：/wardrobe " + syntax);
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("mobwardrobe.admin") || args.length == 0) {
            return List.of();
        }
        Collection<String> choices = List.of();
        if (args.length == 1) {
            choices = ACTIONS;
        } else if (args.length == 2) {
            choices = switch (args[0]) {
                case "mark" -> MARKS;
                case "animate", "preview", "save" -> catalog.ids();
                case "bind", "addskin", "wear" -> catalog.professions();
                default -> List.of();
            };
        } else if (args.length == 3) {
            choices = switch (args[0]) {
                case "mark" -> List.of("here");
                case "bind", "addskin" -> catalog.ids();
                case "wear" -> catalog.skins(args[1]);
                case "animate" -> catalog.ids().contains(args[1])
                        ? catalog.get(args[1]).parts().stream().map(OutfitModel.Part::name).toList() : List.of();
                default -> List.of();
            };
        } else if (args.length == 4 && args[0].equals("animate")) {
            choices = List.of("x", "y", "z");
        }
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        return choices.stream().filter(s -> s.startsWith(prefix)).sorted().toList();
    }
}
