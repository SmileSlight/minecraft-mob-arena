package dev.mobarena.fullmod.data;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.junit.Assert.*;

public final class AutoTargetRulesTest {
    @BeforeClass public static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test public void onlyMarkedSnowGolemsGainMonsterTargeting() {
        assertTrue(AutoTargetRules.monsterOrDummy(EntityType.SNOW_GOLEM, true));
        assertFalse(AutoTargetRules.monsterOrDummy(EntityType.SNOW_GOLEM, false));
        assertTrue(AutoTargetRules.monsterOrDummy(EntityType.ZOMBIE, false));
        for (boolean marked : new boolean[]{false, true}) {
            assertFalse(AutoTargetRules.monsterOrDummy(EntityType.COW, marked));
            assertFalse(AutoTargetRules.monsterOrDummy(EntityType.PLAYER, marked));
        }
    }

    @Test public void caveSpiderStopsBeforeTheTrainingDummyAtAttackRange() throws IOException {
        try (var in = getClass().getResourceAsStream("/data/mobarena/mobarena/professions/cave_spider.json")) {
            assertNotNull(in);
            var hero = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            var bite = hero.getAsJsonObject("skills").getAsJsonObject("pinch");
            var area = bite.getAsJsonObject("area");
            var heading = new Vec3(0, 0, -1);
            var target = heading.scale(1.95);
            double radius = EntityType.SNOW_GOLEM.getWidth() * .5;
            double full = 2.5;
            assertEquals(0.0, TargetCastRules.landingDistance(bite), 0);
            var beyond = heading.scale(full);
            // The landing contact circle can catch a slightly overshot dummy. It must
            // not allow a 2.5m dash itself to pass through that dummy.
            assertTrue(PlanarGeometry.inside(area, beyond, beyond, heading, target, radius));
            assertFalse(PlanarGeometry.inside(area, beyond, beyond, heading, Vec3.ZERO, radius));

            double travel = AutoTargetRules.monsterOrDummy(EntityType.SNOW_GOLEM, true)
                    ? CaveSpiderBite.limit(Vec3.ZERO, heading, full, target, radius) : full;
            assertEquals(1.30, travel, .001);
            var landing = heading.scale(travel);
            assertTrue(PlanarGeometry.inside(area, landing, landing, heading, target, radius));
            assertFalse(PlanarGeometry.inside(area, landing, landing, heading, Vec3.ZERO, radius));
        }
    }
}
