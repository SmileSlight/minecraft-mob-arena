package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.BattleKeys;
import dev.mobarena.fullmod.match.MatchItems;
import dev.mobarena.fullmod.match.SummonerBook;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** One-shot replacement only. A draft or a permanent template is never edited here. */
final class SpellSwapScreen extends Screen {
    private static final int W = 444, H = 216, GOLD = 0xfff1cd88, MINT = 0xff83e6d7;
    private static final int TEXT = 0xffdeeae7, DIM = 0xff82a2ab;
    private final int slot;
    private final String original;
    private final double room, round;
    private int left, top;
    private float scale;

    private SpellSwapScreen(int slot) {
        super(Component.literal("启封的秘籍"));
        this.slot = slot;
        original = SummonerHud.id(slot + 1);
        room = ClientRoster.number(MatchClient.state(), "room", -1);
        round = ClientRoster.number(MatchClient.state(), "round", -1);
    }

    static void open(int slot) {
        if (slot < 0 || slot > 1 || !SummonerHud.hasBook() || MatchClient.paused()) return;
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.screen != null || mc.player == null || mc.player.isSpectator()) return;
        if (SummonerHud.bookSlot() >= 0) {
            MatchHud.spellAim("请先使用已替换的临时技能");
            return;
        }
        if (SummonerHud.bookCooldown() > 0) {
            MatchHud.spellAim("启封的秘籍 · " + SummonerHud.bookCooldown() + " 秒后可换");
            return;
        }
        SkeletonClient.interrupt();
        mc.setScreen(new SpellSwapScreen(slot));
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override protected void init() {
        float gui = minecraft.getWindow().getGuiScale();
        float fit = Math.min((width - 10f) / W, (height - 10f) / H);
        scale = fit * gui < 2 ? fit : Math.min((float) Math.floor(fit * gui), Math.max(2, gui)) / gui;
        left = Math.round((width - W * scale) / 2);
        top = Math.round((height - H * scale) / 2);
    }

    private boolean active() {
        var state = MatchClient.state();
        return SummonerHud.hasBook() && !MatchClient.paused() && SummonerHud.bookSlot() < 0
                && SummonerHud.bookCooldown() == 0 && ClientRoster.number(state, "room", -1) == room
                && ClientRoster.number(state, "round", -1) == round && ClientRoster.number(state, "respawn", 0) == 0
                && original.equals(SummonerHud.id(slot + 1));
    }

    @Override public void tick() {
        if (minecraft.screen == this && !active()) onClose();
    }

    static int cardAt(double x, double y) {
        if (x < 12 || x >= 274 || y < 50 || y >= 174) return -1;
        int col = (int) (x - 12) / 88;
        int row = (int) (y - 50) / 42;
        if (x >= 12 + col * 88 + 85 || y >= 50 + row * 42 + 39) return -1;
        return row * 3 + col;
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        double x = (event.x() - left) / scale, y = (event.y() - top) / scale;
        if (event.button() == 1 || x >= W - 31 && y < 31) {
            onClose();
            return true;
        }
        if (event.button() != 0 || !active()) return true;
        int index = cardAt(x, y);
        if (index < 0) return true;
        String id = SummonerBook.IDS.get(index);
        if (SummonerHud.options(MatchClient.state()).contains(id)) {
            MatchClient.send("spell_swap", slot + ":" + id);
            onClose();
        }
        return true;
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        int hover = cardAt((mx - left) / scale, (my - top) / scale);
        List<String> options = SummonerHud.options(MatchClient.state());
        g.pose().pushMatrix();
        g.pose().translate(left, top);
        g.pose().scale(scale, scale);
        g.fill(0, 0, W, H, 0xffa48b58);
        g.fillGradient(1, 1, W - 1, H - 1, 0xff163340, 0xff07151c);
        g.drawString(font, "启封的秘籍", 13, 12, GOLD, false);
        g.drawString(font, "×", W - 19, 12, GOLD, false);
        g.drawString(font, "替换 " + BattleKeys.summonerLabel(slot, true) + "  ·  " + SummonerHud.name(original), 12, 31, TEXT, false);
        g.fill(282, 10, 283, H - 42, 0xff48626a);
        for (int i = 0; i < SummonerBook.IDS.size(); i++) {
            String id = SummonerBook.IDS.get(i);
            var item = MatchItems.find(id);
            boolean allowed = options.contains(id);
            int x = 12 + i % 3 * 88, y = 50 + i / 3 * 42;
            g.fill(x, y, x + 85, y + 39, hover == i ? GOLD : allowed ? 0xff517983 : 0xff253d43);
            g.fill(x + 1, y + 1, x + 84, y + 38, hover == i ? 0xff2b5054 : 0xff102931);
            MatchItemArt.icon(g, item, x + 4, y + 7, 25);
            if (!allowed) g.fill(x + 4, y + 7, x + 29, y + 32, 0x99091219);
            g.drawString(font, SummonerHud.name(id), x + 33, y + 8, allowed ? TEXT : DIM, false);
            int cd = SummonerBook.cooldown(id, (int) ClientRoster.number(MatchClient.state(), "time", 0));
            g.drawString(font, allowed ? cd + " 秒" : "不可选", x + 33, y + 22, allowed ? MINT : DIM, false);
        }
        String info = hover < 0 ? original : SummonerBook.IDS.get(hover);
        var item = MatchItems.find(info);
        if (item != null) {
            MatchItemArt.icon(g, item, 295, 13, 29);
            g.drawString(font, SummonerHud.name(info), 332, 24, GOLD, false);
            int y = 52;
            for (var line : font.split(SkeletonGuide.colored(item.description(), TEXT), 137)) {
                g.drawString(font, line, 295, y, TEXT, false);
                y += 12;
            }
        }
        g.fill(11, 184, W - 11, 185, 0xff49646a);
        g.drawString(font, "左键选择  ·  仅限一次，施放后恢复原技能", 12, 195, MINT, false);
        String back = "右键或 Esc 返回";
        g.drawString(font, back, W - 12 - font.width(back), 195, DIM, false);
        g.pose().popMatrix();
    }
}
