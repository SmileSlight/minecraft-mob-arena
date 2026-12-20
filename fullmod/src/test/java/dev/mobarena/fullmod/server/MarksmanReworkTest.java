package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static dev.mobarena.fullmod.server.MarksmanRework.*;
import static org.junit.Assert.*;

public final class MarksmanReworkTest {
    private JsonObject skill(String id) throws IOException {
        String[] names = id.split("/");
        try (var stream = getClass().getResourceAsStream("/data/mobarena/mobarena/professions/" + names[0] + ".json")) {
            assertNotNull(stream);
            var hero = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            return obj(obj(hero, "skills"), names[1]);
        }
    }

    @Test public void groundSelectionReachesTheRuntimeExactlyOnce() throws IOException {
        for (String id : List.of("illusioner/q", "bogged/w", "bogged/r", "parched/w")) {
            JsonObject spell = skill(id);
            assertTrue(id, TargetCastRules.groundPoint(spell));
            assertTrue(id, ownsField(spell));
            assertFalse(TargetCastRules.pointTarget(spell));
            assertTrue(bool(arr(spell, "effects").get(0).getAsJsonObject(), "oncePerCast", false));
        }
        assertFalse(ownsField(skill("stray/thaw")));
        assertTrue(TargetCastRules.pointTarget(skill("illusioner/r")));
        assertEquals(8.5, num(skill("illusioner/r"), "targetRange", 0), 0);
    }

    @Test public void beamsConvergeHorizontallyAndOnlyThreeAdditionalShotsAmplify() {
        Vec3 center = new Vec3(5, 80, 4);
        Vec3 axis = new Vec3(1, 0, 0);
        for (int i = 0; i < 3; i++) {
            Vec3 origin = armyPoint(center, i, 0);
            assertEquals(3.4, origin.distanceTo(center), 1e-7);
            assertEquals(3.4 * Math.sqrt(3), origin.distanceTo(armyPoint(center, i + 1, 0)), 1e-7);
            assertTrue(origin.add(beamDirection(origin.add(0, 4, 0), center, axis).scale(3.4)).distanceTo(center) < 1e-7);
        }
        assertEquals(axis, beamDirection(center, center, axis));
        assertEquals(1, volleyMultiplier(1), 1e-8);
        assertEquals(1.35, volleyMultiplier(2), 1e-8);
        assertEquals(2.05, volleyMultiplier(4), 1e-8);
        assertEquals(2.05, volleyMultiplier(8), 1e-8);
    }

    @Test public void trapActivationAndExpiryBoundariesRespectTheMatchClockAndCapacity() {
        var bed = new ArrayList<Spore>();
        long armed = EngineClock.legacyTicksToEngine(12), end = EngineClock.secondsToTicks(35);
        for (int i = 0; i < 5; i++) assertNull(plant(bed, new Spore("w", Vec3.ZERO, 44, 2.8, armed + i, end + i), i));
        Spore oldest = bed.getFirst();
        assertFalse(oldest.armed(armed - 1));
        assertTrue(oldest.armed(armed));
        assertTrue(oldest.armed(end - 1));
        assertFalse(oldest.armed(end));
        assertSame(oldest, plant(bed, new Spore("w", Vec3.ZERO, 44, 2.8, armed + 5, end + 5), 5));
        assertEquals(5, bed.size());
        assertNull(plant(bed, new Spore("w", Vec3.ZERO, 44, 2.8, end + armed, 2 * end), end + 2));
        assertEquals(4, bed.size());
        for (int i = 0; i <= 4; i++) assertEquals(new double[] {0, 1, 1.45, 1.9, 2.35}[i], venomMultiplier(i), .00001);
    }

    @Test public void immediatePulseNeverRepeatsAtTheSameTickOrAtExpiry() {
        for (Field field : List.of(new Field("r", Vec3.ZERO, 28, 4.4, 511, 90, 15),
                                   new Field("w", Vec3.ZERO, 56, 3, 511, 120, 20))) {
            for (long now = 511; now < field.until; now++) {
                assertEquals((now - 511) % field.interval == 0, field.due(now));
                assertFalse(field.due(now));
            }
            assertFalse(field.due(field.until));
            assertEquals(6, field.pulses);
        }
    }

    @Test public void lensOnlyRefractsShotsAndSniperDamageUsesInclusiveThresholds() {
        assertFalse(refracts(false, "e"));
        assertFalse(refracts(false, "passive"));
        assertFalse(refracts(false, "w"));
        assertTrue(refracts(true, null));
        assertTrue(refracts(false, "q"));
        assertTrue(refracts(false, "r"));
        assertEquals(.82, sniperScale(3.2 * 3.2), 0);
        assertEquals(1, sniperScale(3.201 * 3.201), 0);
        assertEquals(1, sniperScale(7.499 * 7.499), 0);
        assertEquals(1.18, sniperScale(7.5 * 7.5), 0);
    }

    @Test public void eachSkillDeclaresItsFrostDosesAndOnlyTheFourthStackCanFreeze() throws IOException {
        for (String id : List.of("fletch","snowshoe","thaw")) {
            var spell = skill("stray/" + id);
            if (spell.has("motionEffect")) spell = obj(spell, "motionEffect");
            var frost = arr(spell, "effects").asList().stream().map(e -> e.getAsJsonObject())
                    .filter(e -> FROST.equals(str(e, "key", ""))).findFirst().orElseThrow();
            assertEquals(id.equals("fletch") ? 2 : 1, integer(frost, "stacks", 1));
            assertEquals(75, integer(frost, "duration", 0));
        }
        long ready = EngineClock.secondsToTicks(5);
        assertFalse(canShatter(3, ready + 1, ready));
        assertFalse(canShatter(4, ready - 1, ready));
        assertTrue(canShatter(4, ready, ready));
    }
}
