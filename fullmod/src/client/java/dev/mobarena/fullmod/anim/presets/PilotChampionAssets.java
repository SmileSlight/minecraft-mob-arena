package dev.mobarena.fullmod.anim.presets;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.mobarena.fullmod.anim.clip.AnimEvent;
import dev.mobarena.fullmod.anim.clip.AnimationClip;
import dev.mobarena.fullmod.anim.clip.BoneChannel;
import dev.mobarena.fullmod.anim.clip.Keyframe;
import dev.mobarena.fullmod.anim.model.GeoBone;
import dev.mobarena.fullmod.anim.model.GeoCube;
import dev.mobarena.fullmod.anim.model.GeoModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Procedural humanoid pilot champion for verifying MOBA skeletal animation features immediately:
 * <ul>
 *   <li>Hierarchy: {@code root -> pelvis -> {left_leg, right_leg, torso -> {head, left_arm, right_arm -> weapon_tip}}}</li>
 *   <li>{@link #IDLE}: 2.0s looping subtle breathing & relaxed arm sway</li>
 *   <li>{@link #RUN}: 0.6s looping opposite leg/arm swing, pelvis bounce, forward torso lean</li>
 *   <li>{@link #CAST_BEAM}: 0.9s anticipation -> {@code t=0.25s} {@code "vfx:cyan_beam"} event at {@code weapon_tip} + EaseOutExpo thrust -> recoil</li>
 * </ul>
 */
public final class PilotChampionAssets {
    public static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("mobarena", "textures/entity/pilot_champion.png");
    public static final Set<String> UPPER_BODY_MASK = Set.of("torso", "head", "left_arm", "right_arm", "weapon_tip");

    public static final GeoModel MODEL = buildModel();
    public static final AnimationClip IDLE = buildIdle();
    public static final AnimationClip RUN = buildRun();
    public static final AnimationClip CAST_BEAM = buildCastBeam();

    private static volatile boolean textureUploaded;

    private PilotChampionAssets() {}

    public static void invalidateTexture() {
        textureUploaded = false;
    }

    /** Uploads a clean 64x64 procedural champion skin texture (deep indigo armor + cyan energy trim). */
    public static void ensureTextureUploaded() {
        if (textureUploaded || !RenderSystem.isOnRenderThread()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getTextureManager() == null) return;
        NativeImage img = new NativeImage(64, 64, true);
        // Base deep obsidian-slate armor
        fillRect(img, 0, 0, 64, 64, 0xFF1D273B);
        // Head (UV 0,0 -> 32x16): silver visor & glowing cyan eyes
        fillRect(img, 0, 0, 32, 16, 0xFF283754);
        fillRect(img, 8, 8, 8, 8, 0xFF33476B);
        fillRect(img, 9, 10, 2, 2, 0xFF38F2FF);
        fillRect(img, 13, 10, 2, 2, 0xFF38F2FF);
        fillRect(img, 10, 14, 4, 1, 0xFF6BA3C9);
        // Torso (UV 16,16 -> 24x16): armored chestplate with bright cyan core rune
        fillRect(img, 16, 16, 24, 16, 0xFF22304A);
        fillRect(img, 20, 20, 8, 12, 0xFF2B3F63);
        fillRect(img, 23, 22, 2, 5, 0xFF38F2FF);
        fillRect(img, 22, 24, 4, 2, 0xFF8CFFFF);
        // Legs (UV 0,16 -> 16x16): armored greaves
        fillRect(img, 0, 16, 16, 16, 0xFF192233);
        fillRect(img, 4, 25, 4, 2, 0xFF288CC4);
        // Arms (UV 40,16 -> 16x16): shoulder pauldrons & glowing gauntlet cuffs
        fillRect(img, 40, 16, 16, 16, 0xFF253652);
        fillRect(img, 40, 28, 16, 3, 0xFF38F2FF);
        // Staff / arcane blade accent (UV 0,32 -> 16x16)
        fillRect(img, 0, 32, 16, 16, 0xFF47CFFF);

        DynamicTexture dynamic = new DynamicTexture(TEXTURE::toString, img);
        dynamic.setPixels(null);
        mc.getTextureManager().register(TEXTURE, dynamic);
        textureUploaded = true;
    }

    private static void fillRect(NativeImage img, int x0, int y0, int w, int h, int argb) {
        for (int y = y0; y < Math.min(64, y0 + h); y++) {
            for (int x = x0; x < Math.min(64, x0 + w); x++) {
                img.setPixel(x, y, argb);
            }
        }
    }

    private static GeoModel buildModel() {
        GeoBone root = new GeoBone("root", null, new Vec3(0, 0, 0), Vec3.ZERO, false, false, List.of(), Map.of());
        GeoBone pelvis = new GeoBone("pelvis", "root", new Vec3(0, 12, 0), Vec3.ZERO, false, false, List.of(), Map.of());
        GeoBone leftLeg = new GeoBone("left_leg", "pelvis", new Vec3(2, 12, 0), Vec3.ZERO, false, false,
                List.of(GeoCube.box(0, 0, -2, 4, 12, 4, 0, 16)), Map.of());
        GeoBone rightLeg = new GeoBone("right_leg", "pelvis", new Vec3(-2, 12, 0), Vec3.ZERO, true, false,
                List.of(GeoCube.box(-4, 0, -2, 4, 12, 4, 0, 16)), Map.of());
        GeoBone torso = new GeoBone("torso", "pelvis", new Vec3(0, 12, 0), Vec3.ZERO, false, false,
                List.of(GeoCube.box(-4, 12, -2, 8, 12, 4, 16, 16)), Map.of());
        GeoBone head = new GeoBone("head", "torso", new Vec3(0, 24, 0), Vec3.ZERO, false, false,
                List.of(GeoCube.box(-4, 24, -4, 8, 8, 8, 0, 0)), Map.of());
        GeoBone leftArm = new GeoBone("left_arm", "torso", new Vec3(6, 22, 0), Vec3.ZERO, false, false,
                List.of(GeoCube.box(4, 12, -2, 4, 12, 4, 40, 16)), Map.of());
        GeoBone rightArm = new GeoBone("right_arm", "torso", new Vec3(-6, 22, 0), Vec3.ZERO, true, false,
                List.of(
                        GeoCube.box(-8, 12, -2, 4, 12, 4, 40, 16),
                        // Energy gauntlet/focus orb at wrist
                        GeoCube.box(-7.5, 10.5, -1.5, 3, 2, 3, 0, 32)),
                Map.of());
        // Empty locator bone at the casting gauntlet tip (rotates into world forward +Z when arm thrusts)
        GeoBone weaponTip = new GeoBone("weapon_tip", "right_arm", new Vec3(-6, 10, 1), Vec3.ZERO,
                false, true, List.of(), Map.of());

        return new GeoModel("geometry.mobarena.pilot_champion", 64, 64,
                List.of(root, pelvis, leftLeg, rightLeg, torso, head, leftArm, rightArm, weaponTip));
    }

    /** 2.0s looping idle: subtle breathing Y bob + slight pitch + relaxed arm sway. */
    private static AnimationClip buildIdle() {
        Map<String, BoneChannel> ch = new LinkedHashMap<>();
        ch.put("torso", new BoneChannel(
                List.of(
                        Keyframe.of(0.0F, 0, 0.0, 0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(1.0F, 0, 0.45, 0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(2.0F, 0, 0.0, 0)),
                List.of(
                        Keyframe.of(0.0F, 0.0, 0, 0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(1.0F, -2.5, 0, 0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(2.0F, 0.0, 0, 0)),
                List.of()));
        ch.put("left_arm", new BoneChannel(List.of(),
                List.of(
                        Keyframe.of(0.0F, 4.0, 0, 5.0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(1.0F, -4.0, 0, 8.0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(2.0F, 4.0, 0, 5.0)),
                List.of()));
        ch.put("right_arm", new BoneChannel(List.of(),
                List.of(
                        Keyframe.of(0.0F, -4.0, 0, -5.0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(1.0F, 4.0, 0, -8.0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(2.0F, -4.0, 0, -5.0)),
                List.of()));
        ch.put("head", new BoneChannel(List.of(),
                List.of(
                        Keyframe.of(0.0F, 0, -3.0, 0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(1.0F, 2.0, 3.0, 0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(2.0F, 0, -3.0, 0)),
                List.of()));
        return new AnimationClip("idle", 2.0F, true, ch, List.of());
    }

    /** 0.6s looping MOBA sprint/run: opposite leg/arm swing + double-frequency pelvis bounce + forward lean. */
    private static AnimationClip buildRun() {
        Map<String, BoneChannel> ch = new LinkedHashMap<>();
        ch.put("pelvis", new BoneChannel(
                List.of(
                        Keyframe.of(0.00F, 0, 0.0, 0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(0.15F, 0, 1.3, 0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(0.30F, 0, 0.0, 0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(0.45F, 0, 1.3, 0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(0.60F, 0, 0.0, 0)),
                List.of(), List.of()));
        ch.put("torso", new BoneChannel(List.of(),
                List.of(
                        Keyframe.of(0.00F, 12.0, -7.0, 0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(0.30F, 12.0, 7.0, 0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(0.60F, 12.0, -7.0, 0)),
                List.of()));
        ch.put("left_leg", new BoneChannel(List.of(),
                List.of(
                        Keyframe.of(0.00F, -42.0, 0, 0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(0.30F,  42.0, 0, 0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(0.60F, -42.0, 0, 0)),
                List.of()));
        ch.put("right_leg", new BoneChannel(List.of(),
                List.of(
                        Keyframe.of(0.00F,  42.0, 0, 0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(0.30F, -42.0, 0, 0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(0.60F,  42.0, 0, 0)),
                List.of()));
        ch.put("left_arm", new BoneChannel(List.of(),
                List.of(
                        Keyframe.of(0.00F,  36.0, 0, 6.0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(0.30F, -36.0, 0, 6.0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(0.60F,  36.0, 0, 6.0)),
                List.of()));
        ch.put("right_arm", new BoneChannel(List.of(),
                List.of(
                        Keyframe.of(0.00F, -36.0, 0, -6.0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(0.30F,  36.0, 0, -6.0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(0.60F, -36.0, 0, -6.0)),
                List.of()));
        ch.put("head", new BoneChannel(List.of(),
                List.of(
                        Keyframe.of(0.00F, -10.0, 4.0, 0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(0.30F, -10.0, -4.0, 0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(0.60F, -10.0, 4.0, 0)),
                List.of()));
        return new AnimationClip("run", 0.60F, true, ch, List.of());
    }

    /**
     * 0.9s non-looping MOBA spell cast:
     * 0.00s -> 0.25s Anticipation (torso twists back, right arm raises & charges),
     * 0.25s Impact Event ("vfx:cyan_beam" at weapon_tip + EaseOutExpo thrust),
     * 0.25s -> 0.90s Recoil & smooth return to neutral.
     */
    private static AnimationClip buildCastBeam() {
        Map<String, BoneChannel> ch = new LinkedHashMap<>();
        ch.put("torso", new BoneChannel(List.of(),
                List.of(
                        Keyframe.of(0.00F,  0.0,   0.0, 0.0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(0.20F, -8.0, -28.0, 0.0, Keyframe.InterpolationMode.EASE_OUT_EXPO),
                        Keyframe.of(0.28F, 14.0,  22.0, 0.0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(0.55F,  8.0,  12.0, 0.0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(0.90F,  0.0,   0.0, 0.0)),
                List.of()));
        ch.put("head", new BoneChannel(List.of(),
                List.of(
                        Keyframe.of(0.00F,  0.0,   0.0, 0.0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(0.20F,  4.0,  24.0, 0.0, Keyframe.InterpolationMode.EASE_OUT_EXPO),
                        Keyframe.of(0.28F, -8.0, -18.0, 0.0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(0.90F,  0.0,   0.0, 0.0)),
                List.of()));
        ch.put("right_arm", new BoneChannel(List.of(),
                List.of(
                        Keyframe.of(0.00F,    0.0,  0.0,  -5.0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(0.20F,  -45.0, -25.0, -32.0, Keyframe.InterpolationMode.EASE_OUT_EXPO),
                        Keyframe.of(0.25F,  -92.0,  10.0,  -6.0, Keyframe.InterpolationMode.EASE_OUT_EXPO),
                        Keyframe.of(0.45F, -104.0,   8.0,  -8.0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(0.90F,    0.0,   0.0,  -5.0)),
                List.of()));
        ch.put("left_arm", new BoneChannel(List.of(),
                List.of(
                        Keyframe.of(0.00F,   0.0, 0.0,  5.0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(0.20F, -25.0, 15.0, 18.0, Keyframe.InterpolationMode.EASE_OUT_EXPO),
                        Keyframe.of(0.28F,  32.0, -12.0, 22.0, Keyframe.InterpolationMode.EASE_IN_OUT),
                        Keyframe.of(0.90F,   0.0, 0.0,  5.0)),
                List.of()));
        return new AnimationClip("cast_beam", 0.90F, AnimationClip.LoopMode.ONCE, ch,
                List.of(new AnimEvent(0.25F, "vfx:cyan_beam", "weapon_tip")), UPPER_BODY_MASK);
    }
}
