package dev.mobarena.fullmod.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Shard Basin overview. Terrain and the six selection overlays are baked from MatchMap by BuildBasinPreview. */
final class MatchPreview {
    private static final Identifier BASIN = texture("valley");
    private static final Identifier ROUTES = texture("routes");
    private static final int BASE_SIZE = 1024, TILE = 512;

    private MatchPreview() {}

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath("mobarena", "textures/gui/basin/" + name + ".png");
    }

    static void draw(GuiGraphics g, int x, int y, int size, String lane) {
        if (size <= 0) return;
        // GUI textures lack mipmaps. Prefer a prefiltered crop for a small or scaled-down lobby.
        float pixels = size * Math.abs(g.pose().m00()) * Minecraft.getInstance().getWindow().getGuiScale();
        int width = pixels <= 160 ? 128 : pixels <= 320 ? 256 : pixels <= 640 ? 512 : BASE_SIZE;
        int u = width == BASE_SIZE ? 0 : BASE_SIZE - 2 * width;
        int v = width == BASE_SIZE ? 0 : BASE_SIZE;
        g.blit(RenderPipelines.GUI_TEXTURED, BASIN, x, y, u, v, size, size,
                width, width, BASE_SIZE, BASE_SIZE * 3 / 2);
        int tile = switch (lane) {
            case "top" -> 0;
            case "mid" -> 1;
            case "bot" -> 2;
            case "support" -> 3;
            case "jungle" -> 4;
            case "auto" -> 5;
            default -> -1;
        };
        if (tile >= 0) {
            int edge = width < TILE ? TILE / 2 : TILE;
            int routeU = edge < TILE ? tile * edge : tile % 3 * TILE;
            int routeV = edge < TILE ? 2 * TILE : tile / 3 * TILE;
            g.blit(RenderPipelines.GUI_TEXTURED, ROUTES, x, y, routeU, routeV,
                    size, size, edge, edge, 3 * TILE, 5 * TILE / 2);
        }
    }
}
