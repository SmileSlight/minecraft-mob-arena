package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.CaveSpiderBite;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.data.SkillValues;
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
            assertEquals(id, id.equals("gnaw") ? 24 : 48, total, .001);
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

    @Test public void gnawConsumesStealthOrExploitsOwnPriorDrainWithoutApplyingItsOwnBonusTwice() throws IOException {
        var bite = skill("silverfish", "gnaw");
        assertEquals("camouflage", str(bite, "consumeBuff", ""));
        var sequence = arr(bite, "effects");
        var strike = sequence.get(0).getAsJsonObject();
        var gate = obj(strike, "condition");
        var alternatives = arr(gate, "children");
        assertEquals("any", str(gate, "type", ""));
        assertEquals(2, alternatives.size());
        assertEquals("consumed_buff", str(alternatives.get(0).getAsJsonObject(), "type", ""));
        assertEquals("camouflage", str(alternatives.get(0).getAsJsonObject(), "key", ""));
        var prior = alternatives.get(1).getAsJsonObject();
        assertEquals("owned_buff", str(prior, "type", ""));
        assertEquals("target", str(prior, "subject", ""));
        assertEquals(SilverfishEffects.DRAIN, str(prior, "key", ""));

        // At the reward step only the extra hit could have succeeded. An ordinary
        // bite, an empty cast, or a spell block must leave the heal unclaimed.
        var heal = sequence.get(1).getAsJsonObject();
        assertEquals("heal", str(heal, "type", ""));
        assertEquals("self", str(heal, "target", ""));
        assertTrue(bool(heal, "oncePerCast", false));
        assertFalse(ArenaSkills.EffectTarget.eligible(heal, true, false));
        assertFalse(ArenaSkills.EffectTarget.eligible(heal, false, false));
        assertTrue(ArenaSkills.EffectTarget.eligible(heal, false, true));
        var base = sequence.get(2).getAsJsonObject();
        assertFalse(base.has("condition"));
        assertEquals("damage", str(strike, "type", ""));
        assertEquals("damage", str(base, "type", ""));
        assertEquals(2, sequence.asList().stream().filter(e -> "damage".equals(str(e.getAsJsonObject(), "type", ""))).count());
        assertEquals(SilverfishEffects.DRAIN, str(sequence.get(3).getAsJsonObject(), "key", ""));
        assertEquals(44, SkillValues.baseMagnitude(new JsonObject(), "silverfish", "gnaw", strike, 5), .001);
        assertEquals(70, SkillValues.baseMagnitude(new JsonObject(), "silverfish", "gnaw", heal, 5), .001);
    }

    @Test public void fullChargeExpandsTheBiteAndShieldSelectsTheLowestHealthTeammate() throws IOException {
        var bite = skill("silverfish", "gnaw");
        assertEquals(20, integer(obj(bite, "charge"), "maxTicks", 0));
        assertTrue(bool(obj(bite, "charge"), "autoRelease", false));
        assertEquals(3.78, num(SkillShapeGeometry.resolveArea(bite, 1.35), "radius", 0), .001);
        var shield = effect(skill("silverfish", "sidetrack"), "shield", "");
        assertEquals("self", str(shield, "target", ""));
        assertEquals("lowest_health", str(shield, "allyOrder", ""));
        assertEquals(1, integer(shield, "allyCount", 0));
        assertEquals(5.5, num(shield, "allyRadius", 0), .001);
    }

    @Test public void upheavalNeverPullsAcrossTheCenterOrToAnotherFloor() throws IOException {
        var skill = skill("silverfish", "masonry");
        assertEquals(7, integer(obj(skill, "area"), "delay", 0));
        var launch = effect(skill, "buff", "airborne");
        assertTrue(bool(launch, "grabToCenter", false));
        assertEquals(13, integer(launch, "duration", 0));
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
        assertTrue(bool(effect(web, "buff", "poison"), "refreshOnly", false));
        assertTrue(bool(effect(web, "buff", "blind"), "oncePerCast", false));
        assertEquals(.2, num(effect(web, "buff", "slow"), "amount", 0), .001);
    }

    @Test public void decoyMirrorsBothSkillsAndTheWebChecksItsOwnersMark() throws IOException {
        var decoy = effect(skill("spider", "molt"), "summon", "minecraft:spider");
        var spec = obj(decoy, "summon");
        assertEquals(160, integer(spec, "health", 0));
        assertEquals(90, integer(spec, "rushTicks", 0));
        assertEquals("owner_costume", str(spec, "appearance", ""));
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
