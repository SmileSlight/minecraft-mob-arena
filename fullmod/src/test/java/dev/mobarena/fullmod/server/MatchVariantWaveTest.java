package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.Progression;
import dev.mobarena.fullmod.match.MatchMap;
import dev.mobarena.fullmod.match.TowerCollision;
import dev.mobarena.fullmod.server.MatchUnits.MinionLoot;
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
        assertEquals(25 * 20, MatchUnits.wavePeriod(ABYSS, 400));
        assertEquals(6, MatchUnits.wavePlan(ABYSS, 400, 1, false, 0).size());
        assertEquals(7, MatchUnits.wavePlan(ABYSS, 900, 2, false, 0).size());
        assertEquals(7, MatchUnits.wavePlan(ABYSS, 1400, 3, true, 1).size());
        assertEquals(7, MatchUnits.wavePlan(ABYSS, 1900, 4, true, 1).size());
        assertEquals(6, MatchUnits.wavePlan(ABYSS, 2400, 5, false, 0).size());
    }

    @Test public void riftClockSpawnsFirstCannonAtNinetySecondsAndChangesTempoTwice() {
        assertEquals(List.of(0, 1, 2), RIFT.activeLanes());
        assertFalse(RIFT.camps().isEmpty());
        int opening = MatchUnits.firstWave(RIFT);
        assertEquals(30 * 20, opening);
        assertEquals(30 * 20, MatchUnits.wavePeriod(RIFT, opening));
        assertEquals(25 * 20, MatchUnits.wavePeriod(RIFT, 14 * 60 * 20));
        assertEquals(25 * 20, MatchUnits.wavePeriod(RIFT, 25 * 60 * 20));
        assertEquals(20 * 20, MatchUnits.wavePeriod(RIFT, 30 * 60 * 20));
        int time = opening;
        for (int wave = 1; wave <= 3; wave++) {
            var plan = MatchUnits.wavePlan(RIFT, time, wave, false, 0);
            assertEquals(3, plan.melee());
            assertEquals(3, plan.ranged());
            assertEquals(wave == 3 ? 1 : 0, plan.heavy());
            assertEquals(wave == 3 ? 354 : 279, plan.melee() * MinionLoot.FRONT.xp
                    + plan.ranged() * MinionLoot.BACK.xp + plan.heavy() * MinionLoot.HEAVY.xp);
            assertEquals(wave == 3 ? 152 : 102,
                    plan.melee() * MinionLoot.FRONT.gold(time) + plan.ranged() * MinionLoot.BACK.gold(time)
                    + plan.heavy() * MinionLoot.HEAVY.gold(time));
            time += MatchUnits.wavePeriod(RIFT, time);
        }
        assertEquals(50, MinionLoot.HEAVY.gold(179 * 20));
        assertEquals(51, MinionLoot.HEAVY.gold(180 * 20));
        assertEquals(52, MinionLoot.HEAVY.gold(270 * 20));
    }

    @Test public void riftWaveCompositionUsesCannonReplacementsAndThreeInhibitorBonus() {
        assertEquals(new MatchUnits.Wave(3, 3, 0, false), MatchUnits.wavePlan(RIFT, 13 * 60 * 20, 26, false, 0));
        assertEquals(new MatchUnits.Wave(2, 3, 1, false), MatchUnits.wavePlan(RIFT, 14 * 60 * 20, 28, false, 0));
        assertEquals(new MatchUnits.Wave(3, 3, 0, false), MatchUnits.wavePlan(RIFT, 15 * 60 * 20, 29, false, 0));
        assertEquals(new MatchUnits.Wave(3, 3, 1, false), MatchUnits.wavePlan(RIFT, 25 * 60 * 20, 51, false, 0));
        assertEquals(new MatchUnits.Wave(3, 2, 1, false), MatchUnits.wavePlan(RIFT, 30 * 60 * 20, 61, false, 0));
        assertEquals(new MatchUnits.Wave(3, 2, 2, true), MatchUnits.wavePlan(RIFT, 30 * 60 * 20, 62, true, 3));
        assertEquals(7, MatchUnits.wavePlan(RIFT, 3100, 4, true, 2).size());
        assertEquals(8, MatchUnits.wavePlan(RIFT, 3700, 5, true, 3).size());
    }

    @Test public void soloLanesReachTwoOnFirstMeleeOfSecondWaveAndDuosOnThird() {
        for (int players = 1; players <= 2; players++) {
            var ledger = new SeasonRewards();
            var hero = new java.util.UUID(0, players);
            var stats = Progression.fresh();
            int time = MatchUnits.firstWave(RIFT);
            for (int wave = 1; wave <= 2; wave++) {
                var plan = MatchUnits.wavePlan(RIFT, time, wave, false, 0);
                for (int i = 0; i < plan.melee(); i++) {
                    double xp = MatchUnits.sharedXp(RIFT, MinionLoot.FRONT.xp, players);
                    stats = stats.gain(ledger.xp(hero, xp));
                    assertEquals(wave == 2 && (players == 1 || i == 2) ? 2 : 1, stats.level());
                }
                for (int i = 0; i < plan.ranged(); i++)
                    stats = stats.gain(ledger.xp(hero, MatchUnits.sharedXp(RIFT, MinionLoot.BACK.xp, players)));
                if (wave == 1) assertEquals(players == 1 ? 279 : 172, stats.xp());
                time += MatchUnits.wavePeriod(RIFT, time);
            }
            assertEquals(players == 1 ? 278 : 65, stats.xp());
        }
    }

    @Test public void nearbyHeroesShareFractionalXpWithoutLastHitRequirement() {
        assertTrue(MatchUnits.inWaveRange(15 * 15));
        assertFalse(MatchUnits.inWaveRange(Math.nextUp(225d)));
        assertEquals(0, MatchUnits.sharedXp(RIFT, 62, 0), 0);
        assertEquals(62, MatchUnits.sharedXp(RIFT, 62, 1), 0);
        assertEquals(38.44, MatchUnits.sharedXp(RIFT, 62, 2), .0001);
        assertEquals(19.22, MatchUnits.sharedXp(RIFT, 31, 2), .0001);
        assertEquals(46.5, MatchUnits.sharedXp(RIFT, 75, 2), .0001);
        assertEquals(60, MatchUnits.sharedXp(ABYSS, 60, 2), 0);
        assertEquals(28.8, MatchUnits.sharedXp(ABYSS, 60, 5), .0001);
        assertEquals(14.88, MatchUnits.sharedXp(RIFT, 60, 5), .0001);
    }

    @Test public void heraldCanApproachAllLaneTowersOnEitherSide() {
        for (int side = 0; side < 2; side++) for (int lane : RIFT.activeLanes())
            for (int tier = 0; tier < RIFT.laneTowerCount(); tier++) {
                Vec3 home = RIFT.tower(1 - side, lane, tier);
                Vec3 start = MatchUnits.heraldStart(RIFT, side, lane, home);
                assertNotNull(side + "/" + lane + "/" + tier, start);
                assertTrue(start.distanceTo(home) >= 4.99 && start.distanceTo(home) <= 12.01);
                assertFalse(RIFT.wall(start));
                for (Vec3 pos = start; pos.distanceTo(home) > MatchUnits.heraldContact(1.8);
                     pos = pos.add(home.subtract(start).normalize().scale(.5)))
                    for (double x : new double[]{-1.8, 0, 1.8}) for (double z : new double[]{-1.8, 0, 1.8})
                        assertFalse(side + "/" + lane + "/" + tier + " clips at " + pos, RIFT.wall(pos.x + x, pos.z + z));
                for (double radius : new double[] {1, 1.8, 2.5}) {
                    Vec3 stop = TowerCollision.clip(List.of(home), start, home, radius);
                    assertTrue(stop.distanceTo(home) < MatchUnits.heraldContact(radius));
                }
            }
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

    @Test public void simultaneousWavesLeaveSpaceForEveryFileAroundEachNexus() {
        record Body(Vec3 pos, double radius) {}
        record Row(int count, double ahead, double radius) {}
        for (var map : List.of(RIFT, ABYSS)) for (int side = 0; side < 2; side++) {
            for (int breaches = 0; breaches <= map.activeLanes().size(); breaches++) {
                var bodies = new java.util.ArrayList<Body>();
                for (int lane : map.activeLanes()) {
                    boolean breached = map.activeLanes().indexOf(lane) < breaches;
                    var plan = MatchUnits.wavePlan(map, 4 * 60 * 20, 6, breached, breaches);
                    var route = map.lane(side, lane);
                    var rows = List.of(new Row(plan.melee(), MatchUnits.MELEE_START, .3 * .68),
                            new Row(plan.ranged(), MatchUnits.RANGED_START, .3 * .61),
                            new Row(plan.heavy(), MatchUnits.HEAVY_START, .3 * (breached ? 1.13 : .88)));
                    for (var row : rows) for (int i = 0; i < row.count; i++) {
                        var march = new MatchUnits.LaneMarch(route, MatchUnits.rowOffset(row.count, i));
                        Vec3 pos = march.spawnPosition(row.ahead);
                        for (Body other : bodies) {
                            double gap = row.radius + other.radius;
                            assertTrue(map.key() + " overlap " + pos + " and " + other.pos,
                                    Math.abs(pos.x - other.pos.x) >= gap || Math.abs(pos.z - other.pos.z) >= gap);
                        }
                        bodies.add(new Body(pos, row.radius));
                    }
                }
            }
        }
    }

    @Test public void brokenFriendlyInhibitorLeavesAClearExitToLane() {
        var path = new MatchTowerPath();
        for (var map : List.of(RIFT, ABYSS)) for (int side = 0; side < 2; side++) for (int lane : map.activeLanes()) {
            var march = new MatchUnits.LaneMarch(map.lane(side, lane), 0);
            var crystal = map.inhibitor(side, lane);
            var pos = crystal.subtract(march.heading().scale(3));
            var bypass = path.step(pos, march.goal(pos), .2, .15, .21, 0, march.heading(), crystal);
            assertTrue(bypass.dot(march.heading()) < .149);
            var through = path.step(pos, march.goal(pos), .2, .15, .21, 0, march.heading(), null);
            assertEquals(.15, through.dot(march.heading()), 1e-6);
        }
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
                assertEquals(map.nexus(side), route.getFirst());
                assertEquals(map.inhibitor(side, lane), route.get(1));
                assertEquals(map.nexus(1 - side), route.getLast());
                var forward = map.inhibitor(side, lane).subtract(map.nexus(side)).normalize();
                // Paired melee at 14 min, paired casters after 30 min and double super minions.
                record Row(int size, double scale, double ahead) {}
                var rows = new java.util.ArrayList<>(List.of(new Row(3, .68, MatchUnits.MELEE_START), new Row(3, .61, MatchUnits.RANGED_START),
                        new Row(1, .88, MatchUnits.HEAVY_START), new Row(1, 1.13, MatchUnits.HEAVY_START)));
                if (!map.singleLane()) rows.addAll(List.of(new Row(2, .68, MatchUnits.MELEE_START), new Row(2, .61, MatchUnits.RANGED_START),
                        new Row(2, 1.13, MatchUnits.HEAVY_START)));
                for (Row row : rows) for (int i = 0; i < row.size; i++) {
                    double file = MatchUnits.rowOffset(row.size, i);
                    double body = .3 * row.scale;
                    var march = new MatchUnits.LaneMarch(route, file);
                    Vec3 pos = march.spawnPosition(row.ahead);
                    String label = map.key() + " team " + side + " lane " + lane + " " + row + " file " + i;
                    assertEquals(label, forward, march.heading());
                    Vec3 fromBase = pos.subtract(map.nexus(side));
                    assertEquals(label, row.ahead, fromBase.dot(forward), 1e-6);
                    assertTrue(label, fromBase.length() >= 1.75 + body && fromBase.length() < 6);
                    assertFalse(label, map.wall(pos));
                    int budget = 4000;
                    while (pos.distanceToSqr(route.getLast()) > 4) {
                        march.observe(pos);
                        Vec3 step = path.step(pos, march.goal(pos), .2, 3.15 / 20, body, file, march.heading(), route.get(1));
                        if (--budget == 0 || step.horizontalDistanceSqr() < 1e-10 || !march.forwardStep(step))
                            fail(label + " stalled or reversed at " + pos);
                        Vec3 next = pos.add(step);
                        if (next.distanceTo(route.get(1)) < 1.30 + body)
                            fail(label + " intersected the allied inhibitor at " + next);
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
