package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.data.SkillValues;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Test;

import static dev.mobarena.fullmod.data.DataJson.*;
import static org.junit.Assert.*;

public final class FighterReworkTest {
    private JsonObject read(String path) throws IOException {
        try (var stream = getClass().getResourceAsStream("/data/mobarena/mobarena/" + path + ".json")) {
            assertNotNull(path, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private JsonObject skills(String hero) throws IOException {
        return obj(read("professions/" + hero), "skills");
    }

    private static JsonObject effect(JsonObject skill, String key) {
        for (var row : skill.getAsJsonArray("effects")) {
            var value = row.getAsJsonObject();
            if (key.equals(str(value, "key", str(value, "type", "")))) return value;
        }
        throw new AssertionError("Missing effect " + key);
    }

    @Test public void normalMovementCapsAtSixtyButDoesNotEraseCombatGains() {
        var state = new RiderMomentum();
        for (int i = 0; i < 60; i++) state.run(1d / 60);
        assertEquals(.10, state.fraction(), 1e-9);
        state.run(15);
        assertEquals(.60, state.fraction(), 1e-9);
        assertFalse(state.hit("edge"));
        state.run(1);
        assertEquals(.85, state.fraction(), 1e-9);
        assertFalse(state.hit("scabbard"));
        assertEquals(1.35, state.attackMultiplier(), 1e-9);
        assertEquals(1.4, state.chargeMultiplier(), 1e-9);
    }

    @Test public void oneFullStrikeUntilRefilledAndOnePenaltyPerControlWindow() {
        for (String id : List.of("attack", "edge", "scabbard", "sidestep", "sentence")) {
            var state = new RiderMomentum();
            state.run(6);
            assertFalse(state.hit("sidestep"));
            assertEquals(.90, state.fraction(), 1e-9);
            assertFalse(state.hit("edge"));
            assertTrue(id, state.hit(id));
            assertFalse(state.hit("attack"));
            assertFalse(state.hit(id));
            for (int i = 0; i < 90; i++) {
                state.control(true);
                state.run(1d / 60);
                assertFalse(state.hit("edge"));
            }
            assertEquals(.50, state.fraction(), 1e-9);
            state.control(false);
            assertFalse(state.hit("edge"));
            assertFalse(state.hit("scabbard"));
            assertTrue(state.hit("attack"));
            state.control(true);
            state.control(false);
            state.control(true);
            assertEquals(.25, state.fraction(), 1e-9);
            state.reset();
            assertEquals(0, state.fraction(), 0);
            assertFalse(state.hit("attack"));
        }
    }

    @Test public void fiveSecondsAndTwoSpearHitsEnableTheNextAttackAtSixtyTps() {
        var state = new RiderMomentum();
        for (int i = 0; i < 300; i++) state.run(1d / 60);
        assertFalse(state.hit("edge"));
        assertFalse(state.hit("scabbard"));
        assertTrue(state.hit("attack"));
    }

    @Test public void riderDashAndStatusNumbersMatchThePassive() throws IOException {
        var skills = skills("skeleton_horse_rider");
        var dash = obj(skills, "sentence");
        var cast = obj(dash, "charge");
        assertEquals(25, integer(cast, "maxTicks", 0));
        assertFalse(bool(cast, "scaleDamage", true));
        assertEquals(4, num(SkillShapeGeometry.resolveArea(dash, 1), "length", 0), 0);
        assertEquals(9, num(SkillShapeGeometry.resolveArea(dash, 1.5), "length", 0), 0);
        assertEquals(14, num(SkillShapeGeometry.resolveArea(dash, 2), "length", 0), 0);
        assertEquals(140, num(obj(dash, "travel"), "finishAngle", 0), 0);
        // Terminal fan clears hit set so path victims still take the forward terminal cleave; cc_immune & fear apply cleanly.
        var path = dash.getAsJsonArray("effects").get(1).getAsJsonObject();
        var fan = dash.getAsJsonArray("effects").get(2).getAsJsonObject().deepCopy();
        assertTrue(fan.remove("finishOnly").getAsBoolean());
        assertEquals(path, fan);
        assertEquals("cc_immune", str(dash.getAsJsonArray("effects").get(0).getAsJsonObject(), "key", ""));
        assertEquals("fear", str(dash.getAsJsonArray("effects").get(3).getAsJsonObject(), "key", ""));
        assertEquals("once", str(obj(dash, "area"), "hit", ""));
        assertEquals(15, RiderMomentum.ENERGY_REFUND);
        var fracture = read("statuses/skeleton_horse_rider_fracture");
        assertEquals(RiderMomentum.ARMOR_BREAK_TICKS, integer(fracture, "duration", 0));
        assertEquals(-16, num(obj(fracture, "stats"), "armor", 0), 0);
        var sidestep = obj(skills, "sidestep");
        assertEquals("rider_devastating_charge", str(effect(sidestep, "rider_devastating_charge"), "type", ""));
    }

    @Test public void rollGatesControlOnHoldDurationAndTradesWidthForReach() throws IOException {
        var roll = obj(skills("panda"), "roll");
        var charge = obj(roll, "charge");
        var airborne = effect(roll, "airborne");
        var threshold = obj(airborne, "condition");
        assertEquals(2, array(roll, "effects").size());
        assertEquals("cast_time_at_least", str(threshold, "type", ""));
        assertEquals(28, integer(charge, "maxTicks", 0));
        assertEquals(10, integer(threshold, "value", 0));
        assertTrue(bool(airborne, "requireHit", false));
        assertEquals(14, integer(airborne, "duration", 0));
        var tap = SkillShapeGeometry.resolveArea(roll, num(charge, "minMultiplier", 0));
        var full = SkillShapeGeometry.resolveArea(roll, num(charge, "maxMultiplier", 0));
        assertEquals(3.5, num(tap, "length", 0), .001);
        assertEquals(3, num(tap, "width", 0), .001);
        assertEquals(8, num(full, "length", 0), .001);
        assertEquals(1.2, num(full, "width", 0), .001);
        assertEquals(8, SkillValues.cooldownSeconds(roll, 5), 0);
    }

    @Test public void napRefreshesShieldsFromFirstTauntAndOnlyShocksAtCompletion() throws IOException {
        var panda = skills("panda");
        var nap = obj(panda, "nap");
        var area = obj(nap, "area");
        assertEquals(6, integer(area, "delay", -1));
        assertEquals(8, integer(area, "every", 0));
        assertEquals(30, integer(area, "delay", -1) + 3 * integer(area, "every", 0));
        assertEquals(31, integer(area, "duration", 0));
        assertEquals(30, integer(obj(nap, "channel"), "durationTicks", 0));
        assertEquals(8, integer(obj(nap, "channel"), "intervalTicks", 0));
        assertEquals(10, integer(effect(nap, "shield"), "duration", 0));
        assertTrue(bool(effect(nap, "taunt"), "oncePerCast", false));
        for (String effect : List.of("physical", "weaken")) {
            var condition = obj(effect(nap, effect), "condition");
            assertEquals("cast_time_at_least", str(condition, "type", ""));
            assertEquals(30, integer(condition, "value", 0));
        }
        assertEquals(30, integer(read("statuses/panda_prone"), "duration", 0));
        var fist = obj(panda, "sneeze");
        var release = effect(fist, "damage_store_release");
        assertTrue(V19SignatureMechanics.EFFECT_TYPES.contains("damage_store_release"));
        assertEquals(320, integer(obj(obj(fist, "presentation"), "frameProfile"), "windupMs", 0));
        assertEquals(4.8, num(release, "length", 0), 0);
        assertEquals(2.8, num(release, "width", 0), 0);
        assertEquals(60, integer(release, "duration", 0));
        var grove = obj(panda, "grove");
        assertEquals(80, integer(obj(grove, "area"), "duration", 0));
        assertEquals(20, integer(obj(grove, "area"), "every", 0));
        for (var skill : List.of(grove, obj(panda, "belly")))
            assertEquals(120, integer(effect(skill, "panda_tai_chi_v6"), "duration", 0));
        assertEquals(.05, num(obj(effect(obj(panda, "tai_chi_strike"), "heal"), "scaling"), "ownerMissingHealth", 0), 0);
    }

    @Test public void duelistsAreaTelegraphsAndCounterMatchTheHitRules() throws IOException {
        var skills = skills("wither_skeleton");
        var q = obj(skills, "edge");
        assertEquals(0, num(obj(q, "area"), "innerRadius", 1), 0);
        assertEquals(3.4, num(obj(q, "area"), "radius", 1), 0);
        assertEquals("owned_buff", str(obj(effect(q, "heal"), "condition"), "type", ""));
        assertEquals("wither", str(obj(effect(q, "heal"), "condition"), "key", ""));
        assertEquals(20, integer(q, "healthCost", 0));
        assertTrue(bool(effect(q, "heal"), "requireHit", false));
        assertTrue(bool(effect(q, "heal"), "oncePerCast", false));
        var w = effect(obj(skills, "sidestep"), "wither_fiora_parry");
        assertEquals("wither_fiora_parry", str(w, "type", ""));
        assertTrue(EngineV2Mechanics.EFFECT_TYPES.contains("wither_fiora_parry"));
        var r = obj(skills, "sentence");
        var duel = effect(r, "soul_tether_duel");
        var execute = effect(r, "execute");
        assertTrue(V19SignatureMechanics.EFFECT_TYPES.contains("soul_tether_duel"));
        assertEquals("wither_skeleton_duel_v19", str(duel, "selfStatusKey", ""));
        assertEquals("wither", str(duel, "statusKey", ""));
        assertEquals(4.6, num(duel, "radius", 0), 0);
        assertEquals(.4, num(duel, "outsideReduction", 0), 0);
        assertEquals(80, integer(duel, "duration", 0));
        assertEquals(.16, num(execute, "threshold", 0), 0);
        assertTrue(bool(execute, "ignoreShield", false));
        assertEquals("owned_buff", str(obj(execute, "condition"), "type", ""));
        assertEquals(str(duel, "statusKey", ""), str(obj(execute, "condition"), "key", ""));
        for (var skill : List.of(q,r)) {
            var presentation = obj(skill, "presentation");
            int delay = integer(obj(skill, "area"), "delay", 0);
            assertEquals(0, integer(presentation, "castWindup", -1));
            assertEquals(delay * 50, integer(obj(presentation, "frameProfile"), "windupMs", 0));
        }
    }
}
