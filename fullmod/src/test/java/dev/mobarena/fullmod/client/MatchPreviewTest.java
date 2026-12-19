package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

public final class MatchPreviewTest {
    @Test public void browserChoicesRoundTripThroughRoomAndScoreboard() {
        assertEquals(List.of("rift", "abyss"), MatchPreview.OPTIONS.stream().map(option -> option.key).toList());
        for (var option : MatchPreview.OPTIONS) {
            var info = new JsonObject();
            info.addProperty("mapId", option.key);
            assertSame(option, MatchPreview.read(info));
            assertEquals(option.title, option.displayName(info));
            info.addProperty("mapName", "自定义显示名称");
            assertEquals("自定义显示名称", option.displayName(info));
            assertSame(option, MatchPreview.read(info));
        }
        assertSame(MatchPreview.RIFT, MatchPreview.read(null));
        var old = new JsonObject();
        old.addProperty("mapId", "unknown");
        assertSame(MatchPreview.RIFT, MatchPreview.read(old));
    }

    @Test public void bridgeDraftDoesNotFilterByTheInternalPlayerSlot() {
        for (var seat : List.of("top", "jungle", "mid", "bot", "support", "auto")) {
            assertEquals("", MatchPreview.ABYSS.defaultLaneFilter(seat));
            assertEquals(seat.equals("auto") ? "" : seat, MatchPreview.RIFT.defaultLaneFilter(seat));
        }
    }
}
