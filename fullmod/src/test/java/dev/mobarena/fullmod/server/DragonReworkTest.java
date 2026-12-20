package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.movement.MotionCurve;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import net.minecraft.world.phys.Vec3;
import org.junit.BeforeClass;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class DragonReworkTest {
    private static JsonObject hero;
    private static JsonObject skill(String id) { return obj(obj(hero, "skills"), id); }
    private static JsonObject effect(String id, int i) { return arr(skill(id), "effects").get(i).getAsJsonObject(); }

    @BeforeClass public static void load() throws IOException {
        try (var input = DragonReworkTest.class.getResourceAsStream("/data/mobarena/mobarena/professions/ender_dragon.json")) {
            assertNotNull(input);
            hero = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test public void basicChangesFormWithoutDroppingGearRangeAndRespectsClawCap() {
        double base = num(obj(hero, "stats"), "attack_range", 0);
        assertEquals(3.1, DragonRework.basicRange(base, false), .00001);
        assertEquals(7.4, DragonRework.basicRange(base, true), .00001);
        assertEquals(7.9, DragonRework.basicRange(base + .5, true), .00001);
        assertEquals(3.4, num(obj(hero, "weapon"), "projectileSpeed", 0), .00001);
        assertEquals(100, DragonRework.skyAttackDamage(100, 5), .00001);
        assertEquals(149, DragonRework.skyAttackDamage(100, 200), .00001);
        assertEquals(34, DragonRework.splashDamage(100), .00001);
        assertEquals(10, DragonRework.splashDamage(12), .00001);
        assertEquals(79, DragonRework.clawDamage(1, 1000, 100), .00001);
        assertEquals(230, DragonRework.clawDamage(18, 20000, 100), .00001);
    }

    @Test public void fireballAndDiveKeepShortCursorPicksAndOnlyDiveCanCrossWalls() {
        assertTrue(TargetCastRules.groundPoint(skill("breath")));
        assertTrue(TargetCastRules.groundPoint(skill("glide")));
        assertFalse(TargetCastRules.groundVault(skill("breath")));
        assertTrue(TargetCastRules.groundVault(skill("glide")));
        assertEquals(9.5, num(obj(skill("breath"), "area"), "range", 0), .00001);
        assertEquals(5.2, num(obj(skill("glide"), "area"), "range", 0), .00001);
        assertEquals(3.6, num(effect("glide", 0), "radius", 0), .00001);
        assertEquals(6.2, MotionCurve.dashDistance(num(effect("sweep", 1), "amount", 0)), .00001);
        Vec3 feet = new Vec3(14, 65, -5);
        Vec3 aim = feet.add(0, 1, -1.2);
        assertEquals(1.2, DragonRework.travelDistance(feet, aim, 5.2), .00001);
        assertEquals(5.2, DragonRework.travelDistance(feet, feet.add(0, 0, -30), 5.2), .00001);
        assertEquals(9.5, DragonRework.travelDistance(feet, null, 9.5), .00001);
        assertEquals(-1, DragonRework.direction(feet, aim, new Vec3(0, 0, 1)).z, .00001);
        int full = DragonRework.flightTicks(9.5);
        double expected = 9.5 / 1.05 / 20;
        assertTrue(full > DragonRework.flightTicks(1.2));
        assertEquals(expected, full / (double)EngineClock.targetTps(), 1d / EngineClock.targetTps());
    }

    @Test public void restoringOneUltimateOrReducingEitherCooldownUpdatesBothFormsOnly() {
        var deadlines = new HashMap<String, Long>();
        deadlines.put("breath", 700L);
        deadlines.put("landed_jaws", 330L);
        deadlines.put("cloud", 9200L);
        DragonRework.restoreSharedUltimate(deadlines);
        assertEquals(9200L, deadlines.get("perch_cataclysm").longValue());
        deadlines.put("perch_cataclysm", 8400L);
        DragonRework.syncUltimate(deadlines, "perch_cataclysm");
        assertEquals(8400L, deadlines.get("cloud").longValue());
        deadlines.put("cloud", 4100L);
        DragonRework.syncUltimate(deadlines, "cloud");
        assertEquals(4100L, deadlines.get("perch_cataclysm").longValue());
        DragonRework.syncUltimate(deadlines, "breath");
        assertEquals(330L, deadlines.get("landed_jaws").longValue());
        assertEquals("once", str(obj(skill("cloud"), "area"), "hit", ""));
    }

    @Test public void markMustPrecedeTheBiteAndOnlyLandedQWCanShatterAStone() {
        for (String key : new String[]{"landed_jaws", "seam", "perch_cataclysm"})
            assertEquals("dragon_grounded", str(skill(key), "activationBuff", ""));
        assertEquals("true", str(effect("landed_jaws", 1), "key", ""));
        assertEquals("dragon_crack", str(obj(effect("landed_jaws", 1), "condition"), "key", ""));
        assertEquals("heal", str(effect("landed_jaws", 2), "type", ""));
        assertEquals("remove_buff", str(effect("landed_jaws", 3), "type", ""));
        assertTrue(DragonRework.resonates("landed_jaws"));
        assertTrue(DragonRework.resonates("seam"));
        for (String key : new String[]{"crystal", "crystal_followup", "breath", "sweep", "glide", "cloud", "perch_cataclysm"})
            assertFalse(key, DragonRework.resonates(key));
        assertFalse(DragonRework.resonates(null));
    }
}
