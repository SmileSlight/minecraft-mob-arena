package dev.mobarena.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.meta.ItemMeta;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

final class SkillTooltip {
    private static final TextColor GOLD = TextColor.color(0xF3CC83);
    private static final TextColor BODY = TextColor.color(0xDEE5EB);
    private static final TextColor MUTED = TextColor.color(0xA2B6BE);
    private static final TextColor BLUE = TextColor.color(0x85D9EE);
    private static final TextColor GREEN = TextColor.color(0x9CDEBA);
    private static final TextColor AMBER = TextColor.color(0xF2B299);
    private static final TextColor VIOLET = TextColor.color(0xC5ADFA);
    private static final NamespacedKey FRAME = new NamespacedKey("mobarena", "ability");
    private static final Pattern TOKEN = Pattern.compile(
            "\\d+(?:\\.\\d+)?(?:/\\d+(?:\\.\\d+)?)*%?|物理伤害|攻击力|魔法伤害|法术强度|护盾|治疗|恢复|[a-zA-Z]+|.", Pattern.DOTALL);
    private static final String[] SLOTS = {"被动", "Q", "W", "E", "R"};

    private SkillTooltip() {}

    static void render(ItemMeta meta, Model.Profession profession, Model.Skill skill, int slot,
                       int rank, boolean pack, boolean wand, int seconds) {
        meta.setTooltipStyle(pack ? FRAME : null);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        String name = skill == null ? "未配置技能" : skill.name();
        Component title = text(name, GOLD).decorate(TextDecoration.BOLD)
                .append(text("   " + SLOTS[slot], MUTED).decoration(TextDecoration.BOLD, false));
        meta.displayName(title);
        var lines = new ArrayList<Component>();
        if (skill != null) {
            Model.Skill base = skill.trigger().equals("variant")
                    ? profession.skills().getOrDefault(profession.baseId(slot), skill) : skill;
            String status = rank == 0 ? "等级 " + base.requiredLevel() + " 解锁" : rank + " / " + base.maxRank() + " 阶";
            lines.add(text(mode(skill), BLUE).append(text("   ·   " + status, MUTED)));
            lines.add(text("──────────────", TextColor.color(0x667B85)));
            if (slot > 0 || skill.cooldown() > 0 || skill.cost() > 0) {
                lines.add(text("基础冷却  ", MUTED).append(text(number(skill.cooldown()) + " 秒", BODY))
                        .append(text("    消耗  ", MUTED)).append(text(cost(profession, skill.cost()), BLUE)));
            }
            if (skill.area() != null)
                lines.add(text("范围  ", MUTED).append(text(footprint(skill.area()), BODY)));
            if (seconds > 0) lines.add(text("冷却中   " + seconds + " 秒", AMBER));
            if (slot > 0 && !wand) {
                lines.add(text("切格即放 · 按住右键切格瞄准", MUTED));
                lines.add(text("松开施放 · 切回第 1 格取消", MUTED));
            }
            if (!skill.description().isBlank()) {
                lines.add(Component.empty());
                describe(lines, skill.description());
            }
            if (rank < base.maxRank()) {
                lines.add(Component.empty());
                lines.add(text("加点   ", GOLD).append(text("按住 ", MUTED))
                        .append(Component.keybind("key.sprint", BODY))
                        .append(text(" + 切到第 " + (slot == 0 ? 6 : slot + 1) + " 格", MUTED)));
            }
        }
        if (wand) lines.add(text("施法杖   F 切换 · 潜行 + F 反向 · 右键施放", MUTED));
        meta.lore(lines);
    }

    private static String mode(Model.Skill skill) {
        if (skill.slot() == 0) return switch (skill.trigger()) {
            case "attack" -> "被动 · 普攻命中";
            case "hurt" -> "被动 · 受到伤害";
            case "sneak" -> "被动 · 潜行触发";
            default -> "被动 · 自动触发";
        };
        return switch (skill.input()) {
            case "instant_buff" -> "增益 · 双模式释放";
            case "instant_area" -> "范围 · 双模式释放";
            default -> "指向 · 双模式释放";
        };
    }

    private static String cost(Model.Profession profession, double value) {
        if (value == 0) return "无";
        String unit = switch (profession.resource().type()) {
            case "mana" -> "法力";
            case "rage" -> "怒气";
            case "energy" -> "能量";
            default -> "资源";
        };
        return number(value) + " " + unit;
    }

    private static String footprint(Model.Area area) {
        return switch (area.shape()) {
            case "ring" -> "圆环 " + number(area.innerRadius()) + "–" + number(area.radius()) + " 格"
                    + (area.centerRadius() > 0 ? "  /  中央柱 " + number(area.centerRadius()) + " 格" : "");
            case "line" -> "直线 " + number(area.length()) + " × " + number(area.radius() * 2) + " 格";
            case "cross" -> "十字 · 臂长 " + number(area.length()) + " 格";
            case "cone" -> "扇形 " + number(area.angle()) + "° · " + number(area.length()) + " 格";
            default -> "半径 " + number(area.radius()) + " 格";
        };
    }

    private static String number(double v) {
        return BigDecimal.valueOf(v).stripTrailingZeros().toPlainString();
    }

    private static Component text(String s, TextColor color) {
        return Component.text(s, color).decoration(TextDecoration.ITALIC, false);
    }

    private static void describe(List<Component> lines, String description) {
        Component line = text("", BODY);
        int width = 0;
        var matcher = TOKEN.matcher(description);
        while (matcher.find()) {
            String token = matcher.group();
            if (token.equals("\r")) continue;
            int advance = token.codePoints().map(cp -> Character.isWhitespace(cp) ? 4 : cp < 128 ? 6 : 9).sum();
            boolean punctuation = "。；，、！？）】％".contains(token);
            if (token.equals("\n") || (width > 0 && width + advance > 190 && !punctuation)) {
                lines.add(line.compact());
                line = text("", BODY);
                width = 0;
            }
            if (width == 0 && token.isBlank()) continue;
            TextColor color = switch (token) {
                case "物理伤害", "攻击力" -> AMBER;
                case "魔法伤害", "法术强度" -> VIOLET;
                case "护盾", "治疗", "恢复" -> GREEN;
                default -> Character.isDigit(token.codePointAt(0)) ? GOLD : BODY;
            };
            line = line.append(Component.text(token, color));
            width += advance;
        }
        if (width > 0) lines.add(line.compact());
    }
}
