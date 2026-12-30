package dev.mobarena.fullmod.vfx.presets;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class RosterPathsTest {
    private static JsonObject sweep() throws IOException {
        try (var stream = RosterPathsTest.class.getResourceAsStream("/data/mobarena/mobarena/professions/ender_dragon.json")) {
            assertNotNull(stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("skills").getAsJsonObject("sweep");
        }
    }

    @Test public void onlyUnzonedSelfDashesWithPathContactQualify() throws IOException {
        var skill = sweep();
        var path = RosterPaths.spec(skill);
        assertNotNull(path);
        assertEquals(1.35, path.radius(), 1e-6);
        assertEquals(.5, path.tail(), 1e-6);
        skill.add("area", new JsonObject());
        assertNull(RosterPaths.spec(skill));
        skill.remove("area");
        skill.add("travel", new JsonObject());
        assertNull(RosterPaths.spec(skill));
        skill.remove("travel");
        skill.getAsJsonObject("motionEffect").addProperty("anchor", "arrival");
        assertNull(RosterPaths.spec(skill));
    }

    @Test public void wallVaultAndInterruptedMovementNeverPaintTheIntendedFarEnd() throws IOException {
        Vec3 begin = new Vec3(0, 12, 0);
        var strip = new RosterPaths.Sweep("ender_dragon", "sweep", RosterPaths.spec(sweep()), 8,
                begin, begin.add(4, 0, 0), 0, .3);
        strip.sample(begin.add(0, 4, 0), .04, false);
        assertNull(strip.strip());
        strip.sample(begin.add(2, 4, 0), .15, false);
        assertEquals(2, strip.strip().length(), 1e-6);
        assertEquals(begin, strip.strip().origin());
        strip.sample(begin.add(1.6, 0, 0), .2, true);
        strip.sample(begin.add(4, 0, 0), .3, false);
        assertEquals(1.6, strip.strip().length(), 1e-6);
        assertEquals(1.35, strip.strip().radius(), 1e-6);
    }

    @Test public void lateAckOnlyCorrectsTheEndpointAndRetainsDissolveTime() throws IOException {
        var strip = new RosterPaths.Sweep("ender_dragon", "sweep", RosterPaths.spec(sweep()), 8,
                Vec3.ZERO, new Vec3(0, 0, -4), 0, .3);
        strip.sample(new Vec3(0, 0, -6.2), .33, false);
        assertEquals(4, strip.strip().length(), 1e-6);
        strip.sample(new Vec3(0, 0, -3.8), .4, true);
        assertEquals(3.8, strip.strip().length(), 1e-6);
        assertEquals(.3, strip.stopped, 1e-6);
    }
}
