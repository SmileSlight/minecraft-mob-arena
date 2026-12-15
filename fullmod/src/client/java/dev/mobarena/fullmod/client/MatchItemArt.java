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
    private static final Map<String, Integer> TILES = new HashMap<>();
    static {
        for (var item : MatchItems.ALL) TILES.put(item.id(), TILES.size());
        for (var spell : List.of(MatchItems.BLINK, MatchItems.HEAL, MatchItems.SMITE))
            TILES.put(spell.id(), TILES.size());
    }

    private MatchItemArt() {}

    static void icon(GuiGraphics graphics, MatchItems.Item item, int x, int y, int size) {
        // The GUI shader has no mipmap support. Pick a prefiltered strip from art/BuildShopArt.java.
        Integer index = TILES.get(item.id());
        if (index == null || index >= 64) { icon(graphics, item.icon(), x, y, size); return; }
        float pixels = size * Math.abs(graphics.pose().m00()) * Minecraft.getInstance().getWindow().getGuiScale();
        int tile = pixels <= 20 ? 16 : pixels <= 40 ? 32 : pixels <= 84 ? 64 : 128;
        int yBase = switch (tile) { case 16 -> 1344; case 32 -> 1280; case 64 -> 1024; default -> 0; };
        int cols = 1024 / tile;
        graphics.blit(RenderPipelines.GUI_TEXTURED, EQUIPMENT, x, y, index % cols * tile,
                yBase + index / cols * tile, size, size, tile, tile, 1024, 1360);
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
        String stats = MatchItems.statText(item);
        if (!stats.isBlank()) lines.add(SkeletonGuide.text(stats, 0x8de5d4));
        if (!item.description().isBlank()) lines.add(SkeletonGuide.colored(item.description(), 0xd1deda));
        if (item.cooldownSeconds() > 0)
            lines.add(SkeletonGuide.text("主动冷却 " + item.cooldownSeconds() + " 秒", 0xc7b4f9));
    }
}
