package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.engine.EngineClock;
import org.junit.Test;

import static org.junit.Assert.*;

public final class ChargeBadgeTest {
    private static final int SECOND = EngineClock.targetTps();

    private static ClientStats.SkillState decode(int count, String next) {
        String state = "{\"charges\":" + count + ",\"maxCharges\":2"
                + (next.isEmpty() ? "" : ",\"nextChargeAt\":" + next) + "}";
        var owner = JsonParser.parseString("{\"hero\":\"killer_rabbit\",\"skillStates\":{\"roll\":" + state + "}}").getAsJsonObject();
        return ClientStats.decode(owner).skillState("roll");
    }

    @Test public void availableUsesHaveTheirOwnCountdownInBothIconModesAndTooltip() {
        long end = 3_000_000_000L;
        var partial = decode(1, Long.toString(end));
        assertEquals(1, partial.charges());
        assertEquals(2, partial.maxCharges());
        assertEquals(end, partial.nextChargeAt());
        int ticks = partial.rechargeTicks(end - 6L * SECOND);
        assertEquals("6s", SkillBadges.rechargeLabel(partial, ticks, 0, SECOND));
        assertEquals("充能 1/2  ·  6 秒后恢复 1 次", SkeletonGuide.chargeText(partial, ticks, SECOND));
        ticks = partial.rechargeTicks(end - SECOND - 1);
        assertEquals("2s", SkillBadges.rechargeLabel(partial, ticks, 0, SECOND));
        assertEquals("充能 1/2  ·  1.1 秒后恢复 1 次", SkeletonGuide.chargeText(partial, ticks, SECOND));
        assertEquals("1s", SkillBadges.rechargeLabel(partial, partial.rechargeTicks(end - 1), 0, SECOND));
        assertEquals("", SkillBadges.rechargeLabel(partial, partial.rechargeTicks(end), 0, SECOND));
        assertEquals(1, partial.charges()); // Waiting for the authoritative next snapshot never grants a local use.
    }

    @Test public void emptyStockUsesTheCentralCooldownUnlessTheServerAllowsFreeCasts() {
        var empty = decode(0, "300");
        assertEquals("", SkillBadges.rechargeLabel(empty, SECOND, SECOND, SECOND));
        assertEquals("1s", SkillBadges.rechargeLabel(empty, SECOND, 0, SECOND));
        assertEquals("充能 0/2  ·  1 秒后恢复 1 次", SkeletonGuide.chargeText(empty, SECOND, SECOND));
    }

    @Test public void fullLegacyOrInvalidSnapshotsNeverFabricateATimer() {
        for (var state : java.util.List.of(decode(2, "900"), decode(1, ""), decode(1, "null"),
                decode(1, "-5"), decode(1, "\"bad\""))) {
            assertEquals(0, state.rechargeTicks(100));
            assertEquals("", SkillBadges.rechargeLabel(state, 0, 0, SECOND));
            assertFalse(SkeletonGuide.chargeText(state, 0, SECOND).contains("秒"));
        }
        assertTrue(ClientStats.decode(new JsonObject()).skillStates().isEmpty());
    }

    @Test public void expandedGuideUsesTheRechargeIntervalInsteadOfTheNominalSpellCooldown() {
        var skill = JsonParser.parseString("{\"slot\":1,\"cooldown\":8,\"charges\":{\"rechargeSeconds\":6}}").getAsJsonObject();
        String charged = SkillTooltipDetails.stats(skill, new JsonObject());
        assertTrue(charged.contains("充能 6 秒/次"));
        assertFalse(charged.contains("冷却"));
        skill.remove("charges");
        assertTrue(SkillTooltipDetails.stats(skill, new JsonObject()).contains("冷却 8 秒"));
    }
}
