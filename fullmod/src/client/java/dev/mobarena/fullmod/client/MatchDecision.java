package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

import static dev.mobarena.fullmod.client.ClientRoster.flag;
import static dev.mobarena.fullmod.client.ClientRoster.number;
import static dev.mobarena.fullmod.client.ClientRoster.string;

/** A local decision dialog. Only the server counts votes, finishes a match or removes a player. */
final class MatchDecision extends Screen {
    private static final int WIDTH = 358, HEIGHT = 222, CENTER = WIDTH / 2;
    private static final int GOLD = 0xffedcf8d, BRASS = 0xff8c744c, TEXT = 0xfff8efde;
    private static final int MUTED = 0xff9badc2, BLUE = 0xff7bd7ff, RED = 0xffff958e, TEAL = 0xff71edcf;
    private static final int BUTTON_Y = 173, BUTTON_H = 29;
    private enum Choice { CLOSE, ARM, LEAVE, START, YES, NO }
    private record Action(int x, int width, Choice choice) {}

    private final int room;
    private final List<Action> actions = new ArrayList<>(3);
    private JsonObject snapshot;
    private int side, voters, needed, yes, no, seconds, cooldown;
    private boolean solo, armed;
    private String mine = "", notice = "";
    private long pendingUntil, noticeUntil;
    private float scale;
    private int left, top;
    private double cursorX, cursorY;

    private MatchDecision() {
        super(Component.literal("对局选项"));
        room = (int)number(MatchClient.state(), "room", -1);
        refresh();
    }

    static void install() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof PauseScreen pause) || !pause.showsPauseMenu() || !MatchClient.playing()) return;
            var widgets = Screens.getButtons(screen);
            String label = flag(MatchClient.state(), "soloExit") ? "退出本局" : "投降表决";
            int w = Math.max(76, client.font.width(label) + 16);
            // Keep clear of the vanilla controls, the disconnect row and buttons supplied by other mods.
            for (int y : new int[]{height - 28, 8, height / 2 - 10}) {
                for (int x : new int[]{width - w - 8, 8, (width - w) / 2}) {
                    if (x < 0 || y < 0 || x + w > width || y + 20 > height ||
                            !free(widgets, x, y, w)) continue;
                    widgets.add(Button.builder(Component.literal(label), b -> open()).bounds(x, y, w, 20).build());
                    return;
                }
            }
        });
    }

    private static boolean free(List<AbstractWidget> widgets, int x, int y, int width) {
        for (var other : widgets) {
            if (other.visible && x < other.getX() + other.getWidth() + 4 && x + width + 4 > other.getX()
                    && y < other.getY() + other.getHeight() + 4 && y + 24 > other.getY()) return false;
        }
        return true;
    }

    static void open() {
        var mc = Minecraft.getInstance();
        if (!MatchClient.playing() || mc.level == null || mc.player == null
                || mc.screen != null && !(mc.screen instanceof PauseScreen)) return;
        SkeletonClient.interrupt();
        mc.setScreen(new MatchDecision());
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override protected void init() {
        scale = Math.min(1.5f, Math.min((width - 8f) / WIDTH, (height - 8f) / HEIGHT));
        left = Math.round((width - WIDTH * scale) * .5f);
        top = Math.round((height - HEIGHT * scale) * .5f);
        actions.clear();
    }

    private boolean current() {
        return MatchClient.playing() && number(MatchClient.state(), "room", -1) == room;
    }

    @Override public void tick() {
        if (!current() && minecraft.screen == this) onClose();
    }

    private void refresh() {
        JsonObject next = MatchClient.state();
        if (next == snapshot) return;
        snapshot = next;
        side = (int)number(next, "side", 0);
        solo = flag(next, "soloExit");
        if (!solo) armed = false;
        JsonObject vote = ClientRoster.object(next, "vote");
        seconds = (int)number(vote, "seconds", 0);
        yes = (int)number(vote, "yes", 0);
        no = (int)number(vote, "no", 0);
        mine = string(vote, "mine", "");
        cooldown = (int)number(next, "voteCooldown", 0);
        voters = (int)number(vote, "voters", 0);
        if (voters == 0 && next.has("players")) {
            for (var raw : next.getAsJsonArray("players")) {
                var seat = raw.getAsJsonObject();
                if (!flag(seat, "bot") && number(seat, "side", -1) == side) voters++;
            }
        }
        needed = (int)number(vote, "needed", (4 * voters + 4) / 5);
        if (!mine.isEmpty() || cooldown > 0) pendingUntil = 0;
        String message = string(next, "message", "");
        if (!message.isBlank()) {
            notice = message;
            noticeUntil = System.nanoTime() + 3_000_000_000L;
        }
    }

    private boolean pending() { return System.nanoTime() < pendingUntil; }

    // Check both the action the player saw and the latest snapshot. A late 'yes' must not start a new vote.
    private void act(Choice choice) {
        if (choice == Choice.CLOSE) { onClose(); return; }
        if (!current() || pending()) return;
        refresh();
        if (solo) {
            if (choice == Choice.ARM) { armed = true; return; }
            if (!armed || choice != Choice.LEAVE) return;
            MatchClient.send("leave", "");
        } else {
            boolean response = choice == Choice.YES || choice == Choice.NO;
            if (response ? seconds <= 0 || !mine.isEmpty() : choice != Choice.START || seconds > 0 || cooldown > 0) return;
            MatchClient.send("surrender", choice == Choice.NO ? "no" : "yes");
        }
        pendingUntil = System.nanoTime() + 1_500_000_000L;
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        double x = (event.x() - left) / scale, y = (event.y() - top) / scale;
        if (y < BUTTON_Y || y >= BUTTON_Y + BUTTON_H) return false;
        for (var action : actions) {
            if (x >= action.x && x < action.x + action.width) {
                act(action.choice);
                actions.clear();
                return true;
            }
        }
        return false;
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (!current()) return;
        refresh();
        actions.clear();
        cursorX = (mouseX - left) / scale;
        cursorY = (mouseY - top) / scale;
        g.fill(0, 0, width, height, 0x9f020911);
        g.pose().pushMatrix();
        g.pose().translate(left, top);
        g.pose().scale(scale, scale);
        MatchScreen.plate(g, 0, 0, WIDTH, HEIGHT, 0xff193448, 0xff071320, BRASS);
        g.renderOutline(4, 4, WIDTH - 8, HEIGHT - 8, 0xff354554);
        MatchArt.icon(g, side == 0 ? "blue" : "red", 15, 12, 32);
        String title = solo ? armed ? "确认退出本局？" : "单人对局" : seconds > 0 ? "投降表决" : "发起投降";
        g.pose().pushMatrix();
        g.pose().translate(CENTER, 20);
        g.pose().scale(1.5f, 1.5f);
        g.drawString(font, title, -font.width(title) / 2, 0, GOLD, false);
        g.pose().popMatrix();
        String team = side == 0 ? "蓝方" : "红方";
        g.drawString(font, team, WIDTH - 19 - font.width(team), 23, side == 0 ? BLUE : RED, false);
        g.fill(18, 50, WIDTH - 18, 51, BRASS);
        MatchScreen.diamond(g, CENTER, 50, 3, GOLD);
        if (solo) soloExit(g);
        else vote(g);
        if (pending()) line(g, "正在等待服务器确认", 149, MUTED);
        else if (System.nanoTime() < noticeUntil) line(g, notice, 149, GOLD);
        else line(g, "Esc  返回游戏    ·    对局仍在进行", 149, MUTED);
        g.pose().popMatrix();
    }

    private void soloExit(GuiGraphics g) {
        MatchArt.icon(g, armed ? "ban" : "human", CENTER - 18, 59, 36);
        line(g, armed ? "退出后无法重新加入本局。" : "本局只有你一名真人玩家。", 102, armed ? RED : TEXT);
        line(g, armed ? "确认后结束对局并返回大厅。" : "可以直接结束本局，无需投票。", 123, MUTED);
        // Swap the exit button to the other side so a double click cannot also confirm.
        if (armed) {
            button(g, 38, 135, "确认退出", Choice.LEAVE, !pending());
            button(g, 185, 135, "继续对局", Choice.CLOSE, true);
        } else {
            button(g, 38, 135, "返回对局", Choice.CLOSE, true);
            button(g, 185, 135, "退出本局", Choice.ARM, true);
        }
    }

    private void vote(GuiGraphics g) {
        boolean active = seconds > 0;
        line(g, voters > 0 ? "本队 " + voters + " 名真人   ·   需 " + needed + " 票同意   ·   每人一票"
                : "本队真人每人一票，至少 80% 同意才通过", 65, TEXT);
        if (active) {
            int cell = 36;
            for (int i = 0; i < voters; i++) {
                int x = CENTER - voters * cell / 2 + i * cell;
                int ink = i < yes ? TEAL : i < yes + no ? RED : 0xff375267;
                g.fill(x + 2, 84, x + cell - 2, 91, ink);
            }
            line(g, "同意 " + yes + "    /    拒绝 " + no + "    /    剩余 " + seconds + " 秒", 100, seconds <= 5 ? RED : GOLD);
            line(g, mine.equals("absent") ? "本次表决开始时你未在线，可参加下一次。"
                    : mine.isEmpty() ? "通过后本队判负，提交后无法改票。"
                    : "你已投票  ·  " + (mine.equals("yes") ? "同意投降" : "拒绝投降"), 122, mine.isEmpty() ? MUTED : BLUE);
            boolean canVote = mine.isEmpty() && !pending();
            button(g, 21, 98, "返回对局", Choice.CLOSE, true);
            button(g, 130, 98, "拒绝", Choice.NO, canVote);
            button(g, 239, 98, "同意投降", Choice.YES, canVote);
        } else {
            line(g, "限时 30 秒，至少 80% 同意后本队判负。", 88, TEXT);
            line(g, "发起时自动投同意票，未通过需等待 60 秒。", 107, MUTED);
            line(g, cooldown > 0 ? "还需 " + cooldown + " 秒可再次发起" : "电脑不参与投票", 126, cooldown > 0 ? RED : BLUE);
            button(g, 38, 135, "返回对局", Choice.CLOSE, true);
            button(g, 185, 135, cooldown > 0 ? "冷却中" : "确认发起", Choice.START, cooldown == 0 && !pending());
        }
    }

    private void button(GuiGraphics g, int x, int w, String label, Choice choice, boolean enabled) {
        boolean hot = enabled && cursorX >= x && cursorX < x + w && cursorY >= BUTTON_Y && cursorY < BUTTON_Y + BUTTON_H;
        boolean warn = choice != Choice.CLOSE && choice != Choice.NO;
        int edge = !enabled ? 0xff355063 : hot ? TEXT : warn ? BRASS : 0xff51829c;
        int start = !enabled ? 0xff14232c : warn ? hot ? 0xff973d49 : 0xff683544 : hot ? 0xff287494 : 0xff205b75;
        MatchScreen.plate(g, x, BUTTON_Y, w, BUTTON_H, start, warn && enabled ? 0xff311822 : 0xff0b2032, edge);
        g.drawString(font, label, x + (w - font.width(label)) / 2, BUTTON_Y + (BUTTON_H - font.lineHeight) / 2,
                enabled ? warn ? GOLD : TEXT : MUTED, false);
        if (enabled) actions.add(new Action(x, w, choice));
    }

    private void line(GuiGraphics g, String text, int y, int color) {
        if (font.width(text) > WIDTH - 22) text = font.plainSubstrByWidth(text, WIDTH - 34) + "…";
        g.drawString(font, text, CENTER - font.width(text) / 2, y, color, false);
    }
}
