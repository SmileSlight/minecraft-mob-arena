package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.movement.MotionCurve;
import dev.mobarena.fullmod.movement.WallFlight;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.function.BiPredicate;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class AssassinFlightTest {
    private static JsonObject config(String key) throws IOException {
        try (var source = AssassinFlightTest.class.getResourceAsStream("/data/mobarena/mobarena/" + key + ".json")) {
            assertNotNull(key, source);
            return JsonParser.parseReader(new InputStreamReader(source, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject effect(JsonObject skill, String key) {
        return arr(skill, "effects").asList().stream().map(e -> e.getAsJsonObject())
                .filter(e -> key.equals(str(e, "key", "")) || key.equals(str(e, "type", "")))
                .findFirst().orElseThrow();
    }

    private static void statusMatches(String key, int ticks, JsonObject skill) throws IOException {
        assertEquals(ticks, integer(config("statuses/" + key), "duration", -1));
        assertEquals(ticks, integer(effect(skill, key), "duration", -1));
    }

    @Test public void kickHitsAtTakeoffAndDoesNotNeedAnEnemyBehindTheCaster() throws IOException {
        var skills = obj(config("professions/killer_rabbit"), "skills");
        var kick = obj(skills, "sneeze");
        var area = obj(kick, "area");
        assertFalse(bool(kick, "requireInitialTarget", false));
        assertFalse(TargetCastRules.pointTarget(kick));
        assertTrue(TargetCastRules.freeTakeoff(kick));
        assertTrue(bool(kick, "blinkOverWall", false));
        assertEquals(0, integer(area, "delay", 0));
        assertEquals(4.2, num(obj(kick, "travel"), "distance", 0), 0);
        assertEquals(100, SkillValues.baseMagnitude(new JsonObject(), "killer_rabbit", "sneeze", effect(kick, "damage"), 5), 0);
        assertEquals(.35, num(effect(kick, "damage"), "adRatio", 0), 0);
        assertTrue(bool(effect(kick, "slow"), "requireHit", false));
        assertEquals(.30, num(effect(kick, "slow"), "amount", 0), 0);
        assertEquals(20, integer(effect(kick, "slow"), "duration", 0));
        Vec3 forward = new Vec3(1, 0, 0);
        assertTrue(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, forward, forward.scale(-3.2), 0));
        assertFalse(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, forward, forward.scale(4.2), 0));
        assertEquals(.16, num(effect(obj(skills, "grove"), "execute"), "threshold", 0), 0);
    }

    @Test public void pounceRefillsEverySixSecondsAndKillReturnsOneCharge() throws IOException {
        var skills = obj(config("professions/killer_rabbit"), "skills");
        var q = obj(skills, "roll");
        statusMatches("killer_rabbit_laceration_v6", 90, q);
        var state = new SkillLifecycle();
        long six = 6L * EngineClock.targetTps();
        state.accepted("roll", q, 0, false);
        state.accepted("roll", q, 2, false);
        assertEquals(0, state.charges("roll", q, 1, six - 1));
        assertEquals(1, state.charges("roll", q, 5, six));
        assertTrue(bool(effect(obj(skills, "belly"), "roll"), "refillCharge", false));
        assertTrue(state.refillCharge("roll", six + 1));
        assertEquals(2, state.charges("roll", q, 5, six + 1));
    }

    @Test public void wallFlightChecksBothVerticalLegsAndCrossingEvenInALongFrame() {
        Vec3 start = new Vec3(0, 5, 0), end = new Vec3(4.2, 5.5, 0);
        BiPredicate<Vec3,Vec3> wall = (a, b) -> Math.max(a.x, b.x) < .01 || Math.min(a.x, b.x) > 1.4
                || Math.min(a.y, b.y) >= 9;
        assertFalse(wall.test(start, end));
        assertFalse(WallFlight.clear(start, end, 3, start, end, wall));
        assertTrue(WallFlight.clear(start, end, 4, start, end, wall));
        assertFalse(WallFlight.clear(start, end, 4, start, end, wall.and((a, b) -> b.y < 9.4)));
        assertFalse(WallFlight.clear(start, end, 4, start, end, wall.and((a, b) -> b.y > end.y)));
        Vec3 previous = start;
        for (int i = 1; i <= 9; i++) {
            Vec3 next = WallFlight.sample(start, end, i / 9.0, 4);
            assertTrue(next.x >= previous.x);
            assertTrue(WallFlight.clear(start, end, 4, previous, next, wall));
            previous = next;
        }
        assertEquals(end, previous);
        assertNotNull(MotionCurve.wallBlink(4.2, d -> d > 1.6, d -> new Vec3(d, 0, 0)));
        assertNull(MotionCurve.wallBlink(4.2, d -> d > 3.6, d -> new Vec3(d, 0, 0)));
    }

    @Test public void phantomCrossesToTheStartBeforeSweepingAndOnlyHasOneHaste() throws IOException {
        var skills = obj(config("professions/phantom"), "skills");
        var climb = obj(skills, "climb");
        assertFalse(climb.has("startBuff"));
        assertEquals(.25, num(effect(climb, "haste"), "amount", 0), 0);
        var bank = obj(skills, "bank");
        assertEquals(9, integer(obj(bank, "area"), "delay", 0));
        assertEquals(9, integer(obj(obj(bank, "presentation"), "frameProfile"), "windupTicks", 0));
        var r = obj(skills, "flyby");
        assertTrue(bool(r, "blinkOverWall", false));
        var travel = obj(r, "travel");
        assertEquals("line", str(travel, "impact", ""));
        assertEquals(27, V9RoleBRuntime.approachTicks(9, .106, num(travel, "approachSpeedMultiplier", 0)));
        assertEquals(14, num(obj(r, "drag"), "maxLength", 0), 0);
        assertEquals(24, integer(effect(r, "slow"), "duration", 0));
        assertEquals(10, num(effect(obj(skills, "nightfall"), "resource"), "amount", 0), 0);
    }

    @Test public void endermanCanReturnForThreeSecondsAndCourtOnlyStrikesOnOpening() throws IOException {
        var hero = config("professions/enderman");
        var skills = obj(hero, "skills");
        var e = obj(skills, "afterimage");
        statusMatches("enderman_anchor_060", 60, e);
        assertEquals(60, integer(effect(e, "depart"), "duration", 0));
        assertEquals(80, integer(effect(e, "summon"), "duration", 0));
        assertTrue(bool(obj(skills, "return_image"), "blinkOverWall", false));
        var court = obj(skills, "court");
        statusMatches("enderman_court_060", 80, court);
        statusMatches("enderman_offended_060", 90, court);
        assertEquals(130, SkillValues.baseMagnitude(hero, "enderman", "court", effect(court, "damage"), 3), 0);
        var area = obj(court, "area");
        assertEquals(5.5, num(area, "radius", 0), 0);
        assertEquals(0, integer(area, "delay", 0));
        assertTrue(integer(area, "every", 0) >= integer(area, "duration", 0));
        assertEquals(1.2, SkillValues.cooldownSeconds(obj(skills, "frenzy_step"), 5), 0);
    }
}
