package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.client.mixin.ModelPartSnapshotAccess;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Objects;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.Direction;
import org.joml.Vector3f;

/**
 * Detached native model geometry for a cosmetic corpse. Capture on the client
 * thread while the caller's frozen appearance context is active. The caller
 * retains the submitted RenderType, light, sprite, tint and matrix separately.
 * No entity, shared renderer model, animation state or live actor lookup is
 * retained. Resource reload invalidation belongs to the corpse owner.
 */
public final class FrozenCorpseVisual {
    public static final int MAX_PARTS = 4096;
    public static final int MAX_CUBES = 8192;
    private static final int MAX_DEPTH = 128;
    private static final int MAX_POLYGON_VERTICES = 16;

    private FrozenCorpseVisual() {}

    /** Run deferred animation now, then detach its complete resulting tree. */
    public static <S> FrozenModel capture(Model<? super S> source, S state) {
        return capture(source, state, MAX_PARTS, MAX_CUBES);
    }

    /** A collector may pass its remaining corpse budget to avoid partial over-allocation. */
    public static <S> FrozenModel capture(Model<? super S> source, S state, int maxParts, int maxCubes) {
        Objects.requireNonNull(source, "source model").setupAnim(state);
        return capturePart(source.root(), maxParts, maxCubes);
    }

    /** ModelPart submissions have already inherited their parent model animation. */
    public static ModelPart copyPart(ModelPart source) {
        return capturePart(source).root();
    }

    public static FrozenModel capturePart(ModelPart source) {
        return capturePart(source, MAX_PARTS, MAX_CUBES);
    }

    public static FrozenModel capturePart(ModelPart source, int maxParts, int maxCubes) {
        if (maxParts < 1 || maxParts > MAX_PARTS || maxCubes < 0 || maxCubes > MAX_CUBES)
            throw new IllegalArgumentException("Invalid corpse model budget");
        Counter counter = new Counter(maxParts, maxCubes);
        ModelPart root = copy(Objects.requireNonNull(source, "source part"), counter, 0);
        return new FrozenModel(root, counter.parts, counter.cubes, counter.polygons, counter.vertices);
    }

    /** Per-corpse mutable parts with no animation work at deferred draw time. */
    public static final class FrozenModel extends Model<Object> {
        private final int partCount, cubeCount, polygonCount, vertexCount;

        private FrozenModel(ModelPart root, int parts, int cubes, int polygons, int vertices) {
            // The collector supplies the original RenderType explicitly. This
            // harmless fallback must not close over the original live model.
            super(root, RenderTypes::entityCutoutNoCull);
            partCount = parts; cubeCount = cubes; polygonCount = polygons; vertexCount = vertices;
        }

        @Override public void setupAnim(Object ignored) { }
        public int partCount() { return partCount; }
        public int cubeCount() { return cubeCount; }
        public int polygonCount() { return polygonCount; }
        public int vertexCount() { return vertexCount; }
    }

    private static final class Counter {
        final int maxParts, maxCubes;
        final IdentityHashMap<ModelPart, Boolean> ancestry = new IdentityHashMap<>();
        int parts, cubes, polygons, vertices;
        Counter(int parts, int cubes) { maxParts = parts; maxCubes = cubes; }
    }

    private static ModelPart copy(ModelPart source, Counter count, int depth) {
        if (depth > MAX_DEPTH || ++count.parts > count.maxParts)
            throw new IllegalArgumentException("Corpse model exceeds part/depth budget");
        if (count.ancestry.put(source, Boolean.TRUE) != null)
            throw new IllegalArgumentException("Cyclic corpse model tree");
        var access = (ModelPartSnapshotAccess)(Object)source;
        int remaining = count.maxCubes - count.cubes;
        var cubes = new ArrayList<ModelPart.Cube>(Math.min(access.mobarena$corpseCubes().size(), remaining));
        for (ModelPart.Cube cube : access.mobarena$corpseCubes()) {
            if (++count.cubes > count.maxCubes) throw new IllegalArgumentException("Corpse model exceeds cube budget");
            cubes.add(copyCube(Objects.requireNonNull(cube, "source cube"), count));
        }
        var children = new LinkedHashMap<String, ModelPart>();
        for (var child : access.mobarena$corpseChildren().entrySet())
            children.put(child.getKey(), copy(Objects.requireNonNull(child.getValue(), "source child"), count, depth + 1));
        count.ancestry.remove(source);
        var result = new ModelPart(Collections.unmodifiableList(cubes), Collections.unmodifiableMap(children));
        // storePose() in 1.21.11 drops scale despite PartPose supporting it.
        var pose = new PartPose(source.x, source.y, source.z, source.xRot, source.yRot, source.zRot,
                source.xScale, source.yScale, source.zScale);
        result.setInitialPose(pose);
        result.loadPose(pose);
        result.visible = source.visible;
        result.skipDraw = source.skipDraw;
        return result;
    }

    private static ModelPart.Cube copyCube(ModelPart.Cube source, Counter count) {
        int faces = source.polygons.length;
        if (faces > Direction.values().length) throw new IllegalArgumentException("Invalid corpse cube face count");
        var directions = EnumSet.noneOf(Direction.class);
        for (int index = 0; index < faces; index++) directions.add(Direction.values()[index]);
        // Cube has no polygon-array constructor. Its temporary face layout is
        // replaced with exact copied positions/UVs/normals before publication.
        var result = new ModelPart.Cube(0, 0, source.minX, source.minY, source.minZ,
                source.maxX - source.minX, source.maxY - source.minY, source.maxZ - source.minZ,
                0, 0, 0, false, 1, 1, directions);
        for (int index = 0; index < faces; index++) {
            var polygon = Objects.requireNonNull(source.polygons[index], "source polygon");
            var original = polygon.vertices();
            if (original.length > MAX_POLYGON_VERTICES)
                throw new IllegalArgumentException("Corpse polygon exceeds vertex budget");
            var vertices = new ModelPart.Vertex[original.length];
            for (int vertex = 0; vertex < original.length; vertex++) {
                var point = Objects.requireNonNull(original[vertex], "source vertex");
                vertices[vertex] = new ModelPart.Vertex(point.x(), point.y(), point.z(), point.u(), point.v());
            }
            result.polygons[index] = new ModelPart.Polygon(vertices, new Vector3f(polygon.normal()));
            count.polygons++; count.vertices += vertices.length;
        }
        return result;
    }
}
