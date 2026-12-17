package dev.mobarena.fullmod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mobarena.fullmod.client.rig.RigSocketRegistry;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Client-only shield envelope. No dependency on combat radii, selection or the frustum box. */
public final class ShieldFit {
    /** World-space center and orthogonal semi-axis vectors, including clearance. */
    public record Envelope(Vec3 center, Vec3 x, Vec3 y, Vec3 z) {}

    private static final long LIVE_NS = 250_000_000L;
    private static final Map<LivingEntity, Samples> ACTIVE = new WeakHashMap<>();

    private ShieldFit() {}

    public static Envelope of(LivingEntity target, float partial) {
        return prepare(target, partial).resolve();
    }

    /**
     * Extraction precedes drawing the actor. Capture only values and the pose accumulator here,
     * letting the model renderer finish this frame's skinning before resolve() builds the shell.
     */
    public static Prepared prepare(LivingEntity target, float partial) {
        int id = target.getId();
        Vec3 origin = RigSocketRegistry.renderOrigin(target, partial);
        String hero = HeroAppearance.all().get(id);
        if (hero == null || hero.isEmpty()) {
            double half = Math.max(.12, target.getBbHeight() * .5);
            double width = Math.max(.12, target.getBbWidth() * .5);
            double r = Math.max(width, half * .68);
            double factor = Math.sqrt(1 + 2 * width * width / (r * r));
            r = r * factor + .15;
            return new Prepared(null, new Local(new Vec3(0, half, 0), new Vec3(r, half * factor + .15, r)),
                    origin, 1, BonePose.REST, 180);
        }

        long now = System.nanoTime();
        Samples samples = ACTIVE.get(target);
        if (samples == null || !samples.hero.equals(hero) || now - samples.requested > LIVE_NS) {
            samples = new Samples(hero);
            ACTIVE.put(target, samples);
        }
        samples.requested = now;
        samples.age = Float.NaN; // Also refresh while the game clock is paused, once per render.
        return new Prepared(samples, initial(DefaultCostumes.shieldBounds(hero, id)),
                origin, target.getScale(), PlayerActions.rootSample(id),
                PlayerActions.renderYaw(id, Mth.rotLerp(partial, target.yBodyRotO, target.yBodyRot)));
    }

    /** No entity or level references are retained in the world render state. */
    public static final class Prepared {
        private final Samples samples;
        private final Local fallback;
        private final Vec3 origin;
        private final float scale, yaw;
        private final BonePose action;

        private Prepared(Samples samples, Local fallback, Vec3 origin, float scale, BonePose action, float yaw) {
            this.samples = samples;
            this.fallback = fallback;
            this.origin = origin;
            this.scale = scale;
            this.action = action;
            this.yaw = yaw;
        }

        public Envelope resolve() {
            long now = System.nanoTime();
            Local local = samples != null && samples.count != 0
                    && (samples.captured >= samples.requested || now - samples.captured <= LIVE_NS)
                    ? samples.fit(now) : fallback;
            return place(local, origin, scale, action, yaw);
        }
    }

    private record Local(Vec3 center, Vec3 radii) {}

    private static Local initial(AABB box) {
        if (box == null) return new Local(new Vec3(0, 1, 0), new Vec3(.96, 1.38, .96));
        double floor = Math.max(.46, box.getYsize() * .36);
        return new Local(box.getCenter(), new Vec3(Math.max(floor, box.getXsize() * .64) + .18,
                Math.max(.36, box.getYsize() * .64) + .18, Math.max(floor, box.getZsize() * .64) + .18));
    }

    private static Envelope place(Local local, Vec3 origin, float scale, BonePose action, float yaw) {
        float w = action.weight();
        Quaternionf root = new Quaternionf().rotationXYZ(action.pitch() * w, action.yaw() * w, action.roll() * w);
        Quaternionf facing = new Quaternionf().rotationY((float)Math.toRadians(180 - yaw));
        Vector3f center = local.center.toVector3f();
        center.y -= .9F;
        root.transform(center);
        center.add(action.x() * w, .9F + action.y() * w, action.z() * w);
        facing.transform(center);
        Quaternionf axes = facing.mul(root);
        return new Envelope(origin.add(new Vec3(center).scale(scale)),
                new Vec3(axes.transformPositiveX(new Vector3f())).scale(local.radii.x * scale),
                new Vec3(axes.transformPositiveY(new Vector3f())).scale(local.radii.y * scale),
                new Vec3(axes.transformPositiveZ(new Vector3f())).scale(local.radii.z * scale));
    }

    /** One accumulator per shielded actor. All material passes and the visible mount contribute. */
    private static final class Samples {
        final String hero;
        final Map<Geometry, Boolean> seen = new IdentityHashMap<>();
        final Vector3f low = new Vector3f(), high = new Vector3f(), scratch = new Vector3f();
        final PoseStack stack = new PoseStack();
        float[] points = new float[512];
        int count;
        float age = Float.NaN;
        long requested, captured, fitted;
        Local last;
        boolean dirty;

        Samples(String hero) { this.hero = hero; }

        void begin(float age) {
            this.age = age;
            seen.clear();
            low.set(Float.POSITIVE_INFINITY);
            high.set(Float.NEGATIVE_INFINITY);
            count = 0;
        }

        void add(Vector3f p) {
            if (!p.isFinite()) return;
            low.min(p);
            high.max(p);
            if (count + 3 > points.length) points = Arrays.copyOf(points, points.length * 2);
            points[count++] = p.x;
            points[count++] = p.y;
            points[count++] = p.z;
            dirty = true;
        }

        Local fit(long now) {
            if (!dirty) return last;
            Vec3 center = new Vec3(low).lerp(new Vec3(high), .5);
            Vec3 half = new Vec3(high).subtract(center);
            double floor = Math.max(.32, half.y * .68);
            double rx = Math.max(floor, half.x), ry = Math.max(.27, half.y), rz = Math.max(floor, half.z);
            // Test the animated corners against the final center. Bounding-box corners from different
            // bones never need to be combined into one giant diagonal (e.g. dragon wing + tail + jaw).
            double max = 1;
            for (int i = 0; i < count; i += 3) {
                double x = (points[i] - center.x) / rx, y = (points[i+1] - center.y) / ry, z = (points[i+2] - center.z) / rz;
                max = Math.max(max, x*x + y*y + z*z);
            }
            double factor = Math.sqrt(max);
            // The endermite's seven nested rings can flick their tail beyond a one-frame-old
            // shield during the opening jaw windup. Reserve an extra 3/4 model pixel there.
            double clearance = "endermite".equals(hero) ? .171875 : .125;
            Vec3 radii = new Vec3(rx * factor + clearance, ry * factor + clearance, rz * factor + clearance);
            // Expand immediately. Only shrink gradually so idle breathing and recoil do not pulse the rim.
            if (last != null) {
                Vec3 old = last.radii.lerp(radii, 1 - Math.exp((fitted - now) / 160_000_000.0));
                radii = new Vec3(Math.max(old.x, radii.x), Math.max(old.y, radii.y), Math.max(old.z, radii.z));
            }
            dirty = false;
            fitted = now;
            return last = new Local(center, radii);
        }
    }

    /** Lazy per-rig geometry, shared by shielded wearers. Never re-run animation to measure a pose. */
    static final class Geometry {
        private final ModelPart model;
        private final float scale, anchor, lift;
        private Bone root;

        Geometry(ModelPart model, float scale, float anchor, float lift) {
            this.model = model;
            this.scale = scale;
            this.anchor = anchor / 16;
            this.lift = (.001F + lift) * 15 / 16;
        }

        void sample(int actor, float age) {
            if (ACTIVE.isEmpty() || CorpseCaptureScope.actor(actor) != null) return;
            var level = Minecraft.getInstance().level;
            if (level == null) return;
            var target = level.getEntity(actor);
            Samples out = ACTIVE.get(target);
            if (out == null) return;
            long now = System.nanoTime();
            // A shader reload may delay this frame longer than LIVE_NS. Finish a requested
            // frame, but never keep walking bones once a subsequent frame has no request.
            if (!out.hero.equals(HeroAppearance.all().get(actor))
                    || (!Float.isNaN(out.age) && out.age != age)) {
                ACTIVE.remove(target);
                return;
            }
            if (out.age != age) out.begin(age);
            out.captured = now;
            if (out.seen.put(this, Boolean.TRUE) != null) return;
            if (root == null) root = Bone.bake(model);
            float s = scale * ClientHitFeedback.flashScale(actor);
            root.collect(out, s, anchor * s + lift);
        }
    }

    private static final class Bone {
        final ModelPart part;
        final ArrayList<Bone> children = new ArrayList<>();
        final Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
        final Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);

        Bone(ModelPart part) { this.part = part; }

        static Bone bake(ModelPart model) {
            Bone root = new Bone(model);
            Map<String, Bone> paths = new HashMap<>();
            paths.put("", root);
            model.visit(new PoseStack(), (pose, path, index, cube) -> {
                Bone bone = resolve(paths, path);
                // Shaped faces and imported triangles replace vanilla Cube vertices after baking.
                // The nominal cube bounds can be entirely unrelated to the visible mesh.
                for (var face : cube.polygons) for (var v : face.vertices()) {
                    float x = v.worldX(), y = v.worldY(), z = v.worldZ();
                    bone.min.set(Math.min(bone.min.x, x), Math.min(bone.min.y, y), Math.min(bone.min.z, z));
                    bone.max.set(Math.max(bone.max.x, x), Math.max(bone.max.y, y), Math.max(bone.max.z, z));
                }
            });
            return root;
        }

        private static Bone resolve(Map<String, Bone> paths, String path) {
            Bone found = paths.get(path);
            if (found != null) return found;
            int slash = path.lastIndexOf('/');
            Bone parent = resolve(paths, slash < 0 ? "" : path.substring(0, slash));
            Bone node = new Bone(parent.part.getChild(path.substring(slash + 1)));
            paths.put(path, node);
            parent.children.add(node);
            return node;
        }

        void collect(Samples out, float scale, float shiftY) {
            if (!part.visible) return;
            out.stack.pushPose();
            part.translateAndRotate(out.stack);
            if (!part.skipDraw && min.x <= max.x) {
                var matrix = out.stack.last().pose();
                for (int i = 0; i < 8; i++) {
                    Vector3f p = matrix.transformPosition((i & 1) == 0 ? min.x : max.x,
                            (i & 2) == 0 ? min.y : max.y, (i & 4) == 0 ? min.z : max.z, out.scratch);
                    out.add(p.set(-p.x * scale, shiftY - p.y * scale, p.z * scale));
                }
            }
            for (int i = 0; i < children.size(); i++) children.get(i).collect(out, scale, shiftY);
            out.stack.popPose();
        }
    }
}
