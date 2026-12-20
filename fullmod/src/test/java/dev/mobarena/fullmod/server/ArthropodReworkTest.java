package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.CaveSpiderBite;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.engine.EngineClock;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class ArthropodReworkTest {
    private static JsonObject data(String path) throws IOException {
        try (var in = ArthropodReworkTest.class.getResourceAsStream("/data/mobarena/mobarena/" + path + ".json")) {
            assertNotNull(path, in);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject skill(String hero, String id) throws IOException {
        return obj(obj(data("professions/" + hero), "skills"), id);
    }

    private static JsonObject effect(JsonObject skill, String type, String key) {
        for (var row : arr(skill, "effects")) {
            var item = row.getAsJsonObject();
            if (str(item, "type", "").equals(type) && str(item, "key", "").equals(key)) return item;
        }
        throw new AssertionError("Missing " + type + " " + key);
    }

    @Test public void onlyResourceFreeHeroesConvertDrainAndTheLastTickPays() throws IOException {
        assertTrue(SilverfishEffects.convertsDrain(data("professions/zombie")));
        for (String hero : List.of("silverfish", "bee", "piglin_brute", "charged_creeper"))
            assertFalse(hero, SilverfishEffects.convertsDrain(data("professions/" + hero)));
        assertFalse(SilverfishEffects.convertsDrain(new JsonObject()));
        String key = "silverfish_resource_drain_v8";
        int interval = integer(data("statuses/" + key), "interval", 0);
        for (String id : List.of("gnaw", "fault")) {
            var debuff = effect(skill("silverfish", id), "buff", key);
            int duration = integer(debuff, "duration", 0);
            var pulse = new StatusPulse(0, interval);
            double total = 0;
            int rank = id.equals("gnaw") ? 5 : 3;
            for (int tick = 0; tick < duration; ++tick) if (pulse.claim(tick, duration))
                total += SkillValues.baseMagnitude(new JsonObject(), "silverfish", id, debuff, rank);
            assertEquals(id, id.equals("gnaw") ? 48 : 64, total, .001);
        }
    }

    @Test public void stealthAndItsEnergyRefundAreAvailableOnEverySurface() throws IOException {
        var hide = skill("silverfish", "hide");
        assertEquals("sneak", str(hide, "trigger", ""));
        assertFalse(hide.has("condition"));
        assertEquals(8, integer(hide, "cooldown", 0));
        var refund = effect(hide, "resource", "");
        var speed = effect(hide, "buff", "haste");
        for (int rank = 1; rank <= 4; rank++) {
            assertEquals(6 + 2 * rank, SkillValues.baseMagnitude(new JsonObject(), "silverfish", "hide", refund, rank), .001);
            assertEquals(.21 + .03 * rank, SkillValues.baseMagnitude(new JsonObject(), "silverfish", "hide", speed, rank), .001);
        }
        assertEquals(36, integer(speed, "duration", 0));
        assertEquals(50, integer(effect(hide, "buff", "camouflage"), "duration", 0));
    }

    @Test public void gnawDrainsOnAnyHitButSilencesOnlyOutOfStealth() throws IOException {
        var bite = skill("silverfish", "gnaw");
        assertEquals("camouflage", str(bite, "consumeBuff", ""));
        var sequence = arr(bite, "effects").asList();
        var strike = effect(bite, "damage", "magic");
        assertEquals(strike, sequence.getFirst());
        assertFalse(strike.has("condition"));
        assertEquals(1, sequence.stream().filter(e -> "damage".equals(str(e.getAsJsonObject(), "type", ""))).count());
        assertEquals(.62, num(strike, "apRatio", 0), 0);
        var drain = effect(bite, "buff", SilverfishEffects.DRAIN);
        assertFalse(drain.has("condition"));
        assertEquals(60, integer(drain, "duration", 0));
        for (int rank = 1; rank <= 5; rank++) {
            assertEquals(74 + 26 * (rank - 1), SkillValues.baseMagnitude(new JsonObject(), "silverfish", "gnaw", strike, rank), 0);
            assertEquals(8 + 2 * (rank - 1), SkillValues.baseMagnitude(new JsonObject(), "silverfish", "gnaw", drain, rank), 0);
        }
        var silence = effect(bite, "buff", "silence");
        assertEquals(18, integer(silence, "duration", 0));
        assertEquals("consumed_buff", str(obj(silence, "condition"), "type", ""));
        assertEquals("camouflage", str(obj(silence, "condition"), "key", ""));
        for (var debuff : List.of(drain, silence)) {
            assertTrue(bool(debuff, "requireHit", false));
            assertFalse(ArenaSkills.EffectTarget.eligible(debuff, true, false));
            assertTrue(ArenaSkills.EffectTarget.eligible(debuff, true, true));
        }
    }

    @Test public void fullChargeExpandsBiteAndTwoTunnelChargesRefillInSequence() throws IOException {
        var bite = skill("silverfish", "gnaw");
        assertEquals(20, integer(obj(bite, "charge"), "maxTicks", 0));
        assertTrue(bool(obj(bite, "charge"), "autoRelease", false));
        assertEquals(3.78, num(SkillShapeGeometry.resolveArea(bite, 1.35), "radius", 0), .001);
        var sidetrack = skill("silverfish", "sidetrack");
        assertTrue(V19SignatureMechanics.EFFECT_TYPES.contains("burrow_tunnel"));
        assertEquals(800, integer(effect(sidetrack, "burrow_tunnel", ""), "duration", 0));
        var swarm = effect(sidetrack, "summon", "minecraft:silverfish");
        assertEquals(2, integer(swarm, "count", 0));
        assertEquals(120, integer(swarm, "duration", 0));
        var lifecycle = new SkillLifecycle();
        long recharge = Math.ceilDiv(29L * EngineClock.targetTps(), 2);
        assertEquals(2, lifecycle.charges("sidetrack", sidetrack, 0));
        lifecycle.accepted("sidetrack", sidetrack, 0, false);
        lifecycle.accepted("sidetrack", sidetrack, 2L * EngineClock.targetTps(), false);
        assertEquals(0, lifecycle.charges("sidetrack", sidetrack, recharge - 1));
        assertEquals(1, lifecycle.charges("sidetrack", sidetrack, recharge));
        assertEquals(2, lifecycle.charges("sidetrack", sidetrack, recharge * 2));
    }

    @Test public void upheavalLaunchesInPlaceAndLegacyOffsetsDoNotCrossFloors() throws IOException {
        var skill = skill("silverfish", "masonry");
        assertEquals(7, integer(obj(skill, "area"), "delay", 0));
        var launch = effect(skill, "buff", "airborne");
        assertFalse(bool(launch, "grabToCenter", false));
        assertEquals(14, integer(launch, "duration", 0));
        assertEquals(new Vec3(.5, 0, 0), SilverfishEffects.upheavalOffset(Vec3.ZERO, new Vec3(.5, 4, 0), .4));
        assertEquals(1.92, SilverfishEffects.upheavalOffset(Vec3.ZERO, new Vec3(0, -2, 2.4), .4).z, .001);
    }

    @Test public void biteAndPounceResolveOnLandingAndOnlyOnce() throws IOException {
        var bite = skill("cave_spider", "pinch");
        for (var move : List.of(bite, skill("spider", "pounce"))) {
            var area = obj(move, "area");
            var travel = obj(move, "travel");
            assertEquals("landing", str(travel, "impact", ""));
            int ticks = integer(travel, "ticks", 0);
            assertTrue(ticks > 0);
            assertEquals(ticks, integer(area, "delay", 0));
            assertEquals(ticks + 1, integer(area, "duration", 0));
            assertEquals("once", str(area, "hit", ""));
            assertFalse(arr(move, "effects").asList().stream().anyMatch(e -> str(e.getAsJsonObject(), "type", "").equals("dash")));
        }
        var origin = new Vec3(num(obj(bite, "travel"), "distance", 0), 0, 0);
        var area = obj(bite, "area");
        assertTrue(PlanarGeometry.inside(area, origin, origin, new Vec3(1, 0, 0), new Vec3(5.89, 0, 0), 0));
        assertFalse(PlanarGeometry.inside(area, origin, origin, new Vec3(1, 0, 0), new Vec3(1, 0, 0), 0));
    }

    @Test public void caveBiteStopsShortOfTheNearestBodyAlongThePathOnly() {
        Vec3 forward = new Vec3(5, -2, 0);
        assertEquals(2.5, CaveSpiderBite.limit(Vec3.ZERO, forward, 2.5, new Vec3(-1, 0, 0), .55), .001);
        assertEquals(2.5, CaveSpiderBite.limit(Vec3.ZERO, forward, 2.5, new Vec3(1, 0, 2), .55), .001);
        assertEquals(0, CaveSpiderBite.limit(Vec3.ZERO, forward, 2.5, new Vec3(.8, 0, 0), .55), .001);
        double first = CaveSpiderBite.limit(Vec3.ZERO, forward, 2.5, new Vec3(2, 0, 0), .55);
        assertEquals(1.35, first, .001);
        assertEquals(first, CaveSpiderBite.limit(Vec3.ZERO, forward, first, new Vec3(3, 0, 0), .55), .001);
    }

    @Test public void poisonScalesWithThePassiveAndStrideReturnsToThirtyPercent() throws IOException {
        var passive = skill("cave_spider", "poison");
        assertEquals(10, V9RoleCRuntime.poisonPower(passive, 1, 50), .001);
        assertEquals(22, V9RoleCRuntime.poisonPower(passive, 4, 200), .001);
        var stride = skill("cave_spider", "burrow");
        assertEquals("soft", str(arr(stride, "effects").get(0).getAsJsonObject(), "key", ""));
        assertEquals(.30, num(effect(stride, "buff", V9RoleCRuntime.STRIDE), "amount", 0), .001);
        assertEquals(.55, num(data("statuses/" + V9RoleCRuntime.WEB_STRIDE), "strength", 0), .001);
        var sac = skill("cave_spider", "sac");
        assertEquals(2, integer(effect(sac, "buff", "poison"), "stacks", 0));
        assertEquals(7, integer(obj(sac, "area"), "delay", 0));
        var web = skill("cave_spider", "mine");
        var poison = effect(web, "buff", "poison");
        assertFalse(bool(poison, "refreshOnly", false));
        assertTrue(bool(poison, "requireHit", false));
        assertEquals(2, integer(poison, "stacks", 0));
        var spiders = effect(web, "summon", "minecraft:cave_spider");
        assertEquals("poison", str(obj(spiders, "summon"), "targetPriorityBuff", ""));
        assertEquals(2, integer(spiders, "count", 0));
        assertEquals(120, integer(spiders, "duration", 0));
        assertTrue(bool(spiders, "oncePerCast", false));
    }

    @Test public void decoyCanSwapExactlyOnceAndWebChecksOwnersMark() throws IOException {
        var molt = skill("spider", "molt");
        assertTrue(V19SignatureMechanics.EFFECT_TYPES.contains("swap_decoy"));
        var swap = effect(molt, "swap_decoy", "");
        assertEquals(2.7, num(swap, "radius", 0), 0);
        assertEquals("physical", str(swap, "damageKey", ""));
        assertEquals(124, SkillValues.baseMagnitude(new JsonObject(), "spider", "molt", swap, 5), 0);
        assertEquals(.48, num(swap, "adRatio", 0), 0);
        assertEquals("slow", str(swap, "statusKey", ""));
        assertEquals(30, integer(swap, "statusDuration", 0));
        var lifecycle = new SkillLifecycle();
        lifecycle.accepted("molt", molt, 7, false);
        long limit = 7 + EngineClock.legacyTicksToEngine(70);
        assertEquals(limit, lifecycle.recastState("molt", 7).until());
        assertTrue(lifecycle.recast("molt", limit - 1));
        var second = molt.deepCopy();
        assertTrue(SkillLifecycle.prepareLinkedRecast(second));
        assertEquals(1, arr(second, "effects").size());
        assertEquals("swap", str(effect(second, "swap_decoy", ""), "mode", ""));
        assertFalse(swap.has("mode"));
        lifecycle.accepted("molt", molt, limit - 1, false);
        assertFalse(lifecycle.recast("molt", limit - 1));
        lifecycle.accepted("molt", molt, limit, false);
        assertFalse(lifecycle.recast("molt", limit + EngineClock.legacyTicksToEngine(70)));
        var snare = skill("spider", "snare");
        assertEquals(11, integer(obj(snare, "area"), "delay", 0));
        assertTrue(arr(snare, "effects").asList().stream().map(e -> obj(e.getAsJsonObject(), "condition"))
                .anyMatch(c -> str(c, "type", "").equals("owned_buff") && str(c, "key", "").equals("mark")));
        var silk = obj(skill("spider", "spool"), "area");
        assertEquals(24, num(silk, "speed", 0) * 20, .001);
        assertTrue(bool(obj(silk, "projectile"), "hitAllies", false));
        assertEquals(.25, num(effect(skill("spider", "ambush_hit_v6"), "buff", "slow"), "amount", 0), .001);
    }
}
