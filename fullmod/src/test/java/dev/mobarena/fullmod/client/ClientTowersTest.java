package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class ClientTowersTest {
    private static JsonObject frame(String points, String landmarks) {
        return JsonParser.parseString("""
                {"phase":"playing","groundY":276,"units":{"points":[%s],"landmarks":[%s],
                    "towerFalls":[{"k":"tower","x":30,"z":11}]}}
                """.formatted(points, landmarks)).getAsJsonObject();
    }

    @Test public void predictionSurvivesFogChangesAndDropsFallenTowersAndOldRooms() {
        String ally = "{\"k\":\"tower\",\"id\":1,\"side\":0,\"x\":-10.5,\"z\":1.5}";
        String hidden = "{\"k\":\"tower\",\"side\":1,\"x\":11.5,\"z\":-2.5}";
        String other = "{\"k\":\"minion\",\"x\":3,\"z\":5},{\"k\":\"nexus\",\"x\":7,\"z\":9}";
        var initial = frame(ally + "," + other, hidden);
        var live = ClientTowers.centers(initial);
        assertEquals(List.of(new Vec3(-10.5, 276, 1.5), new Vec3(11.5, 276, -2.5)), live);
        assertSame(live, ClientTowers.centers(initial));
        assertSame(live, ClientTowers.centers(frame(hidden + "," + ally, "")));
        assertEquals(List.of(live.getFirst()), ClientTowers.centers(frame(ally, "")));
        assertTrue(ClientTowers.centers(new JsonObject()).isEmpty());
        assertTrue(ClientTowers.centers(frame(other, "")).isEmpty());
    }
}
