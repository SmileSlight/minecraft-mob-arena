package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

import static org.junit.Assert.*;

public final class ChargeSnapshotTest {
    private static final int SECOND = EngineClock.targetTps();
    private static final int PERIOD = 6 * SECOND;

    private static JsonObject skill(String hero, String id) throws IOException {
        try (var in = ChargeSnapshotTest.class.getResourceAsStream("/data/mobarena/mobarena/professions/" + hero + ".json")) {
            assertNotNull(in);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("skills").getAsJsonObject(id);
        }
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

    @Test public void gainingSecondSalvoSlotMidRechargeUnlocksCastingWithoutMovingTheDeadline() throws IOException {
        var skill = skill("blaze", "salvo");
        var life = new SkillLifecycle();
        life.accepted("salvo", skill, 100, false);
        var one = life.chargeState("salvo", skill, 2, 110);
        assertEquals(1, one.maximum());
        assertEquals(PERIOD - 10, one.cooldownTicks(110));
        var two = life.chargeState("salvo", skill, 3, 110);
        assertEquals(2, two.maximum());
        assertEquals(1, two.available());
        assertEquals(0, two.cooldownTicks(110));
        assertEquals(one.nextAt(), two.nextAt());
        life.accepted("salvo", skill, 115, true);
        assertEquals(two, life.chargeState("salvo", skill, 3, 115));
        assertTrue(life.refillCharge("salvo", 116));
        assertFalse(CombatStats.chargeSnapshot(life.chargeState("salvo", skill, 3, 116)).has("nextChargeAt"));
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
        clock.setPaused(true, 10 + PERIOD - 1);
        var frozen = life.chargeState("salvo", skill, 3, clock.localTime(10_000));
        assertEquals(1, frozen.available());
        assertEquals(1, frozen.nextAt() - clock.localTime(50_000));
        clock.setPaused(false, 50_000);
        assertEquals(frozen, life.chargeState("salvo", skill, 3, clock.localTime(50_000)));
        var full = life.chargeState("salvo", skill, 3, clock.localTime(50_001));
        assertEquals(2, full.available());
        assertFalse(CombatStats.chargeSnapshot(full).has("nextChargeAt"));
    }
}
