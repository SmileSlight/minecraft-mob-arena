package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.CatalogValidator;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.data.TargetCastRules;
import net.minecraft.world.phys.Vec3;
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

    @Test public void sleepIsUnconditionalAndOnlyDiveRoutesThroughSkyAbduct() throws IOException {
        var sleeps = arr(skill("phantom", "bank"), "effects");
        assertEquals(1, sleeps.size());
        var sleep = sleeps.get(0).getAsJsonObject();
        assertEquals("sleep", str(sleep, "key", ""));
        assertEquals(20, integer(sleep, "duration", 0));
        assertFalse(sleep.has("condition"));
        var dive = skill("phantom", "dive");
        var area = obj(dive, "area");
        assertEquals("landing", str(obj(dive, "travel"), "impact", ""));
        assertEquals(8, integer(area, "delay", 0));
        assertEquals(8, integer(obj(dive, "travel"), "ticks", 0));
        assertEquals(8.5, num(area, "range", 0), 0);
        assertEquals(2, num(area, "radius", 0), 0);
        assertTrue(V19SignatureMechanics.EFFECT_TYPES.contains("sky_abduct"));
        assertEquals(1, V19SignatureMechanics.abductScale(false, false), 0);
        assertEquals(1.15, V19SignatureMechanics.abductScale(false, true), 0);
        assertEquals(1.30, V19SignatureMechanics.abductScale(true, false), 0);
        assertEquals(1.30, V19SignatureMechanics.abductScale(true, true), 0);
        for (String id : List.of("dive", "flyby")) {
            var attack = skill("phantom", id);
            var hits = arr(attack, "effects");
            assertEquals(1, hits.size());
            var hit = hits.get(0).getAsJsonObject();
            boolean abduct = id.equals("dive");
            assertEquals(abduct ? "sky_abduct" : "damage", str(hit, "type", ""));
            assertEquals("physical", str(hit, abduct ? "damageKey" : "key", ""));
            assertFalse(hit.has("condition"));
            int rank = integer(attack, "maxRank", 0);
            double damage = SkillValues.baseMagnitude(new JsonObject(), "phantom", id, hit, rank)
                    + num(hit, "adRatio", 0) * 100;
            assertEquals(id, abduct ? 222 : 327, damage, .001);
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
        assertTrue(str(leap, "description", "").contains(reach + "格"));
        var near = new Vec3(2, 0, 0);
        assertEquals(near, TargetCastRules.landingPoint(leap, Vec3.ZERO, near));
        assertEquals(reach, TargetCastRules.landingPoint(leap, Vec3.ZERO, near.scale(8)).x, .001);
    }

    @Test public void crossSlashAlwaysHitsButOnlyOwnLacerationGrantsTrueDamageHealingAndWounds() throws IOException {
        var slash = skill("killer_rabbit", "nap");
        var area = obj(slash, "area");
        assertFalse(TargetCastRules.pointTarget(slash));
        assertEquals("cross", str(area, "shape", ""));
        assertTrue(bool(area, "diagonalCross", false));
        assertEquals(3.4, num(area, "length", 0), 0);
        assertEquals(.625, num(area, "radius", 0), 0);
        assertFalse(slash.has("targetRange"));
        var physical = effect(slash, "physical");
        var marked = effect(slash, "true");
        var guard = obj(marked, "condition");
        assertEquals("owned_buff", str(guard, "type", ""));
        assertEquals("target", str(guard, "subject", ""));
        assertEquals("killer_rabbit_laceration_v6", str(guard, "key", ""));
        assertFalse(physical.has("condition"));
        assertEquals(98, SkillValues.baseMagnitude(new JsonObject(), "killer_rabbit", "nap", physical, 5), 0);
        assertEquals(.45, num(physical, "adRatio", 0), 0);
        assertEquals(92, SkillValues.baseMagnitude(new JsonObject(), "killer_rabbit", "nap", marked, 5), 0);
        assertEquals(.38, num(marked, "adRatio", 0), 0);
        var heal = effect(slash, "heal");
        assertEquals("self", str(heal, "target", ""));
        assertEquals(guard, obj(heal, "condition"));
        assertTrue(ArenaSkills.EffectTarget.impactMark(heal));
        assertTrue(bool(heal, "oncePerCast", false));
        assertEquals(96, SkillValues.baseMagnitude(new JsonObject(), "killer_rabbit", "nap", heal, 5), 0);
        assertEquals(.25, num(heal, "adRatio", 0), 0);
        var wounds = effect(slash, "grievous");
        assertEquals(guard, obj(wounds, "condition"));
        assertTrue(bool(wounds, "requireHit", false));
        assertEquals(.45, num(wounds, "amount", 0), 0);
        assertEquals(60, integer(wounds, "duration", 0));
    }

    @Test public void missingHealthScalingCapsOnlyOnMonstersWhenConfigured() throws IOException {
        var bite = effect(skill("endermite", "r"), "blink_strike");
        double scaled = 7200 * num(obj(bite, "scaling"), "targetMissingHealth", 0);
        assertEquals(720, ArenaSkills.capMonsterScaling(bite, true, scaled), .001);
        assertEquals(180, ArenaSkills.capMonsterScaling(bite, false, scaled), .001);
        assertEquals(50, ArenaSkills.capMonsterScaling(bite, false, 50), .001);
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
        assertEquals("self", str(effect(molt, "swap_decoy"), "target", ""));
        assertEquals(28, integer(effect(molt, "camouflage"), "duration", 0));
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

    @Test public void movingWebSeedsEachVictimOnceAndSummonsAtCaster() throws IOException {
        var web = skill("cave_spider", "mine");
        var area = obj(web, "area");
        assertEquals("once", str(area, "hit", ""));
        assertEquals(80, integer(area, "duration", 0));
        assertEquals(1, integer(area, "every", 0));
        assertEquals(10, num(obj(area, "advance"), "distance", 0), 0);
        assertEquals(80, integer(obj(area, "advance"), "ticks", 0));
        var hit = effect(web, "damage");
        double damage = SkillValues.baseMagnitude(new JsonObject(), "cave_spider", "mine", hit, 3)
                + num(hit, "apRatio", 0) * 141.8;
        assertEquals(290.08, damage, .001);
        var seed = effect(web, "poison");
        assertTrue(bool(seed, "requireHit", false));
        assertEquals(2, integer(seed, "stacks", 0));
        assertFalse(bool(seed, "refreshOnly", false));
        var summon = effect(web, "summon");
        assertTrue(bool(summon, "oncePerCast", false));
        assertEquals("self", str(summon, "target", ""));
        assertTrue(bool(obj(summon, "summon"), "atCaster", false));
        UUID owner = new UUID(0, 1), a = new UUID(0, 2), b = new UUID(0, 3);
        assertNotEquals(ArenaSkills.EffectTarget.once(seed, 1, owner, a),
                ArenaSkills.EffectTarget.once(seed, 1, owner, b));
        assertEquals(ArenaSkills.EffectTarget.once(summon, 2, owner, owner).target(), owner);
    }
}
