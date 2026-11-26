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
    private static final int HOTBAR_WIDTH = 182;
    private static final float PREFERRED_SCALE = 1.45f;
    private static float experienceFraction;
    private static int experienceLevel = -1;
    private static long frameTime;

    static void init() {
        ClientStats.init();
        StatusStrip.init();
        for (Identifier layer : List.of(VanillaHudElements.HEALTH_BAR, VanillaHudElements.FOOD_BAR,
                VanillaHudElements.INFO_BAR, VanillaHudElements.EXPERIENCE_LEVEL, VanillaHudElements.ARMOR_BAR,
                VanillaHudElements.HELD_ITEM_TOOLTIP, VanillaHudElements.STATUS_EFFECTS)) {
            HudElementRegistry.replaceElement(layer, original -> (graphics, tick) -> {
                if (!combatVisible(Minecraft.getInstance())) original.render(graphics, tick);
            });
        }
        HudElementRegistry.replaceElement(VanillaHudElements.HOTBAR, original -> (graphics, tick) -> {
            Minecraft mc = Minecraft.getInstance();
            if (!combatVisible(mc)) original.render(graphics, tick);
            else if (!CombatPreferences.details()) drawHotbar(graphics, mc, SkeletonClient.state());
        });
        HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath("mobarena", "skeleton_hud"), CombatHud::draw);
    }

    private static boolean combatVisible(Minecraft mc) {
        return SkeletonClient.active() && mc.player != null && !mc.player.isSpectator();
    }

    private static float scale(GuiGraphics g, Minecraft mc) {
        int span = HOTBAR_WIDTH + (mc.player != null && !mc.player.getOffhandItem().isEmpty() ? 46 : 0);
        return Math.max(.25f, Math.min(PREFERRED_SCALE,
                Math.min((g.guiWidth() - 12) / (float) span, (g.guiHeight() - 12) / 110f)));
    }

    private static float left(GuiGraphics g, float scale) { return (g.guiWidth() - HOTBAR_WIDTH * scale) / 2; }
    private static float top(GuiGraphics g, float scale) { return g.guiHeight() - 23 * scale - 2; }

    private static void drawHotbar(GuiGraphics g, Minecraft mc, Wire.State s) {
        float scale = scale(g, mc);
        g.pose().pushMatrix();
        g.pose().translate(left(g, scale), top(g, scale));
        g.pose().scale(scale, scale);
        g.fill(0, 0, HOTBAR_WIDTH, 23, 0xff74694f);
        g.fill(1, 1, HOTBAR_WIDTH - 1, 22, 0xf21a2529);
        int selected = mc.player.getInventory().getSelectedSlot();
        for (int i = 0; i < 9; i++) {
            int x = 1 + i * 20;
            boolean chosen = selected == i;
            g.fill(x, 1, x + 20, 22, chosen ? 0xffdec58b : 0xff4c5653);
            g.fillGradient(x + 1, 2, x + 19, 21, chosen ? 0xff344b47 : 0xff283437, 0xff101a20);
            var item = mc.player.getInventory().getItem(i);
            if (!item.isEmpty()) {
                g.renderItem(item, x + 2, 3);
                g.renderItemDecorations(mc.font, item, x + 2, 3);
            }
            if (SkeletonClient.previewSlot() == i + 1) g.fill(x + 2, 21, x + 18, 22, 0xffffe4a5);
        }
        if (!mc.player.getOffhandItem().isEmpty()) {
            int x = mc.player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? -23 : HOTBAR_WIDTH + 3;
            g.fill(x, 1, x + 20, 22, 0xff4c5653);
            g.fillGradient(x + 1, 2, x + 19, 21, 0xff283437, 0xff101a20);
            g.renderItem(mc.player.getOffhandItem(), x + 2, 3);
            g.renderItemDecorations(mc.font, mc.player.getOffhandItem(), x + 2, 3);
        }
        String points = Integer.toString(s.points());
        int pointsX = 131;
        g.fill(pointsX - 6, 9, pointsX + 6, 20, 0xeb162027);
        center(g, mc.font, points, pointsX, 10);
        g.pose().popMatrix();
    }

    private static void draw(GuiGraphics g, DeltaTracker tick) {
        Wire.State s = SkeletonClient.state();
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui) { CombatPanels.hidden(); return; }
        if (s == null || !s.active() || mc.player == null || mc.player.isSpectator()) {
            experienceLevel = -1;
            CombatPanels.hidden();
            if (mc.player != null && !mc.player.isSpectator()) StatusStrip.drawHud(g, g.guiWidth() / 2 - 91, g.guiHeight() - 51);
            return;
        }
        if (CombatPreferences.details()) {
            CombatPanels.draw(g, mc, s);
            return;
        }
        CombatPanels.hidden();
        float scale = scale(g, mc);
        float left = left(g, scale), top = top(g, scale);
        g.pose().pushMatrix();
        g.pose().translate(left, top);
        g.pose().scale(scale, scale);
        int x = 0, base = 0;
        Font font = mc.font;
        health(g, font, x, base - 26, s);
        String resource = SkeletonClient.heroState() == null ? "energy" : SkeletonClient.heroState().resourceType();
        int dark = resource.equals("rage") ? 0xff872e25 : resource.equals("energy") ? 0xff807030 : 0xff245687;
        int light = resource.equals("rage") ? 0xffdc6647 : resource.equals("energy") ? 0xffd4bd5c : 0xff589abb;
        bar(g, x + 101, base - 26, 81, 14, s.maxEnergy() > 0 ? s.energy() / s.maxEnergy() : 0, dark, light);
        centerFit(g, font, s.maxEnergy() > 0 ? Math.round(s.energy()) + "/" + Math.round(s.maxEnergy()) : "无资源", x + 141, base - 23, 77);
        centerFit(g, font, Integer.toString(s.level()), x + 91, base - 23, 17);

        long now = System.nanoTime();
        float desired = s.xpNeeded() > 0 ? Math.clamp((float)s.xp() / s.xpNeeded(), 0, 1) : 1;
        if (experienceLevel != s.level() || now - frameTime > 1_000_000_000L) experienceFraction = desired;
        else experienceFraction += (desired - experienceFraction) * (1 - Math.exp(-(now - frameTime) / 140_000_000.0));
        frameTime = now;
        experienceLevel = s.level();
        bar(g, x, base - 11, 182, 10, experienceFraction, 0xff886936, 0xffc19a4b);
        center(g, font, s.xpNeeded() > 0 ? s.xp() + " / " + s.xpNeeded() : "满级", x + 91, base - 10);

        g.pose().popMatrix();
        StatusStrip.drawHud(g, Math.round(left), Math.round(top - 28 * scale),
                Math.round(HOTBAR_WIDTH * scale), scale);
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

    private static void centerFit(GuiGraphics g, Font font, String text, int x, int y, int width) {
        float scale = Math.min(1, width / (float) Math.max(1, font.width(text)));
        g.pose().pushMatrix();
        g.pose().translate(x, y + (9 - 9 * scale) / 2);
        g.pose().scale(scale, scale);
        center(g, font, text, 0, 0);
        g.pose().popMatrix();
    }

    private static void health(GuiGraphics g, Font font, int x, int y, Wire.State s) {
        float capacity = Math.max(1, Math.max(s.maxHp(), s.hp() + s.shield()));
        bar(g, x, y, 81, 14, s.hp() / capacity, 0xff297b59, 0xff55c095);
        String life = (int)Math.ceil(s.hp()) + "/" + Math.round(s.maxHp());
        if (s.shield() <= 0) {
            centerFit(g, font, life, x + 41, y + 3, 77);
            return;
        }
        int width = Math.clamp(Math.round(79 * s.shield() / capacity), 4, 79);
        int left = x + 1 + Math.min(Math.round(79 * s.hp() / capacity), 79 - width);
        g.fillGradient(left, y + 1, left + width, y + 13, 0xffbcecff, 0xff3d8cbe);
        g.fill(left, y + 1, left + 1, y + 13, 0xffe7f8ff);
        String shield = " +" + (int)Math.ceil(s.shield());
        float scale = Math.min(1, 77f / Math.max(1, font.width(life + shield)));
        g.pose().pushMatrix();
        g.pose().translate(x + 40.5f, y + 3 + (9 - 9 * scale) / 2);
        g.pose().scale(scale, scale);
        int textX = -font.width(life + shield) / 2;
        g.drawString(font, life, textX, 0, 0xffffffff, true);
        g.drawString(font, shield, textX + font.width(life), 0, 0xffc8eeff, true);
        g.pose().popMatrix();
    }
}
