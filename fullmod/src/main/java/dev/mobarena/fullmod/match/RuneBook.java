package dev.mobarena.fullmod.match;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Selection and descriptions shared by the draft, server, recommendations and bot loadouts.
 * Slots are positional save data. Append a migration before changing path or row order.
 */
public final class RuneBook {
    private RuneBook() {}

    public static final int SLOTS = 4;
    public record Rune(String id, String name, String description, Map<String, Double> stats) {}
    public record Path(String name, int color, List<Rune> keys, List<List<Rune>> rows) {}

    private static Rune key(String id, String name, String text) {
        return new Rune(id, name, text, Map.of());
    }

    private static Rune bonus(String id, String name, String text, String stat, double amount) {
        return new Rune(id, name, text, Map.of(stat, amount));
    }

    public static final List<Path> PATHS = List.of(
        new Path("迅羽", 0xffffbf48, List.of(
            key("flurry", "疾弦", "伤害敌方英雄后，攻速提高 4%，持续 4 秒。最多叠加 5 层，每 0.4 秒可叠一层。"),
            key("echo", "回响箭", "4 秒内三次伤害敌方英雄，回复 3% 最大生命并加速 12%，持续 2 秒。冷却 8 秒。")
        ), List.of(
            List.of(bonus("shafts", "箭簇", "攻击力 +5", "attack_damage", 5),
                    bonus("hawk", "鹰眼", "暴击率 +5%", "crit_chance", .05)),
            List.of(bonus("quickbow", "快弓", "攻击速度 +6%", "attack_speed", .06),
                    bonus("pierce", "穿甲", "护甲穿透 +4", "armor_penetration", 4)),
            List.of(bonus("dew", "饮露", "普攻吸血 +3%", "life_steal", .03),
                    bonus("wind", "踏风", "移动速度 +2%", "move_speed", .02))
        )),
        new Path("夜狩", 0xfff96b71, List.of(
            key("rift", "裂影", "伤害敌方英雄后，护甲穿透和法术穿透各提高 12，持续 3 秒。冷却 10 秒。"),
            key("pursuit", "追魂", "将敌方英雄打至半血以下时，攻击力提高 12，移速提高 16%，持续 3 秒。冷却 8 秒。")
        ), List.of(
            List.of(bonus("fang", "獠牙", "攻击力 +5", "attack_damage", 5),
                    bonus("nightfire", "夜火", "法术强度 +8", "ability_power", 8)),
            List.of(bonus("flaw", "破绽", "护甲穿透 +4", "armor_penetration", 4),
                    bonus("hex", "蚀咒", "法术穿透 +4", "magic_penetration", 4)),
            List.of(bonus("catstep", "猫步", "移动速度 +2%", "move_speed", .02),
                    bonus("darkblade", "暗刃", "技能吸血 +3%", "spell_vamp", .03))
        )),
        new Path("星辉", 0xffa397ff, List.of(
            key("spark", "星火", "伤害敌方英雄后，法强提高 6，持续 5 秒。最多叠加 4 层，每 0.5 秒可叠一层。"),
            key("tide", "潮汐", "伤害敌方英雄后，回复 6% 最大法力或能量，获得 20 技能急速，持续 4 秒。冷却 10 秒。")
        ), List.of(
            List.of(bonus("ember", "火种", "法术强度 +8", "ability_power", 8),
                    bonus("sigil", "铭刻", "法力上限 +60，仅法力英雄生效", "mana", 60)),
            List.of(bonus("pulse", "脉冲", "技能急速 +5", "ability_haste", 5),
                    bonus("stardust_break", "碎星", "法术穿透 +4", "magic_penetration", 4)),
            List.of(bonus("dust", "星尘", "技能吸血 +3%", "spell_vamp", .03),
                    bonus("shell", "星壳", "魔法抗性 +5", "magic_resist", 5))
        )),
        new Path("岩脉", 0xff65d999, List.of(
            key("bastion", "堡垒", "受到敌方英雄伤害后，护甲和魔法抗性各提高 18，持续 4 秒。冷却 12 秒。"),
            key("renewal", "复苏", "受敌方英雄伤害后若低于半血，回复 6% 最大生命并提高 20% 韧性 5 秒。冷却 18 秒。")
        ), List.of(
            List.of(bonus("amber", "琥珀", "最大生命 +25", "health", 25),
                    bonus("sprout", "幼芽", "每秒回复 1.2 点生命", "health_regen", 1.2)),
            List.of(bonus("wall", "铁壁", "护甲 +5", "armor", 5),
                    bonus("scale", "晶鳞", "魔法抗性 +5", "magic_resist", 5)),
            List.of(bonus("soil", "厚土", "最大生命 +20", "health", 20),
                    bonus("root", "根须", "韧性 +6%", "tenacity", .06))
        )),
        new Path("流泉", 0xff59d7fa, List.of(
            key("shower", "春霖", "自身及 8 格内队友中生命比例最低者低于 75% 时，为其回复 4% 最大生命。冷却 10 秒。"),
            key("resonance", "共鸣", "敌方英雄伤害你时，你和 8 格内血量比例最低的队友获自身生命上限 6% 护盾 3 秒，冷却 12 秒。")
        ), List.of(
            List.of(bonus("herb", "药草", "治疗和护盾强度 +5%", "heal_shield_power", .05),
                    bonus("shoal", "浅滩", "移动速度 +2%", "move_speed", .02)),
            List.of(bonus("surge", "涌流", "每秒回复 1.2 点法力，仅法力英雄生效", "mana_regen", 1.2),
                    bonus("chime", "潮音", "技能急速 +5", "ability_haste", 5)),
            List.of(bonus("beacon", "信标", "法术强度 +7", "ability_power", 7),
                    bonus("spring", "暖泉", "每秒回复 1 点生命", "health_regen", 1))
        ))
    );

    public static final List<List<Rune>> SHARDS = List.of(
        List.of(bonus("force", "强攻", "攻击力 +5", "attack_damage", 5),
                bonus("arcane", "奥能", "法术强度 +8", "ability_power", 8),
                bonus("swift", "迅击", "攻击速度 +7%", "attack_speed", .07)),
        List.of(bonus("haste", "急速", "技能急速 +6", "ability_haste", 6),
                bonus("glide", "轻盈", "移动速度 +2.5%", "move_speed", .025),
                bonus("vigor", "坚体", "最大生命 +35", "health", 35)),
        List.of(bonus("guard", "护甲", "护甲 +5", "armor", 5),
                bonus("ward", "魔抗", "魔法抗性 +5", "magic_resist", 5),
                bonus("life", "生机", "最大生命 +30", "health", 30))
    );

    // Path, keystone, three primary rows, secondary path, three secondary rows, three shards.
    // Only the secondary rows have a skip digit ('0'); their left and right choices are '1' and '2'.
    private static final String LIMITS = "411114222222";

    public static boolean valid(String code) {
        if (code == null || code.length() != LIMITS.length() || code.charAt(0) == code.charAt(5)) return false;
        int skipped = 0;
        for (int i = 0; i < code.length(); i++) {
            char digit = code.charAt(i);
            if (digit < '0' || digit > LIMITS.charAt(i)) return false;
            if (i >= 6 && i <= 8 && digit == '0') skipped++;
        }
        return skipped == 1;
    }

    /** Switching to the other chosen path swaps the two paths, never leaving an invalid page. */
    public static String pick(String code, int index, int value) {
        if (!valid(code) || index < 0 || index >= code.length() || value < 0
                || value > LIMITS.charAt(index) - '0') return code;
        char[] digits = code.toCharArray();
        char next = (char) ('0' + value);
        if (digits[index] == next) return code;
        if ((index == 0 || index == 5) && digits[5 - index] == next) {
            digits[5 - index] = digits[index];
        } else if (index >= 6 && index <= 8) {
            if (digits[index] == '0') digits[index == 8 ? 6 : index + 1] = '0';
            else if (next == '0') {
                for (int i = 6; i <= 8; i++) if (digits[i] == '0') digits[i] = '1';
            }
        }
        digits[index] = next;
        return new String(digits);
    }

    public static List<Rune> chosen(String code) {
        if (!valid(code)) return List.of();
        Path primary = PATHS.get(code.charAt(0) - '0');
        Path secondary = PATHS.get(code.charAt(5) - '0');
        var runes = new ArrayList<Rune>(9);
        runes.add(primary.keys().get(code.charAt(1) - '0'));
        for (int i = 0; i < 3; i++) runes.add(primary.rows().get(i).get(code.charAt(i + 2) - '0'));
        for (int i = 0; i < 3; i++) {
            int choice = code.charAt(i + 6) - '1';
            if (choice >= 0) runes.add(secondary.rows().get(i).get(choice));
        }
        for (int i = 0; i < 3; i++) runes.add(SHARDS.get(i).get(code.charAt(i + 9) - '0'));
        return List.copyOf(runes);
    }

    public static String recommend(String hero, String lane) {
        boolean support = "support".equals(lane), jungle = "jungle".equals(lane);
        if (HeroRoles.role(hero).contains("硬辅") && support) return "410113110022";
        if ("zombie_nautilus".equals(hero) && support) return "400103120102";
        if ("shulker".equals(hero)) return "300112102121";
        if ("mid".equals(lane) && ("witch".equals(hero) || "zombie_villager".equals(hero))) return "200101220102";
        if ("zombie_horse".equals(hero) && jungle) return "000001110212";
        return switch (HeroRoles.profession(hero)) {
            case "射手" -> "pillager".equals(hero) ? "100010102000" : "000001110212";
            case "刺客" -> "cave_spider".equals(hero) ? "101112120102"
                    : jungle ? "110000101012" : "100000120002";
            case "法师" -> "guardian".equals(hero) || "ghast".equals(hero)
                    ? "210101220102" : "200101220102";
            case "坦克" -> support ? "410113110022" : jungle ? "300114022020" : "300112102121";
            case "辅助" -> jungle ? "200101220102" : "400103120102";
            default -> jungle ? "010101101012" : "310010101020";
        };
    }
}
