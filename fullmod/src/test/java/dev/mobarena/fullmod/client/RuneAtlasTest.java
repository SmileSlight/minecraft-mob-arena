package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.match.RuneBook;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.imageio.ImageIO;
import javax.imageio.metadata.IIOMetadataNode;
import org.junit.Test;

import static org.junit.Assert.*;

public class RuneAtlasTest {
    private static BufferedImage readAtlas(List<String> ids) throws IOException {
        try (var file = RuneAtlasTest.class.getResourceAsStream("/assets/mobarena/textures/gui/match/runes.png")) {
            assertNotNull(file);
            try (var input = ImageIO.createImageInputStream(file)) {
                var reader = ImageIO.getImageReadersByFormatName("png").next();
                try {
                    reader.setInput(input);
                    var png = (IIOMetadataNode) reader.getImageMetadata(0).getAsTree("javax_imageio_png_1.0");
                    var entries = png.getElementsByTagName("tEXtEntry");
                    String order = null;
                    for (int i = 0; i < entries.getLength(); i++) {
                        var entry = (IIOMetadataNode) entries.item(i);
                        if ("MobArenaRunes".equals(entry.getAttribute("keyword"))) order = entry.getAttribute("value");
                    }
                    assertEquals("Rebuild runes.png with art/BuildRuneAtlas.java", String.join(",", ids), order);
                    return reader.read(0);
                } finally {
                    reader.dispose();
                }
            }
        }
    }

    @Test public void variableWidthRuneRowsAndEveryShardHaveTheirOwnArtAtEverySize() throws IOException {
        var ids = new ArrayList<String>();
        for (int i = 0; i < RuneBook.PATHS.size(); i++) {
            var branch = RuneBook.PATHS.get(i);
            for (int k = 0; k < branch.keys().size(); k++) {
                assertEquals(ids.size(), RuneAtlas.key(i,k));
                ids.add(branch.keys().get(k).id());
            }
            assertEquals(-1, RuneAtlas.key(i, branch.keys().size()));
            for (var row : branch.rows()) for (var rune : row) ids.add(rune.id());
        }
        for (var row : RuneBook.SHARDS) for (var rune : row) ids.add(rune.id());
        for (int i = 0; i < ids.size(); i++) assertEquals(ids.get(i), i, RuneAtlas.icon(ids.get(i)));
        for (int i = 0; i < 5; i++) assertEquals(ids.size() + i, RuneAtlas.path(i));
        ids.addAll(List.of("precision","domination","sorcery","resolve","inspiration"));
        assertEquals(ids.size(), RuneAtlas.star(true));
        assertEquals(ids.size() + 1, RuneAtlas.star(false));
        ids.addAll(List.of("favorite", "empty"));
        var image = readAtlas(ids);
        assertEquals(RuneAtlas.WIDTH, image.getWidth());
        assertEquals(RuneAtlas.HEIGHT, image.getHeight());
        int top = 0;
        for (int size : List.of(128, 64, 32, 16)) {
            int columns = image.getWidth() / size;
            var tiles = new ArrayList<int[]>();
            for (int i = 0; i < ids.size(); i++) {
                String id = ids.get(i);
                var source = RuneAtlas.region(i, size);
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
        assertNull(RuneAtlas.region(RuneAtlas.icon("not_in_catalogue"), 16));
        assertNull(RuneAtlas.region(ids.size(), 128));
    }
}
