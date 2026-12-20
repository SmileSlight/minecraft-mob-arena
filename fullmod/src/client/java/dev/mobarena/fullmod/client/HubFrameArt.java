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
    record Region(int u, int v, int size) {}

    // Match build_hub_frames.py. Each cell includes a transparent texel on all four sides.
    private static final Region[] LARGE = band(194, 0), MEDIUM = band(92, 776),
            SMALL = band(40, 960), TINY = band(24, 1000);

    private static Region[] band(int cell, int top) {
        int columns = WIDTH / cell;
        var regions = new Region[HubCatalog.FRAMES.size()];
        for (int i = 0; i < regions.length; i++)
            regions[i] = new Region(i % columns * cell + 1, top + i / columns * cell + 1, cell - 2);
        return regions;
    }

    static Region source(String frameId, float pixels) {
        var band = pixels <= 29 ? TINY : pixels <= 56 ? SMALL : pixels <= 124 ? MEDIUM : LARGE;
        return band[INDEX.getOrDefault(frameId, 0)];
    }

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
        // Pick a prefiltered tile so the narrow ring stays continuous on small avatars.
        float pixels = size * Math.abs(g.pose().m00()) * Minecraft.getInstance().getWindow().getGuiScale();
        var region = source(frameId, pixels);
        g.blit(RenderPipelines.GUI_TEXTURED, ATLAS, x, y, region.u(), region.v(),
                size, size, region.size(), region.size(), WIDTH, WIDTH);
    }
}
