package dev.mobarena.fullmod.client;

import net.minecraft.world.phys.Vec2;
import org.junit.Test;

import static org.junit.Assert.*;

public final class HeroMovementInputTest {
    @Test public void keyboardAndRotatedMovementUseOneImpulseAndPreserveHeading() {
        for (int degrees = 0; degrees < 360; degrees += 5) {
            float x = (float) Math.sin(Math.toRadians(degrees));
            float y = (float) Math.cos(Math.toRadians(degrees));
            var direction = ClientControl.heroImpulse(new Vec2(x, y));
            assertEquals(.98, direction.length(), 1e-6);
            assertEquals(.98 * x, direction.x, 1e-6);
            assertEquals(.98 * y, direction.y, 1e-6);
        }
        assertEquals(.98, ClientControl.heroImpulse(new Vec2(1, -1)).length(), 1e-6);
    }

    @Test public void noInputOrControlLockRemainsStationary() {
        assertSame(Vec2.ZERO, ClientControl.heroImpulse(Vec2.ZERO));
    }
}
