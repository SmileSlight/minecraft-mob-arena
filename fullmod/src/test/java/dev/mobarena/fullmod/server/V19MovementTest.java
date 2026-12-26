package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.data.SkillShapeGeometry.Candidate;
import dev.mobarena.fullmod.data.SkillShapeGeometry.Clip;
import dev.mobarena.fullmod.data.SkillShapeGeometry.Clipper;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

/** Server mechanics against the actual shipped hero definitions. No level or running game required. */
public final class V19MovementTest {
    private static final Vec3 EAST = new Vec3(1, 0, 0);
    private static final Clipper CLEAR = (from, to) -> Clip.miss(to);
    private static final Clipper WALL = (from, to) -> to.x > 3 && from.x < 3
            ? new Clip(new Vec3(3, 0, 0), EAST.scale(-1), true) : Clip.miss(to);

    private static JsonObject skill(String hero, String id) throws IOException {
        try (var in = V19MovementTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/professions/" + hero + ".json")) {
            assertNotNull(hero, in);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("skills").getAsJsonObject(id);
        }
    }

    @Test public void linkedRecastDoesNotApplyEntryBuffsOrReacquireEnemies() throws IOException {
        for (var key : List.of("endermite/w", "spider/molt")) {
            String[] parts = key.split("/");
            var original = skill(parts[0], parts[1]);
            var copy = original.deepCopy();
            boolean parasite = key.startsWith("endermite");
            assertEquals(parasite, TargetCastRules.pointTarget(original));
            assertTrue(SkillLifecycle.prepareLinkedRecast(copy));
            assertFalse(TargetCastRules.pointTarget(copy));
            assertFalse(copy.has("targetRange"));
            assertEquals(1, arr(copy, "effects").size());
            var chosen = arr(copy, "effects").get(0).getAsJsonObject();
            assertEquals("self", str(chosen, "target", ""));
            assertEquals(parasite ? "detach" : "swap", str(chosen, "mode", ""));
            assertFalse(arr(original, "effects").get(0).getAsJsonObject().has("mode"));
            assertTrue(arr(original, "effects").size() > 1);
            assertEquals(0, SkillLifecycle.cost(copy, "cost", true), 0);
        }
        assertFalse(SkillLifecycle.prepareLinkedRecast(skill("breeze", "e")));
    }

    @Test public void lateWindupCannotRestartAFinishedFreeCombo() throws IOException {
        var chain = new SkillLifecycle();
        var jump = skill("breeze", "e").deepCopy();
        jump.addProperty("cost", 0);
        jump.addProperty("healthCost", 13);
        var recast = new JsonObject();
        recast.addProperty("count", 3);
        recast.addProperty("windowTicks", 70);
        jump.add("recast", recast);
        assertEquals(0, SkillLifecycle.cost(jump, "cost", false), 0);
        assertEquals(13, SkillLifecycle.cost(jump, "healthCost", false), 0);
        long end = 50 + EngineClock.legacyTicksToEngine(70);
        chain.accepted("spring", jump, 50, false, false);
        assertEquals(new SkillLifecycle.Recast(2, end), chain.recastState("spring", 51));
        assertEquals(0, SkillLifecycle.cost(jump, "healthCost", true), 0);
        chain.accepted("spring", jump, end - 2, false, true);
        assertEquals(new SkillLifecycle.Recast(1, end), chain.recastState("spring", end - 1));
        chain.accepted("spring", jump, end + 4, false, true);
        assertNull(chain.recastState("spring", end + 5));
        chain.accepted("spring", jump, end + 10, false, false);
        chain.endRecast("spring");
        assertNull(chain.recastState("spring", end + 11));
        assertTrue(SkillLifecycle.atLanding(EAST, EAST.add(.3, 0, 0)));
        assertFalse(SkillLifecycle.atLanding(EAST, EAST.add(.4, 0, 0)));
        assertFalse(SkillLifecycle.atLanding(EAST, null));
    }

    @Test public void tunnelPairHasSharedChargeQueueAndIndependentEntryClock() throws IOException {
        var tunnel = skill("silverfish", "sidetrack");
        var state = new SkillLifecycle();
        String id = "sidetrack";
        long refill = Math.round(14.5 * EngineClock.targetTps());
        assertEquals(2, state.charges(id, tunnel, 0));
        state.accepted(id, tunnel, 0, false);
        assertEquals(new SkillLifecycle.ChargeState(1, 2, refill), state.chargeState(id, tunnel, 1, 1));
        state.accepted(id, tunnel, 5, false);
        assertEquals(0, state.charges(id, tunnel, refill - 1));
        assertEquals(1, state.charges(id, tunnel, refill));
        assertEquals(2, state.charges(id, tunnel, 2 * refill));
        Vec3 a = new Vec3(0, 64, 0), b = a.add(42, 0, 7);
        long ready = EngineClock.secondsToTicks(6);
        assertNull(V19SignatureMechanics.tunnelDestination(a, a, b, ready, ready - 1));
        assertEquals(b, V19SignatureMechanics.tunnelDestination(a.add(1.5, 0, 0), a, b, ready, ready));
        assertEquals(a, V19SignatureMechanics.tunnelDestination(b, a, b, ready, ready));
        assertNull(V19SignatureMechanics.tunnelDestination(a.add(0, 3, 0), a, b, ready, ready));
    }

    @Test public void onlyContactUnlocksTheSpareRicochetDistance() throws IOException {
        var focus = obj(skill("illusioner", "pierce_prism"), "area");
        assertFalse(focus.has("ricochet"));
        assertEquals(11.5, num(focus, "length", 0), .001);
        assertEquals("fixed", str(focus, "anchor", ""));
        var area = obj(skill("endermite", "e"), "area");
        assertEquals(2, integer(obj(area, "ricochet"), "maxBounces", 0));
        assertEquals(12, num(obj(area, "ricochet"), "totalLength", 0), .001);
        double first = num(area, "length", 0);
        assertTrue(SkillShapeGeometry.chainsOnlyOnContact(area));
        var far = new Candidate(1, EAST.scale(first + 1.5), .3);
        var miss = SkillShapeGeometry.ricochet(Vec3.ZERO, EAST, area, List.of(far), CLEAR);
        assertEquals(first, miss.length(), .001);
        assertEquals(-1, miss.segments().getFirst().target());
        var targets = List.of(new Candidate(1, Vec3.ZERO, .3), new Candidate(2, EAST.scale(4), .3),
                new Candidate(3, new Vec3(4, 0, 3), .3), new Candidate(4, new Vec3(7, 0, 3), .3));
        var path = SkillShapeGeometry.ricochet(Vec3.ZERO, EAST, area, targets, CLEAR);
        assertEquals(List.of(1, 2, 3), path.segments().stream().map(s -> s.target()).toList());
        assertEquals(Vec3.ZERO, path.segments().getFirst().to());
        assertTrue(path.length() <= num(obj(area, "ricochet"), "totalLength", 0));
        var blocked = SkillShapeGeometry.ricochet(Vec3.ZERO, EAST, area, List.of(far), WALL);
        assertEquals(1, blocked.segments().size());
        assertEquals(3, blocked.length(), .001);
        var wallRicochet = new JsonObject();
        wallRicochet.addProperty("shape", "line");
        wallRicochet.addProperty("length", 16);
        var rico = new JsonObject();
        rico.addProperty("maxBounces", 3);
        rico.addProperty("totalLength", 16);
        rico.addProperty("enemyPriority", true);
        wallRicochet.add("ricochet", rico);
        assertFalse(SkillShapeGeometry.chainsOnlyOnContact(wallRicochet));
        var reflected = SkillShapeGeometry.ricochet(Vec3.ZERO, EAST, wallRicochet, List.of(), WALL);
        assertEquals(2, reflected.segments().size());
        assertEquals(-10, reflected.segments().getLast().to().x, .001);
    }

    @Test public void chargeAndPlanarContactsFollowTheShippedShapes() throws IOException {
        var lunge = skill("mutant_zombie", "lunge");
        var tap = SkillShapeGeometry.resolveArea(lunge, 1);
        var full = SkillShapeGeometry.resolveArea(lunge, 1.45);
        assertEquals(3.6, num(tap, "length", 0), .001);
        assertEquals(2.6, num(tap, "width", 0), .001);
        assertEquals(5.8, num(full, "length", 0), .001);
        assertEquals(2.2, num(full, "width", 0), .001);
        assertEquals(6, SkillShapeGeometry.travelTicks(lunge, 1.45, 1));
        var fangLine = obj(skill("evoker", "e"), "area");
        assertTrue(inside(fangLine, 0, 0));
        assertTrue(inside(fangLine, 9.5, 0));
        assertFalse(inside(fangLine, 10.1, 0));
        assertFalse(inside(fangLine, 5, 1.0));
        var cross = obj(skill("killer_rabbit", "nap"), "area");
        assertTrue(inside(cross, 2, 2));
        assertFalse(inside(cross, 2, 0));
        var fan = obj(skill("hoglin", "r"), "area");
        assertTrue(inside(fan, 11.5, 2));
        assertFalse(inside(fan, 5, 2));
        var tusk = obj(skill("hoglin", "w"), "area");
        assertTrue(inside(tusk, 3, 0));
        assertFalse(inside(tusk, -2, 0));
    }

    private static boolean inside(JsonObject area, double x, double z) {
        return PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, EAST, new Vec3(x, 4, z), 0);
    }

    @Test public void sleepOrFearTakesPriorityOverIsolationWithoutStacking() {
        assertEquals(1, V19SignatureMechanics.abductScale(false, false), 0);
        assertEquals(1.15, V19SignatureMechanics.abductScale(false, true), 0);
        assertEquals(1.30, V19SignatureMechanics.abductScale(true, false), 0);
        assertEquals(1.30, V19SignatureMechanics.abductScale(true, true), 0);
    }
}
