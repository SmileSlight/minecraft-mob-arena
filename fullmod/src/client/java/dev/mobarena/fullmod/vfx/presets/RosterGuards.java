package dev.mobarena.fullmod.vfx.presets;

import dev.mobarena.fullmod.client.PlayerActions;
import dev.mobarena.fullmod.client.ShieldFit;
import dev.mobarena.fullmod.client.rig.RigSocketRegistry;
import dev.mobarena.fullmod.vfx.core.VfxBlendMode;
import dev.mobarena.fullmod.vfx.core.VfxInstance;
import dev.mobarena.fullmod.vfx.core.VfxLayer;
import dev.mobarena.fullmod.vfx.core.VfxManager;
import dev.mobarena.fullmod.vfx.core.VfxRamp;
import dev.mobarena.fullmod.vfx.mesh.VfxSurface;
import dev.mobarena.fullmod.vfx.presets.RosterLibrary.Look;
import dev.mobarena.fullmod.vfx.presets.RosterLibrary.Mask;
import dev.mobarena.fullmod.vfx.render.VfxRenderer.LayerSnapshot;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.vfx.math.Easing.EASE_OUT_CUBIC;
import static dev.mobarena.fullmod.vfx.math.Easing.EASE_OUT_EXPO;
import static dev.mobarena.fullmod.vfx.math.FloatCurve.*;

/** A parry and a capacity shield have different shapes. Both live only for server shield leases. */
public final class RosterGuards {
    private static Look bowLook;
    private static List<VfxLayer> bowLayers;

    private RosterGuards() {}

    public static boolean parry(String kind) {
        return "shield_style:damage_block:skeleton".equals(kind) && RosterVfx.enabled("skeleton");
    }

    public static boolean ward(String kind) {
        return ("shield_style:universal:wither".equals(kind) || "shield_style:physical:wither".equals(kind))
                && RosterVfx.enabled("wither");
    }

    // The bow crest is a pose accent, not a cone of damage. Use the same body heading and
    // interpolated origin as the bow rig, including when the camera is looking elsewhere.
    public static void bow(LivingEntity actor, float partial, double age, double remaining) {
        Look look = RosterVfx.look("skeleton", "shove");
        if (look == null || remaining <= 0) return;
        float body = PlayerActions.renderYaw(actor.getId(), Mth.rotLerp(partial, actor.yBodyRotO, actor.yBodyRot));
        float yaw = VfxInstance.yawFromDirection(Vec3.directionFromRotation(0, body));
        Vec3 origin = RigSocketRegistry.renderOrigin(actor, partial);
        Vec3 at = new Vec3(origin.x, Math.max(origin.y, actor.getPosition(partial).y) + .07, origin.z);
        float phase = RosterVfx.phase(age, remaining, true);
        for (var layer : bowLayers(look))
            VfxManager.getInstance().submitFrame(new LayerSnapshot(layer, at, yaw, 0, (float)age, phase));
    }

    static List<VfxLayer> bowLayers(Look look) {
        if (look != bowLook) {
            bowLayers = List.of(arc(look, look.beam(), true, 1, .84f),
                    arc(look, look.beam(), false, 1.012f, .96f),
                    arc(look, look.mark(), false, 1.029f, .98f));
            bowLook = look;
        }
        return bowLayers;
    }

    private static VfxLayer arc(Look look, Mask mask, boolean dark, float width, float alpha) {
        VfxRamp p = look.palette();
        var ramp = dark ? new VfxRamp(p.shadow(), p.shadow(), p.body(), 1) : p;
        return VfxLayer.builder(VfxSurface.of("guard", mask.uv(), mask.transpose(), 1))
                .blend(VfxBlendMode.ALPHA_BLEND).mainTexture(mask.id()).noiseTexture(look.noise().id())
                .ramp(ramp).maskGain(Math.min(2, mask.gain() + .4f)).timing(0, 1)
                .scaleCurves(constant(width), of(key(0, .2f, EASE_OUT_EXPO), key(.34f, look.height()),
                        key(.6f, look.height(), EASE_OUT_CUBIC), key(1, 0)), constant(width))
                .edgeFade(.075f, .05f).hdr(dark ? .82f : 1.03f).uvScroll(0, 0, .4f, -.72f)
                .opacity(of(key(0, .72f, EASE_OUT_EXPO), key(.24f, alpha),
                        key(.6f, alpha, EASE_OUT_CUBIC), key(1, 0)))
                .dissolve(of(key(0, 0), key(.61f, 0, EASE_OUT_CUBIC), key(1, 1)))
                .dissolveSoftness(.12f).build();
    }

    /** Enclose the fitted torso with one open-centre band for both Wither layers. No floor decal. */
    public static void mantle(int actor, ShieldFit.Envelope fit, double feetY, double age, double remaining) {
        if (remaining <= 0) return;
        RosterVfx.field("wither", "ward", actor, mantleBand(fit, feetY), age, remaining, true, false);
    }

    static CombatFootprint mantleBand(ShieldFit.Envelope fit, double feetY) {
        Vec3 center = fit.center();
        Vec3 at = new Vec3(center.x, Math.max(feetY + .14, center.y - .5), center.z);
        Vec3 heading = fit.z().multiply(1, 0, 1).normalize();
        // The inner edge clears the shell. Round outwards to 1/16 to reuse variants across poses.
        float inner = .8f;
        float x = (float)Math.ceil(fit.x().length() / inner * 16 + 1) / 16;
        float z = (float)Math.ceil(fit.z().length() / inner * 16 + 1) / 16;
        return new CombatFootprint("ring", at, heading, x, z, 360, inner);
    }

    public static double opacity(double age, double remaining) {
        float fall = (float)(1 - remaining / RosterVfx.timing().collapse());
        return EASE_OUT_EXPO.apply((float)(age / .095)) * (1 - EASE_OUT_CUBIC.apply(fall));
    }
}
