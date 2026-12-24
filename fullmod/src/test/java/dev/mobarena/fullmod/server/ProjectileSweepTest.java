package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static dev.mobarena.fullmod.server.ProjectileRules.BodyContact.*;
import static org.junit.Assert.*;

public final class ProjectileSweepTest {
    private static void hostileShot(String name, ProjectileRules rules) {
        assertTrue(name, rules.blockByWalls());
        for (boolean player : new boolean[]{true, false}) {
            assertEquals(name, PASS, rules.contact(player, false, true));
            assertEquals(name, PASS, rules.contact(player, false, false));
            assertEquals(name, HIT, rules.contact(player, true, false));
        }
    }

    private JsonObject heroes() throws IOException {
        try (var in = getClass().getResourceAsStream("/data/mobarena/mobarena/catalog/default.json")) {
            assertNotNull(in);
            return obj(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject(), "professions");
        }
    }

    @Test public void everyRangedWeaponAndOffensiveMissilePassesAlliedHeroesAndUnits() throws IOException {
        var heroes = heroes();
        int ranged = 0, moving = 0, rescues = 0, objects = 0;
        for (var row : heroes.entrySet()) {
            var hero = row.getValue().getAsJsonObject();
            var weapon = obj(hero, "weapon");
            if ("ranged".equals(str(weapon, "mode", ""))) {
                hostileShot(row.getKey(), ProjectileRules.of(weapon, true));
                ranged++;
            }
            for (var ability : obj(hero, "skills").entrySet()) {
                String name = row.getKey() + "/" + ability.getKey();
                var skill = ability.getValue().getAsJsonObject();
                var area = obj(skill, "area");
                if (Set.of("projectile", "path").contains(str(area, "anchor", ""))) {
                    var rules = ProjectileRules.of(area, false);
                    boolean rescue = arr(skill, "effects").asList().stream()
                            .anyMatch(item -> "ally".equals(str(item.getAsJsonObject(), "target", "")));
                    if (rescue) {
                        assertTrue(name, rules.blockByWalls());
                        assertTrue(name, rules.stopsAfter(0));
                        assertEquals(name, HIT, rules.contact(true, false, true));
                        assertEquals(name, HIT, rules.contact(true, true, false));
                        assertEquals(name, PASS, rules.contact(false, false, false));
                        rescues++;
                    } else {
                        hostileShot(name, rules);
                        moving++;
                    }
                }
                for (var item : arr(skill, "effects")) {
                    var effect = item.getAsJsonObject();
                    if (!"object".equals(str(effect, "type", "")) ||
                            !Set.of("tear", "feint", "salvo", "bank").contains(str(effect, "key", ""))) continue;
                    hostileShot(name, ProjectileRules.of(obj(effect, "object"), true));
                    objects++;
                }
            }
        }
        assertEquals("ranged weapons", 20, ranged);
        assertEquals("hostile projectiles and paths", 12, moving);
        assertEquals("rescue projectiles", 1, rescues);
        assertEquals("hostile projectile objects", 0, objects);
        // Lances, ricochets and prisms use directed line fields, never the ordinary missile sweep.
        for (String name : Set.of("stray/pierce_lance", "stray/permafrost_chain",
                "parched/ricochet_slug", "illusioner/pierce_prism")) {
            String[] parts = name.split("/");
            var spell = obj(obj(obj(heroes, parts[0]), "skills"), parts[1]);
            var field = obj(spell, "area");
            assertEquals(name, "line", str(field, "shape", ""));
            assertEquals(name, "fixed", str(field, "anchor", ""));
            assertFalse(name, field.has("projectile"));
            assertFalse(name, field.has("ricochet"));
            assertEquals(name, "once", str(field, "hit", ""));
        }
        var prism = obj(obj(obj(obj(heroes, "endermite"), "skills"), "e"), "area");
        assertEquals("line", str(prism, "shape", ""));
        assertEquals("fixed", str(prism, "anchor", ""));
        assertTrue(SkillShapeGeometry.chainsOnlyOnContact(prism));
        assertTrue(bool(obj(prism, "ricochet"), "enemyPriority", false));
        var pillager = obj(heroes, "pillager");
        var finale = ProjectileRules.of(obj(obj(pillager, "pillager"), "finale"), false);
        hostileShot("pillager/finale", finale);
        assertTrue(finale.stopsAfter(0));
        hostileShot("pillager/curtain_salvo", ProjectileRules.of(obj(obj(obj(pillager, "skills"), "curtain_salvo"), "salvo"), true));
    }

    @Test public void actorExclusionsCanBlockOnlyHostileBodies() {
        var hostile = new ProjectileRules(true, true, true, false, false, false, 0, 1);
        assertEquals(PASS, hostile.contact(false, false, true));
        assertEquals(BLOCK, hostile.contact(false, true, false));
        assertEquals(HIT, hostile.contact(true, true, false));
        var excludedPass = new ProjectileRules(true, true, true, false, true, true, 0, 1);
        assertEquals(PASS, excludedPass.contact(false, true, false));
        assertEquals(PASS, excludedPass.contact(false, false, true));
        assertEquals(HIT, excludedPass.contact(true, false, true));
    }

    private static boolean touches(Vec3 from, Vec3 to, double x, double z, double radius) {
        return Double.isFinite(PlanarGeometry.segmentContact(from.x, from.z, to.x, to.z, x, z, radius));
    }

    @Test public void grazingBoltKeepsAllSubstepsAtTheAuthoredPulseAndStopsAtPreviewRange() throws IOException {
        var area = obj(obj(obj(obj(heroes(), "piglin"), "skills"), "bolt"), "area");
        double speed = num(area, "speed", 0), radius = num(area, "radius", 0) + .65;
        int duration = integer(area, "duration", 0);
        assertEquals(11, speed * (duration - 1), 1e-9);
        // Only the first third overlaps this target. Sampling just the end of the tick misses it.
        double x = speed * .30, z = radius - .0005;
        assertFalse(touches(Vec3.ZERO, Vec3.ZERO, x, z, radius));
        assertFalse(touches(new Vec3(speed / 3, 0, 0), new Vec3(speed, 0, 0), x, z, radius));
        for (int scale : new int[]{1, 3, 6}) {
            int until = ProjectileRules.flightTicks(duration, scale);
            int lastScan = 0, contacts = 0;
            Vec3 center = Vec3.ZERO, previous = center;
            for (int now = 1; now < until; now++) {
                previous = ProjectileRules.sweepOrigin(previous, center, true, lastScan, now);
                center = center.add(speed / scale, 0, 0);
                if (now % scale != 0 && !ProjectileRules.endsSegment(false, false, now, until)) continue;
                assertEquals(lastScan + scale, now);
                assertEquals(speed * lastScan / scale, previous.x, 1e-9);
                if (touches(previous, center, x, z, radius)) {
                    assertEquals(scale, now);
                    contacts++;
                }
                assertFalse(touches(previous, center, 11 + radius + .001, 0, radius));
                lastScan = now;
            }
            assertEquals(1, contacts);
            assertEquals(11, center.x, 1e-9);
            assertEquals(1, ProjectileRules.flightTicks(1, scale));
        }
    }

    @Test public void wallAndFiniteEndpointFlushWithoutExtendingBeyondContact() {
        Vec3 start = Vec3.ZERO, partial = new Vec3(.4, 0, 0);
        Vec3 clipped = ArenaGeometry.beforeWall(partial, new Vec3(.7, 0, 0));
        Vec3 from = ProjectileRules.sweepOrigin(start, partial, true, 0, 2);
        assertFalse(ProjectileRules.endsSegment(false, false, 1, 25));
        assertTrue(ProjectileRules.endsSegment(false, false, 2, 3));
        assertTrue(touches(from, clipped, .2, .05, .05));
        assertTrue(touches(from, clipped, .68, 0, .01));
        assertFalse(touches(from, clipped, .71, 0, .01));
    }

    @Test public void redirectsAndPathVerticesSeparateOutgoingAndReturnLegs() {
        Vec3 turn = new Vec3(.52, 0, 0);
        assertTrue(ProjectileRules.endsSegment(true, false, 2, 6));
        assertTrue(ProjectileRules.endsSegment(false, true, 2, 6));
        Vec3 from = ProjectileRules.sweepOrigin(Vec3.ZERO, turn, true, 2, 3);
        assertEquals(turn, from);
        assertTrue(touches(from, new Vec3(.3, 0, 0), .4, 0, .05));
        assertFalse(touches(from, new Vec3(.3, 0, 0), .1, 0, .05));
        assertEquals(turn, ProjectileRules.sweepOrigin(Vec3.ZERO, turn, false, Long.MIN_VALUE, 2));
    }
}
