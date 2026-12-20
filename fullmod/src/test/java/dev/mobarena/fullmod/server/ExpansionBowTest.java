package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.DataJson;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillPresentation;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.movement.MotionCurve;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public class ExpansionBowTest {
    private static JsonObject hero(String id) throws IOException {
        try (var stream = ExpansionBowTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/professions/" + id + ".json")) {
            assertNotNull(id, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject effect(JsonObject skill, String type, String key) {
        return arr(skill, "effects").asList().stream().map(row -> row.getAsJsonObject())
                .filter(row -> str(row, "type", "").equals(type) && str(row, "key", "").equals(key))
                .findFirst().orElseThrow();
    }

    private static void reward(JsonObject effect, String condition) {
        assertEquals("self", str(effect, "target", ""));
        assertTrue(bool(effect, "oncePerCast", false));
        assertFalse(ArenaSkills.EffectTarget.eligible(effect, true, false));
        assertTrue(ArenaSkills.EffectTarget.eligible(effect, false, true));
        assertFalse(ArenaSkills.EffectTarget.impactMark(effect));
        assertEquals(condition, str(obj(effect, "condition"), "type", ""));
    }

    @Test public void castFramesAndTelegraphsUseOneWindup() throws IOException {
        for (String id : List.of("bogged", "parched", "vindicator", "husk")) {
            var h = hero(id);
            var skills = obj(h, "skills");
            assertEquals(5, skills.size());
            var passive = obj(skills, "passive");
            assertEquals("attack", str(passive, "trigger", ""));
            assertTrue(bool(passive, "hostileTrigger", false));
            assertEquals(4, integer(passive, "maxRank", 0));
            double cost = 0;
            for (String name : List.of("q", "w", "e", "r")) {
                var skill = obj(skills, name);
                var frame = FrameProfile.of(skill);
                assertNotNull(id + "/" + name, frame);
                int delay = integer(obj(skill, "area"), "delay", 0);
                String source = id + "/" + name;
                int windupTicks = delay + SkillPresentation.castWindup(skill);
                assertEquals(source, windupTicks, frame.windupTicks());
                int windupMs = switch (source) {
                    case "parched/w", "bogged/w" -> 160;
                    case "bogged/e" -> 140;
                    case "parched/e" -> 80;
                    case "vindicator/q" -> 220;
                    case "husk/q" -> 190;
                    case "husk/e" -> 160;
                    default -> windupTicks * 50;
                };
                assertEquals(source, windupMs, frame.windupMs());
                assertEquals(source, source.equals("parched/q") ? "charge" : delay > 0 ? "area" : "cast", frame.windupSource());
                assertTrue(frame.animRecoveryMs() > frame.logicRecoveryMs());
                cost += num(skill, "cost", 0);
            }
            assertTrue(cost <= num(obj(h, "resource"), "max", 0));
            for (int rank = 1; rank <= 3; rank++)
                assertEquals(1 + rank * 5, SkillValues.requiredLevel(3, rank, obj(skills, "r")));
        }
    }

    @Test public void sporeArrowOpensIntoAFanWhileSolarChargeGainsLengthAndNarrows() throws IOException {
        var fan = obj(obj(obj(hero("bogged"), "skills"), "q"), "area");
        assertEquals("line_fan", str(fan, "shape", ""));
        assertEquals("once", str(fan, "hit", ""));
        assertEquals(75, integer(fan, "endAngle", 0));
        assertTrue(inside(fan, 6, .675));
        assertFalse(inside(fan, 6, .68));
        assertTrue(inside(fan, 9.2, 1.5));
        assertFalse(inside(fan, 9.2, 1.55));
        assertTrue(inside(fan, 10.4, 0));
        assertFalse(inside(fan, 10.41, 0));
        var sniper = obj(obj(hero("parched"), "skills"), "q");
        assertTrue(TargetCastRules.heldCharge(sniper));
        var charge = obj(sniper, "charge");
        assertEquals(26, integer(charge, "maxTicks", 0));
        assertTrue(bool(charge, "scaleDamage", false));
        assertEquals(1.45, num(charge, "maxMultiplier", 0), .001);
        for (int step = 0; step <= 2; step++) {
            var area = SkillShapeGeometry.resolveArea(sniper, 1 + step * .225);
            double length = 7.5 + step * 4.5;
            double radius = .575 - step * .05;
            assertEquals(length, num(area, "length", 0), 1e-6);
            assertEquals(radius, num(area, "radius", 0), 1e-6);
            assertTrue(inside(area, length, radius));
            assertFalse(inside(area, length + .01, 0));
            assertFalse(inside(area, 5, radius + .01));
        }
        assertEquals(16.5, num(obj(sniper, "area"), "length", 0), 0);
    }

    private static boolean inside(JsonObject area, double along, double side) {
        return PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, new Vec3(1, 0, 0), new Vec3(along, 0, side), 0);
    }

    @Test public void boggedPoisonsAndAppliesWoundsWhileEnergyReturnsOnlyOnce() throws IOException {
        var h = hero("bogged");
        var s = obj(h, "skills");
        var poison = effect(obj(s, "passive"), "buff", "poison");
        double perStack = SkillValues.baseMagnitude(h, "bogged", "passive", poison, 4)
                + 200 * num(poison, "adRatio", 0);
        assertEquals(10, perStack, 1e-6);
        var layer = new ArenaStatuses.SourceStacks<>("archer", perStack, 4, "", 60);
        assertEquals(40, layer.poisonDamage(100, 0), 0);
        assertEquals(3, layer.poisonDamage(4, 0), 0);
        var arrow = obj(s, "q");
        var wounds = effect(arrow, "buff", "grievous");
        assertTrue(bool(wounds, "requireHit", false));
        assertEquals(.4, num(wounds, "amount", 0), 0);
        assertEquals(60, integer(wounds, "duration", 0));
        assertEquals(200, DataJson.ranked(effect(arrow, "damage", "physical"), 5, 100, 0), 1e-6);
        var energy = effect(obj(s, "q"), "resource", "");
        reward(energy, "");
        assertEquals(12, num(energy, "amount", 0), 0);
    }

    @Test public void boggedAppliesTwoDosesAndExpungesOnlyWithinItsSelfCastRadius() throws IOException {
        var skills = obj(hero("bogged"), "skills");
        var arrow = effect(obj(skills, "q"), "buff", "poison");
        assertEquals(2, integer(arrow, "stacks", 0));
        assertFalse(bool(arrow, "refreshOnly", false));
        assertTrue(bool(arrow, "requireHit", false));
        assertFalse(arrow.has("condition"));
        var dose = new ArenaStatuses.SourceStacks<>("owner", 7, 3, "", 60);
        int duration = integer(arrow, "duration", 0);
        assertEquals(80, duration);
        assertFalse(dose.refreshFrom("other", 20, duration));
        assertEquals(60, dose.until);
        assertTrue(dose.refreshFrom("owner", 20, duration));
        assertEquals(100, dose.until);
        assertEquals(21, dose.poisonDamage(100, 0), 0);
        assertFalse(dose.refreshFrom("owner", dose.until, duration));
        var expunge = obj(skills, "e");
        assertTrue(TargetCastRules.previewSelf(expunge));
        assertFalse(TargetCastRules.directionalCursor(expunge));
        var burst = effect(expunge, "venom_expunge", "");
        assertEquals("self", str(burst, "target", ""));
        assertEquals("physical", str(burst, "damageKey", ""));
        assertEquals(8.5, num(burst, "radius", 0), .001);
        double damage = DataJson.ranked(burst, 5, 100, 0);
        assertEquals(160, damage, 1e-6);
        assertEquals(376, damage * MarksmanRework.venomMultiplier(4), 1e-6);
    }

    @Test public void mushroomStocksRechargeInOrderAndMiasmaOutlivesItsPlacementField() throws IOException {
        var s = obj(hero("bogged"), "skills");
        var trap = obj(s, "w");
        assertFalse(TargetCastRules.heldCharge(trap));
        for (int rank = 1; rank <= 5; rank++)
            assertEquals(rank < 3 ? 2 : 3, SkillLifecycle.maxCharges(trap, rank));
        var stocks = new SkillLifecycle();
        long interval = EngineClock.secondsToTicks(13.5);
        for (int i = 0; i < 3; i++) {
            stocks.accepted("w", trap, i, false);
            var state = stocks.chargeState("w", trap, 5, i);
            assertEquals(new SkillLifecycle.ChargeState(2 - i, 3, interval), state);
            assertEquals(i == 2 ? interval - i : 0, state.cooldownTicks(i));
        }
        for (int i = 1; i <= 3; i++) assertEquals(i, stocks.charges("w", trap, i * interval));
        var spore = groundEffect(trap, "spore_mushroom_trap", 8.5, 2.8, 700);
        assertEquals(178, DataJson.ranked(spore, 5, 100, 100), 1e-6);
        var domain = groundEffect(obj(s, "r"), "miasma_bog_domain", 9.5, 4.4, 90);
        assertEquals(106, DataJson.ranked(domain, 3, 100, 100), 1e-6);
    }

    private static JsonObject groundEffect(JsonObject skill, String type, double range, double radius, int ticks) {
        assertTrue(TargetCastRules.groundPoint(skill));
        var placement = obj(skill, "area");
        assertEquals(range, num(placement, "range", 0), 1e-6);
        assertEquals("once", str(placement, "hit", ""));
        assertEquals(1, integer(placement, "duration", 0));
        assertTrue(inside(placement, radius, 0));
        assertFalse(inside(placement, radius + .01, 0));
        var effect = effect(skill, type, "");
        assertEquals("self", str(effect, "target", ""));
        assertTrue(bool(effect, "oncePerCast", false));
        assertEquals(radius, num(effect, "radius", 0), 1e-6);
        assertEquals(ticks, integer(effect, "duration", 0));
        return effect;
    }

    @Test public void solarShotNeedsBothTimeAndDistanceForItsTrueDamage() throws IOException {
        var s = obj(hero("parched"), "skills");
        var passive = obj(s, "passive");
        assertEquals(2, integer(passive, "attackEvery", 0));
        for (var key : List.of("weaken", "ignite"))
            assertFalse(bool(effect(passive, "buff", key), "requireHit", false));
        assertEquals(.14, num(effect(passive, "buff", "weaken"), "amount", 0), 0);
        assertEquals(40, integer(effect(passive, "buff", "ignite"), "duration", 0));
        var shot = obj(s, "q");
        var primary = effect(shot, "damage", "physical");
        assertFalse(primary.has("condition"));
        assertEquals(206, DataJson.ranked(primary, 5, 100, 0), 1e-6);
        var extra = effect(shot, "damage", "true");
        assertEquals(108, DataJson.ranked(extra, 5, 100, 0), 1e-6);
        var gate = obj(extra, "condition");
        assertEquals("all", str(gate, "type", ""));
        var checks = arr(gate, "children");
        assertEquals(2, checks.size());
        var hold = checks.get(0).getAsJsonObject();
        assertEquals("cast_time_at_least", str(hold, "type", ""));
        int threshold = integer(hold, "value", 0);
        assertEquals(9, threshold);
        long end = 100 + EngineClock.legacyTicksToEngine(threshold);
        assertFalse(SkillContactRules.timeReached(100, end - 1, end + 2, threshold));
        assertTrue(SkillContactRules.timeReached(100, end, end, threshold));
        var range = checks.get(1).getAsJsonObject();
        assertEquals("distance_at_least", str(range, "type", ""));
        assertEquals("target", str(range, "subject", ""));
        assertEquals(8.5, num(range, "value", 0), 0);
    }

    @Test public void solarLensAndSandJumpKeepDifferentOriginsAndTheUltimateAllowsThreeBeams() throws IOException {
        var s = obj(hero("parched"), "skills");
        var lens = groundEffect(obj(s, "w"), "solar_lens_beacon", 8.5, 3, 120);
        assertEquals(183, DataJson.ranked(lens, 5, 100, 0), 1e-6);
        var jump = obj(s, "e");
        var area = obj(jump, "area");
        assertEquals("fixed", str(area, "anchor", ""));
        assertEquals(2.3, num(area, "radius", 0), .001);
        var recoil = effect(jump, "recoil", "");
        assertTrue(bool(recoil, "oncePerCast", false));
        assertEquals(3.4, MotionCurve.dashDistance(num(recoil, "amount", 0)), .001);
        var ground = effect(jump, "buff", "grounded");
        assertTrue(bool(ground, "requireHit", false));
        assertEquals(22, integer(ground, "duration", 0));
        var salvo = obj(s, "r");
        assertEquals(19, num(obj(salvo, "area"), "length", 0), 0);
        assertEquals(15, integer(effect(salvo, "buff", "disarm"), "duration", 0));
        assertEquals(.07, num(obj(effect(salvo, "damage", "physical"), "scaling"), "targetMissingHealth", 0), 0);
        long end = EngineClock.legacyTicksToEngine(110);
        var chain = new SkillLifecycle();
        chain.accepted("r", salvo, 0, false);
        assertEquals(new SkillLifecycle.Recast(2, end), chain.recastState("r", 1));
        assertEquals(0, SkillLifecycle.cost(salvo, "cost", true), 0);
        chain.accepted("r", salvo, end / 2, false);
        assertEquals(new SkillLifecycle.Recast(1, end), chain.recastState("r", end - 1));
        chain.accepted("r", salvo, end - 1, false);
        assertFalse(chain.recast("r", end - 1));
    }

    @Test public void vindicatorRewardsOuterAxeHitsAndExecutesOnlyLowHealthTargets() throws IOException {
        var s = obj(hero("vindicator"), "skills");
        var passive = obj(s, "passive");
        // The first axe must not proc its own chase bonus.
        assertEquals("haste", str(arr(passive, "effects").get(0).getAsJsonObject(), "key", ""));
        assertEquals("armor_break", str(obj(effect(passive, "buff", "haste"), "condition"), "key", ""));
        assertEquals("armor_break", str(arr(passive, "effects").get(1).getAsJsonObject(), "key", ""));
        var axe = obj(s, "q");
        var heal = effect(axe, "heal", "");
        reward(heal, "distance_at_least");
        assertEquals(2.2, num(obj(heal, "condition"), "value", 0), 0);
        assertEquals(obj(heal, "condition"), obj(arr(axe, "effects").get(1).getAsJsonObject(), "condition"));
        var damage = effect(obj(s, "r"), "damage", "true");
        assertEquals("health_below", str(obj(damage, "condition"), "type", ""));
        assertEquals(.35, num(obj(damage, "condition"), "value", 0), 0);
        double missing = 2000 * num(obj(damage, "scaling"), "targetMissingHealth", 0);
        assertEquals(240, ArenaSkills.capMonsterScaling(damage, false, missing), 0);
        var capped = damage.deepCopy();
        capped.addProperty("monsterPercentCap", 125);
        assertEquals(125, ArenaSkills.capMonsterScaling(capped, false, missing), 0);
        assertEquals(240, ArenaSkills.capMonsterScaling(capped, true, missing), 0);
        var refund = effect(obj(s, "r"), "cooldown", "r");
        reward(refund, "health_below");
        assertEquals(.22, num(obj(refund, "condition"), "value", 0), 0);
        assertEquals(.70, num(refund, "percent", 0), 0);
    }

    @Test public void huskGatesSustainAndChecksWoundsBeforeRefreshingThem() throws IOException {
        var h = hero("husk");
        assertTrue(bool(obj(h, "weapon"), "unarmed", false));
        var s = obj(h, "skills");
        var bite = arr(obj(s, "q"), "effects");
        var heal = bite.get(1).getAsJsonObject();
        var enhanced = bite.get(3).getAsJsonObject();
        assertEquals("heal", str(heal, "type", ""));
        assertEquals("heal", str(enhanced, "type", ""));
        reward(heal, "");
        reward(enhanced, "own_area");
        assertEquals("w", str(obj(enhanced, "condition"), "key", ""));
        assertEquals(obj(enhanced, "condition"), obj(bite.get(2).getAsJsonObject(), "condition"));
        var pool = obj(s, "w");
        var root = effect(pool, "buff", "root");
        assertEquals("grievous", str(obj(root, "condition"), "key", ""));
        var effects = arr(pool, "effects").asList();
        assertTrue(effects.indexOf(root) < effects.indexOf(effect(pool, "buff", "grievous")));
        var storm = obj(s, "r");
        assertEquals("follow", str(obj(storm, "area"), "anchor", ""));
        assertTrue(bool(effect(storm, "buff", "weaken"), "requireHit", false));
        assertTrue(bool(effect(storm, "buff", "grievous"), "requireHit", false));
    }

    @Test public void sandstormPulsesFiveTimesInsideItsVisibleBounds() throws IOException {
        var area = obj(obj(obj(hero("husk"), "skills"), "r"), "area");
        assertEquals("repeat", str(area, "hit", ""));
        int duration = integer(area, "duration", 0) - integer(area, "delay", 0);
        assertEquals(80, duration);
        assertEquals(16, integer(area, "every", -1));
        assertEquals(5, duration / integer(area, "every", -1));
        assertTrue(inside(area, 4.4, 0));
        assertFalse(inside(area, 4.41, 0));
    }
}
