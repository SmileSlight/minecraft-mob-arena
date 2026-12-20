package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillPresentation;
import dev.mobarena.fullmod.data.TargetCastRules;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class FrontlineInteractionTest {
    private static final Vec3 FORWARD = new Vec3(0, 0, 1);

    private static JsonObject hero(String name) throws IOException {
        try (var stream = FrontlineInteractionTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/professions/" + name + ".json")) {
            assertNotNull(name, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject find(JsonObject skill, String type, String key) {
        return arr(skill, "effects").asList().stream().map(row -> row.getAsJsonObject())
                .filter(e -> type.equals(str(e, "type", "")) && key.equals(str(e, "key", "")))
                .findFirst().orElseThrow();
    }

    private static boolean inside(JsonObject area, double x, double z, double radius) {
        return PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, FORWARD, new Vec3(x, 0, z), radius);
    }

    @Test public void fixedMagmaTrailHasOneWarningAndAllowsLateFirstContact() throws IOException {
        var vent = obj(obj(hero("magma_cube"), "skills"), "vent");
        var area = obj(vent, "area");
        assertEquals("fixed", str(area, "anchor", ""));
        assertEquals("once", str(area, "hit", ""));
        assertEquals("area", FrameProfile.of(vent).windupSource());
        assertEquals(0, SkillPresentation.castWindup(vent));
        assertEquals(6, integer(area, "delay", 0));
        assertEquals(300, FrameProfile.of(vent).windupMs());
        assertEquals(40, integer(area, "duration", 0) - integer(area, "delay", 0));
        assertEquals(1, integer(area, "every", 0));
        assertTrue(inside(area, 1.1, 8.5, 0));
        assertFalse(inside(area, 1.11, 8.5, 0));
        assertFalse(inside(area, 0, 8.51, 0));
        assertEquals(3, arr(vent, "effects").size());
        assertEquals(50, integer(find(vent, "buff", "ignite"), "duration", 0));
        assertTrue(bool(find(vent, "buff", "ignite"), "requireHit", false));
        // A first enemy can cross after an empty owner scan. A second victim shares its refund.
        var reward = find(vent, "resource", "");
        assertEquals(4, integer(reward, "amount", 0) - integer(vent, "cost", 0));
        var gate = obj(reward, "condition");
        assertEquals("level_at_least", str(gate, "type", ""));
        assertEquals("target", str(gate, "subject", ""));
        assertEquals(1, integer(gate, "value", 0));
        assertFalse(ArenaSkills.EffectTarget.eligible(reward, true, false));
        assertTrue(ArenaSkills.EffectTarget.eligible(reward, false, true));
        var owner = new UUID(1, 1);
        assertEquals(ArenaSkills.EffectTarget.once(reward, 2, owner, new UUID(2, 2)),
                ArenaSkills.EffectTarget.once(reward, 2, owner, new UUID(3, 3)));
    }

    @Test public void stickyAndJumpCanLandAtBasicContactOrFurtherWithoutForcingMaxRange() throws IOException {
        var hero = hero("creeper");
        double contact = num(obj(hero, "stats"), "attack_range", 0) + num(obj(hero, "combatRadii"), "hit", 0) + .65;
        var skills = obj(hero, "skills");
        for (String id : java.util.List.of("spark", "leap")) {
            var skill = obj(skills, id);
            var area = obj(skill, "area");
            double range = num(area, "range", 0);
            double radius = num(area, "radius", 0);
            assertEquals(id.equals("spark") ? 7.8 : 5.4, range, .001);
            assertEquals(id.equals("spark") ? 3.1 : 2.6, radius, .001);
            var near = FORWARD.scale(contact);
            assertEquals(near, TargetCastRules.clampGroundPoint(Vec3.ZERO, near, range));
            Vec3 far = TargetCastRules.clampGroundPoint(Vec3.ZERO, FORWARD.scale(12), range);
            assertEquals(range, far.z, .001);
            assertTrue(inside(area, 0, radius, 0));
            assertFalse(inside(area, 0, radius + .01, 0));
        }
        assertEquals(.65, FrameProfile.of(obj(skills, "spark")).windupMoveSpeedMult(), .001);
        assertEquals(1, FrameProfile.of(obj(skills, "leap")).windupMoveSpeedMult(), .001);
    }

    @Test public void ravagerConeTradesSideCoverageForStraightAheadContact() throws IOException {
        var hero = hero("ravager");
        var cone = obj(obj(obj(hero, "skills"), "uppercut"), "area");
        double reach = num(obj(hero, "stats"), "attack_range", 0) + num(obj(hero, "combatRadii"), "hit", 0);
        assertEquals(3.8, num(cone, "length", 0), 1e-8);
        for (double victim : new double[] {.55, .65, .8}) {
            assertTrue(inside(cone, 0, reach + victim, victim));
            assertFalse(inside(cone, 0, reach + victim + .01, victim));
        }
        assertFalse(inside(cone, 2, 3, 0));
    }

    @Test public void slimeMainLandingCoversTheCenterGapWithoutBoostingFiveFragments() throws IOException {
        var skills = obj(hero("slime"), "skills");
        var main = obj(skills, "quiver");
        var split = obj(obj(main, "v9"), "splitSlam");
        var timeline = new V9RoleBRuntime.SplitTimeline(Vec3.ZERO, FORWARD, split, 0);
        assertEquals(5, timeline.flightPlans().size());
        for (var fragment : timeline.flightPlans())
            assertEquals(.7, fragment.center().horizontalDistance() - fragment.radius(), .00001);
        assertEquals(.4, num(find(main, "damage", "magic"), "centerDamageBonus", 0), .00001);
        assertFalse(find(obj(skills, "quiver_fragment"), "damage", "magic").has("centerDamageBonus"));
        assertEquals(42, integer(obj(split, "bonus"), "amount", 0) + 2 * integer(obj(split, "bonus"), "perRank", 0));
    }
}
