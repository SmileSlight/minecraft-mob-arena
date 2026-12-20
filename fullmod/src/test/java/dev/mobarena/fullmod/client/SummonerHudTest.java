package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.match.MatchMap;
import dev.mobarena.fullmod.match.SummonerBook;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public final class SummonerHudTest {
    @Test public void aimFollowsSpellAndNotSlot() {
        for (var id : SummonerBook.IDS) {
            assertEquals(id, !List.of("barrier", "ghost", "cleanse").contains(id), SummonerHud.targeted(id));
            assertEquals(id, "blink".equals(id), SummonerHud.directional(id));
        }
        assertTrue(SummonerHud.directional("hexflash"));
        assertTrue(SummonerHud.targeted("hexflash"));
    }

    @Test public void spellChannelsEndExactlyAtServerDeadline() {
        var state = new JsonObject();
        state.addProperty("spellTotal", 240);
        state.addProperty("spellRemain", 164);
        assertNull(SummonerHud.progress(state, 1000, 0));
        for (String id : List.of("teleport", "hexflash")) {
            state.addProperty("spellChannel", id);
            var progress = SummonerHud.progress(state, 1000, 163);
            assertEquals(id, progress.skill());
            assertEquals(1000, progress.receivedGameTime());
            assertEquals(76, progress.serverTick());
            assertEquals(240, progress.endTick());
            assertNull(SummonerHud.progress(state, 1000, 164));
        }
        state.addProperty("spellRemain", 241);
        assertNull(SummonerHud.progress(state, 1000, 0));
        state.addProperty("spellRemain", 0);
        assertNull(SummonerHud.progress(state, 1000, 0));
    }

    @Test public void teleportMapTargetUsesTheMapCameraTransform() {
        for (var key : List.of("rift", "abyss")) {
            var map = new MatchMap(3000, 80, 17777, key);
            var layout = MatchHud.Layout.of(720, 405);
            assertNull(SummonerHud.mapPoint(layout, map, layout.left() - 1, layout.top()));
            for (double x : new double[]{0, .4, .7, 1}) for (double z : new double[]{0, .5, 1}) {
                var point = SummonerHud.mapPoint(layout, map, layout.left() + x * (layout.size() - 1),
                        layout.top() + z * (layout.size() - 1));
                assertNotNull(point);
                assertEquals(ClientMatchMap.world(x, map.centerX()), point.x, 1e-7);
                assertEquals(ClientMatchMap.world(z, map.centerZ()), point.z, 1e-7);
                assertEquals(map.groundY(), point.y, 0);
            }
        }
    }

    @Test public void teleportSnapsOnlyToNearbyFriendlyTeleportAnchors() {
        var state = JsonParser.parseString("""
                {"side":1,"units":{"points":[
                {"k":"tower","side":0,"x":3,"z":0},{"k":"hero","side":1,"x":3,"z":0},
                {"k":"minion","side":1,"x":3,"z":0,"herald":true},{"k":"nexus","side":1,"x":3,"z":0},
                {"k":"tower","side":1,"x":0,"z":0},{"k":"minion","side":1,"x":2,"z":2}]}}
                """).getAsJsonObject();
        var raw = new net.minecraft.world.phys.Vec3(3, 80, 0);
        var wards = List.of(new MatchFog.Ward(3, 0, false, true, 1, 60, false),
                new MatchFog.Ward(3, 0, true, false, 0, 60, false));
        assertEquals(raw.add(-1, 0, 2), SummonerHud.snapAnchor(raw, 96, state, wards));
        assertEquals(raw.add(-3, 0, 0), SummonerHud.snapAnchor(raw.add(-2, 0, 0), 96, state, wards));
        assertEquals(raw.add(1, 0, 0), SummonerHud.snapAnchor(raw, 96, state,
                List.of(new MatchFog.Ward(4, 0, true, false, 2, 60, false))));
        var far = raw.add(0, 0, 10);
        assertSame(far, SummonerHud.snapAnchor(far, 72, state, wards));
        assertSame(raw, SummonerHud.snapAnchor(raw, 96, new JsonObject(), wards));
    }

    @Test public void bookListsOnlyValidUnusedSpellsWithoutDuplicatesOrHexflash() {
        var state = JsonParser.parseString("""
                {"spellbookUnused":["ignite","heal","foo",{},null,"hexflash","heal"]}
                """).getAsJsonObject();
        assertEquals(List.of("ignite", "heal"), SummonerHud.options(state));
        assertTrue(SummonerHud.options(new JsonObject()).isEmpty());
    }

    @Test public void allNineSpellCardsAreReachableAndGapsCannotSwap() {
        for (int i = 0; i < 9; i++) {
            int x = 12 + 88 * (i % 3), y = 50 + 42 * (i / 3);
            assertEquals(i, SpellSwapScreen.cardAt(x + 40, y + 19));
            assertEquals(i, SpellSwapScreen.cardAt(x, y));
            assertEquals(-1, SpellSwapScreen.cardAt(x + 86, y + 18));
            assertEquals(-1, SpellSwapScreen.cardAt(x, y + 40));
        }
    }
}
