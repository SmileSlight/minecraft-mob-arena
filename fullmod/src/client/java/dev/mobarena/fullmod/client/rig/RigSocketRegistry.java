package dev.mobarena.fullmod.client.rig;

import dev.mobarena.fullmod.client.MatchClient;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.mobarena.fullmod.client.BonePose;
import dev.mobarena.fullmod.client.ClientHover;
import dev.mobarena.fullmod.client.ClientHitFeedback;
import dev.mobarena.fullmod.client.FeedbackActionAdapters;
import dev.mobarena.fullmod.client.HeroAppearance;
import dev.mobarena.fullmod.client.ClientMotion;
import dev.mobarena.fullmod.client.PillagerWeaponVisuals;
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

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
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
    public static final String LEFT_FANG = "LeftFangTip";
    public static final String RIGHT_FANG = "RightFangTip";
    public static final String LEFT_WING = "LeftWingTip";
    public static final String RIGHT_WING = "RightWingTip";

    public static final float DEFAULT_WEAPON_TIP_LENGTH = 1.45F;
    private static final long FRESH_NANOS = 80_000_000L; // 80ms freshness before off-screen fallback
    private static final int MAX_ACTORS = 512;

    /** World-space position + orthonormal forward/up basis for a named skeletal socket. */
    public record SocketTransform(Vec3 position, Vec3 forward, Vec3 up, long updatedNanos) {}

    private record ActorSockets(String style, Map<String, SocketTransform> sockets) {}
    private static final Map<Integer, ActorSockets> ACTORS = new HashMap<>();
    private static final Map<String, Joint> MONSTERS = new HashMap<>();
    private static ClientLevel world;

    private RigSocketRegistry() {}

    // Weapon models in six_hero_weapons.py point down -Z from their centered grip.
    // After the item layer's wrist transform the barrel extends along the arm's +Y.
    private static float wristWeaponLength(String hero) {
        if (hero == null) return 0;
        return switch (hero) {
            case "stray" -> 18.35F;
            case "illusioner", "bogged" -> 12F;
            case "parched" -> 10.43F;
            default -> 0F;
        } * (.84F / 16F);
    }

    private static float wristMuzzleY(String hero) {
        return "parched".equals(hero) ? -2.36F * .84F / 16F : 0F;
    }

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
        Map<String, SocketTransform> map = actorMap(actorId, "");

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

        String hero = HeroAppearance.all().get(actorId);
        boolean bow = MultiJointHumanoidRig.leftHandBow(hero);
        String[] weaponChain = {RigSkeleton.ROOT, RigSkeleton.PELVIS, RigSkeleton.SPINE, RigSkeleton.CHEST,
                bow ? RigSkeleton.UPPER_ARM_L : RigSkeleton.UPPER_ARM_R,
                bow ? RigSkeleton.FOREARM_L : RigSkeleton.FOREARM_R,
                bow ? RigSkeleton.HAND_L : RigSkeleton.HAND_R};
        if ("pillager".equals(hero)) {
            PoseStack wrist = new PoseStack();
            applyChain(wrist, parts, weaponChain);
            var weapon = PillagerWeaponPose.solve(wrist.last().pose(), PillagerWeaponVisuals.selector(actorId),
                    FeedbackActionAdapters.pillagerAimWeight(actorId));
            base.mul(weapon.grip());
            writeSocket(map, WEAPON_BASE, base, entityOrigin, 0, 0, 0, false, nowNanos);
            writeSocket(map, WEAPON_TIP, base, entityOrigin, 0, weapon.muzzleY(), weapon.muzzleZ(), false, nowNanos);
            return;
        }
        float wristLength = wristWeaponLength(hero);
        if (wristLength > 0) {
            var wrist = new PoseStack();
            applyChain(wrist, parts, weaponChain);
            base.mul(wrist.last().pose()).rotateX((float) (Math.PI * .5));
            writeSocket(map, WEAPON_BASE, base, entityOrigin, 0, 0, 0, false, nowNanos);
            writeSocket(map, WEAPON_TIP, base, entityOrigin, 0, wristMuzzleY(hero), -wristLength, false, nowNanos);
            return;
        }
        float tipLen = weaponTipLength > 0.1F ? weaponTipLength : DEFAULT_WEAPON_TIP_LENGTH;
        recordChainSocket(map, WEAPON_BASE, base, entityOrigin, parts, weaponChain,
                0.0F, 0.5F / 16.0F, -2.0F / 16.0F, nowNanos);
        recordChainSocket(map, WEAPON_TIP, base, entityOrigin, parts, weaponChain,
                0.0F, 0.22F * tipLen, -(0.125F + tipLen * 0.975F), nowNanos);
    }

    /**
     * Compile only the branches carrying effects. The meshes are already merged with their
     * extensions when this is called, so a socket follows added elbows, knees and other joints.
     * No JSON work or costume/model loading takes place during animation.
     */
    public static void bindMonsterSockets(String style, JsonObject bones) {
        Joint root = new Joint("body");
        if ("ender_dragon".equals(style) || "ender_dragon_grounded".equals(style)) {
            // The triangle mesh shares these joint names, but has different local extents from
            // the box mesh. Its mouth is an authored empty ModelPart in the baked head.
            root.at(bones, CENTER, "ribcage", 0, -1.8F, 3.5F);
            root.at(bones, CHEST, "ribcage", 0, -2, -8);
            root.at(bones, BACK, "ribcage", 0, -10, 6);
            root.at(bones, HEAD, "head", 0, 0, 0);
            root.at(bones, MOUTH, "breath_socket", 0, 0, 0);
            // Local leading edge of the skinned wing, after elbow, wrist and tip rotations.
            if (bones.has("wingtip_left") && bones.has("wingtip_right")) {
                root.at(bones, LEFT_WING, "wingtip_left", 27.05F, -4.55F, 7.16F);
                root.at(bones, RIGHT_WING, "wingtip_right", -27.05F, -4.55F, 7.16F);
            }
            root.at(bones, LEFT_HAND, "left_front_ankle", 0, 0, -2.5F);
            root.at(bones, RIGHT_HAND, "right_front_ankle", 0, 0, -2.5F);
            root.at(bones, WEAPON_BASE, "right_front_ankle", 0, 0, 0);
            root.at(bones, WEAPON_TIP, "right_front_ankle", 0, 0, -6.9F);
            if (bones.has("tail_5")) root.pin(bones, SPINNERET, "tail_5", Pin.REAR);
        } else {
            String torso = switch (style) {
                case "shulker" -> first(bones, "head", "shell", "body");
                case "zombie_nautilus" -> first(bones, "spiral", "head", "body");
                default -> first(bones, "segment_3", "core", "body");
            };
            String head = first(bones, "head", "eye", "face", "layer_2", torso);
            root.pin(bones, CENTER, torso, Pin.MIDDLE);
            root.pin(bones, CHEST, first(bones, "star_core", "sternum_clasp", "segment_1", "layer_2", torso), Pin.FRONT);
            root.pin(bones, BACK, first(bones, "abdomen", "shell", "layer_2", torso), Pin.BACK);
            root.pin(bones, HEAD, head, Pin.MIDDLE);
            if (bones.has("mouth_origin")) {
                // Empty markers on the three skulls are pruned from every material pass.
                root.offset(bones, MOUTH, "mouth_origin");
                root.offset(bones, LEFT_HAND, "mouth_origin_left");
                root.offset(bones, RIGHT_HAND, "mouth_origin_right");
            } else {
                String mouth = first(bones, "iris", "mouth", "muzzle", "jaw", "face_fire", head);
                root.pin(bones, MOUTH, mouth, mouth.equals("head") ? Pin.CHIN : Pin.FRONT);
                root.pin(bones, LEFT_HAND, limb(bones, "left", head), Pin.MIDDLE);
                root.pin(bones, RIGHT_HAND, limb(bones, "right", head), Pin.MIDDLE);
            }
            if (style.equals("bee") && bones.has("wing_left") && bones.has("wing_right")) {
                root.at(bones, LEFT_WING, "wing_left", 5.6F, 0, -2.55F);
                root.at(bones, RIGHT_WING, "wing_right", -5.6F, 0, -2.55F);
            } else if (bones.has("wing_left") && bones.has("wing_right")) {
                root.pin(bones, LEFT_WING, first(bones, "wingtip_left", "wing_left"), Pin.FRONT);
                root.pin(bones, RIGHT_WING, first(bones, "wingtip_right", "wing_right"), Pin.FRONT);
            }
            if (bones.has("fang_tip_left") && bones.has("fang_tip_right")) {
                root.pin(bones, LEFT_FANG, "fang_tip_left", Pin.END);
                root.pin(bones, RIGHT_FANG, "fang_tip_right", Pin.END);
            }
            if (bones.has("spinnerets")) root.at(bones, SPINNERET, "spinnerets", 0, .7F, 0);
            if (bones.has("stinger")) root.pin(bones, SPINNERET, "stinger", Pin.REAR);
            if (bones.has("tail_center")) root.pin(bones, SPINNERET, "tail_center", Pin.REAR);
            if (bones.has("tail_0")) root.pin(bones, SPINNERET, first(bones, "tail_6", "tail_3", "tail_2", "tail_0"), Pin.REAR);

            String right = limb(bones, "right", head);
            String grip = first(bones, "phosphor_nozzle", "storm_talons_right", "stinger_base", "horn_right", "wingtip_right", "gel_arm_right", "cuff_right",
                    "head_right", "sternum_clasp", "eye", "mouth", right);
            String tip = first(bones, "phosphor_nozzle", "storm_talons_right", "stinger", "horn_ivory_right_5", "fang_tip_right", "steel_claw_right_1",
                    "falx_right", "iris", "face_embers", "mouth", right);
            if ("slime".equals(style)) tip = right;
            root.pin(bones, WEAPON_BASE, grip, Pin.MIDDLE);
            if (bones.has("mouth_origin_right")) root.offset(bones, WEAPON_TIP, "mouth_origin_right");
            else root.pin(bones, WEAPON_TIP, tip, switch (tip) {
                case "stinger" -> Pin.REAR;
                case "fang_tip_right", "steel_claw_right_1", "horn_ivory_right_5" -> Pin.END;
                default -> Pin.FRONT;
            });
        }
        MONSTERS.put(style, root);
    }

    private static String limb(JsonObject bones, String side, String fallback) {
        boolean left = side.equals("left");
        return first(bones, "front_" + side + "_paw", "front_paw_" + side, "leg_front_" + side + "_pad",
                side + "_front_leg_pad", side + "_front_leg", "leg_front_" + side, "front_" + side + "_leg",
                "gel_palm_" + side, "basalt_fist_" + side, "jaw_" + side, "falx_" + side, "pollen_" + side,
                "fin_" + side, "sail_" + side, "arm_" + side, "guard_" + side,
                left ? "tentacle_2_tip" : "tentacle_0_tip",
                left ? "rod_0_3" : "rod_0_2", "wingtip_" + side, "wing_" + side, fallback);
    }

    private static String first(JsonObject bones, String... names) {
        for (String name : names) if (bones.has(name)) return name;
        throw new IllegalArgumentException("Missing monster skeleton root");
    }

    private enum Pin { MIDDLE, FRONT, REAR, BACK, CHIN, END }
    private record Marker(String socket, float x, float y, float z, boolean rear, boolean barrelY) {}

    /** Bone-local pixel bounds for live sockets, off-screen anatomy and rotation-safe culling. */
    public record BoneBounds(float minX, float minY, float minZ, float maxX, float maxY, float maxZ,
                             double radius) {}

    public static BoneBounds boneBounds(JsonObject mesh) {
        var boxes = mesh.getAsJsonArray("boxes");
        if (boxes.isEmpty()) return new BoneBounds(0, 0, 0, 0, 0, 0, 0);
        var corners = mesh.getAsJsonObject("corners");
        Vector3f lo = new Vector3f(Float.POSITIVE_INFINITY), hi = new Vector3f(Float.NEGATIVE_INFINITY);
        Vector3f vertex = new Vector3f();
        double radiusSquared = 0;
        for (int index = 0; index < boxes.size(); index++) {
            // Shaped cubes reuse atlas boxes. The actual vertices can be anywhere in joint
            // space (especially the guardian's fins and the two gel rigs' fists).
            var points = corners == null ? null : corners.getAsJsonArray(Integer.toString(index));
            if (points != null && points.size() == 8) {
                for (var point : points) {
                    var p = point.getAsJsonArray();
                    vertex.set(p.get(0).getAsFloat(), p.get(1).getAsFloat(), p.get(2).getAsFloat());
                    lo.min(vertex);
                    hi.max(vertex);
                    radiusSquared = Math.max(radiusSquared, vertex.lengthSquared());
                }
                continue;
            }
            var row = boxes.get(index).getAsJsonArray();
            float x = row.get(2).getAsFloat(), y = row.get(3).getAsFloat(), z = row.get(4).getAsFloat();
            lo.min(vertex.set(x, y, z));
            vertex.add(row.get(5).getAsFloat(), row.get(6).getAsFloat(), row.get(7).getAsFloat());
            hi.max(vertex);
            vertex.set(Math.max(Math.abs(x), Math.abs(vertex.x)), Math.max(Math.abs(y), Math.abs(vertex.y)),
                    Math.max(Math.abs(z), Math.abs(vertex.z)));
            radiusSquared = Math.max(radiusSquared, vertex.lengthSquared());
        }
        return new BoneBounds(lo.x, lo.y, lo.z, hi.x, hi.y, hi.z, Math.sqrt(radiusSquared));
    }

    private static final class Joint {
        final String name;
        final List<Joint> children = new ArrayList<>();
        final List<Marker> markers = new ArrayList<>();

        Joint(String name) { this.name = name; }

        Joint branch(JsonObject bones, String bone) {
            if (bone.equals(name)) return this;
            Joint parent = branch(bones, bones.getAsJsonObject(bone).get("parent").getAsString());
            for (Joint child : parent.children) if (child.name.equals(bone)) return child;
            Joint child = new Joint(bone);
            parent.children.add(child);
            return child;
        }

        void at(JsonObject bones, String socket, String bone, float x, float y, float z) {
            branch(bones, bone).markers.add(new Marker(socket, x / 16, y / 16, z / 16, SPINNERET.equals(socket)
                    || "stinger".equals(bone), false));
        }

        void offset(JsonObject bones, String socket, String bone) {
            JsonObject joint = bones.getAsJsonObject(bone);
            var p = joint.getAsJsonArray("offset");
            at(bones, socket, joint.get("parent").getAsString(), p.get(0).getAsFloat(),
                    p.get(1).getAsFloat(), p.get(2).getAsFloat());
        }

        void pin(JsonObject bones, String socket, String bone, Pin pin) {
            var bounds = boneBounds(bones.getAsJsonObject(bone));
            float x0 = bounds.minX, y0 = bounds.minY, z0 = bounds.minZ;
            float x1 = bounds.maxX, y1 = bounds.maxY, z1 = bounds.maxZ;
            float y = switch (pin) {
                case CHIN -> y0 + (y1 - y0) * .70F;
                case BACK -> y0;
                case END -> y1;
                default -> (y0 + y1) * .5F;
            };
            float z = switch (pin) {
                case FRONT, CHIN -> z0;
                case REAR -> z1;
                case BACK -> z0 + (z1 - z0) * .65F;
                default -> (z0 + z1) * .5F;
            };
            at(bones, socket, bone, (x0 + x1) * .5F, y, z);
        }

        void sample(PoseStack pose, Function<String, ModelPart> parts, Vec3 origin,
                    Map<String, SocketTransform> sockets, long now) {
            ModelPart part = parts.apply(name);
            // Omitted in this material pass. Never replace another pass's posed socket with
            // coordinates relative to an incomplete chain (e.g. glowing eyes over spider silk).
            if (part == null) return;
            pose.pushPose();
            part.translateAndRotate(pose);
            for (int i = 0; i < markers.size(); ++i) {
                Marker m = markers.get(i);
                writeSocket(sockets, m.socket, pose.last().pose(), origin, m.x, m.y, m.z, m.rear, m.barrelY, now);
            }
            for (int i = 0; i < children.size(); ++i)
                children.get(i).sample(pose, parts, origin, sockets, now);
            pose.popPose();
        }
    }

    /** Compiled once per motion rig. Only branches carrying markers are walked during rendering. */
    public static final class MotionBinding {
        private final String key;
        private final Joint root;
        private final Map<String, String> parents;
        private final Map<String, Joint> used = new HashMap<>();

        public MotionBinding(String style, Map<String, String> parents, boolean nativeDragon) {
            this.parents = parents;
            key = "motion:" + style;
            // The triangle dragon folds the motion root into body and adds a mouth marker
            // at bake time. Its full native hierarchy therefore remains authoritative.
            Joint anatomy = MONSTERS.get(style);
            root = nativeDragon && anatomy != null ? anatomy : new Joint("root");
            used.put(root.name, root);
            if (anatomy != null && !nativeDragon) rebind(anatomy);
        }

        private Joint branch(String name) {
            Joint found = used.get(name);
            if (found != null) return found;
            String parent = parents.get(name);
            if (parent == null) return null;
            Joint ancestor = branch(parent);
            if (ancestor == null) return null;
            Joint child = new Joint(name);
            ancestor.children.add(child);
            used.put(name, child);
            return child;
        }

        // Reuse anatomical bounds, not the legacy parent chain. For example the
        // creeper's new hips carry the entire torso, including its fuse.
        private void rebind(Joint source) {
            if (!source.markers.isEmpty()) {
                Joint current = branch(source.name);
                if (current != null) current.markers.addAll(source.markers);
            }
            for (Joint child : source.children) rebind(child);
        }

        public void at(String socket, String bone, float x, float y, float z, boolean barrelY) {
            Joint joint = branch(bone);
            if (joint != null) joint.markers.add(new Marker(socket, x/16, y/16, z/16, SPINNERET.equals(socket), barrelY));
        }

        public void sample(PoseStack pose, Function<String, ModelPart> parts, Vec3 origin,
                           Map<String, SocketTransform> sockets, long now) {
            root.sample(pose, parts, origin, sockets, now);
        }

        public Map<String, SocketTransform> update(int actor, Function<String, ModelPart> parts, float scale) {
            checkWorld();
            if (world == null || !(world.getEntity(actor) instanceof LivingEntity living)) return null;
            float partial = MatchClient.paused() ? 0 : Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
            Vec3 origin = renderOrigin(living, partial);
            float yaw = PlayerActions.renderYaw(actor, Mth.rotLerp(partial, living.yBodyRotO, living.yBodyRot));
            long now = MatchClient.visualNanos(System.nanoTime());
            Map<String, SocketTransform> sockets = actorMap(actor, key);
            sockets.put(GROUND, new SocketTransform(origin, yawForward(yaw), new Vec3(0, 1, 0), now));
            PoseStack stack = new PoseStack();
            // For both classes of rigs, scale already includes any avatar scaling.
            stack.last().pose().set(buildEntityModelMatrix(living.getScale(), yaw, PlayerActions.rootSample(actor),
                    scale, 24, 0, true));
            sample(stack, parts, origin, sockets, now);
            return sockets;
        }

        /** Keep the posed local offset, but use the caller's interpolated position and prediction. */
        public Vec3 offset(int actor, String name, float partial) {
            checkWorld();
            ActorSockets cached = ACTORS.get(actor);
            if (cached == null || !cached.style.equals(key) || world == null
                    || !(world.getEntity(actor) instanceof LivingEntity living)) return null;
            SocketTransform ground = cached.sockets.get(GROUND);
            SocketTransform marker = cached.sockets.get(name);
            if (ground == null || marker == null || ground.updatedNanos != marker.updatedNanos) return null;
            long age = MatchClient.visualNanos(System.nanoTime()) - marker.updatedNanos;
            if (age < 0 || age > FRESH_NANOS) return null;
            return marker.position.subtract(ground.position)
                    .add(renderOrigin(living, partial).subtract(living.getPosition(partial)));
        }
    }

    /** Sample the current material pass once, sharing ancestor transforms across sockets. */
    public static void updateMonster(int actorId, String style, Function<String, ModelPart> parts,
                                     Vec3 entityOrigin, float entityScale, float renderYawDeg,
                                     BonePose rootPose, float modelScale, float anchorPixels,
                                     float liftBlocks, long nowNanos) {
        if (actorId < 0 || style == null || parts == null || entityOrigin == null) return;
        checkWorld();
        Map<String, SocketTransform> map = actorMap(actorId, style);
        map.put(GROUND, new SocketTransform(entityOrigin, yawForward(renderYawDeg), new Vec3(0, 1, 0), nowNanos));
        Joint root = MONSTERS.get(style);
        if (root == null) return;
        PoseStack stack = new PoseStack();
        stack.last().pose().set(buildEntityModelMatrix(entityScale, renderYawDeg, rootPose,
                modelScale, anchorPixels, liftBlocks, true));
        root.sample(stack, parts, entityOrigin, map, nowNanos);
    }

    /**
     * Returns the latest world-space {@link SocketTransform} for {@code (actorId, socketName)}.
     * Falls back cleanly to a live entity-based estimate when the entity is off-screen or in first-person!
     */
    public static SocketTransform get(int actorId, String socketName, float partialTick) {
        if (actorId < 0 || socketName == null) return null;
        checkWorld();
        long now = MatchClient.visualNanos(System.nanoTime());
        ActorSockets actor = ACTORS.get(actorId);
        if (actor != null) {
            SocketTransform cached = actor.sockets.get(socketName);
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
        ActorSockets actor = ACTORS.get(actorId);
        return actor != null ? Collections.unmodifiableMap(actor.sockets) : Map.of();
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

    private static Map<String, SocketTransform> actorMap(int actorId, String style) {
        ActorSockets actor = ACTORS.get(actorId);
        if (actor == null || !actor.style.equals(style)) {
            if (actor == null && ACTORS.size() >= MAX_ACTORS) ACTORS.remove(ACTORS.keySet().iterator().next());
            actor = new ActorSockets(style, new HashMap<>(16));
            ACTORS.put(actorId, actor);
        }
        return actor.sockets;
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
        applyChain(stack, parts, chain);
        writeSocket(map, socketName, stack.last().pose(), entityOrigin, localX, localY, localZ, false, nowNanos);
    }

    private static void applyChain(PoseStack stack, Function<String, ModelPart> parts, String[] chain) {
        for (String boneName : chain) {
            ModelPart part = parts.apply(boneName);
            if (part != null) part.translateAndRotate(stack);
        }
    }

    private static void writeSocket(Map<String, SocketTransform> map, String socketName, Matrix4f mat,
                                    Vec3 entityOrigin, float localX, float localY, float localZ,
                                    boolean rear, long nowNanos) {
        writeSocket(map, socketName, mat, entityOrigin, localX, localY, localZ, rear, false, nowNanos);
    }

    private static void writeSocket(Map<String, SocketTransform> map, String socketName, Matrix4f mat,
                                    Vec3 entityOrigin, float localX, float localY, float localZ,
                                    boolean rear, boolean barrelY, long nowNanos) {
        Vector3f pos = mat.transformPosition(new Vector3f(localX, localY, localZ));
        // In ModelPart space: forward is -Z, up is -Y (flipped back to world +Y by scale(-1, -1, 1))
        Vector3f fwd = mat.transformDirection(barrelY ? new Vector3f(0, 1, 0) : new Vector3f(0, 0, rear ? 1 : -1));
        Vector3f up = mat.transformDirection(barrelY ? new Vector3f(0, 0, -1) : new Vector3f(0, -1, 0));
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
            case LEFT_FANG, RIGHT_FANG -> origin.add(0, .32, 0).add(fwd.scale(.61))
                    .add(right.scale(LEFT_FANG.equals(socketName) ? -.15 : .15));
            case LEFT_WING, RIGHT_WING -> {
                boolean bee = "bee".equals(HeroAppearance.all().get(actorId));
                double span = (bee ? .55 : 3.05) * living.getScale();
                yield origin.add(0, bee ? .8 : 1.8, 0)
                        .add(right.scale(LEFT_WING.equals(socketName) ? -span : span));
            }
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
        float age = ClientHitFeedback.modelAge(living.getId(), living.tickCount + partialTick);
        float walkPos = living.walkAnimation.position(partialTick);
        float walkSpeed = living.walkAnimation.speed(partialTick);
        float headPitch = Mth.rotLerp(partialTick, living.xRotO, living.getXRot());
        float headYaw = Mth.wrapDegrees(Mth.rotLerp(partialTick, living.yHeadRotO, living.yHeadRot) - yaw);
        Map<String, BoneTransform> pose = MultiJointHumanoidRig.evaluatePose(
                actorId, age, walkPos, walkSpeed, headPitch, headYaw);

        String hero = HeroAppearance.all().get(actorId);
        Matrix4f m = buildEntityModelMatrix(living.getScale(), yaw, PlayerActions.rootSample(actorId),
                MultiJointHumanoidRig.costumeScale(hero) * ClientHitFeedback.flashScale(actorId),
                24.0F, MultiJointHumanoidRig.costumeLift(hero), false);
        boolean left = LEFT_HAND.equals(socketName) || (!RIGHT_HAND.equals(socketName) && MultiJointHumanoidRig.leftHandBow(hero));
        boolean tip = WEAPON_TIP.equals(socketName);
        float ly, lz;
        if ("pillager".equals(hero) && (tip || WEAPON_BASE.equals(socketName))) {
            var weapon = PillagerWeaponPose.solve(wrist(new Matrix4f(), pose, false),
                    PillagerWeaponVisuals.selector(actorId), FeedbackActionAdapters.pillagerAimWeight(actorId));
            m.mul(weapon.grip());
            ly = tip ? weapon.muzzleY() : 0;
            lz = tip ? weapon.muzzleZ() : 0;
        } else if ((tip || WEAPON_BASE.equals(socketName)) && wristWeaponLength(hero) > 0) {
            wrist(m, pose, false).rotateX((float) (Math.PI * .5));
            ly = tip ? wristMuzzleY(hero) : 0;
            lz = tip ? -wristWeaponLength(hero) : 0;
        } else {
            wrist(m, pose, left);
            ly = tip ? 0.22F * DEFAULT_WEAPON_TIP_LENGTH : 0.5F / 16.0F;
            lz = tip ? -(0.125F + DEFAULT_WEAPON_TIP_LENGTH * 0.975F) : -2.0F / 16.0F;
        }
        Vector3f pos = m.transformPosition(new Vector3f(0, ly, lz));
        Vector3f fwd = m.transformDirection(new Vector3f(0, 0, -1)).normalize();
        Vector3f up = m.transformDirection(new Vector3f(0, -1, 0)).normalize();
        return new SocketTransform(
                new Vec3(origin.x + pos.x, origin.y + pos.y, origin.z + pos.z),
                new Vec3(fwd.x, fwd.y, fwd.z),
                new Vec3(up.x, up.y, up.z),
                nowNanos
        );
    }

    static Matrix4f wrist(Matrix4f m, Map<String, BoneTransform> pose, boolean left) {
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
        return m;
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
