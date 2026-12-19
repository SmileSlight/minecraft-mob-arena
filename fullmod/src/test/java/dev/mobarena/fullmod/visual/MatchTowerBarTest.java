package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.mobarena.fullmod.match.StructureProfile;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class MatchTowerBarTest {
    @Test public void interpolatedMovementKeepsTowerAndBarInTheSameLensEvenWithWalkBob() {
        for (int side : new int[]{-1, 1}) for (int frame = 0; frame <= 60; frame++) {
            var facing = new Quaternionf().rotationYXZ(side * 1.5707963f, (float)Math.toRadians(-56), 0);
            var view = new Matrix4f().rotate(new Quaternionf(facing).conjugate());
            var feet = facing.transform(new Vector3f(frame / 6f - 5, -4, -27));
            var poses = new PoseStack();
            poses.translate(feet.x, feet.y, feet.z);
            var anchor = view.mul(poses.last().pose(), new Matrix4f()).translate(0, (float)StructureProfile.TOWER.barY(), 0)
                    .rotate(facing).translate(0, .22f, 0).getTranslation(new Vector3f());
            MatchTowerBar.place(poses, facing);
            var bar = view.mul(poses.last().pose(), new Matrix4f()).getTranslation(new Vector3f());
            assertEquals(anchor.z, bar.z, 1e-5);
            // A pre-projection translation used to be exaggerated 6.25x by shrinking camera depth.
            var projection = new Matrix4f().perspective((float)Math.toRadians(43), 16f / 9, .05f, 512)
                    .translate(.05f * (float)Math.sin(frame), -.10f * Math.abs((float)Math.cos(frame)), 0);
            projection.transformProject(anchor);
            projection.transformProject(bar);
            assertEquals(anchor.x * 960, bar.x * 960, .001);
            assertEquals(anchor.y * 540, bar.y * 540, .001);
        }
    }

    @Test public void onlyLiveVisibleTowersWithAuthoritativePlateCountsOverrideTheHealthBar() {
        var snapshot = JsonParser.parseString("""
            {"units":{"points":[
                {"id":41,"k":"tower","plates":5},
                {"id":42,"k":"tower","plates":0},
                {"id":43,"k":"tower"},
                {"id":44,"k":"nexus","plates":5}
            ],"landmarks":[{"id":45,"k":"tower","plates":5}]}}
            """).getAsJsonObject();
        assertEquals(5, MatchTowerBar.plates(snapshot, 41));
        assertEquals(0, MatchTowerBar.plates(snapshot, 42));
        for (int id = 43; id <= 46; id++) assertEquals(-1, MatchTowerBar.plates(snapshot, id));
    }

    @Test public void damageAndVisionChangesReplaceThePreviouslyCachedPlateCount() {
        var snapshot = JsonParser.parseString("""
            {"units":{"points":[{"id":41,"k":"tower","plates":5}]}}
            """).getAsJsonObject();
        assertEquals(5, MatchTowerBar.plates(snapshot, 41));
        var damaged = snapshot.deepCopy();
        damaged.getAsJsonObject("units").getAsJsonArray("points").get(0).getAsJsonObject().addProperty("plates", 4);
        assertEquals(4, MatchTowerBar.plates(damaged, 41));
        var hidden = damaged.deepCopy();
        hidden.getAsJsonObject("units").getAsJsonArray("points").remove(0);
        assertEquals(-1, MatchTowerBar.plates(hidden, 41));
        assertEquals(-1, MatchTowerBar.plates(new JsonObject(), 41));
    }
}
