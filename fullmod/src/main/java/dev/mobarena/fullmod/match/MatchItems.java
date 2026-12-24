package dev.mobarena.fullmod.match;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** The server recomputes every recipe against six equipment slots and an optional footwear slot. */
public final class MatchItems {
    public static final int SLOTS = 6;
    public static final int BOOT_SLOT = SLOTS;
    public static final int TOTAL_SLOTS = SLOTS + 1;
    public static final int WARD_LIMIT = 2;
    public static final String CONTROL_WARD = "control_ward";
    public record Item(String id, String name, int price, String category, String icon, String description,
                       List<String> parts, Map<String, Double> stats, int cooldownSeconds) {
        public Item {
            parts = List.copyOf(parts);
            stats = Map.copyOf(stats);
        }
    }
    /** Slots are indices, not item IDs. Two copies of the same component each have to be paid for. */
    public record Recipe(int cost, List<Integer> consumed) {}

    static Item item(String id, String name, int price, String category, String icon,
                             String description, int cooldown, Map<String, Double> stats, String... parts) {
        return new Item(id, name, price, category, "minecraft:" + icon, description,
                List.of(parts), stats, cooldown);
    }

    private static final List<Item> COMPONENTS = List.of(
            item(CONTROL_WARD, "探隐守卫", 75, "基础", "redstone_torch",
                    "揭示并压制附近的敌方侦察守卫。独立携带，最多 2 枚。", 0, Map.of()),
            item("shard", "赤铁碎片", 350, "基础", "iron_nugget",
                    "提高普攻和物理技能伤害。", 0, Map.of("attack_damage", 10d)),
            item("spindle", "疾风纺锤", 300, "基础", "feather",
                    "缩短普通攻击间隔。", 0, Map.of("attack_speed", .075)),
            item("spark", "紫晶火种", 400, "基础", "amethyst_shard",
                    "强化受法术强度加成的技能。", 0, Map.of("ability_power", 20d)),
            item("heart", "赤苔之心", 400, "基础", "red_dye",
                    "增加最大生命值。", 0, Map.of("health", 110d)),
            item("plate", "玄铁片", 300, "基础", "iron_ingot",
                    "抵御物理伤害。", 0, Map.of("armor", 14d)),
            item("veil", "雾纹布", 400, "基础", "phantom_membrane",
                    "抵御魔法伤害。", 0, Map.of("magic_resist", 18d)),
            item("spring", "晨露瓶", 350, "基础", "honey_bottle",
                    "持续回复生命和法力。", 0, Map.of("health_regen", 1.5, "mana_regen", 0.5)),
            item("dial", "黄铜刻盘", 450, "基础", "clock",
                    "缩短技能的基础冷却。", 0, Map.of("ability_haste", 10d)),
            item("lens", "裂纹镜片", 450, "基础", "glass_pane",
                    "提高普通攻击的暴击几率。", 0, Map.of("crit_chance", .10)),
            item("amber", "树脂琥珀", 300, "基础", "honeycomb",
                    "脱离交战后仍持续回复生命。", 0, Map.of("health_regen", 2.5)),
            item("fang", "赤狼牙", 500, "基础", "bone",
                    "普攻吸取生命，适合持续对线。", 0, Map.of("life_steal", .06))
    );
    public static final List<Item> ALL;

    private static final List<Item> CONSUMABLES = List.of(
            item("potion", "生命药水", 50, "基础", "potion",
                    "主动 · 饮用后在 15 秒内回复 120 生命。", 1, Map.of()),
            item("refillable", "复用型药水", 150, "基础", "glass_bottle",
                    "主动 · 消耗 1 层充能，在 12 秒内回复 100 生命。最多 2 层，回到泉水补满。", 1, Map.of()),
            item("biscuit", "永续意志夹心饼干", 0, "基础", "cookie",
                    "主动 · 食用或出售后永久增加 30 最大生命，并回复 12% 已损失生命。仅通过饼干配送获得。", 1, Map.of())
    );
    public static final Item BLINK = spell("blink", "闪现", "ender_pearl", 300,
            "朝鼠标落点瞬移至多 4 格。可进入迷雾，落点越过墙体中线时穿墙。");
    public static final Item TELEPORT = spell("teleport", "传送", "ender_eye", 300,
            "指向场中或小地图上的友方防御塔、小兵或守卫。静止引导 4 秒后抵达目标，移动、攻击或目标死亡会中断。10 分钟后升级为解封传送，改为高速飞抵，落地加速 50% 持续 3 秒，冷却降至 240 秒。");
    public static final Item IGNITE = spell("ignite", "引燃", "fire_charge", 180,
            "点燃 6 格内一名敌方英雄，5 秒内造成 70～410 真实伤害，每级增加 20。期间获得目标真实视野并施加 40% 重伤。");
    public static final Item BARRIER = spell("barrier", "屏障", "shield", 180,
            "获得吸收 120～480 伤害的护盾，持续 2.5 秒。护盾值随等级成长。");
    public static final Item HEAL = spell("heal", "治疗术", "glistering_melon_slice", 240,
            "解除自身重伤，为自己及 8.5 格内一名友方英雄回复 80～318 生命，双方加速 30% 持续 1 秒。优先治疗鼠标指向的队友，否则选择生命最低者。");
    public static final Item EXHAUST = spell("exhaust", "虚弱", "cobweb", 240,
            "使 6.5 格内一名敌方英雄移动速度降低 40%，造成的伤害降低 35%，持续 3 秒。");
    public static final Item CLEANSE = spell("cleanse", "净化", "milk_bucket", 240,
            "解除引燃、虚弱和其他控制效果，击飞与压制除外。获得 65% 韧性，持续 3 秒。");
    public static final Item GHOST = spell("ghost", "幽灵疾步", "feather", 240,
            "移动速度提高 24%～48%，随等级成长。持续 10 秒，期间无视单位碰撞。");
    public static final Item SMITE = spell("smite", "惩戒", "blaze_rod", 15,
            "每 15 秒恢复 1 层，最多 2 层。对 6 格内大型野怪或小兵造成 600 真实伤害。宠物达到 20、35 层时提升至 900、1200。满层可对敌方英雄造成 40 真实伤害并减速 20% 持续 2 秒。");
    public static final Item HEXFLASH = spell("hexflash", "海克斯闪现", "echo_shard", 20,
            "闪现冷却时替代闪现。引导 2 秒后向鼠标落点传送至多 4.25 格。进入战斗时冷却 10 秒。");
    /** Stable atlas order. Hexflash is supplied by its rune only. */
    public static final List<Item> SPELLS = List.of(BLINK, TELEPORT, IGNITE, BARRIER, HEAL, EXHAUST,
            CLEANSE, GHOST, SMITE, HEXFLASH);

    private static Item spell(String id, String name, String icon, int cooldown, String description) {
        return item(id, name, 0, "召唤师", icon, description, cooldown, Map.of());
    }
    private static final Map<String, Item> BY_ID;
    static {
        var items = new LinkedHashMap<String, Item>();
        for (var item : COMPONENTS) items.put(item.id, item);
        for (var item : SeasonItems.catalog()) {
            if (items.putIfAbsent(item.id, item) != null) throw new IllegalArgumentException("Duplicate item " + item.id);
        }
        for (var item : CONSUMABLES) {
            if (items.putIfAbsent(item.id, item) != null) throw new IllegalArgumentException("Duplicate item " + item.id);
        }
        ALL = List.copyOf(items.values());
        for (var spell : SPELLS) {
            if (items.putIfAbsent(spell.id, spell) != null) throw new IllegalArgumentException("Duplicate spell " + spell.id);
        }
        BY_ID = Collections.unmodifiableMap(items);
    }

    private MatchItems() {}

    public static Item find(String id) { return BY_ID.get(id); }
    public static int sellPrice(Item item) { return "biscuit".equals(item.id) ? 5 : item.price * 7 / 10; }
    public static boolean consumable(String id) {
        return "potion".equals(id) || "refillable".equals(id) || "biscuit".equals(id);
    }

    public static boolean boot(String id) { return category(id, "鞋靴"); }
    public static boolean pet(String id) { return category(id, "打野"); }
    public static boolean support(String id) { return category(id, "工资"); }

    private static boolean category(String id, String category) {
        var item = find(id);
        return item != null && category.equals(item.category);
    }

    /** Shared purchase rules. Gold and the separate control ward count belong to the match account. */
    public static String restriction(String id, List<String> inventory, String lane) {
        Item product = find(id);
        if ("biscuit".equals(id)) return "仅通过饼干配送获得";
        if (product == null || product.price <= 0) return "该物品无法购买";
        if ("refillable".equals(id) && inventory.contains(id)) return "复用型药水限购一瓶";
        if (CONTROL_WARD.equals(id)) return "";
        boolean isBoot = boot(id), isPet = pet(id), isSupport = support(id);
        if (lane != null && !lane.isBlank()) {
            if (isPet && !"jungle".equals(lane)) return "仅打野位可购买宠物";
            if (isSupport && !"support".equals(lane)) return "仅辅助位可购买工资装";
        }
        if (isSupport) {
            if ("compass".equals(id) || "bounty_world".equals(id)) return "完成工资任务后自动升级";
            if (!"atlas".equals(id) && !inventory.contains("bounty_world")) return "需先获得世界之图";
        }
        // Check the slots left after components are consumed. Boots and a support quest can
        // both evolve in place, even when all six slots were occupied before the purchase.
        List<Integer> consumed = recipe(product, inventory).consumed();
        int retained = 0;
        for (int slot = 0; slot < Math.min(inventory.size(), TOTAL_SLOTS); slot++) {
            String other = inventory.get(slot);
            if (other == null || other.isBlank() || consumed.contains(slot)) continue;
            if (isBoot && (slot == BOOT_SLOT || boot(other))) return "只能装备一双鞋靴";
            if (slot == BOOT_SLOT) continue;
            retained++;
            if ((isPet || isSupport) && (pet(other) || support(other))) return "打野宠物与工资装合计限购一件";
            if (id.equals(other) && !"基础".equals(product.category)) return "同一件装备限购一件";
        }
        if (isBoot && inventory.size() >= TOTAL_SLOTS) return "";
        return retained < SLOTS ? "" : "装备已满，出售或合成后再购买";
    }

    public static Recipe recipe(Item product, List<String> owned) {
        var consumed = new ArrayList<Integer>();
        int credit = 0;
        for (String part : product.parts) {
            for (int slot = 0; slot < Math.min(owned.size(), TOTAL_SLOTS); slot++) {
                if (slot == BOOT_SLOT && !boot(part)) continue;
                if (part.equals(owned.get(slot)) && !consumed.contains(slot)) {
                    consumed.add(slot);
                    credit += find(part).price;
                    break;
                }
            }
        }
        return new Recipe(Math.max(0, product.price - credit), List.copyOf(consumed));
    }

    public static int cost(Item product, List<String> owned) { return recipe(product, owned).cost; }

    /** Stable stat order keeps component previews easy to compare. */
    public static String statText(Item item) {
        if ("potion".equals(item.id)) return "消耗品 · 使用后消失";
        if ("refillable".equals(item.id)) return "消耗品 · 泉水补充";
        if ("biscuit".equals(item.id)) return "符文赠品 · 可出售 5 金";
        if (pet(item.id)) return "打野专属 · 惩戒在 20 / 35 层提升至 900 / 1200";
        if (support(item.id)) return switch (item.id) {
            case "atlas", "compass" -> "辅助专属 · 工资任务";
            case "bounty_world" -> "辅助专属 · 免费进化";
            default -> "辅助专属 · 五选一";
        };
        return item.stats.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(row -> label(row.getKey()) + " +" + quantity(row.getKey(), row.getValue()))
                .collect(Collectors.joining(" · "));
    }

    private static String quantity(String key, double value) {
        boolean percentage = switch (key) {
            case "attack_speed", "move_speed", "crit_chance", "crit_multiplier", "tenacity",
                    "heal_shield_power", "life_steal", "spell_vamp", "slow_resist",
                    "armor_penetration_percent", "magic_penetration_percent",
                    "health_regen_percent", "mana_regen_percent" -> true;
            default -> false;
        };
        BigDecimal amount = BigDecimal.valueOf(value);
        if (percentage) amount = amount.movePointRight(2);
        return amount.stripTrailingZeros().toPlainString() + (percentage ? "%" : "");
    }

    private static String label(String key) {
        return switch (key) {
            case "health" -> "生命";
            case "mana" -> "法力";
            case "health_regen" -> "每秒回血";
            case "mana_regen" -> "每秒回蓝";
            case "health_regen_percent" -> "基础生命回复";
            case "mana_regen_percent" -> "基础法力回复";
            case "flat_move_speed" -> "固定移速";
            case "slow_resist" -> "减速抗性";
            case "basic_haste" -> "基础技能急速";
            case "ultimate_haste" -> "大招急速";
            case "summoner_haste" -> "召唤师技能急速";
            case "armor_penetration_percent" -> "护甲穿透";
            case "magic_penetration_percent" -> "法术穿透";
            case "attack_damage" -> "攻击力";
            case "ability_power" -> "法强";
            case "armor" -> "护甲";
            case "magic_resist" -> "魔抗";
            case "armor_penetration" -> "穿甲";
            case "magic_penetration" -> "法穿";
            case "move_speed" -> "移速";
            case "attack_speed" -> "攻速";
            case "life_steal" -> "生命偷取";
            case "spell_vamp" -> "技能吸血";
            case "tenacity" -> "韧性";
            case "ability_haste" -> "技能急速";
            case "crit_chance" -> "暴击率";
            case "crit_multiplier" -> "暴击伤害";
            case "heal_shield_power" -> "治疗和护盾";
            default -> throw new IllegalArgumentException("Unknown shop stat " + key);
        };
    }
}
