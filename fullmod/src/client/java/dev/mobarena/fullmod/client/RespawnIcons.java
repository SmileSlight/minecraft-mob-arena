package dev.mobarena.fullmod.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.mobarena.fullmod.match.MatchItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/** Render-only grayscale copies. The living player's item models and shop atlas remain untouched. */
final class RespawnIcons {
    private static final Map<String, Identifier> CACHE = new HashMap<>();
    private static boolean spellsLoaded;

    private RespawnIcons() {}

    static void clear() {
        var textures = Minecraft.getInstance().getTextureManager();
        for (var id : CACHE.values()) if (id != null) textures.release(id);
        CACHE.clear();
        spellsLoaded = false;
    }

    static void skill(GuiGraphics g, ItemStack item, int x, int y, int size) {
        if (item.isEmpty()) return;
        String model = SkeletonClient.model(item);
        if (model.startsWith("kit/")) {
            String hero = ClientRoster.heroOfModel(model);
            int slot = SkeletonGuide.skillSlot(model);
            String skill = ClientRoster.skillId(hero, slot, true);
            if (!skill.isEmpty()) model = ClientRoster.skillSelector(hero, skill, slot);
        }
        if (model.startsWith("skill_icon/") && !CACHE.containsKey(model)) {
            String path = "textures/item/skill/" + model.substring("skill_icon/".length()) + ".png";
            try (var image = read(path)) {
                upload(model, image, 0, 0, image.getWidth(), image.getHeight());
            } catch (IOException | IllegalArgumentException ignored) {
                CACHE.put(model, null);
            }
        }
        if (draw(g, model, x, y, size)) return;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(size / 16f, size / 16f);
        g.renderItem(item, 0, 0);
        g.fill(0, 0, 16, 16, 0xbc474b50);
        g.pose().popMatrix();
    }

    static void spell(GuiGraphics g, String id, int x, int y, int size) {
        if (!spellsLoaded) {
            spellsLoaded = true;
            // Decode the shop atlas once and retain only the small spell tiles.
            try (var sheet = read("textures/gui/match/equipment.png")) {
                for (var spell : MatchItems.SPELLS) {
                    var tile = MatchItemArt.region(spell.id(), 64);
                    if (tile != null && tile.u() + tile.size() <= sheet.getWidth()
                            && tile.v() + tile.size() <= sheet.getHeight())
                        upload("spell/" + spell.id(), sheet, tile.u(), tile.v(), tile.size(), tile.size());
                }
            } catch (IOException | IllegalArgumentException ignored) {
                // Resource packs without the atlas can still show the backing item below.
            }
        }
        if (draw(g, "spell/" + id, x, y, size)) return;
        var spell = MatchItems.find(id);
        if (spell != null) MatchItemArt.icon(g, spell.icon(), x, y, size);
        g.fill(x, y, x + size, y + size, 0xbc474b50);
    }

    private static NativeImage read(String path) throws IOException {
        var resources = Minecraft.getInstance().getResourceManager();
        try (var input = resources.open(Identifier.fromNamespaceAndPath("mobarena", path))) {
            return NativeImage.read(NativeImage.Format.RGBA, input);
        }
    }

    private static void upload(String key, NativeImage src, int u, int v, int width, int height) {
        var id = Identifier.fromNamespaceAndPath("mobarena", "respawn/" + key);
        try (var image = new NativeImage(width, height, false)) {
            for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
                image.setPixel(x, y, grayscale(src.getPixel(u + x, v + y)));
            }
            var texture = new DynamicTexture(id::toString, image);
            texture.setPixels(null);
            Minecraft.getInstance().getTextureManager().register(id, texture);
            CACHE.put(key, id);
        }
    }

    static int grayscale(int argb) {
        int luma = (54 * (argb >> 16 & 255) + 183 * (argb >> 8 & 255) + 19 * (argb & 255)) >> 8;
        return (argb & 0xff000000) | luma * 0x010101;
    }

    private static boolean draw(GuiGraphics g, String key, int x, int y, int size) {
        var icon = CACHE.get(key);
        if (icon == null) return false;
        g.blit(RenderPipelines.GUI_TEXTURED, icon, x, y, 0, 0, size, size, size, size);
        return true;
    }
}
