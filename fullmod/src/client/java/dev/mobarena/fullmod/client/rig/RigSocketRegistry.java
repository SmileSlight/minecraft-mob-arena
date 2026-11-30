package dev.mobarena.fullmod.client.rig;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mobarena.fullmod.client.BonePose;
import dev.mobarena.fullmod.client.ClientHover;
import dev.mobarena.fullmod.client.ClientMotion;
import dev.mobarena.fullmod.client.PlayerActions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * World-space skeletal socket registry updated every render frame directly from posed
 * {@link ModelPart} hierarchies with zero drift, plus an off-screen fallback evaluator.
 *
 * <p><b>Architecture invariant:</b> World-space sockets exist strictly for client presentation
 * (weapon trails, cast sparks, muzzle flashes, silk lines, ground dust). Server hitboxes and
 * damage are never read from client sockets.</p>
 */
public final class RigSocketRegistry {
    public static final String HEAD = "HeadSocket";
    public static final String CHEST = "ChestSocket";
    public static final String LEFT_HAND = "LeftHandSocket";
    public static final String RIGHT_HAND = "RightHandSocket";
    public static final String WEAPON_BASE = "WeaponBase";
    public static final String WEAPON_TIP = "WeaponTip";
    public static final String GROUND = "GroundSocket";
    public static final String CENTER = "CenterSocket";
    public static final String BACK = "BackSocket";
    public static final String SPINNERET = "SpinneretSocket";
    public static final String MOUTH = "MouthSocket";

    public static final float DEFAULT_WEAPON_TIP_LENGTH = 1.45F;
    private static final long FRESH_NANOS = 80_000_000L; // 80ms freshness before off-screen fallback
    private static final int MAX_ACTORS = 512;

    /** World-space position + orthonormal forward/up basis for a named skeletal socket. */
    public record SocketTransform(Vec3 position, Vec3 forward, Vec3 up, long updatedNanos) {}

    private static final Map<Integer, Map<String, SocketTransform>> ACTORS = new HashMap<>();
    private static ClientLevel world;

    private RigSocketRegistry() {}

    /**
     * Walks the exact posed 17-bone humanoid {@link ModelPart} hierarchy and records world-space
     * transforms for every standard socket.
     */
    public static void updateHumanoid(int actorId, Function<String, ModelPart> parts,
                                      Vec3 entityOrigin, float entityScale, float renderYawDeg,
                                      BonePose rootPose, float modelScale, float anchorPixels,
                                      float liftBlocks, float weaponTipLength, long nowNanos) {
        if (actorId < 0 || parts == null || entityOrigin == null) return;
        checkWorld();
        Map<String, SocketTransform> map = actorMap(actorId);

        Matrix4f base = buildEntityModelMatrix(entityScale, renderYawDeg, rootPose,
                modelScale, anchorPixels, liftBlocks, false);

        // GroundSocket directly at entity render feet origin
        Vec3 forwardYaw = yawForward(renderYawDeg);
        map.put(GROUND, new SocketTransform(entityOrigin, forwardYaw, new Vec3(0, 1, 0), nowNanos));

        // Walk hierarchy chains cleanly
        recordChainSocket(map, CENTER, base, entityOrigin, parts,
                new String[]{RigSkeleton.ROOT, RigSkeleton.PELVIS},
                0.0F, 0.0F, 0.0F, nowNanos);
        recordChainSocket(map, CHEST, base, entityOrigin, parts,
                new String[]{RigSkeleton.ROOT, RigSkeleton.PELVIS, RigSkeleton.SPINE, RigSkeleton.CHEST},
                0.0F, 4.0F / 16.0F, 0.0F, nowNanos);
        recordChainSocket(map, BACK, base, entityOrigin, parts,
                new String[]{RigSkeleton.ROOT, RigSkeleton.PELVIS, RigSkeleton.SPINE, RigSkeleton.CHEST},
                0.0F, 4.0F / 16.0F, 3.2F / 16.0F, nowNanos);
        recordChainSocket(map, HEAD, base, entityOrigin, parts,
                new String[]{RigSkeleton.ROOT, RigSkeleton.PELVIS, RigSkeleton.SPINE, RigSkeleton.CHEST, RigSkeleton.HEAD},
                0.0F, -4.0F / 16.0F, 0.0F, nowNanos);
        recordChainSocket(map, MOUTH, base, entityOrigin, parts,
                new String[]{RigSkeleton.ROOT, RigSkeleton.PELVIS, RigSkeleton.SPINE, RigSkeleton.CHEST, RigSkeleton.HEAD},
                0.0F, -2.0F / 16.0F, -4.0F / 16.0F, nowNanos);
        recordChainSocket(map, LEFT_HAND, base, entityOrigin, parts,
                new String[]{RigSkeleton.ROOT, RigSkeleton.PELVIS, RigSkeleton.SPINE, RigSkeleton.CHEST,
                        RigSkeleton.UPPER_ARM_L, RigSkeleton.FOREARM_L, RigSkeleton.HAND_L},
                0.0F, 0.5F / 16.0F, -1.5F / 16.0F, nowNanos);
        recordChainSocket(map, RIGHT_HAND, base, entityOrigin, parts,
                new String[]{RigSkeleton.ROOT, RigSkeleton.PELVIS, RigSkeleton.SPINE, RigSkeleton.CHEST,
                        RigSkeleton.UPPER_ARM_R, RigSkeleton.FOREARM_R, RigSkeleton.HAND_R},
                0.0F, 0.5F / 16.0F, -1.5F / 16.0F, nowNanos);

        // WeaponBase at right hand grip; WeaponTip ~1.45 blocks out along the sword blade axis!
        float tipLen = weaponTipLength > 0.1F ? weaponTipLength : DEFAULT_WEAPON_TIP_LENGTH;
        recordChainSocket(map, WEAPON_BASE, base, entityOrigin, parts,
                new String[]{RigSkeleton.ROOT, RigSkeleton.PELVIS, RigSkeleton.SPINE, RigSkeleton.CHEST,
                        RigSkeleton.UPPER_ARM_R, RigSkeleton.FOREARM_R, RigSkeleton.HAND_R},
                0.0F, 0.5F / 16.0F, -2.0F / 16.0F, nowNanos);
        recordChainSocket(map, WEAPON_TIP, base, entityOrigin, parts,
                new String[]{RigSkeleton.ROOT, RigSkeleton.PELVIS, RigSkeleton.SPINE, RigSkeleton.CHEST,
                        RigSkeleton.UPPER_ARM_R, RigSkeleton.FOREARM_R, RigSkeleton.HAND_R},
                0.0F, 0.22F * tipLen, -(0.125F + tipLen * 0.975F), nowNanos);
    }

    /**
     * Walks a non-humanoid (monster) articulated {@link ModelPart} tree (e.g. Spider) and records
     * world-space transforms for {@code HeadSocket}, {@code MouthSocket}, {@code SpinneretSocket},
     * {@code ChestSocket}, {@code CenterSocket}, {@code BackSocket}, {@code GroundSocket}, and fangs.
     */
    public static void updateMonster(int actorId, String style, Function<String, ModelPart> parts,
                                     Vec3 entityOrigin, float entityScale, float renderYawDeg,
                                     BonePose rootPose, float modelScale, float anchorPixels,
                                     float liftBlocks, long nowNanos) {
        if (actorId < 0 || parts == null || entityOrigin == null) return;
        checkWorld();
        Map<String, SocketTransform> map = actorMap(actorId);

        Matrix4f base = buildEntityModelMatrix(entityScale, renderYawDeg, rootPose,
                modelScale, anchorPixels, liftBlocks, true);

        Vec3 forwardYaw = yawForward(renderYawDeg);
        map.put(GROUND, new SocketTransform(entityOrigin, forwardYaw, new Vec3(0, 1, 0), nowNanos));

        recordChainSocket(map, CENTER, base, entityOrigin, parts, new String[]{RigSkeleton.BODY}, 0, 0, 0, nowNanos);
        recordChainSocket(map, CHEST, base, entityOrigin, parts, new String[]{RigSkeleton.BODY}, 0, -1.0F / 16.0F, -1.5F / 16.0F, nowNanos);
        recordChainSocket(map, HEAD, base, entityOrigin, parts, new String[]{RigSkeleton.BODY, RigSkeleton.HEAD}, 0, 0, -1.0F / 16.0F, nowNanos);
        recordChainSocket(map, MOUTH, base, entityOrigin, parts, new String[]{RigSkeleton.BODY, RigSkeleton.HEAD}, 0, 1.4F / 16.0F, -4.2F / 16.0F, nowNanos);

        if (parts.apply(RigSkeleton.ABDOMEN) != null) {
            recordChainSocket(map, BACK, base, entityOrigin, parts,
                    new String[]{RigSkeleton.BODY, RigSkeleton.ABDOMEN},
                    0, -4.5F / 16.0F, 0, nowNanos);
            if (parts.apply(RigSkeleton.SPINNERETS) != null) {
                recordChainSocket(map, SPINNERET, base, entityOrigin, parts,
                        new String[]{RigSkeleton.BODY, RigSkeleton.ABDOMEN, RigSkeleton.SPINNERETS},
                        0, 0, 2.2F / 16.0F, nowNanos);
            } else {
                recordChainSocket(map, SPINNERET, base, entityOrigin, parts,
                        new String[]{RigSkeleton.BODY, RigSkeleton.ABDOMEN},
                        0, 1.5F / 16.0F, 6.2F / 16.0F, nowNanos);
            }
        } else {
            recordChainSocket(map, BACK, base, entityOrigin, parts, new String[]{RigSkeleton.BODY}, 0, -2.0F / 16.0F, 3.0F / 16.0F, nowNanos);
        }

        // Fang/claw weapon endpoints for spiders & creatures
        if (parts.apply(RigSkeleton.JAW_R) != null) {
            recordChainSocket(map, RIGHT_HAND, base, entityOrigin, parts,
                    new String[]{RigSkeleton.BODY, RigSkeleton.HEAD, RigSkeleton.JAW_R}, 0, 0.5F / 16.0F, -1.2F / 16.0F, nowNanos);
            recordChainSocket(map, WEAPON_BASE, base, entityOrigin, parts,
                    new String[]{RigSkeleton.BODY, RigSkeleton.HEAD, RigSkeleton.JAW_R}, 0, 0.3F / 16.0F, -0.8F / 16.0F, nowNanos);
            recordChainSocket(map, WEAPON_TIP, base, entityOrigin, parts,
                    new String[]{RigSkeleton.BODY, RigSkeleton.HEAD, RigSkeleton.JAW_R}, 0, 2.2F / 16.0F, -2.4F / 16.0F, nowNanos);
        }
        if (parts.apply(RigSkeleton.JAW_L) != null) {
            recordChainSocket(map, LEFT_HAND, base, entityOrigin, parts,
                    new String[]{RigSkeleton.BODY, RigSkeleton.HEAD, RigSkeleton.JAW_L}, 0, 0.5F / 16.0F, -1.2F / 16.0F, nowNanos);
        }
    }

    /**
     * Returns the latest world-space {@link SocketTransform} for {@code (actorId, socketName)}.
     * Falls back cleanly to a live entity-based estimate when the entity is off-screen or in first-person!
     */
    public static SocketTransform get(int actorId, String socketName, float partialTick) {
        if (actorId < 0 || socketName == null) return null;
        checkWorld();
        long now = System.nanoTime();
        Map<String, SocketTransform> map = ACTORS.get(actorId);
        if (map != null) {
            SocketTransform cached = map.get(socketName);
            if (cached != null && (now - cached.updatedNanos) <= FRESH_NANOS) {
                return cached;
            }
        }
        return fallbackSocket(actorId, socketName, partialTick, now);
    }

    /** Convenience accessor returning just the world-space position of {@code socketName}, or null. */
    public static Vec3 position(int actorId, String socketName, float partialTick) {
        SocketTransform t = get(actorId, socketName, partialTick);
        return t != null ? t.position() : null;
    }

    /** Returns an unmodifiable snapshot of all sockets currently cached for {@code actorId}. */
    public static Map<String, SocketTransform> allOf(int actorId) {
        checkWorld();
        Map<String, SocketTransform> map = ACTORS.get(actorId);
        return map != null ? Collections.unmodifiableMap(map) : Map.of();
    }

    /** Computes the entity render origin (interpolated world position + prediction motion + hover). */
    public static Vec3 renderOrigin(LivingEntity living, float partialTick) {
        Vec3 base = living.getPosition(partialTick);
        Vec3 motion = ClientMotion.visualOffset(living.getId());
        double hover = ClientHover.offset(living.getId());
        double scale = living.getScale();
        return base.add(motion.x * scale, (motion.y + hover) * scale, motion.z * scale);
    }

    public static void tick(ClientLevel level) {
        if (level != world) {
            clear();
            world = level;
            return;
        }
        if (level == null || ACTORS.isEmpty()) return;
        ACTORS.keySet().removeIf(id -> {
            Entity entity = level.getEntity(id);
            return entity == null || entity.isRemoved();
        });
    }

    public static void clear() {
        ACTORS.clear();
        world = Minecraft.getInstance().level;
    }

    public static void clear(int actorId) {
        ACTORS.remove(actorId);
    }

    private static void checkWorld() {
        ClientLevel current = Minecraft.getInstance().level;
        if (current != world) {
            ACTORS.clear();
            world = current;
        }
    }

    private static Map<String, SocketTransform> actorMap(int actorId) {
        Map<String, SocketTransform> map = ACTORS.get(actorId);
        if (map == null) {
            if (ACTORS.size() >= MAX_ACTORS) ACTORS.remove(ACTORS.keySet().iterator().next());
            map = new HashMap<>(16);
            ACTORS.put(actorId, map);
        }
        return map;
    }

    /**
     * Exact reproduction of AvatarRenderer + PlayerActionRootMixin + CostumeLayer matrix chain
     * in world-relative space (adding {@code entityOrigin} yields exact world coordinates).
     */
    private static Matrix4f buildEntityModelMatrix(float entityScale, float renderYawDeg, BonePose rootPose,
                                                   float modelScale, float anchorPixels, float liftBlocks,
                                                   boolean monster) {
        Matrix4f m = new Matrix4f();
        // 1. Body yaw rotation (vanilla setupRotations applies Ry(180 - bodyRot))
        m.rotateY((float) Math.toRadians(180.0F - renderYawDeg));
        // 2. Whole-body action/receive root pose around y=0.9 pivot
        if (rootPose != null && rootPose.active()) {
            float w = rootPose.weight();
            m.translate(rootPose.x() * w, rootPose.y() * w, rootPose.z() * w);
            m.translate(0.0F, 0.9F, 0.0F);
            m.rotateX(rootPose.pitch() * w);
            m.rotateY(rootPose.yaw() * w);
            m.rotateZ(rootPose.roll() * w);
            m.translate(0.0F, -0.9F, 0.0F);
        }
        // 3. LivingEntityRenderer flip + AvatarRenderer 15/16 scale + translate(0, -1.501, 0)
        float avatarScale = (15.0F / 16.0F) * entityScale;
        m.scale(-avatarScale, -avatarScale, avatarScale);
        m.translate(0.0F, -1.501F, 0.0F);
        // 4. CostumeLayer translate(0, 1.5 - lift, 0) + scale(visualScale) + translate(0, -anchor/16, 0)
        m.translate(0.0F, 1.5F - liftBlocks, 0.0F);
        float anatomyScale = monster ? (16.0F / 15.0F) : 1.0F;
        float visualScale = modelScale * anatomyScale;
        m.scale(visualScale, visualScale, visualScale);
        m.translate(0.0F, -anchorPixels / 16.0F, 0.0F);
        return m;
    }

    private static void recordChainSocket(Map<String, SocketTransform> map, String socketName,
                                          Matrix4f baseMatrix, Vec3 entityOrigin,
                                          Function<String, ModelPart> parts, String[] chain,
                                          float localX, float localY, float localZ, long nowNanos) {
        PoseStack stack = new PoseStack();
        stack.last().pose().set(baseMatrix);
        for (String boneName : chain) {
            ModelPart part = parts.apply(boneName);
            if (part != null) part.translateAndRotate(stack);
        }
        Matrix4f mat = stack.last().pose();
        Vector3f pos = mat.transformPosition(new Vector3f(localX, localY, localZ));
        // In ModelPart space: forward is -Z, up is -Y (flipped back to world +Y by scale(-1, -1, 1))
        Vector3f fwd = mat.transformDirection(new Vector3f(0.0F, 0.0F, -1.0F));
        Vector3f up = mat.transformDirection(new Vector3f(0.0F, -1.0F, 0.0F));
        if (fwd.lengthSquared() > 1.0e-6F) fwd.normalize();
        else fwd.set(0, 0, 1);
        if (up.lengthSquared() > 1.0e-6F) up.normalize();
        else up.set(0, 1, 0);

        Vec3 worldPos = new Vec3(entityOrigin.x + pos.x, entityOrigin.y + pos.y, entityOrigin.z + pos.z);
        map.put(socketName, new SocketTransform(worldPos, new Vec3(fwd.x, fwd.y, fwd.z), new Vec3(up.x, up.y, up.z), nowNanos));
    }

    /** Off-screen / first-person fallback so effects never drift or return null when culled. */
    private static SocketTransform fallbackSocket(int actorId, String socketName, float partialTick, long nowNanos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        Entity entity = mc.level.getEntity(actorId);
        if (!(entity instanceof LivingEntity living)) return null;

        Vec3 origin = renderOrigin(living, partialTick);
        float yaw = PlayerActions.renderYaw(actorId, Mth.rotLerp(partialTick, living.yBodyRotO, living.yBodyRot));
        Vec3 fwd = yawForward(yaw);
        Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);
        Vec3 up = new Vec3(0.0, 1.0, 0.0);
        float h = living.getBbHeight();

        // If actor has an active humanoid LayeredAnimator, evaluate weapon/hand via the exact bone chain!
        LayeredAnimator anim = ActorAnimatorStore.get(actorId);
        if (!inFallback && anim != null && anim.archetype() == RigSkeleton.Archetype.HUMANOID
                && (WEAPON_BASE.equals(socketName) || WEAPON_TIP.equals(socketName)
                || RIGHT_HAND.equals(socketName) || LEFT_HAND.equals(socketName))) {
            inFallback = true;
            try {
                return fallbackHumanoidHand(actorId, living, origin, yaw, socketName, partialTick, nowNanos);
            } finally {
                inFallback = false;
            }
        }

        Vec3 pos = switch (socketName) {
            case GROUND -> origin;
            case CENTER -> origin.add(0, h * 0.50, 0);
            case CHEST -> origin.add(0, h * 0.68, 0);
            case BACK -> origin.add(0, h * 0.66, 0).subtract(fwd.scale(0.28));
            case HEAD -> origin.add(0, h * 0.88, 0);
            case MOUTH -> origin.add(0, h * 0.82, 0).add(fwd.scale(0.32));
            case SPINNERET -> origin.add(0, h * 0.52, 0).subtract(fwd.scale(0.75));
            case LEFT_HAND -> origin.add(0, h * 0.56, 0).subtract(right.scale(0.36)).add(fwd.scale(0.22));
            case RIGHT_HAND, WEAPON_BASE -> origin.add(0, h * 0.56, 0).add(right.scale(0.36)).add(fwd.scale(0.22));
            case WEAPON_TIP -> origin.add(0, h * 0.62, 0).add(right.scale(0.38)).add(fwd.scale(1.45));
            default -> origin.add(0, h * 0.55, 0);
        };
        return new SocketTransform(pos, fwd, up, nowNanos);
    }

    private static boolean inFallback;

    private static SocketTransform fallbackHumanoidHand(int actorId, LivingEntity living, Vec3 origin,
                                                        float yaw, String socketName, float partialTick, long nowNanos) {
        float age = living.tickCount + partialTick;
        float walkPos = living.walkAnimation.position(partialTick);
        float walkSpeed = living.walkAnimation.speed(partialTick);
        float headPitch = Mth.rotLerp(partialTick, living.xRotO, living.getXRot());
        float headYaw = Mth.wrapDegrees(Mth.rotLerp(partialTick, living.yHeadRotO, living.yHeadRot) - yaw);
        Map<String, BoneTransform> pose = MultiJointHumanoidRig.evaluatePose(
                actorId, age, walkPos, walkSpeed, headPitch, headYaw);

        Matrix4f m = buildEntityModelMatrix(living.getScale(), yaw, PlayerActions.rootSample(actorId),
                1.0F, 24.0F, 0.0F, false);
        boolean left = LEFT_HAND.equals(socketName);
        float side = left ? 1.0F : -1.0F;
        applyMatrixJoint(m, 0, 0, 0, pose.get(RigSkeleton.ROOT));
        applyMatrixJoint(m, 0, MultiJointHumanoidRig.PELVIS_Y, 0, pose.get(RigSkeleton.PELVIS));
        applyMatrixJoint(m, 0, MultiJointHumanoidRig.SPINE_OFFSET_Y, 0, pose.get(RigSkeleton.SPINE));
        applyMatrixJoint(m, 0, MultiJointHumanoidRig.CHEST_OFFSET_Y, 0, pose.get(RigSkeleton.CHEST));
        applyMatrixJoint(m, side * MultiJointHumanoidRig.SHOULDER_X, MultiJointHumanoidRig.SHOULDER_Y, 0,
                pose.get(left ? RigSkeleton.UPPER_ARM_L : RigSkeleton.UPPER_ARM_R));
        applyMatrixJoint(m, 0, MultiJointHumanoidRig.ELBOW_Y, 0,
                pose.get(left ? RigSkeleton.FOREARM_L : RigSkeleton.FOREARM_R));
        applyMatrixJoint(m, 0, MultiJointHumanoidRig.WRIST_Y, 0,
                pose.get(left ? RigSkeleton.HAND_L : RigSkeleton.HAND_R));

        float lx = 0.0F;
        float ly = WEAPON_TIP.equals(socketName) ? 0.22F * DEFAULT_WEAPON_TIP_LENGTH : 0.5F / 16.0F;
        float lz = WEAPON_TIP.equals(socketName) ? -(0.125F + DEFAULT_WEAPON_TIP_LENGTH * 0.975F) : -2.0F / 16.0F;

        Vector3f pos = m.transformPosition(new Vector3f(lx, ly, lz));
        Vector3f fwd = m.transformDirection(new Vector3f(0, 0, -1)).normalize();
        Vector3f up = m.transformDirection(new Vector3f(0, -1, 0)).normalize();
        return new SocketTransform(
                new Vec3(origin.x + pos.x, origin.y + pos.y, origin.z + pos.z),
                new Vec3(fwd.x, fwd.y, fwd.z),
                new Vec3(up.x, up.y, up.z),
                nowNanos
        );
    }

    private static void applyMatrixJoint(Matrix4f m, float bindX, float bindY, float bindZ, BoneTransform tr) {
        float tx = bindX + (tr != null ? tr.tx() : 0.0F);
        float ty = bindY + (tr != null ? tr.ty() : 0.0F);
        float tz = bindZ + (tr != null ? tr.tz() : 0.0F);
        m.translate(tx / 16.0F, ty / 16.0F, tz / 16.0F);
        if (tr != null) {
            if (tr.rx() != 0.0F || tr.ry() != 0.0F || tr.rz() != 0.0F) {
                m.rotate(new Quaternionf().rotationZYX(tr.rz(), tr.ry(), tr.rx()));
            }
            if (tr.sx() != 1.0F || tr.sy() != 1.0F || tr.sz() != 1.0F) {
                m.scale(tr.sx(), tr.sy(), tr.sz());
            }
        }
    }

    private static Vec3 yawForward(float yawDeg) {
        double rad = Math.toRadians(yawDeg);
        return new Vec3(-Math.sin(rad), 0.0, Math.cos(rad));
    }
}
