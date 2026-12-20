package dev.mobarena.fullmod.client;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import javax.imageio.ImageIO;
import org.junit.Test;
import static org.junit.Assert.*;

public final class StatusSpritesTest {
    @Test public void everyBundledStatusHasItsOwnReadableSprite() throws Exception {
        var sprites = new LinkedHashMap<String, int[]>();
        try (var stream = getClass().getResourceAsStream("/data/mobarena/mobarena/catalog/default.json")) {
            assertNotNull(stream);
            var buffs = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("buffs");
            for (String key : buffs.keySet()) {
                String file = "/assets/mobarena/textures/gui/sprites/status/" + ClientRoster.assetKey(key) + ".png";
                try (var png = getClass().getResourceAsStream(file)) {
                    assertNotNull(file, png);
                    var icon = ImageIO.read(png);
                    assertNotNull(file, icon);
                    int size = icon.getWidth();
                    assertEquals(file, size, icon.getHeight());
                    assertTrue(file, size >= 16);
                    int[] pixels = icon.getRGB(0, 0, size, size, null, 0, size);
                    assertTrue(file, Arrays.stream(pixels).anyMatch(value -> value >>> 24 > 0));
                    sprites.forEach((name, previous) -> assertFalse(name + " / " + key, Arrays.equals(previous, pixels)));
                    sprites.put(key, pixels);
                }
            }
        }
        assertTrue(sprites.containsKey("undying_totem_v18"));
        assertTrue(sprites.containsKey("duelist_focus_v18"));
        assertTrue(sprites.containsKey("witch_brew_acid_v19"));
        assertTrue(sprites.containsKey("witch_brew_frost_v19"));
        assertTrue(sprites.containsKey("witch_brew_nectar_v19"));
        assertTrue(sprites.containsKey("magma_split_stasis_v19"));
        assertTrue(sprites.containsKey("stray_frost_v19"));
        assertTrue(sprites.containsKey("dragon_perch_guard_v19"));
    }
}
