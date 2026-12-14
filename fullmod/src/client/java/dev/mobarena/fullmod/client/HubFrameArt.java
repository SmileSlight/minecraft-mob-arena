package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.match.HubCatalog;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Portrait bezels are packed in HubCatalog.FRAMES order by art/build_hub_frames.py. */
public final class HubFrameArt {
    private static final Identifier ATLAS = Identifier.fromNamespaceAndPath("mobarena", "textures/gui/hub/frames.png");
    private static final int WIDTH = 1024;
    private static final Map<String, Integer> INDEX = new HashMap<>();
    private static final Map<Integer, String> WORN = new HashMap<>();

    static {
        for (int i = 0; i < HubCatalog.FRAMES.size(); i++) INDEX.put(HubCatalog.FRAMES.get(i).id(), i);
    }

    private HubFrameArt() {}

    public static void wear(int entityId, String frameId) {
        if (!INDEX.containsKey(frameId) || "default".equals(frameId)) WORN.remove(entityId);
        else WORN.put(entityId, frameId);
    }

    public static String frameFor(int entityId) { return WORN.getOrDefault(entityId, "default"); }

    public static void clear() { WORN.clear(); }

    public static void draw(GuiGraphics g, String frameId, int x, int y, int size) {
        if (size <= 0) return;
        int index = INDEX.getOrDefault(frameId, 0);
        // Pick a prefiltered tile so the narrow ring stays continuous on small avatars.
        float pixels = size * Math.abs(g.pose().m00()) * Minecraft.getInstance().getWindow().getGuiScale();
        int tile = pixels <= 29 ? 24 : pixels <= 56 ? 40 : pixels <= 124 ? 96 : 192;
        int band = switch (tile) {
            case 24 -> 1000;
            case 40 -> 960;
            case 96 -> 768;
            default -> 0;
        };
        int columns = WIDTH / tile;
        int u = index % columns * tile;
        int v = band + index / columns * tile;
        g.blit(RenderPipelines.GUI_TEXTURED, ATLAS, x, y, u, v, size, size, tile, tile, WIDTH, WIDTH);
    }
}
