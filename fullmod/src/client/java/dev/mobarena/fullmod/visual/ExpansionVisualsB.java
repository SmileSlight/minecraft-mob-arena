package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientRegions;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.rig.RigSocketRegistry;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.visual.GpuSkillFx.Geometry;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.data.DataJson.*;
import static dev.mobarena.fullmod.visual.FrontierMesh.*;
import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/**
 * World-space spell sculptures for the raiders, beasts and caravan.
 * The active and residue passes share a continuous 20Hz clock. Hits only mark the victim:
 * neither a multi-hit field nor an empty cast needs another full-sized burst.
 */
final class ExpansionVisualsB {
    private record Pigment(int shadow, int body, int edge, int light) {}
    private static final Pigment STEEL = new Pigment(0x202636,0x57728D,0xDAECF8,0xFC4848);
    private static final Pigment SAND = new Pigment(0x593824,0xAB6332,0xFFD78E,0xFB9336);
    private static final Pigment IVORY = new Pigment(0x5B3226,0xAC603B,0xFFE6BE,0xFFA23C);
    private static final Pigment ROT = new Pigment(0x41182B,0x903449,0xCCD584,0xF25053);
    private static final Pigment STONE = new Pigment(0x22303F,0x607D8F,0xBFDDEF,0xF5BD58);
    private static final Pigment PACT = new Pigment(0x17473D,0x199A79,0x9FF8BC,0xFFC459);
    private static final Pigment OASIS = new Pigment(0x125051,0x1F958F,0xF9E5A9,0xFFC143);
    private static final Pigment SOUL = new Pigment(0x29223F,0x664982,0xBDFAD0,0x42F5AE);
    private static final Pigment TIDE = new Pigment(0x142E55,0x1B78A4,0xE2FAF3,0x50DFFA);

    private static Pigment palette(String hero) {
        return switch (hero) {
            case "vindicator" -> STEEL;
            case "husk" -> SAND;
            case "hoglin" -> IVORY;
            case "zoglin" -> ROT;
            case "giant" -> STONE;
            case "zombie_villager" -> PACT;
            case "camel_husk" -> OASIS;
            case "zombie_horse" -> SOUL;
            case "zombie_nautilus" -> TIDE;
            default -> null;
        };
    }

    static boolean handles(String hero) { return palette(hero) != null; }

    private final Geometry g;
    private final Pigment ink;
    private final Vec3 floor, f, s;
    private final double t, alpha, radius, length, halfWidth, halfAngle, lift, pulse, interval;
    private final JsonObject area;
    private final boolean residue;

    private ExpansionVisualsB(Geometry geometry, Pigment ink, Vec3 origin, Vec3 forward,
                              JsonObject area, double age, double alpha, double progress, boolean residue) {
        this.g = geometry;
        this.area = area;
        this.ink = ink;
        this.floor = origin;
        this.f = forward;
        this.s = rightOf(f);
        this.t = Math.max(0,age);
        this.alpha = unit(alpha);
        this.residue = residue;
        radius = num(area,"radius",1);
        length = num(area,"length",radius);
        halfWidth = num(area,"width",radius * 2) * .5;
        halfAngle = Math.toRadians(num(area,"angle",90)) * .5;
        // Do not shrink instant fields as soon as the one-tick collision lease retires.
        double retreat = residue ? ease((progress - .38) / .62) : 0;
        lift = (.25 + .75 * easeOut(t / 3.7)) * (1 - retreat);
        interval = Math.max(1,num(area,"every",1));
        pulse = interval > 1 && !residue ? 1 - ease((t % interval) / interval) : lift;
    }

    static void draw(Geometry g, String hero, String skill, JsonObject area, int phase,
                     boolean warning, Vec3 at, Vec3 heading, Entity actor, double age, double progress,
                     float alpha, ClientRegions.Sample region, int flags, int targetId, int serial, float partial) {
        Pigment palette = palette(hero);
        if (palette == null || alpha < .01 || phase == Wire.CUE_CANCEL || g.quads.size() >= g.limit) return;
        Vec3 f = SkillShapeGeometry.footprintHeading(area,flatDir(heading));
        String anchor = str(area,"anchor","fixed");
        boolean hit = phase == Wire.CUE_IMPACT, tail = phase == Wire.CUE_FIELD_END;
        // Only the initial sling is bound to the camel. The long-lived shelter
        // and the rider are owned by the server, even when the cast found nobody.
        if (phase == Wire.CUE_CAST && palette == OASIS && skill.equals("w") && actor != null)
            at = actor.getPosition(partial);
        boolean field = phase == Wire.CUE_FIELD_START || tail;
        // Ground and contact events are already world positions. A caster may have moved
        // (or ceased to be visible) before we draw the afterimage.
        double originH = !field || anchor.equals("ground") || anchor.equals("lock") ? 0
                : num(area,"originHeight",0);
        // Rescue shields use the beneficiary's feet. Damage and ordinary passive procs
        // are already centered on the target. Never sample the rescuer's position here.
        boolean rescue = palette == OASIS && skill.equals("passive") && (flags & Wire.CUE_TERMINAL) != 0;
        Vec3 floor = hit ? at.add(0,rescue ? .55 : -.35,0) : at.add(0,.075 - originH,0);
        ExpansionVisualsB v = new ExpansionVisualsB(g,palette,floor,f,area,age,alpha,progress,tail);
        if (skill.equals("passive")) {
            v.passive(rescue && (flags & Wire.CUE_EMPOWERED) != 0);
            return;
        }
        if (hit) {
            v.contact(hero,skill);
            return;
        }
        if (warning || phase == Wire.CUE_WINDUP) {
            if (field) v.anticipate(hero,skill,unit(progress));
            else if (region == null) v.gather(hero,actor,partial,unit(progress));
            return;
        }
        if (phase == Wire.CUE_PROJECTILE || ProjectilePresentation.mobile(area)) {
            if (ProjectilePresentation.flight(phase, area, false)) v.missile(at,heading);
            return;
        }
        // Ignore the launch signal of a jump or delayed field. Only its server region
        // knows the final landing position, heading and interruption state.
        if (phase == Wire.CUE_CAST && area.has("shape")) {
            if (region != null) return;
            if ((skill.equals("r") && hero.equals("camel_husk")) || (skill.equals("e") && hero.equals("zoglin")))
                v.takeoff(unit(progress));
            return;
        }
        if ((hero.equals("camel_husk") && skill.equals("q")) || (hero.equals("zombie_horse") && skill.equals("w"))) {
            v.gallop(hero.equals("camel_husk"),actor,partial);
            return;
        }
        switch (hero) {
            case "vindicator" -> v.vindicator(skill);
            case "husk" -> v.husk(skill);
            case "hoglin" -> v.hoglin(skill);
            case "zoglin" -> v.zoglin(skill);
            case "giant" -> v.giant(skill);
            case "zombie_villager" -> v.villager(skill);
            case "camel_husk" -> v.camel(skill);
            case "zombie_horse" -> v.horse(skill);
            case "zombie_nautilus" -> v.nautilus(skill);
        }
    }

    private Vec3 p(double x, double y, double z) { return offset(floor,f,s,x,y,z); }
    private Vec3 dir(double angle) { return sweep(f,s,angle); }
    private Vec3 radial(double angle, double r, double h) { return floor.add(dir(angle).scale(r)).add(0,h,0); }

    private void glow(Vec3 start, Vec3 end, double width, double strength) {
        g.line(start,end,width,tint(ink.light,alpha * strength * .55));
        g.line(start,end,width * .35,tint(ink.edge,alpha * strength));
    }

    private void emerald(Vec3 center, double radius, double height) {
        // The full-cut emerald emits six facets with four primitives each. If another
        // field has consumed the budget mid-frame, use the smaller, bounded cut.
        if (g.limit - g.quads.size() >= 24) emeraldSeaGem(g,center,radius,height,t,alpha);
        else crystal(g,center,radius,height*.5,ink.edge,alpha,0);
    }

    private void flare(Vec3 center, double outer, double power) {
        for (int i = 0; i < 7 && g.quads.size() < g.limit; i++) {
            Vec3 d = dir(i * TAU / 7 + .39);
            double reach = outer * (.70 + .30 * Math.sin(i * 4.32));
            Vec3 end = center.add(d.scale(reach)).add(0,(.06 + i % 3 * .09) * power,0);
            Vec3 wing = rightOf(d).scale(.063 * power);
            g.surfaceGradient(center.subtract(wing),center.add(wing),end,end,
                    tint(ink.edge,alpha * .88),tint(ink.edge,alpha * .88),
                    tint(ink.light,alpha * .18),tint(ink.light,alpha * .18),2);
        }
    }

    /** Small marks only on proc, never as a persistent scan over every actor. */
    private void passive(boolean sharedShield) {
        double d = easeOut(t/6), y = .29 + d * .18;
        Vec3 c = p(0,y,0);
        if (ink == OASIS) {
            bell(g,c,f,sharedShield ? 1.13 : .9,t,alpha);
            for (int sign=-1; sign<=1; sign+=2) {
                Vec3 wave = s.scale(sign);
                shockArc(g,c,wave,rightOf(wave),.32+.29*d,.98,.052,ink.edge,ink.light,alpha,8);
                if (sharedShield)
                    shockArc(g,c,wave,rightOf(wave),.28+.16*d,.81,.044,ink.edge,ink.body,alpha,6);
            }
        } else if (ink == PACT) {
            contract(g,c,f,.7,.76,alpha);
            goldCoin(g,c.add(0,.23,0),.125,t * .22,alpha);
            for (int sign=-1; sign<=1; sign+=2)
                glow(p(sign*.28,y-.11,-.26),p(sign*.28,y+.14,.29),.041,.77);
        } else if (ink == TIDE) {
            crystal(g,c,.14,.15,0xFFDDCA,alpha,0);
            for (int i = -1; i <= 1; i++) {
                Vec3 branch = p(.3*i,y,.17);
                shaft(g,p(0,.17,0),branch,.076,.027,0xAB3446,0xFFA790,alpha);
                Vec3 bubble = branch.add(0,.08+d*(.16-.08*i),0);
                g.ring(bubble,f.add(UP).normalize(),.064-.012*i,.022,tint(ink.light,alpha),8);
            }
        } else if (ink == SOUL) {
            shoe(g,p(0,y*.3,0),f,.64,ink.body,ink.light,alpha);
            for (int i=-1; i<=1; i++) {
                Vec3 flame=p(i*.24,y*.3,-.17);
                Vec3 tip=p(i*.19,y-.11*Math.abs(i),-.39-.14*d);
                shaft(g,flame,tip,.067,.004,ink.body,ink.light,alpha);
                glow(flame,tip,.053,.75);
            }
        } else if (ink == STONE) {
            for (int i = 0; i < 4; i++) {
                Vec3 face = dir(i * TAU/4);
                stoneSlab(g,floor.add(face.scale(.48)),face,rightOf(face),.42,.52,.08,ink.body,ink.light,alpha);
                Vec3 dust=radial((i+.5)*TAU/4,.31+.2*d,.28+.26*Math.sin(Math.PI*d));
                glow(floor.lerp(dust,.49),dust,.033,.62);
                crystal(g,dust,.059,.078,ink.edge,alpha,0);
            }
        } else {
            // Splitting forged mail, desiccation, ivory bite and blood drops have different silhouettes.
            for (int sign = -1; sign <= 1; sign += 2) {
                Vec3 at = p(sign * (.16 + .15 * d),y,0);
                if (ink == STEEL) {
                    fistBox(g,at,f,s,UP,.07,.12,.2,ink.shadow,ink.body,ink.edge,alpha);
                    Vec3 split=p(.085*sign,y+.08,-.11*sign);
                    glow(split,p(-.075*sign,y-.19*sign,.44*sign),.057,.9);
                    glow(split,c,.059,.98);
                } else if (ink == IVORY) {
                    tusk(g,at,s.scale(-sign),.26,.21,.02,.093,ink.body,ink.edge,ink.light,alpha);
                    Vec3 side=s.scale(sign);
                    shockArc(g,c,side,rightOf(side),.53-.1*d,.89,.067,ink.edge,ink.light,alpha,7);
                } else if (ink == SAND) {
                    Vec3 start=p(.15*sign,y-.18,-.2), end=p(.26*sign,y+.19,.2);
                    shaft(g,start,end,.077,.018,ink.body,ink.edge,alpha);
                    glow(start,c,.034,.8);
                    glow(start.lerp(end,.62),p(.53*sign,y+.08,.33),.041,.84);
                } else if (ink == ROT) {
                    Vec3 drop=p(sign*(.49-.38*d),y,.08*sign);
                    crystal(g,drop,.09,.18,ink.light,alpha,0);
                    glow(p(.55*sign,y+.19,-.22*sign),drop,.053,.93);
                }
            }
        }
    }

    private void contact(String hero, String skill) {
        double d = easeOut(t/5);
        Vec3 center = p(0,.34 + .2 * d,0);
        if (hero.equals("hoglin") && skill.equals("w")) {
            // The flukes snap together at the confirmed pickup, not the guessed landing point.
            for (int sign=-1;sign<=1;sign+=2) {
                Vec3 root = center.add(s.scale(sign*(.43-.27*d))).add(0,-.24+.14*d,0);
                tusk(g,root,s.scale(-sign),.26,.30+.11*d,0,.085,
                        ink.body,ink.edge,ink.light,alpha);
            }
        } else if (hero.equals("hoglin") && skill.equals("e")) {
            // These tusks close only at the first confirmed body contact.
            for (int sign = -1; sign <= 1; sign += 2) {
                Vec3 at = center.add(s.scale(sign * (.46 - .19 * d))).add(0,-.11,0);
                tusk(g,at,s.scale(-sign),.31,.36,.02,.11,ink.body,ink.edge,ink.light,alpha);
            }
        } else if (ink == TIDE && skill.equals("q")) {
            // A local pair of closing flukes, never a tether revealing a hidden caster.
            for (int sign=-1; sign<=1; sign+=2) {
                Vec3 foot = center.add(s.scale(sign*(.48-.21*d))).add(0,-.18,0);
                Vec3 claw = foot.add(s.scale(-sign*(.11+.13*d))).add(0,.23,0);
                shaft(g,foot,claw,.085,.009,ink.body,ink.edge,alpha);
                glow(foot,claw,.038,.87);
            }
        } else if ((hero.equals("zombie_villager") || hero.equals("zombie_nautilus")) && skill.equals("w")) {
            shaft(g,center.subtract(s.scale(.24)),center.add(s.scale(.24)),.053,.053,ink.body,ink.edge,alpha);
            shaft(g,center.add(0,-.24,0),center.add(0,.24,0),.053,.053,ink.body,ink.edge,alpha);
        } else {
            for (int i = 0; i < 3; i++) {
                Vec3 tip = center.add(dir(i * TAU / 3).scale(.26 + d * .27)).add(0,.24 * (i - 1),0);
                shaft(g,center.lerp(tip,.44),tip,.071,0,ink.body,ink.edge,alpha);
            }
        }
        flare(center,.35 + d * .24,.8);
    }

    private void gather(String hero, Entity actor, float partial, double progress) {
        double rise = ease(progress);
        // The visible caster owns this short accent even for a distant ground cast.
        // The telegraph has its own position; never draw a tether between the two.
        String socket = switch (hero) {
            case "vindicator", "zombie_villager" -> RigSocketRegistry.WEAPON_TIP;
            case "husk", "giant" -> RigSocketRegistry.RIGHT_HAND;
            default -> RigSocketRegistry.MOUTH;
        };
        Vec3 hand = actor == null ? null : RigSocketRegistry.position(actor.getId(),socket,partial);
        if (hand == null) {
            Vec3 caster = actor == null ? floor : actor.getPosition(partial);
            hand = caster.add(f.scale(.49)).add(0,ink == STONE ? 1.39 : .87,0);
        }
        double d = .25 + .24 * rise;
        switch (hero) {
            case "camel_husk" -> bell(g,hand,f,d * 1.46,t,alpha);
            case "zombie_villager" -> contract(g,hand,f,.67,d * 1.85,alpha);
            case "zombie_nautilus" -> {
                crystal(g,hand,d*.43,d*.42,ink.edge,alpha,0);
                g.ring(hand,f,d*.7,.028,tint(ink.light,.74*alpha),12);
            }
            case "zombie_horse" -> shoe(g,hand,f,d,ink.shadow,ink.light,alpha);
            case "vindicator" -> {
                Vec3 start=hand.subtract(f.scale(d));
                shaft(g,start,hand,.08,.01,ink.body,ink.edge,alpha);
                glow(start,hand,.066,.81);
            }
            case "giant" -> {
                for (int i=0; i<3; i++) {
                    Vec3 tip=hand.add(dir(i*TAU/3).scale(d));
                    shaft(g,tip.add(0,-.14,0),tip.add(0,.13,0),.13,.04,ink.body,ink.edge,alpha);
                    glow(hand,tip,.043,.53);
                }
            }
            case "hoglin","zoglin" -> {
                for (int sign=-1; sign<=1; sign+=2)
                    tusk(g,hand.add(s.scale(sign*.23)),f,d*.73,d*.64,sign*.14,.083,
                            ink.body,ink.edge,ink.light,.87*alpha);
            }
            case "husk" -> {
                for (int i=-1; i<=1; i++) {
                    Vec3 claw=hand.add(dir(i*.41).scale(d));
                    shaft(g,hand,claw,.052,.017,ink.body,ink.edge,alpha);
                    glow(claw,claw.add(0,-.13,0),.04,.73);
                }
            }
        }
    }

    private void anticipate(String hero, String skill, double progress) {
        double rise = ease(progress);
        double w = alpha * (.5 + .45 * rise);
        if (hero.equals("vindicator")) {
            // Enhance held axe swing telegraph without spawning a floating spare axe!
            shockArc(g,p(0,.08,0),f,s,length*.85,Math.max(.35, halfAngle),.085,ink.light,ink.edge,w*.8,16);
        } else if (hero.equals("giant") && skill.equals("q")) {
            // Descend onto the very same palm print used for the active frame.
            giantFist(g,p(0,2.36-.88*rise,length*.65),f,s,.76+.28*rise,.21,-1,
                    ink.shadow,ink.body,ink.edge,w);
            for (int sign=-1; sign<=1; sign+=2)
                glow(p(sign*halfWidth,.034,0),p(sign*halfWidth,.034,length),.044,.42+.38*rise);
        } else if (hero.equals("giant") && skill.equals("w")) {
            for (int sign=-1; sign<=1; sign+=2) {
                Vec3 inward=s.scale(-sign);
                giantFist(g,p(sign*(1.88-.45*rise),1.12,.57),inward,rightOf(inward),
                        .72+.14*rise,2,1,ink.shadow,ink.body,ink.edge,w);
                shockArc(g,p(0,.07,0),inward,rightOf(inward),radius*.97,1.49,
                        .088,ink.body,ink.light,w*.67,14);
            }
        } else if (hero.equals("giant") && skill.equals("e")) {
            sole(1.4 - rise*.75,.82,w);
        } else if (hero.equals("husk")) {
            for (int i = 0; i < 4; i++) {
                Vec3 d = dir(i * TAU/4);
                stoneSlab(g,floor.add(d.scale(radius*.83)),d,rightOf(d),.34,.14+rise*.38,-.25,ink.body,ink.edge,w);
            }
        } else if (hero.equals("zombie_villager")) {
            if (skill.equals("w")) vial(p(0,1.87 - rise*1.46,0),w);
            else contract(g,p(0,.47,0),f,.4 + .3*rise,1.16,w);
        } else if (hero.equals("zombie_nautilus")) {
            spiral(radius*(1 - .52*rise),.45,w);
        } else if (hero.equals("camel_husk")) {
            bell(g,p(0,1.32 - .58*rise,0),f,1.16,t,w);
        } else if (hero.equals("hoglin")) {
            if (skill.equals("w")) {
                skewer(true,rise);
                return;
            }
            if (skill.equals("r")) tuskWave(true,rise);
            for (int i=-1; i<=1; i+=2) {
                Vec3 root=p(i * halfWidth * .62,.06,length * .21);
                tusk(g,root,f,.79,.42*rise,-i*.12,.14,ink.body,ink.edge,ink.light,w);
            }
        } else if (hero.equals("zombie_horse")) {
            shoe(g,p(0,.14,0),f,.74,ink.shadow,ink.light,w);
            if (skill.equals("r")) {
                for (int i=0; i<6; i++) {
                    Vec3 ray=dir(TAU*i/6);
                    Vec3 root=floor.add(ray.scale(radius * (.76 + .12 * rise)));
                    shaft(g,root,root.add(0,.22+.49*rise,0),.123,.009,ink.shadow,ink.light,w);
                }
            }
        } else if (hero.equals("zoglin")) {
            for (int i=0; i<4; i++) {
                Vec3 tip=radial(i*TAU/4,radius*.85,.37*rise);
                shaft(g,tip,tip.add(0,.28,0),.13,.01,ink.body,ink.edge,w);
                glow(tip,tip.lerp(floor,.21),.057,.74);
            }
        } else {
            double reach = Math.max(length,radius);
            for (int i = -1; i <= 1; i++) {
                Vec3 d = dir(i * halfAngle * .55);
                Vec3 tip = floor.add(d.scale(reach * .74)).add(0,.08+.25*rise,0);
                shaft(g,tip.subtract(d.scale(.32)),tip,.107,.018,ink.shadow,ink.body,w);
                glow(tip.subtract(d.scale(.8)),tip,.04,w);
            }
        }
    }

    private void takeoff(double progress) {
        for (int sign = -1; sign <= 1; sign += 2) {
            Vec3 stem = p(sign * .31,.21,-.16);
            Vec3 end = p(sign * .52,.35 + progress*.51,-.41-progress*.67);
            shaft(g,stem,end,.13,.015,ink.body,ink.edge,alpha);
            glow(stem,end,.05,.65);
        }
    }

    /** Heads are authored backwards from the current region, never forward along its remaining route. */
    private void missile(Vec3 at, Vec3 heading) {
        Vec3 d = heading.lengthSqr() < .001 ? f : heading.normalize();
        Vec3 left = rightOf(f), normal = d.cross(left).normalize();
        Vec3 base = at.subtract(d.scale(.48));
        if (ink == PACT) {
            contract(g,base,f,.5,.9,alpha);
            emerald(at.subtract(d.scale(.23)),.23,.39);
            g.ring(base,d,.3,.027,tint(ink.light,alpha),12);
        } else if (ink == TIDE) {
            // Anchor crown points forward. Barbs, stock and three interlocking links all
            // trail the authoritative head, including on an upward or downward cast.
            Vec3 crown = at.subtract(d.scale(.14));
            Vec3 stock = at.subtract(d.scale(.62));
            double spread = Math.clamp(radius*.74,.16,.48);
            shaft(g,stock,crown,.069,.115,ink.shadow,ink.body,alpha);
            shaft(g,crown,at,.123,0,ink.body,ink.edge,alpha);
            shaft(g,stock.subtract(left.scale(spread*.62)),stock.add(left.scale(spread*.62)),
                    .053,.053,0x7E4840,0xFFC39A,alpha);
            for (int sign=-1; sign<=1; sign+=2) {
                Vec3 out=left.scale(sign * spread);
                Vec3 elbow=crown.add(out.scale(.82)).subtract(d.scale(.14));
                Vec3 barb=at.add(out).subtract(d.scale(.54));
                shaft(g,crown,elbow,.089,.072,ink.shadow,ink.edge,alpha);
                shaft(g,elbow,barb,.109,0,ink.body,ink.edge,alpha);
                glow(elbow,barb,.039,.92);
                Vec3 wake=barb.subtract(d.scale(.6)).add(normal.scale(.08*Math.sin(t*.67+sign)));
                g.surfaceGradient(elbow,barb,wake,wake.subtract(out.scale(.29)),
                        tint(ink.edge,alpha*.55),tint(ink.light,alpha*.86),0,0,2);
            }
            for (int i=0; i<3; ++i)
                g.ring(at.subtract(d.scale(.78+i*.15)),i==1?left:normal,.098,.019,
                        tint(i==1?ink.light:ink.edge,alpha*(.95-.18*i)),8);
        } else {
            shaft(g,base,at,.19,.003,0x3B89A0,ink.edge,alpha);
            shaft(g,base.subtract(d.scale(.45)),base,.07,.19,0xE77673,0xFFF3D7,alpha);
            for (int j = 0; j < 2; j++) {
                Vec3 prev = at;
                for (int i = 1; i <= 9; i++) {
                    double step = i/9.0, angle = j * Math.PI + step * TAU + t * .62;
                    Vec3 wing = sweep(left,normal,angle);
                    Vec3 next = at.subtract(d.scale(step*.94)).add(wing.scale(step*.32));
                    g.line(prev,next,.044,tint(j == 0 ? ink.edge : ink.light,alpha * (.92 - .5*step)));
                    prev = next;
                }
            }
        }
        glow(at,at.subtract(d.scale(1.18)),.084,.8);
    }

    /** Staggered fractured seams with slab faces and a luminous interior. */
    private void fracture(Vec3 ray, double distance, double width, double height, int stones, double time) {
        Vec3 cross = rightOf(ray);
        Vec3 prev = floor.add(ray.scale(.34));
        for (int i = 0; i < stones && g.quads.size() < g.limit; i++) {
            double u = (i + 1.0) / (stones + .45);
            double sign = i % 2 == 0 ? -1 : 1;
            Vec3 center = floor.add(ray.scale(distance * u));
            Vec3 next = center.add(cross.scale(sign * width * .12));
            double extend = .13 + .87 * easeOut((time - 2 * u) / 2.8);
            glow(prev,next,.092 * width,.8);
            Vec3 branch = center.add(cross.scale(sign * width * .48));
            glow(next,branch,.047,.62);
            stoneSlab(g,branch,ray,cross,width*.51,height * lift * extend * (.8 + Math.sin(i*8.73)*.19),
                    .14,ink.body,ink.light,alpha);
            prev = next;
        }
        glow(prev,floor.add(ray.scale(distance)),.046,.73);
    }

    /** Tapered streams for airborne ash, vapor, incoming drain and the nautilus intake.
     *  They coil between fixed radii; the inset is measured in world units, not degrees. */
    private void spiral(double outer, double height, double opacity) {
        double rate = ink == TIDE ? -.138 : .073;
        for (int i = 0; i < 3 && g.quads.size() < g.limit; i++) {
            double start = t * rate + TAU * i / 3;
            Vec3 l = null, r = null;
            for (int j = 0; j <= 15; j++) {
                double u = j / 15.0, theta = start + u * Math.PI * 1.35;
                double h = height * (.09 + u * u * .68 + .12 * Math.sin(theta * 2));
                double w = outer * .078 * Math.sin(u * Math.PI);
                double orbit = outer * (.17 + u * .81);
                Vec3 nl = radial(theta,orbit-w,Math.max(.045,h));
                Vec3 nr = radial(theta,orbit+w,Math.max(.045,h)+w*1.28);
                if (l != null) {
                    int edge = tint(ink.light,opacity * .55), wash = tint(ink.body,opacity*.08);
                    g.surfaceGradient(l,nl,nr,r,edge,edge,wash,wash,3);
                    g.line(l,nl,.027,tint(ink.edge,opacity * .68));
                }
                l = nl; r = nr;
            }
        }
    }

    /** Short-lived radial ripples always begin inside the adjudicated hit radius. */
    private void stomp(double size, int count, double height) {
        for (int i = 0; i < count; i++) {
            double phi = i * TAU/count;
            Vec3 ray = dir(phi);
            double d = size*(.50 + easeOut(t/5) * .34);
            Vec3 stone = floor.add(ray.scale(d));
            stoneSlab(g,stone,ray,rightOf(ray),size*.13,height*lift*(1+.26*Math.cos(phi * 3)),.22,
                    ink.body,ink.light,alpha*.85);
            glow(stone,floor.add(ray.scale(size*.26)),.044,.63);
        }
        shockRing(g,floor.add(0,.04,0),size * (.64 + .34 * easeOut(t/4)),.13,
                ink.edge,ink.light,alpha * .67,22);
    }

    /** Fetch the same distance gate used for the bonus hit, including reloaded professions. */
    private double cutoff(String hero, String skill, String type) {
        for (var raw : array(ClientRoster.skill(hero,skill),"effects")) {
            var gate=obj(raw.getAsJsonObject(),"condition");
            if (type.equals(str(gate,"type","")) && str(gate,"subject","target").equals("target"))
                return Math.clamp(num(gate,"value",0),0,length);
        }
        return 0;
    }

    private void vindicator(String skill) {
        switch (skill) {
            case "q" -> {
                double bite = easeOut(t/4);
                double a = halfAngle * (1 - bite * 2);
                Vec3 d = dir(a);
                double sweet = cutoff("vindicator","q","distance_at_least");
                if (sweet > 0 && sweet < length) {
                    // The blood-red blade band and its gold inner bevel mark the healing zone.
                    for (int i=0; i<16; ++i) {
                        Vec3 l=dir((i-8)*halfAngle/8), r=dir((i-7)*halfAngle/8);
                        double proximity=unit(1 - Math.abs((i-7.5)*halfAngle/8-a));
                        int rim=tint(ink.light,alpha*(.23+.38*proximity));
                        int base=tint(0x7A1434,alpha*.17);
                        g.surfaceGradient(floor.add(l.scale(sweet)),floor.add(r.scale(sweet)),
                                floor.add(r.scale(length)),floor.add(l.scale(length)),base,base,rim,rim,2);
                    }
                    shockArc(g,p(0,.035,0),f,s,sweet,halfAngle,.089,0xFFCF8A,ink.light,alpha*.88,16);
                }
                // Grounded crimson-steel slash impact debris along outer blade arc (NO floating spare axe!)
                for (int i = -1; i <= 1; i++) {
                    Vec3 ray = dir(a + i * 0.25);
                    stoneSlab(g, floor.add(ray.scale(length * 0.78)), ray, rightOf(ray), 0.28, 0.42 * (1 - 0.3 * t),
                            0.18, ink.shadow, ink.light, alpha * 0.86);
                }
                slashRibbon(g,p(0,.86,0),f,s,length*.9,.44,-halfAngle,-a + .12,.18,
                        ink.light,ink.edge,alpha*.94,20);
                shockArc(g,p(0,.07,0),f,s,length*.98,halfAngle,.26,ink.edge,ink.light,alpha*.78,18);
            }
            case "w" -> {
                fracture(f,length,halfWidth,1.15,9,t);
                shockArc(g,p(0,.12,0),f,s,length*.72,.45,.22,ink.light,ink.edge,alpha*.82,16);
            }
            case "e" -> {
                // Outward-facing forged crests, with a central spine and flared red pennants.
                for (int i = 0; i < 4; i++) {
                    Vec3 outward = dir(i * TAU/4 + .78);
                    Vec3 side = rightOf(outward);
                    Vec3 emblem = floor.add(outward.scale(radius * .68)).add(0,.41+.23*lift,0);
                    fistBox(g,emblem,outward,side,UP,.08,.47,.34,ink.shadow,ink.body,ink.edge,alpha);
                    Vec3 peg = emblem.add(0,.46,0);
                    shaft(g,emblem.add(0,-.43,0),peg,.12,.055,ink.shadow,ink.edge,alpha);
                    Vec3 seam = peg.add(outward.scale(.07));
                    for (int k = -1; k <= 1; k+=2) {
                        Vec3 wing = seam.add(side.scale(k*.8)).add(0,.19,0);
                        Vec3 pleat = outward.scale(.35+.06*Math.sin(t*.44+i));
                        Vec3 tip = wing.add(pleat).add(0,-.37,0);
                        Vec3 base = seam.add(pleat).add(0,-.61,0);
                        g.surfaceGradient(seam,wing,tip,base,tint(0x831B32,alpha),tint(0xB53141,alpha),
                                tint(0xE65A49,alpha),tint(0xAC2A34,alpha),0);
                        glow(seam,wing,.05,.92);
                        g.line(tip,base,.035,tint(ink.edge,alpha*.81));
                    }
                }
                shockRing(g,p(0,.17,0),radius*(.63+.36*easeOut(t/4)),.21,ink.edge,ink.light,alpha*.74,24);
            }
            case "r" -> {
                for (int sign = -1; sign <= 1; sign+=2)
                    fracture(dir(sign*halfAngle*.65),length,.84,.82,6,t);
                shockArc(g,floor,f,s,length*.98,halfAngle,.42,ink.edge,ink.light,alpha*.84,22);
            }
        }
    }

    private void husk(String skill) {
        switch (skill) {
            case "q" -> {
                // Desiccated finger bones hooked back toward the caster by woven strips.
                for (int i = -2; i <= 2; i++) {
                    Vec3 ray = dir(i * halfAngle * .43);
                    Vec3 claw = floor.add(ray.scale(length*(.87 - .43 * ease(t/8)))).add(0,.67+.27*lift,0);
                    Vec3 base = floor.add(ray.scale(.6)).add(0,.81,0);
                    Vec3 elbow = base.lerp(claw,.55).add(0,.15 * Math.sin(i*.82 + t*.47),0);
                    shaft(g,base,elbow,.075,.11,ink.shadow,ink.body,alpha);
                    shaft(g,elbow,claw,.11,.05,ink.body,ink.edge,alpha);
                    shaft(g,claw,claw.subtract(ray.scale(.21)).add(0,-.36,0),.134,0,ink.body,ink.edge,alpha);
                    glow(elbow,claw,.047,.79);
                }
                shockArc(g,p(0,.27,0),f,s,length*.95,halfAngle,.19,ink.edge,ink.light,alpha*.59,16);
            }
            case "w" -> {
                // Husk W (#18a): Realistic funneling desert quicksand pit + swirling translucent ochre wind-sheets & blowing sand grains!
                double active = Math.max(1,num(area,"duration",1)-num(area,"delay",0));
                double last = Math.floor((active-1)/interval)*interval;
                double cycle = t - Math.min(last,Math.floor(t/interval)*interval);
                boolean repeats = !residue && t < last;
                double sink = easeOut(cycle/6) - (repeats ? ease((cycle/interval - .45)/.55) : 0);
                SculptedVfxProps.capDisc(g, floor, 18, 0.022, radius * 0.96, t * 0.08, 0x5E4018, 0xCA9A46, alpha * 0.62, 0);
                // 4 spiraling wind-swept sand-drift sheets pulling inward toward the desert sinkhole
                for (int arm = 0; arm < 4; arm++) {
                    double baseAng = arm * Math.PI * 0.5 - t * 0.16;
                    Vec3 prev = null;
                    for (int k = 0; k <= 7; k++) {
                        double frac = k / 7.0;
                        double ang = baseAng + frac * 2.2;
                        double rr = radius * (0.98 - 0.72 * frac - 0.12 * sink);
                        Vec3 cur = floor.add(Math.cos(ang) * rr, 0.08 + 0.24 * (1 - frac), Math.sin(ang) * rr);
                        if (prev != null) {
                            g.surfaceGradient(prev, cur, cur.add(0, 0.28, 0), prev.add(0, 0.28, 0),
                                    tint(0xC69240, alpha * 0.68), tint(0xECC274, alpha * 0.68),
                                    tint(0xFFF0C6, 0.0), tint(0xFFF0C6, 0.0), 2);
                        }
                        prev = cur;
                    }
                }
                for (int i = 0; i < 6; i++) {
                    double ang = i * TAU / 6.0 - t * 0.22;
                    double rr = radius * (0.35 + 0.55 * ((i * 5) % 6) / 5.0);
                    Vec3 gp = floor.add(Math.cos(ang) * rr, 0.18 + 0.28 * Math.sin(t * 0.35 + i), Math.sin(ang) * rr);
                    Vec3 tan = new Vec3(-Math.sin(ang), 0.08, Math.cos(ang));
                    g.line(gp, gp.add(tan.scale(0.65)), 0.048, tint(0xF2D492, alpha * 0.80));
                }
                // Authentic inward collapse telegraph ring ONLY during active repeat pulses (no phantom 4th pulse!)
                if (repeats && cycle > 6) {
                    double focus = ease((cycle - 6) / Math.max(1, interval - 6));
                    for (int i = 0; i < 4; i++) {
                        Vec3 d = dir(i * TAU / 4.0);
                        shockArc(g, p(0, .08, 0), d, rightOf(d), radius * (.96 - .62 * focus),
                                .73, .082, ink.edge, ink.light, alpha * focus, 8);
                    }
                }
            }
            case "e" -> {
                // Husk E (#18a): Blinding desert wind-gust wall whipping fine golden sand & swirling sandstone grit outward!
                for (int i = 0; i < 8; i++) {
                    double ang = i * TAU / 8.0 + t * 0.18;
                    double k = unit(t / 7.0);
                    Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    Vec3 tan = rightOf(d);
                    Vec3 p0 = floor.add(d.scale(radius * (0.28 + 0.62 * k))).add(0, 0.16 + 0.28 * (i % 3), 0);
                    Vec3 p1 = p0.add(tan.scale(0.95)).add(d.scale(0.32)).add(0, 0.24, 0);
                    g.surfaceGradient(p0, p1, p1.add(0, 0.38, 0), p0.add(0, 0.38, 0),
                            tint(0xC99644, alpha * 0.64), tint(0xF0CA7E, alpha * 0.64),
                            tint(0xFFF4D4, 0.0), tint(0xFFF4D4, 0.0), 2);
                    g.line(p0, p1, 0.045, tint(0xFFF0BE, alpha * 0.84));
                    if (i % 2 == 0) {
                        stoneBoulder(g, p0.add(0, 0.10, 0), 0.16, t * 0.4 + i, alpha * 0.90);
                    }
                }
                SculptedVfxProps.capDisc(g, floor, 14, 0.03, radius * 0.88 * lift, t * 0.10, 0x8A5C22, 0xE6B860, alpha * 0.48, 0);
            }
            case "r" -> {
                // Husk R (#18a): Realistic howling multi-layer desert sandstorm curtain with whipping wind ribbons & blowing dune grit!
                SculptedVfxProps.frustumBand(g, floor, 18, 0.05, radius, 2.35 * lift, radius * 1.06, t * 0.08,
                        0x8E5E22, 0xE8BA66, alpha * 0.30, 2);
                for (int band = 0; band < 5; band++) {
                    double baseAng = band * TAU / 5.0 + t * (0.19 + band * 0.03);
                    double bh = 0.20 + band * 0.42;
                    double br = radius * (0.48 + (band % 3) * 0.22);
                    Vec3 last = null;
                    for (int j = 0; j <= 8; j++) {
                        double frac = j / 8.0;
                        double ang = baseAng + frac * 1.85;
                        Vec3 next = floor.add(Math.cos(ang) * br, bh + 0.18 * Math.sin(t * 0.28 + j + band), Math.sin(ang) * br);
                        if (last != null) {
                            double fade = Math.sin(frac * Math.PI);
                            g.surfaceGradient(last, next, next.add(0, 0.42 * lift, 0), last.add(0, 0.42 * lift, 0),
                                    tint(0xC28E3E, alpha * 0.62 * fade), tint(0xEED08E, alpha * 0.62 * fade),
                                    tint(0xFFF4CE, 0.0), tint(0xFFF4CE, 0.0), 2);
                        }
                        last = next;
                    }
                }
                for (int gIdx = 0; gIdx < 10; gIdx++) {
                    double ang = t * 0.30 + gIdx * TAU / 10.0;
                    double rr = radius * (0.30 + 0.65 * ((gIdx * 7) % 10) / 9.0);
                    double y = 0.22 + ((t * 0.08 + gIdx * 0.13) % 1.0) * 2.1 * lift;
                    Vec3 gp = floor.add(Math.cos(ang) * rr, y, Math.sin(ang) * rr);
                    Vec3 tan = new Vec3(-Math.sin(ang), 0.10, Math.cos(ang));
                    g.line(gp, gp.add(tan.scale(0.82)), 0.048, tint(0xF6DC9E, alpha * 0.78));
                    if (gIdx % 2 == 0) {
                        stoneBoulder(g, gp, 0.14, t * 0.5 + gIdx, alpha * 0.88);
                    }
                }
            }
        }
    }

    /** A fault splits at the actual end of the straight strip. Both the warning and
     * the full crest use the same terminal sector as PlanarGeometry.line_fan. */
    private void tuskWave(boolean warning, double rise) {
        if (!"line_fan".equals(str(area,"shape",""))) return;
        double end = num(area,"endLength",4);
        double angle = Math.toRadians(num(area,"endAngle",110))*.5;
        Vec3 apex = p(0,.038,length);
        double opacity = alpha * (warning ? .22 + .37*rise : .87);
        double crest = warning ? .08*rise : (.19+.87*lift)*(.49+.51*easeOut(t/2.1));
        double lip = Math.min(end*.21,.52);
        for (int i=0; i<16 && g.quads.size()<g.limit; ++i) {
            double a=(i-8)*angle/8, b=(i-7)*angle/8;
            Vec3 l=dir(a), r=dir(b);
            Vec3 left=apex.add(l.scale(end)), right=apex.add(r.scale(end));
            double h0=crest*(.56+.44*Math.cos((i-8)*Math.PI/16));
            double h1=crest*(.56+.44*Math.cos((i-7)*Math.PI/16));
            Vec3 topL=left.subtract(l.scale(lip)).add(0,h0,0);
            Vec3 topR=right.subtract(r.scale(lip)).add(0,h1,0);
            int root=tint(0xA02D18,opacity*.08), rim=tint(0xF45927,opacity*.52);
            g.surfaceGradient(apex,apex,topR,topL,root,root,rim,rim,2);
            if (!warning)
                g.surfaceGradient(topL,topR,right,left,tint(ink.edge,opacity),tint(ink.edge,opacity),
                        tint(ink.light,opacity*.14),tint(ink.light,opacity*.14),1);
        }
        shockArc(g,apex,f,s,end,angle,.102,ink.edge,ink.light,opacity,16);
        if (!warning) for (int i=-3; i<=3 && g.quads.size()<g.limit; ++i) {
            Vec3 d=dir(angle*i/3.6);
            Vec3 shard=apex.add(d.scale(end*(.49+.24*easeOut(t/3))));
            glow(apex,shard,.052,.81);
            stoneSlab(g,shard,d,rightOf(d),Math.min(.53,end*angle*.16),
                    crest*(1.27-.15*Math.abs(i)),.35,ink.shadow,ink.light,alpha);
        }
    }

    private static JsonObject effect(String hero,String skill,String type) {
        for (var element : array(ClientRoster.skill(hero,skill),"effects")) {
            JsonObject row=element.getAsJsonObject();
            if (type.equals(str(row,"type",""))) return row;
        }
        return new JsonObject();
    }

    /** Keep the digging motion forward and low during windup. The ivory tips
     * launch a pair of overhand slashes. No phantom victim or predicted hit decal. */
    private void skewer(boolean warning,double rise) {
        JsonObject rule = effect("hoglin","w","skewer_toss");
        double toss = Math.clamp(num(rule,"throwDistance",2.5),1.2,4.5);
        double ticks = Math.clamp(num(rule,"duration",10),4,20);
        double sweep = warning ? 0 : unit(t/ticks);
        double lower = warning ? rise : 1;
        double launch = warning ? 0 : easeOut(t/(ticks*.38));
        double reach = radius*(.46+.31*lower-.50*launch);
        double opacity = alpha*(warning ? .5+.42*rise : 1);
        for (int sign=-1;sign<=1;sign+=2) {
            Vec3 base=p(sign*.57,.69-.36*lower+.42*launch,.38);
            tusk(g,base,f,reach,.54-.39*lower+1.47*launch*lift,-sign*.18,
                    .24,ink.body,ink.edge,ink.light,opacity);
            Vec3 furrow=p(sign*.47,.055,radius*(.68+.27*lower));
            glow(p(sign*.49,.054,.71),furrow,.063,warning ? .42+.35*rise : .78);
            if (warning) continue;
            stoneSlab(g,furrow,f.scale(-1),s,.36,.77*lift,-.04,ink.body,ink.light,alpha);
            Vec3 last=null, lastEdge=null;
            for (int j=0; j<=11 && g.quads.size()<g.limit; j++) {
                double u=j/11., a=Math.max(0,sweep-(1-u)*.43);
                double arch=Math.sin(a*Math.PI);
                double x=sign*(.39+.31*arch);
                double z=radius*.86*(1-a)-toss*a;
                Vec3 tip=p(x,.37+2.38*arch,z);
                Vec3 edge=tip.add(s.scale(sign*(.03+.19*u))).add(0,.23*arch,0);
                if (last!=null && last.distanceToSqr(tip)>.00001) {
                    int warm=tint(ink.light,alpha*u*.89);
                    g.surfaceGradient(last,tip,edge,lastEdge,warm,warm,
                            tint(ink.edge,alpha*u*.67),tint(ink.edge,alpha*u*.41),2);
                    g.line(last,tip,.044*u,tint(ink.edge,alpha*u));
                }
                last=tip;
                lastEdge=edge;
            }
        }
    }

    private void hoglin(String skill) {
        switch (skill) {
            case "q" -> {
                double close = easeOut(t/4);
                for (int sign = -1; sign <= 1; sign += 2) {
                    Vec3 root = p(sign * .57,.32,.58);
                    Vec3 outward = dir(sign * (.39 - .46 * close));
                    tusk(g,root,outward,length*.67,1.21*lift,-sign*.47,.32,
                            ink.body,ink.edge,0xA46933,alpha);
                    slashRibbon(g,p(0,.5,0),f,s,length*.89,.25,sign*halfAngle,sign*(.33-.47*close),
                            sign*.23,ink.light,ink.edge,alpha,11);
                }
                shockArc(g,p(0,.14,0),f,s,length*.98,halfAngle,.21,ink.edge,ink.light,alpha*.59,19);
            }
            case "w" -> {
                // Hoglin W (#19a): Violent upward Gore-Toss — crimson-ivory twin horns + high fiery flip arc + shattered overhead boulders!
                skewer(false, 1);
                double u = easeOut(t / 5.0);
                shockRing(g, p(0, 0.14, radius * 0.55), radius * 0.95 * u, 0.24, 0xFFF2B4, 0xE63428, alpha * 0.92, 26);
                for (int b = -1; b <= 1; b++) {
                    Vec3 bp = p(b * 0.65, 0.45 + 2.35 * Math.sin(unit(t / 9.0) * Math.PI), radius * 0.72 * (1 - 0.5 * u));
                    stoneBoulder(g, bp, 0.24, t * 0.6 + b, alpha * 0.92);
                }
            }
            case "e" -> {
                // Hoglin E (#19a): Armored Crimson-Gold Battering Ram Bow-Wave & Twin Molten Hoof-Plow Ruts!
                shockArc(g, p(0, 0.48, 0.45), f, s, radius * 1.05, 0.88, 0.34, 0xFFF2B8, 0xF05E1C, alpha * 0.94, 18);
                for (int sign = -1; sign <= 1; sign += 2) {
                    Vec3 rut0 = p(sign * radius * 0.62, 0.08, -0.85), rut1 = p(sign * radius * 0.62, 0.10, 0.55);
                    g.line(rut0, rut1, 0.24, tint(0xD84818, alpha * 0.85));
                    g.line(rut0.add(0, 0.04, 0), rut1.add(0, 0.04, 0), 0.09, tint(0xFFEE96, alpha * 0.95));
                    stoneBoulder(g, p(sign * (radius * 0.78 + 0.35 * lift), 0.24 + 0.55 * lift, -0.35), 0.20, t * 0.5 + sign, alpha * 0.90);
                }
            }
            case "r" -> {
                // Hoglin R (#19a): Cataclysmic Volcanic Nether Faultquake — widening basalt monolith wall + molten lava columns strictly bounded in line_fan (<= 400 quads)!
                tuskWave(false, lift);
                fracture(f, length, halfWidth, .96, 8, t);
                double ext = easeOut(t / 4.5);
                for (int i = 0; i < 3 && g.quads.size() + 36 < g.limit; i++) {
                    double frac = 0.22 + i * 0.28;
                    if (frac > ext + 0.12) continue;
                    Vec3 gp = p(0, 0.06, length * frac);
                    pillar(g, gp, 0.38 + 0.08 * i, (1.45 + 0.45 * i) * lift, 0x261414, 0xF04A18, 0xFFF096, alpha * 0.92);
                    for (int sgn : new int[]{-1, 1}) {
                        Vec3 crag = p(sgn * (halfWidth * 0.88), 0.04, length * frac);
                        stoneSlab(g, crag, s.scale(sgn), f, 0.56, (1.35 + 0.35 * i) * lift, 0.28, 0x241618, 0xFF7226, alpha * 0.96);
                    }
                }
            }
        }
    }

    private void zoglin(String skill) {
        switch (skill) {
            case "q" -> {
                double close = easeOut(t/4);
                for (int i=-3; i<=3; i++) {
                    Vec3 ray=dir(halfAngle*i*.305);
                    Vec3 tip=floor.add(ray.scale(length * .91)).add(0,.65+.26*close,0);
                    Vec3 root=tip.subtract(ray.scale(.6)).add(0,.49 * (i%2==0?1:-1),0);
                    shaft(g,root,tip,.205,0,0x68523F,ink.edge,alpha);
                }
                slashRibbon(g,p(0,.74,0),f,s,length*.91,.41,-halfAngle,halfAngle*.95,.15,
                        ink.light,0xFFF0AB,alpha,22);
            }
            case "w" -> {
                for (int i=0; i<6; i++) {
                    Vec3 ray=dir(i*TAU/6);
                    Vec3 root=floor.add(ray.scale(radius*.66)).add(0,.105,0);
                    tusk(g,root,ray.scale(-1),.52,lift*(.79 + (i%2)*.42),.08,.15,
                            ink.body,ink.edge,ink.shadow,alpha);
                }
                // Blood is spent by the caller even on a miss. Keep the drops on its body.
                double burst = easeOut(t/7);
                for (int i=0; i<5; i++) {
                    Vec3 drop = radial(i*TAU/5,.28+.61*burst,.66+.32*Math.sin(Math.PI*burst));
                    crystal(g,drop,.075,.14,ink.light,alpha*(1-burst),0);
                }
                shockRing(g,p(0,.43,0),radius*(.60+.38*easeOut(t/4)),.29,ink.edge,ink.light,alpha*.66,26);
            }
            case "e" -> {
                stomp(radius,7,.47);
                for (int sign=-1; sign<=1; sign+=2) {
                    Vec3 root=p(sign*.72,.22,-.19);
                    tusk(g,root,f,.96,lift*1.39,-sign*.48,.26,ink.body,ink.edge,ink.shadow,alpha);
                    glow(root,p(sign * .32,.54,.67),.12,.86);
                }
            }
            case "r" -> {
                spiral(radius,1.16*lift,.86*alpha);
                for (int i=0; i<7; i++) {
                    double a=i*TAU/7;
                    Vec3 ray=dir(a);
                    Vec3 root=floor.add(ray.scale(radius*.85)).add(0,.135,0);
                    tusk(g,root,ray.scale(-1),.65,(.68 + pulse*.46)*lift,.06,.18,
                            ink.body,ink.edge,ink.shadow,alpha*.93);
                    double u = unit(.17 + .76 * pulse);
                    Vec3 drop=radial(a,radius*u,.39+.42*Math.sin(u*Math.PI));
                    crystal(g,drop,.127,.19,ink.light,alpha,0);
                    glow(drop,drop.add(ray.scale(.17)),.093,.53);
                }
            }
        }
    }

    /** The giant boot descends into the selected point; it never follows a retreating caster. */
    private void sole(double y, double scale, double opacity) {
        Vec3 base = p(0,y,.02);
        fistBox(g,base,f,s,UP,.91*scale,.54*scale,.17*scale,ink.shadow,ink.body,ink.edge,opacity);
        fistBox(g,base.add(0,.29*scale,0).subtract(f.scale(.31*scale)),f,s,UP,
                .47*scale,.50*scale,.29*scale,ink.shadow,ink.body,0x819DB4,opacity);
        for (int i = -2; i <= 2; i++) {
            Vec3 toe = base.add(s.scale(i*.205*scale)).add(f.scale((.63 - .053*i*i)*scale)).add(0,.187*scale,0);
            fistBox(g,toe,f,s,UP,.33*scale,.092*scale,.144*scale,ink.shadow,ink.body,ink.edge,opacity);
        }
        Vec3 band = base.subtract(f.scale(.31*scale)).add(0,.57*scale,0);
        fistBox(g,band,f,s,UP,.53*scale,.56*scale,.064*scale,ink.shadow,0xB48040,ink.light,opacity);
    }

    private void giant(String skill) {
        switch (skill) {
            case "q" -> {
                Vec3 strike = p(0,1.21 + .36*(1-lift),length*.65);
                giantFist(g,strike,f,s,1.04,.21,-1,ink.shadow,ink.body,ink.edge,alpha);
                for (int sign=-1; sign<=1; sign+=2) {
                    Vec3 from = p(sign*halfWidth*.26,.028,.56);
                    for (int i = 1; i <= 5; i++) {
                        Vec3 next = p(sign*halfWidth*(i%2==0 ? .69 : .83),.046,i*length/5);
                        stoneSlab(g,next,f,s,.37,.47*lift,-.27,ink.body,ink.light,alpha);
                        glow(from,next,.083,.82);
                        from = next;
                    }
                }
            }
            case "w" -> {
                for (int sign=-1; sign<=1; sign+=2) {
                    Vec3 d = s.scale(-sign);
                    Vec3 hand = p(sign*(1.57 - .55*lift),1.12,.57);
                    giantFist(g,hand,d,rightOf(d),.86,2,1,ink.shadow,ink.body,ink.edge,alpha);
                    shockArc(g,p(0,.58,0),d,rightOf(d),radius*(.43+.56*easeOut(t/5)),1.49,
                            .26,ink.edge,ink.light,alpha*.73,17);
                }
                flare(p(0,1,.6),1.16,1);
            }
            case "e" -> {
                sole(.16 + .43*(1-lift),1.23,alpha);
                stomp(radius,9,.73);
            }
            case "r" -> {
                for (int i=-2; i<=2; i++) {
                    Vec3 d = dir(halfAngle * i * .44);
                    fracture(d,length,.91,1.62 - Math.abs(i)*.24,7,t);
                    Vec3 slab = floor.add(d.scale(length*.83));
                    stoneSlab(g,slab,d,rightOf(d),1.25,lift*(2.18 - Math.abs(i)*.39),.18,
                            0x385664,ink.edge,alpha);
                }
                shockArc(g,p(0,.17,0),f,s,length*.98,halfAngle,.33,ink.edge,ink.light,alpha*.64,22);
            }
        }
    }

    private void vial(Vec3 c, double opacity) {
        Vec3 neck = c.add(0,.25,0);
        shaft(g,c.add(0,-.23,0),c,.14,.28,0x135A59,0x39CC79,opacity);
        shaft(g,c,neck,.28,.09,ink.body,ink.edge,opacity);
        shaft(g,neck,neck.add(0,.14,0),.094,.12,0x956C3A,ink.light,opacity);
        crystal(g,c,.35,.34,ink.edge,opacity*.32,1);
    }

    private void villager(String skill) {
        switch (skill) {
            case "q" -> {
                energyLane(g,floor,f,s,length,halfWidth*.86,.51,ink.shadow,ink.body,ink.light,alpha*.68);
                for (int i=1; i<=4; i++) {
                    Vec3 stamp = p(0,.70 + lift*.23,length*(i-.25)/4);
                    contract(g,stamp,f,.24 + .36 * Math.sin(t*.21 + i),1.19,alpha);
                    goldCoin(g,stamp.add(0,.16,0),.21,t*.22 + i,alpha);
                }
            }
            case "w" -> {
                vial(p(0,.33+.19*(1-lift),0),alpha);
                for (int i=0; i<6; i++) {
                    double a = i * TAU/6;
                    Vec3 root = radial(a,radius*.64,.14);
                    Vec3 flower = root.add(0,.76 * lift,0);
                    shaft(g,root,flower,.069,.024,ink.shadow,ink.body,alpha);
                    Vec3 leaf = root.lerp(flower,.43);
                    shaft(g,leaf,leaf.add(dir(a).scale(.39)).add(0,.23,0),.11,.012,ink.body,ink.edge,alpha);
                    crystal(g,flower,.109,.18,ink.edge,alpha,0);
                    glow(flower,flower.add(0,.34,0),.04,.65);
                }
                shockRing(g,floor,radius*(.49 + .49*easeOut(t/4)),.15,ink.edge,ink.body,alpha*.68,22);
            }
            case "e" -> {
                // A fan of ledger covers slams shut toward the advancing cone edge.
                for (int i=-2; i<=2; i++) {
                    Vec3 d=dir(i*halfAngle*.38), edge=rightOf(d);
                    Vec3 center=floor.add(d.scale(length*(.34+.48*easeOut(t/3)))).add(0,.79,0);
                    for (int sign=-1; sign<=1; sign+=2) {
                        Vec3 leaf = edge.scale(sign*.49).add(d.scale((1-lift)*.48)).normalize();
                        Vec3 spine = center.add(leaf.scale(.23));
                        fistBox(g,spine,leaf.cross(UP),leaf,UP,.043,.23,.37,ink.shadow,ink.body,ink.light,alpha);
                        glow(spine.add(0,-.33,0),spine.add(0,.33,0),.037,.74);
                    }
                    crystal(g,center.add(d.scale(.12)),.17,.23,ink.edge,alpha,0);
                }
                shockArc(g,p(0,.32,0),f,s,length*.97,halfAngle,.21,ink.light,ink.edge,alpha*.83,23);
            }
            case "r" -> {
                // The active field clock excludes the warning. Lower the emerald pan just
                // before the third pulse, then reverse the flow of the rings at payout.
                double beat = t / interval;
                boolean healing = beat >= 2;
                int rimColor = healing ? ink.edge : ink.light;
                double tilt = (2 * ease((beat - 1.65) / .35) - 1) * (.13 + .05 * pulse) * lift;
                Vec3 beam=s.scale(Math.cos(tilt)).add(UP.scale(Math.sin(tilt)));
                Vec3 cap=p(0,.29+1.13*lift,0);
                shaft(g,floor,cap,.25,.081,0x50392A,ink.light,alpha);
                shaft(g,cap.subtract(beam.scale(1.22)),cap.add(beam.scale(1.22)),.081,.081,0x73532C,ink.light,alpha);
                for (int sign=-1; sign<=1; sign+=2) {
                    Vec3 hook = cap.add(beam.scale(sign*1.1));
                    Vec3 plate = hook.add(0,-.63*lift,0);
                    for (int j=0; j<3; j++) {
                        Vec3 rim = plate.add(dir(TAU*j/3).scale(.34));
                        g.line(hook,rim,.02,tint(rimColor,alpha));
                        g.surface(plate.add(0,-.15,0),rim,plate.add(dir(TAU*(j+1)/3).scale(.34)),
                                plate.add(0,-.15,0),tint(0xDFA445,alpha),0);
                    }
                    if (sign > 0) goldCoin(g,plate.add(0,.16,0),.186,t*.17,alpha);
                    else emerald(plate.add(0,.16,0),.16,.38);
                }
                if (healing) emerald(cap.add(0,.22,0),.29 + .095*pulse,.77);
                else goldCoin(g,cap.add(0,.22,0),.27 + .08*pulse,t*.17,alpha);
                for (int i=0; i<5; i++) {
                    Vec3 d = dir(i*TAU/5 + .17);
                    Vec3 seal = floor.add(d.scale(radius*.83)).add(0,.2 + .4*pulse,0);
                    contract(g,seal,d,.35,1,alpha);
                    glow(floor,seal,.042,.36 + .31*pulse);
                }
                double ring = healing ? .96 - .48*pulse : .48 + .48*pulse;
                shockRing(g,p(0,.044,0),radius*ring,.14,rimColor,healing ? ink.body : 0xCA762D,alpha*.66,26);
            }
        }
    }

    /** A charging animal is stopped by terrain. Project its visible feet onto the server
     * path and mark only that part; don't predict through a wall or follow it after expiry. */
    private void gallop(boolean desert, Entity actor, float partial) {
        double along = actor == null || residue ? 0 : Math.clamp(actor.getPosition(partial).subtract(floor).dot(f),0,length);
        if (residue || actor == null) {
            // The renderer freezes a visible landing at FIELD_END. No repeated samples
            // of the horse or camel here, even if its rider has already turned away.
            if (desert) {
                for (int sign=-1;sign<=1;sign+=2) {
                    Vec3 base=p(sign*.32,.06,sign*.08);
                    for (int toe=-1;toe<=1;toe+=2)
                        fistBox(g,base.add(s.scale(toe*.086)),f,s,UP,.19,.073,.04,
                                SAND.shadow,SAND.body,SAND.edge,alpha*.8);
                    stoneSlab(g,base.subtract(f.scale(.17)),f,s,.26,.38*lift,-.15,
                            SAND.body,SAND.edge,alpha);
                }
            } else shoe(g,p(0,.12,0),f,.85,ink.body,ink.light,alpha);
            flare(p(0,.13,.12),.58,.47);
            return;
        }
        double h = Math.sin(t*.82)*.08;
        if (desert) {
            for (int sign=-1; sign<=1; sign+=2)
                bell(g,p(sign*halfWidth*.73,.81+h,along),f,.78,t,alpha);
        } else {
            Vec3 brow=p(0,.92+h,along);
            shaft(g,brow,brow.add(f.scale(.61)).add(0,.42,0),.19,.01,ink.body,ink.edge,alpha);
            // A split wake fans out only over the distance already covered.
            for (int sign=-1; sign<=1; sign+=2) {
                double trail = Math.min(along, 3.1);
                Vec3 point = p(sign*halfWidth*.35,.47,along);
                Vec3 tip = p(sign*halfWidth*.94,.16,along-trail);
                glow(point,tip,.081,.48*unit(trail/1.5));
            }
        }
        for (int sign=-1; sign<=1; sign+=2) {
            Vec3 last=p(sign*halfWidth*.62,.63+h,along);
            for (int j=1; j<=7; j++) {
                double u=j/7.0;
                Vec3 next=p(sign*halfWidth*(.64+.14*Math.sin(t*.6-j*.81)),.69*(1-u)+.07,
                        along - Math.min(2.36,along)*u);
                if (desert) {
                    g.surfaceGradient(last,next,next.add(0,.17,0),last.add(0,.17,0),
                            tint(ink.body,alpha*(1-u)),tint(ink.body,alpha*(1-u)),0,0,0);
                } else if (j%2==0) shaft(g,last,next,.078,.062,ink.shadow,ink.edge,alpha);
                glow(last,next,.048,1.05-u);
                last=next;
            }
        }
        for (int i=0; i<5; i++) {
            double depth=along-i*.71;
            if (depth < .36) break;
            Vec3 print=p(i%2==0 ? -.29 : .29,.029,depth);
            if (desert) stoneSlab(g,print,f,s,.21,.2,-.18,SAND.body,SAND.edge,alpha*(1-i*.16));
            else g.arcRing(print,UP,.16,.04,0,4.72,tint(ink.light,alpha*(1-i*.16)),8,0);
        }
    }

    /** Two embroidered slings sweep inward and lift to the saddle. Keep the center
     * open so the rider and their protection remain readable after this short cast. */
    private void raisePalanquin() {
        double range=Math.clamp(num(effect("camel_husk","w","caravan_mount"),"radius",4.5),1.5,10);
        double pull=easeOut(t/4.5);
        for (int sign=-1; sign<=1; sign+=2) {
            Vec3 last=null, hem=null;
            for (int j=0; j<=10 && g.quads.size()<g.limit; ++j) {
                double u=j/10.;
                double gather=easeOut((t+1.6*u)/5);
                double billow=Math.sin(u*Math.PI);
                Vec3 front=p(sign*(.53+(range-.53)*(1-gather)),.09+1.31*gather+.32*billow,1.38*u-.69);
                Vec3 back=front.add(s.scale(.33*sign)).add(0,-.18-.17*billow,0);
                if (last!=null) {
                    int seam=tint(ink.edge,alpha*.91), shade=tint(j%3==0?ink.shadow:ink.body,alpha*.81);
                    g.surfaceGradient(last,front,back,hem,seam,seam,shade,shade,0);
                    g.line(hem,back,.027,tint(ink.light,alpha*.9));
                    if (j%3==0) glow(front,back,.024,.78);
                }
                last=front;
                hem=back;
            }
            Vec3 handle=p(sign*(.69+(range-.69)*(1-pull)),.28+1.17*pull,-.58);
            bell(g,handle,f,.83,t,alpha);
            for (int j=0; j<4; j++) {
                double u=unit((t-j*.31)/5.3);
                Vec3 seed=p(sign*(range*(1-u)+.63*u),.15+1.36*u+.38*Math.sin(Math.PI*u),j*.27-.38);
                crystal(g,seed,.063,.118,j%2==0?ink.light:ink.edge,alpha,0);
            }
        }
    }

    private void camel(String skill) {
        switch (skill) {
            case "w" -> raisePalanquin();
            case "e" -> {
                for (int sign=-1; sign<=1; sign+=2) {
                    Vec3 d = dir(sign*halfAngle*.46);
                    Vec3 heel = floor.add(d.scale(length*(.42+.39*easeOut(t/4)))).add(0,.32+.41*lift,0);
                    Vec3 right=rightOf(d);
                    for (int toe=-1; toe<=1; toe+=2)
                        fistBox(g,heel.add(right.scale(toe*.154)),d,right,UP,.35,.141,.21,
                                0x4B3023,SAND.body,ink.edge,alpha);
                    glow(heel,heel.subtract(d.scale(1.44)).add(0,-.3,0),.104,.65);
                }
                double snare = cutoff("camel_husk","e","distance_at_most");
                if (snare > 0 && snare < length)
                    shockArc(g,p(0,.045,0),f,s,snare,halfAngle,.11,ink.edge,ink.body,alpha*.86,20);
                shockArc(g,p(0,.22,0),f,s,length*.98,halfAngle,.38,SAND.edge,SAND.light,alpha*.73,22);
            }
            case "r" -> {
                stomp(radius,8,.57);
                bell(g,p(0,.75+.59*(1-lift),0),f,2.05,t,alpha);
                for (int i=0; i<6; i++) {
                    Vec3 d=dir(i*TAU/6);
                    Vec3 edge=rightOf(d).scale(.36);
                    Vec3 sail=floor.add(d.scale(radius*.74)).add(0,.09,0);
                    Vec3 tip=sail.add(d.scale(.47)).add(0,1.41*lift,0);
                    g.surfaceGradient(sail.subtract(edge),sail.add(edge),tip,tip,
                            tint(SAND.body,.74*alpha),tint(SAND.light,.64*alpha),0,0,3);
                    shaft(g,sail,tip,.125,0,ink.body,ink.edge,.77*alpha);
                    glow(sail,tip,.065,.73);
                }
            }
        }
    }

    private void horse(String skill) {
        switch (skill) {
            case "q" -> {
                shoe(g,p(0,.19,0),f,2.08,ink.shadow,ink.light,alpha);
                for (int i=0; i<10; i++) {
                    double angle=i * TAU/10;
                    Vec3 root=radial(angle,radius*.75,.14);
                    Vec3 tip=root.add(dir(angle).scale(.29)).add(0,(.56+.37*Math.sin(i*5.12))*lift,0);
                    shaft(g,root,tip,.18,.009,ink.body,ink.light,alpha);
                    glow(root,tip,.11,.62);
                }
                shockRing(g,floor,radius*.98,.17,ink.edge,ink.light,.53*alpha,22);
            }
            case "e" -> {
                for (int sign=-1; sign<=1; sign+=2) {
                    for (int i=0; i<4; i++) {
                        Vec3 root=p(sign*.47,.54+i*.17,.42-i*.12);
                        Vec3 tip=p(sign*(.81+.43*lift),.75+i*.23,-.71-i*.28);
                        shaft(g,root,tip,.13,0,ink.body,ink.edge,alpha);
                        glow(root,tip,.061,.78);
                    }
                    shoe(g,p(sign*.5,.11,.17),f,.48,ink.shadow,ink.light,alpha);
                }
            }
            case "r" -> {
                for (int sign=-1; sign<=1; sign+=2) {
                    double stride = Math.sin(t * .48 + sign*1.6);
                    Vec3 head=p(sign*radius*.55,.86+.16*stride,.39*stride);
                    horseSkull(g,head,f,alpha);
                    Vec3 last=head;
                    for (int j=1;j<=6;j++) {
                        double u=j/6.0;
                        Vec3 next=head.subtract(f.scale(1.38*u)).add(0,-u*u*.65,0);
                        Vec3 swept=next.add(s.scale(.29*sign)).add(0,.23,0);
                        shaft(g,last,next,.13*(1-u),.085*(1-u),ink.body,ink.edge,alpha);
                        glow(last,swept,.071,.95-u*.7);
                        last=next;
                    }
                    shoe(g,p(sign*radius*.64,.13,-.54*stride),f,.49,ink.body,ink.edge,alpha*.72);
                }
                // Fear reaches pursuers behind the mount as well as targets ahead of it.
                for (int i=0; i<10; ++i) {
                    double angle=TAU*i/10;
                    Vec3 ray=dir(angle);
                    Vec3 root=radial(angle,radius*(.38+.48*easeOut(t/3)),.03);
                    Vec3 tip=root.add(ray.scale(radius*.09)).add(0,(.52+.18*(i%3))*lift,0);
                    shaft(g,root,tip,.134,.003,ink.shadow,ink.light,alpha);
                    glow(root,tip,.063,.75);
                }
                shockRing(g,p(0,.14,0),radius*.97,.18,ink.edge,ink.light,alpha*.69,30);
            }
        }
    }

    private void nautilus(String skill) {
        switch (skill) {
            case "w" -> {
                clam(g,floor,f,lift,t,alpha);
                for (int i=0;i<6;i++) {
                    double phi=TAU*i/6;
                    Vec3 c=radial(phi,radius*.78,.07);
                    Vec3 stem=c.add(0,(.39+.32*pulse)*lift,0);
                    shaft(g,c,stem,.088,.06,0xBB5459,0xFFB59D,alpha);
                    for (int sign=-1;sign<=1;sign+=2) {
                        Vec3 tip=stem.add(dir(phi+sign*.59).scale(.3)).add(0,.21,0);
                        shaft(g,c.lerp(stem,.53),tip,.064,.025,0xB75968,0xFFC8AD,alpha);
                    }
                    crystal(g,stem.add(0,.14+.23*(1-pulse),0),.084,.115,ink.edge,alpha,0);
                }
                shockRing(g,floor,radius*(.94-.61*pulse),.11,ink.edge,ink.light,alpha*.54,22);
            }
            case "e" -> {
                // An arcing fan rather than a straight wave billboard: each longitudinal
                // rib is sampled at the true half-angle, including its curved foam crest.
                double crest=length*(.51+.43*easeOut(t/4));
                for (int i=0; i<18; i++) {
                    double a0=halfAngle*(i/9.0-1), a1=a0+halfAngle/9;
                    double h0=(.65+.59*Math.sin(i*Math.PI/18))*lift;
                    double h1=(.65+.59*Math.sin((i+1)*Math.PI/18))*lift;
                    Vec3 l=radial(a0,crest*.45,.053), r=radial(a1,crest*.45,.053);
                    Vec3 nl=radial(a0,crest-.29,h0), nr=radial(a1,crest-.29,h1);
                    Vec3 lipL=radial(a0,crest,h0*.69), lipR=radial(a1,crest,h1*.69);
                    g.surfaceGradient(l,r,nr,nl,tint(ink.shadow,.17*alpha),tint(ink.shadow,.17*alpha),
                            tint(ink.body,.74*alpha),tint(ink.body,.74*alpha),0);
                    g.surface(nl,nr,lipR,lipL,tint(ink.light,.48*alpha),1);
                    g.line(nl,nr,.046,tint(ink.edge,.88*alpha));
                    if (i%3==0) crystal(g,lipL.add(0,.1,0),.075,.14,ink.edge,alpha,0);
                }
            }
            case "r" -> {
                spiral(radius,.83*lift,alpha);
                double sink=easeOut(t/7);
                for (int i=0; i<8; i++) {
                    double angle=TAU*i/8-t*.12;
                    Vec3 d=dir(angle);
                    Vec3 fin=radial(angle,radius*(.78-.45*sink),.08);
                    Vec3 hinge=fin.add(d.scale(.55));
                    Vec3 spine=fin.add(rightOf(d).scale(.41)).add(0,.91*lift,0);
                    g.surface(fin,hinge,spine,spine,tint(i%2==0?0xEE9F88:0xE9E5CC,alpha),0);
                    shaft(g,hinge,spine,.088,.01,ink.body,ink.edge,alpha);
                    glow(fin,spine,.043,.82);
                }
                Vec3 center=p(0,.42+.39*(1-sink),0);
                crystal(g,center,.51,.46,ink.shadow,alpha,0);
                g.ring(center,UP,.48,.052,tint(ink.light,alpha),19);
            }
        }
    }
}
