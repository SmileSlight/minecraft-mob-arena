package dev.mobarena.fullmod.vfx.presets;

import dev.mobarena.fullmod.vfx.core.*;
import dev.mobarena.fullmod.vfx.math.FloatCurve;
import dev.mobarena.fullmod.vfx.mesh.CombatSurface;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import static dev.mobarena.fullmod.vfx.math.FloatCurve.*;
import static dev.mobarena.fullmod.vfx.math.Easing.*;
import static dev.mobarena.fullmod.vfx.presets.RosterLibrary.*;

/** Atlas masks are clipped to the combat primitive before transforms. Vary the ink inside
 * that boundary. Only cosmetic embers, never the footprint, may travel past its edge. */
final class RosterPainter {
    private RosterPainter() {}
    private static VfxLayer.Builder ink(Look l, Mask mask, String mesh, float angle, float hole,
                                        float rim, boolean shadow, float strength) {
        var ramp=l.palette();
        var palette=shadow ? new VfxRamp(ramp.shadow(),ramp.shadow(),ramp.body(),1)
                : mask.id().getPath().contains("/noises/")
                    ? new VfxRamp(ramp.shadow(),ramp.body(),ramp.highlight(),1) : ramp;
        boolean flip=mask.transpose() ^ ("sprite".equals(mesh) && mask==l.beam());
        var surface=CombatSurface.shape(mesh,angle,hole,rim,mask.uv(),flip);
        return VfxLayer.builder(surface).blend(VfxBlendMode.ALPHA_BLEND).mainTexture(mask.id())
                .noiseTexture(l.noise().id()).ramp(palette).maskGain(Math.min(2,mask.gain()+.4f))
                .timing(0,1).uvScroll(0,0,.32f,-.63f).edgeFade(0,0).hdr(shadow ? .85f:1.08f)
                .opacity(of(key(0,strength*.85f,EASE_OUT_EXPO),key(.13f,strength),key(.6f,strength,EASE_IN_CUBIC),key(1,0)))
                .dissolve(of(key(0,0),key(.61f,0,EASE_IN_CUBIC),key(1,1))).dissolveSoftness(.14f);
    }
    private static VfxLayer.Builder accent(Look l,Mask mask,String shape,float strength) {
        return ink(l,mask,shape,0,0,1,false,strength);
    }
    private static FloatCurve rise(float start,float end) {
        return of(key(0,start,EASE_OUT_EXPO),key(.24f,end),key(1,end));
    }
    private static FloatCurve height(float h) {
        return of(key(0,.08f*h,EASE_OUT_EXPO),key(.23f,h),key(.60f,h,EASE_IN_CUBIC),key(1,0));
    }
    private static FloatCurve twist(float degrees) {
        return of(key(0,0,EASE_OUT_CUBIC),key(.6f,degrees),key(1,degrees));
    }
    private static boolean slash(Style style) {
        return switch(style) { case CUT,CLEAVE,CLAW,JAB,DASH -> true; default -> false; };
    }

    static List<VfxLayer> surface(Look l,String shape,float radius,float length,float angle,float hole,
                                  boolean persistent,boolean moving) {
        var out=new ArrayList<VfxLayer>();
        boolean radial=shape.equals("round") || shape.equals("ring") || shape.equals("sphere");
        boolean longitudinal=shape.equals("line") || shape.equals("box");
        float rim=RosterVfx.timing().rim();
        boolean attached=moving || hole>0;
        float y=moving ? .095f : .052f;
        float tileLong = longitudinal ? Math.max(1f, length / Math.max(0.8f, radius * 2f)) : 1f;
        // A dark imprint provides local contrast on ice, sand and emissive blocks.
        Mask bed=longitudinal ? l.noise():l.ground();
        out.add(ink(l,bed,shape,angle,hole,1,true,.76f).offset(0,y,0).scale(radius,1,length)
                .uvTiling(tileLong, 1f).edgeFade(longitudinal ? .12f : .04f, longitudinal ? .22f : .04f).build());
        var style=l.style();
        boolean pulls=style==Style.SIPHON || style==Style.VORTEX;
        boolean solid=style==Style.WARD || style==Style.SEAL || style==Style.TRAP || style==Style.SUMMON;
        float start=attached || solid || longitudinal || pulls ? 1:.39f;
        Mask rimArt=longitudinal ? l.beam():l.ring();
        out.add(ink(l,rimArt,shape,angle,hole,rim,false,1).offset(0,y+.024,0)
                .uvTiling(tileLong, 1f)
                .uvScroll(longitudinal ? (pulls ? .95f : -1.15f) : 0f, 0f, .38f, -.63f)
                .edgeFade(longitudinal ? .08f : 0f, longitudinal ? .14f : 0f)
                .scaleCurves(rise(start*radius,radius),constant(1),rise(start*length,length)).build());
        // A second independent motif, never a rotating box, cone, ellipse or ground line.
        var stamp=ink(l,l.mark(),shape,angle,hole,slash(style)?rim:1,false,.98f).offset(0,y+.055,0);
        float r=pulls && !attached ? .27f:1;
        if (radial) {
            if (persistent && Math.abs(l.sweep()) > 1f) stamp.spinDegPerSec(l.sweep() * 0.65f);
            else stamp.turn(twist(l.sweep()));
        } else if (longitudinal) {
            stamp.uvTiling(tileLong, 1f).edgeFade(.10f, .18f);
        }
        if (pulls && !attached) stamp.scaleCurves(ramp(radius,r*radius,EASE_OUT_CUBIC),constant(1),ramp(length,r*length,EASE_OUT_CUBIC));
        else stamp.scaleCurves(rise(start*radius,radius),constant(1),rise(start*length,length));
        out.add(stamp.build());
        if (longitudinal) {
            boolean chain=style==Style.CHAIN || style==Style.LANCE || style==Style.STORM;
            if (chain && shape.equals("line"))
                out.add(accent(l,l.beam(),"ribbon",.94f).scale(radius,Math.min(radius,l.height()),length)
                        .uvTiling(tileLong, 1f).uvScroll(-1.4f,0,1.9f,-1.3f).offset(0,.14,0).build());
            else out.add(accent(l,l.noise(),shape,.64f).uvTiling(tileLong, 1f)
                    .uvScroll(pulls ? 1.7f:-1.7f,0,.4f,.21f)
                    .scale(radius,1,length).edgeFade(.14f,.24f).offset(0,y+.032,0).build());
        } else if (radial && (solid || style==Style.GUARD || style==Style.STORM || style==Style.VEIL || style==Style.VORTEX)) {
            out.add(accent(l,l.beam(),"wall",solid?.87f:.65f).scaleCurves(constant(radius),height(l.height()),constant(length))
                    .uvScroll(.46f,0,-.43f,.7f).offset(0,y,0).build());
        } else if (radial && (style==Style.CRUSH || style==Style.FAULT || style==Style.FLARE || style==Style.BLOOM)) {
            // Low centre plume on a slam, rising petals on a heal. Keep holes completely hollow.
            if (hole==0) out.add(accent(l,l.spark(),"sprite",.94f).billboard(true)
                    .scaleCurves(rise(.3f,Math.min(1.8f,radius)),height(l.height()),constant(1))
                    .motion(new Vec3(0,l.height()*.55,0),rise(0,1),.1f).build());
        } else if (radial && style==Style.POOL) {
            out.add(accent(l,l.ground(),shape,.74f).scale(radius,1,length).offset(0,y+.014,0)
                    .uvScroll(0,0,.86f,-.4f).build());
        }
        if (radial && !moving && !persistent && hole==0 && (style==Style.CRUSH || style==Style.FAULT || style==Style.FLARE || style==Style.BLOOM))
            spray(l,out,radius*.82f,l.height(),1);
        return List.copyOf(out);
    }

    private static void spray(Look l,List<VfxLayer> out,float radius,float height,float duration) {
        for (int i=0;i<l.count();i++) {
            double a=(i+.11)*Math.TAU/l.count();
            double r=radius*(.78+.19*Math.sin(13*i));
            float scale=.21f+.07f*(i%3);
            out.add(accent(l,l.spark(),"sprite",.97f).billboard(true).timing(0,duration)
                    .motion(new Vec3(Math.cos(a)*r,.12,Math.sin(a)*r),ramp(.08f,1,EASE_OUT_CUBIC),height*(.3f+.1f*(i%3)))
                    .rotationDeg(0,0,Math.toDegrees(a)).scale(scale,scale*1.78f,1).build());
        }
    }

    static List<VfxLayer> attack(Look l,float radius) {
        float dur=RosterVfx.timing().sweep();
        List<VfxLayer> out=new ArrayList<>();
        boolean thrust=l.style()==Style.JAB || l.style()==Style.LANCE;
        if (thrust) {
            for (boolean shadow:new boolean[]{true,false}) {
                float width=radius*(shadow?.39f:.32f);
                out.add(ink(l,l.beam(),"thrust",0,0,1,shadow,1).timing(0,dur)
                        .offset(0,shadow?.66:.71,0).scaleCurves(constant(width),constant(width),rise(.18f*radius,radius)).build());
            }
        } else {
            int n=l.style()==Style.CLAW ? 3 : l.style()==Style.CLEAVE ? 2 : 1;
            for (int i=-1;i<n;i++) {
                boolean dark=i<0;
                float strength=dark?.89f:i==0?1:.76f;
                float scale=i<=0?radius:radius*(1-i*.13f);
                out.add(ink(l,i<1?l.slash():l.mark(),"round",0,0,RosterVfx.timing().rim(),dark,strength)
                        .offset(0,.67+i*.075,0).rotationDeg(0,-l.sweep()*.44+i*17,0)
                        .scaleCurves(rise(.7f*scale,scale),constant(1),rise(.7f*scale,scale))
                        .turn(twist(l.sweep())).timing(0,dur).build());
            }
        }
        return out;
    }
    static List<VfxLayer> hit(Look l,boolean critical) {
        float d=RosterVfx.timing().hit(), size=critical?2.14f:1.68f;
        List<VfxLayer> out=new ArrayList<>();
        out.add(ink(l,l.spark(),"sprite",0,0,1,true,.96f).timing(0,d).scale(size*1.1f,size*1.1f,1)
                .cameraPull(.79f).billboard(true).build());
        out.add(accent(l,l.spark(),"sprite",1).timing(0,d).scaleCurves(rise(.5f,size),rise(.5f,size),constant(1))
                .cameraPull(.80f).billboard(true).build());
        out.add(accent(l,l.glint(),"sprite",1).timing(0,d).rotationDeg(0,0,34).scale(size*1.35f,size,1)
                .cameraPull(.85f).billboard(true).build());
        spray(l,out,.94f,.57f,d);
        return out;
    }
    static List<VfxLayer> aura(Look l,float size,float duration) {
        var out=new ArrayList<VfxLayer>();
        if (l.style()==Style.GUARD) {
            out.add(accent(l,l.beam(),"guard",1).scaleCurves(constant(size),height(l.height()),constant(size))
                    .timing(0,duration).build());
        } else {
            out.add(accent(l,l.mark(),"sprite",.98f).billboard(true).timing(0,duration)
                    .scaleCurves(rise(.24f,size),height(size),constant(1)).turn(twist(l.sweep()*.34f))
                    .motion(new Vec3(0,.38,0),ramp(0,1,EASE_OUT_CUBIC),.13f).cameraPull(.66f).build());
        }
        out.add(accent(l,l.spark(),"sprite",.94f).billboard(true).timing(0,duration)
                .rotationDeg(0,0,18).cameraPull(.74f).scale(size*.75f,size*.86f,1).build());
        return out;
    }
    static List<VfxLayer> bolt(Look l,float radius,float length) {
        return List.of(ink(l,l.beam(),"line",0,0,1,true,.92f).scale(radius,1,length).build(),
                accent(l,l.beam(),"line",1).scale(radius*.85f,1,length).offset(0,.026,0).build(),
                accent(l,l.mark(),"sprite",.98f).billboard(true).scale(radius*2,radius*2,1).cameraPull(.16f).build(),
                accent(l,l.spark(),"sprite",1).billboard(true).scale(radius*1.44f,radius*1.44f,1).cameraPull(.18f).build());
    }
    static List<VfxLayer> lightning(Look l) {
        return List.of(accent(l,l.beam(),"sprite",1).billboard(true).scale(1.9f,6,1).build(),
                accent(l,l.spark(),"sprite",1).billboard(true).offset(0,-2.7,0)
                        .scaleCurves(rise(.35f,2.2f),height(1.7f),constant(1)).build());
    }
    static VfxLayer rod(Look l) {
        return accent(l,l.beam(),"sprite",1).billboard(true).scale(.24f,.82f,1).build();
    }
}
