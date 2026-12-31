package dev.mobarena.fullmod.server;

import java.util.HashMap;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.server.EngineV2ArtilleryPlanes.*;
import static org.junit.Assert.*;

public final class ArtillerySettlementTest {
    @Test public void oneSleepPaysForOnlyOneNightmareEvenOnGlideOrRaid() {
        for (String skill : new String[]{null, "climb", "dive", "flyby"}) {
            var asleep = new AtomicBoolean(true);
            BooleanSupplier wake = () -> asleep.getAndSet(false);
            assertTrue(claimNightmare(skill, wake));
            assertFalse(claimNightmare(skill, wake));
            assertFalse(claimNightmare(null, wake));
            asleep.set(true);
            assertTrue(claimNightmare(skill, wake));
        }
    }

    @Test public void sleepPowderAndThePassiveItselfCannotClaimTheWake() {
        var asleep = new AtomicBoolean(true);
        BooleanSupplier wake = () -> asleep.getAndSet(false);
        assertFalse(claimNightmare("bank", wake));
        assertFalse(claimNightmare("nightfall", wake));
        assertTrue(claimNightmare("flyby", wake));
    }

    @Test public void rejectedEchoOrHuntMarkDoesNotPayOrSpendItsCooldown() {
        var cooldowns = new HashMap<UUID, Long>();
        var victim = new UUID(0, 1);
        assertFalse(tryBonus(cooldowns, victim, 10, 240, () -> false));
        assertFalse(cooldowns.containsKey(victim));
        assertTrue(tryBonus(cooldowns, victim, 10, 240, () -> true));
        assertFalse(tryBonus(cooldowns, victim, 249, 240, () -> true));
        assertTrue(tryBonus(cooldowns, victim, 250, 240, () -> true));
    }

    @Test public void nestedHitsCannotTriggerAnotherBonusOnTheSameVictim() {
        var cooldowns = new HashMap<UUID, Long>();
        var first = new UUID(0, 1);
        var second = new UUID(0, 2);
        assertTrue(tryBonus(cooldowns, first, 10, 360, () -> {
            assertFalse(tryBonus(cooldowns, first, 10, 360, () -> true));
            assertTrue(tryBonus(cooldowns, second, 10, 360, () -> true));
            return true;
        }));
        assertEquals(2, cooldowns.size());
    }

    @Test public void lateShellCannotChangeTheStreakOfANewRitual() {
        var oldRitual = new GhastArtillery();
        var late = new PendingShell(Vec3.ZERO, 145, "salvo", 45, oldRitual);
        var newRitual = new GhastArtillery();
        for (int i = 0; i < 4; i++) {
            new PendingShell(Vec3.ZERO, 145, "salvo", 40 + i, newRitual).landed(true);
        }
        assertEquals(3, newRitual.streak);
        late.landed(false);
        assertEquals(3, newRitual.streak);
        new PendingShell(Vec3.ZERO, 145, "salvo", 46, newRitual).landed(false);
        assertEquals(0, newRitual.streak);
    }

    @Test public void wallPhaseHealsOnTheFirstEntryOfEachCastOnly() {
        var vex = new VexState();
        assertEquals(0, vex.takeWallHeal(true));
        vex.wallHealRank = 3;
        assertEquals(0, vex.takeWallHeal(false));
        assertEquals(3, vex.takeWallHeal(true));
        vex.wasInWall = true;
        assertEquals(0, vex.takeWallHeal(true));
        vex.wasInWall = false;
        assertEquals(0, vex.takeWallHeal(true));
        vex.wallHealRank = 5;
        assertEquals(5, vex.takeWallHeal(true));
    }
}
