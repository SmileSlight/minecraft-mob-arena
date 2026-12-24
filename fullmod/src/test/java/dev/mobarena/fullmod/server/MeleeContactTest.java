package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.CaveSpiderBite;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.data.DataJson.*;
import static org.junit.Assert.*;

public final class MeleeContactTest {
    private static final Vec3 FACING = new Vec3(1, 0, 0);

    private JsonObject skill(String key) throws IOException {
        int split = key.indexOf('.');
        String path = "/data/mobarena/mobarena/professions/" + key.substring(0, split) + ".json";
        try (var in = getClass().getResourceAsStream(path)) {
            assertNotNull(key, in);
            var hero = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            return obj(obj(hero, "skills"), key.substring(split + 1));
        }
    }

    private static boolean hits(JsonObject area, double forward, double side, double body) {
        var center = SkillShapeGeometry.fixedCenter(area, Vec3.ZERO, FACING);
        return PlanarGeometry.inside(area, center, center, FACING, new Vec3(forward, 0, side), body);
    }

    @Test public void fullSweepsCoverTheWielderButKeepTheOldOuterEdge() throws IOException {
        for (String key : List.of("wither_skeleton.edge", "evoker.e")) {
            var area = obj(skill(key), "area");
            double extent = key.startsWith("evoker") ? 3.3 : 3.4;
            assertTrue(key, hits(area, 0, 0, 0));
            assertTrue(key, hits(area, -.75, 0, .35));
            assertTrue(key, hits(area, 0, 1, .35));
            assertTrue(key, hits(area, extent + .35, 0, .35));
            assertFalse(key, hits(area, extent + .36, 0, .35));
            assertEquals("once", str(area, "hit", ""));
        }
    }

    @Test public void closeQuartersIncludeContactFromAllSidesWithoutIncreasingReach() throws IOException {
        for (String key : List.of("bee.sting", "camel_husk.q", "camel_husk.e", "cave_spider.pinch",
                "ender_dragon.landed_jaws", "endermite.q", "giant.q", "giant.r", "hoglin.q", "hoglin.w",
                "husk.q", "iron_golem.uppercut", "killer_rabbit.grove", "magma_cube.splash", "mutant_zombie.lunge",
                "panda.roll", "piglin_brute.axe", "ravager.uppercut", "ravager.repair", "ravager.watch",
                "vindicator.q", "vindicator.w", "vindicator.r", "wither_skeleton.parry_counter",
                "zoglin.q", "zombie_horse.w", "zombified_piglin.sword")) {
            var area = obj(skill(key), "area");
            double radius = num(area, "startSweepRadius", 0);
            assertTrue(key, radius >= .6 && radius <= .9);
            assertTrue(key, hits(area, 0, 0, 0));
            assertTrue(key, hits(area, 0, -radius, 0));
            assertTrue(key, hits(area, -radius - .35, 0, .35));
            assertFalse(key, hits(area, -radius - .36, 0, .35));
            assertFalse(key, hits(area, num(area, "length", 5) + .36, 0, .35));
        }
    }

    @Test public void magmaEllipseKeepsItsOffsetAndDoesNotShiftTheContactCircle() throws IOException {
        var area = obj(skill("magma_cube.splash"), "area");
        assertTrue(hits(area, -.9, 0, 0));
        assertTrue(hits(area, 2.6, 1.5, 0));
        assertFalse(hits(area, 2.6, 1.51, 0));
        assertTrue(hits(area, 5.2, 0, 0));
        assertFalse(hits(area, 5.21, 0, .35));
    }

    @Test public void pandaBackContactCannotProcTheTrueDamageStripe() throws IOException {
        var e = skill("panda.sneeze").getAsJsonArray("effects").get(0).getAsJsonObject();
        double r = num(e, "startSweepRadius", 0);
        assertEquals("true", V19SignatureMechanics.punchContact(FACING, new Vec3(1, 0, 0), 4.8, 2.8, r, .35));
        assertEquals("physical", V19SignatureMechanics.punchContact(FACING, new Vec3(-1, 0, 0), 4.8, 2.8, r, .35));
        assertNull(V19SignatureMechanics.punchContact(FACING, new Vec3(-1.26, 0, 0), 4.8, 2.8, r, .35));
    }

    @Test public void biteDoesNotJumpThroughAnOverlappingTarget() {
        assertEquals(0, CaveSpiderBite.limit(Vec3.ZERO, FACING, 3, Vec3.ZERO, .35), 0);
        assertEquals(0, CaveSpiderBite.limit(Vec3.ZERO, FACING, 3, new Vec3(-.1, 0, .1), .35), 0);
        assertEquals(3, CaveSpiderBite.limit(Vec3.ZERO, FACING, 3, new Vec3(-2, 0, 0), .35), 0);
    }

    @Test public void windupTracksOnlyDelayedSwingsAndLeavesRangedAndTravelOriginsAlone() throws IOException {
        for (String key : List.of("wither_skeleton.edge", "evoker.e", "iron_golem.uppercut", "magma_cube.splash",
                "cave_spider.pinch")) {
            var skill = skill(key);
            assertTrue(key, SkillShapeGeometry.followsMeleeWindup(skill, obj(skill, "area")));
        }
        for (String key : List.of("skeleton.shaft", "skeleton.palisade", "spider.pounce",
                "skeleton_horse_rider.sentence", "bee.sting")) {
            var skill = skill(key);
            assertFalse(key, SkillShapeGeometry.followsMeleeWindup(skill, obj(skill, "area")));
        }
        assertFalse(hits(obj(skill("skeleton.palisade"), "area"), -.7, 0, .35));
    }
}
