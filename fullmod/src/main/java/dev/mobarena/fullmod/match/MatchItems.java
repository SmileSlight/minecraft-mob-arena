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
                    "持续回复生命和法力。", 0, Map.of("health_regen", 1.5, "mana_regen", 1.5)),
            item("dial", "黄铜刻盘", 450, "基础", "clock",
                    "缩短技能的基础冷却。", 0, Map.of("ability_haste", 10d)),
            item("lens", "裂纹镜片", 450, "基础", "glass_pane",
                    "提高普通攻击的暴击几率。", 0, Map.of("crit_chance", .10)),
            item("amber", "树脂琥珀", 300, "基础", "honeycomb",
                    "脱离交战后仍持续回复生命。", 0, Map.of("health_regen", 2.5)),
            item("fang", "赤狼牙", 500, "基础", "bone",
                    "普攻吸取生命，适合持续对线。", 0, Map.of("life_steal", .06)),

            item("rally", "战歌旌旗", 2500, "攻击", "red_banner",
                    "主动 · 4 秒内提高 30% 攻速、18% 移速。", 45,
                    Map.of("health", 220d, "attack_damage", 38d, "ability_haste", 15d), "shard", "heart", "dial"),
            item("night", "夜枭刻印", 2650, "攻击", "echo_shard",
                    "穿透护甲，适合短时间连续出手。", 0,
                    Map.of("attack_damage", 52d, "armor_penetration", 18d, "ability_haste", 15d), "shard", "shard", "dial"),
            item("sunwing", "日翼机芯", 2750, "攻击", "blaze_powder",
                    "持续输出，搭配暴击装备使用。", 0,
                    Map.of("attack_damage", 36d, "attack_speed", .19, "crit_chance", .15), "shard", "spindle", "spindle"),
            item("harvest", "暮色收割者", 2850, "攻击", "nether_wart",
                    "普通攻击造成生命伤害时回复生命。", 0,
                    Map.of("attack_damage", 46d, "life_steal", .14, "health", 160d), "shard", "shard", "heart"),
            item("falcon", "猎隼之瞳", 3000, "攻击", "ender_eye",
                    "暴击伤害额外增加 20 个百分点。", 0,
                    Map.of("attack_damage", 48d, "crit_chance", .20, "crit_multiplier", .20), "shard", "shard"),
            item("crosswind", "逆风飞轮", 2450, "攻击", "wind_charge",
                    "追击时保持攻速和机动性。", 0,
                    Map.of("attack_speed", .22, "crit_chance", .2, "move_speed", .05), "spindle", "spindle"),
            item("bloodmoon", "血月弯钩", 2850, "攻击", "crimson_fungus",
                    "主动 · 额外获得 22% 生命偷取，持续 4 秒。", 50,
                    Map.of("attack_damage", 43d, "life_steal", .08, "attack_speed", .13), "shard", "fang", "spindle"),
            item("quiver", "星羽箭囊", 2550, "攻击", "spectral_arrow",
                    "兼顾穿甲和攻速，适合连续普攻。", 0,
                    Map.of("attack_damage", 32d, "attack_speed", .17, "armor_penetration", 12d), "spindle", "shard", "spindle"),
            item("duelist", "双生护刃", 2700, "攻击", "iron_sword",
                    "在物理对拼中兼顾防御与续航。", 0,
                    Map.of("attack_damage", 36d, "armor", 32d, "life_steal", .11), "shard", "plate", "fang"),
            item("siege", "断岩重槌", 3000, "攻击", "mace",
                    "以穿甲提高物理暴击的威力。", 0,
                    Map.of("attack_damage", 46d, "armor_penetration", 20d, "crit_chance", .20), "shard", "lens", "shard"),
            item("tempest", "岚影之锋", 2550, "攻击", "trident",
                    "适合频繁用技能接近目标的游击英雄。", 0,
                    Map.of("attack_damage", 38d, "ability_haste", 24d, "move_speed", .045), "shard", "dial", "dial"),
            item("hound", "猎魔长矛", 2750, "攻击", "blaze_rod",
                    "对抗魔法爆发和可抵抗的控制。", 0,
                    Map.of("attack_damage", 44d, "magic_resist", 35d, "tenacity", .15), "shard", "veil", "shard"),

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
            item("eclipse", "蚀月法珠", 2800, "法术", "ender_pearl",
                    "主动 · 获得 18% 技能吸血，持续 4 秒。", 55,
                    Map.of("ability_power", 68d, "ability_haste", 20d, "health", 140d), "spark", "dial", "heart"),
            item("comet", "星轨长杖", 3150, "法术", "end_rod",
                    "集中提升法强，放大高加成技能的伤害。", 0,
                    Map.of("ability_power", 115d), "spark", "spark", "spark"),
            item("meteor", "陨铁法环", 2650, "法术", "heavy_core",
                    "抵御物理突袭，缩短反制技能的冷却。", 0,
                    Map.of("ability_power", 58d, "armor", 34d, "ability_haste", 15d), "spark", "plate", "dial"),
            item("mist", "雾行斗篷", 2600, "法术", "cyan_dye",
                    "适合对抗魔法伤害，提升拉扯能力。", 0,
                    Map.of("ability_power", 60d, "magic_resist", 32d, "move_speed", .04), "spark", "veil", "spark"),
            item("thorn", "荆棘法锥", 2700, "法术", "pointed_dripstone",
                    "以法穿强化接近敌人时的魔法爆发。", 0,
                    Map.of("ability_power", 55d, "magic_penetration", 15d, "health", 220d), "spark", "heart", "heart"),
            item("moonpool", "月泉圣杯", 2350, "法术", "potion",
                    "大幅补充法力储备，适合长时间施法。", 0,
                    Map.of("ability_power", 50d, "mana", 160d, "mana_regen", 4d, "health", 120d), "spring", "heart", "spark"),
            item("orbit", "环流指针", 2450, "法术", "compass",
                    "无须依赖法力，适合频繁施法与游走。", 0,
                    Map.of("ability_power", 50d, "ability_haste", 28d, "move_speed", .04), "dial", "spark", "dial"),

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
            item("frostguard", "凝霜壁垒", 2600, "防御", "packed_ice",
                    "主动 · 使 5 格内可见敌方英雄的攻速降低 30%，持续 3 秒。", 55,
                    Map.of("health", 230d, "armor", 40d, "ability_haste", 12d), "plate", "heart", "dial"),
            item("anvil", "黑钢战铠", 2500, "防御", "anvil",
                    "针对以物理攻击为主的阵容。", 0,
                    Map.of("armor", 72d, "health", 170d, "health_regen", 3d), "plate", "plate", "amber"),
            item("mantle", "虹光披风", 2500, "防御", "prismarine_shard",
                    "针对以魔法攻击为主的阵容。", 0,
                    Map.of("magic_resist", 72d, "health", 170d, "health_regen", 3d), "veil", "veil", "amber"),
            item("thornmail", "荆牙护肩", 2650, "防御", "cactus",
                    "为前排战士增加反击火力与耐久。", 0,
                    Map.of("health", 270d, "armor", 32d, "attack_damage", 26d), "heart", "plate", "shard"),
            item("quartz", "石英护胫", 2300, "防御", "quartz",
                    "同时抵御两类伤害，适合追击和游走。", 0,
                    Map.of("armor", 36d, "magic_resist", 36d, "move_speed", .05), "plate", "veil"),
            item("haven", "翡翠护符", 2400, "防御", "emerald",
                    "兼顾技能周转和对线恢复。", 0,
                    Map.of("health", 260d, "magic_resist", 27d, "ability_haste", 20d, "health_regen", 4d), "heart", "veil", "dial"),
            item("palisade", "巨木城垛", 2900, "防御", "stripped_oak_log",
                    "适合有最大生命加成的技能与护盾。", 0,
                    Map.of("health", 525d, "tenacity", .12), "heart", "heart", "heart"),

            item("bloom", "春潮花冠", 2150, "辅助", "flowering_azalea",
                    "主动 · 为自身和 7 格内的友方英雄恢复 100 + 25% 法强的生命。", 60,
                    Map.of("ability_power", 40d, "heal_shield_power", .15, "mana_regen", 3d), "spark", "spring"),
            item("waystone", "归途石灯", 2200, "辅助", "soul_lantern",
                    "主动 · 为自身和 7 格内的友方英雄提供 30% 移速，持续 3 秒。", 50,
                    Map.of("health", 190d, "armor", 25d, "magic_resist", 25d, "ability_haste", 10d), "heart", "plate", "veil"),
            item("shell", "潮音贝", 2100, "辅助", "nautilus_shell",
                    "提高治疗和护盾强度，缩短技能冷却。", 0,
                    Map.of("ability_power", 35d, "heal_shield_power", .17, "ability_haste", 22d), "spark", "dial"),
            item("lantern", "晨曦天灯", 2250, "辅助", "lantern",
                    "主动 · 为自己与 6 格内友方英雄提供 80 + 20% 法强的护盾，持续 3 秒。", 65,
                    Map.of("health", 200d, "ability_power", 30d, "ability_haste", 12d), "heart", "spark", "dial"),
            item("drums", "风雷战鼓", 2200, "辅助", "note_block",
                    "主动 · 自己与 7 格内友方英雄获得 22% 攻速，持续 4 秒。", 55,
                    Map.of("health", 190d, "armor", 18d, "ability_haste", 15d), "heart", "plate", "dial"),
            item("bramble", "碧枝花环", 2050, "辅助", "azalea",
                    "让治疗者能更安全地贴近受伤队友。", 0,
                    Map.of("health", 185d, "heal_shield_power", .16, "move_speed", .045), "heart", "amber"),
            item("beacon", "远航灯塔", 2100, "辅助", "beacon",
                    "为游走支援与持续控场提供移速和急速。", 0,
                    Map.of("armor", 20d, "magic_resist", 20d, "ability_haste", 18d, "move_speed", .045), "plate", "veil", "dial"),
            item("altar", "圣泉祭坛", 2250, "辅助", "sea_lantern",
                    "为消耗法力的辅助补足恢复与护盾强度。", 0,
                    Map.of("health", 170d, "mana", 90d, "mana_regen", 3d, "heal_shield_power", .18), "spring", "heart"),

            item("boots", "行者短靴", 300, "鞋靴", "leather_boots",
                    "限穿一双鞋靴，可继续升级。", 0, Map.of("move_speed", .06)),
            item("gale", "风脉轻履", 1100, "鞋靴", "golden_boots",
                    "主动 · 解除减速并获得 35% 移速，持续 2 秒。", 45,
                    Map.of("move_speed", .12), "boots"),
            item("march", "磐石战靴", 1150, "鞋靴", "iron_boots",
                    "适合迎击与开团。", 0, Map.of("move_speed", .1, "armor", 22d, "tenacity", .15), "boots", "plate"),
            item("runner", "逐电之靴", 1100, "鞋靴", "diamond_boots",
                    "适合依靠普攻持续输出的英雄。", 0,
                    Map.of("move_speed", .1, "attack_speed", .14), "boots", "spindle"),
            item("tide", "月汐履", 1150, "鞋靴", "chainmail_boots",
                    "适合频繁施法的英雄。", 0,
                    Map.of("move_speed", .1, "magic_penetration", 10d, "ability_haste", 10d), "boots", "dial"),
            item("courier", "信使之靴", 1050, "鞋靴", "leather_boots",
                    "为游走支援和追击保留技能。", 0,
                    Map.of("move_speed", .13, "ability_haste", 15d), "boots", "dial"),
            item("reef", "礁岩重靴", 1150, "鞋靴", "netherite_boots",
                    "缩短可抵抗的控制，适合对抗法师。", 0,
                    Map.of("move_speed", .1, "magic_resist", 24d, "tenacity", .15), "boots", "veil")
    );

    public static final Item BLINK = item("blink", "跃迁", 0, "召唤师", "ender_pearl",
            "闪现至鼠标落点，最远 5 格。可进入迷雾，落点越过墙体中线时移至墙后空地。", 125, Map.of());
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
