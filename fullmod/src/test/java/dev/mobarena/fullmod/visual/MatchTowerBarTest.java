package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class MatchTowerBarTest {
    @Test public void onlyLiveVisibleTowersWithAuthoritativePlateCountsOverrideTheHealthBar() {
        var snapshot = JsonParser.parseString("""
            {"units":{"points":[
                {"id":41,"k":"tower","plates":5},
                {"id":42,"k":"tower","plates":0},
                {"id":43,"k":"tower"},
                {"id":44,"k":"nexus","plates":5}
            ],"landmarks":[{"id":45,"k":"tower","plates":5}]}}
            """).getAsJsonObject();
        assertEquals(5, MatchTowerBar.plates(snapshot, 41));
        assertEquals(0, MatchTowerBar.plates(snapshot, 42));
        for (int id = 43; id <= 46; id++) assertEquals(-1, MatchTowerBar.plates(snapshot, id));
    }

    @Test public void damageAndVisionChangesReplaceThePreviouslyCachedPlateCount() {
        var snapshot = JsonParser.parseString("""
            {"units":{"points":[{"id":41,"k":"tower","plates":5}]}}
            """).getAsJsonObject();
        assertEquals(5, MatchTowerBar.plates(snapshot, 41));
        var damaged = snapshot.deepCopy();
        damaged.getAsJsonObject("units").getAsJsonArray("points").get(0).getAsJsonObject().addProperty("plates", 4);
        assertEquals(4, MatchTowerBar.plates(damaged, 41));
        var hidden = damaged.deepCopy();
        hidden.getAsJsonObject("units").getAsJsonArray("points").remove(0);
        assertEquals(-1, MatchTowerBar.plates(hidden, 41));
        assertEquals(-1, MatchTowerBar.plates(new JsonObject(), 41));
    }
}
