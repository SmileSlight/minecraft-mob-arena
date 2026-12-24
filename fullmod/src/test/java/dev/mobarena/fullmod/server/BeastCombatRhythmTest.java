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
        assertEquals("husk_quicksand_vortex", str(effect(sand, "husk_quicksand_vortex", ""), "type", ""));
        assertEquals("repeat", str(area, "hit", ""));
        int delay = integer(area, "delay", -1), interval = integer(area, "every", -1);
        assertEquals(FrameProfile.of(sand).windupEngineTicks(), EngineClock.legacyTicksToEngine(delay));
        assertEquals(EngineClock.targetTps(), EngineClock.legacyTicksToEngine(interval));
        assertEquals(3, Math.ceilDiv(integer(area, "duration", 0) - delay, interval));
    }

    @Test public void chargeStopsAtOneBodyAndPaysSpeedOnlyOnContact() throws IOException {
        var dash = skill("hoglin", "e");
        var area = obj(dash, "area");
        assertEquals("follow", str(area, "anchor", ""));
        assertTrue(bool(area, "consumeOnHit", false));
        assertEquals("hoglin_ram_push", str(effect(dash, "hoglin_ram_push", ""), "type", ""));
        var bite = effect(skill("hoglin", "passive"), "damage", "physical");
        var hpBonus = num(obj(bite, "scaling"), "targetMaxHealth", 0) * 5000;
        assertEquals(60, ArenaSkills.capMonsterScaling(bite, false, hpBonus), .001);
        assertEquals(200, ArenaSkills.capMonsterScaling(bite, true, hpBonus), .001);
    }

    @Test public void bloodCostIsCoveredByOneWoundedBiteAndMistEasesAsHealthReturns() throws IOException {
        var roar = skill("zoglin", "w");
        assertEquals("zoglin_blood_frenzy", str(effect(roar, "zoglin_blood_frenzy", ""), "type", ""));
        var q = skill("zoglin", "q");
        var heal = effect(q, "heal", "");
        assertEquals(45, num(roar, "healthCost", 0), .001);
        assertFalse(heal.has("condition"));
        assertTrue(bool(heal, "oncePerCast", false));
        assertFalse(ArenaSkills.EffectTarget.eligible(heal, true, false));
        assertTrue(ArenaSkills.EffectTarget.eligible(heal, false, true));
        double loss = num(roar, "healthCost", 0);
        double base = num(heal, "amount", 0);
        double ratio = num(obj(heal, "scaling"), "ownerMissingHealth", 0);
        assertEquals(38, base, .001);
        assertTrue(base + loss * ratio < loss);
        assertEquals(loss, base + 140 * ratio, .001);
        assertEquals("zoglin_undying_rage", str(effect(skill("zoglin", "r"), "zoglin_undying_rage", ""), "type", ""));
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
        assertEquals(20, remaining, 0);
        assertTrue(remaining < num(w, "cost", 0));
        assertEquals("horse_phantom_saddle", str(effect(w, "horse_phantom_saddle", ""), "type", ""));
        assertEquals(13, SkillValues.cooldownSeconds(w, 5), .001);
    }
}
