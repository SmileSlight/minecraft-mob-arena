package dev.mobarena.fullmod.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.world.entity.player.PlayerSkin;

/** The same cosmetic fits circular hero art and a square player face. */
public final class HubFrames {
    private HubFrames() {}

    public static void draw(GuiGraphics g, String frameId, int x, int y, int size) {
        HubFrameArt.draw(g, frameId == null ? "default" : frameId, x, y, size);
    }

    public static void face(GuiGraphics g, PlayerSkin skin, String frameId, int x, int y, int size) {
        int inset = Math.round(size * .22f);
        if (skin != null) PlayerFaceRenderer.draw(g, skin, x + inset, y + inset, size - 2 * inset);
        else MatchArt.icon(g, "human", x + inset, y + inset, size - 2 * inset);
        draw(g, frameId, x, y, size);
    }
}
