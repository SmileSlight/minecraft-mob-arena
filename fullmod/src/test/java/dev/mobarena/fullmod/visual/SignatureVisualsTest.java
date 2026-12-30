package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.Wire;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.*;

public final class SignatureVisualsTest {
    private static final Vec3 EYE = new Vec3(5, 12, -3);
    private static final Vec3 AT = new Vec3(8, 3, -7);
    private static final Vec3 DIR = new Vec3(.6, 0, -.8);
    private static final List<String> KINDS = List.of("coin", "ricochet", "duel", "tunnel", "abduct", "summon_blast",
            "grit", "swap", "brew_acid", "brew_frost", "brew_nectar", "revive", "reflect");

    private static void bounded(GpuSkillFx.Geometry g, String kind) {
        assertFalse(kind, g.quads.isEmpty());
        assertTrue(kind, g.quads.size() <= g.limit);
        for (var q : g.quads) for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
            Vec3 local = EYE.add(v.x(), v.y(), v.z()).subtract(AT);
            assertTrue(kind + local, local.length() < 9);
        }
    }

    @Test public void bothCoinBouncesSurviveAndPersistentEffectsEndAtTheirOrigin() {
        var first = new Wire.Fx("visual:v19_ricochet", 9, 13, 64, 31, 2, 0, 2, 10);
        var second = new Wire.Fx("visual:v19_ricochet", 9, 13, 64, 31, -3, 0, 2, 10);
        assertNotEquals(SignatureVisuals.eventKey(first), SignatureVisuals.eventKey(second));
        for (String effect : List.of("coin", "duel", "tunnel")) {
            String kind = "visual:v19_" + effect;
            var begin = new Wire.Fx(kind, 9, 13, 64, 31, 1, 0, .8f, 80);
            var end = new Wire.Fx(kind, 9, 13, 64, 31, 0, 0, 0, 0);
            assertEquals(SignatureVisuals.eventKey(begin), SignatureVisuals.eventKey(end));
        }
    }

    @Test public void earlyImpactRemovesOnlyTheMatchingLaunchSegment() {
        for (String kind : List.of("visual:v23_blaze_salvo", "visual:v20_sun_cast")) {
            var shot = new Wire.Fx(kind, 19, 3.125, 69, 17.5, 9.25f, 0, 1, 24);
            var stop = new Wire.Fx(kind, 19, 3.125, 69, 17.5, 9.25f, 0, 1, 0);
            var other = new Wire.Fx(kind, 19, 3.125, 69, 17.5, 9.25f, 0, -1, 24);
            assertEquals(SignatureVisuals.eventKey(shot), SignatureVisuals.eventKey(stop));
            assertNotEquals(SignatureVisuals.eventKey(other), SignatureVisuals.eventKey(stop));
        }
    }

    @Test public void secondaryEventsHaveFiniteBudgetedGeometryAndStopWhenTheirLeaseEnds() {
        assertFalse(SignatureVisuals.handles("visual:v19_unknown"));
        for (String effect : KINDS) {
            String kind = "visual:v19_" + effect;
            assertTrue(kind, SignatureVisuals.handles(kind));
            for (var data : List.of(new Vec3(4.6, 0, 0), new Vec3(2.8, 1, 0))) {
                for (int budget : new int[]{7, 512}) {
                    var g = new GpuSkillFx.Geometry(EYE);
                    g.limit = budget;
                    SignatureVisuals.draw(g, kind, AT, data, 4, .33);
                    bounded(g, kind);
                    g.quads.clear();
                    SignatureVisuals.draw(g, kind, AT, data, 12, 1);
                    assertTrue(kind, g.quads.isEmpty());
                }
            }
        }
    }

    @Test public void everySignatureStatusStaysWithItsRecipientAndRespectsAlpha() {
        for (String id : List.of("evoker_undying_totem", "evoker_totem_grace", "magma_split_stasis",
                "iron_golem_bond", "camel_caravan_shelter", "endermite_gnaw_armor", "zombie_plague",
                "wither_skeleton_duel", "breeze_wind_curtain", "witch_brew_acid", "witch_brew_frost",
                "witch_brew_nectar", "piglin_coin_shred")) {
            String key = id + "_v19";
            assertNotNull(key, getClass().getResource("/data/mobarena/mobarena/statuses/" + key + ".json"));
            assertTrue(key, BiomeStatusVisuals.handles(key));
            for (int budget : new int[]{3, 180}) {
                var g = new GpuSkillFx.Geometry(EYE);
                g.limit = budget;
                BiomeStatusVisuals.draw(g, key, AT, DIR, 1.8, 2, .9);
                bounded(g, key);
                g.quads.clear();
                BiomeStatusVisuals.draw(g, key, AT, DIR, 1.8, 8, 0);
                assertTrue(key, g.quads.isEmpty());
            }
        }
    }

    @Test public void haymakerSharesForwardOriginAndTrueDamageStripeWithServer() {
        var g = new GpuSkillFx.Geometry(EYE);
        SignatureVisuals.draw(g, "visual:v19_grit", AT, DIR.scale(4.8).add(0, 2.8, 0), 5, .4);
        double front = 0, half = 0;
        boolean seam = false;
        for (var q : g.quads) for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
            Vec3 relative = EYE.add(v.x(), v.y(), v.z()).subtract(AT);
            if (relative.y > .1) continue;
            double reach = relative.dot(DIR), width = Math.abs(relative.dot(HeroVfxPrimitives.rightOf(DIR)));
            assertTrue(reach >= -.001);
            front = Math.max(front, reach);
            half = Math.max(half, width);
            seam |= Math.abs(width - .24 * 2.8) < .001;
        }
        assertTrue(seam);
        assertEquals(4.8, front, .001);
        assertEquals(1.4, half, .03);
    }

    @Test public void brewColoursAndShapesAreDistinctAtTheSameImpactPoint() {
        var colors = new java.util.HashSet<Integer>();
        var shapes = new java.util.HashSet<Integer>();
        for (String brew : List.of("acid", "frost", "nectar")) {
            var g = new GpuSkillFx.Geometry(EYE);
            SignatureVisuals.draw(g, "visual:v19_brew_" + brew, AT, new Vec3(2.8, 0, 0), 4, .26);
            colors.add(g.quads.getFirst().a().color());
            shapes.add(g.quads.size());
            for (var q : g.quads) for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
                Vec3 local = EYE.add(v.x(), v.y(), v.z()).subtract(AT);
                assertTrue(brew + local, local.horizontalDistance() <= 2.81);
            }
        }
        assertEquals(3, colors.size());
        assertEquals(3, shapes.size());
    }
}
