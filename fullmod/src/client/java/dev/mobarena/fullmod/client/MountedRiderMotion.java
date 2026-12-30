package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.visual.GpuSkillFx;
import dev.mobarena.fullmod.visual.SkeletonVisuals;
import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Historical saddle motion, sampled only for rendering. There is still exactly one combat actor. */
public final class MountedRiderMotion {
    /** Model pixels and model-space radians (ModelPart's Z/Y/X rotation order). */
    public record Pose(float x, float y, float z, float pitch, float yaw, float roll) {
        static final Pose ZERO = new Pose(0, 0, 0, 0, 0, 0);
        static Pose of(ModelPart part) { return new Pose(part.x, part.y, part.z, part.xRot, part.yRot, part.zRot); }
        Matrix4f matrix() { return new Matrix4f().translation(x, y, z).rotateZYX(roll, yaw, pitch); }
        void add(ModelPart part) { part.x += x; part.y += y; part.z += z; part.xRot += pitch; part.yRot += yaw; part.zRot += roll; }
    }
    public record View(Pose mount, Pose rider, float stride, boolean climbing) {
        static final View REST = new View(Pose.ZERO, Pose.ZERO, Float.NaN, false);
    }
    private record Sample(double tick, Pose pose) {}
    private static final int MAX_ACTORS = 1024, MAX_SAMPLES = 64;
    private static final double DELAY_TICKS = 1; // Exact historical tap: 0.05 s, before secondary damping.
    private static final double SAMPLE_STEP_TICKS = .05; // <=400 samples/s; 64 entries retain >=160 ms.
    private static final double OMEGA = 70; // Critically damped secondary seat response, in seconds^-1.
    private static final Map<Integer, History> HISTORIES = new LinkedHashMap<>();
    private static final Map<Integer, Gait> GAITS = new LinkedHashMap<>();
    private static final class Gait {
        final LivingEntity owner; final String hero;
        float frame, rawStride, stride; double tick;
        Gait(LivingEntity owner, String hero, float frame, float stride, double tick) {
            this.owner=owner; this.hero=hero; this.frame=frame; this.rawStride=this.stride=stride; this.tick=tick;
        }
    }
    private static ClientLevel world;
    private static ArenaCatalog.Snapshot generation;
    private static final class History {
        final LivingEntity owner; final String hero, mode;
        final ArrayDeque<Sample> samples = new ArrayDeque<>();
        final double[] value = new double[6], velocity = new double[6];
        double lastTick; float frame;
        Pose output;
        History(LivingEntity owner, String hero, String mode, double tick, float frame, Pose pose) {
            this.owner = owner; this.hero = hero; this.mode = mode; this.lastTick = tick; this.frame = frame;
            this.output = pose; samples.add(new Sample(tick, pose));
            for (int i = 0; i < 6; i++) value[i] = component(pose, i);
        }
    }

    private MountedRiderMotion() {}

    /** Immutable extraction result reused by normal, flash and mount submissions. */
    public static boolean isDismounted(String hero, int actor) {
        if (actor < 0 || hero == null) return false;
        if ("skeleton_horse_rider".equals(hero)) return SkeletonVisuals.hasStatus(actor, "horse_dismounted_v6");
        if ("spider_jockey".equals(hero)) {
            return SkeletonVisuals.hasStatus(actor, "jockey_dismounted_v23")
                    || ClientStatusCounts.count(actor, "jockey_dismounted_v23") > 0;
        }
        return false;
    }

    public static View prepare(int actor, String hero, float frame, float stride, float speed, boolean seated) {
        if (!seated || !layered(hero)) { if (actor >= 0 && layered(hero)) clear(actor); return View.REST; }
        stride = stride(actor, hero, frame, stride);
        boolean climbing = "spider_jockey".equals(hero) && MonsterCostumePose.climbingSpider(owner(actor));
        if (climbing) {
            stride = (float)EngineClock.engineTicksToLegacy(frame, world) * .65F;
            speed = Math.max(.78F, speed);
        }
        Pose mount = support(actor, hero, stride, speed);
        if (climbing) mount = new Pose(mount.x, mount.y, mount.z, mount.pitch - .14F, mount.yaw, mount.roll);
        return new View(mount, delayed(actor, hero, "layer", frame, mount), stride, climbing);
    }

    /** Applying the matrix before layer extraction also keeps native held items attached to the rider's hands. */
    static void avatar(PlayerModel model, AvatarRenderState state) {
        String hero = HeroAppearance.all().get(state.id);
        if (!layered(hero)) return;
        boolean seated = !isDismounted(hero, state.id);
        View view = prepare(state.id, hero, state.ageInTicks, state.walkAnimationPos, state.walkAnimationSpeed, seated);
        if ("skeleton_horse_rider".equals(hero) && seated) {
            float speed = Math.clamp(state.walkAnimationSpeed, 0, 1);
            float gait = (Float.isFinite(view.stride) ? view.stride : state.walkAnimationPos) * 0.76F;
            float bob = (float) Math.sin(gait * 2.0F) * speed;
            float actionWeight = Math.clamp(PlayerActions.rigSample(state.id).weight(), 0, 1);
            float postureBlend = 1.0F - actionWeight;
            // Proper cavalry posture: cancel vanilla walking arm-swing!
            // Left hand grips the reins forward-inward; right weapon arm holds the lance in a controlled couched stance.
            if (postureBlend > 0.01F) {
                float reinX = -0.74F - speed * 0.16F + bob * 0.04F;
                float reinY = 0.28F;
                float reinZ = 0.08F;
                float lanceX = -0.52F - speed * 0.34F - bob * 0.03F;
                float lanceY = -0.14F;
                float lanceZ = -0.10F;
                model.leftArm.xRot = lerp(model.leftArm.xRot, reinX, postureBlend);
                model.leftArm.yRot = lerp(model.leftArm.yRot, reinY, postureBlend);
                model.leftArm.zRot = lerp(model.leftArm.zRot, reinZ, postureBlend);
                model.rightArm.xRot = lerp(model.rightArm.xRot, lanceX, postureBlend);
                model.rightArm.yRot = lerp(model.rightArm.yRot, lanceY, postureBlend);
                model.rightArm.zRot = lerp(model.rightArm.zRot, lanceZ, postureBlend);
            }
            // Torso leans forward into the gallop; head counter-pitches to keep gaze level ahead.
            float lean = (0.09F + speed * 0.24F) * (1.0F - actionWeight * 0.55F);
            model.body.xRot += lean;
            model.head.xRot -= speed * 0.09F * (1.0F - actionWeight * 0.55F);
        }
        for (ModelPart part : new ModelPart[]{model.head,model.body,model.rightArm,model.leftArm,model.rightLeg,model.leftLeg})
            transform(part, view.rider.matrix().mul(Pose.of(part).matrix()));
    }

    /** The same frozen extraction sample is used by humanoid ribbon endpoints. */
    static synchronized void point(int actor, float partial, Vector3f point) {
        bind();
        LivingEntity living = owner(actor);
        String hero = HeroAppearance.all().get(actor);
        if (living == null || !layered(hero)) return;
        boolean seated = !isDismounted(hero, actor);
        View view = prepare(actor, hero, living.tickCount + partial, living.walkAnimation.position(partial),
                living.walkAnimation.speed(partial), seated);
        view.rider.matrix().transformPosition(point);
    }

    private static synchronized float stride(int actor, String hero, float frame, float rawStride) {
        bind();
        LivingEntity living = owner(actor);
        if (living == null) return rawStride;
        double tick = ClientHitFeedback.animationTicks(actor, GpuSkillFx.visualTimeNanos()/50_000_000.0);
        Gait gait = GAITS.get(actor);
        if (gait == null || gait.owner != living || !gait.hero.equals(hero) || frame < gait.frame || frame-gait.frame > 10) {
            if (GAITS.size() >= MAX_ACTORS && gait == null) GAITS.remove(GAITS.keySet().iterator().next());
            GAITS.put(actor,new Gait(living,hero,frame,rawStride,tick)); return rawStride;
        }
        if (frame == gait.frame) return gait.stride;
        double elapsed = (frame - gait.frame) * EngineClock.msPerTick(world) / EngineClock.LEGACY_MS_PER_TICK;
        if (elapsed > .00001) gait.stride += (rawStride-gait.rawStride)
                * (float)Math.clamp((tick-gait.tick)/elapsed,0,1);
        gait.frame=frame; gait.rawStride=rawStride; gait.tick=Math.max(tick,gait.tick);
        return gait.stride;
    }

    static void seated(ModelPart leg, Pose rider, float yaw) {
        seated(leg, rider, yaw, -1.4137F);
    }

    static void seated(ModelPart leg, Pose rider, float yaw, float thighPitch) {
        var bind = leg.getInitialPose();
        Matrix4f seated = new Matrix4f().translation(bind.x(),bind.y(),bind.z()).rotateZYX(yaw*.4F,yaw,thighPitch);
        transform(leg,rider.matrix().mul(seated));
    }

    private static void transform(ModelPart part, Matrix4f transform) {
        Vector3f position = transform.getTranslation(new Vector3f());
        Vector3f rotation = transform.getNormalizedRotation(new Quaternionf()).getEulerAnglesZYX(new Vector3f());
        part.setPos(position.x,position.y,position.z); part.setRotation(rotation.x,rotation.y,rotation.z);
    }

    /** Chicken's rider is a child bone, so cancel the immediate parent transform before applying its history. */
    static void chicken(Function<String, ModelPart> parts, int actor, float frame, float stride, float speed) {
        ModelPart body = parts.apply("body"), rider = parts.apply("rider");
        if (body == null || rider == null || actor < 0) return;
        support(actor, "chicken_jockey", stride, speed).add(body);
        Pose current = Pose.of(body);
        Pose follower = delayed(actor, "chicken_jockey", "child", frame, current);
        Matrix4f relative = current.matrix().invert().mul(follower.matrix()).mul(Pose.of(rider).matrix());
        transform(rider, relative);
    }

    /** This very same current support is applied to the mount, rather than an unrendered synthetic target. */
    private static Pose support(int actor, String hero, float stride, float speed) {
        speed = Math.clamp(speed, 0, 1);
        float gait = stride * (hero.equals("chicken_jockey") ? .78F : .76F);
        float step = (float)Math.sin(gait), doubleStep = (float)Math.sin(gait * 2);
        float lift = hero.equals("skeleton_horse_rider") ? .72F : hero.equals("spider_jockey") ? .38F : .50F;
        BonePose hit = actor >= 0 ? FeedbackActionAdapters.receive(actor) : BonePose.REST;
        float w = hit.weight();
        return new Pose(0, -Math.abs(step) * speed * lift,
                doubleStep * speed * .09F, step * speed * .015F + hit.body().pitch() * w * .30F,
                0, doubleStep * speed * .012F + hit.body().roll() * w * .30F);
    }

    private static synchronized Pose delayed(int actor, String hero, String mode, float frame, Pose current) {
        bind();
        LivingEntity living = owner(actor);
        if (living == null || !hero.equals(HeroAppearance.all().get(actor))) { clear(actor); return current; }
        double tick = ClientHitFeedback.animationTicks(actor, GpuSkillFx.visualTimeNanos() / 50_000_000.0);
        History state = HISTORIES.get(actor);
        if (state == null || state.owner != living || !state.hero.equals(hero) || !state.mode.equals(mode)
                || tick < state.lastTick - .01 || tick - state.lastTick > 10) {
            if (HISTORIES.size() >= MAX_ACTORS && state == null) HISTORIES.remove(HISTORIES.keySet().iterator().next());
            state = new History(living, hero, mode, tick, frame, current);
            HISTORIES.put(actor, state);
            return current;
        }
        tick = Math.max(tick, state.lastTick); // A frozen clock may jitter by microseconds between its two nano samples.
        // setupAnim also runs for white-flash draws and scratch endpoint queries. Never integrate twice per frame.
        if (state.frame == frame) return state.output;
        state.frame = frame;
        Sample last = state.samples.peekLast();
        if (last == null || tick - last.tick >= SAMPLE_STEP_TICKS) state.samples.addLast(new Sample(tick, current));
        while (state.samples.size() > MAX_SAMPLES) state.samples.removeFirst();
        Pose target = historical(state.samples, tick - DELAY_TICKS);
        double dt = Math.clamp((tick - state.lastTick) / 20, 0, .1);
        state.lastTick = tick;
        double decay = Math.exp(-OMEGA * dt);
        for (int i = 0; i < 6; i++) {
            double goal = component(target, i);
            if (i >= 3) goal = state.value[i] + Math.IEEEremainder(goal - state.value[i], Math.PI * 2);
            double error = state.value[i] - goal, coupled = state.velocity[i] + OMEGA * error;
            state.value[i] = goal + (error + coupled * dt) * decay;
            state.velocity[i] = (state.velocity[i] - OMEGA * coupled * dt) * decay;
        }
        state.output = new Pose((float)state.value[0], (float)state.value[1], (float)state.value[2],
                (float)state.value[3], (float)state.value[4], (float)state.value[5]);
        return state.output;
    }

    private static Pose historical(ArrayDeque<Sample> samples, double tick) {
        Sample before = samples.peekFirst();
        if (before == null) return Pose.ZERO;
        for (Sample after : samples) {
            if (after.tick >= tick) {
                float mix = (float)Math.clamp((tick - before.tick) / Math.max(.000001, after.tick - before.tick), 0, 1);
                return new Pose(lerp(before.pose.x, after.pose.x, mix), lerp(before.pose.y, after.pose.y, mix),
                        lerp(before.pose.z, after.pose.z, mix), angle(before.pose.pitch, after.pose.pitch, mix),
                        angle(before.pose.yaw, after.pose.yaw, mix), angle(before.pose.roll, after.pose.roll, mix));
            }
            before = after;
        }
        return before.pose;
    }

    public static synchronized void clear() { HISTORIES.clear(); GAITS.clear(); world = Minecraft.getInstance().level; generation = ArenaCatalog.clientSnapshot(); }
    public static synchronized void clear(int actor) { HISTORIES.remove(actor); GAITS.remove(actor); }
    static synchronized void tick() {
        bind();
        GAITS.entrySet().removeIf(entry -> owner(entry.getKey()) != entry.getValue().owner
                || !entry.getValue().hero.equals(HeroAppearance.all().get(entry.getKey()))
                || isDismounted(entry.getValue().hero, entry.getKey()));
        HISTORIES.entrySet().removeIf(entry -> owner(entry.getKey()) != entry.getValue().owner
                || !entry.getValue().hero.equals(HeroAppearance.all().get(entry.getKey()))
                || isDismounted(entry.getValue().hero, entry.getKey()));
    }
    private static void bind() {
        if (world != Minecraft.getInstance().level || generation != ArenaCatalog.clientSnapshot()) clear();
    }
    private static LivingEntity owner(int actor) {
        return world != null && world.getEntity(actor) instanceof LivingEntity living && living.isAlive() && !living.isRemoved() && !living.isInvisible()
                && !living.isSpectator() ? living : null;
    }
    static boolean layeredActor(int actor) { return layered(HeroAppearance.all().get(actor)); }
    private static boolean layered(String hero) { return "skeleton_horse_rider".equals(hero) || "spider_jockey".equals(hero); }
    private static float lerp(float a, float b, float t) { return a + (b-a)*t; }
    private static float angle(float a, float b, float t) { return a + (float)Math.IEEEremainder(b-a, Math.PI*2)*t; }
    private static float component(Pose pose, int i) {
        return switch (i) { case 0 -> pose.x; case 1 -> pose.y; case 2 -> pose.z; case 3 -> pose.pitch; case 4 -> pose.yaw; default -> pose.roll; };
    }
}
