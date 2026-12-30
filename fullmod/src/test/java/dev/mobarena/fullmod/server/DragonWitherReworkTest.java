package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.data.WitherCastOrigins;
import dev.mobarena.fullmod.movement.MotionCurve;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class DragonWitherReworkTest {
    private static JsonObject hero(String id) throws IOException {
        String file = "/data/mobarena/mobarena/professions/" + id + ".json";
        try (var stream = DragonWitherReworkTest.class.getResourceAsStream(file)) {
            assertNotNull(file, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject effect(JsonObject skill, int index) {
        return arr(skill, "effects").get(index).getAsJsonObject();
    }

    private static List<Integer> pulses(JsonObject skill) {
        var area = obj(skill, "area");
        assertEquals("repeat", str(area, "hit", ""));
        int begin = integer(area, "delay", 0);
        int end = integer(area, "duration", 0);
        int step = integer(area, "every", 0);
        assertTrue(end > begin && step > 0);
        return IntStream.iterate(begin, t -> t < end, t -> t + step).boxed().toList();
    }

    @Test public void bothManaPoolsAndRegenerationMatchTheResourceBar() throws IOException {
        for (String id : List.of("ender_dragon", "wither")) {
            var hero = hero(id);
            var resource = obj(hero, "resource");
            var stats = obj(hero, "stats");
            assertEquals("mana", str(resource, "type", ""));
            int start = id.equals("wither") ? 130 : 125;
            assertEquals(start, integer(resource, "initial", 0));
            assertEquals(start, integer(resource, "max", 0));
            assertEquals(start, integer(stats, "mana", 0));
            assertEquals(id.equals("wither") ? 249 : 227, start + 17 * integer(obj(hero, "growth"), "mana", 0));
            assertEquals(id.equals("wither") ? 2.6 : 2.4, num(stats, "mana_regen", 0), .001);
            assertEquals(num(stats, "mana_regen", 0), num(resource, "regen", 0), .001);
        }
    }

    @Test public void committedShiftReportsImpactSizeWithoutChangingFacingOrTakeoffFlag() throws IOException {
        var glide = obj(obj(hero("ender_dragon"), "skills"), "glide");
        var heading = DragonRework.direction(Vec3.ZERO, new Vec3(-3, 7, 4), Vec3.ZERO);
        for (boolean flying : List.of(false, true)) {
            double radius = flying ? DragonRework.TAKEOFF_RADIUS : num(effect(glide, 0), "radius", 0);
            var data = DragonRework.shiftPayload(heading, flying, radius);
            assertEquals(flying ? 3.3 : 3.6, data.horizontalDistance(), 1e-6);
            assertEquals(flying ? 1 : 0, data.y, 0);
            assertEquals(0, heading.distanceTo(data.multiply(1, 0, 1).normalize()), 1e-6);
        }
        assertEquals(4.35, DragonRework.shiftPayload(heading, false, 4.35).horizontalDistance(), 1e-6);
    }

    @Test public void dragonBreathLaunchesOneFireballAtThePreviewedGroundPoint() throws IOException {
        var hero = hero("ender_dragon");
        var breath = obj(obj(hero, "skills"), "breath");
        assertFalse(breath.has("channel"));
        assertTrue(TargetCastRules.groundPoint(breath));
        assertFalse(TargetCastRules.groundVault(breath));
        var area = obj(breath, "area");
        assertEquals("once", str(area, "hit", ""));
        assertEquals(1, integer(area, "duration", 0));
        assertEquals(1, arr(breath, "effects").size());
        var fireball = effect(breath, 0);
        assertEquals("dragon_fireball_pool", str(fireball, "type", ""));
        assertEquals("self", str(fireball, "target", ""));
        assertEquals(9.5, num(fireball, "length", 0), .001);
        assertEquals(1.6, num(fireball, "radius", 0), .001);
        assertEquals(num(fireball, "length", 0), num(area, "range", 0), .001);
        assertEquals(num(fireball, "radius", 0), num(area, "radius", 0), .001);
        assertEquals(60, integer(fireball, "duration", 0));
        assertEquals(176, SkillValues.baseMagnitude(hero, "ender_dragon", "breath", fireball, 5)
                + 160 * num(fireball, "apRatio", 0), .001);
    }

    @Test public void riftGroundsMarksAndExposesOnceWhilePerchRoarsAtTheCaster() throws IOException {
        var hero = hero("ender_dragon");
        var spells = obj(hero, "skills");
        var cloud = obj(spells, "cloud");
        var area = obj(cloud, "area");
        assertEquals("once", str(area, "hit", ""));
        assertEquals(10, integer(area, "delay", 0));
        assertEquals(13, num(area, "length", 0), 0);
        assertEquals(13, num(obj(cloud, "drag"), "maxLength", 0), 0);
        assertEquals(13, num(obj(cloud, "drag"), "startRange", 0), 0);
        assertEquals(1.8, num(area, "width", 0), .001);
        assertEquals("grounded", str(effect(cloud, 1), "key", ""));
        assertEquals(32, integer(effect(cloud, 1), "duration", 0));
        assertEquals("dragon_crack", str(effect(cloud, 2), "key", ""));
        assertEquals(90, integer(effect(cloud, 2), "duration", 0));
        assertEquals("duelist_focus_v18", str(effect(cloud, 3), "key", ""));
        assertEquals(70, integer(effect(cloud, 3), "duration", 0));
        for (int index : List.of(1, 2, 3)) assertTrue(bool(effect(cloud, index), "requireHit", false));

        var perch = obj(spells, "perch_cataclysm");
        assertTrue(TargetCastRules.previewSelf(perch));
        assertFalse(perch.has("drag"));
        var roar = effect(perch, 0);
        assertEquals("dragon_perch_cataclysm", str(roar, "type", ""));
        assertEquals(4.8, num(roar, "radius", 0), .001);
        for (int rank = 1; rank <= 3; rank++) {
            assertEquals(98 - 14 * (rank - 1), SkillValues.cooldownSeconds(cloud, rank), .001);
            assertEquals(SkillValues.cooldownSeconds(cloud, rank), SkillValues.cooldownSeconds(perch, rank), .001);
            assertEquals(146 + 68 * (rank - 1), SkillValues.baseMagnitude(hero, "ender_dragon", "perch_cataclysm", roar, rank), .001);
        }
    }

    @Test public void shiftChangesQWRAndKeepsOneFreeFormSwitch() throws IOException {
        var spells = obj(hero("ender_dragon"), "skills");
        for (var pair : List.of(List.of("breath", "landed_jaws"), List.of("sweep", "seam"), List.of("cloud", "perch_cataclysm"))) {
            var sky = obj(spells, pair.getFirst());
            var perch = obj(spells, pair.getLast());
            assertEquals("cast", str(sky, "trigger", ""));
            assertEquals("variant", str(perch, "trigger", ""));
            assertEquals("dragon_grounded", str(perch, "activationBuff", ""));
            for (String key : List.of("slot", "maxRank", "requiredLevel", "levelStep"))
                assertEquals(integer(sky, key, -1), integer(perch, key, 0));
        }
        var glide = obj(spells, "glide");
        assertEquals(3, integer(glide, "slot", 0));
        assertEquals(0, num(glide, "cost", -1), 0);
        assertEquals(7.5, SkillValues.cooldownSeconds(glide, 1), .001);
        assertEquals(7.5, SkillValues.cooldownSeconds(glide, 5), .001);
        assertTrue(TargetCastRules.groundVault(glide));
        var shift = effect(glide, 0);
        assertEquals("dragon_form_shift", str(shift, "type", ""));
        assertEquals(5.2, num(shift, "length", 0), .001);
        assertEquals(10.4, DragonRework.diveMaxDistance(5), .001);
        assertEquals(5.4, DragonRework.takeoffMaxDistance(5), .001);
        assertEquals(3.6, num(shift, "radius", 0), .001);
        assertEquals(num(shift, "length", 0), num(obj(glide, "area"), "range", 0), .001);
        assertEquals(num(shift, "radius", 0), num(obj(glide, "area"), "radius", 0), .001);
        var followup = obj(spells, "crystal_followup");
        assertEquals("dragon_crystal_ready_v6", str(obj(followup, "condition"), "key", ""));
        assertEquals("remove_buff", str(effect(followup, 0), "type", ""));
        assertEquals("dragon_crystal_ready_v6", str(effect(followup, 0), "key", ""));
        assertEquals("dragon_crack", str(effect(followup, 2), "key", ""));
        assertEquals(80, integer(effect(followup, 2), "duration", 0));
        assertEquals(10, integer(effect(followup, 3), "amount", 0));
    }

    @Test public void sweepGrantsImmunityWhileSeamLiftsOrPushesBeforeApplyingTheMark() throws IOException {
        var spells = obj(hero("ender_dragon"), "skills");
        var sweep = obj(spells, "sweep");
        assertEquals(6.2, MotionCurve.dashDistance(num(effect(sweep, 1), "amount", 0) * SkillValues.movementScale(sweep)), .001);
        assertEquals("cc_immune", str(effect(sweep, 0), "key", ""));
        assertEquals(8, integer(effect(sweep, 0), "duration", 0));
        assertEquals("haste", str(effect(sweep, 2), "key", ""));
        assertEquals(30, integer(effect(sweep, 2), "duration", 0));
        var seam = obj(spells, "seam");
        assertEquals(4, num(obj(seam, "area"), "radius", 0), 0);
        var lift = effect(seam, 1);
        assertEquals("airborne", str(lift, "key", ""));
        assertEquals(17, integer(lift, "duration", 0));
        assertEquals("dragon_crack", str(obj(lift, "condition"), "key", ""));
        var push = effect(seam, 2);
        assertEquals("knockback", str(push, "type", ""));
        assertTrue(bool(push, "radial", false));
        assertEquals("not", str(obj(push, "condition"), "type", ""));
        assertEquals(obj(lift, "condition"), arr(obj(push, "condition"), "children").get(0));
        assertEquals("dragon_crack", str(effect(seam, 3), "key", ""));
        assertEquals(85, integer(effect(seam, 3), "duration", 0));
        for (int index : List.of(1, 2, 3)) assertTrue(bool(effect(seam, index), "requireHit", false));
    }

    @Test public void decayUsesThePassiveRankWithDistinctSourceCurves() throws IOException {
        var hero = hero("wither");
        var spells = obj(hero, "skills");
        assertEquals("wither_blue_skull", str(effect(obj(spells, "skull"), 0), "type", ""));
        assertEquals("wither_soul_eclipse", str(effect(obj(spells, "storm"), 0), "type", ""));
        var bounce = arr(effect(obj(spells, "chorus_skull"), 0), "chainBuffs").get(0).getAsJsonObject();
        var decay = List.of(effect(obj(spells, "brand"), 3), bounce);
        for (int i = 0; i < decay.size(); i++) {
            var effect = decay.get(i);
            assertEquals("wither", str(effect, "key", ""));
            assertEquals(80, integer(effect, "duration", 0));
            for (int rank = 1; rank <= 4; rank++) {
                int expected = i == 1 ? 18 : 16 + 5 * (rank - 1);
                assertEquals(expected, WitherSoulRules.damagePerTick(hero, effect, rank, 100), .001);
            }
        }
        assertEquals(.34, num(obj(hero, "periodicHealing"), "fraction", 0), .001);
        assertEquals(9, integer(obj(hero, "periodicHealing"), "range", 0));
    }

    @Test public void skullsReachFourteenBlocksAndOnlyTheSingleSkullPierces() throws IOException {
        var spells = obj(hero("wither"), "skills");
        var forward = new Vec3(0, 0, 1);
        for (String id : List.of("skull", "chorus_skull")) {
            var area = obj(obj(spells, id), "area");
            var projectile = obj(area, "projectile");
            var rules = ProjectileRules.of(area, false);
            boolean single = id.equals("skull");
            assertEquals(single ? 2 : 0, rules.penetration());
            assertEquals(single ? .7 : 1, rules.falloff(), .001);
            assertEquals(!single, rules.stopsAfter(0));
            assertTrue(rules.stopsAfter(2));
            var heads = WitherCastOrigins.worldOrigins(Vec3.ZERO, forward, 0, 1, .5, str(projectile, "originPreset", ""));
            assertEquals(single ? 1 : 3, heads.size());
            assertEquals(heads.size(), integer(projectile, "volleyCount", 1));
            Vec3 center = heads.get(heads.size() / 2);
            double speed = num(area, "speed", 0);
            assertEquals(19, speed * 20, .001);
            var endpoint = WitherCastOrigins.convergeEndpoint(center, forward, num(area, "range", 0),
                    heads, speed * (integer(area, "duration", 0) - 1));
            assertEquals(10.0, endpoint.distanceTo(center), .001);
        }
    }

    @Test public void brandIsAGroundPullAndOnlyPaysOnceAfterDamage() throws IOException {
        var brand = obj(obj(hero("wither"), "skills"), "brand");
        var area = obj(brand, "area");
        assertEquals("ground", str(area, "anchor", ""));
        assertEquals(8.5, num(area, "range", 0), 0);
        assertEquals(2.5, num(area, "radius", 0), 0);
        assertFalse(brand.has("targetRange"));
        assertFalse(brand.has("condition"));
        assertEquals("damage", str(effect(brand, 0), "type", ""));
        assertEquals("pull", str(effect(brand, 1), "type", ""));
        assertTrue(bool(effect(brand, 1), "radial", false));
        assertEquals("silence", str(effect(brand, 2), "key", ""));
        assertEquals(22, integer(effect(brand, 2), "duration", 0));
        assertEquals("wither", str(effect(brand, 3), "key", ""));
        for (int index : List.of(2, 3, 4)) {
            assertTrue(bool(effect(brand, index), "requireHit", false));
            assertFalse(effect(brand, index).has("condition"));
        }
        var reward = effect(brand, 4);
        assertEquals("resource", str(reward, "type", ""));
        assertEquals(18, integer(reward, "amount", 0));
        assertFalse(ArenaSkills.EffectTarget.eligible(reward, true, false));
        assertTrue(ArenaSkills.EffectTarget.eligible(reward, false, true));
    }

    @Test public void chorusOnlyFearsPreviouslyMarkedTargetsAndSnapshotsPowerOnce() throws IOException {
        var hero = hero("wither");
        var template = obj(obj(hero, "skills"), "storm");
        assertEquals("once", str(obj(template, "area"), "hit", ""));
        assertEquals("follow", str(obj(template, "area"), "anchor", ""));
        assertEquals(5.2, num(obj(template, "area"), "radius", 0), .001);
        assertFalse("Wither R must not override Q into legacy chorus_skull", template.has("startBuff"));
        assertEquals(2, integer(obj(template, "recast"), "count", 0));
        assertEquals("wither_soul_eclipse", str(effect(template, 0), "type", ""));
        assertEquals(5.2, num(effect(template, 0), "radius", 0), .001);
        assertTrue(num(effect(template, 0), "apRatio", 0) > 0);
    }
}
