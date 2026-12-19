package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.SkillValues;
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
            int start = id.equals("wither") ? 120 : 110;
            assertEquals(start, integer(resource, "initial", 0));
            assertEquals(start, integer(resource, "max", 0));
            assertEquals(start, integer(stats, "mana", 0));
            assertEquals(id.equals("wither") ? 239 : 212, start + 17 * integer(obj(hero, "growth"), "mana", 0));
            assertEquals(id.equals("wither") ? 5 : 4.5, num(stats, "mana_regen", 0), .001);
            assertEquals(num(stats, "mana_regen", 0), num(resource, "regen", 0), .001);
        }
    }

    @Test public void dragonBreathAndRiftEachPayFourPulses() throws IOException {
        var spells = obj(hero("ender_dragon"), "skills");
        var breath = obj(spells, "breath");
        var channel = obj(breath, "channel");
        assertEquals(30, integer(channel, "durationTicks", 0));
        assertEquals(integer(channel, "intervalTicks", 0), integer(obj(breath, "area"), "every", 0));
        assertEquals(List.of(3, 12, 21, 30), pulses(breath));
        assertEquals(List.of(10, 20, 30, 40), pulses(obj(spells, "cloud")));
        for (String id : List.of("breath", "cloud", "crystal_followup")) {
            var mark = effect(obj(spells, id), 2);
            assertEquals("dragon_crack", str(mark, "key", ""));
            assertEquals(80, integer(mark, "duration", 0));
        }
    }

    @Test public void airborneAndLandedSpellsKeepDistinctMovementAndProtection() throws IOException {
        var spells = obj(hero("ender_dragon"), "skills");
        var glide = obj(spells, "glide");
        assertEquals(4, SkillValues.cooldownSeconds(glide, 1), .001);
        assertEquals(2, SkillValues.cooldownSeconds(glide, 5), .001);
        var shield = effect(glide, 2);
        assertEquals("dragon_grounded", str(obj(shield, "condition"), "key", ""));
        assertEquals(8, integer(shield, "internalCooldown", 0));
        assertEquals(50, integer(shield, "duration", 0));
        var biteHeal = effect(obj(spells, "landed_jaws"), 2);
        assertEquals("dragon_crack", str(obj(biteHeal, "condition"), "key", ""));
        assertTrue(bool(biteHeal, "oncePerCast", false) && bool(biteHeal, "requireHit", false));
        var sweep = obj(spells, "sweep");
        assertEquals(6, MotionCurve.dashDistance(num(effect(sweep, 1), "amount", 0) * SkillValues.movementScale(sweep)), .001);
        assertEquals(7, integer(effect(sweep, 0), "duration", 0));
        assertEquals(30, integer(effect(sweep, 2), "duration", 0));
        var takeoff = obj(effect(glide, 3), "condition");
        assertEquals("not", str(takeoff, "type", ""));
        assertEquals(obj(shield, "condition"), arr(takeoff, "children").get(0));
        var seam = obj(spells, "seam");
        var push = obj(effect(seam, 1), "condition");
        var lift = effect(seam, 2);
        assertEquals("not", str(push, "type", ""));
        assertEquals("airborne", str(lift, "key", ""));
        assertEquals("dragon_crack", str(obj(lift, "condition"), "key", ""));
        assertEquals(obj(lift, "condition"), arr(push, "children").get(0));
    }

    @Test public void everySkullAndPulseSharesTheSamePassiveRankCurve() throws IOException {
        var hero = hero("wither");
        var spells = obj(hero, "skills");
        var bounce = arr(effect(obj(spells, "chorus_skull"), 0), "chainBuffs").get(0).getAsJsonObject();
        for (var effect : List.of(effect(obj(spells, "skull"), 1), effect(obj(spells, "brand"), 4),
                effect(obj(spells, "storm"), 3), bounce)) {
            assertEquals("wither", str(effect, "key", ""));
            assertEquals(60, integer(effect, "duration", 0));
            for (int rank = 1; rank <= 4; rank++)
                assertEquals(8 + 4 * (rank - 1) + 6, WitherSoulRules.damagePerTick(hero, effect, rank, 100), .001);
        }
        assertEquals(.25, num(obj(hero, "periodicHealing"), "fraction", 0), .001);
        assertEquals(8, integer(obj(hero, "periodicHealing"), "range", 0));
        assertEquals(8, integer(obj(spells, "brand"), "targetRange", 0));
        assertEquals(8, integer(obj(obj(spells, "brand"), "condition"), "value", 0));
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
            assertEquals(14, endpoint.distanceTo(center), .001);
        }
    }

    @Test public void brandChecksOwnershipBeforeApplyingItsOwnMark() throws IOException {
        var brand = obj(obj(hero("wither"), "skills"), "brand");
        assertEquals("damage", str(effect(brand, 0), "type", ""));
        assertEquals("silence", str(effect(brand, 1), "key", ""));
        assertEquals("resource", str(effect(brand, 2), "type", ""));
        for (int index : List.of(1, 2)) {
            var effect = effect(brand, index);
            assertTrue(bool(effect, "requireHit", false));
            assertEquals("owned_buff", str(obj(effect, "condition"), "type", ""));
            assertEquals("wither", str(obj(effect, "condition"), "key", ""));
        }
        assertEquals(10, integer(effect(brand, 2), "amount", 0));
        var refund = effect(brand, 3);
        assertEquals("chorus_skull", str(refund, "key", ""));
        assertEquals("all", str(obj(refund, "condition"), "type", ""));
        var gates = arr(obj(refund, "condition"), "children");
        assertEquals(obj(effect(brand, 1), "condition"), gates.get(0));
        assertEquals(WitherCastOrigins.CHORUS, str(gates.get(1).getAsJsonObject(), "key", ""));
        assertEquals("wither", str(effect(brand, 4), "key", ""));
    }

    @Test public void chorusHitsAtEachEndAndRetainsOpeningPowerWithoutChangingTheCatalog() throws IOException {
        var hero = hero("wither");
        var template = obj(obj(hero, "skills"), "storm");
        assertEquals(List.of(0, 120), pulses(template));
        assertEquals("follow", str(obj(template, "area"), "anchor", ""));
        assertEquals(0, integer(obj(obj(template, "presentation"), "frameProfile"), "windupTicks", -1));
        var cast = template.deepCopy();
        WitherSoulRules.snapshotStorm(cast, 160);
        assertEquals(138 + 160 * .34, SkillValues.baseMagnitude(hero, "wither", "storm", effect(cast, 0), 3), .001);
        assertFalse(effect(cast, 0).has("apRatio"));
        assertEquals(.06, num(effect(cast, 3), "apRatio", 0), .001);
        assertEquals(.34, num(effect(template, 0), "apRatio", 0), .001);
        var opening = obj(effect(cast, 1), "condition");
        assertEquals("not", str(opening, "type", ""));
        assertEquals(1, integer(arr(opening, "children").get(0).getAsJsonObject(), "value", 0));
        assertEquals("fear", str(effect(cast, 2), "key", ""));
        var closing = arr(obj(effect(cast, 2), "condition"), "children");
        assertEquals(WitherCastOrigins.CHORUS_TICKS, integer(closing.get(0).getAsJsonObject(), "value", 0));
        assertEquals("owned_buff", str(closing.get(1).getAsJsonObject(), "type", ""));
        assertEquals("wither", str(closing.get(1).getAsJsonObject(), "key", ""));
    }
}
