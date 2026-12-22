package dev.mobarena.fullmod.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.ModelPart.Vertex;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * Equal-weight skinning only at coincident bind-space points in the dragon mesh.
 * Topology spans both materials. Mutable draw state belongs to one baked pass.
 * All calculations use model pixels, before the common root/model transform.
 */
final class DragonSeams {
    private record Influence(int owner, float x, float y, float z) {}
    private record Joint(Influence[] sources) {}
    record Topology(String[] names, int[] parents, int[] owners, Joint[] corners) {}

    /** Derive the same joints as dragon_review/seams.py from the unfiltered asset once. */
    static final class Builder {
        private record Cell(int x, int y, int z) {}
        private static final class Point {
            final Vector3d bind;
            final Map<Integer, Influence> sources = new LinkedHashMap<>();
            Joint joint;
            Point(double x, double y, double z) { bind = new Vector3d(x, y, z); }
        }

        private final String[] names;
        private final int[] parents;
        private final Vector3d[] origins;
        private final Map<Cell, List<Point>> buckets = new HashMap<>();
        private final List<Point> corners = new ArrayList<>();
        private final List<Integer> owners = new ArrayList<>();

        Builder(int count) {
            names = new String[count];
            parents = new int[count];
            origins = new Vector3d[count];
        }

        void bone(int id, String name, int parent, float x, float y, float z) {
            names[id] = name;
            parents[id] = parent;
            origins[id] = new Vector3d(x, y, z);
            if (parent >= 0) origins[id].add(origins[parent]);
        }

        int corner(int owner, float x, float y, float z) {
            var origin = origins[owner];
            Point point = locate(x + origin.x, y + origin.y, z + origin.z);
            point.sources.computeIfAbsent(owner, i -> new Influence(i, x, y, z));
            int index = corners.size();
            corners.add(point);
            owners.add(owner);
            return index;
        }

        private Point locate(double x, double y, double z) {
            // The float bind offsets accumulate up to ~2e-6 pixels of roundoff.
            // Check adjacent buckets but never blend merely nearby details.
            int a = (int)(x * 10000), b = (int)(y * 10000), c = (int)(z * 10000);
            for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) for (int k = -1; k <= 1; k++) {
                var bucket = buckets.get(new Cell(a + i, b + j, c + k));
                if (bucket == null) continue;
                for (var point : bucket) {
                    var p = point.bind;
                    if (Math.abs(x - p.x) < 1e-5 && Math.abs(y - p.y) < 1e-5 && Math.abs(z - p.z) < 1e-5)
                        return point;
                }
            }
            Point point = new Point(x, y, z);
            buckets.computeIfAbsent(new Cell(a, b, c), unused -> new ArrayList<>()).add(point);
            return point;
        }

        Topology build() {
            Joint[] joints = new Joint[corners.size()];
            int[] part = new int[corners.size()];
            for (int i = 0; i < joints.length; i++) {
                Point p = corners.get(i);
                if (p.sources.size() < 2) continue;
                if (p.joint == null) p.joint = new Joint(p.sources.values().toArray(Influence[]::new));
                joints[i] = p.joint;
                part[i] = owners.get(i);
            }
            return new Topology(names, parents, part, joints);
        }
    }

    private record UV(int owner, float u, float v) {}
    private record Corner(Vertex[] vertices, int index) {}
    private record Destination(UV uv, Corner[] corners) {}
    private record Binding(Joint joint, Destination[] destinations) {}
    private record Face(Vertex[] vertices, Vector3f normal) {}

    static final class Baker {
        private final Topology topology;
        private final Map<Joint, Map<UV, List<Corner>>> references = new HashMap<>();
        private final List<Face> faces = new ArrayList<>();

        Baker(Topology topology) { this.topology = topology; }

        void face(int first, Vertex[] vertices, Vector3f normal) {
            boolean touched = false;
            for (int i = 0; i < 3; i++) {
                Joint joint = topology.corners[first + i];
                if (joint == null) continue;
                touched = true;
                Vertex v = vertices[i];
                UV key = new UV(topology.owners[first + i], v.u(), v.v());
                references.computeIfAbsent(joint, unused -> new HashMap<>())
                        .computeIfAbsent(key, unused -> new ArrayList<>()).add(new Corner(vertices, i));
            }
            if (touched) faces.add(new Face(vertices, normal));
        }

        DragonSeams bind(ModelPart root) {
            Binding[] bindings = new Binding[references.size()];
            int j = 0;
            for (var entry : references.entrySet()) {
                var targets = entry.getValue();
                Destination[] out = new Destination[targets.size()];
                int i = 0;
                for (var target : targets.entrySet())
                    out[i++] = new Destination(target.getKey(), target.getValue().toArray(Corner[]::new));
                bindings[j++] = new Binding(entry.getKey(), out);
            }
            return new DragonSeams(root, topology, bindings, faces.toArray(Face[]::new));
        }
    }

    private final ModelPart[] parts;
    private final int[] parents;
    private final Matrix4f[] world, inverse;
    private final Binding[] bindings;
    private final Face[] faces;
    private final Matrix4f scratch = new Matrix4f();
    private final Quaternionf rotation = new Quaternionf();
    private final Vector3f point = new Vector3f(), temp = new Vector3f();

    private DragonSeams(ModelPart root, Topology topology, Binding[] bindings, Face[] faces) {
        parents = topology.parents;
        parts = new ModelPart[parents.length];
        world = new Matrix4f[parts.length];
        inverse = new Matrix4f[parts.length];
        for (int i = 0; i < parts.length; i++) {
            ModelPart parent = parents[i] < 0 ? root : parts[parents[i]];
            parts[i] = parent.getChild(topology.names[i]);
            world[i] = new Matrix4f();
            inverse[i] = new Matrix4f();
        }
        this.bindings = bindings;
        this.faces = faces;
    }

    void apply() {
        if (bindings.length == 0) return;
        boolean changed = false;
        for (int i = 0; i < parts.length; i++) {
            ModelPart part = parts[i];
            if (parents[i] < 0) scratch.identity();
            else scratch.set(world[parents[i]]);
            // Same TRS order as ModelPart.translateAndRotate, including animated scale.
            scratch.translate(part.x, part.y, part.z)
                    .rotate(rotation.rotationZYX(part.zRot, part.yRot, part.xRot))
                    .scale(part.xScale, part.yScale, part.zScale);
            if (!scratch.equals(world[i])) {
                changed = true;
                world[i].set(scratch);
                scratch.invertAffine(inverse[i]);
            }
        }
        // Sheen, hit flashes and outlines often replay the exact same pose.
        if (!changed) return;
        for (var binding : bindings) {
            point.zero();
            var sources = binding.joint.sources;
            for (var source : sources)
                point.add(world[source.owner].transformPosition(source.x, source.y, source.z, temp));
            point.div(sources.length);
            // Return the common position to each participating part's local
            // frame. Never feed the previous actor's deformed vertices back in.
            for (var destination : binding.destinations) {
                UV uv = destination.uv;
                inverse[uv.owner].transformPosition(point, temp);
                // ModelPart.Vertex is immutable. Reuse one per owner/UV for all
                // coincident face corners, retaining chart boundaries.
                Vertex v = new Vertex(temp.x, temp.y, temp.z, uv.u, uv.v);
                for (var corner : destination.corners) {
                    corner.vertices[corner.index] = v;
                    if (corner.index == 2) corner.vertices[3] = v;
                }
            }
        }
        for (var face : faces) {
            Vertex a = face.vertices[0], b = face.vertices[1], c = face.vertices[2];
            Vector3f n = face.normal.set(b.x() - a.x(), b.y() - a.y(), b.z() - a.z())
                    .cross(c.x() - a.x(), c.y() - a.y(), c.z() - a.z());
            if (n.lengthSquared() > 1e-8f) n.normalize();
            else n.set(0, -1, 0);
        }
    }
}
