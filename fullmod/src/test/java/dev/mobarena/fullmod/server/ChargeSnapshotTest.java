package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

import static org.junit.Assert.*;

public final class ChargeSnapshotTest {
    private static final int SECOND = EngineClock.targetTps();
    private static final int PERIOD = (int)Math.ceil(11.5 * SECOND);
    private static final int SALVO_PERIOD = (int)Math.ceil(5.5 * SECOND);

    private static JsonObject skill(String hero, String id) throws IOException {
        return skills(hero).getAsJsonObject(id);
    }

    private static JsonObject skills(String hero) throws IOException {
        try (var in = ChargeSnapshotTest.class.getResourceAsStream("/data/mobarena/mobarena/professions/" + hero + ".json")) {
            assertNotNull(in);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("skills");
        }
    }

    @Test public void everyHoldChecksCooldownOnPressAndRequiresItsOwnLiveRelease() throws IOException {
        var held = new java.util.HashSet<String>();
        try (var in = getClass().getResourceAsStream("/data/mobarena/mobarena/catalog/default.json")) {
            assertNotNull(in);
            var heroes = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("professions");
            for (var hero : heroes.keySet()) {
                for (var row : skills(hero).entrySet()) {
                    var skill = row.getValue().getAsJsonObject();
                    String id = hero + "/" + row.getKey();
                    if (!skill.has("charge") || skill.getAsJsonObject("charge").isEmpty()) {
                        assertTrue(id, TargetCastRules.canBeginPreview(skill, SECOND));
                        assertTrue(id, TargetCastRules.canReleasePreview(skill, false));
                        continue;
                    }
                    held.add(id);
                    assertFalse(id, TargetCastRules.canBeginPreview(skill, SECOND));
                    assertFalse(id, TargetCastRules.canBeginPreview(skill, 1));
                    assertTrue(id, TargetCastRules.canBeginPreview(skill, 0));
                    // Cooldown may have elapsed while the player held the rejected key.
                    assertFalse(id, TargetCastRules.canReleasePreview(skill, false));
                    assertTrue(id, TargetCastRules.canReleasePreview(skill, true));
                }
            }
        }
        assertTrue(held.toString(), held.containsAll(java.util.List.of("parched/q",
                "mutant_zombie/lunge", "panda/roll", "silverfish/gnaw", "skeleton_horse_rider/sentence")));
    }

    @Test public void aRefillTimerIsNotACooldownWhenAnotherUseOrARecastIsAvailable() throws IOException {
        var shot = skill("blaze", "salvo");
        assertFalse(TargetCastRules.heldCharge(shot));
        var life = new SkillLifecycle();
        life.accepted("salvo", shot, 100, false);
        var first = life.chargeState("salvo", shot, 1, 100);
        assertTrue(first.nextAt() > 100);
        assertTrue(TargetCastRules.canBeginPreview(shot, first.cooldownTicks(100)));
        var recast = skill("spider", "molt");
        assertFalse(TargetCastRules.heldCharge(recast));
        life.accepted("molt", recast, 100, false);
        assertTrue(life.recast("molt", 101));
        assertTrue(TargetCastRules.canBeginPreview(recast, 0));
        assertTrue(TargetCastRules.canReleasePreview(recast, false));
    }

    @Test public void partlySpentPounceRemainsCastableAndItsSnapshotStaysStableUntilTheNextChange() throws IOException {
        var skill = skill("killer_rabbit", "roll");
        var life = new SkillLifecycle();
        long start = 3_000_000_000L;
        var initial = CombatStats.chargeSnapshot(life.chargeState("roll", skill, 1, start));
        assertEquals(2, initial.get("charges").getAsInt());
        assertFalse(initial.has("nextChargeAt"));
        life.accepted("roll", skill, start, false);
        var first = life.chargeState("roll", skill, 1, start);
        assertEquals(0, first.cooldownTicks(start));
        var partial = CombatStats.chargeSnapshot(first);
        assertEquals(1, partial.get("charges").getAsInt());
        assertEquals(2, partial.get("maxCharges").getAsInt());
        assertEquals(start + PERIOD, partial.get("nextChargeAt").getAsLong());
        assertEquals(partial, CombatStats.chargeSnapshot(life.chargeState("roll", skill, 1, start + SECOND)));
        life.accepted("roll", skill, start + SECOND, false);
        var empty = life.chargeState("roll", skill, 1, start + SECOND);
        assertEquals(0, empty.available());
        assertEquals(PERIOD - SECOND, empty.cooldownTicks(start + SECOND));
        assertEquals(first.nextAt(), empty.nextAt());
        var recovered = life.chargeState("roll", skill, 1, start + PERIOD);
        assertEquals(1, recovered.available());
        assertEquals(0, recovered.cooldownTicks(start + PERIOD));
        assertEquals(start + 2L * PERIOD, CombatStats.chargeSnapshot(recovered).get("nextChargeAt").getAsLong());
        assertEquals(initial, CombatStats.chargeSnapshot(life.chargeState("roll", skill, 1, start + 2L * PERIOD)));
    }

    @Test public void gainingThirdSalvoSlotMidRechargeUnlocksCastingWithoutMovingTheDeadline() throws IOException {
        var skill = skill("blaze", "salvo");
        var life = new SkillLifecycle();
        life.accepted("salvo", skill, 100, false);
        life.accepted("salvo", skill, 105, false);
        var two = life.chargeState("salvo", skill, 3, 110);
        assertEquals(2, two.maximum());
        assertEquals(SALVO_PERIOD - 10, two.cooldownTicks(110));
        var three = life.chargeState("salvo", skill, 4, 110);
        assertEquals(3, three.maximum());
        assertEquals(1, three.available());
        assertEquals(0, three.cooldownTicks(110));
        assertEquals(two.nextAt(), three.nextAt());
        life.accepted("salvo", skill, 115, true);
        assertEquals(three, life.chargeState("salvo", skill, 4, 115));
        assertTrue(life.refillCharge("salvo", 116));
        assertEquals(116 + SALVO_PERIOD, life.chargeState("salvo", skill, 4, 116).nextAt());
        assertTrue(life.refillCharge("salvo", 117));
        assertFalse(CombatStats.chargeSnapshot(life.chargeState("salvo", skill, 4, 117)).has("nextChargeAt"));
    }

    @Test public void specialRefillsAndReductionsMoveTheDeadlineAndSurviveRestoration() throws IOException {
        var skill = skill("killer_rabbit", "roll");
        var life = new SkillLifecycle();
        life.accepted("roll", skill, 10, false);
        life.accepted("roll", skill, 30, false);
        assertTrue(life.refillCharge("roll", 40));
        assertEquals(40 + PERIOD, life.chargeState("roll", skill, 1, 40).nextAt());
        assertTrue(life.reduce("roll", SECOND, 0, 40));
        var expected = life.chargeState("roll", skill, 1, 40);
        assertEquals(40 + PERIOD - SECOND, expected.nextAt());
        var saved = new JsonObject();
        life.save(saved);
        var restored = new SkillLifecycle();
        var skills = new JsonObject();
        skills.add("roll", skill);
        restored.restore(saved, skills);
        assertEquals(expected, restored.chargeState("roll", skill, 1, 50));
        assertEquals(0, restored.chargeState("roll", skill, 1, expected.nextAt()).nextAt());
    }

    @Test public void pausedRoomKeepsThePartialChargeDeadlineUntilTheLastActiveTick() throws IOException {
        var skill = skill("blaze", "salvo");
        var life = new SkillLifecycle();
        var clock = new MatchPauseClock();
        life.accepted("salvo", skill, 10, false);
        clock.setPaused(true, 10 + SALVO_PERIOD - 1);
        var frozen = life.chargeState("salvo", skill, 3, clock.localTime(10_000));
        assertEquals(1, frozen.available());
        assertEquals(1, frozen.nextAt() - clock.localTime(50_000));
        clock.setPaused(false, 50_000);
        assertEquals(frozen, life.chargeState("salvo", skill, 3, clock.localTime(50_000)));
        var full = life.chargeState("salvo", skill, 3, clock.localTime(50_001));
        assertEquals(2, full.available());
        assertFalse(CombatStats.chargeSnapshot(full).has("nextChargeAt"));
    }

    @Test public void windowIsSharedByEveryFreeCastAndEndsExactlyAtDeadline() throws IOException {
        for (String row : new String[]{"magma_cube/spring/3/70", "breeze/e/2/60", "endermite/q/2/50", "zoglin/e/2/60",
                "cave_spider/pinch/2/60", "endermite/w/2/40", "illusioner/w/2/120", "spider/molt/2/70",
                "parched/r/3/110"}) {
            String[] fields = row.split("/");
            String id = fields[1];
            var skill = skill(fields[0], id);
            var life = new SkillLifecycle();
            long start = 3_000_000_000L;
            long end = start + EngineClock.legacyTicksToEngine(Integer.parseInt(fields[3]));
            assertNull(life.recastState(id, start));
            for (int count = Integer.parseInt(fields[2]) - 1; count > 0; count--) {
                life.accepted(id, skill, start++, false);
                var snapshot = new JsonObject();
                CombatStats.writeRecast(snapshot, life.recastState(id, end - 1));
                assertEquals(count, snapshot.get("recasts").getAsInt());
                assertEquals(end, snapshot.get("recastUntil").getAsLong());
                assertFalse(snapshot.has("nextChargeAt"));
                assertNull(life.recastState(id, end));
            }
            life.accepted(id, skill, end - 1, false);
            assertNull(life.recastState(id, end - 1));
        }
    }

    @Test public void trapAndPotionUseIndependentStockAndDeadlines() throws IOException {
        var life = new SkillLifecycle();
        var trap = skill("spider_jockey", "shove");
        var potion = skill("witch", "q");
        life.accepted("shove", trap, 100, false);
        life.accepted("q", potion, 100, false);
        assertEquals(1, life.chargeState("shove", trap, 3, 100).available());
        assertEquals(2, life.chargeState("shove", trap, 4, 100).available());
        assertEquals(100 + 15 * SECOND, life.chargeState("shove", trap, 4, 100).nextAt());
        assertEquals(1, life.chargeState("q", potion, 5, 100).available());
        assertEquals(100 + (long)Math.ceil(10.8 * SECOND), life.chargeState("q", potion, 5, 100).nextAt());
    }

    @Test public void newChargeSpellsUseTheirOwnRechargeAndRankCaps() throws IOException {
        for (String row : new String[]{"bee/dust/8/2", "silverfish/sidetrack/14.5/2",
                "slime/bank_shot/7.5/2", "killer_rabbit/roll/11.5/3", "bogged/w/13.5/3"}) {
            String[] fields = row.split("/");
            String id = fields[1];
            var skill = skill(fields[0], id);
            var life = new SkillLifecycle();
            life.accepted(id, skill, 10, false);
            long end = 10 + (long)Math.ceil(Double.parseDouble(fields[2]) * SECOND);
            assertEquals(1, life.chargeState(id, skill, 2, 10).available());
            var partial = life.chargeState(id, skill, 3, end - 1);
            assertEquals(row, Integer.parseInt(fields[3]) - 1, partial.available());
            assertEquals(row, end, partial.nextAt());
            assertEquals(row, partial.maximum(), life.chargeState(id, skill, 3, end).available());
        }
    }

    @Test public void stanceAndCrystalCountAreIndependentEvenWithNoCrystal() {
        for (boolean perched : new boolean[]{true, false}) {
            for (int crystals = 0; crystals <= 2; crystals++) {
                var row = HeroResourceView.dragonStance(perched, crystals, perched ? 3.1 : 7.4);
                assertEquals(perched ? "perched" : "skyborne", row.get("state").getAsString());
                assertEquals(crystals, row.get("value").getAsInt());
                assertEquals(2, row.get("segmentCount").getAsInt());
                assertEquals(crystals > 0, row.get("ready").getAsBoolean());
                assertTrue(row.get("summary").getAsString().contains(perched ? "3.1格" : "7.4格"));
            }
        }
    }

    @Test public void zeroCostCreeperKitsOnlyLightUpAtTheirPassiveThresholds() {
        for (String hero : new String[]{"creeper", "charged_creeper", "piglin_brute"}) {
            int threshold = hero.equals("creeper") ? 50 : hero.equals("charged_creeper") ? 75 : 70;
            assertFalse(HeroResourceView.rage(hero, new JsonObject(), threshold - 1, 100).get("ready").getAsBoolean());
            var row = HeroResourceView.rage(hero, new JsonObject(), threshold, 100);
            assertTrue(row.get("ready").getAsBoolean());
            var markers = row.getAsJsonArray("thresholds");
            assertEquals(threshold, markers.get(markers.size() - 1).getAsInt());
            if (hero.equals("charged_creeper")) assertEquals(40, markers.get(0).getAsInt());
            assertFalse(row.get("details").getAsString().contains("开盾后"));
        }
    }

    @Test public void rangedPassivesCountOnlyTheCurrentCycleOfConfirmedHits() throws IOException {
        for (String id : new String[]{"parched", "illusioner", "stray"}) {
            int every = id.equals("parched") ? 2 : 3;
            var definition = new JsonObject();
            String passive = id.equals("stray") ? "frost_third_hit" : "passive";
            var skills = new JsonObject();
            skills.add(passive, skill(id, passive));
            definition.add("skills", skills);
            var primed = HeroResourceView.attackCycle(id, definition, every * 2 - 1, true);
            assertEquals(1, primed.get("hitsUntilProc").getAsInt());
            assertTrue(primed.get("ready").getAsBoolean());
            assertFalse(HeroResourceView.attackCycle(id, definition, every - 1, false).get("ready").getAsBoolean());
            assertEquals(0, HeroResourceView.attackCycle(id, definition, every, true).get("value").getAsInt());
        }
    }

    @Test public void heroMetersProjectCurrentBrewStoredDamageAndSurvivingCores() {
        assertEquals("acid", HeroResourceView.potion(false, false).get("state").getAsString());
        assertEquals("nectar", HeroResourceView.potion(false, true).get("state").getAsString());
        assertEquals("frost", HeroResourceView.potion(true, true).get("state").getAsString());
        var grit = HeroResourceView.grit(999, 1000);
        assertEquals(350, grit.get("value").getAsDouble(), 0);
        assertTrue(grit.get("ready").getAsBoolean());
        assertFalse(HeroResourceView.grit(349, 1000).get("ready").getAsBoolean());
        assertEquals(0, HeroResourceView.magmaCore(false, 0, 150, true).get("value").getAsInt());
        assertTrue(HeroResourceView.magmaCore(false, 0, 0, true).get("ready").getAsBoolean());
        assertFalse(HeroResourceView.magmaCore(false, 0, 0, false).get("ready").getAsBoolean());
        for (int alive = 0; alive <= 3; alive++) {
            var cores = HeroResourceView.magmaCore(true, alive, 149, true);
            assertEquals(alive, cores.get("value").getAsInt());
            assertEquals(alive > 0, cores.get("ready").getAsBoolean());
        }
    }
}
