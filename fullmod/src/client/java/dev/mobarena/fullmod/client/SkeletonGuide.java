package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.Wire;
import net.minecraft.network.chat.Component;

import java.util.List;

/** The selection screen and inventory tooltips share the same two-layer ability guide. */
final class SkeletonGuide {
    record Entry(String model, String title, String kind, String summary, String stats, List<String> effects) {}
    static final List<Entry> ENTRIES = List.of(
        new Entry("basic", "白骨战弓", "普通攻击  ·  直射", "射出一支直行骨箭。拉开距离命中，可触发猎手步伐。",
            "射程 9.33 格   ·   基础攻速 1.65 次/秒", List.of("基础攻击力 67.2，每级增长 4.48。", "右键射击，按住按当前攻速连射。")),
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
            "触发距离 ≥ 7 格   ·   冷却 2 秒", List.of("回复 6 点能量，提高 15% 移速，持续 1.5 秒。"))
    );

    static int rank(Wire.State s, int slot) {
        return switch (slot) { case 2 -> s.q(); case 3 -> s.w(); case 4 -> s.e(); case 5 -> s.r(); default -> 1; };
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
            String rankText = s != null && s.active() && i >= 1 && i <= 4 ? "    " + rank(s, i + 1) + " / 4 阶" : "";
            lines.add(text(entry.kind() + rankText, 0x8ea8ae));
            // Short lines also fit the smallest inventory GUI at the normal Minecraft font size.
            wrap(lines, entry.summary(), 0xe6e5d9);
            if (SkeletonClient.ctrl()) {
                lines.add(Component.empty());
                lines.add(text(entry.stats(), 0x90c8dc));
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
