package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.match.MatchItems;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.imageio.ImageIO;
import javax.imageio.metadata.IIOMetadataNode;
import org.junit.Test;

import static org.junit.Assert.*;

/** The GUI does not generate mip levels. Check every packed size against the live catalogue. */
public final class MatchItemAtlasTest {
    private static final String ATLAS = "/assets/mobarena/textures/gui/match/equipment.png";

    private static BufferedImage readAtlas(List<String> ids) throws IOException {
        try (var file = MatchItemAtlasTest.class.getResourceAsStream(ATLAS)) {
            assertNotNull(ATLAS, file);
            try (var input = ImageIO.createImageInputStream(file)) {
                var reader = ImageIO.getImageReadersByFormatName("png").next();
                try {
                    reader.setInput(input);
                    var png = (IIOMetadataNode) reader.getImageMetadata(0).getAsTree("javax_imageio_png_1.0");
                    var entries = png.getElementsByTagName("tEXtEntry");
                    String order = null;
                    for (int i = 0; i < entries.getLength(); i++) {
                        var entry = (IIOMetadataNode) entries.item(i);
                        if ("MobArenaItems".equals(entry.getAttribute("keyword"))) order = entry.getAttribute("value");
                    }
                    assertEquals("Rebuild equipment.png with art/BuildShopArt.java", String.join(",", ids), order);
                    return reader.read(0);
                } finally {
                    reader.dispose();
                }
            }
        }
    }

    @Test public void shopAndSpellsResolveToDistinctPaintedTilesAtEveryScale() throws IOException {
        var items = new ArrayList<>(MatchItems.ALL);
        items.addAll(MatchItems.SPELLS);
        var ids = items.stream().map(MatchItems.Item::id).toList();
        var image = readAtlas(ids);
        assertEquals(MatchItemArt.WIDTH, image.getWidth());
        assertEquals(MatchItemArt.HEIGHT, image.getHeight());
        int top = 0;
        for (int size : List.of(128, 64, 32, 16)) {
            int columns = image.getWidth() / size;
            var tiles = new ArrayList<int[]>();
            for (int i = 0; i < ids.size(); i++) {
                String id = ids.get(i);
                var source = MatchItemArt.region(id, size);
                assertNotNull(id, source);
                assertEquals(id, size, source.size());
                assertEquals(id, (i % columns) * size, source.u());
                assertEquals(id, top + (i / columns) * size, source.v());
                int[] pixels = image.getRGB(source.u(), source.v(), size, size, null, 0, size);
                assertTrue("Blank tile " + id, Arrays.stream(pixels).anyMatch(p -> p != pixels[0]));
                for (int j = 0; j < tiles.size(); j++)
                    assertFalse("Duplicate tile " + id + " / " + ids.get(j), Arrays.equals(tiles.get(j), pixels));
                tiles.add(pixels);
            }
            top += Math.ceilDiv(ids.size(), columns) * size;
        }
        assertEquals(top, image.getHeight());
        assertNull(MatchItemArt.region("not_in_catalogue", 16));
    }
}
