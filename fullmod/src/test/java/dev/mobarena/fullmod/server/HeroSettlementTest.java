package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.ArenaCatalog;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static dev.mobarena.fullmod.server.ArenaServer.DamagePath;
import static dev.mobarena.fullmod.server.ArenaShields.Type;
import static org.junit.Assert.*;

public final class HeroSettlementTest {
    private static JsonObject skill(String hero, String id) {
        return ArenaCatalog.snapshot().skill(hero, id);
    }
    private static JsonObject effect(String hero, String id, int index) {
        return arr(skill(hero, id), "effects").get(index).getAsJsonObject();
    }

    @Test public void ridersKeepTheirSourceWithoutOpeningAnotherAttackOrSiegeChain() {
        var path = DamagePath.RIDER;
        assertFalse(path.triggersBasic());
        assertFalse(path.canSiege(null, "physical", false));
        assertFalse(DamagePath.directImpact(false, path.secondary(false), false));
        assertFalse(new GearHit(null, null, "magic", "belly", false, false, false, false, path.secondary(false)).spell());
        assertTrue(DamagePath.directImpact(false, DamagePath.SPELL.secondary(false), false));
        assertTrue(DamagePath.WEAPON.canSiege(null, "physical", false));
    }

    @Test public void oneHitParryIsReservedBeforeGearWithoutSpendingOrMisclassifyingCapacity() {
        var guard = new ArenaShields.Layer(null, "s", "", "g", "skeleton", "shove", "w",
                Type.DAMAGE_BLOCK, 0, 18, 0, 1, 0, false);
        var hp = new ArenaShields.Layer(null, "s", "", "g", "slime", "body_slam", "w",
                Type.UNIVERSAL, 200, 55, 0, -1, 0, false);
        var shields = List.of(hp, guard);
        try (var first = ArenaShields.reserveBlock(null, 120, "physical", false, true, null, shields)) {
            assertTrue(first.blocked());
            assertEquals(0, first.remaining(), 0);
            assertEquals(0, hp.reserved, 0);
            assertNull(ArenaShields.reserveBlock(null, 120, "physical", false, true, null, shields));
            try (var second = ArenaShields.reserve(null, 120, "physical", false, true, null, shields)) {
                assertFalse(second.blocked());
                assertEquals(120, second.absorbed(), 0);
            }
        }
        assertEquals(0, guard.reservedCharges);
        assertEquals(0, hp.reserved, 0);
    }

    @Test public void aBiteCannotRaiseAndRecastCannotReplayTheBite() {
        var original = skill("zombie", "lunge");
        var first = original.deepCopy();
        var second = original.deepCopy();
        assertFalse(SkillLifecycle.prepareBite(first, false));
        assertTrue(SkillLifecycle.prepareBite(second, true));
        assertTrue(first.has("area"));
        assertFalse(second.has("area"));
        assertEquals(List.of("break_wall", "corpse_infect", "buff"), arr(first, "effects").asList()
                .stream().map(row -> str(row.getAsJsonObject(), "type", "")).toList());
        assertEquals(1, arr(second, "effects").size());
        assertTrue(EngineV2Mechanics.ownsCast(second));
        assertEquals("zombie_grave_raise", str(arr(second, "effects").get(0).getAsJsonObject(), "type", ""));
        assertEquals(4, arr(original, "effects").size());
        var life = new SkillLifecycle();
        life.accepted("lunge", first, 100, false);
        assertTrue(life.recast("lunge", 101));
        life.accepted("lunge", second, 102, false);
        assertFalse(life.recast("lunge", 103));
    }

    @Test public void healingAndBodySlamShieldRequireOneRealHeroContact() {
        for (var e : List.of(effect("vindicator", "q", 2), effect("slime", "body_slam", 2),
                effect("wither_skeleton", "edge", 2))) {
            assertTrue(bool(e, "requireHeroHit", false));
            assertFalse(ArenaSkills.EffectTarget.eligible(e, true, false));
            assertTrue(ArenaSkills.EffectTarget.eligible(e, false, true));
            assertTrue(bool(e, "oncePerCast", false));
        }
        for (var e : List.of(effect("stray", "icicle_hail", 1), effect("stray", "icicle_hail", 2),
                effect("creeper", "phosphor_reap", 1), effect("creeper", "phosphor_reap", 2),
                effect("slime", "body_slam", 1))) assertTrue(bool(e, "requireHit", false));
    }

    @Test public void onlyDuelMustSnapshotAnExistingOwnedMarkBeforeItsOpeningHit() {
        var execute = effect("wither_skeleton", "sentence", 1);
        assertTrue(ArenaSkills.EffectTarget.impactMark(execute));
        assertEquals("wither", str(obj(execute, "condition"), "key", ""));
        assertFalse(ArenaSkills.EffectTarget.impactMark(effect("killer_rabbit", "grove", 1)));
    }

    @Test public void chargeKeepsTheFearButOnlyNewVictimsTakeTerminalDamage() {
        UUID first = UUID.randomUUID(), second = UUID.randomUUID();
        var hits = Set.of(first);
        assertFalse(ArenaSkills.EffectTarget.routeHit("skeleton_horse_rider", "sentence", false, hits, first));
        assertTrue(ArenaSkills.EffectTarget.routeHit("skeleton_horse_rider", "sentence", true, hits, first));
        assertFalse(ArenaSkills.EffectTarget.routeHit("skeleton_horse_rider", "sentence", true, hits, second));
        assertFalse(ArenaSkills.EffectTarget.routeHit("wither_skeleton", "sentence", true, hits, first));
        assertTrue(bool(effect("skeleton_horse_rider", "sentence", 3), "requireHit", false));
    }

    @Test public void rabbitVitalRefundsOneOnlyAndOnlyGroveKillsCanRefillAll() {
        var kill = skill("killer_rabbit", "belly");
        assertEquals("grove", str(kill, "triggerSource", ""));
        assertEquals(1, arr(kill, "effects").size());
        assertTrue(bool(effect("killer_rabbit", "belly", 0), "refillAll", false));
        var q = skill("killer_rabbit", "roll");
        var life = new SkillLifecycle();
        for (int i = 0; i < 3; i++) life.accepted("roll", q, i, false);
        assertTrue(life.refillCharge("roll", 4));
        assertEquals(1, life.charges("roll", q, 4));
        assertTrue(life.refillAllCharges("roll", 5));
        assertEquals(3, life.charges("roll", q, 5));
        assertFalse(life.refillAllCharges("roll", 5));
    }
}
