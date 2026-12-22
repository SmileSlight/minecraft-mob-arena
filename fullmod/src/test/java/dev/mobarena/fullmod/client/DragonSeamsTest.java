package dev.mobarena.fullmod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.ModelPart.Vertex;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.Test;

import static org.junit.Assert.*;

/** Reconstruct joints from the baked polygons, independently of the mesh loader. */
public final class DragonSeamsTest {
    private record Corner(String path, Vertex[] face, int index, Vertex original) {}
    private record Point(Vector3f position, List<Corner> corners) {}

    @Test public void bothMaterialsFollowTheCurrentActorWithoutTearingOrAccumulatingPose() {
        for (String style : List.of("ender_dragon", "ender_dragon_grounded")) {
            ModelPart surface = ShyvanaDragonMesh.bake(style, "opaque");
            ModelPart glow = ShyvanaDragonMesh.bake(style, "emissive_opaque");
            var points = new TreeMap<Float, List<Point>>();
            collect(surface, points);
            collect(glow, points);
            var joints = new ArrayList<Point>();
            int owners = 0;
            for (var column : points.values()) for (var point : column) {
                int count = (int)point.corners.stream().map(Corner::path).distinct().count();
                if (count > 1) {
                    joints.add(point);
                    owners += count;
                }
            }
            assertEquals(1057, joints.size());
            assertEquals(2128, owners);

            var instances = List.of(surface, glow);
            var first = pose(instances, joints, .81F);
            // Repeating the same pose for an outline should not replace vertices.
            Corner sample = joints.getFirst().corners.getFirst();
            Vertex lit = sample.face[sample.index];
            pose(instances, joints, .81F);
            assertSame(lit, sample.face[sample.index]);
            // The same roots are reused for another actor, then the first one.
            var second = pose(instances, joints, -.62F);
            assertNotEquals(first, second);
            assertEquals(first, pose(instances, joints, .81F));
            pose(instances, joints, 0);
        }
    }

    private static void collect(ModelPart root, TreeMap<Float, List<Point>> points) {
        root.visit(new PoseStack(), (pose, path, index, cube) -> {
            for (var face : cube.polygons) {
                Vertex[] vertices = face.vertices();
                if (vertices[0].equals(vertices[1])) continue;
                for (int i = 0; i < 3; i++) {
                    Vertex v = vertices[i];
                    Vector3f p = pose.pose().transformPosition(v.worldX(), v.worldY(), v.worldZ(), new Vector3f());
                    Point match = null;
                    for (var column : points.subMap(p.x - 1e-6F, true, p.x + 1e-6F, true).values())
                        for (Point existing : column)
                            if (p.equals(existing.position, 1e-6F)) match = existing;
                    if (match == null) {
                        match = new Point(p, new ArrayList<>());
                        points.computeIfAbsent(p.x, ignored -> new ArrayList<>()).add(match);
                    }
                    match.corners.add(new Corner(path, vertices, i, v));
                }
            }
        });
    }

    private static List<Vector3f> pose(List<ModelPart> instances, List<Point> joints, float phase) {
        var matrices = new HashMap<String, Matrix4f>();
        for (ModelPart root : instances) {
            int n = 0;
            for (ModelPart part : root.getAllParts()) {
                part.resetPose();
                part.xRot = phase * (float)Math.cos(++n);
                part.yRot = phase * (float)Math.sin(n);
                part.zRot = phase * .19F;
                part.y += phase * .55F;
                part.xScale = 1F + phase * .06F;
                part.zScale = 1F - phase * .04F;
            }
            ShyvanaDragonMesh.weld(root);
            root.visit(new PoseStack(), (pose, path, index, cube) -> {
                if (index == 0) matrices.put(path, new Matrix4f(pose.pose()));
                for (var face : cube.polygons) {
                    assertTrue(face.normal().isFinite());
                    assertEquals(1F, face.normal().length(), .00001F);
                }
            });
        }
        var positions = new ArrayList<Vector3f>();
        for (Point point : joints) {
            var byOwner = new HashMap<String, Vector3f>();
            for (Corner c : point.corners) {
                Vertex v = c.original;
                byOwner.put(c.path, matrices.get(c.path).transformPosition(v.worldX(), v.worldY(), v.worldZ(), new Vector3f()));
            }
            var expected = new Vector3f();
            for (Vector3f position : byOwner.values()) expected.add(position);
            expected.div(byOwner.size());
            for (Corner c : point.corners) {
                Vertex v = c.face[c.index];
                assertSame(c.face[2], c.face[3]);
                assertEquals(c.original.u(), v.u(), 0);
                assertEquals(c.original.v(), v.v(), 0);
                Vector3f actual = matrices.get(c.path).transformPosition(v.worldX(), v.worldY(), v.worldZ(), new Vector3f());
                assertTrue(c.path, actual.equals(expected, 5e-6F));
                positions.add(actual);
            }
        }
        return positions;
    }
}
