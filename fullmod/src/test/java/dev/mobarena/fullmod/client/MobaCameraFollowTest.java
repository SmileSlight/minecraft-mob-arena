package dev.mobarena.fullmod.client;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public final class MobaCameraFollowTest {
    private static final Vec3 ORIGIN = new Vec3(8192.5, 277.6, 8704.5);
    private static final Vec3 LANDING = ORIGIN.add(3, 0, -4);
    private final MobaCameraFollow lens = new MobaCameraFollow();

    @Test public void fiveBlockFlashEasesInAndSettlesWithoutOvershootAtDifferentFrameRates() {
        for (int fps : new int[]{30, 60, 120, 240}) {
            lens.clear();
            lens.sample(ORIGIN, false, false, 0);
            double remaining = 5;
            for (int i = 1; i <= fps / 3; i++) {
                Vec3 frame = lens.sample(LANDING, false, false, i * 1_000_000_000L / fps);
                double gap = frame.distanceTo(LANDING);
                if (i == 1) assertTrue(gap > 3.5 && gap < 5);
                assertTrue(gap <= remaining);
                assertEquals(5, frame.distanceTo(ORIGIN) + gap, 1e-8);
                if (i == fps / 10) assertEquals(5 * (1 + 2.8) * Math.exp(-2.8), gap, 1e-8);
                remaining = gap;
            }
            assertEquals(0, remaining, 1e-8);
        }
    }

    @Test public void walkingStaysOneToOneAndASmallDashStillEases() {
        lens.sample(ORIGIN, false, false, 0);
        Vec3 step = ORIGIN.add(.08, 0, .04);
        assertEquals(step, lens.sample(step, false, false, 10_000_000));
        Vec3 dash = step.add(0, .03, .12);
        Vec3 view = lens.sample(dash, false, true, 20_000_000);
        assertTrue(view.z > step.z && view.z < dash.z);
        Vec3 frozen = lens.sample(dash, false, true, 20_000_000);
        assertEquals(view, frozen);
    }

    @Test public void airborneVaultDoesNotChangeGroundProjectionHeight() {
        for (int frame = 0; frame <= 20; frame++) {
            double t = frame / 20.0;
            Vec3 body = ORIGIN.lerp(LANDING, t).add(0, 15.1 * 4 * t * (1 - t), 0);
            Vec3 pivot = MobaCameraFollow.lanePivot(body, 276);
            assertEquals(body.x, pivot.x, 0);
            assertEquals(body.z, pivot.z, 0);
            assertEquals(277.5, lens.sample(pivot, false, true, frame * 16_000_000L).y, 1e-9);
        }
    }

    @Test public void unlockedWorldPointSurvivesBlinkAndManualPanUntilExplicitRecenter() {
        lens.sample(ORIGIN, true, false, 0);
        assertEquals(ORIGIN, lens.sample(LANDING, true, false, 16_000_000));
        Vec3 panned = ORIGIN.add(-12, 0, 5);
        lens.hold(panned);
        assertEquals(panned, lens.sample(LANDING.add(4, 0, 0), true, true, 48_000_000));
        lens.clear();
        assertEquals(LANDING, lens.sample(LANDING, true, false, 64_000_000));
        assertEquals(ORIGIN, lens.sample(ORIGIN, false, false, 80_000_000));
    }

    @Test public void rejectedDashReversesCleanlyAndRespawnNeverToursTheMap() {
        lens.sample(ORIGIN, false, false, 0);
        Vec3 out = lens.sample(LANDING, false, true, 30_000_000);
        Vec3 back = lens.sample(ORIGIN, false, false, 60_000_000);
        assertTrue(back.distanceTo(ORIGIN) < out.distanceTo(ORIGIN));
        assertTrue(back.distanceTo(ORIGIN) > 0);
        Vec3 fountain = ORIGIN.add(95, 0, -95);
        assertEquals(fountain, lens.sample(fountain, false, false, 70_000_000));
        assertEquals(fountain, lens.sample(fountain, false, false, 90_000_000));
    }
}
