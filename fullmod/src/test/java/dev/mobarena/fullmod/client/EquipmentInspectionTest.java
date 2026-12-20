package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.Test;

import static org.junit.Assert.*;

public final class EquipmentInspectionTest {
    private static JsonObject loadout() {
        return JsonParser.parseString("""
                {"equipment":["sword","",null,"","", "last", "not_boots"],
                 "bootSlot":true, "boots":"shoes",
                 "gearInfo":{"sword":"战斗层数 8", "shoes":"任务达成"}}
                """).getAsJsonObject();
    }

    @Test public void independentBootSlotDoesNotDisplaceGearOrReadPastTheSixthSlot() {
        var view = loadout();
        assertEquals(7, MatchScoreboard.slotCount(view));
        assertEquals("last", MatchScoreboard.equipmentId(view, 5));
        assertEquals("shoes", MatchScoreboard.equipmentId(view, 6));
        view.remove("boots");
        assertEquals("", MatchScoreboard.equipmentId(view, 6));
        view.addProperty("boots", "shoes");
        view.remove("bootSlot");
        assertEquals(6, MatchScoreboard.slotCount(view));
        assertEquals("", MatchScoreboard.equipmentId(view, 6));
    }

    @Test public void progressOnlyForMatchingLiveLocalSlots() {
        var state = loadout();
        var view = loadout();
        view.remove("gearInfo");
        assertEquals("战斗层数 8", MatchScoreboard.privateGearInfo(view, 0, true, state));
        assertEquals("任务达成", MatchScoreboard.privateGearInfo(view, 6, true, state));
        assertEquals("", MatchScoreboard.privateGearInfo(view, 0, false, state));
        assertEquals("", MatchScoreboard.privateGearInfo(null, 0, true, state));
        state.getAsJsonArray("equipment").remove(0);
        assertEquals("", MatchScoreboard.privateGearInfo(view, 0, true, state));
        view.addProperty("seen", 120);
        assertEquals("", MatchScoreboard.privateGearInfo(view, 6, true, state));
        assertEquals("shoes", MatchScoreboard.equipmentId(view, 6));
    }

    @Test public void missingOrPartialSnapshotCannotImpersonateSelf() {
        var state = new JsonObject();
        var view = new JsonObject();
        assertFalse(MatchScoreboard.isSelf(null, state));
        assertFalse(MatchScoreboard.isSelf(view, state));
        view.addProperty("id", "a");
        state.addProperty("self", "a");
        assertTrue(MatchScoreboard.isSelf(view, state));
        assertEquals("", MatchScoreboard.equipmentId(view, 0));
        view.addProperty("equipment", false);
        assertEquals("", MatchScoreboard.equipmentId(view, 0));
        assertEquals("", MatchScoreboard.equipmentId(loadout(), 2));
        view.addProperty("bootSlot", "true");
        view.addProperty("boots", "shoes");
        assertEquals(6, MatchScoreboard.slotCount(view));
        assertEquals("", MatchScoreboard.equipmentId(view, 6));
    }

    @Test public void passiveRewardsNeverLookExpired() {
        assertEquals("∞", MatchScoreboard.effectTime(-1));
        assertEquals("∞", MatchScoreboard.effectTime(0));
        assertEquals("1s", MatchScoreboard.effectTime(1));
    }

    @Test public void inspectionButtonAndGapsAreNotEquipment() {
        var view = loadout();
        assertEquals(0, HeroInspection.equipmentSlot(view, 6, 87));
        assertEquals(-1, HeroInspection.equipmentSlot(view, 25, 87));
        assertEquals(6, HeroInspection.equipmentSlot(view, 126, 87));
        assertEquals(6, HeroInspection.equipmentSlot(view, 144, 105));
        assertEquals(-1, HeroInspection.equipmentSlot(view, 144, 106));
        assertEquals(-1, HeroInspection.equipmentSlot(view, 150, 90));
        view.addProperty("bootSlot", false);
        assertEquals(5, HeroInspection.equipmentSlot(view, 134, 90));
        assertEquals(-1, HeroInspection.equipmentSlot(view, 140, 90));
    }
}
