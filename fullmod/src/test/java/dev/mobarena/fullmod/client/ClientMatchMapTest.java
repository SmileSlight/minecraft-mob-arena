package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.match.MatchMap;
import org.junit.Test;

import static org.junit.Assert.*;

public class ClientMatchMapTest {
    @Test public void minimapColorsFollowTheViewerOnBothTeams() {
        for (int viewer = 0; viewer < 2; viewer++) {
            assertEquals(0xff66cdff, MatchMiniMap.markerColor(viewer, viewer, false));
            assertEquals(0xffff736c, MatchMiniMap.markerColor(viewer, 1 - viewer, false));
            assertEquals(0xff54ef88, MatchMiniMap.markerColor(viewer, viewer, true));
            assertEquals(0xfff4d894, MatchMiniMap.markerColor(viewer, -1, false));
        }
    }

    @Test public void mapIdentityIncludesTheLayoutAndTheWholeOrigin() {
        var state = new JsonObject();
        state.addProperty("centerX", 8192);
        state.addProperty("groundY", 276);
        state.addProperty("centerZ", 8192);
        MatchMap valley = ClientMatchMap.from(state);
        assertEquals("rift", valley.key());
        state.addProperty("mapId", "rift");
        assertSame(valley, ClientMatchMap.from(state.deepCopy()));
        state.addProperty("mapId", "abyss");
        MatchMap bridge = ClientMatchMap.from(state);
        assertNotSame(valley, bridge);
        assertTrue(bridge.singleLane());
        assertTrue(bridge.camps().isEmpty());
        state.addProperty("centerZ", 8704);
        MatchMap shifted = ClientMatchMap.from(state);
        assertNotSame(bridge, shifted);
        assertEquals(8704, shifted.centerZ());
        state.addProperty("groundY", 277);
        assertEquals(277, ClientMatchMap.from(state).groundY());
        state.addProperty("mapId", "../other");
        assertEquals("rift", ClientMatchMap.from(state).key());
    }

    @Test public void draggingAndDrawingRoundTripEveryMinimapPixelOnEitherMap() {
        for (int center : new int[]{8192, 8704, 8192 + 7 * 512}) {
            assertEquals(center + .5 - MatchMap.HALF, ClientMatchMap.world(0, center), 0);
            assertEquals(center + .5 + MatchMap.HALF, ClientMatchMap.world(1, center), 0);
            for (int size : new int[]{72, 83, 112, 128, 225}) {
                for (int x = 0; x < size; x++) {
                    double sample = ClientMatchMap.world((double)x / (size - 1), center);
                    assertEquals(x + 17, ClientMatchMap.screen(17, size, sample, center));
                }
            }
        }
    }

    @Test public void heraldAndBaronShareOneTimerWithoutAppearingOnTheBridge() {
        var units = new JsonObject();
        units.addProperty("wave", 1);
        units.addProperty("herald", 840);
        units.addProperty("baron", 1200);
        String early = MatchHud.objectives(units, "玩家对战", false);
        assertTrue(early.contains("先锋 14:00"));
        assertFalse(early.contains("大龙"));
        assertFalse(MatchHud.objectives(units, "玩家对战", true).contains("先锋"));
        units.addProperty("herald", 0);
        assertTrue(MatchHud.objectives(units, "玩家对战", false).contains("先锋 未见"));
        units.remove("herald");
        units.addProperty("baron", 320);
        String later = MatchHud.objectives(units, "玩家对战", false);
        assertTrue(later.contains("大龙 05:20"));
        assertFalse(later.contains("先锋"));
    }

    @Test public void theBridgeShowsWaveTimingWithoutJungleTimers() {
        var units = new JsonObject();
        units.addProperty("wave", 13);
        units.addProperty("nextWave", 21);
        units.addProperty("dragon", 40);
        units.addProperty("baron", 382);
        String bridge = MatchHud.objectives(units, "人机 · 普通", true);
        assertTrue(bridge.contains("春日深渊"));
        assertTrue(bridge.contains("兵线 13"));
        assertTrue(bridge.contains("下波 00:21"));
        assertFalse(bridge.contains("龙"));
        String valley = MatchHud.objectives(units, "玩家对战", false);
        assertTrue(valley.contains("小龙 00:40"));
        assertTrue(valley.contains("大龙 06:22"));
    }
}
