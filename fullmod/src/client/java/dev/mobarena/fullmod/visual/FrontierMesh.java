package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.visual.GpuSkillFx.Geometry;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/**
 * Small faceted pieces for the caravan, raider and beast heroes. The material-0 faces
 * retain readable shadows under bloom. Only seams, cut edges and wake ribbons emit light.
 * All positions are sampled in world space. None of the pieces are entities.
 */
final class FrontierMesh {
    static final double TAU = Math.PI * 2;

    private FrontierMesh() {}

    static Vec3 offset(Vec3 p, Vec3 forward, Vec3 right, double x, double y, double z) {
        return p.add(forward.scale(z)).add(right.scale(x)).add(0, y, 0);
    }

    /** Two cross-sections of a four-sided shaft. Either end can taper down to a point. */
    static void shaft(Geometry g, Vec3 a, Vec3 b, double r0, double r1, int dark, int lit, double alpha) {
        if (alpha < .01 || a.distanceToSqr(b) < .00001 || g.quads.size() + 4 > g.limit) return;
        Vec3 d = b.subtract(a).normalize();
        Vec3 side = Math.abs(d.y) > .99 ? d.cross(new Vec3(1,0,0)).normalize() : d.cross(UP).normalize();
        Vec3 high = side.cross(d);
        Vec3 ar = a.add(side.scale(r0)), al = a.subtract(side.scale(r0));
        Vec3 br = b.add(side.scale(r1)), bl = b.subtract(side.scale(r1));
        Vec3 ah = a.add(high.scale(r0)), bh = b.add(high.scale(r1));
        Vec3 ab = a.subtract(high.scale(r0)), bb = b.subtract(high.scale(r1));
        int c = tint(lit, alpha), s = tint(dark, alpha);
        g.surfaceGradient(ar, br, bh, ah, s, s, c, c, 0);
        g.surface(ah, bh, bl, al, c, 0);
        g.surface(al, bl, bb, ab, s, 0);
        g.surfaceGradient(ab, bb, br, ar, s, s, c, c, 0);
    }

    /** A continuous, curved ivory tusk. The same four vertices form each joint on both sides. */
    static void tusk(Geometry g, Vec3 root, Vec3 out, double length, double lift, double curl,
                     double width, int dark, int enamel, int band, double alpha) {
        if (alpha < .01 || length < .02 || g.quads.size() >= g.limit) return;
        Vec3 side = rightOf(out);
        Vec3 l = root.subtract(side.scale(width)), r = root.add(side.scale(width));
        Vec3 high = root.add(0,width,0), low = root.add(0,-width,0);
        for (int i = 1; i <= 6 && g.quads.size() < g.limit; i++) {
            double t = i / 6.0;
            double radius = width * (1 - t * t);
            double dy = Math.max(.02, lift * 2 * t);
            Vec3 n = UP.scale(length).subtract(out.scale(dy)).normalize();
            Vec3 p = offset(root,out,side,curl * t * t,lift * t * t,length * t);
            Vec3 nl = p.subtract(side.scale(radius)), nr = p.add(side.scale(radius));
            Vec3 nh = p.add(n.scale(radius)), nb = p.subtract(n.scale(radius));
            int c = tint(i == 2 ? band : enamel, alpha);
            int b = tint(i == 2 ? band : dark, alpha);
            g.surfaceGradient(l,nl,nh,high,b,b,c,c,0);
            g.surface(high,nh,nr,r,c,0);
            g.surface(r,nr,nb,low,b,0);
            g.surface(low,nb,nl,l,b,0);
            if (i > 2) g.line(high,nh,.024,tint(enamel,.7 * alpha));
            l = nl; r = nr; high = nh; low = nb;
        }
    }

    /** Crescent forged edge viewed either from above (cleave) or from the side (execution). */
    static void axe(Geometry g, Vec3 head, Vec3 haft, Vec3 edge, double size, double alpha) {
        Vec3 n = haft.cross(edge).normalize();
        Vec3 heel = head.subtract(haft.scale(size * 1.7));
        shaft(g,heel,head.add(haft.scale(.4 * size)),.07 * size,.09 * size,0x381925,0xBA643F,alpha);
        fistBox(g,head,haft,edge,n,.24 * size,.2 * size,.15 * size,0x1E242B,0x4D6378,0xB6D6E1,alpha);
        Vec3 neck = head.subtract(haft.scale(.37 * size));
        shaft(g,neck,head.subtract(haft.scale(.22 * size)),.11 * size,.11 * size,0x7C2432,0xF34D42,alpha);
        for (int i = 0; i < 6 && g.quads.size() < g.limit; i++) {
            double t = i / 3.0 - 1, u = t + 1.0 / 3;
            Vec3 a = head.add(haft.scale(t * .63 * size)).add(edge.scale((.79 - t * t * .23) * size));
            Vec3 b = head.add(haft.scale(u * .63 * size)).add(edge.scale((.79 - u * u * .23) * size));
            Vec3 curl = edge.scale(.1 * size);
            for (int sign = -1; sign <= 1; sign += 2) {
                Vec3 hub = head.add(n.scale(sign * .13 * size));
                Vec3 ia = hub.add(haft.scale(t * .21 * size)), ib = hub.add(haft.scale(u * .21 * size));
                int dark = tint(0x233348,alpha), silver = tint(i % 2 == 0 ? 0x7995AA : 0x597488,alpha);
                g.surfaceGradient(ia,ib,b.subtract(curl),a.subtract(curl),dark,dark,silver,silver,0);
                g.surface(a.subtract(curl),b.subtract(curl),b,a,tint(0xCCE9FA,alpha),0);
            }
            g.line(a,b,.037 * size,tint(0xFF443C,alpha));
        }
    }

    static void bell(Geometry g, Vec3 p, Vec3 f, double size, double age, double alpha) {
        Vec3 right = rightOf(f);
        double swing = Math.sin(age * .40) * .12;
        Vec3 lip = p.add(right.scale(size * swing)).add(0,-size * .18,0);
        Vec3 peg = p.add(0,size * .26,0);
        shaft(g,peg,p,.055 * size,.15 * size,0x4F361F,0xFFFFA0,alpha);
        for (int i = 0; i < 6 && g.quads.size() < g.limit; i++) {
            Vec3 d = sweep(f,right,i * TAU / 6), e = sweep(f,right,(i+1) * TAU / 6);
            Vec3 a = p.add(d.scale(size * .15)), b = p.add(e.scale(size * .15));
            Vec3 c = lip.add(e.scale(size * .25)), z = lip.add(d.scale(size * .25));
            g.surface(a,b,c,z,tint(i % 2 == 0 ? 0xFFA831 : 0xA66A32,alpha),0);
            g.line(c,z,.022 * size,tint(0xFFF3AC,.9 * alpha));
        }
        crystal(g,lip.add(0,-.08 * size,0),size * .07,size * .14,0x54E4D6,alpha,0);
    }

    /** The hoof is open at the heel, with a raised, bevelled toe and brass nails. */
    static void shoe(Geometry g, Vec3 center, Vec3 f, double scale, int iron, int edge, double alpha) {
        Vec3 side = rightOf(f);
        Vec3 prev = null;
        for (int i = -6; i <= 6 && g.quads.size() < g.limit; i++) {
            Vec3 p = center.add(f.scale(Math.cos(i * .34) * .66 * scale))
                    .add(side.scale(Math.sin(i * .34) * .49 * scale));
            if (prev != null) {
                shaft(g,prev,p,.11 * scale,.11 * scale,iron,edge,alpha);
                g.line(prev.add(0,.105 * scale,0),p.add(0,.105 * scale,0),.028 * scale,tint(edge,alpha));
            }
            if (Math.abs(i) == 3) crystal(g,p.add(0,.11 * scale,0),.065 * scale,.09 * scale,0xE6CE93,alpha,0);
            prev = p;
        }
    }

    /** Folded paper with a gold seal. Pitch, roll and current are independent of frame rate. */
    static void contract(Geometry g, Vec3 center, Vec3 dir, double roll, double size, double alpha) {
        Vec3 x = rightOf(dir).scale(size), z = dir.scale(Math.cos(roll)).add(UP.scale(Math.sin(roll))).scale(size);
        Vec3 left = center.subtract(x.scale(.20)), right = center.add(x.scale(.20));
        Vec3 a = left.subtract(z.scale(.32)), b = right.subtract(z.scale(.32));
        Vec3 c = right.add(z.scale(.31)).add(0,.07 * size,0), d = left.add(z.scale(.31)).add(0,.07 * size,0);
        g.surface(a,b,right,left,tint(0xE7C588,alpha),0);
        g.surface(left,right,c,d,tint(0xFDF4CD,alpha),0);
        shaft(g,d,c,.05 * size,.05 * size,0x75411D,0xE1AA4B,alpha);
        g.line(a.lerp(left,.5).add(x.scale(.05)),b.lerp(right,.5).subtract(x.scale(.05)),.025 * size,tint(0x805944,alpha));
        crystal(g,center.add(z.scale(.10)).add(0,.05 * size,0),.10 * size,.10 * size,0x1EC588,alpha,0);
    }

    /** Ribbed shell doors. The pearl floats clear when the two valves open. */
    static void clam(Geometry g, Vec3 o, Vec3 f, double opening, double age, double alpha) {
        Vec3 side = rightOf(f);
        double open = ease(opening);
        Vec3 hinge = o.subtract(f.scale(.55)).add(0,.12,0);
        for (int sign = -1; sign <= 1; sign += 2) {
            Vec3 previous = null, prevRim = null;
            for (int i = -5; i <= 5 && g.quads.size() < g.limit; i++) {
                double dx = i * .15;
                double depth = 1.18 - .8 * dx * dx + .05 * (i & 1);
                double elevation = depth * (sign == 1 ? .25 + .78 * open : .09);
                Vec3 rim = offset(hinge,f,side,dx,elevation,depth * (sign == 1 ? 1 - open * .75 : 1));
                Vec3 mid = hinge.lerp(rim,.55).add(0,sign * (.135 + .038 * (i & 1)),0);
                if (previous != null) {
                    int shade = tint((i & 1) == 0 ? 0x5D99BB : 0x497491,alpha);
                    int lip = tint((i & 1) == 0 ? 0xFFE6DA : 0xBBDCEC,alpha);
                    g.surface(hinge,hinge,previous,mid,shade,0);
                    g.surfaceGradient(previous,mid,rim,prevRim,shade,shade,lip,lip,0);
                    g.line(rim,prevRim,.028,tint(0xFFA097,alpha));
                }
                previous = mid; prevRim = rim;
            }
        }
        Vec3 pearl = o.add(0,.34 + open * (.57 + .085 * Math.sin(age * .23)),.0);
        crystal(g,pearl,.30,.29,0xFCF9E7,alpha,0);
        crystal(g,pearl,.39,.38,0x7CE5FF,alpha * .42,2);
    }

    static void horseSkull(Geometry g, Vec3 jaw, Vec3 f, double alpha) {
        Vec3 r = rightOf(f);
        Vec3 nose = f.scale(.78).subtract(UP.scale(.63)).normalize();
        Vec3 brow = r.cross(nose).scale(-1);
        fistBox(g,jaw,nose,r,brow,.29,.25,.27,0x272439,0x5C7287,0xA7E9C0,alpha);
        fistBox(g,jaw.add(nose.scale(.42)),nose,r,brow,.27,.16,.13,0x352C50,0x97B8A0,0xE7F7CA,alpha);
        for (int sign = -1; sign <= 1; sign += 2) {
            Vec3 temple = jaw.add(r.scale(.22 * sign));
            Vec3 eye = temple.add(nose.scale(.16)).add(brow.scale(.09));
            crystal(g,eye,.095,.075,0x53FFAD,alpha,2);
            shaft(g,temple,temple.subtract(f.scale(.26)).add(0,.46,0),.105,0,0x393549,0x7EB295,alpha);
            Vec3 wisp = temple.subtract(f.scale(1.2)).add(0,.16,0);
            g.surfaceGradient(temple,temple.add(brow.scale(.21)),wisp,wisp,
                    tint(0x49CFA3,.56 * alpha),tint(0xC3FFC9,.56 * alpha),0,0,2);
        }
    }
}
