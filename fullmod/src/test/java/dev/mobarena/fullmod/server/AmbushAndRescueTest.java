package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillPresentation;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.data.TargetCastRules;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class AmbushAndRescueTest {
    private static JsonObject skills(String hero) throws IOException {
        String path = "/data/mobarena/mobarena/professions/" + hero + ".json";
        try (var input = AmbushAndRescueTest.class.getResourceAsStream(path)) {
            assertNotNull(path, input);
            return obj(JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8))
                    .getAsJsonObject(), "skills");
        }
    }

    private static JsonObject effect(JsonObject skill, String type, String key) {
        return arr(skill, "effects").asList().stream().map(entry -> entry.getAsJsonObject())
                .filter(item -> type.equals(str(item, "type", "")) && key.equals(str(item, "key", "")))
                .findFirst().orElseThrow();
    }

    private static void onlyAfterDamage(JsonObject effect) {
        assertTrue(bool(effect, "oncePerCast", false));
        assertFalse(ArenaSkills.EffectTarget.eligible(effect, true, false));
        assertTrue(ArenaSkills.EffectTarget.eligible(effect, false, true));
    }

    @Test public void bothSpiderMarksSetUpTheStrongWebAndLeaveARescueOption() throws IOException {
        var kit = skills("spider");
        var silk = obj(kit, "spool");
        var path = obj(silk, "area");
        var projectile = ProjectileRules.of(path, false);
        assertTrue(projectile.hitAllies() && projectile.blockByWalls() && projectile.stopsAfter(0));
        for (int scale : List.of(1, 3, 6)) {
            int moves = ProjectileRules.flightTicks(integer(path, "duration", 0), scale) - 1;
            assertEquals(9.6, moves * num(path, "speed", 0) / scale, .001);
        }
        var ward = effect(silk, "shield", "");
        assertEquals("ally", str(ward, "target", ""));
        assertFalse(bool(ward, "requireHit", false));
        var web = obj(kit, "snare");
        var check = obj(effect(web, "buff", "tether"), "condition");
        assertEquals("owned_buff", str(check, "type", ""));
        assertEquals("target", str(check, "subject", ""));
        for (String key : List.of("ambush_hit_v6", "spool")) {
            var mark = effect(obj(kit, key), "buff", str(check, "key", ""));
            assertTrue(bool(mark, "requireHit", false));
            assertTrue(integer(mark, "duration", 0) > integer(obj(web, "area"), "delay", 0));
        }
        assertFalse(effect(web, "buff", "grounded").has("condition"));
        assertEquals(5.6, TargetCastRules.landingDistance(obj(kit, "pounce")), .001);
    }

    @Test public void fangNeedsFourPriorDosesAnActiveWebStrideAndASpentFang() throws IOException {
        var bite = obj(skills("cave_spider"), "pinch");
        var steps = arr(bite, "effects").asList();
        var fang = effect(bite, "buff", V9RoleCRuntime.FANG);
        onlyAfterDamage(fang);
        assertTrue(steps.indexOf(fang) > 0);
        assertTrue(steps.indexOf(fang) < steps.indexOf(effect(bite, "buff", "poison")));
        var guard = obj(fang, "condition");
        assertEquals("all", str(guard, "type", ""));
        var tests = arr(guard, "children");
        var stacks = tests.get(0).getAsJsonObject();
        assertEquals("target", str(stacks, "subject", ""));
        assertEquals("poison", str(stacks, "key", ""));
        assertEquals(4, integer(stacks, "value", 0));
        var stride = tests.get(1).getAsJsonObject();
        assertEquals(V9RoleCRuntime.WEB_STRIDE, str(stride, "key", ""));
        assertEquals("self", str(stride, "subject", ""));
        var spent = tests.get(2).getAsJsonObject();
        assertEquals("not", str(spent, "type", ""));
        assertEquals(V9RoleCRuntime.FANG, str(arr(spent, "children").get(0).getAsJsonObject(), "key", ""));
    }

    @Test public void swarmChasesAtFullChargeAndOnlyOwnDrainEnablesTheLaunch() throws IOException {
        var kit = skills("silverfish");
        var bite = obj(kit, "gnaw");
        var haste = effect(bite, "summon_buff", "haste");
        var full = obj(haste, "condition");
        assertEquals("cast_time_at_least", str(full, "type", ""));
        assertEquals(integer(obj(bite, "charge"), "maxTicks", -1), integer(full, "value", 0));
        assertEquals("self", str(haste, "target", ""));
        assertTrue(ArenaSkills.EffectTarget.eligible(haste, true, false));
        var quake = obj(kit, "masonry");
        var lifted = obj(effect(quake, "buff", "airborne"), "condition");
        assertEquals("owned_buff", str(lifted, "type", ""));
        assertEquals(SilverfishEffects.DRAIN, str(lifted, "key", ""));
        var walk = obj(effect(quake, "buff", "slow"), "condition");
        assertEquals("not", str(walk, "type", ""));
        assertEquals(lifted, arr(walk, "children").get(0));
        assertEquals(lifted, obj(effect(quake, "resource", ""), "condition"));
    }

    @Test public void flowerRescueChoosesOneAllyAtLandingAndKeepsSoloFallbackOnTheShield() throws IOException {
        var kit = skills("bee");
        var hop = obj(kit, "wingbeat");
        assertEquals(5, TargetCastRules.landingDistance(hop), 0);
        var rescue = effect(hop, "heal", "");
        var test = obj(rescue, "condition");
        assertEquals("own_area", str(test, "type", ""));
        assertEquals("flower", str(test, "key", ""));
        var field = obj(obj(kit, "flower"), "area");
        Vec3 center = new Vec3(5, 0, 0);
        var landing = TargetCastRules.landingPoint(hop, Vec3.ZERO, new Vec3(7, 0, 0));
        assertFalse(PlanarGeometry.inside(field, center, center, new Vec3(1, 0, 0), Vec3.ZERO, 0));
        assertTrue(PlanarGeometry.inside(field, center, center, new Vec3(1, 0, 0), landing, 0));
        for (var recipient : List.of(rescue, effect(hop, "shield", ""), effect(hop, "buff", "haste"))) {
            assertFalse(bool(recipient, "firstPulse", false));
            assertTrue(bool(recipient, "useCenter", false));
            assertEquals("lowest_health", str(recipient, "allyOrder", ""));
            assertEquals(1, integer(recipient, "allyCount", 0));
            assertEquals(num(obj(hop, "area"), "radius", 0), num(recipient, "allyRadius", 0), 0);
            assertEquals("shield".equals(str(recipient, "type", "")), recipient.has("soloShieldScale"));
        }
        var sting = obj(kit, "sting");
        assertNull(FrameProfile.of(sting));
        assertEquals(5, SkillPresentation.castWindup(sting));
        assertEquals(18, SkillPresentation.duration("bee", "sting", sting));
    }

    @Test public void miteAmbushNeedsItsOwnMarkOrAWallNearTheVictim() throws IOException {
        var kit = skills("endermite");
        var ambush = obj(kit, "passive");
        assertFalse(ambush.has("attackEvery"));
        assertEquals(3.5, SkillValues.cooldownSeconds(ambush, 1), 0);
        var guard = obj(ambush, "condition");
        assertEquals("any", str(guard, "type", ""));
        var mark = arr(guard, "children").get(0).getAsJsonObject();
        assertEquals("owned_buff", str(mark, "type", ""));
        assertEquals("target", str(mark, "subject", ""));
        assertTrue(bool(effect(obj(kit, "e"), "buff", str(mark, "key", "")), "requireHit", false));
        var wall = arr(guard, "children").get(1).getAsJsonObject();
        assertEquals("target", str(wall, "subject", ""));
        assertEquals("solid_wall_nearby", str(wall, "type", ""));
        assertEquals(.8, num(wall, "value", 0), 0);
    }

    @Test public void vexReleasesThePhaseOnceForTheConeAndGainsAttackSpeedOnlyOnContact() throws IOException {
        var kit = skills("vex");
        var phase = obj(kit, "w");
        var cut = obj(kit, "e");
        assertEquals("ethereal", str(cut, "consumeBuff", ""));
        var window = integer(effect(phase, "buff", "ethereal"), "duration", 0) * 50;
        assertTrue(window > FrameProfile.of(phase).activeMs() + FrameProfile.of(phase).logicRecoveryMs()
                + FrameProfile.of(cut).windupMs());
        var bonus = effect(cut, "damage", "magic");
        var haste = effect(cut, "buff", "attack_haste");
        var spent = obj(bonus, "condition");
        assertEquals("consumed_buff", str(spent, "type", ""));
        assertEquals(str(cut, "consumeBuff", ""), str(spent, "key", ""));
        assertEquals(spent, obj(haste, "condition"));
        onlyAfterDamage(haste);
        assertFalse(bool(bonus, "onceAcrossTargets", false));
    }
}
