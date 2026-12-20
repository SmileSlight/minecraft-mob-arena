package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.engine.EngineClock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** Owner-private authoritative charge/channel lease only, never an animation-derived timer. */
final class CastProgressBar {
    private static int left, top, width, height;
    private static boolean bounds;
    private CastProgressBar() {}
    static int height(float scale) { return Math.max(12, Math.round(18 * scale)); }
    static boolean visible() { return progress() != null; }
    private static ClientStats.CastProgress progress() {
        var spell = SummonerHud.progress();
        return spell != null ? spell : ClientStats.currentProgress();
    }
    static void clearBounds() { bounds = false; }
    static boolean contains(double x, double y) {
        return bounds && visible() && x >= left && x < left + width && y >= top && y < top + height;
    }

    static void draw(GuiGraphics graphics, Minecraft client, int center, int bottom, int availableWidth, float scale) {
        var value = progress();
        bounds = false;
        if (value == null || client.level == null) return;
        double elapsed = Math.max(0, MatchClient.gameTime(client.level.getGameTime()) - value.receivedGameTime())
                + (MatchClient.paused() ? 0 : client.getDeltaTracker().getGameTimeDeltaPartialTick(false));
        double current = value.serverTick() + elapsed;
        double total = value.endTick() - value.startedTick();
        boolean charging = value.kind().equals("charge");
        double fraction = Math.clamp(charging ? (current - value.startedTick()) / total : (value.endTick() - current) / total, 0, 1);
        int width = Math.max(64, Math.min(availableWidth, Math.round(210 * scale))), height = height(scale);
        int left = Math.clamp(center - width / 2, 4, Math.max(4, graphics.guiWidth() - width - 4));
        int top = Math.max(2, bottom - height);
        CastProgressBar.left = left; CastProgressBar.top = top;
        CastProgressBar.width = width; CastProgressBar.height = height; bounds = true;
        graphics.fill(left, top, left + width, top + height, 0xf11a252e);
        graphics.fill(left, top, left + width, top + 1, 0xffb7a16a);
        graphics.fill(left + 1, top + 2, left + 1 + (int)Math.round((width - 2) * fraction), top + height - 1,
                charging ? 0xd65a91b4 : 0xd65baf9b);
        String name = value.kind().equals("summoner") ? SummonerHud.name(value.skill())
                : ClientRoster.string(ClientRoster.skill(SkeletonClient.hero(), value.skill()), "name", value.skill());
        String time = charging && current >= value.endTick() ? "已蓄满"
                : SkeletonGuide.value(EngineClock.ticksToSeconds(Math.max(0, value.endTick() - current), client.level)) + "秒";
        String label = (charging ? "蓄力 · " : "引导 · ") + name + "  " + time;
        float textScale = Math.min(.85f, (width - 8f) / Math.max(1, client.font.width(label)));
        graphics.pose().pushMatrix();
        graphics.pose().translate(left + width / 2f, top + (height - 9 * textScale) / 2f);
        graphics.pose().scale(textScale, textScale);
        graphics.drawString(client.font, label, -client.font.width(label) / 2, 0, 0xfffff5d6, true);
        graphics.pose().popMatrix();
    }
}
