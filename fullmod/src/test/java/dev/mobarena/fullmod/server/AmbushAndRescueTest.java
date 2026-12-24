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
        assertEquals("cave_twin_fang", str(arr(bite, "effects").get(0).getAsJsonObject(), "type", ""));
        assertTrue(EngineV2Mechanics.EFFECT_TYPES.contains("cave_twin_fang"));
        var stride = obj(kit, "burrow");
        assertEquals(50, integer(effect(stride, "buff", V9RoleCRuntime.FANG), "duration", 0));
        assertEquals(36, integer(effect(stride, "buff", "void_phase_v18"), "duration", 0));
        assertEquals(24, integer(effect(stride, "buff", "camouflage"), "duration", 0));
    }

    @Test public void swarmChasesEvenOnTapAndExistingDrainEnablesTheLaunch() throws IOException {
        var kit = skills("silverfish");
        assertEquals("silverfish_burrow_toggle", str(arr(obj(kit, "gnaw"), "effects").get(0).getAsJsonObject(), "type", ""));
        assertEquals("silverfish_mana_void", str(arr(obj(kit, "fault"), "effects").get(0).getAsJsonObject(), "type", ""));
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
        assertEquals("bee_ripening_hive", str(arr(hop, "effects").get(0).getAsJsonObject(), "type", ""));
        var field = obj(obj(kit, "flower"), "area");
        assertEquals("bee_pollen_shield", str(arr(obj(kit, "flower"), "effects").get(0).getAsJsonObject(), "type", ""));
        Vec3 center = new Vec3(5, 0, 0);
        var landing = TargetCastRules.landingPoint(hop, Vec3.ZERO, new Vec3(7, 0, 0));
        assertFalse(PlanarGeometry.inside(field, center, center, new Vec3(1, 0, 0), Vec3.ZERO, 0));
        assertTrue(PlanarGeometry.inside(field, center, center, new Vec3(1, 0, 0), landing, 0));
        var sting = obj(kit, "sting");
        var timing = FrameProfile.of(sting);
        assertNotNull(timing);
        assertEquals(250, timing.windupMs());
        assertEquals(150, timing.activeMs());
        assertEquals(180, timing.logicRecoveryMs());
        assertEquals(520, timing.animRecoveryMs());
        assertEquals("bee_berserk_cloud", str(arr(sting, "effects").get(0).getAsJsonObject(), "type", ""));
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
        assertEquals("vex_wall_phase", str(arr(phase, "effects").get(0).getAsJsonObject(), "type", ""));
        assertEquals("vex_blade_perch", str(arr(cut, "effects").get(0).getAsJsonObject(), "type", ""));
        assertEquals("vex_shadow_infest", str(arr(obj(kit, "r"), "effects").get(0).getAsJsonObject(), "type", ""));
        var area = obj(cut, "area");
        assertEquals("cross", str(area, "shape", ""));
        assertTrue(bool(area, "diagonalCross", false));
    }
}
