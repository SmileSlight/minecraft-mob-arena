package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.match.MatchMap;
import dev.mobarena.fullmod.match.SummonerBook;
import java.util.List;
import net.minecraft.world.phys.Vec3;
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

    @Test public void teleportOffersOnlyFriendlyLiveAnchorsAndKeepsTheirIds() {
        var state = JsonParser.parseString("""
                {"side":1,"units":{"points":[
                {"id":1,"k":"tower","side":0,"x":3,"z":0},{"id":2,"k":"hero","side":1,"x":3,"z":0},
                {"id":3,"k":"minion","side":1,"x":3,"z":0,"herald":true},{"id":4,"k":"nexus","side":1,"x":3,"z":0},
                {"id":5,"k":"tower","side":1,"x":0,"z":0},{"id":6,"k":"minion","side":1,"x":2,"z":2}]}}
                """).getAsJsonObject();
        var wards = List.of(new MatchFog.Ward(7, 3, 0, false, true, 1, 60, false),
                new MatchFog.Ward(8, 3, 0, true, false, 0, 60, false),
                new MatchFog.Ward(9, 4, 0, true, true, 2, 60, false));
        var anchors = TeleportTargets.anchors(state, wards, 80);
        assertEquals(List.of(5, 6, 9), anchors.stream().map(TeleportTargets.Anchor::id).toList());
        assertTrue(TeleportTargets.anchors(new JsonObject(), wards, 80).isEmpty());
        assertEquals(List.of(5, 6), TeleportTargets.anchors(state, List.of(), 80).stream()
                .map(TeleportTargets.Anchor::id).toList());
    }

    @Test public void markerHitTestIncludesCornersAtEveryMapScaleButNeverEmptyGround() {
        for (String name : List.of("rift", "abyss")) {
            var map = new MatchMap(8192, 276, 8192, name);
            var foot = new Vec3(8238.5, 276, 8286.5);
            for (int size = 72; size <= 128; size++) {
                var layout = new MatchHud.Layout(250, 7, size, 22, true);
                int px = ClientMatchMap.screen(layout.left(), size, foot.x, map.centerX());
                int pz = ClientMatchMap.screen(layout.top(), size, foot.z, map.centerZ());
                var anchors = List.of(new TeleportTargets.Anchor(10, "tower", foot));
                for (int dx : new int[]{-3, 0, 3}) for (int dz : new int[]{-3, 0, 3})
                    assertSame(anchors.getFirst(), TeleportTargets.minimap(anchors, layout, map, px + dx + .91, pz + dz + .95));
                assertNull(TeleportTargets.minimap(anchors, layout, map, px + 4, pz));
                assertNull(TeleportTargets.minimap(anchors, layout, map, layout.left() - 1, pz));
            }
        }
    }

    @Test public void sceneRayHitsUpperTowerBeforeGroundAndChoosesFrontUnit() {
        var tower = new TeleportTargets.Anchor(12, "tower", Vec3.ZERO);
        var minion = new TeleportTargets.Anchor(13, "minion", new Vec3(4, 0, 0));
        var ward = new TeleportTargets.Anchor(14, "ward", new Vec3(-2, 0, 0));
        var anchors = List.of(minion, tower, ward);
        for (double h : new double[]{.55, 2.7, 4.5, 6.5}) {
            double behind = h / Math.tan(Math.toRadians(56));
            assertSame(tower, TeleportTargets.scene(anchors, new Vec3(-behind, h * 2, 0), new Vec3(behind, 0, 0)));
        }
        assertSame(minion, TeleportTargets.scene(anchors, new Vec3(1, 5, 0), new Vec3(5, 0, 0)));
        assertSame(ward, TeleportTargets.scene(anchors, new Vec3(-2, 8, 0), ward.foot()));
        assertNull(TeleportTargets.scene(anchors, new Vec3(0, 8, 5), new Vec3(5, 0, 5)));
        assertNull(TeleportTargets.scene(anchors, new Vec3(0, 8, 0), null));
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
