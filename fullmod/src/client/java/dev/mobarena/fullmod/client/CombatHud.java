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
        for (Identifier layer : List.of(VanillaHudElements.HEALTH_BAR, VanillaHudElements.FOOD_BAR,
                VanillaHudElements.INFO_BAR, VanillaHudElements.EXPERIENCE_LEVEL, VanillaHudElements.ARMOR_BAR,
                VanillaHudElements.HELD_ITEM_TOOLTIP)) {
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
        bar(g, x, base - 26, 81, 14, s.hp() / s.maxHp(), 0xff297b59, 0xff55c095);
        if (s.shield() > 0) {
            // A full health bar still leaves its shield readable.
            int shieldWidth = Math.clamp(Math.round(79 * s.shield() / s.maxHp()), 2, 79);
            g.fill(x + 80 - shieldWidth, base - 25, x + 80, base - 22, 0xff95ddff);
        }
        bar(g, x + 101, base - 26, 81, 14, s.energy() / s.maxEnergy(), 0xff245687, 0xff589abb);
        center(g, font, (int)Math.ceil(s.hp()) + "/" + Math.round(s.maxHp()), x + 41, base - 23);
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

        int badgeX = x;
        if (s.strideTicks() > 0) badgeX = badge(g, font, badgeX, base - 39, "游射", s.strideTicks(), 0xffa6d8aa);
        if (s.hasteTicks() > 0) badgeX = badge(g, font, badgeX, base - 39, "急弦", s.hasteTicks(), 0xffebc885);
        if (s.shieldTicks() > 0 && s.shield() > 0) badge(g, font, badgeX, base - 39, "盾 " + (int)Math.ceil(s.shield()), s.shieldTicks(), 0xff9bd9ed);
        int harmfulX = x;
        Wire.Debuffs d = SkeletonClient.debuffs();
        if (d != null && mc.level != null) {
            int age = SkeletonClient.debuffAge(mc.level.getGameTime());
            int y = base - (s.strideTicks() > 0 || s.hasteTicks() > 0 || s.shieldTicks() > 0 ? 51 : 39);
            if (d.markTicks() > age) harmfulX = badge(g, font, harmfulX, y, "骨刺", d.markTicks() - age, 0xffddbd9d);
            if (d.rootTicks() > age) harmfulX = badge(g, font, harmfulX, y, "禁锢", d.rootTicks() - age, 0xffdfa1b9);
            if (d.breakTicks() > age) harmfulX = badge(g, font, harmfulX, y, "破甲", d.breakTicks() - age, 0xffedac96);
            if (d.slowTicks() > age) badge(g, font, harmfulX, y, "减速", d.slowTicks() - age, 0xff9fbfd2);
        }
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

    private static int badge(GuiGraphics g, Font font, int x, int y, String label, int ticks, int color) {
        String text = label + " " + Math.ceil(Math.max(0, ticks) / 2.0) / 10.0 + "s";
        int end = x + font.width(text) + 5;
        g.fill(x, y, end, y + 11, 0xe4212928);
        g.fill(x, y, x + 1, y + 11, color);
        g.drawString(font, text, x + 3, y + 1, color, false);
        return end + 2;
    }
}
