package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.Test;

import static org.junit.Assert.*;

public final class RespawnHudTest {
    private static JsonObject panel() {
        return JsonParser.parseString("""
                {"hero":"pillager","level":9,"maxLevel":18,"xp":10,"xpNeeded":1220,"skillPoints":1,
                "maxHp":1270,"maxResource":510,"resourceType":"mana","stats":{"attack_damage":103},
                "ranks":[4,1,2,1],"cooldowns":[10,20,0,1800],"goldAvailable":true,"gold":700,
                "equipmentAvailable":true,"equipment":[{"id":"boots","enabled":true}],
                "summonersAvailable":true,"summoners":[{"id":"blink","enabled":true,"cooldownTicks":270}]}
                """).getAsJsonObject();
    }

    @Test public void skillArtIsNeutralGrayWhileTransparencyAndContrastSurvive() {
        for (int color : new int[]{0x12ff0000, 0xff00ff00, 0x780000ff, 0x00765432}) {
            int pixel = RespawnIcons.grayscale(color);
            assertEquals(color >>> 24, pixel >>> 24);
            assertEquals(pixel >> 16 & 255, pixel >> 8 & 255);
            assertEquals(pixel >> 8 & 255, pixel & 255);
        }
        assertEquals(0xffffffff, RespawnIcons.grayscale(0xffffffff));
        assertEquals(0xff000000, RespawnIcons.grayscale(0xff000000));
    }

    @Test public void keepsTheOwnerAndCooldownsWithoutReactivatingInput() {
        var hud = RespawnHud.decode(panel());
        var state = hud.wire();
        assertFalse(state.active());
        assertEquals(0, state.hp(), 0);
        assertEquals(1270, state.maxHp(), 0);
        assertEquals(0, state.energy(), 0);
        assertEquals(510, state.maxEnergy(), 0);
        assertEquals(9, state.level());
        assertEquals(10, state.xp());
        assertEquals(1220, state.xpNeeded());
        assertEquals(1, state.points());
        assertArrayEquals(new int[]{4,1,2,1}, new int[]{state.q(),state.w(),state.e(),state.r()});
        assertArrayEquals(new int[]{10,20,0,1800}, new int[]{state.qCd(),state.wCd(),state.eCd(),state.rCd()});
        assertEquals("pillager", hud.stats().hero());
        assertEquals(103, hud.stats().stat("attack_damage"), 0);
        assertNull(hud.stats().castProgress());
    }

    @Test public void shopUpdatesReplaceTheDeadOwnersLoadoutWithoutChangingTheirKit() {
        var row = panel();
        var before = RespawnHud.decode(row);
        row.addProperty("gold", 400);
        row.getAsJsonArray("equipment").get(0).getAsJsonObject().addProperty("id", "long_sword");
        var after = RespawnHud.decode(row);
        assertEquals(700, before.stats().gold(), 0);
        assertEquals(400, after.stats().gold(), 0);
        assertEquals("boots", before.stats().equipment().getFirst().id());
        assertEquals("long_sword", after.stats().equipment().getFirst().id());
        assertEquals(270, after.stats().summoners().getFirst().cooldownTicks());
        assertEquals(before.wire(), after.wire());
    }
}
