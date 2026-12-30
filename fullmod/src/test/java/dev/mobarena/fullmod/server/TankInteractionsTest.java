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

    @Test public void slimeGelRewardsRecoveryAndSlamShieldsOnlyOnHit() throws IOException {
        var slime = skills("slime");
        assertEquals(7, integer(obj(slime, "molt"), "cooldown", 0));
        var drop = effect(obj(slime, "molt"), "object");
        assertEquals("blob", str(drop, "key", ""));
        assertEquals(.025, num(obj(drop, "scaling"), "ownerMaxHealth", 0), 1e-8);
        var options = obj(drop, "object");
        assertEquals(.2, num(options, "enemySlow", 0), 1e-8);
        assertEquals(20, integer(options, "enemySlowTicks", 0));
        var haste = arr(options, "pickupStatuses").get(0).getAsJsonObject();
        assertEquals("haste", str(haste, "key", ""));
        assertEquals(.18, num(haste, "strength", 0), 1e-8);
        assertEquals(30, integer(haste, "duration", 0));
        assertEquals(V9RoleBRuntime.SLIME_BASIC, str(effect(obj(slime, "bank_shot"), "buff"), "key", ""));
        var shield = effect(obj(slime, "body_slam"), "shield");
        assertEquals(105, integer(shield, "amount", 0));
        assertEquals(.05, num(obj(shield, "scaling"), "ownerMaxHealth", 0), 1e-8);
        assertTrue(bool(shield, "requireHit", false));
        assertTrue(bool(shield, "oncePerCast", false));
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

    @Test public void slimeFragmentsHaveSeparateBaseDamageAndOnlyOneRepeatBonus() throws IOException {
        var slime = skills("slime");
        var primary = obj(slime, "quiver");
        var split = obj(obj(primary, "v9"), "splitSlam");
        var damage = effect(primary, "damage");
        var fragment = effect(obj(slime, "quiver_fragment"), "damage");
        assertEquals(135, num(damage, "amount", 0), 1e-8);
        assertEquals(32, num(fragment, "amount", 0), 1e-8);
        for (String coefficient : List.of("perRank", "apRatio")) {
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

    @Test public void ravagerSingleContactKnocksUpAndPincerExtendsKnockupDuration() throws IOException {
        var watch = obj(skills("ravager"), "watch");
        var single = effect(watch, "buff");
        assertEquals("slow", str(single, "key", ""));
        assertTrue(bool(single, "requireHit", false));
        assertEquals(.30, num(single, "amount", 0), 1e-8);
        assertEquals(35, integer(single, "duration", 0));
        var singleAirborne = arr(watch, "effects").asList().stream()
                .map(com.google.gson.JsonElement::getAsJsonObject)
                .filter(e -> "airborne".equals(str(e, "key", "")))
                .findFirst().orElseThrow();
        assertTrue(bool(singleAirborne, "requireHit", false));
        assertEquals(11, integer(singleAirborne, "duration", 0));
        var both = obj(watch, "pincer");
        assertEquals(16, integer(both, "armorBreak", 0));
        assertEquals(.35, num(both, "slow", 0), 1e-8);
        assertEquals(45, integer(both, "duration", 0));
        assertEquals(22, integer(both, "airborneDuration", 0));
        assertTrue(integer(both, "airborneDuration", 0) > integer(singleAirborne, "duration", 0));
    }

    @Test public void ravagerChargeAcceleratesToItsRealRangeAndUsesConfiguredDamage() throws IOException {
        var charge = obj(skills("ravager"), "repair");
        double length = num(obj(charge, "area"), "length", 0);
        int duration = EngineClock.legacyTicksToEngine(integer(obj(charge, "area"), "duration", 0));
        assertEquals(14 * EngineClock.scale(), duration);
        double position = 0, previousStep = 0;
        for (int tick = EngineClock.scale(); tick <= duration; tick += EngineClock.scale()) {
            double next = V8RoleERuntime.chargeDistance(length, tick / (double)duration);
            assertTrue(next - position > previousStep);
            previousStep = next - position;
            position = next;
        }
        assertEquals(6.8, position, 1e-8);
        assertEquals(160, V8RoleERuntime.ravagerDamage(effect(charge,"damage"), 1, 100, 1000), 1e-8);
        assertEquals(264, V8RoleERuntime.ravagerDamage(effect(charge,"damage"), 5, 100, 1000), 1e-8);
        assertEquals(1.4, num(effect(charge,"knockback"),"amount",0),1e-8);
        assertEquals(22, integer(charge, "wallStunTicks", 0));
    }

    @Test public void ironGolemUsesOneTelegraphAndOneLockedStrike() throws IOException {
        var iron = skills("iron_golem");
        var punch = obj(iron, "uppercut");
        assertEquals(0, SkillPresentation.castWindup(punch));
        assertEquals(7, integer(obj(punch, "area"), "delay", 0));
        assertEquals("golem_shoulder_charge", str(effect(obj(iron, "repair"), "golem_shoulder_charge"), "type", ""));
        var watch = obj(iron, "watch");
        assertEquals(3, SkillPresentation.castWindup(watch));
        assertEquals(150, FrameProfile.of(watch).windupMs());
        var area = obj(watch, "area");
        assertNotEquals("lock", str(area, "anchor", ""));
        assertEquals(22.0, num(area, "range", 0), 1e-8);
        assertEquals("golem_hero_drop", str(effect(watch, "golem_hero_drop"), "type", ""));
        assertEquals(22.0, num(effect(watch, "golem_hero_drop"), "radius", 0), 1e-8);
    }
}
