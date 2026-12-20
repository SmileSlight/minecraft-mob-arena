package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.match.RuneBook;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Keys and rows may have different widths. The artwork order is checked against the catalogue in RuneAtlasTest. */
final class RuneAtlas {
    private static final Identifier ATLAS = Identifier.fromNamespaceAndPath("mobarena", "textures/gui/match/runes.png");
    private static final Map<String,Integer> INDEX = new LinkedHashMap<>();
    private static final int CRESTS, MARKERS, MEDIUM_Y, SMALL_Y, TINY_Y;
    static final int WIDTH = 1024;
    static final int HEIGHT;
    static {
        for (var path : RuneBook.PATHS) {
            path.keys().forEach(RuneAtlas::add);
            for (var row : path.rows()) row.forEach(RuneAtlas::add);
        }
        for (var row : RuneBook.SHARDS) row.forEach(RuneAtlas::add);
        CRESTS = INDEX.size();
        MARKERS = CRESTS + RuneBook.PATHS.size();
        MEDIUM_Y = height(128);
        SMALL_Y = MEDIUM_Y + height(64);
        TINY_Y = SMALL_Y + height(32);
        HEIGHT = TINY_Y + height(16);
    }
    private RuneAtlas() {}
    private static void add(RuneBook.Rune rune) {
        if (INDEX.putIfAbsent(rune.id(), INDEX.size()) != null)
            throw new IllegalStateException("Duplicate rune icon " + rune.id());
    }
    private static int height(int tile) { return Math.ceilDiv(MARKERS + 2, WIDTH / tile) * tile; }
    static int icon(String runeId) { return INDEX.getOrDefault(runeId, -1); }
    static int path(int index) { return index >= 0 && index < RuneBook.PATHS.size() ? CRESTS + index : -1; }
    static int key(int index, int key) {
        if (path(index) < 0) return -1;
        var keys = RuneBook.PATHS.get(index).keys();
        return key >= 0 && key < keys.size() ? icon(keys.get(key).id()) : -1;
    }
    static int star(boolean filled) { return MARKERS + (filled ? 0 : 1); }

    record Tile(int u, int v, int size) {}
    static Tile region(int index, float pixels) {
        if (index < 0 || index >= MARKERS + 2) return null;
        int size = pixels <= 22 ? 16 : pixels <= 42 ? 32 : pixels <= 88 ? 64 : 128;
        int y = switch (size) { case 16 -> TINY_Y; case 32 -> SMALL_Y; case 64 -> MEDIUM_Y; default -> 0; };
        int columns = WIDTH / size;
        return new Tile(index % columns * size, y + index / columns * size, size);
    }
    static void draw(GuiGraphics g, int index, int x, int y, int size, int tint) {
        float pixels = size * Math.abs(g.pose().m00()) * Minecraft.getInstance().getWindow().getGuiScale();
        Tile t = region(index, pixels);
        if (t != null)
            g.blit(RenderPipelines.GUI_TEXTURED, ATLAS, x, y, t.u(), t.v(), size, size,
                    t.size(), t.size(), WIDTH, HEIGHT, tint);
    }
}
