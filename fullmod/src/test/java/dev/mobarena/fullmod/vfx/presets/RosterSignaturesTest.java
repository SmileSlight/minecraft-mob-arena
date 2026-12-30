package dev.mobarena.fullmod.vfx.presets;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.vfx.presets.RosterSignatures.*;
import static org.junit.Assert.*;

/** Synthetic packets use the same units and layout as EngineV2VisualEvents. */
public class RosterSignaturesTest {
    private static final double EPS = 1e-5;
    private static final Vec3 GROUND = new Vec3(-3, 68, 4);

    @Test public void dynamicRadiusAndRealTipTakePrecedenceOverMetadata() {
        var impact = footprint("v23_magma_meteor", "area", 2.8f, GROUND, new Vec3(3.2, 0, 0));
        assertEquals("round", impact.shape());
        assertEquals(3.2, impact.radius(), EPS);
        assertEquals(3.2, impact.length(), EPS);
        var wire = footprint("v23_blaze_wire", "wall", .75f, GROUND.add(0, .5, 0), new Vec3(3, 0, 4));
        assertEquals("line", wire.shape());
        assertEquals(.75, wire.radius(), EPS);
        assertEquals(5, wire.length(), EPS);
        assertEquals(GROUND, wire.origin());
        assertEquals(0, GROUND.add(3, 0, 4).distanceTo(wire.origin().add(wire.direction().scale(wire.length()))), EPS);
        var siphon = footprint("v23_blaze_siphon", "line", .22f, GROUND, new Vec3(1, 2, 3));
        assertEquals(0, GROUND.add(1, 2, 3).distanceTo(siphon.origin().add(siphon.direction().scale(siphon.length()))), EPS);
        assertNull(footprint("v23_magma_bounce", "area", 3.8f, GROUND, Vec3.ZERO));
        assertNull(footprint("v23_blaze_carpet", "line", 1.45f, GROUND, Vec3.ZERO));
    }

    @Test public void pickupAndCollisionRadiiAreIndependentOfThePropScale() {
        for (String event : new String[]{"v23_bee_hive", "v23_bee_flower", "v23_drowned_waterway",
                "v23_bogged_spore_plant", "v23_breeze_windwall", "v23_cave_toxic_mire", "v23_cave_venom_box_pop",
                "v23_giant_clap", "v23_golem_anti_dash", "v19_tunnel", "v23_vex_spin_slash", "v23_horse_hoofprint"}) {
            var route = RosterVfx.route(event);
            assertEquals(event, "area", route.mode());
            for (double size : new double[]{1.3,1.6}) {
                var actual = footprint(event, route.mode(), route.size(), GROUND, new Vec3(1.57,size,0));
                assertEquals(event, 1.57, actual.radius(), EPS);
                assertEquals(event, GROUND, actual.origin());
            }
        }
    }

    @Test public void doorMaintainsTheServerDirectionAndUsesTheReceivedReach() {
        var area = footprint("v23_giant_door", "cone", 156.92608f, GROUND, new Vec3(0,0,-3.75));
        assertEquals(3.75, area.length(), EPS);
        assertEquals(-1, area.direction().z, EPS);
        assertEquals(.20, Math.cos(Math.toRadians(area.angle()/2)), EPS);
    }

    @Test public void rollingCollisionUsesTheCurrentServerRadiusAndThePlayersFeet() {
        var route = RosterVfx.route("visual:v23_nautilus_roll");
        assertEquals("area", route.mode());
        var roll = footprint("v23_nautilus_roll", route.mode(), route.size(), GROUND, new Vec3(1.8,0,0));
        assertEquals(GROUND, roll.origin());
        assertEquals(1.8, roll.radius(), EPS);
        assertNull(footprint("v23_nautilus_roll", route.mode(), route.size(), GROUND, Vec3.ZERO));
    }

    @Test public void sandDashNeverPaintsPastTheCasterOrTheAcceptedDistance() {
        var intended = new Vec3(0,0,3.8);
        assertEquals(1.2, travelled(intended,new Vec3(-.1,1,1.2)).length(), EPS);
        assertEquals(0, travelled(intended,new Vec3(.2,0,-1.2)).length(), EPS);
        assertEquals(3.8, travelled(intended,new Vec3(0,0,6)).length(), EPS);
    }

    @Test public void ghastCountIsNotAnAreaAndMistUsesFullSectorAngle() {
        assertNull(footprint("v23_ghast_artillery_orbs", "self", 1.45f, GROUND, new Vec3(3, 5, 0)));
        var cone = footprint("v23_ghast_mist", "cone", 84, GROUND, new Vec3(-4.5, 0, 0));
        assertEquals("cone", cone.shape());
        assertEquals(84, cone.angle(), EPS);
        assertEquals(4.5, cone.length(), EPS);
        assertEquals(-1, cone.direction().x, EPS);
        var bell = footprint("v23_ghast_bell_boom", "area", 4.5f, GROUND.add(0, .8, 0), new Vec3(4.5, 0, 0));
        assertEquals(GROUND.y, bell.origin().y, EPS);
    }

    @Test public void passiveAndRefractedShotShareCodeButNotWidth() {
        var passive = new Vec3(0, -.45, 3.6);
        var beam = new Vec3(11.5, 0, 0);
        String kind = "v20_ricochet";
        assertTrue(solarTap(kind, passive));
        assertFalse(solarTap(kind, beam));
        assertEquals(1.65, footprint(kind, "line", 1.15f, GROUND, passive).radius(), EPS);
        assertEquals(1.15, footprint(kind, "line", 1.15f, GROUND, beam).radius(), EPS);
    }

    @Test public void refreshingAnObeliskDoesNotReplayItsPlacementAttack() {
        var spawn = footprint("v23_parched_obelisk", "area", 1.6f, GROUND, new Vec3(1.6, 2.2, 0));
        assertEquals(2.2, spawn.radius(), EPS);
        assertNull(footprint("v23_parched_obelisk", "area", 1.6f, GROUND, new Vec3(1.6, 0, 0)));
    }

    @Test public void collisionBoltsDoNotSlowDownToFillLongerPacketLeases() {
        assertEquals(2.7, flight("v23_blaze_salvo", 10.5, .1, .3), EPS);
        assertEquals(1.56, flight("v23_ghast_fireball", 13.5, .1, .9), EPS);
        assertEquals(3, flight("v23_ghast_double_volley", 14, .1, .6), EPS);
        assertEquals(3.1, flight("v20_sun_cast", 9.5, .1, .3), EPS);
        assertTrue(flight("v23_blaze_salvo", 1.5, .1, .2) > 1.5);
        assertEquals(7.5 * .875, flight("v23_ghast_mortar_launch", 7.5, .25, .25), EPS);
    }

    @Test public void interruptedFieldContinuesItsAgeAndNeverRestartsANaturalDissolve() {
        var route = new RosterVfx.Route("parched", "mirage_strut", "area", 1.6f);
        var field = new Sample(route, GROUND, new Vec3(1.6, 0, 0), 1, 3.5, 0);
        var tail = field.interrupted(50_000_000);
        assertEquals(1.05, tail.age(), EPS);
        assertEquals(.32, tail.remaining(), EPS);
        assertEquals(.22, tail.interrupted(150_000_000).remaining(), EPS);
        assertNull(field.interrupted(300_000_000));
        var expired = new Sample(route, GROUND, field.data(), 4.49, .01, 0);
        assertNull(expired.interrupted(20_000_000));
    }

    @Test public void waterwayUsesAllyRadiusAndDepthChargeHasTwoDifferentPulses() {
        var path = footprint("v23_drowned_waterway", "area", 1.55f, GROUND, new Vec3(1.85, 0, 0));
        assertEquals(1.85, path.radius(), EPS);
        String geyser = "v23_nautilus_geyser";
        assertEquals(1.6, footprint(geyser, "area", 2.6f, GROUND, new Vec3(1.6, 0, 0)).radius(), EPS);
        assertEquals(2.6, footprint(geyser, "area", 2.8f, GROUND, new Vec3(2.6, 0, 0)).radius(), EPS);
        assertEquals(2.5, flight("v23_drowned_harpoon", 9.8, .1, .3), EPS);
        assertEquals(2.1, flight("v23_guardian_tsplit_bolt", 10.5, .1, .4), EPS);
    }

    @Test public void prismSplitsUseTheCorrectSourceAndJoinActualServerEndpoints() {
        assertEquals("v23_guardian_refract", refraction(true, .25));
        assertEquals("v23_guardian_refract", refraction(true, 1.7));
        assertEquals("v23_guardian_prism_link", refraction(false, .40));
        assertEquals("v23_guardian_laser", refraction(false, .50));
        Vec3 delta = new Vec3(8, 1.2, 6);
        var beam = footprint("v23_guardian_fusion", "line", 1.35f, GROUND, delta);
        assertEquals(1.35, beam.radius(), EPS);
        assertEquals(0, delta.distanceTo(beam.direction().scale(beam.length())), EPS);
        var prism = footprint("v23_guardian_prism", "area", .9f, GROUND.add(0, 1.1, 0), new Vec3(.9, 2.35, 0));
        assertEquals(GROUND.y, prism.origin().y, EPS);
        assertEquals(.9, prism.radius(), EPS);
    }

    @Test public void shortChannelRefreshIsNotAnInstructionToFade() {
        var route = new RosterVfx.Route("guardian", "prism", "line", 1.35f);
        double time = lease("v23_guardian_fusion", .04);
        assertTrue(time > .32);
        var last = new Sample(route, GROUND, new Vec3(6, 0, 8), 1.87, time, 0);
        assertEquals(.32, last.interrupted(80_000_000).remaining(), EPS);
        assertEquals(.12, lease("v23_elder_bullet_time", .12), EPS);
    }
}
