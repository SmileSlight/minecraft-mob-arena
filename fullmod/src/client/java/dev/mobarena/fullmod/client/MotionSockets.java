package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.visual.SkeletonVisuals;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.client.rig.RigSocketRegistry.*;

/** Effect origins on the same posed joints used by the world renderer. No gameplay hit tests. */
final class MotionSockets {
    private static final Map<String, MotionBinding> BINDINGS = new HashMap<>();
    private static final String CANNON = "CannonMuzzle";
    private static final String LEFT_MUZZLE = "LeftMuzzle";
    private static final String LEFT_FOREARM = "LeftForearm";
    private static final String RIGHT_FOREARM = "RightForearm";

    private MotionSockets() {}

    static void update(int actor, String style, MotionLibrary.Rig rig, Function<String, ModelPart> parts, float scale) {
        if (actor < 0) return;
        MotionBinding binding = BINDINGS.get(style);
        if (binding == null) {
            binding = bind(style, rig);
            BINDINGS.put(style, binding);
        }
        var markers = binding.update(actor, parts, scale);
        if (markers != null && style.equals("pillager")) selectBarrel(markers, parts);
    }

    static void selectBarrel(Map<String, SocketTransform> markers, Function<String, ModelPart> parts) {
        ModelPart sleeve = parts.apply("sleeve"), tip = parts.apply("sleeve_tip");
        // During installation and discard this joint is in the off-hand, not on the rail.
        if (sleeve != null && sleeve.visible && sleeve.yScale > .99F && tip != null && tip.y > 1.5F
                && markers.containsKey(CANNON)) markers.put(WEAPON_TIP, markers.get(CANNON));
    }

    static MotionBinding bind(String style, MotionLibrary.Rig rig) {
        var parents = new HashMap<String,String>();
        for (var bone : rig.bones()) parents.put(bone.name(), bone.parent());
        boolean monster = HumanoidCostumes.monster(style); // Loads the model-authored anatomical markers.
        var binding = new MotionBinding(style, parents, ShyvanaDragonMesh.handles(style));
        if (monster) return binding;

        binding.at(CENTER, "hips", 0, 0, 0, false);
        binding.at(CHEST, "chest", 0, -4, 0, false);
        binding.at(BACK, "chest", 0, -4, 3, false);
        binding.at(HEAD, "head", 0, -4, 0, false);
        binding.at(MOUTH, "head", 0, -2, -4, false);
        binding.at(LEFT_HAND, "left_hand", 0, 0, 0, false);
        binding.at(RIGHT_HAND, "right_hand", 0, 0, 0, false);
        binding.at(LEFT_FOREARM, "left_forearm", 0, 2, 0, false);
        binding.at(RIGHT_FOREARM, "right_forearm", 0, 2, 0, false);
        if (style.equals("vex")) {
            binding.at(LEFT_WING, "wingtip_left", 6, -4.4F, 1.2F, false);
            binding.at(RIGHT_WING, "wingtip_right", -6, -4.4F, 1.2F, false);
        }
        if (style.equals("spider_jockey")) {
            binding.at(SPINNERET, "m_spinneret", 0, 0, 0, false);
            binding.at(LEFT_FANG, "m_mandible_left_hook", 0, 0, 0, false);
            binding.at(RIGHT_FANG, "m_mandible_right_hook", 0, 0, 0, false);
        }
        // Local grip coordinates in model pixels. Arrows and bolts leave the hand, so
        // the launch origin must follow the bow or barrel, never the projectile bone.
        switch (style) {
            case "pillager" -> {
                weapon(binding, 13.2F, -3.72F, true);
                binding.at(CANNON, "sleeve_tip", 0, 4.44F, 0, true);
            }
            case "parched" -> {
                weapon(binding, 7.8F, -2.4F, true);
                binding.at(LEFT_MUZZLE, "sun_left", 0, 7.8F, -2.4F, true);
            }
            case "skeleton", "spider_jockey" -> weapon(binding, 1.4F, 0, true);
            case "piglin" -> weapon(binding, 9.1F, -1, true);
            case "illusioner" -> weapon(binding, 7.3F, 0, true);
            case "witch" -> weapon(binding, 9.7F, 0, true);
            case "zombie_villager" -> weapon(binding, 12.4F, 0, true);
            case "stray" -> weapon(binding, 0, -18.7F, false);
            case "bogged" -> weapon(binding, 0, -15.4F, false);
            case "vindicator" -> weapon(binding, 5, -20.9F, false);
            case "piglin_brute" -> weapon(binding, 6, -12.1F, false);
            case "wither_skeleton" -> weapon(binding, 0, -24.6F, false);
            case "zombified_piglin" -> weapon(binding, 0, -17.5F, false);
            case "drowned" -> weapon(binding, 0, -21.2F, false);
            case "evoker" -> weapon(binding, 0, -11.3F, false);
            case "vex" -> weapon(binding, 0, -10.8F, false);
            case "skeleton_horse_rider" -> weapon(binding, 0, -44.2F, false);
            default -> {
                binding.at(WEAPON_BASE, "right_hand", 0, 0, 0, false);
                binding.at(WEAPON_TIP, "right_hand", 0, 1, -1, false);
            }
        }
        return binding;
    }

    private static void weapon(MotionBinding binding, float y, float z, boolean barrelY) {
        binding.at(WEAPON_BASE, "weapon", 0, 0, 0, barrelY);
        binding.at(WEAPON_TIP, "weapon", 0, y, z, barrelY);
    }

    static Vec3 offset(int actor, boolean right, boolean tip, float partial, String socket) {
        String style = HeroAppearance.all().get(actor);
        if (style == null) style = ClientDecoys.decoyHero(actor);
        if (style == null || style.isEmpty() || ("skeleton_horse_rider".equals(style)
                && SkeletonVisuals.hasStatus(actor, "horse_dismounted_v6"))) return null;
        if (style.equals("ender_dragon") && !ClientHover.active(actor)) style = "ender_dragon_grounded";
        MotionBinding binding = BINDINGS.get(style);
        if (binding == null) return null;
        String marker = marker(style, right, tip, socket);
        return marker == null ? null : binding.offset(actor, marker, partial);
    }

    static String marker(String style, boolean right, boolean tip, String socket) {
        // A ribbon needs two distinct points. For fists, the inside edge
        // follows the forearm instead of collapsing onto the knuckles.
        if (!tip) {
            switch (socket) {
                case "hand", "claw", "forelimb" -> {
                    if (HumanoidCostumes.monster(style)) return CHEST;
                    return right ? RIGHT_FOREARM : LEFT_FOREARM;
                }
                case "mouth", "eye" -> { return HEAD; }
                case "wing", "tail" -> { return BACK; }
                case "body" -> { return CHEST; }
                case "core" -> { return CENTER; }
            }
        }
        return switch (socket) {
            case "body" -> CENTER;
            case "core" -> CHEST;
            case "eye" -> style.equals("guardian") || style.equals("elder_guardian") ? MOUTH : HEAD;
            case "mouth" -> MOUTH;
            case "tail" -> SPINNERET;
            case "wing" -> right ? RIGHT_WING : LEFT_WING;
            case "hand", "claw", "forelimb" -> right ? RIGHT_HAND : LEFT_HAND;
            case "weapon", "" -> switch (style) {
                case "ender_dragon", "ender_dragon_grounded", "ghast", "guardian", "elder_guardian" -> tip ? MOUTH : HEAD;
                case "bee" -> tip ? SPINNERET : WEAPON_BASE;
                case "spider", "cave_spider" -> tip ? (right ? RIGHT_FANG : LEFT_FANG) : HEAD;
                case "panda", "killer_rabbit", "silverfish", "endermite" -> tip ? (right ? RIGHT_HAND : LEFT_HAND) : CHEST;
                case "parched" -> right ? (tip ? WEAPON_TIP : WEAPON_BASE) : (tip ? LEFT_MUZZLE : LEFT_HAND);
                case "creaking", "enderman", "giant", "husk", "iron_golem", "mutant_zombie", "warden", "zombie" ->
                        tip ? (right ? RIGHT_HAND : LEFT_HAND) : (right ? RIGHT_FOREARM : LEFT_FOREARM);
                default -> tip ? WEAPON_TIP : WEAPON_BASE;
            };
            default -> null;
        };
    }
}
