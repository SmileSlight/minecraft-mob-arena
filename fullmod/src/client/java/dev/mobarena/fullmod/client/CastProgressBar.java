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
    static int reserved(float scale) { return visible() ? height(scale) + 3 : 0; }

    static double fraction(ClientStats.CastProgress value, double current) {
        double total = value.endTick() - value.startedTick();
        if (total <= 0) return 0;
        double ticks = value.kind().equals("charge") ? current - value.startedTick() : value.endTick() - current;
        return Math.clamp(ticks / total, 0, 1);
    }

    static String timeLeft(double seconds) {
        // A fixed number of digits keeps the name from moving during the countdown.
        int hundredths = (int)Math.ceil(Math.max(0, seconds) * 100 - 1.0e-8);
        return hundredths / 100 + "." + hundredths / 10 % 10 + hundredths % 10 + "秒";
    }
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
        boolean charging = value.kind().equals("charge");
        double fraction = fraction(value, current);
        int width = Math.max(64, Math.min(availableWidth, Math.round(210 * scale))), height = height(scale);
        int left = Math.clamp(center - width / 2, 4, Math.max(4, graphics.guiWidth() - width - 4));
        int top = Math.max(2, bottom - height);
        CastProgressBar.left = left; CastProgressBar.top = top;
        CastProgressBar.width = width; CastProgressBar.height = height; bounds = true;
        graphics.fill(left, top, left + width, top + height, 0xf11a252e);
        graphics.fill(left, top, left + width, top + 1, 0xffb7a16a);
        boolean recast = value.kind().equals("recast");
        graphics.fill(left + 1, top + 2, left + 1 + (int)Math.round((width - 2) * fraction), top + height - 1,
                charging ? 0xd65a91b4 : recast ? 0xd68c6be8 : 0xd65baf9b);
        String name = value.kind().equals("summoner") ? SummonerHud.name(value.skill())
                : ClientRoster.string(ClientRoster.skill(SkeletonClient.hero(), value.skill()), "name", value.skill());
        String time = charging && current >= value.endTick() ? "已蓄满"
                : timeLeft(EngineClock.ticksToSeconds(Math.max(0, value.endTick() - current), client.level));
        String mode = charging ? "蓄力" : value.kind().equals("windup") ? "蓄势" : recast ? "二段" : "引导";
        String label = mode + " · " + name + "  " + time;
        if (client.font.width(label) * .7f > width - 8) label = name + " " + time;
        float textScale = Math.min(.85f, (width - 8f) / Math.max(1, client.font.width(label)));
        graphics.pose().pushMatrix();
        graphics.pose().translate(left + width / 2f, top + (height - 9 * textScale) / 2f);
        graphics.pose().scale(textScale, textScale);
        graphics.drawString(client.font, label, -client.font.width(label) / 2, 0, 0xfffff5d6, true);
        graphics.pose().popMatrix();
    }
}
