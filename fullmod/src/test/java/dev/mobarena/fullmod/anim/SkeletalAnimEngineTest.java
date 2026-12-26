package dev.mobarena.fullmod.anim;

import dev.mobarena.fullmod.anim.clip.AnimEvent;
import dev.mobarena.fullmod.anim.clip.AnimationClip;
import dev.mobarena.fullmod.anim.clip.BedrockAnimLoader;
import dev.mobarena.fullmod.anim.clip.BoneChannel;
import dev.mobarena.fullmod.anim.model.BedrockGeoLoader;
import dev.mobarena.fullmod.anim.model.GeoBone;
import dev.mobarena.fullmod.anim.model.GeoModel;
import dev.mobarena.fullmod.anim.presets.PilotChampionAssets;
import dev.mobarena.fullmod.anim.render.GeoMeshBuilder;
import dev.mobarena.fullmod.anim.render.SkeletalEntityRenderer;
import dev.mobarena.fullmod.anim.state.AnimController;
import dev.mobarena.fullmod.anim.state.BonePose;
import dev.mobarena.fullmod.anim.state.SkeletonPose;
import dev.mobarena.fullmod.client.rig.BoneTransform;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.*;

/** Headless verification for the MC 1.21.11 MOBA Skeletal Animation Engine & 53-hero MotionAnimBridge. */
public class SkeletalAnimEngineTest {

    @Test
    public void bedrockGeoAndAnimLoadersParseStandardExports() {
        String geoJson = """
                {
                  "format_version": "1.12.0",
                  "minecraft:geometry": [
                    {
                      "description": {
                        "identifier": "geometry.test_champ",
                        "texture_width": 64,
                        "texture_height": 64
                      },
                      "bones": [
                        { "name": "root", "pivot": [0, 0, 0] },
                        { "name": "torso", "parent": "root", "pivot": [0, 12, 0],
                          "cubes": [
                            { "origin": [-4, 12, -2], "size": [8, 12, 4], "uv": [16, 16], "inflate": 0.2 }
                          ]
                        },
                        { "name": "right_arm", "parent": "torso", "pivot": [-6, 22, 0],
                          "cubes": [
                            {
                              "origin": [-8, 12, -2], "size": [4, 12, 4],
                              "uv": {
                                "north": {"uv": [44, 20], "uv_size": [4, 12]},
                                "south": {"uv": [52, 20], "uv_size": [4, 12]}
                              }
                            }
                          ],
                          "locators": { "muzzle": [-6, 10, 2] }
                        }
                      ]
                    }
                  ]
                }
                """;
        GeoModel model = BedrockGeoLoader.parse(geoJson);
        assertEquals("geometry.test_champ", model.identifier());
        assertEquals(3, model.bones().size());
        assertEquals(1, model.roots().size());
        assertEquals(Set.of("torso", "right_arm"), model.collectSubtree("torso"));
        GeoBone arm = model.bone("right_arm");
        assertNotNull(arm);
        assertTrue(arm.locators().containsKey("muzzle"));
        assertTrue(arm.cubes().getFirst().hasPerFaceUv());
        assertEquals(6, GeoMeshBuilder.bakeCube(model.bone("torso").cubes().getFirst(), 64, 64).size());
        assertEquals(2, GeoMeshBuilder.bakeCube(arm.cubes().getFirst(), 64, 64).size());

        String animJson = """
                {
                  "format_version": "1.8.0",
                  "animations": {
                    "run": {
                      "loop": true,
                      "animation_length": 0.6,
                      "bones": {
                        "torso": {
                          "position": {
                            "0.0": {"vector": [0, 0, 0], "lerp_mode": "catmullrom"},
                            "0.3": {"vector": [0, 1.5, 0], "lerp_mode": "catmullrom"},
                            "0.6": {"vector": [0, 0, 0], "lerp_mode": "catmullrom"}
                          },
                          "rotation": { "0.0": [10, 0, 0], "0.6": [10, 0, 0] }
                        }
                      }
                    },
                    "cast": {
                      "loop": "hold_on_last_frame",
                      "animation_length": 0.8,
                      "bones": {
                        "right_arm": {
                          "rotation": {
                            "0.0": [0, 0, 0],
                            "0.25": {"vector": [-90, 0, 0], "lerp_mode": "step"}
                          }
                        }
                      },
                      "timeline": { "0.25": "vfx:cyan_beam" },
                      "sound_effects": { "0.25": {"effect": "cast_fire"} }
                    }
                  }
                }
                """;
        Map<String, AnimationClip> clips = BedrockAnimLoader.parse(animJson);
        assertEquals(2, clips.size());
        assertTrue(clips.get("run").isLooping());
        assertEquals(AnimationClip.LoopMode.HOLD_ON_LAST_FRAME, clips.get("cast").loopMode());
        assertEquals(2, clips.get("cast").events().size());
        assertTrue(clips.get("run").channel("torso").samplePosition(0.3F).y > 1.2);
    }

    @Test
    public void shortestArcSlerpPrevents360DegreeGimbalFlips() {
        // Interpolating +170 deg -> -170 deg around Y must pass through 180 deg (forward +Z rotates to -Z), NEVER 0 deg (+Z)!
        Vec3 mid = BoneChannel.slerpEulerDeg(new Vec3(0, 170, 0), new Vec3(0, -170, 0), 0.5F);
        org.joml.Vector3f fwdMid = new org.joml.Quaternionf()
                .rotationZYX((float) Math.toRadians(mid.z), (float) Math.toRadians(mid.y), (float) Math.toRadians(mid.x))
                .transform(new org.joml.Vector3f(0, 0, 1));
        assertTrue("Expected BoneChannel SLERP midpoint facing -Z (180 deg), got " + fwdMid, fwdMid.z < -0.99F);

        BonePose a = new BonePose(0, 0, 0, 0, 170, 0, 1, 1, 1);
        BonePose b = new BonePose(0, 0, 0, 0, -170, 0, 1, 1, 1);
        a.lerp(b, 0.5F);
        org.joml.Vector3f fwdPose = a.toQuaternion(new org.joml.Quaternionf())
                .transform(new org.joml.Vector3f(0, 0, 1));
        assertTrue("BonePose.lerp must take shortest arc (-Z), got " + fwdPose, fwdPose.z < -0.99F);

        // Verify upgraded legacy BoneTransform also takes shortest arc via Quaternion SLERP
        BoneTransform tA = BoneTransform.ofRotationDegrees(0, 170, 0);
        BoneTransform tB = BoneTransform.ofRotationDegrees(0, -170, 0);
        BoneTransform tMid = BoneTransform.lerp(tA, tB, 0.5F);
        org.joml.Vector3f fwdLegacy = new org.joml.Quaternionf()
                .rotationZYX(tMid.rz(), tMid.ry(), tMid.rx())
                .transform(new org.joml.Vector3f(0, 0, 1));
        assertTrue("Legacy BoneTransform.lerp must use shortest-arc SLERP (-Z), got " + fwdLegacy, fwdLegacy.z < -0.99F);
    }

    @Test
    public void animControllerSupportsCrossFadeBoneMaskingSpeedScalingAndEvents() {
        AnimController ctrl = new AnimController();
        List<String> fired = new ArrayList<>();
        ctrl.addEventListener((eventId, c) -> fired.add(eventId));

        // 1. Start idle, cross-fade into run, verify smooth mid-transition pose (no instant snap)
        ctrl.playBase(PilotChampionAssets.IDLE, 0.0F, false);
        ctrl.tick(0.05F);
        double idleLegX = ctrl.currentPose().get("left_leg") == null ? 0.0 : ctrl.currentPose().get("left_leg").rotX;

        ctrl.setLocomotionSpeed(1.5F);
        ctrl.playBase(PilotChampionAssets.RUN, 0.15F, true);
        ctrl.tick(0.03F); // 20% through 0.15s cross-fade
        double midLegX = ctrl.currentPose().get("left_leg").rotX;
        assertTrue("Cross-fade should blend smoothly instead of snapping to -42 deg",
                Math.abs(midLegX - idleLegX) < 25.0);

        // 2. Move-While-Casting: trigger cast_beam on UPPER_BODY_MASK while legs continue running!
        ctrl.playUpperAction(PilotChampionAssets.CAST_BEAM, PilotChampionAssets.UPPER_BODY_MASK, 1.0F);
        // Step through 0.25s impact frame in small ticks
        for (int i = 0; i < 6; i++) {
            ctrl.tick(0.05F);
        }
        SkeletonPose poseAtImpact = ctrl.currentPose();
        // Upper body right_arm should be thrusting forward (near -90 deg X), while left_leg keeps running!
        assertNotNull(poseAtImpact.get("right_arm"));
        assertNotNull(poseAtImpact.get("left_leg"));
        assertTrue("Upper right_arm must thrust forward during cast_beam, got " + poseAtImpact.get("right_arm").rotX,
                poseAtImpact.get("right_arm").rotX < -60.0);
        assertTrue("Lower left_leg must remain active from Layer 0 run",
                Math.abs(poseAtImpact.get("left_leg").rotX) > 5.0);
        assertEquals("Timeline event vfx:cyan_beam must fire exactly once at t=0.25s",
                List.of("vfx:cyan_beam"), fired);

        // 3. Verify world-space bone locator capture projects weapon_tip forward along +Z
        SkeletalEntityRenderer.updateWorldLocators(
                PilotChampionAssets.MODEL, poseAtImpact, new Vec3(0, 64, 0), 0.0F, 1.0F, ctrl);
        Vec3 tipPos = ctrl.getBoneWorldPosition("weapon_tip");
        assertNotNull("weapon_tip locator must be captured", tipPos);
        assertTrue("Thrusting arm must place weapon_tip forward (+Z > 0.35m), got " + tipPos, tipPos.z > 0.35);
        assertTrue("weapon_tip must be near chest height (64.9..65.9), got " + tipPos, tipPos.y > 64.9 && tipPos.y < 65.9);
    }
}
