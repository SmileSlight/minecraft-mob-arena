package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import static dev.mobarena.fullmod.client.ClientRoster.*;

/** A short room-local feed. A replayed snapshot never requeues an already seen kill. */
final class MatchBroadcast {
    private static final int GOLD = 0xffffdc8a, RED = 0xffff7977, BLUE = 0xff73d9ff;
    private final ArrayDeque<Banner> queue = new ArrayDeque<>();
    private int room = -1, round = -1, last;
    private long started;

    record Banner(String actor, String target, boolean ally, boolean tower, boolean mine,
                  boolean victim, String title, String detail, boolean special) {}

    void clear() {
        queue.clear();
        room = round = -1;
        started = last = 0;
    }

    void update(JsonObject view, long now) {
        int nextRoom = value(view, "room"), nextRound = value(view, "round");
        if (nextRoom != room || nextRound != round) {
            clear();
            room = nextRoom;
            round = nextRound;
        }
        current(now);
        if (!view.has("announcements") || !view.get("announcements").isJsonArray()) return;
        for (var entry : view.getAsJsonArray("announcements")) {
            if (!entry.isJsonObject()) continue;
            var row = entry.getAsJsonObject();
            int seq = value(row, "seq");
            if (seq <= last) continue;
            last = seq;
            if (queue.size() >= 12) queue.removeFirst();
            if (queue.isEmpty()) started = now;
            String actor = string(row, "actor", ""), target = string(row, "target", "");
            queue.add(describe(row, value(view, "side"), actor.isEmpty() ? "" : name(actor),
                    target.isEmpty() ? "" : name(target)));
        }
    }

    private static int value(JsonObject row, String key) { return (int)number(row, key, 0); }

    static Banner describe(JsonObject row, int team, String attacker, String defender) {
        boolean ally = value(row, "side") == team, mine = flag(row, "mine"), victim = flag(row, "victim");
        String kind = string(row, "kind", ""), actor = string(row, "actor", ""), target = string(row, "target", "");
        boolean structure = kind.equals("tower") || kind.equals("inhibitor");
        int bonus = value(row, "bonus"), paid = value(row, "paid");
        String title, detail = "";
        if (structure) {
            String lane = switch (value(row, "lane")) {
                case 0 -> "上路"; case 1 -> "中路"; case 2 -> "下路"; default -> "";
            };
            String building = kind.equals("inhibitor") ? "兵营水晶" : lane.isEmpty() ? "核心守卫塔"
                    : switch (value(row, "tier")) { case 0 -> "外塔"; case 1 -> "内塔"; default -> "高地塔"; };
            title = (ally ? "敌方" : "我方") + lane + building + "已被摧毁";
            detail = (mine ? "你" : attacker.isEmpty() ? (ally ? "我方小兵" : "敌方小兵") : attacker) + " 拆毁";
            if (kind.equals("inhibitor")) detail = (ally ? "我方" : "敌方") + "攻城卫士出动";
        } else if (kind.equals("death")) {
            title = victim ? "你已阵亡" : (ally ? "敌方 " : "友方 ") + defender + " 已阵亡";
            detail = "无人获得击杀";
        } else {
            boolean first = flag(row, "first");
            int streak = value(row, "streak"), combo = value(row, "combo");
            String action = bonus > 0 ? "终结了" : "击杀了";
            title = (mine ? "你" : attacker) + " " + action + " " + (victim ? "你" : defender);
            if (first) detail = "第一滴血  +100";
            else if (bonus > 0) detail = "终结赏金  +" + bonus;
            else if (combo >= 2) detail = switch (combo) {
                case 2 -> "双杀"; case 3 -> "三杀"; case 4 -> "四杀"; default -> "五杀";
            };
            else if (streak >= 3) detail = "连续击杀  " + streak;
            if (detail.isEmpty()) detail = mine ? "击杀奖励" : victim ? "你已阵亡" : ally ? "我方击杀" : "敌方击杀";
        }
        if (paid > 0) {
            String label = structure ? (mine ? "共得" : "团队") : mine ? "共得" : "助攻";
            detail += "   ·   " + label + " +" + paid + " 金";
        }
        return new Banner(actor, target, ally, structure, mine, victim, title, detail, flag(row, "first") || bonus > 0);
    }

    Banner current(long now) {
        while (!queue.isEmpty()) {
            long duration = queue.size() > 2 ? 1_200_000_000L : queue.size() > 1 ? 1_900_000_000L : 3_100_000_000L;
            if (now - started < duration) break;
            started += duration;
            queue.removeFirst();
        }
        return queue.peekFirst();
    }

    boolean draw(GuiGraphics g, Font font, int center, int right, long now) {
        Banner b = current(now);
        if (b == null) return false;
        int ink = b.ally ? BLUE : RED;
        int accent = b.special ? GOLD : ink;
        int width = Math.clamp(Math.max(font.width(b.title), font.width(b.detail)) + 90, 210, 290);
        float scale = Math.min(1.12f, (right - 10f) / width);
        int half = width / 2, offset = Math.round(half * scale) + 3;
        int mid = Math.clamp(center, offset, Math.max(offset, right - offset));
        float appear = Math.clamp((now - started) / 180_000_000f, 0f, 1f);
        g.pose().pushMatrix();
        g.pose().translate(mid, 25 - (1 - appear) * (1 - appear) * 5);
        g.pose().scale(scale, scale);
        g.fillGradient(-half, 1, half, 34, b.ally ? 0xf219394e : 0xf34b2434, 0xf508111e);
        g.fill(-half, 0, half, 1, accent);
        g.fill(-half + 6, 34, half - 6, 35, 0xff88794d);
        int sweep = Math.round((half - 6) * appear);
        g.fill(-sweep, 33, sweep, 34, accent);
        for (int dir : new int[] {-1, 1}) {
            int end = dir < 0 ? -half : half - 2;
            g.fill(end, 2, end + 2, 33, accent);
        }
        int x = -half + 4;
        if (!b.actor.isEmpty()) MatchScoreboard.portrait(g, b.actor, b.mine ? "ring_gold" : b.ally ? "ring_blue" : "ring_red", x, 2, 31);
        else MatchArt.icon(g, b.tower ? "bot" : "ban", x + 3, 5, 25);
        x = half - 35;
        if (b.tower) rook(g, x + 15, b.ally ? RED : BLUE);
        else if (!b.target.isEmpty()) {
            MatchScoreboard.portrait(g, b.target, b.victim ? "ring_gold" : b.ally ? "ring_red" : "ring_blue", x, 2, 31);
            for (int i = 0; i < 20; i++) g.fill(x + 5 + i, 26 - i, x + 7 + i, 28 - i, 0xe3e56461);
        }
        line(g, font, b.title, 11, width - 76, 1.12f, b.special ? GOLD : 0xfffff3d6);
        line(g, font, b.detail, 25, width - 76, .93f, b.special || b.mine ? GOLD : ink);
        g.pose().popMatrix();
        return true;
    }

    private static void line(GuiGraphics g, Font font, String text, int y, int available, float preferred, int color) {
        int width = Math.max(1, font.width(text));
        float scale = Math.min(preferred, available / (float)width);
        g.pose().pushMatrix();
        g.pose().translate(0, y);
        g.pose().scale(scale, scale);
        g.drawString(font, text, -width / 2, -4, color, true);
        g.pose().popMatrix();
    }

    private static void rook(GuiGraphics g, int x, int ink) {
        g.fill(x - 9, 25, x + 10, 28, GOLD);
        g.fill(x - 6, 13, x + 7, 25, ink);
        g.fill(x - 9, 10, x + 10, 14, ink);
        for (int i = -1; i <= 1; i++) g.fill(x + i * 7 - 2, 6, x + i * 7 + 3, 10, ink);
        g.fill(x - 2, 19, x + 3, 25, 0xff101c27);
    }
}
