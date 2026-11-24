package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.Wire;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

import java.util.List;

final class CombatHud {
    private static float experienceFraction;
    private static int experienceLevel = -1;
    private static long frameTime;

    static void init() {
        StatusStrip.init();
        for (Identifier layer : List.of(VanillaHudElements.HEALTH_BAR, VanillaHudElements.FOOD_BAR,
                VanillaHudElements.INFO_BAR, VanillaHudElements.EXPERIENCE_LEVEL, VanillaHudElements.ARMOR_BAR,
                VanillaHudElements.HELD_ITEM_TOOLTIP, VanillaHudElements.STATUS_EFFECTS)) {
            HudElementRegistry.replaceElement(layer, original -> (graphics, tick) -> {
                if (!SkeletonClient.active()) original.render(graphics, tick);
            });
        }
        HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath("mobarena", "skeleton_hud"), CombatHud::draw);
    }

    private static void draw(GuiGraphics g, DeltaTracker tick) {
        Wire.State s = SkeletonClient.state();
        Minecraft mc = Minecraft.getInstance();
        if (s == null || !s.active() || mc.player == null || mc.player.isSpectator()) {
            experienceLevel = -1;
            return;
        }
        int x = g.guiWidth() / 2 - 91, base = g.guiHeight() - 23;
        Font font = mc.font;
        health(g, font, x, base - 26, s);
        bar(g, x + 101, base - 26, 81, 14, s.energy() / s.maxEnergy(), 0xff245687, 0xff589abb);
        center(g, font, Math.round(s.energy()) + "/" + Math.round(s.maxEnergy()), x + 141, base - 23);
        center(g, font, Integer.toString(s.level()), x + 91, base - 23);

        long now = System.nanoTime();
        float desired = s.xpNeeded() > 0 ? Math.clamp((float)s.xp() / s.xpNeeded(), 0, 1) : 1;
        if (experienceLevel != s.level() || now - frameTime > 1_000_000_000L) experienceFraction = desired;
        else experienceFraction += (desired - experienceFraction) * (1 - Math.exp(-(now - frameTime) / 140_000_000.0));
        frameTime = now;
        experienceLevel = s.level();
        bar(g, x, base - 11, 182, 10, experienceFraction, 0xff886936, 0xffc19a4b);
        center(g, font, s.xpNeeded() > 0 ? s.xp() + " / " + s.xpNeeded() : "满级", x + 91, base - 10);

        StatusStrip.drawHud(g, x, base - 28);
        for (int slot = 2; slot <= 5; slot++) {
            int left = x + 1 + (slot - 1) * 20, bottom = g.guiHeight() - 2;
            int cd = SkeletonGuide.cooldown(s, slot);
            if (cd > 0 || SkeletonGuide.rank(s, slot) == 0) {
                g.fill(left + 2, bottom - 17, left + 18, bottom - 1, 0x99090912);
                if (cd > 0) center(g, font, Integer.toString((cd + 19) / 20), left + 10, bottom - 13);
            }
            if (SkeletonClient.previewSlot() == slot) g.fill(left + 2, bottom - 1, left + 18, bottom, 0xffe3d3a0);
        }
        int pointsX = x + 131;
        String points = Integer.toString(s.points());
        g.fill(pointsX - 6, g.guiHeight() - 14, pointsX + 6, g.guiHeight() - 3, 0xeb162027);
        center(g, font, points, pointsX, g.guiHeight() - 13);
    }

    private static void bar(GuiGraphics g, int x, int y, int width, int height, float fraction, int dark, int light) {
        g.fill(x, y, x + width, y + height, 0xffb39e76);
        g.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0xff182326);
        int fill = Math.round((width - 2) * Math.clamp(fraction, 0, 1));
        if (fill > 0) g.fillGradient(x + 1, y + 1, x + 1 + fill, y + height - 1, light, dark);
    }

    private static void center(GuiGraphics g, Font font, String text, int x, int y) {
        g.drawString(font, text, x - font.width(text) / 2, y, 0xfff7f4e8, true);
    }

    private static void health(GuiGraphics g, Font font, int x, int y, Wire.State s) {
        float capacity = Math.max(1, Math.max(s.maxHp(), s.hp() + s.shield()));
        bar(g, x, y, 81, 14, s.hp() / capacity, 0xff297b59, 0xff55c095);
        String life = (int)Math.ceil(s.hp()) + "/" + Math.round(s.maxHp());
        if (s.shield() <= 0) {
            center(g, font, life, x + 41, y + 3);
            return;
        }
        int width = Math.clamp(Math.round(79 * s.shield() / capacity), 4, 79);
        int left = x + 1 + Math.min(Math.round(79 * s.hp() / capacity), 79 - width);
        g.fillGradient(left, y + 1, left + width, y + 13, 0xffbcecff, 0xff3d8cbe);
        g.fill(left, y + 1, left + 1, y + 13, 0xffe7f8ff);
        String shield = " +" + (int)Math.ceil(s.shield());
        int textX = x + (81 - font.width(life + shield)) / 2;
        g.drawString(font, life, textX, y + 3, 0xffffffff, true);
        g.drawString(font, shield, textX + font.width(life), y + 3, 0xffc8eeff, true);
    }
}
