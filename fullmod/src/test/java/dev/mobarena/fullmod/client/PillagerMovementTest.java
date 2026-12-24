package dev.mobarena.fullmod.client;

import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class PillagerMovementTest {
    @Test public void reloadUsesBothHandsFromReloadButFeetAndHipsFromCurrentGait() {
        var rig = MotionLibrary.get("pillager");
        var reload = rig.clips().get("reload");
        for (String gait : List.of("walk", "move", "sprint", "strafe_l", "strafe_r")) {
            var stride = new MotionLocomotion.Sample(rig.clips().get(gait), .23f);
            var step = new MotionPose(-1, "pillager", 0, 0, rig, stride, null, 0, null, false);
            var reloadOnly = new MotionPose(-1, "pillager", 0, 0, rig,
                    new MotionLocomotion.Sample(reload, .46f), null, 0, null, false);
            var mixed = new MotionPose(-1, "pillager", 0, 0, rig, stride, null, 0,
                    new MotionActions.Selection(reload, .46f, 1), false);
            var parts = MotionGeometry.bake("pillager").getFirst().parts();
            mixed.apply(parts);
            var right = parts.get("right_shin").storePose();
            var left = parts.get("left_leg").storePose();
            var hips = parts.get("hips").storePose();
            var arm = parts.get("right_forearm").storePose();
            var hand = parts.get("left_hand").storePose();
            var barrel = parts.get("weapon").storePose();
            step.apply(parts);
            assertEquals(right, parts.get("right_shin").storePose());
            assertEquals(left, parts.get("left_leg").storePose());
            assertEquals(hips, parts.get("hips").storePose());
            reloadOnly.apply(parts);
            assertEquals(arm, parts.get("right_forearm").storePose());
            assertEquals(hand, parts.get("left_hand").storePose());
            assertEquals(barrel, parts.get("weapon").storePose());
        }
    }

    @Test public void barSlicesFillExactlyOneLayerForEveryShotAndReloadFrame() {
        record Rect(float l, float t, float r, float b) {}
        for (int left = 0; left <= 4; left++) {
            for (int frame = 0; frame <= 20; frame++) {
                var ammo = new PillagerClient.AmmoView(left, 4, left == 0, frame / 20f, false, false);
                var tiles = new java.util.ArrayList<Rect>();
                PillagerAmmoBar.layout(ammo, (l, t, r, b, c) -> {
                    assertEquals(255, c >>> 24);
                    assertTrue(r > l && b > t);
                    for (var other : tiles)
                        assertTrue(l >= other.r - .001 || r <= other.l + .001 || t >= other.b - .001 || b <= other.t + .001);
                    tiles.add(new Rect(l, t, r, b));
                });
                double area = tiles.stream().mapToDouble(r -> (r.r-r.l)*(r.b-r.t)).sum();
                assertEquals(56*7, area, .001);
            }
        }
    }
}
