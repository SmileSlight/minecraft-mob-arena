package dev.mobarena.fullmod.client;

import com.google.gson.JsonParser;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import org.junit.Test;

import static org.junit.Assert.*;

public final class MotionPreviewCommandTest {
    @Test public void everyFormAcceptsItsClipsAndStopsAfterOnePlayback() throws Exception {
        var forms = new HashSet<String>();
        try (var in = getClass().getResourceAsStream("/data/mobarena/mobarena/catalog/default.json")) {
            assertNotNull(in);
            forms.addAll(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("professions").keySet());
        }
        forms.add("ender_dragon_grounded");
        int checked = 0;
        for (String style : forms) {
            var rig = MotionLibrary.get(style);
            assertNotNull(style, rig);
            for (var clip : rig.clips().values()) {
                String label = style + "/" + clip.id();
                assertFalse(label, clip.id().isEmpty());
                assertNotEquals(label, "stop", clip.id());
                assertEquals(label, clip.id(), StringArgumentType.word().parse(new StringReader(clip.id())));
                double start = 1350;
                double duration = (clip.frames() - 1) * 1000. / clip.fps();
                var preview = new MotionPreviewCommand.Playback(17, style, clip, start);
                assertNull(label, preview.at(start - 1));
                assertSame(label, clip, preview.at(start).clip());
                assertEquals(label, 0, preview.at(start).time(), .0001);
                assertEquals(label, .5, preview.at(start + duration / 2).time(), .0001);
                assertNull(label, preview.at(start + duration));
                assertNull(label, preview.at(start + duration * 1.5));
                checked++;
            }
        }
        assertEquals(53, forms.size());
        assertEquals(1269, checked);
    }
}
