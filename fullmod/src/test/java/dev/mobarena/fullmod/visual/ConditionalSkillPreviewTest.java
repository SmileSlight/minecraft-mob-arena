package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.data.SkillAimProfile;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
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

    @Test public void surgeAndSignatureDefensesShowTheirOwnAllyRanges() throws IOException {
        var surge = skill("drowned", "surge");
        assertFalse(TargetCastRules.pointTarget(surge));
        assertFalse(TargetCastRules.directionalCursor(surge));
        assertEquals(4.8, surge.getAsJsonObject("area").get("radius").getAsDouble(), 1e-6);
        ring(support(NORMAL, surge, BASE), BASE, 0x83ffd2, 5);
        ring(support(NORMAL, skill("breeze", "w"), BASE), BASE, 0x83ffd2, 2.8);
        ring(support(NORMAL, skill("evoker", "r"), BASE.add(4, 0, 0)), BASE, 0x83ffd2, 7.5);
        for (var row : new String[][]{{"camel_husk", "w", "4.5"}, {"iron_golem", "poppy", "6.5"}}) {
            var guide = guide();
            NORMAL.pointRanges(guide, skill(row[0], row[1]), BASE, 0);
            ring(guide, BASE, 0x83ffd2, Double.parseDouble(row[2]));
            ring(guide, BASE, GroundSkillGuide.CYAN, 0);
        }
    }

    @Test public void parasiteOnlyDetachesDuringTheRecastWindow() throws IOException {
        var attach = skill("endermite", "w");
        assertTrue(TargetCastRules.pointTarget(attach));
        assertEquals(4.5, attach.get("targetRange").getAsDouble(), 1e-6);
        assertEquals(0, SkillAimProfile.stageMovement("endermite", attach, 0), 0);
        assertEquals(2.1, SkillAimProfile.stageMovement("endermite", attach, 1), 1e-6);
        assertEquals(0, SkillAimProfile.stageMovement("magma_cube", skill("magma_cube", "spring"), 1), 0);
    }

    @Test public void onlyTheFirstSpiderDecoyCastRetreatsAlongTheCursorAxis() throws IOException {
        var molt = skill("spider", "molt");
        assertFalse(TargetCastRules.instantSelf(molt));
        assertEquals(-3.2, SkillAimProfile.stageMovement("spider", molt, 0), 1e-6);
        assertEquals(0, SkillAimProfile.stageMovement("spider", molt, 1), 0);
        assertEquals(0, SkillAimProfile.stageMovement("illusioner", skill("illusioner", "w"), 0), 0);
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

    @Test public void punchAndPalisadeDrawTheirTrueWidthAndPulseBounds() throws IOException {
        var effect = skill("panda", "sneeze").getAsJsonArray("effects").get(0).getAsJsonObject();
        var punch = guide();
        PreviewState.punch(punch, effect, BASE, FORWARD);
        assertTrue(hasEdge(punch, 1.4, 4.8));
        assertTrue(hasEdge(punch, .672, 0));
        assertTrue(hasEdge(punch, -.672, 0));
        var bone = guide();
        PreviewState.advancingBox(bone, skill("skeleton", "palisade").getAsJsonObject("area"), BASE, FORWARD);
        for (double z : new double[]{4.2, 6.7, 9.2, 11.7}) assertTrue(hasEdge(bone, 1.8, z));
    }

    private static boolean hasEdge(GroundSkillGuide guide, double x, double z) {
        Vec3 corner = BASE.add(x, 0, z);
        return guide.geometry().stream().anyMatch(q -> q.a().lerp(q.b(), .5).distanceToSqr(corner) < 1e-8
                || q.c().lerp(q.d(), .5).distanceToSqr(corner) < 1e-8);
    }

    @Test public void repairHealsTheCasterAndGroundSupportUsesThePickedCenter() throws IOException {
        var repair = skill("iron_golem", "repair");
        var other = BASE.add(6, 0, 1);
        for (double hp : new double[]{.599, .6, 1}) {
            var state = new PreviewState(hp, key -> 0, key -> false);
            ring(support(state, repair, other), BASE, 0x83ffd2, 0);
        }
        var pad = guide();
        pad.allyRange(other, 2.5); // Shield near the landing point.
        pad.allyRange(BASE, 4.5); // Haste near the caster.
        assertEquals(pad.geometry(), support(NORMAL, skill("slime", "springboard"), other).geometry());
        ring(support(NORMAL, skill("zombie_villager", "w"), other), other, 0x83ffd2, 2.8);
    }

    private static GroundSkillGuide divide(PreviewState state, JsonObject skill) {
        var guide = guide();
        state.divide(guide, skill, skill.getAsJsonObject("area"), BASE, FORWARD);
        return guide;
    }

    @Test public void sharedNestedDistanceConditionsDrawJustOneDivider() throws IOException {
        var expected = guide();
        expected.castRange(BASE, 2.8);
        assertEquals(expected.geometry(), divide(NORMAL, skill("panda", "nap")).geometry());
        // These use a real inner hole or a single uniform disc; no stale distance threshold.
        assertTrue(divide(NORMAL, skill("skeleton_horse_rider", "edge")).geometry().isEmpty());
        assertTrue(divide(NORMAL, skill("ravager", "poppy")).geometry().isEmpty());
        assertEquals(0, NORMAL.boundary(skill("parched", "q")), 0);
        assertEquals(6, NORMAL.boundary(skill("skeleton_horse_rider", "scabbard")), 0);
    }

    @Test public void dividingArcsStayInsideTheConeAndChargedShot() throws IOException {
        assertTrue(divide(NORMAL, skill("zombified_piglin", "sword")).geometry().isEmpty());
        var sword = divide(NORMAL, skill("vindicator", "q"));
        assertFalse(sword.geometry().isEmpty());
        for (var quad : sword.geometry()) {
            var delta = quad.a().lerp(quad.b(), .5).subtract(BASE);
            assertEquals(2.2, delta.length(), 1e-6);
            assertTrue(delta.normalize().dot(FORWARD) >= Math.cos(Math.toRadians(50)) - 1e-6);
        }
        var shot = skill("parched", "q");
        for (int held : new int[]{0, 8, 9, 13, 26, 40}) {
            var state = new PreviewState(1, key -> 0, key -> false, held);
            var area = SkillAimProfile.chargedArea(shot, held);
            double progress = Math.min(held / 26d, 1);
            assertEquals(7.5 + 9 * progress, SkillAimProfile.fieldReach(shot, area), 1e-6);
            assertEquals(1.15 - .2 * progress, area.get("width").getAsDouble(), 1e-6);
            assertEquals(held >= 9 ? 8.5 : 0, state.boundary(shot), 0);
            var active = guide();
            state.divide(active, shot, area, BASE, FORWARD);
            assertEquals(held < 9, active.geometry().isEmpty());
            for (var quad : active.geometry()) {
                var delta = quad.a().lerp(quad.b(), .5).subtract(BASE);
                assertEquals(8.5, delta.length(), 1e-6);
                assertTrue(Math.abs(delta.x) <= area.get("radius").getAsDouble() + 1e-6);
            }
        }
        var salvo = skill("parched", "r");
        assertEquals(19, SkillAimProfile.fieldReach(salvo, salvo.getAsJsonObject("area")), 0);
        assertEquals(3, salvo.getAsJsonObject("recast").get("count").getAsInt());
    }

    @Test public void chainStartsAtTheFirstVictimThenHopsBetweenDistinctVisibleCenters() {
        assertTrue(SkillAimProfile.lightningContact(8.2, .65, 9.75 * 9.75));
        assertFalse(SkillAimProfile.lightningContact(8.2, .65, 9.76 * 9.76));
        var actors = new java.util.ArrayList<SkillShapeGeometry.Candidate>();
        for (int i = 0; i < 5; i++)
            actors.add(new SkillShapeGeometry.Candidate(10 + i, BASE.add(4 * i, 0, 5), .65));
        var lightning = SkillShapeGeometry.contactPath(BASE, BASE.add(0, 0, 8.2), .9, 4.6,
                actors, (a, b) -> SkillShapeGeometry.Clip.miss(b)).segments();
        assertEquals(java.util.List.of(10, 11, 12, 13), lightning.stream().map(SkillShapeGeometry.Segment::target).toList());
        assertEquals(5 - 1.55, lightning.getFirst().to().distanceTo(BASE), 1e-6);
        assertEquals(actors.getFirst().center(), lightning.get(1).from());
        var blocked = SkillShapeGeometry.contactPath(BASE, BASE.add(0, 0, 8.2), .9, 4.6, actors,
                (a, b) -> b.x > BASE.x ? new SkillShapeGeometry.Clip(a.lerp(b, .5), Vec3.ZERO, true)
                        : SkillShapeGeometry.Clip.miss(b));
        assertEquals(1, blocked.segments().size());
        var orb = SkillShapeGeometry.contactPath(BASE, BASE.add(0, 0, 9.5), .65, 0, actors,
                (a, b) -> SkillShapeGeometry.Clip.miss(b));
        assertEquals(3.7, orb.length(), 1e-6);
        var tnt = SkillShapeGeometry.contactPath(BASE, BASE.add(0, 0, 7.8), .7, 0, actors,
                (a, b) -> new SkillShapeGeometry.Clip(BASE.add(0, 0, 3), Vec3.ZERO, true));
        assertEquals(-1, tnt.segments().getFirst().target());
        assertEquals(3, tnt.length(), 1e-6);
    }

    @Test public void airborneDragonProjectileHasBoundedGeometryAtTheTrackedPoint() {
        var geometry = new GpuSkillFx.Geometry(BASE.add(0, 4, -6));
        Page1HeroVisuals.dragonBasic(geometry, BASE, FORWARD, .5);
        assertTrue(geometry.quads.size() >= 6 && geometry.quads.size() <= 20);
        int count = geometry.quads.size();
        geometry.limit = count;
        Page1HeroVisuals.dragonBasic(geometry, BASE, FORWARD, 1.5);
        assertEquals(count, geometry.quads.size());
    }

    @Test public void mirrorsShootThroughTheirSharedCursorAndHotPowderChangesOnlyOrdinaryBlasts() throws IOException {
        var focus = BASE.add(0, 0, 3);
        for (var origin : java.util.List.of(BASE, BASE.add(2, 0, 1), BASE.add(-4, 0, 0))) {
            var ray = SignaturePreviews.mirrorEnd(origin, focus, FORWARD, 9.5).subtract(origin);
            assertEquals(9.5, ray.length(), 1e-6);
            assertEquals(1, ray.normalize().dot(focus.subtract(origin).normalize()), 1e-6);
        }
        for (var row : new String[][]{{"creeper", "spark", "3.1", "3.55"}, {"creeper", "overload", "4.8", "5.3"},
                {"charged_creeper", "overload", "4.6", "4.6"}}) {
            var effect = skill(row[0], row[1]).getAsJsonArray("effects").get(0).getAsJsonObject();
            assertEquals(Double.parseDouble(row[2]), SkillAimProfile.blastRadius(effect, 49.9), 1e-6);
            assertEquals(Double.parseDouble(row[3]), SkillAimProfile.blastRadius(effect, 50), 1e-6);
        }
    }

    @Test public void grudgeHookRespectsFrontGapAndMaximumTravel() throws IOException {
        var pull = skill("zombified_piglin", "drag").getAsJsonArray("effects").asList().stream()
                .map(e -> e.getAsJsonObject()).filter(e -> e.get("type").getAsString().equals("pull"))
                .findFirst().orElseThrow();
        assertFalse(pull.has("condition"));
        assertEquals(1.2, PreviewState.pullEnd(pull, BASE, BASE.add(0, 0, 8.5)).distanceTo(BASE), 1e-6);
        pull.addProperty("maxPullDistance", 5.5);
        pull.addProperty("toCasterFront", 1.5);
        for (var row : new double[][]{{0, 0}, {1.6, 1.6}, {4, 1.5}, {8.5, 3}}) {
            Vec3 end = PreviewState.pullEnd(pull, BASE, BASE.add(0, 0, row[0]));
            assertEquals(row[1], end.distanceTo(BASE), 1e-6);
        }
    }

    @Test public void enemyChainReservesExtraLengthForRefraction() throws IOException {
        for (var row : new String[][]{{"endermite", "e", "8.8", "12"},
                {"guardian", "prism", "16", "16"}}) {
            var skill = skill(row[0], row[1]);
            var area = skill.getAsJsonObject("area");
            double first = Double.parseDouble(row[2]), budget = Double.parseDouble(row[3]);
            assertEquals(first, SkillAimProfile.fieldReach(skill, area), 1e-6);
            var straight = SkillShapeGeometry.ricochet(BASE, FORWARD, area, java.util.List.of(),
                    (from, to) -> SkillShapeGeometry.Clip.miss(to));
            assertEquals(first, straight.length(), 1e-6);
            var hit = SkillShapeGeometry.ricochet(BASE, FORWARD, area, java.util.List.of(
                    new SkillShapeGeometry.Candidate(7, BASE.add(0, 0, 6), .3),
                    new SkillShapeGeometry.Candidate(8, BASE.add(3, 0, 6), .3)),
                    (from, to) -> SkillShapeGeometry.Clip.miss(to));
            assertEquals(7, hit.segments().getFirst().target());
            assertEquals(8, hit.segments().get(1).target());
            assertTrue(hit.length() <= budget + 1e-6);
        }
    }

    @Test public void chargedBoxWidensAtQuickCastAndNarrowsAtFullLength() throws IOException {
        var skill = skill("mutant_zombie", "lunge");
        var original = skill.deepCopy();
        for (var expected : new double[][]{{0,3.6,2.6},{13,4.7,2.4},{26,5.8,2.2},{100,5.8,2.2}}) {
            var box = SkillAimProfile.chargedArea(skill, (int)expected[0]);
            assertEquals(expected[1], SkillAimProfile.fieldReach(skill, box), 1e-6);
            assertEquals(expected[2], box.get("width").getAsDouble(), 1e-6);
            assertEquals(expected[2] / 2, box.get("radius").getAsDouble(), 1e-6);
        }
        assertEquals(original, skill);
    }

    @Test public void dashSweepsAndEndFansExtendAimButReturningShotsCountOnlyOnce() throws IOException {
        var wind = skill("breeze", "e");
        assertEquals(6, SkillAimProfile.fieldReach(wind, wind.getAsJsonObject("area")), 1e-6);
        var fan = skill("hoglin", "r");
        assertEquals(13.2, SkillAimProfile.fieldReach(fan, fan.getAsJsonObject("area")), 1e-6);
        var blade = skill("breeze", "q");
        assertEquals(9.92, SkillAimProfile.pathReach(blade.getAsJsonObject("area")), 1e-6);
        var web = skill("spider_jockey", "draw");
        assertEquals(0, SkillAimProfile.sweepDistance(web, web.getAsJsonObject("area")), 0);
    }
}
