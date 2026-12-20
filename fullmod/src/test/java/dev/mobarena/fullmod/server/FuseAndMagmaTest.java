package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.SkillAimProfile;
import dev.mobarena.fullmod.data.SkillPresentation;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.data.TargetCastRules;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class FuseAndMagmaTest {
    private static JsonObject hero(String id) throws IOException {
        try (var stream = FuseAndMagmaTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/professions/" + id + ".json")) {
            assertNotNull(id, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject effect(JsonObject skill, String type, String key) {
        return arr(skill, "effects").asList().stream().map(e -> e.getAsJsonObject())
                .filter(e -> type.equals(str(e, "type", "")) && key.equals(str(e, "key", "")))
                .findFirst().orElseThrow(() -> new AssertionError(type + " " + key));
    }

    @Test public void zeroCostKitsUseCastFramesInsteadOfTheOldChargeAndCrossWarnings() throws IOException {
        for (String id : List.of("creeper", "charged_creeper")) {
            boolean electric = id.equals("charged_creeper");
            var skills = obj(hero(id), "skills");
            for (String slot : List.of("spark", "leap", "defuse", "overload")) {
                var skill = obj(skills, slot);
                assertEquals(0, SkillLifecycle.cost(skill, "cost", false), 0);
                assertFalse(skill.has("charge"));
                assertFalse(skill.has("consumeBuff"));
                assertFalse(skill.has("healthCost"));
            }
            var q = obj(skills, "spark");
            assertEquals(electric ? 180 : 160, FrameProfile.of(q).windupMs());
            assertEquals(electric ? 4 : 3, SkillPresentation.castWindup(q));
            assertEquals(electric ? 8.5 : 6.2, SkillValues.cooldownSeconds(q, 5), .001);
            var ult = obj(skills, "overload");
            assertEquals(electric ? 150 : 120, FrameProfile.of(ult).windupMs());
            assertEquals(1, FrameProfile.of(ult).windupMoveSpeedMult(), 0);
            assertEquals(electric ? 80 : 72, SkillValues.cooldownSeconds(ult, 3), .001);
            assertFalse(ult.has("area"));
            assertTrue(TargetCastRules.previewSelf(ult));
            assertTrue(TargetCastRules.previewSelf(obj(skills, "defuse")));
            assertEquals("instant_buff", str(ult, "input", ""));
            for (int rank = 1; rank <= 3; rank++)
                assertEquals(1 + 5 * rank, SkillValues.requiredLevel(3, rank, ult));
        }
    }

    @Test public void hostileBasicsAndHurtEventsChargeTheTwoKitsAtDifferentRates() throws IOException {
        for (String id : List.of("creeper", "charged_creeper")) {
            boolean electric = id.equals("charged_creeper");
            var hero = hero(id);
            var resource = obj(hero, "resource");
            assertEquals(0, integer(resource, "initial", -1));
            assertEquals(100, integer(resource, "max", 0));
            assertEquals(-2, num(resource, "regen", 0), 0);
            assertEquals(120, integer(resource, "decayAfterCombatTicks", 0));
            var attacks = obj(obj(hero, "skills"), "fuse");
            var hurt = obj(obj(hero, "skills"), "anger_hurt");
            assertEquals("attack", str(attacks, "trigger", ""));
            assertEquals("hurt", str(hurt, "trigger", ""));
            assertTrue(bool(attacks, "hostileTrigger", false));
            assertTrue(bool(hurt, "hostileTrigger", false));
            var basicGain = effect(attacks, "resource", "");
            var hurtGain = effect(hurt, "resource", "");
            for (int rank = 1; rank <= 4; rank++) {
                assertEquals(0, SkillValues.cooldownSeconds(attacks, rank), 0);
                assertEquals(electric ? .6 : .5, SkillValues.cooldownSeconds(hurt, rank), .001);
                assertEquals((electric ? 17 : 18) + 2 * (rank - 1),
                        SkillValues.baseMagnitude(hero, id, "fuse", basicGain, rank), .001);
                assertEquals((electric ? 9 : 8) + rank - 1,
                        SkillValues.baseMagnitude(hero, id, "anger_hurt", hurtGain, rank), .001);
            }
        }
    }

    private static void assertScaling(JsonObject hero, String slot, String action, int first, int step, double ratio) {
        var skill = obj(obj(hero, "skills"), slot);
        var payload = action.equals("damage") ? effect(skill, action, "magic") : effect(skill, action, "");
        assertEquals(ratio, num(payload, "apRatio", 0), .0001);
        int ranks = slot.equals("overload") ? 3 : 5;
        assertEquals(ranks, integer(skill, "maxRank", 0));
        for (int rank = 1; rank <= ranks; rank++)
            assertEquals(first + step * (rank - 1), SkillValues.baseMagnitude(hero,
                    str(hero, "id", ""), slot, payload, rank), .001);
    }

    @Test public void grenadesLaunchShellAndDetonationKeepSeparateDamageAndShieldScaling() throws IOException {
        var powder = hero("creeper");
        assertScaling(powder, "spark", "sticky_tnt_toss", 68, 22, .60);
        assertScaling(powder, "leap", "blast_jump_charge", 60, 20, .50);
        assertScaling(powder, "defuse", "pressurized_shell", 82, 24, .46);
        assertScaling(powder, "overload", "mega_creeper_detonate", 162, 75, .84);
        var skills = obj(powder, "skills");
        var sticky = effect(obj(skills, "spark"), "sticky_tnt_toss", "");
        assertEquals(22, integer(sticky, "duration", 0));
        assertEquals(3.1, SkillAimProfile.blastRadius(sticky, 49.99), .001);
        assertEquals(3.55, SkillAimProfile.blastRadius(sticky, 50), .001);
        var shell = obj(skills, "defuse");
        assertEquals(0, SkillPresentation.castWindup(shell));
        assertEquals(3.2, num(effect(shell, "pressurized_shell", ""), "radius", 0), .001);
        var electric = hero("charged_creeper");
        assertScaling(electric, "spark", "ball_lightning_arc", 46, 15, .38);
        assertScaling(electric, "leap", "damage", 50, 17, .40);
        assertScaling(electric, "defuse", "magnetic_ion_field", 64, 18, .32);
        assertScaling(electric, "overload", "living_thunderstorm", 82, 38, .42);
    }

    @Test public void botsOnlyExtendTheCorrectDetonationAtFiftyPowder() throws IOException {
        var r = obj(obj(hero("creeper"), "skills"), "overload");
        var action = effect(r, "mega_creeper_detonate", "");
        double radius = num(action, "radius", 0);
        assertEquals(4.8, radius, .001);
        assertEquals(radius, SkillAimProfile.blastRadius(action, 49.99), .001);
        assertEquals(5.3, SkillAimProfile.blastRadius(action, 50), .001);
        int standard = MatchBotCombat.creeperPriority("creeper/overload", radius, false, 49.99);
        assertTrue(standard > 0);
        assertEquals(0, MatchBotCombat.creeperPriority("creeper/overload", radius + .01, false, 49.99));
        assertTrue(MatchBotCombat.creeperPriority("creeper/overload", 5.3, false, 50) > standard);
        assertEquals(0, MatchBotCombat.creeperPriority("creeper/overload", 5.31, false, 100));
        assertTrue(MatchBotCombat.creeperPriority("charged_creeper/overload", 4.6, false, 0) > 0);
        assertEquals(0, MatchBotCombat.creeperPriority("charged_creeper/overload", 4.61, true, 100));
    }

    @Test public void passiveLightningPicksOneVictimEveryThirtyTwoTicksFromFortyEnergy() throws IOException {
        var hero = hero("charged_creeper");
        var passive = obj(obj(hero, "skills"), "anger_hit");
        assertEquals("area", str(passive, "trigger", ""));
        assertEquals(32, integer(passive, "interval", 0));
        assertEquals(1.6, SkillValues.cooldownSeconds(passive, 1), .0001);
        var gate = obj(passive, "condition");
        assertEquals("resource_at_least", str(gate, "type", ""));
        assertEquals("self", str(gate, "subject", ""));
        assertEquals(40, integer(gate, "value", 0));
        var field = obj(passive, "area");
        assertEquals(4.8, num(field, "radius", 0), .001);
        assertEquals(1, integer(field, "maxTargets", -1));
        var staticMark = effect(passive, "buff", "charged_static_v6");
        assertEquals(70, integer(staticMark, "duration", 0));
        assertEquals(.12, num(staticMark, "amount", 0), .001);
        var strike = effect(passive, "damage", "magic");
        assertEquals(.16, num(strike, "apRatio", 0), .001);
        for (int rank = 1; rank <= 4; rank++)
            assertEquals(18 + (rank - 1) * 9,
                    SkillValues.baseMagnitude(hero, "charged_creeper", "anger_hit", strike, rank), .001);
    }

    @Test public void magmaSplitRequiresALethalHitAndReformsOnlyFromSurvivingCores() {
        assertFalse(V19SignatureMechanics.lethal(149.9, 120, 30, false));
        assertTrue(V19SignatureMechanics.lethal(150, 120, 30, false));
        assertTrue(V19SignatureMechanics.lethal(120, 120, 30, true));
        assertFalse(V19SignatureMechanics.lethal(119.9, 120, 30, true));
        assertFalse(V19SignatureMechanics.lethal(10, 0, 0, false));
        for (int survivors = 0; survivors <= 3; survivors++) {
            assertEquals(200 * survivors, V19SignatureMechanics.rebirthHealth(1250, survivors), .001f);
        }
        assertEquals(600, V19SignatureMechanics.rebirthHealth(1250, 4), .001f);
    }

    @Test public void magmaJumpArrivesBeforeLandingCheckAndBothHitsDealMagicDamage() throws IOException {
        var skills = obj(hero("magma_cube"), "skills");
        var jump = obj(skills, "spring");
        var travel = obj(jump, "travel");
        var landing = obj(jump, "area");
        assertEquals(4.6, num(travel, "distance", 0) * SkillValues.movementScale(jump), .001);
        assertEquals(8, integer(travel, "ticks", 0));
        assertEquals(9, integer(landing, "delay", -1));
        assertEquals(450, FrameProfile.of(jump).windupMs());
        assertEquals(.34, num(effect(jump, "damage", "magic"), "apRatio", 0), .001);
        assertTrue(integer(landing, "duration", 0) > integer(landing, "delay", 0));
        var smash = obj(skills, "splash");
        assertEquals(jump.get("linkedPassive"), smash.get("linkedPassive"));
        var wave = effect(smash, "damage", "magic");
        assertEquals(.03, num(obj(wave, "scaling"), "ownerMaxHealth", 0), .0001);
        assertEquals(.52, num(wave, "apRatio", 0), .0001);
        assertEquals("once", str(obj(smash, "area"), "hit", ""));
        assertEquals(13, integer(effect(smash, "buff", "stun"), "duration", 0));
        assertEquals(0, integer(obj(skills, "vent"), "healthCost", 0));
        var pool = obj(skills, "caldera");
        assertEquals("once", str(obj(pool, "area"), "hit", ""));
        assertEquals(145, integer(effect(pool, "damage", "magic"), "amount", 0));
        assertEquals(60, integer(effect(pool, "buff", "exposed"), "duration", 0));
        var split = effect(pool, "split_rebirth", "");
        assertTrue(V19SignatureMechanics.EFFECT_TYPES.contains("split_rebirth"));
        assertTrue(bool(split, "oncePerCast", false));
        assertEquals("self", str(split, "target", ""));
    }
}
