package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.server.V9RoleBRuntime.JumpChain;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class MutantJumpChainTest {
    private static final long LAND = 1000;
    private static final long PAUSE = EngineClock.legacyTicksToEngine(8);
    private static final long WINDOW = EngineClock.legacyTicksToEngine(60);
    private static final Vec3 FIRST = new Vec3(1, 0, 1);
    private static final Vec3 SECOND = new Vec3(2, 0, 1);
    private static final Vec3 THIRD = new Vec3(3, 0, 1);

    private static JumpChain start() {
        var rule = new JsonObject();
        rule.addProperty("count", 3);
        rule.addProperty("landingPauseTicks", 8);
        var chain = new JumpChain(FIRST, rule, 0);
        assertEquals(FIRST, chain.poll(Vec3.ZERO, 0));
        assertFalse(chain.queueClick(SECOND, LAND - 1));
        return chain;
    }

    @Test public void landingClickConsumesInputButNeverLaunchesEarlyOrTwice() {
        var chain = start();
        chain.landed(LAND);
        assertTrue(chain.queueClick(FIRST, LAND));
        assertNull(chain.poll(FIRST, LAND));
        assertTrue(chain.queueClick(SECOND, LAND + PAUSE - 1));
        assertNull(chain.poll(FIRST, LAND + PAUSE - 1));
        assertEquals(SECOND, chain.poll(FIRST, LAND + PAUSE));
        assertNull(chain.poll(FIRST, LAND + PAUSE));
        assertFalse(chain.queueClick(THIRD, LAND + PAUSE + 1));
        assertEquals(1, chain.stage());
    }

    @Test public void airborneRetargetAndRecastRespectEachLandingAndHopLimit() {
        var chain = start();
        assertTrue(chain.retarget(SECOND));
        chain.landed(LAND);
        assertNull(chain.poll(FIRST, LAND + PAUSE - 1));
        assertEquals(SECOND, chain.poll(FIRST, LAND + PAUSE));
        long secondLand = LAND + WINDOW;
        chain.landed(secondLand);
        assertTrue(chain.queueClick(THIRD, secondLand));
        assertNull(chain.poll(SECOND, secondLand + PAUSE - 1));
        assertEquals(THIRD, chain.poll(SECOND, secondLand + PAUSE));
        chain.landed(secondLand + WINDOW);
        assertTrue(chain.done());
        assertFalse(chain.queueClick(FIRST, secondLand + WINDOW));
        assertNull(chain.poll(THIRD, secondLand + WINDOW + PAUSE));
    }

    @Test public void noAutomaticLeapAndExpiredInputCannotReviveTheChain() {
        var chain = start();
        chain.landed(LAND);
        assertFalse(chain.queueClick(new Vec3(Double.NaN, 0, 1), LAND));
        assertNull(chain.poll(FIRST, LAND + PAUSE));
        assertTrue(chain.queueClick(SECOND, LAND + WINDOW));
        assertEquals(SECOND, chain.poll(FIRST, LAND + WINDOW));
        chain.landed(LAND + WINDOW + 1);
        long late = LAND + WINDOW * 2 + 2;
        assertTrue(chain.expired(late));
        assertFalse(chain.queueClick(THIRD, late));
        assertNull(chain.poll(SECOND, late));
    }
}
