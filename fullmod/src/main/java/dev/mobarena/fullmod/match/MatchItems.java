package dev.mobarena.fullmod.match;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Shared shop catalogue. The server always recomputes the recipe against its own six slots. */
public final class MatchItems {
    public static final int SLOTS = 6;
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

    private static Item item(String id, String name, int price, String category, String icon,
                             String description, int cooldown, Map<String, Double> stats, String... parts) {
        return new Item(id, name, price, category, "minecraft:" + icon, description,
                List.of(parts), stats, cooldown);
    }

    public static final List<Item> ALL = List.of(
            item(CONTROL_WARD, "探隐守卫", 75, "基础", "redstone_torch",
                    "揭示并压制附近的敌方侦察守卫。独立携带，最多 2 枚。", 0, Map.of()),
            item("shard", "赤铁碎片", 350, "基础", "iron_nugget",
                    "提高普攻和物理技能伤害。", 0, Map.of("attack_damage", 10d)),
            item("spindle", "疾风纺锤", 300, "基础", "feather",
                    "缩短普通攻击间隔。", 0, Map.of("attack_speed", .12)),
            item("spark", "紫晶火种", 400, "基础", "amethyst_shard",
                    "强化受法术强度加成的技能。", 0, Map.of("ability_power", 20d)),
            item("heart", "赤苔之心", 400, "基础", "red_dye",
                    "增加最大生命值。", 0, Map.of("health", 110d)),
            item("plate", "玄铁片", 300, "基础", "iron_ingot",
                    "抵御物理伤害。", 0, Map.of("armor", 14d)),
            item("veil", "雾纹布", 400, "基础", "phantom_membrane",
                    "抵御魔法伤害。", 0, Map.of("magic_resist", 18d)),
            item("spring", "晨露瓶", 350, "基础", "honey_bottle",
                    "持续回复生命和法力。", 0, Map.of("health_regen", 1.5, "mana_regen", 1.5)),
            item("dial", "黄铜刻盘", 450, "基础", "clock",
                    "缩短技能的基础冷却。", 0, Map.of("ability_haste", 10d)),

            item("rally", "战歌旌旗", 2500, "攻击", "red_banner",
                    "主动 · 4 秒内提高 30% 攻速、18% 移速。", 45,
                    Map.of("health", 220d, "attack_damage", 38d, "ability_haste", 15d), "shard", "heart", "dial"),
            item("night", "夜枭刻印", 2650, "攻击", "echo_shard",
                    "穿透护甲，适合短时间连续出手。", 0,
                    Map.of("attack_damage", 52d, "armor_penetration", 18d, "ability_haste", 15d), "shard", "shard", "dial"),
            item("sunwing", "日翼机芯", 2750, "攻击", "blaze_powder",
                    "持续输出，搭配暴击装备使用。", 0,
                    Map.of("attack_damage", 36d, "attack_speed", .32, "crit_chance", .2), "shard", "spindle", "spindle"),
            item("harvest", "暮色收割者", 2850, "攻击", "nether_wart",
                    "普通攻击造成生命伤害时回复生命。", 0,
                    Map.of("attack_damage", 46d, "life_steal", .14, "health", 160d), "shard", "shard", "heart"),
            item("falcon", "猎隼之瞳", 3000, "攻击", "ender_eye",
                    "暴击伤害额外增加 30 个百分点。", 0,
                    Map.of("attack_damage", 48d, "crit_chance", .25, "crit_multiplier", .3), "shard", "shard"),
            item("crosswind", "逆风飞轮", 2450, "攻击", "wind_charge",
                    "追击时保持攻速和机动性。", 0,
                    Map.of("attack_speed", .35, "crit_chance", .2, "move_speed", .05), "spindle", "spindle"),

            item("rime", "寒潭晶核", 2550, "法术", "blue_ice",
                    "主动 · 对周围 5 格内可见敌人造成 85 + 25% 法强的魔法伤害，减速 35% 持续 2 秒。", 45,
                    Map.of("ability_power", 60d, "health", 170d, "ability_haste", 15d), "spark", "heart", "dial"),
            item("prism", "裂光透镜", 2600, "法术", "spyglass",
                    "法术穿透忽略等量魔法抗性。", 0,
                    Map.of("ability_power", 70d, "magic_penetration", 18d), "spark", "spark"),
            item("river", "深流星仪", 2450, "法术", "heart_of_the_sea",
                    "为频繁施法的英雄提供法力和急速。", 0,
                    Map.of("ability_power", 60d, "mana", 120d, "mana_regen", 3d, "ability_haste", 25d), "spark", "spring", "dial"),
            item("ink", "焚星秘典", 2950, "法术", "enchanted_book",
                    "技能造成生命伤害时回复生命。", 0,
                    Map.of("ability_power", 85d, "spell_vamp", .09), "spark", "spark"),

            item("bastion", "山脊堡垒", 2650, "防御", "netherite_chestplate",
                    "主动 · 获得 100 + 18% 最大生命值的护盾，持续 3 秒。", 65,
                    Map.of("health", 310d, "armor", 30d, "magic_resist", 25d), "heart", "plate", "veil"),
            item("oak", "铁栎甲胄", 2350, "防御", "iron_chestplate",
                    "抵御连续普通攻击与物理爆发。", 0,
                    Map.of("health", 300d, "armor", 52d), "heart", "plate", "plate"),
            item("scale", "深海鳞衣", 2400, "防御", "turtle_helmet",
                    "韧性缩短可被抵抗的控制效果。", 0,
                    Map.of("health", 280d, "magic_resist", 50d, "tenacity", .15), "heart", "veil", "veil"),
            item("root", "古树年轮", 2600, "防御", "oak_log",
                    "增强生命储备与持续恢复。", 0,
                    Map.of("health", 390d, "health_regen", 8d, "ability_haste", 15d), "heart", "heart", "spring"),

            item("bloom", "春潮花冠", 2150, "辅助", "flowering_azalea",
                    "主动 · 为自身和 7 格内的友方英雄恢复 100 + 25% 法强的生命。", 60,
                    Map.of("ability_power", 40d, "heal_shield_power", .15, "mana_regen", 3d), "spark", "spring"),
            item("waystone", "归途石灯", 2200, "辅助", "soul_lantern",
                    "主动 · 为自身和 7 格内的友方英雄提供 30% 移速，持续 3 秒。", 50,
                    Map.of("health", 190d, "armor", 25d, "magic_resist", 25d, "ability_haste", 10d), "heart", "plate", "veil"),
            item("shell", "潮音贝", 2100, "辅助", "nautilus_shell",
                    "提高治疗和护盾强度，缩短技能冷却。", 0,
                    Map.of("ability_power", 35d, "heal_shield_power", .17, "ability_haste", 22d), "spark", "dial"),

            item("boots", "行者短靴", 300, "鞋靴", "leather_boots",
                    "限穿一双鞋靴，可继续升级。", 0, Map.of("move_speed", .06)),
            item("gale", "风脉轻履", 1100, "鞋靴", "golden_boots",
                    "主动 · 解除减速并获得 35% 移速，持续 2 秒。", 45,
                    Map.of("move_speed", .12), "boots"),
            item("march", "磐石战靴", 1150, "鞋靴", "iron_boots",
                    "适合迎击与开团。", 0, Map.of("move_speed", .1, "armor", 22d, "tenacity", .15), "boots", "plate"),
            item("runner", "逐电之靴", 1100, "鞋靴", "diamond_boots",
                    "适合依靠普攻持续输出的英雄。", 0,
                    Map.of("move_speed", .1, "attack_speed", .23), "boots", "spindle"),
            item("tide", "月汐履", 1150, "鞋靴", "chainmail_boots",
                    "适合频繁施法的英雄。", 0,
                    Map.of("move_speed", .1, "magic_penetration", 10d, "ability_haste", 10d), "boots", "dial")
    );

    public static final Item BLINK = item("blink", "跃迁", 0, "召唤师", "ender_pearl",
            "向瞄准方向瞬移至最远 5 格内的合法落点。", 125, Map.of());
    public static final Item HEAL = item("heal", "复苏", 0, "召唤师", "glistering_melon_slice",
            "为自己和 8 格内生命比例最低的友方英雄回复 80 + 12 × 等级的生命，并加速 25% 持续 2 秒。", 95, Map.of());
    public static final Item SMITE = item("smite", "狩猎", 0, "召唤师", "blaze_rod",
            "对瞄准方向 6 格内的野怪造成 450 + 25 × 等级的真实伤害。", 45, Map.of());
    private static final Map<String, Item> BY_ID;
    static {
        var items = new LinkedHashMap<String, Item>();
        for (var item : ALL) items.put(item.id, item);
        for (var spell : List.of(BLINK, HEAL, SMITE)) items.put(spell.id, spell);
        BY_ID = Collections.unmodifiableMap(items);
    }

    private MatchItems() {}

    public static Item find(String id) { return BY_ID.get(id); }
    public static int sellPrice(Item item) { return item.price * 7 / 10; }

    public static Recipe recipe(Item product, List<String> owned) {
        var consumed = new ArrayList<Integer>();
        int credit = 0;
        for (String part : product.parts) {
            for (int slot = 0; slot < owned.size(); slot++) {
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
        return item.stats.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(row -> label(row.getKey()) + " +" + quantity(row.getKey(), row.getValue()))
                .collect(Collectors.joining(" · "));
    }

    private static String quantity(String key, double value) {
        boolean percentage = switch (key) {
            case "attack_speed", "move_speed", "crit_chance", "crit_multiplier", "tenacity",
                    "heal_shield_power", "life_steal", "spell_vamp" -> true;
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
