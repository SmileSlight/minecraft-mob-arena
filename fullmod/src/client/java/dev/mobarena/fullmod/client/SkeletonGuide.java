package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.HeroRoster;
import dev.mobarena.fullmod.Progression;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** The selection screen and inventory tooltips share the same two-layer ability guide. */
final class SkeletonGuide {
    private static final DecimalFormat VALUE = new DecimalFormat("0.###", DecimalFormatSymbols.getInstance(Locale.ROOT));

    static String value(double number) { return VALUE.format(number); }

    record Entry(String model, String title, String kind, String summary, String stats, List<String> effects) {}
    static final List<Entry> ENTRIES = List.of(
        new Entry("basic", "白骨战弓", "普通攻击  ·  直射", "射出一支直行骨箭。拉开距离命中，可触发猎手步伐。",
            "射程 " + value(HeroRoster.SKELETON.attackRange()) + " 格   ·   初始攻速 " + value(HeroRoster.SKELETON.attackSpeed(1)) + " 次/秒",
            List.of("基础攻击力 67.2，每级增长 4.48。", "右键射击，按住按当前攻速连射。")),
        new Entry("q", "白骨回锋", "Q  ·  往返弹道", "掷出骨镖，去回程都能伤敌。带骨刺的敌人会被定在原地。",
            "能量 10   ·   冷却 5 秒   ·   射程 8 格", List.of("每程 28 / 36.4 / 44.8 / 53.2 + 36% 攻击力物理伤害。",
                "去程和回程各 0.5 秒，每程对同一目标至多命中一次。", "去程撞墙折返，回程再撞墙消散。",
                "命中骨刺目标额外禁锢 0.45 秒，降低 12 护甲，持续 3 秒。")),
        new Entry("w", "断弦脱身", "W  ·  后撤", "反身跃出，摆脱减速并获得一层短暂护盾。",
            "能量 10   ·   冷却 8 秒", List.of("后跃初速 0.85 / 0.95 / 1.05 / 1.15 格/刻。",
                "获得 28 护盾，持续 1.5 秒。禁锢期间无法后跃。")),
        new Entry("e", "急弦", "E  ·  强化", "绷紧弓弦获得护盾，在短时间内加快普攻。",
            "能量 12   ·   冷却 10 秒   ·   持续 3 秒", List.of("攻速提高 35%。", "获得 28 / 39.2 / 50.4 / 61.6 护盾。")),
        new Entry("r", "白骨猎场", "R  ·  区域控制", "选地升起环形骨桩与中央骨柱。触桩的敌人减速并被骨刺标记。",
            "能量 22   ·   冷却 17 秒   ·   射程 12 格", List.of("预警 0.6 秒后升桩，持续 3 秒。", "首次触桩造成 56 / 72.8 / 89.6 / 106.4 + 55% 攻击力物理伤害。",
                "减速 50% 持续 1.2 秒，骨刺标记持续 3 秒。", "中央半径 0.65 格，外环半径 2 至 3.4 格，中间可安全站立。")),
        new Entry("passive", "猎手步伐", "被动  ·  游射", "远距普攻命中时回复能量，并短暂提高移动速度。",
            "触发距离 ≥ 7 格   ·   冷却 2 秒", List.of("每次回复 " + passiveValues("energy") + " 点能量。",
                "提高 " + passiveValues("move_percent") + "% 移速，持续 1.5 秒。"))
    );

    static int rank(Wire.State s, int slot) {
        return switch (slot) { case 2 -> s.q(); case 3 -> s.w(); case 4 -> s.e(); case 5 -> s.r();
            case 6 -> HeroRoster.SKELETON.passiveRank(s.level()); default -> 1; };
    }

    private static String passiveValues(String key) {
        return java.util.stream.IntStream.of(1, 6, 11, 16)
                .mapToObj(level -> value(HeroRoster.SKELETON.passiveValue(key, level)))
                .collect(java.util.stream.Collectors.joining(" / "));
    }

    static int skillSlot(String model) {
        return switch (model) { case "q" -> 2; case "w" -> 3; case "e" -> 4;
            case "r" -> 5; case "passive" -> 6; default -> 0; };
    }

    static boolean canLearn(Wire.State s, int slot) {
        if (slot < 2 || slot > 5 || s.points() < 1 || rank(s, slot) == 4) return false;
        return s.level() >= Progression.requiredLevel(slot - 2, rank(s, slot) + 1);
    }

    static String learningHint(Wire.State s, int slot) {
        int current = rank(s, slot);
        if (slot == 6) return "随英雄等级 1 / 6 / 11 / 16 自动进阶";
        if (current == 4) return "已满阶";
        String verb = current == 0 ? "学习" : "升级";
        int required = Progression.requiredLevel(slot - 2, current + 1);
        if (s.level() < required) return "英雄 " + required + " 级可" + verb;
        if (s.points() == 0) return verb + "需要 1 个技能点";
        return "Ctrl + " + slot + " " + verb + "   ·   消耗 1 技能点";
    }

    static int cooldown(Wire.State s, int slot) {
        return switch (slot) { case 2 -> s.qCd(); case 3 -> s.wCd(); case 4 -> s.eCd(); case 5 -> s.rCd(); default -> 0; };
    }

    static Component text(String text, int color) {
        return Component.literal(text).withStyle(style -> style.withColor(color).withItalic(false));
    }

    static void tooltip(String model, List<Component> lines) {
        for (int i = 0; i < ENTRIES.size(); i++) {
            Entry entry = ENTRIES.get(i);
            if (!entry.model().equals(model)) continue;
            lines.clear();
            lines.add(text(entry.title(), 0xedcd8c));
            Wire.State s = SkeletonClient.state();
            boolean equipped = s != null && s.active();
            int slot = i + 1;
            String rankText = "";
            if (equipped && i > 0) rankText = rank(s, slot) == 0 ? "    未学习" : "    " + rank(s, slot) + " / 4 阶";
            lines.add(text(entry.kind() + rankText, 0x8ea8ae));
            if (equipped && i > 0) lines.add(text(learningHint(s, slot), canLearn(s, slot) ? 0xffdc87 : 0xbab296));
            // Short lines also fit the smallest inventory GUI at the normal Minecraft font size.
            wrap(lines, entry.summary(), 0xe6e5d9);
            if (SkeletonClient.ctrl()) {
                lines.add(Component.empty());
                lines.add(text(entry.stats(), 0x90c8dc));
                if (equipped && i == 0) lines.add(text("当前基础攻速 " + value(HeroRoster.SKELETON.attackSpeed(s.level())) + " 次/秒", 0x90c8dc));
                if (equipped && slot == 6 && rank(s, slot) > 0) {
                    lines.add(text("当前回复 " + value(HeroRoster.SKELETON.passiveValue("energy", s.level())) + " 能量，移速 +" +
                            value(HeroRoster.SKELETON.passiveValue("move_percent", s.level())) + "%", 0x90c8dc));
                }
                for (String line : entry.effects()) wrap(lines, line, 0xc7d0c9);
            } else {
                lines.add(text("按住 Ctrl 查看详细数据", 0x9c967f));
            }
            return;
        }
    }

    private static void wrap(List<Component> lines, String value, int color) {
        var font = net.minecraft.client.Minecraft.getInstance().font;
        var splitter = font.getSplitter();
        for (var part : splitter.splitLines(text(value, color), 235, net.minecraft.network.chat.Style.EMPTY)) {
            lines.add(text(part.getString(), color));
        }
    }
}
