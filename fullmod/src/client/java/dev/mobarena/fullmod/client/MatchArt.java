package dev.mobarena.fullmod.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Draft emblems, packed once at four resolutions by art/build_match_art.py. */
final class MatchArt {
    private static final Identifier ATLAS = Identifier.fromNamespaceAndPath("mobarena", "textures/gui/match/insignia.png");
    private static final int WIDTH = 1024;

    private MatchArt() {}

    static void icon(GuiGraphics g, String key, int x, int y, int size) {
        if (size <= 0 || key == null) return;
        int index = switch (key) {
            case "top" -> 0;
            case "jungle" -> 1;
            case "mid" -> 2;
            case "bot" -> 3;
            case "support" -> 4;
            case "auto" -> 5;
            case "fighter" -> 6;
            case "tank" -> 7;
            case "mage" -> 8;
            case "assassin" -> 9;
            case "marksman" -> 10;
            case "enchanter" -> 11;
            case "bot_ai" -> 12;
            case "human" -> 13;
            case "easy" -> 14;
            case "normal" -> 15;
            case "hard" -> 16;
            case "ban" -> 17;
            case "pick" -> 18;
            case "ready" -> 19;
            case "lock" -> 20;
            case "blue" -> 21;
            case "red" -> 22;
            case "ring_gold" -> 23;
            case "ring_blue" -> 24;
            case "ring_red" -> 25;
            case "ring_idle" -> 26;
            default -> -1;
        };
        if (index < 0) return;
        // GUI quads have no mipmaps. Choose a prefiltered band using the on-screen footprint.
        float pixels = size * Math.abs(g.pose().m00()) * Minecraft.getInstance().getWindow().getGuiScale();
        int tile = pixels <= 20 ? 16 : pixels <= 40 ? 32 : pixels <= 83 ? 64 : 160;
        int baseY = switch (tile) {
            case 16 -> 960;
            case 32 -> 928;
            case 64 -> 800;
            default -> 0;
        };
        int columns = WIDTH / tile;
        int u = index % columns * tile;
        int v = baseY + index / columns * tile;
        g.blit(RenderPipelines.GUI_TEXTURED, ATLAS, x, y, u, v, size, size, tile, tile, WIDTH, WIDTH);
    }
}
