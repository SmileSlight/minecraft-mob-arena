package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;
import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class SkillContactRulesTest {
    private static JsonObject skill(String hero, String id) throws IOException {
        try (var file = SkillContactRulesTest.class.getResourceAsStream("/data/mobarena/mobarena/professions/" + hero + ".json")) {
            assertNotNull(hero, file);
            return obj(obj(JsonParser.parseReader(new InputStreamReader(file, StandardCharsets.UTF_8)).getAsJsonObject(), "skills"), id);
        }
    }

    private static JsonObject effect(JsonObject skill, String key) {
        return arr(skill, "effects").asList().stream().map(e -> e.getAsJsonObject())
                .filter(e -> key.equals(str(e, "key", ""))).findFirst().orElseThrow();
    }

    private static Vec3 ray(double degrees) {
        return new Vec3(Math.sin(Math.toRadians(degrees)), 0, Math.cos(Math.toRadians(degrees)));
    }

    @Test public void facingUsesConfiguredAngleAndIgnoresOverheadPitch() throws IOException {
        var stare = obj(effect(skill("creaking", "r"), "slow"), "condition");
        var duel = obj(effect(skill("vindicator", "e"), "taunt"), "condition");
        assertTrue(SkillContactRules.facing(stare, ray(0).add(0,-4,0), ray(65).add(0,4,0), true));
        assertFalse(SkillContactRules.facing(stare, ray(0), ray(66), true));
        assertTrue(SkillContactRules.facing(duel, ray(0), ray(75), true));
        assertFalse(SkillContactRules.facing(duel, ray(0), ray(76), true));
        JsonObject legacy = new JsonObject();
        legacy.addProperty("value", 60);
        assertTrue(SkillContactRules.facing(legacy, ray(0), ray(59), false));
        assertFalse(SkillContactRules.facing(legacy, ray(0), ray(61), false));
    }

    @Test public void chargeGatesFreezeAtReleaseButChannelsKeepCounting() {
        long start = 100;
        for (int threshold : new int[] {8, 10, 11}) {
            long exact = start + EngineClock.legacyTicksToEngine(threshold);
            assertFalse(SkillContactRules.timeReached(start, exact - 1, exact + 90, threshold));
            assertTrue(SkillContactRules.timeReached(start, exact, exact + 90, threshold));
            assertTrue(SkillContactRules.timeReached(start, Long.MAX_VALUE, exact, threshold));
        }
    }

    @Test public void wallDistanceUsesVoxelFacesInsteadOfDiagonalProbeBox() {
        var body = new AABB(-.3,0,-.3,.3,1.8,.3);
        assertTrue(SkillContactRules.wallWithin(body, new AABB(1.2,0,0,2.2,1,1),.9));
        assertFalse(SkillContactRules.wallWithin(body, new AABB(1,0,1,2,1,2),.9));
        assertFalse(SkillContactRules.wallWithin(body, new AABB(-1,-1,-1,1,0,1),.9));
    }

    @Test public void escortAlwaysReachesTheCasterAndHealStaysOnLowestHealthAllies() {
        var caster = new AllyPulse.Candidate<>("caster", 1, .2, 0);
        var wounded = new AllyPulse.Candidate<>("wounded", 2, .1, 2);
        var healthy = new AllyPulse.Candidate<>("healthy", 3, .8, 1);
        var scope = AllyPulse.scope("zombie_horse","e");
        assertEquals(5, AllyPulse.limit(scope, 4));
        assertEquals(List.of(caster,wounded,healthy), AllyPulse.order(List.of(healthy,wounded), caster, scope, false));
        var others = AllyPulse.scope("witch","w");
        assertEquals(2, AllyPulse.limit(others, 2));
        assertEquals(List.of(wounded,healthy), AllyPulse.order(List.of(healthy,wounded), caster, others, false));
        assertEquals(List.of(healthy,wounded), AllyPulse.order(List.of(healthy,wounded), caster, others, true));
    }

    @Test public void medicineHealsAndSpeedsTheSameTwoAlliesAtImpact() throws IOException {
        var medicine = skill("witch", "w");
        for (var row : arr(medicine, "effects")) {
            var effect = row.getAsJsonObject();
            assertTrue(bool(effect, "useCenter", false));
            assertEquals("lowest_health", str(effect, "allyOrder", ""));
            assertEquals(2, integer(effect, "allyCount", 0));
            assertEquals(2.6, num(effect, "allyRadius", 0), 1e-6);
        }
        assertEquals(.24, num(effect(medicine, "haste"), "amount", 0), 1e-6);
    }
}
