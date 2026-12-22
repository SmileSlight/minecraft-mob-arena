package dev.mobarena.fullmod.client;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Bakes the review mesh in its own bind space. All material passes have identical
 * bones, even when the arm, bow and string use different texture sheets.
 * Every bake has independent mutable poses for the submitter or inventory view.
 */
final class MotionGeometry {
    private static final int MAGIC = 0x4D4F4731; // MOG1, runtime_geometry.py
    private static final EnumSet<Direction> ALL_SIDES = EnumSet.allOf(Direction.class);
    static final String PALETTE = "motion/";

    record Pass(ModelPart root, Identifier texture, boolean translucent, boolean emissive,
                Map<String, ModelPart> parts, String style) {}

    private record Joint(String name, int parent, PartPose pose) {}

    private MotionGeometry() {}

    static Identifier texture(String style) {
        return style.startsWith(PALETTE)
                ? Identifier.fromNamespaceAndPath("mobarena", "textures/entity/" + style + ".png")
                : HumanoidCostumes.texture(style);
    }

    static List<Pass> bake(String style) {
        if (style == null || !style.matches("[a-z0-9_]+")) return List.of();
        var stream = MotionGeometry.class.getResourceAsStream("/assets/mobarena/motion/" + style + ".geo");
        if (stream == null) return List.of(); // caller also handles dragon and legacy/custom costumes
        try (stream; var input = new DataInputStream(new BufferedInputStream(new GZIPInputStream(stream)))) {
            if (input.readInt() != MAGIC) throw new IOException("Bad geometry signature");
            int count = input.readUnsignedShort(), passCount = input.readUnsignedByte();
            if (count < 1 || count > 1024 || passCount < 1 || passCount > 8) throw new IOException("Invalid rig size");
            var joints = new Joint[count];
            var names = new HashSet<String>();
            for (int i = 0; i < count; i++) {
                String name = readName(input);
                int parent = input.readShort();
                if (name.isEmpty() || !names.add(name) || (i == 0 ? parent != -1 || !"root".equals(name)
                        : parent < 0 || parent >= i)) throw new IOException("Invalid joint " + name);
                joints[i] = new Joint(name, parent, PartPose.offsetAndRotation(
                        number(input), number(input), number(input), radians(input), radians(input), radians(input)));
            }
            var layers = new ArrayList<Pass>(passCount);
            for (int i = 0; i < passCount; i++) layers.add(layer(input, joints, style));
            if (input.read() != -1) throw new IOException("Trailing geometry data");
            return List.copyOf(layers);
        } catch (IOException bad) {
            throw new IllegalStateException("Cannot bake motion geometry for " + style, bad);
        }
    }

    private static Pass layer(DataInputStream in, Joint[] joints, String hero) throws IOException {
        String sheet = readName(in);
        boolean palette = sheet.isEmpty();
        if (!palette && !sheet.equals(hero) && !sheet.equals("skeleton_horse_mount") && !sheet.equals("spider_mount"))
            throw new IOException("Unexpected texture " + sheet);
        String style = palette ? PALETTE + hero : sheet;
        int flags = in.readUnsignedByte();
        int width = in.readUnsignedShort(), height = in.readUnsignedShort(), sections = in.readUnsignedShort();
        if (width < 1 || height < 1 || sections < 1 || sections > joints.length || flags > 3)
            throw new IOException("Invalid material layer");
        var geometry = new ArrayList<List<ModelPart.Cube>>(joints.length);
        for (int i = 0; i < joints.length; i++) geometry.add(List.of());
        int total = 0;
        for (int i = 0; i < sections; i++) {
            int index = in.readUnsignedShort(), count = in.readUnsignedShort();
            total += count;
            if (index >= joints.length || !geometry.get(index).isEmpty() || count == 0 || total > 8192)
                throw new IOException("Invalid model section");
            var cubes = new ArrayList<ModelPart.Cube>(count);
            for (int j = 0; j < count; j++) cubes.add(cube(in, palette, width, height));
            geometry.set(index, cubes);
        }

        // Construct children before the parent so the game's part constructor
        // can safely capture its full subtree without subsequent mutation.
        var children = new ArrayList<Map<String, ModelPart>>(joints.length);
        var parts = new LinkedHashMap<String, ModelPart>(joints.length);
        for (int i = 0; i < joints.length; i++) children.add(new LinkedHashMap<>());
        for (int i = joints.length - 1; i >= 0; i--) {
            Joint joint = joints[i];
            var part = new ModelPart(geometry.get(i), children.get(i));
            part.setInitialPose(joint.pose);
            part.loadPose(joint.pose);
            parts.put(joint.name, part);
            if (joint.parent >= 0) children.get(joint.parent).put(joint.name, part);
        }
        return new Pass(parts.get("root"), texture(style), (flags & 1) != 0, (flags & 2) != 0,
                Map.copyOf(parts), style);
    }

    private static ModelPart.Cube cube(DataInputStream in, boolean palette, int width, int height) throws IOException {
        var points = new Vector3f[8];
        for (int i = 0; i < points.length; i++) points[i] = new Vector3f(number(in), number(in), number(in));
        int u = 0, v = 0;
        float w = 1, h = 1, d = 1;
        float[] swatches = null;
        if (palette) {
            swatches = new float[6];
            for (int side = 0; side < swatches.length; side++) {
                int column = in.readUnsignedShort();
                if (column >= width) throw new IOException("Invalid palette column");
                swatches[side] = (column + .5F) / width;
            }
        } else {
            u = in.readUnsignedShort();
            v = in.readUnsignedShort();
            w = number(in);
            h = number(in);
            d = number(in);
            if (w <= 0 || h <= 0 || d <= 0) throw new IOException("Invalid UV bounds");
        }
        // Obtain the exact vanilla face winding and UVs at the source atlas
        // size, then fit those quads to the authored, often tapered corners.
        var cube = new ModelPart.Cube(u, v, 0, 0, 0, w, h, d, 0, 0, 0, false, width, height, ALL_SIDES);
        for (int f = 0; f < cube.polygons.length; f++) {
            var face = cube.polygons[f];
            var vertices = face.vertices();
            float swatch = palette ? swatches[side(face.normal())] : 0;
            for (int j = 0; j < vertices.length; j++) {
                var vertex = vertices[j];
                int corner = (vertex.x() == cube.maxX ? 4 : 0) | (vertex.y() == cube.maxY ? 2 : 0)
                        | (vertex.z() == cube.maxZ ? 1 : 0);
                var p = points[corner];
                vertices[j] = new ModelPart.Vertex(p.x, p.y, p.z,
                        palette ? swatch : vertex.u(), palette ? .5F : vertex.v());
            }
            // Diagonals handle the triangular caps of tapered joints, too.
            var normal = diagonal(vertices[0], vertices[2]).cross(diagonal(vertices[1], vertices[3]));
            if (normal.lengthSquared() > 1e-14F) normal.normalize();
            else normal.set(face.normal());
            cube.polygons[f] = new ModelPart.Polygon(vertices, normal);
        }
        return cube;
    }

    private static int side(Vector3fc normal) {
        if (normal.x() != 0) return normal.x() < 0 ? 0 : 1;
        if (normal.y() != 0) return normal.y() < 0 ? 2 : 3;
        return normal.z() < 0 ? 4 : 5;
    }

    private static Vector3f diagonal(ModelPart.Vertex a, ModelPart.Vertex b) {
        return new Vector3f(b.x() - a.x(), b.y() - a.y(), b.z() - a.z());
    }

    private static float number(DataInputStream in) throws IOException {
        float value = in.readFloat();
        if (!Float.isFinite(value)) throw new IOException("Invalid bind geometry");
        return value;
    }

    private static float radians(DataInputStream in) throws IOException {
        return (float) Math.toRadians(number(in));
    }

    private static String readName(DataInputStream in) throws IOException {
        byte[] bytes = new byte[in.readUnsignedByte()];
        in.readFully(bytes);
        return new String(bytes, StandardCharsets.US_ASCII);
    }
}
