package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.vfx.presets.RosterVfx;
import org.junit.Test;
import static org.junit.Assert.*;

public class RosterLeaseTest {
    @Test public void longAttachedStatesKeepTheServerLifetimeWhenAnUpdateArrives() {
        for (String event : new String[]{"shulker_box", "phantom_darkness", "jockey_perch",
                "villager_bailout", "villager_bailout_burn", "vex_phase", "vex_perch", "mutant_revenge",
                "brute_ragnarok", "nautilus_roll", "bee_evolution"}) {
            String key = "visual:v23_" + event;
            assertNotNull(key, RosterVfx.route(key));
            assertTrue(key, SignatureVisuals.persistent(key));
            assertTrue(key, SignatureVisuals.followsActor(key));
        }
    }

    @Test public void warningsAndMistUseServerLeasesButSingleImpactSparksStayShort() {
        for (String event : new String[]{"shulker_levitate_warn", "shulker_singularity_warn",
                "evoker_jaw_warn", "drowned_x_warn", "phantom_sleep_mist", "bogged_mycelium"}) {
            String key = "visual:v23_" + event;
            assertNotNull(key, RosterVfx.route(key));
            assertTrue(key, SignatureVisuals.persistent(key));
            assertFalse(key, SignatureVisuals.followsActor(key));
        }
        assertFalse(SignatureVisuals.persistent("visual:v23_mutant_slam"));
        assertFalse(SignatureVisuals.persistent("visual:v23_ghast_bell_boom"));
    }
}
