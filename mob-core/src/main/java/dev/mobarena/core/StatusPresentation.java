package dev.mobarena.core;

import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.LivingEntity;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

final class StatusPresentation {
    private StatusPresentation() {}

    static List<Model.StatusView> reading(MobCorePlugin plugin, LivingEntity entity) {
        List<Model.StatusView> result = new ArrayList<>(plugin.engine().statusReading(entity));
        result.addAll(plugin.combat().shieldStatusReading(entity));
        for (var effect : entity.getActivePotionEffects()) {
            var type = effect.getType();
            String key = type.getKey().getKey();
            boolean harmful = type.getEffectCategory() == PotionEffectType.Category.HARMFUL;
            String name = switch (key) {
                case "speed" -> "迅捷"; case "slowness" -> "缓慢"; case "haste" -> "急迫";
                case "mining_fatigue" -> "挖掘疲劳"; case "strength" -> "力量";
                case "regeneration" -> "生命恢复"; case "resistance" -> "抗性提升";
                case "fire_resistance" -> "抗火"; case "water_breathing" -> "水下呼吸";
                case "invisibility" -> "原版隐身"; case "blindness" -> "原版失明";
                case "night_vision" -> "夜视"; case "hunger" -> "饥饿"; case "weakness" -> "虚弱药水";
                case "poison" -> "原版中毒"; case "wither" -> "原版凋零";
                case "health_boost" -> "生命提升"; case "absorption" -> "伤害吸收";
                case "saturation" -> "饱和"; case "glowing" -> "原版发光";
                case "levitation" -> "漂浮"; case "luck" -> "幸运"; case "unluck" -> "霉运";
                case "slow_falling" -> "缓降"; case "conduit_power" -> "潮涌能量";
                case "dolphins_grace" -> "海豚的恩惠"; case "darkness" -> "黑暗";
                case "bad_omen" -> "不祥之兆"; case "hero_of_the_village" -> "村庄英雄";
                default -> key.replace('_', ' ');
            };
            result.add(new Model.StatusView("potion/" + key, name, "原版药水效果：" + key,
                    harmful ? "debuff" : "buff", "native_potion",
                    effect.isInfinite() ? -1 : effect.getDuration(), effect.getAmplifier() + 1,
                    effect.getAmplifier() + 1, "", harmful ? "#E5AA88" : "#9ED5E5", "POTION", 10));
        }
        result.sort(Comparator.comparingInt(Model.StatusView::priority).reversed()
                .thenComparingLong(s -> s.remainingTicks() < 0 ? Long.MAX_VALUE : s.remainingTicks())
                .thenComparing(Model.StatusView::key));
        return List.copyOf(result);
    }

    static boolean harmful(Model.StatusView status) {
        return status.kind().equals("debuff") || status.kind().equals("mark");
    }

    static TextColor color(Model.StatusView status) {
        TextColor color = TextColor.fromHexString(status.color());
        return color == null ? TextColor.color(harmful(status) ? 0xffa291 : 0xb3e795) : color;
    }

    static String time(long ticks) {
        return ticks < 0 ? "∞" : String.format(Locale.ROOT, "%.1fs", Math.max(0, ticks) / 20d);
    }

    static String brief(Model.Catalog catalog, Model.StatusView status) {
        double value = status.strength() * status.stacks();
        String percent = number(Math.abs(value) * 100) + "%";
        String label = switch (status.mechanic()) {
            case "slow" -> "移速-" + percent;
            case "stun" -> "禁移/攻击/施法";
            case "root" -> "禁走步/位移";
            case "grounded", "cripple" -> "禁止位移";
            case "tether" -> "禁移/位移";
            case "silence" -> "禁止施法";
            case "disarm" -> "禁止普攻";
            case "suppress", "suppression" -> "压制/不可净化";
            case "airborne" -> "升空/禁施法";
            case "grab" -> "牵引/禁行动";
            case "sleep" -> "直伤唤醒";
            case "fear" -> "远离来源";
            case "charm" -> "靠近来源";
            case "taunt" -> "追击来源";
            case "break_passive" -> "被动暂停";
            case "blind" -> "普攻落空";
            case "weakness", "weaken" -> "输出-" + percent;
            case "grievous" -> "治疗/护盾-" + percent;
            case "vulnerable", "exposed" -> "承伤+" + percent;
            case "damage_boost" -> "伤害+" + percent;
            case "attack_slow" -> "攻速-" + percent;
            case "armor_break" -> "护甲-" + number(value) + "点";
            case "mr_break" -> "魔抗-" + number(value) + "点";
            case "haste" -> "移速+" + percent;
            case "attack_haste" -> "攻速+" + percent;
            case "lifesteal" -> "普攻吸血" + percent;
            case "spellvamp" -> "技能吸血" + percent;
            case "magic_immune" -> "免疫魔法";
            case "control_immune", "cc_immune" -> "免控(不含压制)";
            case "invulnerable" -> "免伤/免控";
            case "ethereal" -> "物免/禁普攻";
            case "poison" -> number(value) + "/s毒(保1血)";
            case "wither" -> number(value) + "/s凋零";
            case "burn", "ignite" -> number(value) + "/s火(遇水灭)";
            case "resource_drain" -> number(value) + "/s资源流失";
            case "mark" -> "标记显形";
            case "invisible" -> "攻击/施法现形";
            case "camouflage" -> "5格警戒圈现形";
            case "native_potion" -> switch (status.key()) {
                case "potion/slow_falling" -> "缓慢下落";
                case "potion/fire_resistance" -> "原版火焰免疫";
                case "potion/water_breathing" -> "水下供氧";
                case "potion/night_vision" -> "照亮视野";
                case "potion/levitation" -> "持续升空";
                default -> "原版" + status.stacks() + "级";
            };
            case "shield_timed", "shield_decaying" -> "容量 " + number(status.strength());
            case "shield_charges" -> "容量 " + number(status.strength()) + "/" + status.stacks() + "次";
            default -> "";
        };
        if (label.isEmpty()) {
            var rule = catalog.buffs().get(status.key());
            if (rule != null) {
                for (var entry : rule.stats().entrySet()) {
                    String name = switch (entry.getKey()) {
                        case "attack_damage" -> "攻击";
                        case "ability_power" -> "法强";
                        case "armor" -> "护甲";
                        case "magic_resist" -> "魔抗";
                        case "attack_speed" -> "攻速";
                        case "move_speed" -> "移速";
                        case "health_regen" -> "生命恢复";
                        case "life_steal" -> "吸血";
                        case "spell_vamp" -> "法吸";
                        case "tenacity" -> "韧性";
                        case "armor_penetration" -> "穿甲";
                        case "magic_penetration" -> "法穿";
                        default -> "";
                    };
                    if (name.isEmpty() || entry.getValue() == 0) continue;
                    double amount = entry.getValue() * status.stacks() * status.statScale();
                    boolean ratio = switch (entry.getKey()) {
                        case "life_steal", "spell_vamp", "tenacity" -> true;
                        default -> false;
                    };
                    label = name + (amount >= 0 ? "+" : "") + number(amount * (ratio ? 100 : 1))
                            + (ratio ? "%" : entry.getKey().equals("health_regen") ? "/s" : "");
                    break;
                }
            }
        }
        if (status.stacks() > 1 && !status.mechanic().equals("native_potion")
                && !status.mechanic().equals("shield_charges"))
            label += (label.isEmpty() ? "" : "/") + status.stacks() + "层";
        return label;
    }

    static String compact(Model.Catalog catalog, Model.StatusView status) {
        return limit(brief(catalog, status), 10);
    }

    static String limit(String text, int points) {
        if (text.codePointCount(0, text.length()) <= points) return text;
        return text.substring(0, text.offsetByCodePoints(0, points - 1)) + "…";
    }

    private static String number(double amount) {
        if (Math.abs(amount - Math.rint(amount)) < .0001) return Long.toString(Math.round(amount));
        return String.format(Locale.ROOT, Math.abs(amount) < .1 ? "%.3f" : "%.1f", amount)
                .replaceFirst("0+$", "").replaceFirst("\\.$", "");
    }
}
