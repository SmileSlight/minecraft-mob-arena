package dev.mobarena.fullmod.client;

import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

final class StatPresentation {
    record Row(String key, String label, String value) {}
    private static final String[][] FIELDS = {
            {"health", "生命上限"}, {"attack_damage", "攻击力"}, {"ability_power", "法术强度"},
            {"armor", "护甲"}, {"magic_resist", "魔法抗性"}, {"attack_speed", "攻击速度"},
            {"crit_chance", "暴击几率"}, {"crit_multiplier", "暴击倍率"}, {"health_regen", "生命恢复"},
            {"mana", "法力上限"}, {"mana_regen", "法力恢复"}, {"ability_haste", "技能急速"},
            {"armor_penetration", "物理穿透"}, {"life_steal", "生命偷取"}, {"spell_vamp", "法术吸血"},
            {"tenacity", "韧性"}, {"heal_shield_power", "治疗护盾"}, {"attack_range", "攻击距离"}, {"move_speed", "移动速度"}
    };
    private static final Set<String> PERCENT = Set.of("crit_chance", "life_steal", "spell_vamp", "tenacity", "heal_shield_power");

    private StatPresentation() {}

    static List<Row> rows(ClientStats.Snapshot state) {
        List<Row> rows = new ArrayList<>();
        for (String[] field : FIELDS) {
            if (state != null && state.maxResource() <= 0 && (field[0].equals("mana") || field[0].equals("mana_regen"))) continue;
            String label = field[1];
            if (state != null && state.maxResource() > 0 && !state.resourceType().equals("mana")) {
                if (field[0].equals("mana")) label = resourceName(state) + "上限";
                if (field[0].equals("mana_regen")) label = resourceName(state) + "恢复";
            }
            if (state != null && field[0].equals("mana_regen") && state.resourceRegenPer5() < 0)
                label = state.resourceType().equals("heat") ? "自然散热" : resourceName(state) + "衰减";
            rows.add(new Row(field[0], label, format(state, field[0])));
        }
        if (state != null) for (var entry : state.stats().entrySet().stream().sorted(java.util.Map.Entry.comparingByKey()).toList()) {
            if (state.maxResource() <= 0 && (entry.getKey().equals("mana") || entry.getKey().equals("mana_regen"))) continue;
            if (rows.stream().noneMatch(row -> row.key().equals(entry.getKey())))
                rows.add(new Row(entry.getKey(), entry.getKey(), SkeletonGuide.value(entry.getValue())));
        }
        return List.copyOf(rows);
    }

    static String label(String key) {
        for (var field : FIELDS) if (field[0].equals(key)) return field[1];
        return key;
    }

    static String format(ClientStats.Snapshot state, String key) {
        if (state == null || !state.stats().containsKey(key)) return "--";
        double amount = state.stat(key);
        if (PERCENT.contains(key)) return SkeletonGuide.value(amount * 100) + "%";
        return switch (key) {
            case "crit_multiplier" -> SkeletonGuide.value(amount) + "x";
            case "health_regen" -> SkeletonGuide.value(state.healthRegenPer5()) + "/5s";
            case "mana" -> SkeletonGuide.value(state.maxResource());
            case "mana_regen" -> SkeletonGuide.value(Math.abs(state.resourceRegenPer5())) + "/5s";
            case "attack_speed" -> SkeletonGuide.value(amount) + "/s";
            case "attack_range" -> SkeletonGuide.value(amount) + "格";
            default -> SkeletonGuide.value(amount);
        };
    }

    static String health(ClientStats.Snapshot state) {
        if (state == null) return "--";
        return (int)Math.ceil(state.hp()) + "/" + Math.round(state.maxHp())
                + (state.synced() ? "(" + signed(state.healthRegenPer5()) + "/5s)" : "");
    }

    static String resource(ClientStats.Snapshot state) {
        if (state == null || state.maxResource() <= 0) return "无主资源";
        return Math.round(state.resource()) + "/" + Math.round(state.maxResource())
                + (state.synced() ? "(" + signed(state.resourceRegenPer5()) + "/5s)" : "");
    }

    private static String signed(double value) { return (value >= 0 ? "+" : "") + SkeletonGuide.value(value); }

    static String resourceName(ClientStats.Snapshot state) {
        if (state == null) return "资源";
        if (state.hero().equals("piglin")) return "金粒";
        if (state.hero().equals("creeper")) return "火药";
        if (state.hero().equals("charged_creeper")) return "电能";
        return switch (state.resourceType()) { case "mana" -> "法力"; case "rage" -> "怒气"; case "energy" -> "能量"; case "heat" -> "热量"; default -> "资源"; };
    }

    static List<Component> tooltip(ClientStats.Snapshot state) {
        List<Component> result = new ArrayList<>();
        result.add(SkeletonGuide.text("当前战斗属性", 0xedcd8c));
        if (state == null || !state.synced()) result.add(SkeletonGuide.text("等待服务端同步有效属性", 0x9caaa9));
        for (Row row : rows(state)) result.add(SkeletonGuide.colored(row.label() + "  " + row.value(), 0xe6e5d9));
        result.add(SkeletonGuide.text("移速为原版属性单位，不等同实际格/秒。", 0x9caaa9));
        result.add(SkeletonGuide.text("生命恢复已计入重伤等实际治疗修正。", 0x9caaa9));
        return List.copyOf(result);
    }
}
