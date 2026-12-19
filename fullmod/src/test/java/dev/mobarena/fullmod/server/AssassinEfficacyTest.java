package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.CatalogValidator;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.data.TargetCastRules;
import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class AssassinEfficacyTest {
    private static String resource(String path) throws IOException {
        try (var in = AssassinEfficacyTest.class.getResourceAsStream("/data/mobarena/" + path)) {
            assertNotNull(path, in);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static JsonObject skill(String hero, String id) throws IOException {
        var data = JsonParser.parseString(resource("mobarena/professions/" + hero + ".json")).getAsJsonObject();
        return obj(obj(data, "skills"), id);
    }

    private static JsonObject effect(JsonObject skill, String key) {
        return arr(skill, "effects").asList().stream().map(e -> e.getAsJsonObject())
                .filter(e -> key.equals(str(e, "key", "")) || key.equals(str(e, "type", "")))
                .findFirst().orElseThrow();
    }

    @Test public void allAssassinDefinitionsAndStatusesPassCatalogValidation() throws IOException {
        var catalog = JsonParser.parseString(resource("mobarena/catalog/default.json")).getAsJsonObject();
        var heroes = new JsonObject();
        for (String id : List.of("killer_rabbit", "spider", "cave_spider", "phantom", "enderman"))
            heroes.add(id, JsonParser.parseString(resource("mobarena/professions/" + id + ".json")));
        catalog.add("professions", heroes);
        for (String id : List.of("spider_ambush_v6", "enderman_offended_060", "killer_rabbit_laceration_v6"))
            obj(catalog, "buffs").add(id, JsonParser.parseString(resource("mobarena/statuses/" + id + ".json")));
        CatalogValidator.validate(catalog);
    }

    @Test public void oneSleepEnhancesTheFirstDiveOrFlybyBeforeItsNormalDamage() throws IOException {
        var sleeps = arr(skill("phantom", "bank"), "effects");
        assertEquals(2, sleeps.size());
        var normal = sleeps.get(0).getAsJsonObject();
        var marked = sleeps.get(1).getAsJsonObject();
        assertEquals("sleep", str(normal, "key", ""));
        assertEquals("sleep", str(marked, "key", ""));
        assertEquals(13, integer(normal, "duration", 0));
        assertEquals(24, integer(marked, "duration", 0));
        var gate = obj(marked, "condition");
        assertEquals("owned_buff", str(gate, "type", ""));
        assertEquals("target", str(gate, "subject", ""));
        assertEquals("mark", str(gate, "key", ""));
        assertEquals("not", str(obj(normal, "condition"), "type", ""));
        assertEquals(gate, arr(obj(normal, "condition"), "children").get(0));
        for (String id : List.of("dive", "flyby")) {
            var attack = skill("phantom", id);
            var hits = arr(attack, "effects");
            var dream = hits.get(0).getAsJsonObject();
            var direct = hits.get(1).getAsJsonObject();
            assertEquals("sleep", str(obj(dream, "condition"), "key", ""));
            assertFalse(direct.has("condition"));
            int rank = integer(attack, "maxRank", 0);
            double damage = 0;
            for (var hit : List.of(dream, direct))
                damage += SkillValues.baseMagnitude(new JsonObject(), "phantom", id, hit, rank)
                        + num(hit, "adRatio", 0) * 100;
            assertEquals(id, id.equals("dive") ? 377 : 510, damage, .001);
        }
    }

    @Test public void rockOpensAShortEntryWindowAndBothStrikesRecheckTheMark() throws IOException {
        var rock = skill("enderman", "hurl");
        String key = "enderman_offended_060";
        assertEquals(40, integer(effect(rock, key), "duration", 0));
        assertTrue(bool(effect(rock, key), "requireHit", false));
        assertEquals(8, integer(effect(rock, "stun"), "duration", 0));
        assertEquals(90, integer(effect(skill("enderman", "gaze"), key), "duration", 0));
        for (String id : List.of("ambush", "frenzy_step")) {
            var strike = skill("enderman", id);
            var guard = obj(strike, "condition");
            assertEquals("target", str(guard, "subject", ""));
            assertEquals(key, str(guard, "key", ""));
            assertEquals(guard, obj(effect(strike, "blink_strike"), "condition"));
        }
    }

    @Test public void bothPouncesResolveAtTheSelectedLandingWithinTheirStatedReach() throws IOException {
        assertPounce(skill("killer_rabbit", "roll"), 3.8);
        assertPounce(skill("spider", "pounce"), 5.6);
    }

    private static void assertPounce(JsonObject leap, double reach) {
        var travel = obj(leap, "travel");
        var area = obj(leap, "area");
        assertEquals(reach, num(travel, "distance", 0), .001);
        assertTrue(TargetCastRules.cursorLanding(leap));
        assertEquals(reach, TargetCastRules.landingDistance(leap), .001);
        assertEquals("landing", str(travel, "impact", ""));
        assertEquals(6, integer(travel, "ticks", 0));
        assertEquals(6, integer(area, "delay", 0));
        assertEquals(7, integer(area, "duration", 0));
        assertEquals("once", str(area, "hit", ""));
        assertTrue(str(leap, "description", "").contains("至多" + reach + "格"));
    }

    @Test public void lacerationRewardsSetupWithoutScalingFreelyAgainstObjectives() throws IOException {
        var effects = arr(skill("killer_rabbit", "nap"), "effects");
        var ordinary = effects.get(0).getAsJsonObject();
        var marked = effects.get(1).getAsJsonObject();
        var guard = obj(marked, "condition");
        assertEquals("killer_rabbit_laceration_v6", str(guard, "key", ""));
        var inverse = obj(ordinary, "condition");
        assertEquals("not", str(inverse, "type", ""));
        assertEquals(guard, arr(inverse, "children").get(0));
        assertEquals(guard, obj(effects.get(2).getAsJsonObject(), "condition"));
        assertEquals(guard, obj(effects.get(3).getAsJsonObject(), "condition"));
        double normal = num(ordinary, "adRatio", 0) * 144.5 + 100 * num(obj(ordinary, "scaling"), "targetMissingHealth", 0);
        double empowered = num(marked, "adRatio", 0) * 144.5 + 100 * num(obj(marked, "scaling"), "targetMissingHealth", 0);
        assertEquals(38.9, empowered - normal, .001);
        for (var bite : List.of(ordinary, marked)) {
            double scaled = 7200 * num(obj(bite, "scaling"), "targetMissingHealth", 0);
            assertEquals(scaled, ArenaSkills.capMonsterScaling(bite, true, scaled), .001);
            assertEquals(180, ArenaSkills.capMonsterScaling(bite, false, scaled), .001);
            assertEquals(50, ArenaSkills.capMonsterScaling(bite, false, 50), .001);
        }
        assertEquals(1152, ArenaSkills.capMonsterScaling(new JsonObject(), false, 1152), .001);
    }

    @Test public void spidersClimbRealWallsWithoutAWorldTagOrACommandFunction() throws IOException {
        var spider = skill("spider", "feet");
        var rider = skill("spider_jockey", "wall_ride_v6");
        for (var climb : List.of(spider, rider)) {
            assertEquals("sneak", str(climb, "trigger", ""));
            assertEquals("climbable_wall", str(obj(climb, "condition"), "type", ""));
            assertFalse(obj(climb, "condition").has("key"));
            assertEquals(1, arr(climb, "effects").size());
            assertEquals("self", str(effect(climb, "wall_climb"), "target", ""));
        }
        assertEquals(1.5, SkillValues.cooldownSeconds(spider, 1), .001);
        assertEquals(4, SkillValues.cooldownSeconds(rider, 1), .001);
        var catalog = JsonParser.parseString(resource("mobarena/catalog/default.json")).getAsJsonObject();
        var skills = obj(obj(obj(catalog, "professions"), "spider"), "skills");
        var invalid = obj(skills, "feet");
        invalid.remove("condition");
        assertThrows(IllegalArgumentException.class, () -> CatalogValidator.validate(catalog));
    }

    @Test public void ridingAndAmbushHitsDoNotRequireAClimb() throws IOException {
        var hunt = skill("spider_jockey", "notch");
        assertEquals("attack", str(hunt, "trigger", ""));
        assertEquals("any", str(obj(hunt, "condition"), "type", ""));
        var conditions = arr(obj(hunt, "condition"), "children");
        assertTrue(conditions.asList().stream().allMatch(c -> "buff".equals(str(c.getAsJsonObject(), "type", ""))));
        assertTrue(conditions.asList().stream().anyMatch(c -> "slow".equals(str(c.getAsJsonObject(), "key", ""))));
        var molt = skill("spider", "molt");
        assertEquals("decoy", str(obj(effect(molt, "summon"), "summon"), "behavior", ""));
        assertEquals(40, integer(effect(molt, "camouflage"), "duration", 0));
        var hit = skill("spider", "ambush_hit_v6");
        assertTrue(bool(hit, "hostileTrigger", false));
        assertEquals("attack", str(hit, "trigger", ""));
        assertEquals("spider_ambush_v6", str(obj(hit, "condition"), "key", ""));
        assertEquals("spider_ambush_v6", str(effect(hit, "remove_buff"), "key", ""));
        for (int rank = 1; rank <= 4; rank++)
            assertEquals(4 + 2 * rank, SkillValues.baseMagnitude(new JsonObject(), "spider",
                    "ambush_hit_v6", effect(hit, "resource"), rank), .001);
    }

    @Test public void venomStacksOnEveryAttackButOnlyTheEnergyRefundHasAGate() throws IOException {
        var passive = skill("cave_spider", "poison");
        assertEquals(0, SkillValues.cooldownSeconds(passive, 4), .001);
        assertTrue(bool(passive, "hostileTrigger", false));
        var refund = effect(passive, "resource");
        var guard = obj(refund, "condition");
        assertEquals("all", str(guard, "type", ""));
        var children = arr(guard, "children");
        assertEquals(4, integer(children.get(0).getAsJsonObject(), "value", 0));
        var gate = children.get(1).getAsJsonObject();
        assertEquals("not", str(gate, "type", ""));
        var recent = arr(gate, "children").get(0).getAsJsonObject();
        assertEquals("effect", str(recent, "type", ""));
        assertEquals("self", str(recent, "subject", ""));
        assertEquals(str(refund, "tag", ""), str(recent, "key", "!"));
        // ArenaStatuses.recent uses an inclusive comparison, so an exact second must be clear.
        for (int tps : List.of(20, 60, 120)) {
            double window = num(recent, "value", 0) * tps;
            assertTrue(window >= tps - 1 && window < tps);
        }
    }

    @Test public void movingWebSeedsAndBlindsEachVictimOnceWithFiveLowerDamagePulses() throws IOException {
        var web = skill("cave_spider", "mine");
        var area = obj(web, "area");
        int pulses = Math.ceilDiv(integer(area, "duration", 0), integer(area, "every", 0));
        assertEquals(5, pulses);
        var effects = arr(web, "effects");
        var pulse = effects.get(0).getAsJsonObject();
        double damage = SkillValues.baseMagnitude(new JsonObject(), "cave_spider", "mine", pulse, 3)
                + num(pulse, "apRatio", 0) * 141.8;
        assertEquals(413.44, damage * pulses, .001);
        var refresh = effects.get(1).getAsJsonObject();
        var seed = effects.get(2).getAsJsonObject();
        assertEquals("poison", str(refresh, "key", ""));
        assertEquals("poison", str(seed, "key", ""));
        assertTrue(bool(refresh, "refreshOnly", false));
        assertFalse(bool(refresh, "oncePerCast", false));
        assertFalse(bool(seed, "refreshOnly", false));
        assertEquals(1, integer(seed, "stacks", 1));
        var bonus = effects.get(3).getAsJsonObject();
        var blind = effect(web, "blind");
        assertEquals(4, integer(obj(bonus, "condition"), "value", 0));
        assertEquals(obj(bonus, "condition"), obj(blind, "condition"));
        assertEquals(24, integer(blind, "duration", 0));
        UUID owner = new UUID(0, 1), a = new UUID(0, 2), b = new UUID(0, 3);
        for (var effect : List.of(seed, blind)) {
            assertTrue(bool(effect, "oncePerCast", false));
            assertTrue(bool(effect, "requireHit", false));
            assertNotEquals(ArenaSkills.EffectTarget.once(effect, 1, owner, a),
                    ArenaSkills.EffectTarget.once(effect, 1, owner, b));
        }
    }
}
