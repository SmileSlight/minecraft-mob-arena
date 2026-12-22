package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;
import static dev.mobarena.fullmod.server.SorceryRunes.*;
import static org.junit.Assert.*;

public class SorceryRunesTest {
    private static final double EPS = 1e-9;
    private static final long SECOND = EngineClock.secondsToTicks(1);

    @Test public void aeryUsesDistanceForTheReturnAndDifferentBasesForDamageAndAid() {
        assertEquals(2, returnSeconds(0), EPS);
        assertEquals(3.5, returnSeconds(7.5), EPS);
        assertEquals(5, returnSeconds(20), EPS);
        assertEquals(10, arcane(10, 0, 0), EPS);
        assertEquals(70, arcane(50, 100, 200), EPS);
        assertEquals(120, arcane(100, 100, 200), EPS);
        assertEquals(150, arcane(130, 100, 200), EPS);
    }

    @Test public void nullifyingOrbOnlyTriggersOnARealLossBelowThirtyPercent() {
        assertEquals(155, orb(120, 100, 200), EPS);
        assertFalse(needsOrb(400, 1000, 100));
        assertTrue(needsOrb(400, 1000, 100.001));
        assertFalse(needsOrb(250, 1000, 0));
        assertTrue(needsOrb(250, 1000, 250));
    }

    @Test public void cometOnlyReducesTheTimeLeftAndPeriodicDamageWinsOverArea() {
        assertEquals(800, shortenComet(1000, false, false));
        assertEquals(720, shortenComet(800, false, true));
        assertEquals(684, shortenComet(720, true, true));
        assertEquals(684, shortenComet(720, true, false));
        assertEquals(1, shortenComet(1, false, false));
        assertEquals(0, shortenComet(-1, true, false));
    }

    @Test public void cometTakesAnArcTowardsAFixedGroundPoint() {
        var from = new Vec3(1, 4, -2);
        var to = new Vec3(9, 2, 14);
        assertEquals(from, arc(from, to, 10, 60, 5));
        assertEquals(new Vec3(5, 5, 6), arc(from, to, 10, 60, 35));
        assertEquals(to, arc(from, to, 10, 60, 61));
    }

    @Test public void phaseRollsPastExpiredAttacksWithoutForgettingRecentOnes() {
        var hits = new Combo();
        long window = 3 * SECOND;
        assertFalse(hits.add(0, window));
        assertFalse(hits.add(SECOND, window));
        assertFalse(hits.add(window + 1, window));
        assertTrue(hits.add(4 * SECOND, window));
    }

    private static JsonObject skill(String hero, String id) throws IOException {
        String path = "/data/mobarena/mobarena/professions/" + hero + ".json";
        try (var stream = SorceryRunesTest.class.getResourceAsStream(path)) {
            assertNotNull(path, stream);
            var definition = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject()
                    .getAsJsonObject("skills").getAsJsonObject(id);
            assertNotNull(hero + "." + id, definition);
            return definition;
        }
    }

    @Test public void axiomUsesImpactShapeIncludingLockedAndCustomUltimates() throws IOException {
        assertEquals(1, axiomMultiplier(null), EPS);
        assertEquals(1, axiomMultiplier(skill("skeleton", "shaft")), EPS);
        assertEquals(1.09, axiomMultiplier(skill("skeleton", "palisade")), EPS);
        assertEquals(1.09, axiomMultiplier(skill("ender_dragon", "perch_cataclysm")), EPS);
        for (String key : java.util.List.of("stray/permafrost_chain", "bogged/piercing_barrage",
                "illusioner/magic_box_call", "parched/solar_barrage", "creeper/creeper_crowstorm",
                "charged_creeper/stormbringer_leap")) {
            String[] parts = key.split("/");
            assertEquals(key, 1.09, axiomMultiplier(skill(parts[0], parts[1])), EPS);
        }
        assertEquals(1.09, axiomMultiplier(skill("silverfish", "fault")), EPS);
        assertEquals(1.14, axiomMultiplier(skill("piglin", "payout")), EPS);
        assertEquals(1.14, axiomMultiplier(skill("vex", "r")), EPS);
    }

    @Test public void manaflowStopsAtTenStacksAndRegeneratesOnlyAfterFiveMoreSeconds() {
        var flow = new Manaflow();
        long now = 0;
        for (int i = 1; i <= 10; i++) {
            assertTrue(flow.stack(now, SECOND));
            assertEquals(25 * i, flow.bonus());
            assertFalse(flow.stack(now + SECOND, SECOND));
            if (i < 10) {
                assertEquals(0, flow.restore(now + 5 * SECOND, SECOND, 400), EPS);
                now += 15 * SECOND;
            }
        }
        assertEquals(0, flow.restore(now + 5 * SECOND - 1, SECOND, 400), EPS);
        assertEquals(4, flow.restore(now + 5 * SECOND, SECOND, 400), EPS);
        assertEquals(0, flow.restore(now + 5 * SECOND, SECOND, 400), EPS);
        assertEquals(0, flow.restore(now + 10 * SECOND, SECOND, -10), EPS);
        assertFalse(flow.stack(now + 20 * SECOND, SECOND));
    }

    @Test public void milestoneBonusesAndSpellCooldownBrackets() {
        assertEquals(0, transcendenceHaste(4));
        assertEquals(5, transcendenceHaste(5));
        assertEquals(5, transcendenceHaste(7));
        assertEquals(10, transcendenceHaste(8));
        assertEquals(10, transcendenceHaste(18));
        assertEquals(.12, cloakSpeed(15), EPS);
        assertEquals(.12, cloakSpeed(20), EPS);
        assertEquals(.22, cloakSpeed(180), EPS);
        assertEquals(.22, cloakSpeed(240), EPS);
        assertEquals(.32, cloakSpeed(300), EPS);
    }

    @Test public void celerityAmplifiesPositiveBonusesWithoutAmplifyingSlows() {
        var stats = new HashMap<>(Map.of("move_speed", .30, "flat_move_speed", 45d));
        celerity(stats);
        assertEquals(.331, stats.get("move_speed"), EPS);
        assertEquals(48.15, stats.get("flat_move_speed"), EPS);
        stats.clear();
        stats.put("move_speed", -.20);
        celerity(stats);
        assertEquals(-.19, stats.get("move_speed"), EPS);
    }

    @Test public void gatheringStormRoundsAttackPowerAndContinuesAfterFortyMinutes() {
        double[] ad = {0, 5, 14, 29, 48, 72};
        double[] ap = {0, 8, 24, 48, 80, 120};
        for (int i = 0; i < ad.length; i++) {
            assertEquals(ad[i], gathering(i, false), EPS);
            assertEquals(ap[i], gathering(i, true), EPS);
        }
    }
}
