package dev.mobarena.fullmod;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.CaveSpiderBite;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.TargetCastRules;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class TargetCastRulesTest {
    private static JsonObject skill(String hero, String id) throws IOException {
        String path = "/data/mobarena/mobarena/professions/" + hero + ".json";
        try (var stream = TargetCastRulesTest.class.getResourceAsStream(path)) {
            assertNotNull(path, stream);
            var reader = new InputStreamReader(stream, StandardCharsets.UTF_8);
            return JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("skills").getAsJsonObject(id);
        }
    }

    @Test public void onlyNondirectionalSelfEffectsFireOnPress() throws IOException {
        assertTrue(TargetCastRules.instantSelf(skill("blaze", "stoke")));
        assertTrue(TargetCastRules.instantSelf(skill("ghast", "updraft")));
        assertFalse(TargetCastRules.instantSelf(skill("piglin_brute", "stride")));
        assertFalse(TargetCastRules.instantSelf(skill("phantom", "climb")));
        assertFalse(TargetCastRules.instantSelf(skill("wither_skeleton", "sidestep")));
        assertFalse(TargetCastRules.instantSelf(skill("stray", "iceblind")));
        assertFalse(TargetCastRules.instantSelf(skill("ghast", "tear")));
    }

    @Test public void takeoffEffectsDoNotRedirectEscapeOrLockOntoVictims() throws IOException {
        var kick = skill("killer_rabbit", "sneeze");
        assertTrue(TargetCastRules.freeTakeoff(kick));
        assertFalse(TargetCastRules.pointTarget(kick));
        assertFalse(TargetCastRules.groundPoint(kick));
        assertEquals(0, TargetCastRules.landingDistance(kick), 0);
        assertTrue(TargetCastRules.freeTakeoff(skill("spider_jockey", "draw")));
        assertFalse(TargetCastRules.freeTakeoff(skill("drowned", "riptide")));
        assertEquals(3.8, TargetCastRules.landingDistance(skill("killer_rabbit", "roll")), 1e-8);
        assertEquals(7.15, TargetCastRules.landingDistance(skill("magma_cube", "spring")), 1e-8);
        assertEquals(0, TargetCastRules.landingDistance(skill("slime", "body_slam")), 0);
    }

    @Test public void biteConeStartsAfterThePounceAndCanMoveBackIntoContact() throws IOException {
        var bite = skill("cave_spider", "pinch");
        var area = bite.getAsJsonObject("area");
        double distance = TargetCastRules.landingDistance(bite);
        assertEquals(2.5, distance, 0);
        Vec3 forward = new Vec3(0, 0, 1), landing = forward.scale(distance);
        assertTrue(PlanarGeometry.inside(area, landing, landing, forward, forward.scale(5.89), 0));
        assertFalse(PlanarGeometry.inside(area, landing, landing, forward, forward.scale(5.91), 0));
        assertFalse(PlanarGeometry.inside(area, landing, landing, forward, forward, 0));
        assertEquals(0, CaveSpiderBite.limit(Vec3.ZERO, forward, distance, forward, .65), 0);
        assertTrue(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, forward, forward, 0));
    }

    @Test public void marksGatePursuitButDoNotGateSonicOrTheFirstGrudge() throws IOException {
        var pursue = skill("warden", "pursue");
        assertTrue(TargetCastRules.pointTarget(pursue));
        assertEquals(1, pursue.getAsJsonObject("condition").get("value").getAsInt());
        var sonic = skill("warden", "sonic");
        assertFalse(TargetCastRules.pointTarget(sonic));
        assertFalse(sonic.has("requireInitialTarget") && sonic.get("requireInitialTarget").getAsBoolean());
        assertEquals("ignore", sonic.getAsJsonObject("area").get("occlusion").getAsString());
        var drag = skill("zombified_piglin", "drag");
        assertTrue(TargetCastRules.pointTarget(drag));
        assertFalse(drag.has("condition"));
    }

    @Test public void filledIceFieldKeepsItsAimPointWhileHollowRingsUseTheirBand() throws IOException {
        var ice = skill("stray", "thaw");
        assertTrue(TargetCastRules.groundPoint(ice));
        var area = ice.getAsJsonObject("area");
        assertEquals(0, TargetCastRules.groundAimOffset(area), 0);
        area.addProperty("shape", "ring");
        area.addProperty("innerRadius", 0);
        assertEquals(0, TargetCastRules.groundAimOffset(area), 0);
        area.addProperty("innerRadius", 2);
        assertEquals(3, TargetCastRules.groundAimOffset(area), 0);
        area.addProperty("centerRadius", 1);
        assertEquals(0, TargetCastRules.groundAimOffset(area), 0);
    }

    @Test public void salvoUsesMissileReachIndependentlyOfItsOpeningKnockback() throws IOException {
        var salvo = skill("ghast", "salvo");
        assertEquals(3, salvo.getAsJsonObject("area").get("radius").getAsDouble(), 0);
        assertEquals(24, salvo.getAsJsonArray("effects").asList().stream()
                .mapToDouble(effect -> TargetCastRules.missileRange(effect.getAsJsonObject())).max().orElseThrow(), 0);
        assertEquals(10, TargetCastRules.missileRange(skill("ghast", "tear").getAsJsonArray("effects").get(0).getAsJsonObject()), 0);
    }
}
