package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.Wire;
import org.junit.Test;

import static org.junit.Assert.*;

public final class BasicTargetOrderTest {
    @Test public void overheadCastKeepsOnlyTheClickedTarget() {
        var order = new BasicTargetOrder();
        assertFalse(order.cancelForSkill(true));
        assertEquals(-1, order.target());
        order.select(14, true);
        for (int i = 0; i < 4; i++) {
            assertFalse(order.cancelForSkill(true));
            assertEquals(14, order.target());
        }
        order.select(40, true);
        assertEquals(40, order.target());
        assertTrue(order.clear());
        assertFalse(order.clear());
        assertFalse(order.cancelForSkill(true));
        assertFalse(order.active());
    }

    @Test public void aMissOrFirstPersonCastDoesNotQueueALaterShot() {
        var order = new BasicTargetOrder();
        order.select(10, true);
        assertTrue(order.cancelForSkill(false));
        assertFalse(order.active());
        order.select(11, true);
        order.select(18, false);
        assertFalse(order.active());
    }

    @Test public void oppositeKeysNeutralizeEachAxisAndJumpStillInterrupts() {
        assertFalse(BasicTargetOrder.walking(false, false, false, false, false));
        assertFalse(BasicTargetOrder.walking(true, true, false, false, false));
        assertFalse(BasicTargetOrder.walking(true, true, true, true, false));
        assertTrue(BasicTargetOrder.walking(true, true, true, false, false));
        assertTrue(BasicTargetOrder.walking(true, false, false, true, false));
        assertTrue(BasicTargetOrder.walking(false, false, false, false, true));
    }

    @Test public void meleeToleranceDoesNotExtendTheNextAttackOrRangedShots() {
        assertEquals(.75, BasicTargetOrder.allowance(true, true, true), 0);
        assertEquals(0, BasicTargetOrder.allowance(true, true, false), 0);
        assertEquals(0, BasicTargetOrder.allowance(true, false, true), 0);
        assertEquals(0, BasicTargetOrder.allowance(true, false, false), 0);
        assertEquals(.90, BasicTargetOrder.allowance(false, false, false), 0);
    }

    @Test public void martialPoiseAcceptsDirectionalInputWithoutDroppingTheBasicTarget() {
        assertFalse(BasicTargetOrder.movementInterrupts("illusioner", true, false, false, true, false));
        assertTrue(BasicTargetOrder.movementInterrupts("illusioner", false, false, false, false, true));
        for (String hero : new String[]{"skeleton", "stray", "parched", "bogged", "creeper", "charged_creeper"}) {
            assertTrue(BasicTargetOrder.movementInterrupts(hero, true, false, false, true, false));
            assertFalse(BasicTargetOrder.movementInterrupts(hero, true, true, false, false, false));
        }
    }

    @Test public void temporarySelfSuspensionAndEnemyControlAreDistinct() {
        assertTrue(ClientControl.canKeepTarget(0));
        assertTrue(ClientControl.canKeepTarget(Wire.CONTROL_MOVE | Wire.CONTROL_JUMP));
        assertFalse(ClientControl.canKeepTarget(Wire.CONTROL_ATTACK));
        int ethereal = Wire.CONTROL_ATTACK | Wire.CONTROL_KEEP_TARGET;
        assertTrue(ClientControl.canKeepTarget(ethereal));
        assertFalse(ClientControl.canKeepTarget(ethereal | Wire.CONTROL_SUPPRESSION));
    }
}
