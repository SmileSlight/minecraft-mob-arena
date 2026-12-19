package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.MatchMap;
import dev.mobarena.fullmod.match.SightMask;
import org.junit.Test;

import static org.junit.Assert.*;

public class MapLayoutSightTest {
    @Test public void bridgeAndRiftCastAgainstTheirOwnWallsAndBrush() {
        for (String key : new String[]{"abyss", "rift"}) {
            var map = new MatchMap(8192, 276, key.equals("abyss") ? 8704 : 8192, key);
            var field = new MatchSightField(map);
            var otherTeam = new MatchSightField(map);
            boolean wall = false, brush = false;
            for (int i = 0; i < SightMask.CELLS && (!wall || !brush); i++) {
                var from = map.at(i % SightMask.WIDTH - MatchMap.HALF, i / SightMask.WIDTH - MatchMap.HALF);
                if (!map.inside(from) || map.wall(from) || map.brush(from)) continue;
                var ahead = from.add(1, 0, 0);
                if (!brush && map.brush(ahead) && !map.wall(ahead)) {
                    field.clear();
                    field.add(from, 4);
                    assertTrue(field.visible(from));
                    assertFalse(key, field.visible(ahead));
                    field.add(from, 4, true);
                    assertTrue(key, field.visible(ahead));
                    assertTrue(field.detected(ahead));
                    assertFalse(otherTeam.visible(ahead));
                    assertFalse(otherTeam.detected(ahead));
                    brush = true;
                }
                if (!wall && map.wall(ahead)) {
                    field.clear();
                    field.add(from, 4, true);
                    assertTrue(field.visible(ahead));
                    assertFalse(key, field.visible(from.add(2, 0, 0)));
                    wall = true;
                }
            }
            assertTrue(key, wall);
            assertTrue(key, brush);
            assertTrue(SightMask.decode(otherTeam.encoded()).isEmpty());
        }
    }
}
