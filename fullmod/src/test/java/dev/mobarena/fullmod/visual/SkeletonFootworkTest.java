package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.client.rig.BoneTransform;
import dev.mobarena.fullmod.client.rig.LayeredAnimator;
import dev.mobarena.fullmod.client.rig.RigSkeleton;
import dev.mobarena.fullmod.data.SkillValues;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public final class SkeletonFootworkTest {
    private static JsonObject resource(String path) throws IOException {
        try (var stream = SkeletonFootworkTest.class.getResourceAsStream("/data/mobarena/mobarena/" + path + ".json")) {
            assertNotNull(path, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test public void longRangeProcScalesAndRefundsOnlyTheBoomerang() throws IOException {
        var hero = resource("professions/skeleton");
        var skills = hero.getAsJsonObject("skills");
        var proc = skills.getAsJsonObject("notch");
        var condition = proc.getAsJsonObject("condition");
        assertEquals("attack", proc.get("trigger").getAsString());
        assertTrue(proc.get("hostileTrigger").getAsBoolean());
        assertEquals("distance_at_least", condition.get("type").getAsString());
        assertEquals(5.5, condition.get("value").getAsDouble(), 0);
        assertEquals(120, SkillValues.cooldownTicks(proc, 4, 0, 60));
        var effects = proc.getAsJsonArray("effects");
        assertEquals(3, effects.size());
        var energy = effects.get(0).getAsJsonObject();
        var step = effects.get(1).getAsJsonObject();
        var refund = effects.get(2).getAsJsonObject();
        assertEquals("skeleton_stride_040", step.get("key").getAsString());
        var status = resource("statuses/skeleton_stride_040");
        assertEquals("haste", status.get("mechanic").getAsString());
        assertEquals(24, step.get("duration").getAsInt());
        assertEquals(step.get("duration"), status.get("duration"));
        assertEquals(step.get("amount"), status.get("strength"));
        for (int rank = 1; rank <= 4; rank++) {
            assertEquals(4 + rank, SkillValues.baseMagnitude(hero, "skeleton", "notch", energy, rank), 0);
            assertEquals(.22 + .02 * rank, SkillValues.baseMagnitude(hero, "skeleton", "notch", step, rank), 1e-6);
        }
        assertEquals("cooldown", refund.get("type").getAsString());
        assertEquals("shaft", refund.get("key").getAsString());
        assertTrue(skills.has("shaft"));
        assertEquals("self", refund.get("target").getAsString());
        assertEquals(.5, refund.get("seconds").getAsDouble(), 0);
    }

    private static Map<String, BoneTransform> pose(boolean moving, boolean active) {
        var rig = new LayeredAnimator(RigSkeleton.Archetype.HUMANOID);
        rig.setHero("skeleton");
        var input = new LayeredAnimator.LocomotionInput(50, .6F, moving ? 1F : 0F, 0, 1, 0, 0,
                false, false, false, true, active, false, 0);
        rig.evaluate(0, input);
        return rig.evaluate(50, input);
    }

    @Test public void pushOffDeepensTheStrideWithoutInterruptingAim() {
        assertEquals(pose(false, false), pose(false, true));
        var plain = pose(true, false);
        var swift = pose(true, true);
        assertTrue(swift.get(RigSkeleton.PELVIS).ty() > plain.get(RigSkeleton.PELVIS).ty());
        assertTrue(swift.get(RigSkeleton.SHIN_L).rx() > plain.get(RigSkeleton.SHIN_L).rx());
        assertEquals(plain.get(RigSkeleton.UPPER_ARM_R), swift.get(RigSkeleton.UPPER_ARM_R));
        assertEquals(plain.get(RigSkeleton.FOREARM_L), swift.get(RigSkeleton.FOREARM_L));
    }

    @Test public void vanesTrailSidewaysMovementAndScaleDownAtRest() {
        var eye = new Vec3(0, 11, 5);
        var facing = new Vec3(0, 0, 1);
        for (double speed : new double[] {0, .15}) {
            var g = new GpuSkillFx.Geometry(eye);
            SkeletonFootwork.draw(g, Vec3.ZERO, facing, new Vec3(speed, 0, 0), 8, 1);
            assertFalse(g.quads.isEmpty());
            assertTrue(g.quads.size() <= 24);
            double rear = 0;
            for (var q : g.quads) for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
                var p = eye.add(v.x(), v.y(), v.z());
                assertTrue(p.y > 0 && p.y < .65);
                rear = Math.min(rear, p.x);
                if (speed > 0) assertTrue(p.x < .20);
                else assertTrue(p.horizontalDistance() < .85);
            }
            if (speed > 0) assertTrue(rear < -.8);
        }
        var reduced = new GpuSkillFx.Geometry(eye);
        reduced.limit = 3;
        SkeletonFootwork.draw(reduced, Vec3.ZERO, facing, Vec3.ZERO, 0, 1);
        assertEquals(3, reduced.quads.size());
    }
}
