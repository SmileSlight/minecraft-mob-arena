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
        var tether = effect(web, "buff", "tether");
        assertTrue(bool(tether, "requireHit", false));
        assertEquals(12, integer(tether, "duration", 0));
        assertEquals(4.75, num(obj(web, "area"), "radius", 0), 0);
        assertEquals(5.6, TargetCastRules.landingDistance(obj(kit, "pounce")), .001);
    }

    @Test public void doubleBiteAppliesPoisonBeforeCheckingTheThirdAndFourthStacks() throws IOException {
        var kit = skills("cave_spider");
        var bite = obj(kit, "pinch");
        assertEquals(2, integer(obj(bite, "recast"), "count", 0));
        assertEquals(60, integer(obj(bite, "recast"), "windowTicks", 0));
        var steps = arr(bite, "effects").asList();
        var poison = effect(bite, "buff", "poison");
        assertEquals(1, integer(poison, "stacks", 0));
        assertTrue(bool(poison, "requireHit", false));
        assertTrue(steps.indexOf(poison) > steps.indexOf(effect(bite, "damage", "magic")));
        for (String key : List.of("stun", "break_passive")) {
            var control = effect(bite, "buff", key);
            assertTrue(steps.indexOf(control) > steps.indexOf(poison));
            assertTrue(bool(control, "requireHit", false));
            var gate = obj(control, "condition");
            assertEquals("buff", str(gate, "type", ""));
            assertEquals("target", str(gate, "subject", ""));
            assertEquals("poison", str(gate, "key", ""));
            assertEquals(key.equals("stun") ? 3 : 4, integer(gate, "value", 0));
            assertEquals(key.equals("stun") ? 13 : 45, integer(control, "duration", 0));
        }
        var stride = obj(kit, "burrow");
        assertEquals(50, integer(effect(stride, "buff", V9RoleCRuntime.FANG), "duration", 0));
        assertEquals(36, integer(effect(stride, "buff", "void_phase_v18"), "duration", 0));
        assertEquals(24, integer(effect(stride, "buff", "camouflage"), "duration", 0));
    }

    @Test public void swarmChasesEvenOnTapAndExistingDrainEnablesTheLaunch() throws IOException {
        var kit = skills("silverfish");
        var haste = effect(obj(kit, "gnaw"), "summon_buff", "haste");
        assertFalse(haste.has("condition"));
        assertEquals("self", str(haste, "target", ""));
        assertTrue(bool(haste, "oncePerCast", false));
        assertTrue(ArenaSkills.EffectTarget.eligible(haste, true, false));
        assertEquals(.4, num(haste, "amount", 0), 0);
        assertEquals(50, integer(haste, "duration", 0));
        var quake = obj(kit, "masonry");
        var launch = effect(quake, "buff", "airborne");
        var lifted = obj(launch, "condition");
        assertEquals("buff", str(lifted, "type", ""));
        assertEquals("target", str(lifted, "subject", ""));
        assertEquals(SilverfishEffects.DRAIN, str(lifted, "key", ""));
        assertTrue(bool(launch, "requireHit", false));
        var refund = effect(quake, "resource", "");
        assertFalse(refund.has("condition"));
        assertEquals(16, integer(refund, "amount", 0));
        onlyAfterDamage(refund);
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
        var timing = FrameProfile.of(sting);
        assertNotNull(timing);
        assertEquals(250, timing.windupMs());
        assertEquals(150, timing.activeMs());
        assertEquals(180, timing.logicRecoveryMs());
        assertEquals(520, timing.animRecoveryMs());
        var workers = effect(sting, "summon", "minecraft:bee");
        assertTrue(bool(workers, "oncePerCast", false));
        assertEquals(3, integer(workers, "count", 0));
        assertEquals(110, integer(workers, "duration", 0));
        assertEquals(5, SkillPresentation.castWindup(sting));
        assertEquals(18, SkillPresentation.duration("bee", "sting", sting));
    }

    @Test public void miteAmbushNeedsDuelistFocusOrAWallNearTheVictim() throws IOException {
        var kit = skills("endermite");
        var ambush = obj(kit, "passive");
        assertFalse(ambush.has("attackEvery"));
        assertEquals(3.5, SkillValues.cooldownSeconds(ambush, 1), 0);
        var guard = obj(ambush, "condition");
        assertEquals("any", str(guard, "type", ""));
        var mark = arr(guard, "children").get(0).getAsJsonObject();
        assertEquals("buff", str(mark, "type", ""));
        assertEquals("duelist_focus_v18", str(mark, "key", ""));
        assertEquals("target", str(mark, "subject", ""));
        assertTrue(bool(effect(obj(kit, "e"), "buff", str(mark, "key", "")), "requireHit", false));
        var wall = arr(guard, "children").get(1).getAsJsonObject();
        assertEquals("target", str(wall, "subject", ""));
        assertEquals("solid_wall_nearby", str(wall, "type", ""));
        assertEquals(.8, num(wall, "value", 0), 0);
    }

    @Test public void vexReleasesThePhaseOnceForTheDiagonalCrossAndGainsAttackSpeedOnlyOnContact() throws IOException {
        var kit = skills("vex");
        var phase = obj(kit, "w");
        var cut = obj(kit, "e");
        assertEquals("ethereal", str(cut, "consumeBuff", ""));
        var window = integer(effect(phase, "buff", "ethereal"), "duration", 0) * 50;
        assertTrue(window > FrameProfile.of(phase).activeMs() + FrameProfile.of(phase).logicRecoveryMs()
                + FrameProfile.of(cut).windupMs());
        var area = obj(cut, "area");
        assertEquals("cross", str(area, "shape", ""));
        assertTrue(bool(area, "diagonalCross", false));
        var base = effect(cut, "damage", "magic");
        assertFalse(base.has("condition"));
        assertEquals(164, SkillValues.baseMagnitude(new JsonObject(), "vex", "e", base, 5), 0);
        var bonus = arr(cut, "effects").get(1).getAsJsonObject();
        assertEquals("damage", str(bonus, "type", ""));
        assertEquals("magic", str(bonus, "key", ""));
        assertEquals(106, SkillValues.baseMagnitude(new JsonObject(), "vex", "e", bonus, 5), 0);
        assertEquals(.4, num(bonus, "apRatio", 0), 0);
        var haste = effect(cut, "buff", "attack_haste");
        var spent = obj(bonus, "condition");
        assertEquals("consumed_buff", str(spent, "type", ""));
        assertEquals(str(cut, "consumeBuff", ""), str(spent, "key", ""));
        assertEquals(spent, obj(haste, "condition"));
        onlyAfterDamage(haste);
        assertFalse(bool(bonus, "onceAcrossTargets", false));
    }
}
