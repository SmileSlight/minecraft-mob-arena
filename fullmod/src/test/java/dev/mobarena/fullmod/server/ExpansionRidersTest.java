package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.BasicAttackRules;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillPresentation;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.data.TargetCastRules;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class ExpansionRidersTest {
    private static final List<String> TRIO = List.of("camel_husk", "zombie_horse", "zombie_nautilus");
    private static final Vec3 NORTH = new Vec3(0, 0, -1);

    private static JsonObject hero(String id) throws IOException {
        String path = "/data/mobarena/mobarena/professions/" + id + ".json";
        try (var in = ExpansionRidersTest.class.getResourceAsStream(path)) {
            assertNotNull(path, in);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject effect(JsonObject skill, String key, String target) {
        return arr(skill, "effects").asList().stream().map(e -> e.getAsJsonObject())
                .filter(e -> str(e, "key", str(e, "type", "")).equals(key) && str(e, "target", "").equals(target))
                .findFirst().orElseThrow();
    }

    private static void oneWoundedTeammateNearCaster(JsonObject effect) {
        assertEquals("self", str(effect, "target", ""));
        assertTrue(ArenaSkills.EffectTarget.eligible(effect, true, false));
        assertEquals(5, num(effect, "allyRadius", 0), 0);
        assertFalse(bool(effect, "useCenter", false));
        assertEquals(1, integer(effect, "allyCount", 0));
        assertEquals("lowest_health", str(effect, "allyOrder", ""));
    }

    @Test public void camelReservesTheFullShieldForAnAllyAndGetsHalfWhenAlone() throws IOException {
        var camel = hero("camel_husk");
        var passive = obj(obj(camel, "skills"), "passive");
        assertEquals("hurt", str(passive, "trigger", ""));
        assertEquals(1, arr(passive, "effects").size());
        var shield = effect(passive, "shield", "self");
        oneWoundedTeammateNearCaster(shield);
        assertEquals(40, integer(shield, "duration", 0));
        for (int rank = 1; rank <= 4; rank++) {
            assertEquals(7, SkillValues.cooldownSeconds(passive, rank), 0);
            double full = SkillValues.baseMagnitude(camel, "camel_husk", "passive", shield, rank)
                    + 1500 * num(obj(shield, "scaling"), "ownerMaxHealth", 0);
            assertEquals(66 + 12 * (rank - 1), full, .001);
            assertEquals(33 + 6 * (rank - 1), full * num(shield, "soloShieldScale", 0), .001);
        }
    }

    @Test public void coralChecksForAnExistingSlowBeforeApplyingItsOwn() throws IOException {
        var nautilus = hero("zombie_nautilus");
        var skills = obj(nautilus, "skills");
        var passive = obj(skills, "passive");
        assertEquals("attack", str(passive, "trigger", ""));
        assertFalse(passive.has("condition")); // An unprimed hit must still slow and set up Q.
        var effects = arr(passive, "effects");
        var heal = effect(passive, "heal", "self");
        var slow = effect(passive, "slow", "enemy");
        assertEquals(2, effects.size());
        assertSame(heal, effects.get(0));
        assertSame(slow, effects.get(1));
        oneWoundedTeammateNearCaster(heal);
        var gate = obj(heal, "condition");
        assertEquals("buff", str(gate, "type", ""));
        assertEquals("target", str(gate, "subject", ""));
        assertEquals("slow", str(gate, "key", ""));
        assertEquals(1, integer(gate, "value", 0));
        assertFalse(slow.has("condition"));
        var hook = effect(obj(skills, "q"), "pull", "enemy");
        assertFalse(hook.has("condition"));
        assertTrue(bool(hook, "pullToCaster", false));
        for (int rank = 1; rank <= 4; rank++) {
            assertEquals(3, SkillValues.cooldownSeconds(passive, rank), 0);
            assertEquals(38 + 6 * (rank - 1),
                    SkillValues.baseMagnitude(nautilus, "zombie_nautilus", "passive", heal, rank)
                            + 200 * num(heal, "apRatio", 0), .001);
            assertEquals(.2 + .02 * (rank - 1),
                    SkillValues.baseMagnitude(nautilus, "zombie_nautilus", "passive", slow, rank), .001);
        }
    }

    @Test public void standaloneBodiesUseCorrectWeaponsAndLevelGates() throws IOException {
        for (String id : TRIO) {
            var hero = hero(id);
            assertEquals(!id.equals("zombie_nautilus"), BasicAttackRules.unarmed(hero));
            assertEquals(num(obj(hero, "stats"), "attack_range", 0), num(obj(hero, "weapon"), "range", -1), 0);
            var skills = obj(hero, "skills");
            var passive = obj(skills, "passive");
            assertTrue(bool(passive, "hostileTrigger", false));
            assertEquals(4, integer(passive, "maxRank", 0));
            assertEquals(5, integer(passive, "levelStep", 0));
            for (int slot = 0; slot < 4; slot++) {
                var cast = obj(skills, "qwer".substring(slot, slot + 1));
                assertEquals(slot + 1, integer(cast, "slot", 0));
                assertEquals(slot == 3 ? 3 : 5, SkillValues.learnedMaxRank(slot, cast));
                if (slot == 3) for (int rank = 1; rank <= 3; rank++)
                    assertEquals(rank * 5 + 1, SkillValues.requiredLevel(slot, rank, cast));
                var frames = FrameProfile.of(cast);
                assertTrue(frames.activeMs() > 0);
                assertTrue(frames.animRecoveryMs() > frames.logicRecoveryMs());
            }
        }
    }

    @Test public void hoofChargeStartsAfterItsOwnWindupAndContactsEdges() throws IOException {
        for (String id : List.of("camel_husk", "zombie_horse")) {
            var dash = obj(obj(hero(id), "skills"), id.equals("camel_husk") ? "q" : "w");
            var field = obj(dash, "area");
            var travel = obj(dash, "travel");
            assertEquals("line", str(travel, "impact", ""));
            assertTrue(SkillPresentation.castWindup(dash) > 0);
            assertEquals(SkillPresentation.castWindup(dash), FrameProfile.of(dash).windupTicks());
            assertEquals(integer(travel, "ticks", 0), FrameProfile.of(dash).activeTicks());
            assertEquals(num(travel, "distance", 0), num(field, "length", -1), 0);
            double edge = num(field, "width", 0) * .5 + .65;
            assertTrue(PlanarGeometry.inside(field, Vec3.ZERO, Vec3.ZERO, NORTH, new Vec3(edge, 0, -2), .65));
            assertFalse(PlanarGeometry.inside(field, Vec3.ZERO, Vec3.ZERO, NORTH, new Vec3(edge + .01, 0, -2), .65));
        }
    }

    @Test public void camelCanTurnForACloseRangeRootAndLandOnANearbyAlly() throws IOException {
        var skills = obj(hero("camel_husk"), "skills");
        var q = obj(skills, "q");
        var e = obj(skills, "e");
        int window = integer(effect(q, "slow", "enemy"), "duration", 0);
        assertTrue(window > FrameProfile.of(q).activeTicks() + SkillPresentation.castRecovery(q)
                + SkillPresentation.castWindup(e));
        var gate = obj(effect(e, "root", "enemy"), "condition");
        assertEquals("distance_at_most", str(gate, "type", ""));
        assertEquals(3.2, num(gate, "value", 0), .001);
        assertTrue(num(obj(e, "area"), "length", 0) > num(gate, "value", 0));
        assertTrue(bool(effect(e, "root", "enemy"), "requireHit", false));
        assertEquals("target", str(gate, "subject", ""));
        var r = obj(skills, "r");
        var area = obj(r, "area");
        assertTrue(TargetCastRules.groundPoint(r));
        assertTrue(bool(obj(r, "travel"), "targetGround", false));
        assertEquals(integer(area, "delay", -1), integer(obj(r, "travel"), "ticks", 0));
        double range = num(area, "range", 0);
        assertEquals(NORTH, TargetCastRules.clampGroundPoint(Vec3.ZERO, NORTH, range));
        assertEquals(7.5, TargetCastRules.clampGroundPoint(Vec3.ZERO, NORTH.scale(30), range).length(), 1e-9);
        assertEquals("cleanse", str(effect(r, "soft", "ally"), "type", ""));
        assertTrue(bool(effect(r, "airborne", "enemy"), "requireHit", false));
    }

    @Test public void horseHealsOnlyAfterContactThenFearAndShieldHaveSeparateRadii() throws IOException {
        var hero = hero("zombie_horse");
        var skills = obj(hero, "skills");
        var q = obj(skills, "q");
        var heal = effect(q, "heal", "self");
        assertEquals("armor_break", str(effect(obj(skills, "w"), "armor_break", "enemy"), "key", ""));
        assertFalse(heal.has("condition"));
        assertTrue(bool(heal, "oncePerCast", false));
        assertFalse(ArenaSkills.EffectTarget.eligible(heal, true, false));
        assertTrue(ArenaSkills.EffectTarget.eligible(heal, false, true));
        assertEquals(227, SkillValues.baseMagnitude(hero, "zombie_horse", "q", heal, 5)
                + 100 * num(heal, "apRatio", 0) + 1500 * num(obj(heal, "scaling"), "ownerMaxHealth", 0), .001);
        assertEquals("slow", str(obj(obj(skills, "passive"), "condition"), "key", ""));
        var order = obj(skills, "e");
        assertTrue(TargetCastRules.instantSelf(order));
        assertEquals(24, integer(effect(order, "cc_immune", "self"), "duration", -1));
        assertEquals(56, integer(effect(order, "caravan_escort_v18", "self"), "duration", -1));
        var ult = obj(skills, "r");
        var r = obj(ult, "area");
        assertEquals("follow", str(r, "anchor", ""));
        assertEquals("once", str(r, "hit", ""));
        assertEquals(3.4, num(r, "radius", 0), .001);
        var fear = effect(ult, "fear", "enemy");
        assertTrue(bool(fear, "requireHit", false));
        assertEquals(19, integer(fear, "duration", 0));
        var protection = effect(ult, "shield", "self");
        assertEquals(5, num(protection, "allyRadius", 0), 0);
        assertEquals(4, integer(protection, "allyCount", 0));
        assertTrue(bool(protection, "oncePerCast", false));
    }

    @Test public void nautilusAnchorTravelsElevenBlocksAndThePoolPulsesFiveTimes() throws IOException {
        var hero = hero("zombie_nautilus");
        var skills = obj(hero, "skills");
        var q = obj(obj(skills, "q"), "area");
        var shot = ProjectileRules.of(q, false);
        assertTrue(shot.blockByWalls() && shot.stopsAfter(0));
        for (int scale : new int[]{1, 3, 6}) {
            int steps = ProjectileRules.flightTicks(integer(q, "duration", 0), scale) - 1;
            assertEquals(11, steps * num(q, "speed", 0) / scale, .001);
        }
        var grounded = effect(obj(skills, "q"), "grounded", "enemy");
        assertTrue(bool(grounded, "requireHit", false));
        assertFalse(grounded.has("condition"));
        assertEquals(16, integer(grounded, "duration", -1));
        var hook = effect(obj(skills, "q"), "pull", "enemy");
        assertEquals(4.8, num(hook, "amount", -1), .001);
        assertEquals(1.4, num(hook, "toCasterFront", -1), .001);
        var w = obj(skills, "w");
        var area = obj(w, "area");
        assertEquals("repeat", str(area, "hit", ""));
        int pulses = 1 + (integer(area, "duration", 0) - 1 - integer(area, "delay", 0)) / integer(area, "every", 1);
        assertEquals(5, pulses);
        var heal = effect(w, "heal", "self");
        assertTrue(bool(heal, "useCenter", false));
        assertEquals(4, integer(heal, "allyCount", -1));
        assertEquals(num(area, "radius", 0), num(heal, "allyRadius", -1), .001);
        var slow = effect(w, "slow", "enemy");
        assertFalse(bool(slow, "requireHit", false));
        assertEquals(.3, num(slow, "amount", 0), .001);
        assertEquals(1380, pulses * (SkillValues.baseMagnitude(hero, "zombie_nautilus", "w", heal, 5)
                + 200 * num(heal, "apRatio", 0)), .001);
        var r = obj(skills, "r");
        assertEquals(0, SkillPresentation.castWindup(r));
        assertEquals(integer(obj(r, "area"), "delay", 0), FrameProfile.of(r).windupTicks());
    }
}
