package dev.mobarena.fullmod.visual;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;
import static org.junit.Assert.*;

public final class CreeperVeilTest {
    @Test public void renewingConcealmentCannotRepeatTheSmokeBurst() {
        var at = new Vec3(0, 0, 0);
        assertNull(CreeperVeil.Pulse.update(null, false, 0, at));
        var entry = CreeperVeil.Pulse.update(null, true, 0, at);
        assertSame(entry, CreeperVeil.Pulse.update(entry, true, 2_000_000_000L, at));
        var exit = CreeperVeil.Pulse.update(entry, false, 3_000_000_000L, at.add(3, 0, 0));
        assertFalse(exit.hidden());
        assertEquals(3, exit.center().x, 0);
        assertNull(CreeperVeil.Pulse.update(exit, false, 3_680_000_000L, at));
    }
}
