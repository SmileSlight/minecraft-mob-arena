package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static dev.mobarena.fullmod.server.ArenaShields.Type;
import static org.junit.Assert.*;

public class RedesignWardTest {
    private static JsonObject skill(String hero, String key) throws IOException {
        try (var stream = RedesignWardTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/professions/" + hero + ".json")) {
            assertNotNull(hero, stream);
            var data = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            return obj(obj(data, "skills"), key);
        }
    }

    private static ArenaShields.Layer ward(String hero, String id, Type type) throws IOException {
        for (var item : arr(skill(hero, id), "effects")) {
            JsonObject e = item.getAsJsonObject();
            if (!str(e, "type", "").equals("shield") || !str(e, "shieldType", "").equals(type.key)) continue;
            double amount = num(e, "amount", 0);
            return new ArenaShields.Layer(null, "s", "", "g", hero, id, id, type, amount, integer(e, "duration", 0),
                    0, type.charges(str(e, "shieldMode", "timed"), amount, integer(e, "stacks", 1)),
                    0, bool(e, "projectileOnly", false));
        }
        throw new AssertionError(hero + "/" + id + " lacks " + type);
    }

    private static ArenaShields.Hit hit(double value, String kind, boolean shot, ArenaShields.Layer... wards) {
        return ArenaShields.reserve(null, value, kind, true, shot, null, List.of(wards));
    }

    @Test public void capacityProjectileWardAbsorbsDamageInsteadOfDeletingOneMissileOfAnySize() {
        // A finite ward is still supported independently of Breeze's full reflect field.
        var wind = new ArenaShields.Layer(null, "s", "", "g", "test", "w", "w",
                Type.PROJECTILE, 120, 24, 0, Type.PROJECTILE.charges("timed", 120, 1), 0, false);
        assertTrue(wind.capacity());
        assertFalse(wind.intercepts(Type.PROJECTILE));
        assertTrue(wind.live(23));
        assertFalse(wind.live(24));
        try (var melee = hit(20, "physical", false, wind);
             var area = hit(30, "magic", false, wind);
             var bolt = hit(40, "magic", true, wind);
             var arrow = hit(wind.maximum, "physical", true, wind)) {
            assertEquals(0, melee.absorbed(), 0);
            assertEquals(0, area.absorbed(), 0);
            assertEquals(40, bolt.absorbed(), 0);
            assertFalse(bolt.blocked());
            assertEquals(40, arrow.remaining(), 0);
            assertEquals(wind.maximum, wind.reserved, 0);
        }
        assertEquals(0, wind.reserved, 0);
        assertEquals(1, Type.PROJECTILE.charges("timed", 0, 1));
        assertEquals(2, Type.PROJECTILE.charges("charges", 120, 2));
    }

    @Test public void rockAndBoneWardRequireBothPhysicalDamageAndMissileDelivery() throws IOException {
        for (var layer : List.of(ward("giant","passive", Type.PHYSICAL), ward("wither","ward", Type.PHYSICAL))) {
            assertTrue(layer.projectileOnly);
            try (var melee = hit(30, "physical", false, layer);
                 var spell = hit(30, "magic", true, layer);
                 var arrow = hit(30, "physical", true, layer)) {
                assertEquals(30, melee.remaining(), 0);
                assertEquals(30, spell.remaining(), 0);
                assertEquals(0, arrow.remaining(), 0);
            }
        }
    }

    @Test public void witherSpendsItsNarrowWardBeforeTheUniversalPool() throws IOException {
        var white = ward("wither","ward", Type.UNIVERSAL);
        var bone = ward("wither","ward", Type.PHYSICAL);
        try (var shot = hit(bone.amount + 4, "physical", true, white, bone)) {
            assertEquals(bone.amount, bone.reserved, 0);
            assertEquals(4, white.reserved, 0);
            assertEquals(0, shot.remaining(), 0);
        }
    }

    @Test public void blackWardProtectsAgainstControlOnlyWhileMagicCapacityRemains() throws IOException {
        var layer = ward("drowned","shore", Type.BLACK);
        try (var physical = hit(layer.maximum, "physical", true, layer);
             var spell = hit(layer.maximum - 1, "magic", false, layer)) {
            assertEquals(0, physical.absorbed(), 0);
            assertEquals(layer.maximum - 1, spell.absorbed(), 0);
            assertTrue(layer.controlImmune());
            try (var last = hit(5, "magic", true, layer)) {
                assertEquals(4, last.remaining(), 0);
                assertFalse(layer.controlImmune());
            }
            assertTrue(layer.controlImmune());
        }
    }

    @Test public void windCurtainAndBondReplacePassiveShieldRecipes() throws IOException {
        var breeze = arr(skill("breeze", "w"), "effects").get(0).getAsJsonObject();
        assertEquals("projectile_reflect_field", str(breeze, "type", ""));
        assertEquals(36, integer(breeze, "duration", 0));
        assertEquals(2.8, num(breeze, "radius", 0), .001);
        assertEquals("breeze_wind_curtain_v19", str(breeze, "statusKey", ""));
        var bond = arr(skill("iron_golem", "poppy"), "effects").get(0).getAsJsonObject();
        assertEquals("bodyguard_bond", str(bond, "type", ""));
        assertEquals(.38, num(bond, "redirectRatio", 0), .001);
        assertEquals("iron_golem_bond_v19", str(bond, "statusKey", ""));
        assertFalse(V19SignatureMechanics.guardHealthy(149.99, 1000));
        assertTrue(V19SignatureMechanics.guardHealthy(150, 1000));
    }

    @Test public void fatalInterceptionChecksTheFinalHealthWriteIncludingNativeAbsorption() {
        assertFalse(V19SignatureMechanics.lethal(99, 100, 0, false));
        assertFalse(V19SignatureMechanics.lethal(100, 100, 1, false));
        assertTrue(V19SignatureMechanics.lethal(101, 100, 1, false));
        assertTrue(V19SignatureMechanics.lethal(100, 100, 1, true));
        assertFalse(V19SignatureMechanics.lethal(Double.NaN, 1, 0, false));
        assertFalse(V19SignatureMechanics.lethal(1, 0, 0, false));
    }

    @Test public void aCurtainThrottlesReprisalPerShooterOnTheLocalClock() {
        var timers = new HashMap<UUID, Long>();
        UUID first = new UUID(0, 1), second = new UUID(0, 2);
        long now = 100;
        long expiry = now + EngineClock.legacyTicksToEngine(7);
        assertTrue(V19SignatureMechanics.reserveReflection(timers, first, now));
        assertTrue(V19SignatureMechanics.reserveReflection(timers, second, now));
        assertFalse(V19SignatureMechanics.reserveReflection(timers, first, now));
        assertFalse(V19SignatureMechanics.reserveReflection(timers, first, expiry - 1));
        assertTrue(V19SignatureMechanics.reserveReflection(timers, first, expiry));
    }

    @Test public void duelProtectsOnlyAgainstOutsidersBeyondTheBoundary() {
        double radius = 4.6;
        assertFalse(V19SignatureMechanics.duelOutsider(true, 100, radius));
        assertFalse(V19SignatureMechanics.duelOutsider(false, radius * radius, radius));
        assertTrue(V19SignatureMechanics.duelOutsider(false, (radius + .1) * (radius + .1), radius));
    }

    @Test public void rebirthReplacesHealthAndRequiresAtLeastOneCore() {
        assertEquals(0, V19SignatureMechanics.rebirthHealth(1000, 0), 0);
        assertEquals(160, V19SignatureMechanics.rebirthHealth(1000, 1), 0);
        assertEquals(320, V19SignatureMechanics.rebirthHealth(1000, 2), 0);
        assertEquals(480, V19SignatureMechanics.rebirthHealth(1000, 3), 0);
        assertEquals(480, V19SignatureMechanics.rebirthHealth(1000, 4), 0);
    }

    @Test public void sandPoolDefersOnlyTheHealingRiderAndLeavesEachDamagePulseIntact() throws IOException {
        var skipped = new HashSet<Integer>();
        var pool = skill("husk", "w");
        var rider = ArenaSkills.deferSandRecovery(pool, skipped);
        assertNotNull(rider);
        assertEquals("famine_regen_v18", str(rider, "key", ""));
        assertEquals(45, integer(rider, "duration", 0));
        assertEquals(1, skipped.size());
        assertSame(rider, arr(pool, "effects").get(skipped.iterator().next()));
        assertFalse(skipped.contains(0));
        assertEquals("damage", str(arr(pool, "effects").get(0).getAsJsonObject(), "type", ""));
    }
}
