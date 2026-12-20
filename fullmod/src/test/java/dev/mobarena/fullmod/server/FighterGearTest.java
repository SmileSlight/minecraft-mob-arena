package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;
import static org.junit.Assert.*;

public final class FighterGearTest {
    private static final double EPS = 1e-8;

    @Test public void blackCleaverIsMultiplicativeAndDoesNotImproveNegativeArmor() throws IOException {
        var status = json("/data/mobarena/mobarena/statuses/gear_cleaver.json");
        assertEquals(5, status.get("maxStacks").getAsInt());
        assertEquals(120, status.get("duration").getAsInt());
        assertEquals("none", status.get("mechanic").getAsString());
        assertEquals(status, json("/data/mobarena/mobarena/catalog/default.json")
                .getAsJsonObject("buffs").get("gear_cleaver"));
        assertNotNull(getClass().getResource("/assets/mobarena/items/status_icon/gear_cleaver.json"));
        assertEquals(188, FighterGear.effectiveArmor(200, 1), EPS);
        assertEquals(140, FighterGear.effectiveArmor(200, 5), EPS);
        assertEquals(140, FighterGear.effectiveArmor(200, 8), EPS);
        assertEquals(-12, FighterGear.effectiveArmor(-12, 5), EPS);
    }

    private static JsonObject json(String path) throws IOException {
        var in = FighterGearTest.class.getResourceAsStream(path);
        assertNotNull(path, in);
        try (var reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    @Test public void bleedPaymentsUseLocalTimeAndNeverPayTwiceDuringPause() {
        int half = EngineClock.secondsToTicks(.5);
        var debt = new FighterGear.Bleeds<String>();
        debt.defer("a", 13, half, 30);
        assertTrue(debt.collect(13 + half - 1).isEmpty());
        assertEquals(Map.of("a", 5.0), debt.collect(13 + half));
        assertTrue(debt.collect(13 + half).isEmpty());
        assertEquals(25, debt.remaining(), EPS);
        assertEquals(Map.of("a", 20.0), debt.collect(13 + 5L * half));
        assertEquals(Map.of("a", 5.0), debt.collect(13 + EngineClock.secondsToTicks(3)));
        assertEquals(0, debt.remaining(), EPS);
        assertTrue(debt.collect(Long.MAX_VALUE).isEmpty());
    }

    @Test public void independentSourcesNeverLoseAttributionWhenDebtsOverlap() {
        int half = EngineClock.secondsToTicks(.5);
        var debt = new FighterGear.Bleeds<String>();
        debt.defer("a", 0, half, 60);
        debt.defer("a", 0, half, 6);
        debt.defer("b", half, half, 18);
        debt.defer(null, 0, half, 24);
        var due = debt.collect(half * 2L);
        assertEquals(3, due.size());
        assertEquals(22, due.get("a"), EPS);
        assertEquals(3, due.get("b"), EPS);
        assertEquals(8, due.get(null), EPS);
        assertEquals(75, debt.remaining(), EPS);
        debt.clear();
        assertTrue(debt.collect(half * 8L).isEmpty());
    }

    @Test public void deathsDanceDefersPhysicalAndMagicOnly() {
        assertEquals(30, FighterGear.deferred(100, false, "physical"), EPS);
        assertEquals(10, FighterGear.deferred(100, true, "magic"), EPS);
        assertEquals(0, FighterGear.deferred(100, false, "true"), EPS);
        assertEquals(0, FighterGear.deferred(0, false, "magic"), EPS);
    }

    @Test public void shojinStackTimeIsRefreshedButCannotExceedFour() {
        var kit = new FighterGear();
        int six = EngineClock.secondsToTicks(6);
        assertEquals(0, kit.focus(0));
        for (int i = 0; i < 6; i++) {
            kit.stackFocus(i, six);
            assertEquals(Math.min(4, i + 1), kit.focus(i));
        }
        assertEquals(4, kit.focus(4 + six));
        assertEquals(0, kit.focus(5 + six));
        kit.stackFocus(5 + six, six);
        assertEquals(1, kit.focus(5 + six));
        kit.equip(null, "shojin", false);
        assertEquals(0, kit.focus(5 + six));
    }

    @Test public void hydraEmpowermentHasDistinctPrimaryAndConeCoefficients() {
        assertEquals(20, FighterGear.titanicDamage(2000, false, false), EPS);
        assertEquals(60, FighterGear.titanicDamage(2000, false, true), EPS);
        assertEquals(80, FighterGear.titanicDamage(2000, true, false), EPS);
        assertEquals(160, FighterGear.titanicDamage(2000, true, true), EPS);
        Vec3 attacker = new Vec3(-1, 60, 0), target = new Vec3(1, 62, 0);
        assertTrue(FighterGear.behind(attacker, target, new Vec3(3, 60, 2)));
        assertTrue(FighterGear.behind(attacker, target, new Vec3(3, 60, -2)));
        assertFalse(FighterGear.behind(attacker, target, new Vec3(2, 60, 2)));
        assertFalse(FighterGear.behind(attacker, target, new Vec3(0, 60, 0)));
        assertFalse(FighterGear.behind(attacker, target, target));
    }

    @Test public void hullbreakerFifthStrikeDoublesAgainstBuildings() {
        assertEquals(220, FighterGear.hullDamage(100, 2000, false), EPS);
        assertEquals(440, FighterGear.hullDamage(100, 2000, true), EPS);
    }

    @Test public void lifelinesReactToThresholdIncludingPotentiallyFatalHits() {
        assertTrue(FighterGear.crossesThreshold(450, 1000, 150));
        assertTrue(FighterGear.crossesThreshold(450, 1000, 1000));
        assertFalse(FighterGear.crossesThreshold(450, 1000, 149));
        assertFalse(FighterGear.crossesThreshold(200, 1000, 0));
    }

    @Test public void scimitarDispelsSuppressionButNeverAirborneOrDots() {
        assertTrue(FighterGear.canRemove("suppression"));
        assertTrue(FighterGear.canRemove("root"));
        assertTrue(FighterGear.canRemove("attack_slow"));
        assertFalse(FighterGear.canRemove("airborne"));
        assertFalse(FighterGear.canRemove("poison"));
        assertFalse(FighterGear.canRemove("ignite"));
        assertFalse(FighterGear.canRemove("none"));
    }
}
