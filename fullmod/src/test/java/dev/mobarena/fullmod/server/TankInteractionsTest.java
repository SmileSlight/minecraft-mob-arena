package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.SkillPresentation;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class TankInteractionsTest {
    private JsonObject skills(String hero) throws IOException {
        try (var data = getClass().getResourceAsStream("/data/mobarena/mobarena/professions/" + hero + ".json")) {
            assertNotNull(hero, data);
            return obj(JsonParser.parseReader(new InputStreamReader(data, StandardCharsets.UTF_8)).getAsJsonObject(), "skills");
        }
    }

    private static JsonObject effect(JsonObject skill, String type) {
        return arr(skill, "effects").asList().stream().map(e -> e.getAsJsonObject())
                .filter(row -> type.equals(str(row, "type", ""))).findFirst().orElseThrow();
    }

    @Test public void bothGelsRewardRecoveryAndPenalizeOneCrusher() throws IOException {
        var slime = skills("slime");
        assertEquals(7, integer(obj(slime, "molt"), "cooldown", 0));
        for (String id : List.of("molt", "body_slam")) {
            var drop = effect(obj(slime, id), "object");
            assertEquals("blob", str(drop, "key", ""));
            assertEquals(.025, num(obj(drop, "scaling"), "ownerMaxHealth", 0), 1e-8);
            var options = obj(drop, "object");
            assertEquals(.2, num(options, "enemySlow", 0), 1e-8);
            assertEquals(20, integer(options, "enemySlowTicks", 0));
            var haste = arr(options, "pickupStatuses").get(0).getAsJsonObject();
            assertEquals("haste", str(haste, "key", ""));
            assertEquals(.18, num(haste, "strength", 0), 1e-8);
            assertEquals(30, integer(haste, "duration", 0));
        }
    }

    @Test public void springboardShieldsOneAllyButHalvesEnemyTravel() throws IOException {
        var skill = obj(skills("slime"), "springboard");
        var pad = obj(effect(skill, "object"), "object");
        assertEquals(4.2, ArenaObjects.padDistance(pad, false), 1e-8);
        assertEquals(2.1, ArenaObjects.padDistance(pad, true), 1e-8);
        assertEquals(.25, num(pad, "enemySlow", 0), 1e-8);
        assertEquals(20, integer(pad, "enemySlowTicks", 0));
        assertEquals(100, integer(pad, "duration", 0));
        var shield = effect(skill, "shield");
        assertTrue(bool(shield, "useCenter", false));
        assertEquals(1, integer(shield, "allyCount", 0));
        assertEquals(2.5, num(shield, "allyRadius", 0), 1e-8);
        assertNotEquals("nearest", str(shield, "allyOrder", ""));
    }

    @Test public void slimeFragmentsUseFortyPercentAtEveryRankAndOnlyOneRepeatBonus() throws IOException {
        var slime = skills("slime");
        var primary = obj(slime, "quiver");
        var split = obj(obj(primary, "v9"), "splitSlam");
        var damage = effect(primary, "damage");
        var fragment = effect(obj(slime, "quiver_fragment"), "damage");
        for (String coefficient : List.of("amount", "perRank", "apRatio")) {
            assertEquals(num(damage, coefficient, 0) * .4, num(fragment, coefficient, -1), 1e-8);
        }
        var timeline = new V9RoleBRuntime.SplitTimeline(Vec3.ZERO, new Vec3(1, 0, 0), split, 0);
        var target = new UUID(0, 1);
        assertEquals(5, timeline.flightPlans().size());
        assertFalse(timeline.damageSucceeded(0, target));
        assertFalse(timeline.damageSucceeded(0, target));
        assertTrue(timeline.damageSucceeded(1, target));
        for (int i = 1; i <= 5; ++i) assertFalse(timeline.damageSucceeded(i, target));
        assertEquals(.35, num(obj(split, "repeatDebuff"), "amount", 0), 1e-8);
        assertEquals(30, integer(obj(split, "repeatDebuff"), "duration", 0));
    }

    @Test public void pincerNeedsTwoSuccessfulHitsOnTheSameUnitInEitherOrder() {
        var hits = new V8RoleERuntime.PincerHits();
        UUID first = new UUID(0, 1), second = new UUID(0, 2), blocked = new UUID(0, 3);
        assertFalse(hits.playerHit(first));
        assertTrue(hits.tryCompanion(second));
        assertFalse(hits.companionHit(second));
        assertTrue(hits.tryCompanion(first));
        assertTrue(hits.companionHit(first));
        assertTrue(hits.playerHit(second));
        assertFalse(hits.companionHit(first));
        assertFalse(hits.playerHit(second));
        assertTrue(hits.tryCompanion(blocked));
        assertFalse(hits.tryCompanion(blocked));
        assertFalse(hits.playerHit(blocked));
    }

    @Test public void ravagerSingleContactOnlySlowsAndPincerUpgradesControl() throws IOException {
        var watch = obj(skills("ravager"), "watch");
        var single = effect(watch, "buff");
        assertEquals("slow", str(single, "key", ""));
        assertTrue(bool(single, "requireHit", false));
        assertEquals(.25, num(single, "amount", 0), 1e-8);
        assertEquals(30, integer(single, "duration", 0));
        var both = obj(watch, "pincer");
        assertEquals(12, integer(both, "armorBreak", 0));
        assertEquals(.3, num(both, "slow", 0), 1e-8);
        assertEquals(40, integer(both, "duration", 0));
    }

    @Test public void ravagerChargeAcceleratesToItsRealRangeAndCapsBonus() throws IOException {
        var charge = obj(skills("ravager"), "repair");
        double length = num(obj(charge, "area"), "length", 0);
        int duration = FrameProfile.of(charge).activeEngineTicks();
        double position = 0, previousStep = 0;
        for (int tick = EngineClock.scale(); tick <= duration; tick += EngineClock.scale()) {
            double next = V8RoleERuntime.chargeDistance(length, tick / (double)duration);
            assertTrue(next - position > previousStep);
            previousStep = next - position;
            position = next;
        }
        assertEquals(6.5, position, 1e-8);
        assertEquals(1, V8RoleERuntime.chargeDamageMultiplier(0, 0), 1e-8);
        assertEquals(1.2, V8RoleERuntime.chargeDamageMultiplier(1, 0), 1e-8);
        assertEquals(1.4, V8RoleERuntime.chargeDamageMultiplier(1, 100), 1e-8);
        assertEquals(15, integer(charge, "wallStunTicks", 0));
    }

    @Test public void ironGolemUsesOneWindupAndFourLockedStrikes() throws IOException {
        var iron = skills("iron_golem");
        var punch = obj(iron, "uppercut");
        assertEquals(0, SkillPresentation.castWindup(punch));
        assertEquals(6, integer(obj(punch, "area"), "delay", 0));
        assertEquals(3.9, num(obj(obj(iron, "repair"), "area"), "radius", 0), 1e-8);
        var watch = obj(iron, "watch");
        assertEquals(4, SkillPresentation.castWindup(watch));
        assertEquals(200, FrameProfile.of(watch).windupMs());
        var area = obj(watch, "area");
        assertTrue(bool(area, "lockedTargetOnly", false));
        assertEquals(4.5, num(area, "range", 0), 1e-8);
        assertEquals(24, integer(area, "duration", 0));
        assertEquals(6, integer(area, "every", 0));
        var cc = effect(watch, "buff");
        assertEquals("suppression", str(cc, "key", ""));
        assertTrue(bool(cc, "oncePerCast", false));
        assertEquals(24, integer(cc, "duration", 0));
    }
}
