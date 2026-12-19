package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.visual.SkeletonVisuals.PreviewState;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public final class ConditionalSkillPreviewTest {
    private static final Vec3 BASE = new Vec3(7, 64, 3);
    private static final Vec3 FORWARD = new Vec3(0, 0, 1);
    private static final PreviewState NORMAL = new PreviewState(1, key -> 0, key -> false);

    private static JsonObject skill(String hero, String id) throws IOException {
        try (var stream = ConditionalSkillPreviewTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/professions/" + hero + ".json")) {
            assertNotNull(hero, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("skills").getAsJsonObject(id);
        }
    }

    private static GroundSkillGuide guide() { return new GroundSkillGuide(null, null, false, false); }

    private static void ring(GroundSkillGuide guide, Vec3 center, int color, double radius) {
        var parts = guide.geometry().stream().filter(q -> (q.startColor() & 0xffffff) == color).toList();
        assertEquals(radius == 0, parts.isEmpty());
        for (var quad : parts) assertEquals(radius, quad.a().lerp(quad.b(), .5).distanceTo(center), 1e-6);
    }

    @Test public void surgeAlwaysShowsEnemyReachAndAddsHealingOnlyInOwnPool() throws IOException {
        var skill = skill("drowned", "surge");
        assertTrue(TargetCastRules.pointTarget(skill));
        for (boolean pool : new boolean[]{false, true}) {
            var state = new PreviewState(1, key -> key.equals("drowned_surge_v13") ? 1 : 0,
                    key -> pool && key.equals("drowned_tide_v6"));
            var guide = guide();
            state.pointRanges(guide, skill, BASE, skill.get("targetRange").getAsDouble());
            ring(guide, BASE, GroundSkillGuide.CYAN, 8);
            ring(guide, BASE, 0x83ffd2, pool ? 4 : 0);
        }
        var support = skill("silverfish", "sidetrack");
        var guide = guide();
        assertFalse(TargetCastRules.pointTarget(support));
        NORMAL.pointRanges(guide, support, BASE, 0);
        ring(guide, BASE, GroundSkillGuide.CYAN, 0);
        ring(guide, BASE, 0x83ffd2, 5.5);
    }

    private static GroundSkillGuide support(PreviewState state, JsonObject skill, Vec3 center) {
        var guide = guide();
        double radius = skill.getAsJsonObject("area").get("radius").getAsDouble();
        for (var effect : skill.getAsJsonArray("effects"))
            state.allyRange(guide, effect.getAsJsonObject(), BASE, center, radius);
        return guide;
    }

    @Test public void anchorAndWardShowTheScaledTidePoolUnlessPassivesAreBroken() throws IOException {
        var broken = new PreviewState(1, key -> key.equals("break_passive") ? 1 : 0, key -> false);
        for (String id : new String[]{"tines", "shore"}) {
            var skill = skill("drowned", id);
            var pool = skill("drowned", skill.get("linkedPassive").getAsString());
            var active = guide();
            NORMAL.linkedAllyField(active, skill, pool, BASE);
            ring(active, BASE, 0x83ffd2, id.equals("shore") ? 5 : 2.5);
            var suppressed = guide();
            broken.linkedAllyField(suppressed, skill, pool, BASE);
            assertTrue(suppressed.geometry().isEmpty());
        }
    }

    @Test public void sneezeRequiresAllThreeStacksAndRepairRequiresBelowSixtyPercent() throws IOException {
        var sneeze = skill("panda", "sneeze");
        var repair = skill("iron_golem", "repair");
        var other = BASE.add(6, 0, 1);
        for (int stacks : new int[]{0, 1, 2, 3}) {
            var state = new PreviewState(1, key -> key.equals("panda_tai_chi_v6") ? stacks : 0, key -> false);
            ring(support(state, sneeze, other), BASE, 0x83ffd2, stacks == 3 ? 4 : 0);
        }
        for (double hp : new double[]{.599, .6, 1}) {
            var state = new PreviewState(hp, key -> 0, key -> false);
            ring(support(state, repair, other), BASE, 0x83ffd2, hp < .6 ? 5 : 0);
        }
        ring(support(NORMAL, skill("slime", "springboard"), other), other, 0x83ffd2, 2.5);
        assertTrue(support(NORMAL, skill("zombie_villager", "w"), other).geometry().isEmpty());
    }

    private static GroundSkillGuide divide(PreviewState state, JsonObject skill) {
        var guide = guide();
        state.divide(guide, skill, skill.getAsJsonObject("area"), BASE, FORWARD);
        return guide;
    }

    @Test public void sharedNestedDistanceConditionsDrawJustOneDivider() throws IOException {
        for (var row : new String[][]{{"skeleton_horse_rider", "edge", "2.75"}, {"ravager", "poppy", "2.5"},
                {"panda", "nap", "2.8"}}) {
            var expected = guide();
            expected.castRange(BASE, Double.parseDouble(row[2]));
            assertEquals(expected.geometry(), divide(NORMAL, skill(row[0], row[1])).geometry());
        }
        assertEquals(9, NORMAL.boundary(skill("parched", "q")), 0);
        assertEquals(6.5, NORMAL.boundary(skill("skeleton_horse_rider", "scabbard")), 0);
    }

    @Test public void dividingArcsStayInsideTheConeAndPrimedDiagonalCross() throws IOException {
        var sword = divide(NORMAL, skill("zombified_piglin", "sword"));
        assertFalse(sword.geometry().isEmpty());
        for (var quad : sword.geometry()) {
            var delta = quad.a().lerp(quad.b(), .5).subtract(BASE);
            assertEquals(2.5, delta.length(), 1e-6);
            assertTrue(delta.normalize().dot(FORWARD) >= Math.cos(Math.toRadians(42.5)) - 1e-6);
        }
        var cross = skill("charged_creeper", "overload");
        assertTrue(divide(NORMAL, cross).geometry().isEmpty());
        var charged = new PreviewState(1, key -> key.equals("charged_fuse_060") ? 1 : 0, key -> false);
        var active = divide(charged, cross);
        assertFalse(active.geometry().isEmpty());
        for (var quad : active.geometry()) {
            var delta = quad.a().lerp(quad.b(), .5).subtract(BASE);
            assertEquals(1.5, delta.length(), 1e-6);
            assertTrue(Math.abs(Math.abs(delta.x) - Math.abs(delta.z)) / Math.sqrt(2) <= .9 + 1e-6);
        }
    }

    @Test public void grudgeHookRespectsFrontGapAndMaximumTravel() throws IOException {
        var pull = skill("zombified_piglin", "drag").getAsJsonArray("effects").asList().stream()
                .map(e -> e.getAsJsonObject()).filter(e -> e.get("type").getAsString().equals("pull"))
                .findFirst().orElseThrow();
        for (var row : new double[][]{{0, 0}, {1.6, 1.6}, {4, 1.5}, {8.5, 3}}) {
            Vec3 end = PreviewState.pullEnd(pull, BASE, BASE.add(0, 0, row[0]));
            assertEquals(row[1], end.distanceTo(BASE), 1e-6);
        }
    }
}
