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
        assertTrue(SilverfishEffects.convertsDrain(data("professions/slime")));
        assertTrue(SilverfishEffects.convertsDrain(data("professions/husk")));
        for (String hero : List.of("silverfish", "bee", "piglin_brute", "charged_creeper", "zombie"))
            assertFalse(hero, SilverfishEffects.convertsDrain(data("professions/" + hero)));
        assertFalse(SilverfishEffects.convertsDrain(new JsonObject()));
        String key = "silverfish_resource_drain_v8";
        int interval = integer(data("statuses/" + key), "interval", 0);
        assertTrue(interval > 0);
        assertEquals("silverfish_burrow_toggle", str(arr(skill("silverfish", "gnaw"), "effects").get(0).getAsJsonObject(), "type", ""));
        assertEquals("silverfish_mana_void", str(arr(skill("silverfish", "fault"), "effects").get(0).getAsJsonObject(), "type", ""));
    }

    @Test public void stealthAndItsEnergyRefundAreAvailableOnEverySurface() throws IOException {
        var hide = skill("silverfish", "hide");
        assertEquals("pulse", str(hide, "trigger", ""));
        assertFalse(hide.has("condition"));
        assertEquals(8, integer(hide, "cooldown", 0));
        var refund = effect(hide, "resource", "");
        var speed = effect(hide, "buff", "haste");
        for (int rank = 1; rank <= 4; rank++) {
            assertEquals(6 + 2 * rank, SkillValues.baseMagnitude(new JsonObject(), "silverfish", "hide", refund, rank), .001);
            assertEquals(.21 + .03 * rank, SkillValues.baseMagnitude(new JsonObject(), "silverfish", "hide", speed, rank), .001);
        }
        assertEquals(36, integer(speed, "duration", 0));
        assertEquals("silverfish_burrow_toggle", str(effect(hide, "silverfish_burrow_toggle", ""), "type", ""));
        assertFalse("Passive must not spam camouflage every pulse", arr(hide, "effects").asList().stream()
                .anyMatch(e -> "camouflage".equals(str(e.getAsJsonObject(), "key", ""))));
    }

    @Test public void gnawDrainsOnAnyHitButSilencesOnlyOutOfStealth() throws IOException {
        var bite = skill("silverfish", "gnaw");
        assertEquals("camouflage", str(bite, "consumeBuff", ""));
        var sequence = arr(bite, "effects").asList();
        assertEquals(1, sequence.size());
        var burrow = sequence.getFirst().getAsJsonObject();
        assertEquals("silverfish_burrow_toggle", str(burrow, "type", ""));
        assertTrue(EngineV2Mechanics.EFFECT_TYPES.contains("silverfish_burrow_toggle"));
        assertTrue(num(burrow, "apRatio", 0) > 0);
    }

    @Test public void fullChargeExpandsBiteAndTwoTunnelChargesRefillInSequence() throws IOException {
        var bite = skill("silverfish", "gnaw");
        assertFalse(bite.has("charge"));
        assertEquals("line", str(obj(bite, "area"), "shape", ""));
        assertEquals(10.5, num(obj(bite, "area"), "length", 0), .001);
        var sidetrack = skill("silverfish", "sidetrack");
        assertTrue(V19SignatureMechanics.EFFECT_TYPES.contains("burrow_tunnel"));
        assertEquals(800, integer(effect(sidetrack, "burrow_tunnel", ""), "duration", 0));
        assertFalse("Tunnel skill must not summon legacy silverfish mobs", arr(sidetrack, "effects").asList().stream()
                .anyMatch(e -> "summon".equals(str(e.getAsJsonObject(), "type", ""))));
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
        assertFalse(bite.has("travel"));
        assertEquals("once", str(obj(bite, "area"), "hit", ""));
        assertEquals("cave_twin_fang", str(arr(bite, "effects").get(0).getAsJsonObject(), "type", ""));
        var pounce = skill("spider", "pounce");
        var pArea = obj(pounce, "area");
        var travel = obj(pounce, "travel");
        assertEquals("landing", str(travel, "impact", ""));
        int ticks = integer(travel, "ticks", 0);
        assertTrue(ticks > 0);
        assertEquals(ticks, integer(pArea, "delay", 0));
        assertEquals(ticks + 1, integer(pArea, "duration", 0));
        assertEquals("once", str(pArea, "hit", ""));
        assertFalse(arr(pounce, "effects").asList().stream().anyMatch(e -> str(e.getAsJsonObject(), "type", "").equals("dash")));
        var area = obj(bite, "area");
        assertTrue(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, new Vec3(1, 0, 0), new Vec3(3.39, 0, 0), 0));
        assertFalse(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, new Vec3(1, 0, 0), new Vec3(3.41, 0, 0), 0));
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
        assertEquals("cave_toxic_mire", str(arr(stride, "effects").get(0).getAsJsonObject(), "type", ""));
        assertTrue(EngineV2Mechanics.EFFECT_TYPES.contains("cave_toxic_mire"));
        var sac = skill("cave_spider", "sac");
        assertEquals("cave_wall_tripwire", str(arr(sac, "effects").get(0).getAsJsonObject(), "type", ""));
        assertEquals(2.4, num(obj(sac, "area"), "radius", 0), 0.001);
        var web = skill("cave_spider", "mine");
        assertEquals("cave_petrify_cone", str(arr(web, "effects").get(0).getAsJsonObject(), "type", ""));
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
