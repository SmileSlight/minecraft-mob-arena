package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.Test;

import static dev.mobarena.fullmod.data.DataJson.*;
import static org.junit.Assert.*;

public class BeastCombatRhythmTest {
    private static JsonObject hero(String name) throws IOException {
        try (var stream = BeastCombatRhythmTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/professions/" + name + ".json")) {
            assertNotNull(name, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject skill(String name, String slot) throws IOException {
        return obj(obj(hero(name), "skills"), slot);
    }

    private static JsonObject effect(JsonObject skill, String type, String key) {
        return array(skill, "effects").asList().stream().map(row -> row.getAsJsonObject())
                .filter(row -> type.equals(str(row, "type", "")) && key.equals(str(row, "key", "")))
                .findFirst().orElseThrow();
    }

    @Test public void quicksandChecksForWoundsBeforeEachOfThreeSeparateCollapses() throws IOException {
        var sand = skill("husk", "w");
        var area = obj(sand, "area");
        var root = effect(sand, "buff", "root");
        var wound = effect(sand, "buff", "grievous");
        var nodes = array(sand, "effects").asList();
        assertTrue(nodes.indexOf(effect(sand, "damage", "physical")) < nodes.indexOf(root));
        assertTrue(nodes.indexOf(root) < nodes.indexOf(wound));
        assertTrue(bool(root, "requireHit", false));
        assertFalse(bool(root, "oncePerCast", false));
        var condition = obj(root, "condition");
        assertEquals("buff", str(condition, "type", ""));
        assertEquals("target", str(condition, "subject", ""));
        assertEquals("grievous", str(condition, "key", ""));
        UUID owner = UUID.randomUUID();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        assertNotEquals(ArenaSkills.EffectTarget.once(root, nodes.indexOf(root), owner, a),
                        ArenaSkills.EffectTarget.once(root, nodes.indexOf(root), owner, b));
        assertEquals("repeat", str(area, "hit", ""));
        int delay = integer(area, "delay", -1), interval = integer(area, "every", -1);
        assertEquals(FrameProfile.of(sand).windupEngineTicks(), EngineClock.legacyTicksToEngine(delay));
        assertEquals(EngineClock.targetTps(), EngineClock.legacyTicksToEngine(interval));
        assertEquals(3, Math.ceilDiv(integer(area, "duration", 0) - delay, interval));
        assertEquals(18, integer(root, "duration", 0));
        assertTrue(integer(root, "duration", 0) < interval);
        var regen = effect(sand, "buff", "famine_regen_v18");
        assertTrue(bool(regen, "oncePerCast", false));
        assertEquals(45, integer(regen, "duration", 0));
        assertTrue(integer(wound, "duration", 0) > interval);
    }

    @Test public void chargeStopsAtOneBodyAndPaysSpeedOnlyOnContact() throws IOException {
        var dash = skill("hoglin", "e");
        var area = obj(dash, "area");
        assertEquals("follow", str(area, "anchor", ""));
        assertTrue(bool(area, "consumeOnHit", false));
        var speed = effect(dash, "buff", "haste");
        assertEquals("self", str(speed, "target", ""));
        assertFalse(ArenaSkills.EffectTarget.eligible(speed, true, false));
        assertTrue(ArenaSkills.EffectTarget.eligible(speed, false, true));
        assertTrue(bool(speed, "oncePerCast", false));
        assertEquals(.2, num(speed, "amount", -1), .0001);
        assertEquals(34, integer(speed, "duration", 0));
        assertEquals(2, array(dash, "effects").size());
        var bite = effect(skill("hoglin", "passive"), "damage", "physical");
        var hpBonus = num(obj(bite, "scaling"), "targetMaxHealth", 0) * 5000;
        assertEquals(60, ArenaSkills.capMonsterScaling(bite, false, hpBonus), .001);
        assertEquals(200, ArenaSkills.capMonsterScaling(bite, true, hpBonus), .001);
    }

    @Test public void bloodCostIsCoveredByOneWoundedBiteAndMistEasesAsHealthReturns() throws IOException {
        var roar = skill("zoglin", "w");
        var wound = effect(roar, "buff", "attack_slow");
        var q = skill("zoglin", "q");
        var heal = effect(q, "heal", "");
        assertEquals(45, num(roar, "healthCost", 0), .001);
        assertFalse(heal.has("condition"));
        assertTrue(bool(heal, "oncePerCast", false));
        assertFalse(ArenaSkills.EffectTarget.eligible(heal, true, false));
        assertTrue(ArenaSkills.EffectTarget.eligible(heal, false, true));
        assertEquals(50, integer(wound, "duration", 0));
        assertEquals(70, integer(effect(roar, "buff", "attack_haste"), "duration", 0));
        int gap = FrameProfile.of(roar).activeEngineTicks() + FrameProfile.of(roar).logicRecoveryEngineTicks()
                + FrameProfile.of(q).windupEngineTicks();
        assertTrue(gap < EngineClock.legacyTicksToEngine(integer(wound, "duration", 0)));
        double loss = num(roar, "healthCost", 0);
        double base = num(heal, "amount", 0);
        double ratio = num(obj(heal, "scaling"), "ownerMissingHealth", 0);
        assertEquals(38, base, .001);
        assertTrue(base + loss * ratio < loss);
        assertEquals(loss, base + 140 * ratio, .001);
        var mist = effect(skill("zoglin", "r"), "damage", "physical");
        assertEquals(30, 600 * num(obj(mist, "scaling"), "ownerMissingHealth", 0), .001);
    }

    @Test public void caravanCarriesOnePassengerAcrossAFullDashAndLanding() throws IOException {
        var tent = skill("camel_husk", "w");
        var mount = effect(tent, "caravan_mount", "");
        assertTrue(V19SignatureMechanics.EFFECT_TYPES.contains("caravan_mount"));
        assertEquals("self", str(mount, "target", ""));
        assertTrue(ArenaSkills.EffectTarget.eligible(mount, true, false));
        assertEquals("camel_caravan_shelter_v19", str(mount, "statusKey", ""));
        assertEquals(2, array(tent, "effects").size());
        assertFalse(tent.has("area"));
        int duration = integer(mount, "duration", 0);
        assertEquals(44, duration);
        assertEquals(duration, integer(effect(tent, "buff", "caravan_escort_v18"), "duration", 0));
        int lease = EngineClock.legacyTicksToEngine(duration);
        var first = FrameProfile.of(tent);
        var run = FrameProfile.of(skill("camel_husk", "q"));
        var landing = FrameProfile.of(skill("camel_husk", "r"));
        assertTrue(lease > first.activeEngineTicks() + first.logicRecoveryEngineTicks() + run.windupEngineTicks()
                + run.activeEngineTicks() + run.logicRecoveryEngineTicks() + landing.windupEngineTicks());
        double radius = num(mount, "radius", 0);
        assertEquals(4.5, radius, 0);
        assertTrue(radius < num(obj(skill("camel_husk", "q"), "travel"), "distance", 0));
        for (int rank = 1; rank <= 5; rank++) {
            double dismount = SkillValues.baseMagnitude(hero("camel_husk"), "camel_husk", "w", mount, rank)
                    + 1500 * num(obj(mount, "scaling"), "ownerMaxHealth", 0);
            assertEquals(147 + (rank - 1) * 24, dismount, .001);
        }
    }

    @Test public void horseTradesItsSecondPassForOneHealingPayoutThatNeedsAHit() throws IOException {
        var horse = hero("zombie_horse");
        var skills = obj(horse, "skills");
        var q = obj(skills, "q");
        var w = obj(skills, "w");
        var heal = effect(q, "heal", "");
        assertFalse(ArenaSkills.EffectTarget.impactMark(heal));
        assertTrue(ArenaSkills.EffectTarget.eligible(heal, false, true));
        assertFalse(ArenaSkills.EffectTarget.eligible(heal, true, false));
        assertTrue(bool(heal, "oncePerCast", false));
        assertFalse(heal.has("condition"));
        assertEquals(1, integer(heal, "allyCount", 0));
        assertEquals("lowest_health", str(heal, "allyOrder", ""));
        assertEquals(4.5, num(heal, "allyRadius", 0), 0);
        assertEquals(2, array(q, "effects").size());
        assertEquals("physical", str(array(q, "effects").get(0).getAsJsonObject(), "key", ""));
        var resource = obj(horse, "resource");
        double remaining = num(resource, "initial", 0);
        for (var slot : List.of("w", "q", "e", "r")) remaining -= num(obj(skills, slot), "cost", 0);
        assertEquals(2, remaining, 0);
        assertTrue(remaining < num(w, "cost", 0));
        assertTrue(SkillValues.cooldownSeconds(q, 5) > integer(effect(w, "buff", "armor_break"), "duration", 0) / 20.);
        assertEquals(10, SkillValues.cooldownSeconds(w, 5), .001);
    }
}
