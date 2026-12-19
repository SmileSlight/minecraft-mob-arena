package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.MatchMap;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public final class MatchVariantWaveTest {
    private static final MatchMap RIFT = new MatchMap(8192, 276, 8192, "rift");
    private static final MatchMap ABYSS = new MatchMap(8192, 276, 8704, "abyss");

    @Test public void bridgeUsesOneLaneNoJungleAndAFasterWaveClock() {
        assertEquals(List.of(1), ABYSS.activeLanes());
        assertEquals(2, ABYSS.laneTowerCount());
        assertTrue(ABYSS.camps().isEmpty());
        for (int team = 0; team < 2; team++) {
            assertEquals(ABYSS.tower(team, 1, 0), MatchJungle.guard(ABYSS, team, true));
            assertNull(MatchJungle.riverWard(ABYSS, team, ABYSS.at(0, 0)));
        }
        assertEquals(20 * 20, MatchUnits.firstWave(ABYSS));
        assertEquals(25 * 20, MatchUnits.wavePeriod(ABYSS));
        assertEquals(6, MatchUnits.waveSize(ABYSS, 400, 1, false, 0));
        assertEquals(7, MatchUnits.waveSize(ABYSS, 900, 2, false, 0));
        assertEquals(7, MatchUnits.waveSize(ABYSS, 1400, 3, true, 1));
        assertEquals(7, MatchUnits.waveSize(ABYSS, 1900, 4, true, 1));
        assertEquals(6, MatchUnits.waveSize(ABYSS, 2400, 5, false, 0));
    }

    @Test public void riftRetainsSiegeWavesAndRewardsAllThreeInhibitorsDown() {
        assertEquals(List.of(0, 1, 2), RIFT.activeLanes());
        assertFalse(RIFT.camps().isEmpty());
        assertEquals(65 * 20, MatchUnits.firstWave(RIFT));
        assertEquals(30 * 20, MatchUnits.wavePeriod(RIFT));
        assertEquals(6, MatchUnits.waveSize(RIFT, 1900, 2, false, 0));
        assertEquals(7, MatchUnits.waveSize(RIFT, 2500, 3, false, 0));
        assertEquals(7, MatchUnits.waveSize(RIFT, 3100, 4, true, 2));
        assertEquals(8, MatchUnits.waveSize(RIFT, 3700, 5, true, 3));
        assertEquals(7, MatchUnits.waveSize(RIFT, 15 * 60 * 20, 30, false, 0));
        assertEquals(7, MatchUnits.waveSize(RIFT, 25 * 60 * 20, 51, false, 0));
    }

    @Test public void bridgeSharesMoreExperienceWhileSoloRewardsStayCapped() {
        assertEquals(60, MatchUnits.sharedXp(ABYSS, 60, 1));
        assertEquals(60, MatchUnits.sharedXp(ABYSS, 60, 2));
        assertEquals(28, MatchUnits.sharedXp(ABYSS, 60, 5));
        assertEquals(14, MatchUnits.sharedXp(RIFT, 60, 5));
    }

    @Test public void riftPacksHaveLandingSpaceAndBothCrabsCanPatrol() {
        int crabs = 0;
        for (var site : RIFT.camps()) {
            assertTrue(site.id(), RIFT.inside(site.pos()));
            assertFalse(site.id(), RIFT.wall(site.pos()));
            switch (site.kind()) {
                case "wolves" -> {
                    assertFalse(RIFT.wall(site.pos().add(-1.6, 0, 1.2)));
                    assertFalse(RIFT.wall(site.pos().add(1.6, 0, 1.2)));
                }
                case "krugs" -> assertFalse(RIFT.wall(site.pos().add(1.5, 0, 0)));
                case "raptors" -> {
                    for (double d : new double[]{-1.65, 1.65}) {
                        assertFalse(RIFT.wall(site.pos().add(d, 0, 0)));
                        assertFalse(RIFT.wall(site.pos().add(0, 0, d)));
                    }
                }
                case "scuttle" -> {
                    crabs++;
                    Vec3 axis = MatchJungle.patrolAxis(RIFT, site.pos());
                    assertTrue(axis.length() > 0);
                    for (double d = -6; d <= 6; d += .25) {
                        Vec3 location = site.pos().add(axis.scale(d));
                        assertFalse(site.id(), RIFT.wall(location));
                        assertTrue(site.id(), RIFT.river(location.x, location.z));
                    }
                }
            }
        }
        assertEquals(2, crabs);
    }

    @Test public void eachFormationFitsPastLiveTowersOnBothConvertedMaps() {
        for (var map : List.of(RIFT, ABYSS)) {
            var path = new MatchTowerPath();
            for (int side = 0; side < 2; side++) {
                for (int guard = 0; guard < 2; guard++) path.add(map.baseTower(side, guard), () -> true);
                for (int lane : map.activeLanes()) for (int tier = 0; tier < map.laneTowerCount(); tier++)
                    path.add(map.tower(side, lane, tier), () -> true);
            }
            for (int side = 0; side < 2; side++) for (int lane : map.activeLanes()) {
                var route = map.lane(side, lane);
                assertEquals(map.inhibitor(side, lane), route.get(1));
                assertEquals(map.nexus(1 - side), route.getLast());
                var forward = route.get(2).subtract(route.get(1)).normalize();
                var across = new Vec3(-forward.z, 0, forward.x);
                for (int i = 0; i < (map.singleLane() ? 8 : 10); i++) {
                    double file = i < 6 ? (i % 3 - 1) * 1.22 : i == 8 ? -.8 : i == 9 ? .8 : 0;
                    double body = .3 * (i < 3 ? .68 : i < 6 ? .61 : i == 6 ? .88 : 1.13);
                    Vec3 pos = route.get(1).add(forward.scale(4.4 - Math.min(i / 3, 2) * 1.5)).add(across.scale(file));
                    var march = new MatchUnits.LaneMarch(route, file);
                    String label = map.key() + " team " + side + " lane " + lane + " file " + i;
                    int budget = 4000;
                    while (pos.distanceToSqr(route.getLast()) > 4) {
                        march.observe(pos);
                        Vec3 step = path.step(pos, march.goal(pos), .2, 3.15 / 20, body, file, march.heading());
                        if (--budget == 0 || step.horizontalDistanceSqr() < 1e-10 || !march.forwardStep(step))
                            fail(label + " stalled or reversed at " + pos);
                        Vec3 next = pos.add(step);
                        if (!map.inside(next)) fail(label + " left playable area at " + next);
                        if (path.clip(pos, next, body).distanceToSqr(next) > 1e-8)
                            fail(label + " intersected a tower at " + next);
                        for (int x = -1; x <= 1; x += 2) for (int z = -1; z <= 1; z += 2)
                            if (map.wall(next.x + x * body, next.z + z * body)) fail(label + " hit terrain at " + next);
                        pos = next;
                    }
                }
            }
        }
    }
}
