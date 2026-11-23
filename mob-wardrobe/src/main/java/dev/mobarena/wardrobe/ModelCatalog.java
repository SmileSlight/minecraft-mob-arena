package dev.mobarena.wardrobe;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.bukkit.Bukkit;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.util.Vector;

final class ModelCatalog {
    static final int MAX_VOXELS = 96;
    static final double MAX_EXTENT = 12;
    private static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9_-]{0,47}");
    private final Path directory;
    private final Map<String, OutfitModel> shipped = new LinkedHashMap<>();
    private Map<String, OutfitModel> models = Map.of();
    private Map<String, List<String>> bindings = Map.of();

    private Map<String, OutfitModel> coreModels = Map.of();
    private Map<String, List<String>> coreBindings = Map.of();
    private Set<String> coreManaged = Set.of();
    private MobWardrobePlugin.BindingEditor bindingEditor;

    void overlay(Map<String,String> json, Map<String,List<String>> links, Set<String> managed,
                 MobWardrobePlugin.BindingEditor editor, Set<String> stockCostumes) {
        Map<String, OutfitModel> staged = new LinkedHashMap<>();
        for (var entry : json.entrySet()) {
            var yaml = new YamlConfiguration();
            try { yaml.loadFromString(entry.getValue()); }
            catch (org.bukkit.configuration.InvalidConfigurationException ex) {
                throw new IllegalArgumentException("模型 " + entry.getKey() + " 无法解析", ex);
            }
            OutfitModel model = parse(id(entry.getKey()), yaml);
            staged.put(model.id(), stockCostumes.contains(model.id()) ? model.withCostume() : model);
        }
        for (var row : links.entrySet()) {
            for (String model : row.getValue()) {
                if (!staged.containsKey(model) && !models.containsKey(model))
                    throw new IllegalArgumentException(row.getKey() + " 引用了未安装的模型 " + model);
            }
        }
        coreModels = Map.copyOf(staged);
        coreBindings = Map.copyOf(links);
        coreManaged = Set.copyOf(managed);
        bindingEditor = editor;
    }

    ModelCatalog(Path directory, MobWardrobePlugin plugin, List<String> originals) {
        this.directory = directory;
        for (String id : originals) {
            try (var reader = new java.io.InputStreamReader(
                    java.util.Objects.requireNonNull(plugin.getResource("models/" + id + ".yml")),
                    java.nio.charset.StandardCharsets.UTF_8)) {
                shipped.put(id, parse(id, YamlConfiguration.loadConfiguration(reader)));
            } catch (IOException e) {
                throw new IllegalStateException("无法读取内置外观 " + id, e);
            }
        }
    }

    private OutfitModel local(String id, YamlConfiguration data) {
        OutfitModel model = parse(id, data);
        return model.equals(shipped.get(id)) ? model.withCostume() : model;
    }

    static String id(String value) {
        if (value == null || !ID.matcher(value).matches()) {
            throw new IllegalArgumentException("ID 必须为 1–48 个小写字母、数字、下划线或连字符，且首位为小写字母或数字。");
        }
        return value;
    }

    Path modelFile(String model) {
        return directory.resolve("models").resolve(id(model) + ".yml");
    }

    Set<String> ids() {
        var all = new LinkedHashSet<>(models.keySet());
        all.addAll(coreModels.keySet());
        return all;
    }

    Set<String> professions() {
        var all = new LinkedHashSet<>(bindings.keySet());
        all.removeAll(coreManaged);
        all.addAll(coreBindings.keySet());
        return all;
    }

    OutfitModel get(String model) {
        OutfitModel value = coreModels.getOrDefault(model, models.get(model));
        if (value == null) {
            throw new IllegalArgumentException("未找到模型 " + model);
        }
        return value;
    }

    List<String> skins(String profession) {
        return coreManaged.contains(profession) ? coreBindings.getOrDefault(profession, List.of()) : bindings.getOrDefault(profession, List.of());
    }

    void reload() throws IOException {
        Map<String, OutfitModel> next = new LinkedHashMap<>();
        try (var paths = Files.list(directory.resolve("models"))) {
            for (Path file : paths.filter(p -> p.getFileName().toString().endsWith(".yml")).sorted().toList()) {
                String filename = file.getFileName().toString();
                String modelId = id(filename.substring(0, filename.length() - 4));
                try {
                    next.put(modelId, local(modelId, WardrobeFiles.read(file)));
                } catch (IllegalArgumentException ex) {
                    throw new IllegalArgumentException(filename + "：" + ex.getMessage(), ex);
                }
            }
        }
        YamlConfiguration config = WardrobeFiles.read(directory.resolve("config.yml"));
        Map<String, List<String>> nextBindings = new LinkedHashMap<>();
        ConfigurationSection section = config.getConfigurationSection("professions");
        if (config.contains("professions") && section == null) {
            throw new IllegalArgumentException("config.yml 的 professions 必须是职业 ID 到模型列表的映射。");
        }
        if (section != null) {
            for (Map.Entry<String, Object> entry : section.getValues(false).entrySet()) {
                String profession = id(entry.getKey());
                if (!(entry.getValue() instanceof List<?> raw)) {
                    throw new IllegalArgumentException(profession + " 的值必须是模型 ID 列表。");
                }
                LinkedHashSet<String> choices = new LinkedHashSet<>();
                for (Object item : raw) {
                    if (!(item instanceof String skin) || !next.containsKey(skin)) {
                        throw new IllegalArgumentException(profession + " 引用了不存在的模型 " + item);
                    }
                    choices.add(skin);
                }
                if (!choices.isEmpty()) {
                    nextBindings.put(profession, List.copyOf(choices));
                }
            }
        }
        for (List<String> skins : coreBindings.values()) {
            for (String id : skins) if (!next.containsKey(id) && !coreModels.containsKey(id))
                throw new IllegalArgumentException("MobCore 职业仍在引用模型 " + id);
        }
        models = next;
        bindings = nextBindings;
    }

    YamlConfiguration readModelForEdit(String model) throws IOException {
        if (coreModels.containsKey(model)) throw new IllegalArgumentException("模型由 MobCore JSON 管理，请使用职业编辑器修改，或另存为新模型。");
        Path file = modelFile(model);
        return Files.exists(file) ? WardrobeFiles.read(file) : new YamlConfiguration();
    }

    void writeModel(String model, YamlConfiguration yaml) throws IOException {
        OutfitModel parsed = local(id(model), yaml);
        WardrobeFiles.write(modelFile(model), yaml);
        models = new LinkedHashMap<>(models);
        models.put(model, parsed);
    }

    void bind(String profession, String model, boolean makeDefault) throws IOException {
        id(profession);
        get(model);
        if (coreManaged.contains(profession)) {
            if (!coreBindings.containsKey(profession) || bindingEditor == null) throw new IllegalArgumentException("职业已删除。");
            bindingEditor.bind(profession, model, makeDefault);
            return;
        }
        if (coreModels.containsKey(model)) throw new IllegalArgumentException("内联模型请绑定到 MobCore 中的职业。");
        var choices = new ArrayList<>(skins(profession));
        if (makeDefault) {
            choices.remove(model);
            choices.addFirst(model);
        } else if (!choices.contains(model)) {
            choices.add(model);
        }
        Path file = directory.resolve("config.yml");
        YamlConfiguration yaml = WardrobeFiles.read(file);
        yaml.set("professions." + profession, choices);
        WardrobeFiles.write(file, yaml);
        bindings = new LinkedHashMap<>(bindings);
        bindings.put(profession, List.copyOf(choices));
    }

    private static OutfitModel parse(String model, YamlConfiguration yaml) {
        ConfigurationSection definitions = yaml.getConfigurationSection("parts");
        if (definitions == null || definitions.getKeys(false).isEmpty()) {
            throw new IllegalArgumentException("parts 至少要有一个部件。");
        }
        List<OutfitModel.Part> parts = new ArrayList<>();
        int total = 0;
        for (String name : definitions.getKeys(false)) {
            id(name);
            ConfigurationSection part = definitions.getConfigurationSection(name);
            if (part == null || !(part.get("voxels") instanceof List<?> rows) || rows.isEmpty()) {
                throw new IllegalArgumentException(name + ".voxels 必须是非空列表。");
            }
            total += rows.size();
            if (total > MAX_VOXELS) {
                throw new IllegalArgumentException("每个模型最多 " + MAX_VOXELS + " 块。");
            }
            Vector pivot = vector(part.get("pivot", List.of(0, 0, 0)));
            OutfitModel.Motion motion = parseMotion(part);
            List<OutfitModel.Voxel> voxels = new ArrayList<>();
            for (Object row : rows) {
                if (!(row instanceof Map<?, ?> map) || !(map.get("block") instanceof String material)) {
                    throw new IllegalArgumentException(name + ".voxels 中每行需要 at 和 block。");
                }
                Vector at = vector(map.get("at"));
                double size = number(map.containsKey("size") ? map.get("size") : 0.125, "size", 0.015625, 4);
                BlockData data;
                try {
                    data = Bukkit.createBlockData(material);
                } catch (IllegalArgumentException ex) {
                    throw new IllegalArgumentException(name + " 的方块数据无效：" + material, ex);
                }
                if (data.getMaterial().isAir()) {
                    throw new IllegalArgumentException(name + " 包含空气方块。");
                }
                voxels.add(new OutfitModel.Voxel(at, data, size));
            }
            parts.add(new OutfitModel.Part(name, pivot, motion, List.copyOf(voxels)));
        }
        return new OutfitModel(model, List.copyOf(parts));
    }

    private static OutfitModel.Motion parseMotion(ConfigurationSection part) {
        if (part.contains("motion") && !part.isConfigurationSection("motion")) {
            throw new IllegalArgumentException("motion 必须含 axis、degrees、period 和可选的 phase。");
        }
        String axis = part.getString("motion.axis", "y");
        Vector direction = switch (axis) {
            case "x" -> new Vector(1, 0, 0);
            case "y" -> new Vector(0, 1, 0);
            case "z" -> new Vector(0, 0, 1);
            default -> throw new IllegalArgumentException("motion.axis 只能是 x、y、z。");
        };
        double amplitude = number(part.get("motion.degrees", 0), "degrees", -180, 180);
        double period = number(part.get("motion.period", 40), "period", 4, 1200);
        if (period != Math.rint(period)) {
            throw new IllegalArgumentException("period 必须是整数 tick。");
        }
        double phase = number(part.get("motion.phase", 0), "phase", -360, 360);
        return new OutfitModel.Motion(direction, amplitude, (int) period, phase);
    }

    private static Vector vector(Object value) {
        if (!(value instanceof List<?> xyz) || xyz.size() != 3) {
            throw new IllegalArgumentException("坐标须写作 [x, y, z]，单位为格。");
        }
        return new Vector(number(xyz.get(0), "x", -MAX_EXTENT, MAX_EXTENT),
                number(xyz.get(1), "y", -MAX_EXTENT, MAX_EXTENT),
                number(xyz.get(2), "z", -MAX_EXTENT, MAX_EXTENT));
    }

    static double number(Object value, String field, double min, double max) {
        if (!(value instanceof Number n) || !Double.isFinite(n.doubleValue()) || n.doubleValue() < min || n.doubleValue() > max) {
            throw new IllegalArgumentException(field + " 须在 " + min + " 至 " + max + " 之间。");
        }
        return n.doubleValue();
    }
}
