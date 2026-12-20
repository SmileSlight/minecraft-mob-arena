package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.match.MatchItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The inventory, shop and spell bar share one icon and gameplay description per item. */
final class MatchItemArt {
    private static final Map<String, ItemStack> ICONS = new HashMap<>();
    private static final Identifier EQUIPMENT = Identifier.fromNamespaceAndPath(
            "mobarena", "textures/gui/match/equipment.png");
    static final int WIDTH = 1024;
    private static final Map<String, Integer> TILES = new HashMap<>();
    private static final int MEDIUM_Y, SMALL_Y, TINY_Y;
    static final int HEIGHT;
    static {
        for (var item : MatchItems.ALL) TILES.put(item.id(), TILES.size());
        for (var spell : MatchItems.SPELLS)
            TILES.put(spell.id(), TILES.size());
        MEDIUM_Y = rows(128);
        SMALL_Y = MEDIUM_Y + rows(64);
        TINY_Y = SMALL_Y + rows(32);
        HEIGHT = TINY_Y + rows(16);
    }

    private MatchItemArt() {}
    private static int rows(int tile) { return Math.ceilDiv(TILES.size(), WIDTH / tile) * tile; }
    record Region(int u, int v, int size) {}
    static Region region(String id, float pixels) {
        Integer index = TILES.get(id);
        if (index == null) return null;
        int tile = pixels <= 20 ? 16 : pixels <= 40 ? 32 : pixels <= 84 ? 64 : 128;
        int band = switch (tile) { case 16 -> TINY_Y; case 32 -> SMALL_Y; case 64 -> MEDIUM_Y; default -> 0; };
        int cols = WIDTH / tile;
        return new Region(index % cols * tile, band + index / cols * tile, tile);
    }

    static void icon(GuiGraphics graphics, MatchItems.Item item, int x, int y, int size) {
        // The GUI shader has no mipmap support. Pick a prefiltered strip from art/BuildShopArt.java.
        float pixels = size * Math.abs(graphics.pose().m00()) * Minecraft.getInstance().getWindow().getGuiScale();
        var src = region(item.id(), pixels);
        if (src == null) { icon(graphics, item.icon(), x, y, size); return; }
        graphics.blit(RenderPipelines.GUI_TEXTURED, EQUIPMENT, x, y, src.u(), src.v(),
                size, size, src.size(), src.size(), WIDTH, HEIGHT);
    }

    static void icon(GuiGraphics graphics, String sprite, int x, int y, int size) {
        ItemStack stack = ICONS.computeIfAbsent(sprite, key -> {
            var id = Identifier.tryParse(key);
            var source = id == null ? null : BuiltInRegistries.ITEM.getValue(id);
            return new ItemStack(source == null || source == Items.AIR ? Items.AMETHYST_SHARD : source);
        });
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(size / 16f, size / 16f);
        graphics.renderItem(stack, 0, 0);
        graphics.pose().popMatrix();
    }

    static void details(List<Component> lines, MatchItems.Item item) {
        details(lines, item, "");
    }

    static void details(List<Component> lines, MatchItems.Item item, String extra) {
        if (extra != null && !extra.isBlank()) lines.add(SkeletonGuide.colored(extra, 0xffd585));
        String stats = MatchItems.statText(item);
        if (!stats.isBlank()) lines.add(SkeletonGuide.text(stats, 0x8de5d4));
        if (!item.description().isBlank()) lines.add(SkeletonGuide.colored(item.description(), 0xd1deda));
        if (item.cooldownSeconds() > 0) {
            String label = item.id().equals("smite") ? "充能时间 " : MatchItems.SPELLS.contains(item) ? "基础冷却 " : "主动冷却 ";
            lines.add(SkeletonGuide.text(label + item.cooldownSeconds() + " 秒", 0xc7b4f9));
        }
    }
}
