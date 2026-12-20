package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.TargetCastRules;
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

public final class ElasticPlaystyleTest {
    private static final Vec3 FORWARD = new Vec3(0, 0, 1);

    private static JsonObject skills(String hero) throws IOException {
        try (var in = ElasticPlaystyleTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/professions/" + hero + ".json")) {
            assertNotNull(hero, in);
            return obj(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject(), "skills");
        }
    }

    private static JsonObject effect(JsonObject s, String type) {
        return arr(s, "effects").asList().stream().map(item -> item.getAsJsonObject())
                .filter(e -> type.equals(str(e, "type", ""))).findFirst().orElseThrow();
    }

    private static JsonObject guard(JsonObject e, String type) {
        var gate = obj(e, "condition");
        if (type.equals(str(gate, "type", ""))) return gate;
        assertEquals("all", str(gate, "type", ""));
        return arr(gate, "children").asList().stream().map(item -> item.getAsJsonObject())
                .filter(child -> type.equals(str(child, "type", ""))).findFirst().orElseThrow();
    }

    private static void singleReward(JsonObject effect) {
        // A scan can find the caster first. A later hit must still qualify exactly once.
        assertEquals("self", str(effect, "target", ""));
        assertFalse(ArenaSkills.EffectTarget.eligible(effect, true, false));
        assertTrue(ArenaSkills.EffectTarget.eligible(effect, false, true));
        assertTrue(bool(effect, "oncePerCast", false));
        var owner = new UUID(1, 0);
        // ArenaSkills resolves a self effect's recipient to the owner even on hostile contact.
        var key = ArenaSkills.EffectTarget.once(effect, 3, owner, owner);
        assertEquals(owner, key.target());
        assertNotEquals(key, ArenaSkills.EffectTarget.once(effect, 4, owner, owner));
    }

    private static void ownsMark(JsonObject effect, String key) {
        var gate = guard(effect, "owned_buff");
        assertEquals("target", str(gate, "subject", ""));
        assertEquals(key, str(gate, "key", ""));
    }

    @Test public void kickSpendsOnlyTheCastersMarkAfterDamage() throws IOException {
        var rabbit = skills("killer_rabbit");
        var spend = effect(obj(rabbit, "sneeze"), "remove_buff");
        assertTrue(bool(spend, "requireHit", false));
        assertTrue(ArenaSkills.EffectTarget.spendsOwnMark(spend));
        var unrelated = spend.deepCopy();
        unrelated.addProperty("key", "slow");
        assertFalse(ArenaSkills.EffectTarget.spendsOwnMark(unrelated));
        var ally = new Object();
        var first = new ArenaStatuses.SourceStacks<>(ally, .1, 1, "", 30);
        var layers = new java.util.ArrayList<>(List.of(first));
        assertTrue(ArenaStatuses.reserveSingle(layers, str(spend, "key", ""), new Object(), .2, 50));
        assertTrue(layers.contains(first));
        assertFalse(ArenaSkills.EffectTarget.spendsOwnMark(effect(obj(skills("panda"), "tai_chi_strike"), "remove_buff")));
        var cut = obj(rabbit, "nap");
        assertTrue(arr(cut, "effects").asList().stream().noneMatch(e ->
                str(e.getAsJsonObject(), "type", "").equals("remove_buff")));
        var bonus = arr(cut, "effects").get(1).getAsJsonObject();
        assertEquals("true", str(bonus, "key", ""));
        ownsMark(bonus, "killer_rabbit_laceration_v6");
        var heal = effect(cut, "heal");
        singleReward(heal);
        assertTrue(ArenaSkills.EffectTarget.impactMark(heal));
        assertEquals(bonus.get("condition"), heal.get("condition"));
    }

    @Test public void blastJumpAndStickyTntStartEvenWithoutEnemyContact() throws IOException {
        var s = skills("creeper");
        for (String id : List.of("spark", "leap")) {
            var skill = obj(s, id);
            var action = effect(skill, id.equals("spark") ? "sticky_tnt_toss" : "blast_jump_charge");
            assertTrue(TargetCastRules.groundPoint(skill));
            assertEquals(id.equals("leap"), TargetCastRules.groundVault(skill));
            assertFalse(TargetCastRules.heldCharge(skill));
            assertTrue(TargetCastRules.canReleasePreview(skill, false));
            assertEquals("self", str(action, "target", ""));
            assertTrue(ArenaSkills.EffectTarget.eligible(action, true, false));
            assertFalse(ArenaSkills.EffectTarget.eligible(action, false, true));
            assertFalse(action.has("condition"));
        }
    }

    @Test public void creeperBotsDistinguishBlastJumpFromStickyThrowRange() throws IOException {
        var s = skills("creeper");
        double toss = num(effect(obj(s, "spark"), "sticky_tnt_toss"), "length", 0);
        double jump = num(effect(obj(s, "leap"), "blast_jump_charge"), "length", 0);
        assertEquals(7.8, toss, .001);
        assertEquals(5.4, jump, .001);
        assertEquals(toss, MatchBotCombat.reach(obj(s, "spark"), 2.35), .001);
        assertEquals(jump, MatchBotCombat.reach(obj(s, "leap"), 2.35), .001);
        assertTrue(MatchBotCombat.creeperPriority("creeper/spark", toss, false, 0) > 0);
        assertEquals(0, MatchBotCombat.creeperPriority("creeper/spark", toss + .01, false, 0));
        assertEquals(0, MatchBotCombat.creeperPriority("creeper/leap", 2.9, false, 0));
        assertTrue(MatchBotCombat.creeperPriority("creeper/leap", jump, false, 0) > 0);
        assertEquals(0, MatchBotCombat.creeperPriority("creeper/leap", toss + .01, false, 0));
    }

    @Test public void thunderBotsMarkFirstAndThenPreferOverloadingTheSameEnemy() throws IOException {
        var q = obj(skills("charged_creeper"), "spark");
        assertFalse(TargetCastRules.heldCharge(q));
        assertTrue(TargetCastRules.directionalCursor(q));
        double range = num(effect(q, "ball_lightning_arc"), "length", 0);
        assertEquals(8.2, range, .001);
        assertEquals(range, MatchBotCombat.reach(q, 2.25), .001);
        int dash = MatchBotCombat.creeperPriority("charged_creeper/leap", 5.6, false, 0);
        int fresh = MatchBotCombat.creeperPriority("charged_creeper/spark", 5.6, false, 0);
        int charged = MatchBotCombat.creeperPriority("charged_creeper/spark", 5.6, true, 0);
        assertTrue(charged > dash && dash > fresh && fresh > 0);
        assertEquals(0, MatchBotCombat.creeperPriority("charged_creeper/leap", 5.61, false, 0));
        assertEquals(0, MatchBotCombat.creeperPriority("charged_creeper/leap", 5.6, true, 0));
        assertEquals(charged, MatchBotCombat.creeperPriority("charged_creeper/spark", range, true, 0));
        assertEquals(0, MatchBotCombat.creeperPriority("charged_creeper/spark", range + .01, true, 0));
    }

    @Test public void lightningDashPaintsAllContactsButAwardsOnlyOneRecharge() throws IOException {
        var dash = obj(skills("charged_creeper"), "leap");
        var path = obj(dash, "area");
        assertEquals("once", str(path, "hit", ""));
        assertEquals("line", str(path, "shape", ""));
        assertEquals(5.6, num(path, "length", 0), .001);
        var travel = obj(dash, "travel");
        assertEquals(num(path, "length", 0), num(travel, "distance", 0), .001);
        assertEquals(integer(travel, "ticks", 0), integer(path, "duration", 0) - integer(path, "delay", 0));
        double radius = num(path, "radius", 0);
        assertEquals(.925, radius, .001);
        assertEquals(radius * 2, num(path, "width", 0), .001);
        for (double body : new double[] {0, .65}) {
            double edge = radius + body;
            assertTrue(PlanarGeometry.inside(path, Vec3.ZERO, Vec3.ZERO, FORWARD, new Vec3(edge, 0, 4), body));
            assertFalse(PlanarGeometry.inside(path, Vec3.ZERO, Vec3.ZERO, FORWARD, new Vec3(edge + .01, 0, 4), body));
        }
        var mark = effect(dash, "buff");
        assertEquals("charged_static_v6", str(mark, "key", ""));
        assertEquals("enemy", str(mark, "target", ""));
        assertTrue(bool(mark, "requireHit", false));
        assertFalse(bool(mark, "onceAcrossTargets", false));
        assertEquals(.12, num(mark, "amount", 0), .001);
        assertEquals(80, integer(mark, "duration", 0));
        var energy = effect(dash, "resource");
        singleReward(energy);
        assertEquals(30, integer(energy, "amount", 0));
    }

    @Test public void onlyRecoveredBlobsGrantTheShortPalmAndCannotShortenAnActivePalm() throws IOException {
        var s = skills("slime");
        var palm = effect(obj(s, "bank_shot"), "buff");
        assertEquals(V9RoleBRuntime.SLIME_BASIC, str(palm, "key", ""));
        assertEquals(2, SkillLifecycle.maxCharges(obj(s, "bank_shot"), 1));
        assertEquals(7.5, num(obj(obj(s, "bank_shot"), "charges"), "rechargeSeconds", 0), 0);
        var slam = obj(s, "body_slam");
        singleReward(effect(slam, "shield"));
        assertTrue(arr(slam, "effects").asList().stream().noneMatch(e ->
                str(e.getAsJsonObject(), "type", "").equals("object")));
        var blob = obj(effect(obj(s, "molt"), "object"), "object");
        assertTrue(num(blob, "scatter", 0) > 1);
        var bonus = arr(blob, "pickupStatuses").get(1).getAsJsonObject();
        assertEquals(V9RoleBRuntime.SLIME_BASIC, str(bonus, "key", ""));
        assertEquals(30, integer(bonus, "duration", 0));
        var owner = new Object();
        var layers = new java.util.ArrayList<ArenaStatuses.SourceStacks<Object>>();
        layers.add(new ArenaStatuses.SourceStacks<>(owner, num(palm, "amount", 0), 1, "", integer(palm, "duration", 0)));
        assertFalse(ArenaStatuses.reserveSingle(layers, V9RoleBRuntime.SLIME_BASIC, owner,
                num(bonus, "strength", 0), 1 + integer(bonus, "duration", 0)));
        assertTrue(ArenaStatuses.reserveSingle(layers, V9RoleBRuntime.SLIME_BASIC, owner,
                num(bonus, "strength", 0), integer(palm, "duration", 0) + 1));
        assertFalse(obj(effect(obj(s, "springboard"), "object"), "object").has("pickupStatuses"));
    }

    @Test public void magmaHasThreeLandingsInsideOneWindowAndSharesTheImpactPassive() throws IOException {
        var s = skills("magma_cube");
        var smash = obj(s, "splash");
        var jump = obj(s, "spring");
        assertEquals("hearth", str(smash, "linkedPassive", ""));
        assertEquals(jump.get("linkedPassive"), smash.get("linkedPassive"));
        assertEquals(obj(jump, "area").get("radius"), obj(obj(s, "hearth"), "area").get("radius"));
        assertFalse(arr(smash, "effects").asList().stream().anyMatch(e ->
                str(e.getAsJsonObject(), "type", "").equals("cooldown")));
        var pool = new SkillLifecycle();
        long start = 111, end = start + EngineClock.legacyTicksToEngine(70);
        pool.accepted("spring", jump, start, false);
        assertEquals(2, pool.recastState("spring", start).remaining());
        assertEquals(18, SkillLifecycle.cost(jump, "cost", false), 0);
        assertEquals(0, SkillLifecycle.cost(jump, "cost", true), 0);
        long next = start + EngineClock.legacyTicksToEngine(20);
        pool.accepted("spring", jump, next, false);
        assertEquals(1, pool.recastState("spring", next).remaining());
        assertEquals(end, pool.recastState("spring", next).until());
        assertFalse(pool.recast("spring", end));
        pool.accepted("spring", jump, end - 1, false);
        assertFalse(pool.recast("spring", end - 1));
    }

    @Test public void pandaGritPunchDoesNotConsumeTheBasicAttackChiStacks() throws IOException {
        var s = skills("panda");
        var punch = obj(s, "sneeze");
        var release = effect(punch, "damage_store_release");
        assertTrue(V19SignatureMechanics.EFFECT_TYPES.contains("damage_store_release"));
        assertEquals(1, arr(punch, "effects").size());
        assertEquals("self", str(release, "target", ""));
        assertFalse(release.has("condition"));
        assertTrue(ArenaSkills.EffectTarget.eligible(release, true, false));
        assertEquals(320, FrameProfile.of(punch).windupMs());
        assertEquals(4.8, num(release, "length", 0), .001);
        assertEquals(2.8, num(release, "width", 0), .001);
        assertEquals(60, integer(release, "duration", 0));
        assertEquals(242, num(release, "amount", 0) + 4 * num(release, "perRank", 0)
                + 100 * num(release, "adRatio", 0), .001);
        var basic = obj(s, "tai_chi_strike");
        var condition = obj(basic, "condition");
        assertEquals(3, integer(condition, "value", 0));
        assertEquals("panda_tai_chi_v6", str(condition, "key", ""));
        assertEquals(condition.get("key"), effect(basic, "remove_buff").get("key"));
    }

    @Test public void pandaGritCapsAtThirtyFivePercentAndExpiresAfterSixQuietSeconds() {
        var pool = new V19SignatureMechanics.GritPool();
        long first = 1632, lifetime = EngineClock.secondsToTicks(6);
        pool.receive(200, 1000, first);
        assertEquals(96, pool.stored, .001);
        long last = first + lifetime - 1;
        pool.receive(600, 1000, last);
        assertEquals(350, pool.stored, .001);
        for (int rank = 1; rank <= 5; rank++) {
            assertEquals(50 + 15 * (rank - 1), V19SignatureMechanics.gritShield(rank, 0), .001);
            assertEquals(400 + 15 * (rank - 1), V19SignatureMechanics.gritShield(rank, pool.stored), .001);
        }
        pool.receive(0, 1000, last + 1);
        assertFalse(pool.expired(last + lifetime - 1));
        assertTrue(pool.expired(last + lifetime));
        pool.receive(50, 1000, last + lifetime);
        assertEquals(24, pool.stored, .001);
    }

    @Test public void pandaPunchOnlyDealsTrueDamageInsideItsNarrowCenterStrip() throws IOException {
        var release = effect(obj(skills("panda"), "sneeze"), "damage_store_release");
        double width = num(release, "width", 0);
        double length = num(release, "length", 0);
        for (Vec3 dir : List.of(FORWARD, new Vec3(1, 0, 0))) {
            var side = new Vec3(dir.z, 0, -dir.x);
            var tip = dir.scale(length);
            assertNull(V19SignatureMechanics.punchContact(dir, dir.scale(-.01), length, width));
            assertNull(V19SignatureMechanics.punchContact(dir, dir.scale(length + .01), length, width));
            for (int sign : new int[]{-1, 1}) {
                assertEquals("true", V19SignatureMechanics.punchContact(dir, tip.add(side.scale(sign * .67)), length, width));
                assertEquals("physical", V19SignatureMechanics.punchContact(dir, tip.add(side.scale(sign * .68)), length, width));
                assertEquals("physical", V19SignatureMechanics.punchContact(dir, tip.add(side.scale(sign * 1.4)), length, width));
                assertNull(V19SignatureMechanics.punchContact(dir, tip.add(side.scale(sign * 1.41)), length, width));
            }
        }
    }

    @Test public void kickingAnOpenWoundReturnsOnePounceAtEveryCapacity() throws IOException {
        var s = skills("killer_rabbit");
        var kick = obj(s, "sneeze");
        var refund = effect(kick, "cooldown");
        singleReward(refund);
        assertTrue(ArenaSkills.EffectTarget.impactMark(refund));
        String mark = "killer_rabbit_laceration_v6";
        ownsMark(refund, mark);
        assertEquals("target", str(guard(refund, "level_at_least"), "subject", ""));
        var consume = effect(kick, "remove_buff");
        ownsMark(consume, mark);
        assertEquals(mark, str(consume, "key", ""));
        assertEquals(consume, arr(kick, "effects").asList().getLast());
        assertTrue(bool(refund, "refillCharge", false));
        String key = str(refund, "key", "");
        assertEquals("roll", key);
        var q = obj(s, key);
        for (int rank = 1; rank <= 5; ++rank) {
            int capacity = rank < 3 ? 2 : 3;
            var state = new SkillLifecycle();
            assertEquals(capacity, state.charges(key, q, rank, 0));
            for (int i = 0; i < capacity; i++) state.accepted(key, q, i, false);
            assertEquals(0, state.charges(key, q, rank, 3));
            assertTrue(state.refillCharge(key, 3));
            int refill = EngineClock.legacyTicksToEngine(230);
            assertEquals(1, state.charges(key, q, rank, 3 + refill - 1));
            assertEquals(2, state.charges(key, q, rank, 3 + refill));
            assertEquals(capacity, state.charges(key, q, rank, 3 + 2L * refill));
        }
    }
}
