package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientRegions;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/** Bee-R-caliber world-scale procedural 3D VFX for Roster Page 2 (Enderman through Panda). */
final class Page2HeroVisuals {
    private Page2HeroVisuals() {}

    static boolean handles(String hero) {
        return switch (hero) {
            case "enderman", "ghast", "guardian", "iron_golem",
                 "killer_rabbit", "magma_cube", "mutant_zombie", "panda" -> true;
            default -> false;
        };
    }

    // These footprints change over time or have distinct start/finish radii. A static
    // decal underneath them would imply that the full hit area is active throughout.
    static boolean ownsGround(String hero, String skill) {
        return switch (hero) {
            case "ghast" -> skill.equals("salvo") || skill.equals("feint") || skill.equals("updraft");
            case "guardian" -> skill.equals("thread") || skill.equals("prism") || skill.equals("flick");
            case "iron_golem" -> skill.equals("watch") || skill.equals("poppy");
            case "killer_rabbit" -> skill.equals("sneeze") || skill.equals("roll") || skill.equals("nap");
            case "magma_cube" -> skill.equals("splash") || skill.equals("spring") || skill.equals("vent");
            case "mutant_zombie" -> skill.equals("carrion");
            case "panda" -> skill.equals("nap") || skill.equals("roll");
            default -> false;
        };
    }

    static void residue(GpuSkillFx.Geometry g, String hero, String skill, JsonObject area, Vec3 at,
                        Vec3 heading, Entity actor, double activeAge, double tailAge, float alpha, int flags, float partial) {
        // Never advance a cancelled channel to its next strike during the visual fade.
        if (hero.equals("ghast") && skill.equals("salvo")) return;
        if (hero.equals("panda") && skill.equals("nap") && activeAge - tailAge < 30) return;
        draw(g, hero, skill, area, Wire.CUE_FIELD_END, false, at, heading, actor, activeAge,
                1, alpha, null, flags, partial);
    }

    /** Legacy simulation ticks. Clamp to the final real pulse so a fading field can't hit again visually. */
    private static double pulseAge(JsonObject area, double age) {
        double step = Math.max(1, ClientRoster.number(area, "every", 1));
        double last = Math.max(0, ClientRoster.number(area, "duration", 1) - ClientRoster.number(area, "delay", 0) - 1);
        return age - Math.floor(Math.min(age, last) / step) * step;
    }

    static void draw(GpuSkillFx.Geometry g, String hero, String skill, JsonObject area, int phase,
                     boolean warning, Vec3 at, Vec3 heading, Entity actor, double age, double progress,
                     float alpha, ClientRegions.Sample region, int flags, float partial) {
        if (!handles(hero) || alpha < 0.01 || g.quads.size() >= g.limit) return;
        Vec3 fwd = SkillShapeGeometry.footprintHeading(area, flatDir(heading));
        Vec3 side = rightOf(fwd);
        String anchor = ClientRoster.string(area, "anchor", "fixed");
        if (phase == Wire.CUE_WINDUP && region != null) return;
        // These fixed bursts resolve through the field and its residue, once only.
        if (phase == Wire.CUE_CAST && (hero.equals("killer_rabbit") && skill.equals("nap")
                || hero.equals("ghast") && skill.equals("updraft"))) return;
        if (hero.equals("guardian") && skill.equals("prism") && phase == Wire.CUE_CAST) return;
        // The cast pose follows the actor, but the flash belongs to the fixed field alone.
        if (hero.equals("guardian") && skill.equals("flick")
                && phase != Wire.CUE_FIELD_START && phase != Wire.CUE_FIELD_END) return;
        double originH = (phase == Wire.CUE_IMPACT || anchor.equals("ground") || anchor.equals("lock"))
                ? 0 : ClientRoster.number(area, "originHeight", 0);
        double floorY = region != null || phase == Wire.CUE_FIELD_END || phase == Wire.CUE_PROJECTILE ? at.y - originH
                : (actor != null && !anchor.equals("ground") && !anchor.equals("lock") && phase != Wire.CUE_IMPACT
                        ? Math.min(at.y, actor.getPosition(partial).y) : at.y - originH);
        Vec3 floor = new Vec3(at.x, floorY + 0.06, at.z);
        // The server already lifted every ricochet segment to eye height.
        if (hero.equals("guardian") && skill.equals("prism") && !warning
                && (phase == Wire.CUE_FIELD_START || phase == Wire.CUE_FIELD_END)) floor = at.add(0, -.95, 0);
        double a = Math.clamp(alpha, 0, 1);

        if (phase == Wire.CUE_IMPACT || (flags & Wire.CUE_TERMINAL) != 0) {
            drawImpact(g, hero, skill, floor, age, a);
            return;
        }
        switch (hero) {
            case "enderman" -> drawEnderman(g, skill, area, phase, warning, floor, fwd, side, actor, region, age, progress, a, partial);
            case "ghast" -> drawGhast(g, skill, area, phase, warning, floor, fwd, side, age, progress, a);
            case "guardian" -> drawGuardian(g, skill, area, warning, floor, fwd, side, actor, age, progress, a, partial);
            case "iron_golem" -> drawIronGolem(g, skill, area, warning, floor, fwd, side, age, progress, a);
            case "killer_rabbit" -> drawKillerRabbit(g, skill, area, warning, floor, fwd, side, age, progress, a);
            case "magma_cube" -> drawMagmaCube(g, skill, area, phase, warning, floor, fwd, side, age, progress, a);
            case "mutant_zombie" -> drawMutantZombie(g, skill, area, warning, floor, fwd, side, actor, age, progress, a, partial);
            case "panda" -> drawPanda(g, skill, area, warning, floor, fwd, side, age, progress, a, region, actor, partial);
        }
    }

    private static void drawEnderman(GpuSkillFx.Geometry g, String skill, JsonObject area, int phase, boolean warning,
                                     Vec3 floor, Vec3 fwd, Vec3 side, Entity actor, ClientRegions.Sample region,
                                     double age, double progress, double a, float partial) {
        int neon = 0xD038FF, pink = 0xF7B8FF, deep = 0x160724, voidInk = 0x0B0314, obsidian = 0x241438;
        switch (skill) {
            case "rift_return" -> { // Passive kill reset: violet-magenta dimensional crystal shatter burst!
                double t = Math.clamp(age / 6.0, 0.0, 1.0);
                for (int i = 0; i < 8 && g.quads.size() < g.limit; i++) {
                    double ang = i * Math.PI * 0.25 + 0.15;
                    Vec3 shard = floor.add(Math.cos(ang) * (0.35 + 1.15 * easeOut(t)),
                            0.65 + 0.75 * Math.sin(t * Math.PI), Math.sin(ang) * (0.35 + 1.15 * easeOut(t)));
                    crystal(g, shard, 0.14, 0.26, i % 2 == 0 ? pink : neon, a * (1.0 - 0.5 * t), 2);
                }
            }
            case "ambush", "frenzy_step" -> { // Q (背后瞬影 & 狂澜瞬影): Vertical dark-violet spatial rift tear + X-crossed purple-black dimensional claw slash!
                boolean fast = skill.equals("frenzy_step");
                double reveal = easeOut(unit(age / (fast ? 2.2 : 3.2)));
                double scale = (fast ? .80 : .96) * (.55 + .45 * reveal);
                Vec3 mid = floor.add(0, 1.04 + .18 * reveal, 0).add(fwd.scale(.36));
                // Vertical dark-violet spatial rift seam behind target!
                Vec3 riftBase = floor.add(0, 0.15, 0);
                Vec3 riftTop = floor.add(0, 2.55, 0);
                g.line(riftBase, riftTop, 0.22 * (1.0 - 0.35 * Math.min(1.0, age / 5.0)), tint(voidInk, a * 0.96));
                g.line(riftBase.add(0, 0.15, 0), riftTop.subtract(0, 0.15, 0), 0.075, tint(pink, a * 0.95));
                // X-crossed purple-black & neon-magenta dimensional claw slashes!
                if (warning) return;
                slashRibbon(g, mid, fwd, side, 1.85 * scale, .38, -1.28, -1.28 + 2.56 * reveal, .62, neon, pink, a, 16);
                slashRibbon(g, mid, fwd, side, 1.85 * scale, .38, 1.28, 1.28 - 2.56 * reveal, -.62, voidInk, neon, a * .95, 16);
                for (int i = 0; i < 4; i++) {
                    Vec3 shard = mid.add(side.scale((i % 2 == 0 ? 1 : -1) * (.2 + reveal)))
                            .add(0, (i < 2 ? 1 : -1) * .7 * reveal, 0);
                    crystal(g, shard, .09, .22, obsidian, a, 0);
                    g.line(shard, shard.add(0, .21, 0), .04, tint(fast ? pink : neon, a));
                }
            }
            case "borrow" -> { // W1 (虚空攫岩): Rip violet-veined obsidian shadow block from purple-cracked earth!
                double rise = warning ? .22 * progress : .22 + .78 * easeOut(unit(age / 4));
                Vec3 hand = floor.add(0, .19 + 1.12 * rise, 0).add(fwd.scale(.95 - .38 * rise));
                fistBox(g, hand, fwd, side, UP, .29, .30, .28, voidInk, obsidian, neon, a);
                crystal(g, hand, .34, .39, neon, a * .4, 2);
                for (int i = 0; i < 4; i++) {
                    double ang = i * Math.PI * 0.5 + 0.3;
                    Vec3 crack = floor.add(Math.cos(ang) * 0.95, 0.06, Math.sin(ang) * 0.95);
                    g.line(floor.add(0, 0.06, 0), crack, 0.065, tint(neon, a * 0.88));
                    bolt(g, crack, hand, 4, .22, .042, neon, pink, a * .88, age + i * 2);
                }
            }
            case "hurl" -> { // W2 (裂影飞岩): Tumbling 3D violet-veined obsidian cube projectile + void comet tail!
                if (!warning && !ProjectilePresentation.flight(phase, area, false)) return;
                Vec3 center = region != null ? region.center() : floor.add(0, 1.32, 0).add(fwd.scale(.58));
                double tumble = age * 0.65;
                Vec3 cubeFwd = fwd.scale(Math.cos(tumble)).add(UP.scale(Math.sin(tumble)));
                Vec3 cubeUp = cubeFwd.cross(side).normalize();
                fistBox(g, center, cubeFwd, side, cubeUp, .34, .34, .34, voidInk, obsidian, neon, a);
                crystal(g, center, .45, .48, neon, a * .52, 2);
                if (!warning) spear(g, center.subtract(fwd.scale(2.1)), center.add(fwd.scale(.45)), 1.25, voidInk, 0x7E22CE, neon, pink, a * .92);
            }
            case "afterimage", "return_image" -> { // E1 (紫雾留影) & E2 (折影归位): Jagged spatial rift tear & snap-return lightning bolt!
                Vec3 riftLow = floor.add(0, 0.12, 0);
                Vec3 riftHigh = floor.add(0, 2.65, 0);
                g.line(riftLow, riftHigh, 0.26, tint(voidInk, a * 0.95));
                bolt(g, riftLow, riftHigh, 5, 0.22, 0.065, neon, pink, a * 0.95, age * 1.4);
                if (skill.equals("return_image") && actor != null) {
                    Vec3 selfPos = actor.getPosition(partial).add(0, 1.25, 0);
                    if (selfPos.distanceToSqr(floor.add(0, 1.25, 0)) > 0.65) {
                        bolt(g, floor.add(0, 1.25, 0), selfPos, 6, 0.36, 0.085, neon, pink, a * 0.96, age * 1.8);
                    }
                }
            }
            case "court" -> {
                // R (永夜王庭): 7.0m deep dark-violet End starfield rift domain (STRICTLY ZERO harsh white/pink outer circle line!)
                // + 6 perimeter jagged obsidian monolith obelisks + drifting violet End starlight motes!
                double r = ClientRoster.number(area, "radius", 7.0);
                double scale = warning ? .15 + .4 * progress : .55 + .45 * easeOut(unit(age / 3));
                if (!warning) a *= 1 - .8 * ease(unit((age - 5) / 10));
                double curR = r * scale;
                // Organic dark-void radial rifts fading naturally toward the perimeter (NO outer ring!)
                for (int i = 0; i < 8 && g.quads.size() < g.limit; i++) {
                    double baseAng = i * (Math.PI * 0.25) + 0.18;
                    Vec3 prev = floor.add(0, 0.05, 0);
                    for (int s = 1; s <= 4; s++) {
                        double frac = s / 4.0;
                        double zig = Math.sin(i * 2.1 + s * 1.7 + age * 0.04) * 0.14 * frac;
                        Vec3 next = floor.add(Math.cos(baseAng + zig) * curR * 0.92 * frac, 0.05,
                                Math.sin(baseAng + zig) * curR * 0.92 * frac);
                        g.line(prev, next, (0.28 - 0.18 * frac), tint(voidInk, a * (0.90 - 0.45 * frac)));
                        g.line(prev.add(0, 0.015, 0), next.add(0, 0.015, 0), (0.07 - 0.04 * frac),
                                tint(0x7E22CE, a * (0.78 - 0.45 * frac)));
                        prev = next;
                    }
                }
                if (!warning) {
                    // 6 perimeter jagged obsidian monolith obelisks!
                    for (int i = 0; i < 6 && g.quads.size() < g.limit; i++) {
                        double ang = i * (Math.PI / 3.0) + 0.26;
                        Vec3 radial = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                        Vec3 tangent = new Vec3(-radial.z, 0, radial.x);
                        Vec3 p = floor.add(radial.scale(curR * .92));
                        double hMono = (i % 2 == 0 ? 2.85 : 2.15) * (.16 + .84 * easeOut(unit(age / 4)))
                                * (1 - .74 * ease(unit((age - 7) / 10)));
                        voidGate(g, p, tangent, 1.18, hMono, voidInk, 0x581C87, neon, a * .92);
                    }
                    // 12 drifting End starfield motes (emerald-mint, pale starlight silver & soft violet)
                    for (int s = 0; s < 12 && g.quads.size() < g.limit; s++) {
                        double sang = s * 0.5236 + age * (s % 2 == 0 ? 0.018 : -0.014);
                        double srad = r * (0.28 + 0.60 * ((s * 37 % 11) / 11.0));
                        double sy = 0.25 + 1.55 * (((s * 0.19) + age * 0.015) % 1.0);
                        Vec3 star = floor.add(Math.cos(sang) * srad, sy, Math.sin(sang) * srad);
                        int moteCol = (s % 3 == 0) ? 0x6EE7B7 : (s % 3 == 1 ? 0xF8FAFC : pink);
                        crystal(g, star, 0.068, 0.10, moteCol, a * 0.84, 2);
                    }
                    // Ground Centerpiece: Large Wide-Open Eye of Ender (睁眼的末影之眼, ~3.4m wide, smooth curved eyelids + round emerald iris + vertical void slit pupil!)
                    if (g.quads.size() + 96 < g.limit) {
                        double blinkOpen = easeOut(unit(age / 4.2));
                        double breathe = 0.96 + 0.04 * Math.sin(age * 0.16);
                        double halfW = 1.72 * scale;
                        double halfH = 1.04 * scale * blinkOpen * breathe;
                        Vec3 eyeFloor = floor.add(0, 0.058, 0);
                        // Align the horizontal axis of the wide-open ground Eye perpendicular to camera horizontal look so it always reads upright!
                        Vec3 toCam = g.eye.subtract(eyeFloor);
                        Vec3 eyeUpAxis = toCam.horizontalDistanceSqr() > 1e-4
                                ? new Vec3(-toCam.x, 0, -toCam.z).normalize() : fwd;
                        Vec3 eyeSideAxis = new Vec3(-eyeUpAxis.z, 0, eyeUpAxis.x);

                        // 1) Almond-shaped dark-teal End-pearl sclera bed + glowing upper/lower curved eyelids (20 smooth segments, ZERO squares!)
                        int lidSegs = 20;
                        int scleraDark = tint(0x041B17, a * 0.94);
                        int scleraRim = tint(0x0B3B33, a * 0.90);
                        Vec3 prevUp = null, prevLow = null;
                        for (int i = 0; i <= lidSegs && g.quads.size() + 6 < g.limit; i++) {
                            double u = (i / (double) lidSegs) * 2.0 - 1.0; // -1 .. +1
                            double arch = Math.sin(Math.acos(Math.clamp(u, -1.0, 1.0)));
                            double almond = Math.pow(arch, 1.15);
                            Vec3 upPt = eyeFloor.add(eyeSideAxis.scale(u * halfW)).add(eyeUpAxis.scale(almond * halfH));
                            Vec3 lowPt = eyeFloor.add(eyeSideAxis.scale(u * halfW)).subtract(eyeUpAxis.scale(almond * halfH));
                            if (prevUp != null) {
                                g.surfaceGradient(prevUp, upPt, eyeFloor, eyeFloor, scleraRim, scleraRim, scleraDark, scleraDark, 0);
                                g.surfaceGradient(eyeFloor, eyeFloor, lowPt, prevLow, scleraDark, scleraDark, scleraRim, scleraRim, 0);
                                // Sculpted obsidian-emerald & pale-gold eyelid rim curves
                                g.line(prevUp.add(0, 0.012, 0), upPt.add(0, 0.012, 0), 0.068, tint(0x10B981, a * 0.92));
                                g.line(prevUp.add(0, 0.018, 0), upPt.add(0, 0.018, 0), 0.028, tint(0xD1FAE5, a * 0.95));
                                g.line(prevLow.add(0, 0.012, 0), lowPt.add(0, 0.012, 0), 0.068, tint(0x10B981, a * 0.92));
                                g.line(prevLow.add(0, 0.018, 0), lowPt.add(0, 0.018, 0), 0.028, tint(0xA7F3D0, a * 0.90));
                            }
                            prevUp = upPt;
                            prevLow = lowPt;
                        }

                        // 2) Large smooth 24-segment circular Emerald-Jade Iris (r = 0.92m) with radial Ender fibers!
                        if (blinkOpen > 0.12) {
                            double irisR = Math.min(0.92 * scale, halfH * 0.94);
                            Vec3 irisFloor = eyeFloor.add(0, 0.010, 0);
                            int irisSegs = 24;
                            int irisOuter = tint(0x0D6E5B, a * 0.95);
                            int irisMid = tint(0x1AD99B, a * 0.96);
                            int irisInner = tint(0xA7F3D0, a * 0.98);
                            for (int i = 0; i < irisSegs && g.quads.size() + 3 < g.limit; i++) {
                                double a0 = i * (Math.TAU / irisSegs);
                                double a1 = (i + 1) * (Math.TAU / irisSegs);
                                Vec3 d0 = eyeSideAxis.scale(Math.cos(a0)).add(eyeUpAxis.scale(Math.sin(a0)));
                                Vec3 d1 = eyeSideAxis.scale(Math.cos(a1)).add(eyeUpAxis.scale(Math.sin(a1)));
                                g.surfaceGradient(irisFloor.add(d0.scale(irisR * 0.45)), irisFloor.add(d0.scale(irisR)),
                                        irisFloor.add(d1.scale(irisR)), irisFloor.add(d1.scale(irisR * 0.45)),
                                        irisMid, irisOuter, irisOuter, irisMid, 2);
                                g.surfaceGradient(irisFloor, irisFloor.add(d0.scale(irisR * 0.45)),
                                        irisFloor.add(d1.scale(irisR * 0.45)), irisFloor,
                                        irisInner, irisMid, irisMid, irisInner, 2);
                                if ((i & 1) == 0) {
                                    g.line(irisFloor.add(d0.scale(irisR * 0.30)).add(0, 0.006, 0),
                                            irisFloor.add(d0.scale(irisR * 0.92)).add(0, 0.006, 0),
                                            0.024, tint(0xECFDF5, a * 0.78));
                                }
                            }

                            // 3) Tapered Vertical Pitch-Black Void Cat-Slit Pupil + bright mint-gold pupil rim & specular catchlight!
                            Vec3 pupilFloor = irisFloor.add(0, 0.012, 0);
                            double pLen = irisR * 0.90;
                            double pWid = irisR * 0.22 * (0.85 + 0.15 * Math.sin(age * 0.22));
                            Vec3 pTop = pupilFloor.add(eyeUpAxis.scale(pLen));
                            Vec3 pBot = pupilFloor.subtract(eyeUpAxis.scale(pLen));
                            Vec3 pMidL = pupilFloor.subtract(eyeSideAxis.scale(pWid));
                            Vec3 pMidR = pupilFloor.add(eyeSideAxis.scale(pWid));
                            Vec3 pQtrUpL = pupilFloor.add(eyeUpAxis.scale(pLen * 0.5)).subtract(eyeSideAxis.scale(pWid * 0.62));
                            Vec3 pQtrUpR = pupilFloor.add(eyeUpAxis.scale(pLen * 0.5)).add(eyeSideAxis.scale(pWid * 0.62));
                            Vec3 pQtrDnL = pupilFloor.subtract(eyeUpAxis.scale(pLen * 0.5)).subtract(eyeSideAxis.scale(pWid * 0.62));
                            Vec3 pQtrDnR = pupilFloor.subtract(eyeUpAxis.scale(pLen * 0.5)).add(eyeSideAxis.scale(pWid * 0.62));
                            int voidPupil = tint(0x030408, a * 0.99);
                            g.surface(pTop, pQtrUpR, pQtrUpL, pTop, voidPupil, 0);
                            g.surface(pQtrUpL, pQtrUpR, pMidR, pMidL, voidPupil, 0);
                            g.surface(pMidL, pMidR, pQtrDnR, pQtrDnL, voidPupil, 0);
                            g.surface(pQtrDnL, pQtrDnR, pBot, pBot, voidPupil, 0);
                            // Crisp luminous pupil outline + specular eye catchlight
                            g.line(pTop, pMidR, 0.022, tint(0xFEF08A, a * 0.88));
                            g.line(pMidR, pBot, 0.022, tint(0xFEF08A, a * 0.88));
                            g.line(pBot, pMidL, 0.022, tint(0xFEF08A, a * 0.88));
                            g.line(pMidL, pTop, 0.022, tint(0xFEF08A, a * 0.88));
                            Vec3 catchlight = pupilFloor.add(eyeSideAxis.scale(irisR * 0.34)).add(eyeUpAxis.scale(irisR * 0.32)).add(0, 0.008, 0);
                            g.line(catchlight.subtract(eyeSideAxis.scale(0.06)), catchlight.add(eyeSideAxis.scale(0.06)), 0.055, tint(0xFFFFFF, a * 0.95));

                            // 4) 6 arcane eyelash rune rays radiating outside the upper & lower eyelids
                            for (int lash = -2; lash <= 2; lash++) {
                                double lu = lash * 0.36;
                                double lArch = Math.pow(Math.sin(Math.acos(Math.clamp(lu, -1.0, 1.0))), 1.15);
                                Vec3 lashRoot = eyeFloor.add(eyeSideAxis.scale(lu * halfW)).add(eyeUpAxis.scale(lArch * halfH + 0.08));
                                Vec3 lashDir = eyeUpAxis.add(eyeSideAxis.scale(lu * 0.48)).normalize();
                                g.line(lashRoot, lashRoot.add(lashDir.scale(0.32 * blinkOpen)), 0.035,
                                        tint(lash % 2 == 0 ? 0xFFE89E : 0x6EE7B7, a * 0.85));
                            }
                        }
                    }
                }
            }
        }
    }

    private static void drawGhast(GpuSkillFx.Geometry g, String skill, JsonObject area, int phase, boolean warning,
                                  Vec3 floor, Vec3 fwd, Vec3 side, double age, double progress, double a) {
        int fire = 0xFF5A1F, crimson = 0xE02438, gold = 0xFFE580, mist = 0xE6F4FF, soul = 0x6CE6FF;
        switch (skill) {
            case "tear" -> { // Crisp molten Nether fireball orb + swirling flame halo & smooth ember wake (NO spikes!)
                boolean flight = phase == Wire.CUE_PROJECTILE;
                Vec3 core = floor.add(0, flight ? -.06 : 1.35, 0).add(fwd.scale(flight ? 0 : 1.2));
                if (!flight) {
                    double r = warning ? .12 + .45 * progress : .57 * (1 - unit(age / 4));
                    if (r > .01) {
                        crystal(g, core, r, 1.28 * r, 0x781F26, a, 0);
                        crystal(g, core, 1.08 * r, 1.45 * r, gold, a * .72, 2);
                    }
                    return;
                }
                crystal(g, core, .52, .61, 0x78202A, a * .94, 0);
                crystal(g, core, .46, .46, 0xFFF7D6, a, 2);
                crystal(g, core, .68, .68, fire, a * .78, 2);
                g.ring(core, fwd, .76, .14, tint(gold, a * .88), 18);
                g.ring(core.subtract(fwd.scale(.55)), fwd, .58, .12, tint(fire, a * .72), 16);
                g.line(core.subtract(fwd.scale(2.1)), core, .22, tint(fire, a * .65));
                g.line(core.subtract(fwd.scale(1.4)), core, .09, tint(gold, a * .85));
            }
            case "feint" -> { // Reworked W (哀嚎魂阵): ground-targeted cyan-white spectral soul-fire mortar!
                double r = ClientRoster.number(area, "radius", 2.75);
                if (phase == Wire.CUE_WINDUP) {
                    crystal(g, floor.add(fwd.scale(1.1)).add(0, 1.35, 0), .32, .48, soul, a, 2);
                    return;
                }
                if (warning) {
                    double t = Math.clamp(progress, 0, 1);
                    shockRing(g, floor.add(0, .10, 0), r, .20, mist, soul, a * .9, 28);
                    shockRing(g, floor.add(0, .12, 0), r * Math.max(.1, t), .22, 0xFFFFFF, soul, a * .95, 24);
                    Vec3 orb = floor.add(0, .5 + 4.8 * (1 - t * t), 0);
                    crystal(g, orb, .42, .42, 0xFFFFFF, a, 2);
                    crystal(g, orb, .62, .62, soul, a * .75, 2);
                } else {
                    double wave = easeOut(Math.min(1, age / 5.5));
                    shockRing(g, floor.add(0, .14, 0), .6 + (r - .6) * wave, .28, mist, soul, a, 28);
                    for (int i = 0; i < 7; i++) {
                        Vec3 dir = sweep(fwd, side, i * Math.TAU / 7);
                        Vec3 p = floor.add(dir.scale(r * .8 * wave));
                        double h = .25 + (1.1 + .5 * (i % 2)) * Math.sin(wave * 2.8);
                        stoneSlab(g, p, dir, rightOf(dir), .38, .48 * h, .4, 0x23556A, soul, a);
                        crystal(g, p.add(0, h, 0), .18, h * .55, mist, a * .88, 2);
                    }
                }
            }
            case "updraft" -> {
                // The wail knocks back from the cast position. Its outward crests
                // separate from the plumes that dissolve into the ethereal form.
                double radius = ClientRoster.number(area, "radius", 3.2);
                double blast = warning ? 0 : easeOut(age / 3);
                double crest = radius * (.35 + .62 * blast);
                shockRing(g, floor, radius, warning ? .06 : .14, mist, soul, a * (warning ? .45 : .78), 28);
                for (int i = 0; i < 6 && !warning && g.quads.size() < g.limit; i++) {
                    Vec3 ray = sweep(fwd, side, i * Math.PI / 3);
                    Vec3 along = rightOf(ray);
                    double lift = .12 + .48 * Math.sin(Math.PI * blast) + .25 * (i % 2);
                    Vec3 front = floor.add(0, lift, 0);
                    Vec3 tip = front.add(ray.scale(crest));
                    shockArc(g, front, ray, along, crest, .38, .21, mist, soul, a * .88, 5);
                    for (int sign = -1; sign <= 1; sign += 2) {
                        Vec3 base = tip.subtract(ray.scale(.58)).add(along.scale(sign * .25));
                        g.line(base, tip, .06, tint(mist, a));
                    }
                    crystal(g, tip, .078, .17, soul, a, 2);
                }
                for (int i = 0; i < 4; i++) {
                    double t = unit((age + i) / 11);
                    double start = i * Math.PI / 2 + t * 2;
                    Vec3 plume = floor.add(0, .2 + 1.9 * t, 0);
                    slashRibbon(g, plume, fwd, side, 1.3 - .4 * t, .29, start, start + 1.4, .62, soul, mist, a * .74, 10);
                    crystal(g, plume.add(sweep(fwd, side, start).scale(1.1)), .11, .22, mist, a * .82, 0);
                }
            }
            case "salvo" -> { // Completely redesigned Ghast R — ZERO 3-spike needles!
                if (phase == Wire.CUE_PROJECTILE) {
                    // Flying blazing crimson-gold molten soul-fire meteor sphere + orbiting ember rings & curved flame wake!
                    Vec3 orb = floor.add(0, -.06, 0);
                    crystal(g, orb, .74, .80, 0x722032, a * .90, 0);
                    crystal(g, orb, .44, .44, 0xFFFFFF, a, 2);
                    crystal(g, orb, .68, .68, gold, a * .85, 2);
                    crystal(g, orb, .92, .92, crimson, a * .52, 2);
                    double spin = age * .42;
                    Vec3 n1 = new Vec3(Math.cos(spin), 0.55, Math.sin(spin)).normalize();
                    Vec3 n2 = new Vec3(-Math.sin(spin), 0.45, Math.cos(spin)).normalize();
                    g.ring(orb, n1, .95, .11, tint(gold, a * .92), 20);
                    g.ring(orb, n2, .82, .10, tint(fire, a * .88), 18);
                    // Smooth glowing flame tail streaming behind the meteor
                    g.line(orb.subtract(fwd.scale(2.8)), orb, .30, tint(crimson, a * .55));
                    g.line(orb.subtract(fwd.scale(2.1)), orb, .16, tint(fire, a * .82));
                    g.line(orb.subtract(fwd.scale(1.3)), orb, .07, tint(0xFFF7D6, a * .95));
                    return;
                }
                // The roar only affects nearby units at launch. The two remaining charges
                // close towards the mouth one at a time. Flight belongs to ClientObjects.
                if (warning) return;
                double r = ClientRoster.number(area, "radius", 3);
                double wave = easeOut(unit(age / 6));
                if (age < 9) {
                    double fade = a * (1 - ease(unit((age - 4) / 5)));
                    shockRing(g, floor.add(0, .14, 0), .8 + (r - .8) * wave, .24, gold, crimson, fade, 28);
                    for (int i = 0; i < 7; i++) {
                        Vec3 d = sweep(fwd, side, i * Math.TAU / 7);
                        Vec3 root = floor.add(d.scale(.65)).add(0, 1.3, 0);
                        g.line(root, root.add(d.scale((r - .65) * wave)).add(0, -.85 * wave, 0),
                                .07, tint(fire, fade * .8));
                    }
                }
                Vec3 mouth = floor.add(fwd.scale(1.22)).add(0, 1.25, 0);
                double interval = Math.max(1, ClientRoster.number(area, "every", 15));
                double flash = 1 - unit(pulseAge(area, age) / 5);
                if (flash > 0) crystal(g, mouth, .54 * flash, .65 * flash, gold, a, 2);
                for (int i = 1; i <= 2; i++) {
                    double remaining = interval * i - age;
                    if (remaining <= 0) continue;
                    double draw = ease(unit(1 - remaining / 9));
                    Vec3 wisp = floor.add(side.scale(i == 1 ? 1.48 : -1.48))
                            .add(0, 1.58 + .22 * Math.sin(age * .31 + i), 0).lerp(mouth, draw);
                    double size = .24 + .16 * draw;
                    crystal(g, wisp, size, size * 1.18, 0x842130, a, 0);
                    crystal(g, wisp, size * 1.25, size * 1.55, fire, a * .68, 2);
                    bolt(g, wisp, mouth, 4, .07, .026, crimson, gold, a * (.21 + .56 * draw), age * .36);
                }
            }
        }
    }

    // The lock-on beam's last pulse opens the eye fins and applies the root.
    static boolean finalPrismPulse(JsonObject area, double activeAge) {
        return area.has("duration") && activeAge >= SkillShapeGeometry.lastFieldPulse(area) - ClientRoster.number(area, "delay", 0);
    }

    static void focusPrisms(GpuSkillFx.Geometry g, Vec3 feet, Vec3 lens, Vec3 heading, double age, double alpha) {
        if (alpha <= .01 || g.quads.size() >= g.limit) return;
        Vec3 dir = flatDir(lens == null ? heading : lens.subtract(feet));
        Vec3 side = rightOf(dir);
        Vec3 eye = lens == null ? feet.add(0, .93, 0).add(dir.scale(.65)) : lens;
        double pulse = .5 + .5 * Math.cos(age * Math.PI / 5);
        Vec3 core = eye.add(dir.scale(.17));
        crystal(g, core, .115 + .034 * pulse, .19, 0xFFAB48, alpha, 2);
        for (int sign = -1; sign <= 1; sign += 2) {
            Vec3 away = side.scale(sign);
            Vec3 start = feet.add(away.scale(.73)).add(dir.scale(.22)).add(0, .87 + .05 * pulse, 0);
            Vec3 mid = start.add(away.scale(.22)).subtract(dir.scale(.32)).add(0, .035, 0);
            Vec3 tip = mid.subtract(dir.scale(.47)).add(away.scale(.11)).add(0, .08 * pulse, 0);
            Vec3 crest = mid.add(0, .28, 0);
            g.surface(start, mid, tip, crest, tint(0x127789, .92 * alpha), 0);
            g.surface(start, crest, tip, mid.add(0, -.19, 0), tint(0x31CEC9, .68 * alpha), 2);
            g.line(start, crest, .045, tint(0xACFFEF, alpha));
            g.line(crest, tip, .055, tint(0x53FFEE, alpha));
            g.line(start, mid, .032, tint(0xFFD793, alpha * (.60 + .38 * pulse)));
            Vec3 jaw = core.add(away.scale(.23 + .05 * pulse)).subtract(dir.scale(.085));
            g.line(jaw.add(0, .19, 0), jaw.add(away.scale(.08)), .043, tint(0xFF9B44, alpha));
            g.line(jaw.add(away.scale(.08)), jaw.add(0, -.19, 0), .043, tint(0xFFD993, alpha));
        }
    }

    private static void drawGuardian(GpuSkillFx.Geometry g, String skill, JsonObject area, boolean warning,
                                     Vec3 floor, Vec3 fwd, Vec3 side, Entity actor, double age, double progress, double a, float partial) {
        int laser = 0xFF8A2B, gold = 0xFFF3A0, cyan = 0x25D8E8, spine = 0x102830;
        switch (skill) {
            case "thread" -> { // LOL volumetric lock-on plasma laser beam from Guardian eye to target!
                Vec3 targetPt = floor.add(0, .95, 0);
                // Never reconstruct the position of a hidden caster or project beyond a close target.
                if (actor == null) return;
                Vec3 eye = actor.getPosition(partial).add(0, .95, 0);
                boolean focused = !warning && finalPrismPulse(area, age);
                if (eye.distanceToSqr(targetPt) < .04) {
                    crystal(g, eye, .24, .18, cyan, a, 2);
                    return;
                }
                if (warning) {
                    lolPlasmaLaser(g, eye, targetPt, 0.06 + 0.06 * progress, age, cyan, gold, a * 0.78, false);
                    shockRing(g, floor.add(0, .12, 0), 1.25 * (1.15 - .35 * progress), .12, gold, cyan, a * .88, 20);
                } else {
                    double strike = 1 - ease(unit(pulseAge(area, age) / 4.5));
                    lolPlasmaLaser(g, eye, targetPt, .07 + strike * (focused ? .19 : .12), age, cyan,
                            focused ? gold : laser, a * (.58 + .42 * strike), false);
                    crystal(g, targetPt, .12 + .19 * strike, .22 + .28 * strike, focused ? gold : cyan, a, 2);
                    if (focused) {
                        Vec3 v = targetPt.subtract(eye).normalize();
                        focusPrisms(g, actor.getPosition(partial), eye.add(flatDir(v).scale(.65)), fwd, age, a);
                        g.ring(eye.add(v.scale(.65)), v, .36 + .16 * strike, .075, tint(gold, a), 12);
                    }
                }
            }
            case "flick" -> {
                double radius = ClientRoster.number(area, "radius", 3.6);
                double flash = warning ? 0 : 1 - unit(age / 10);
                double charge = warning ? unit(progress) : 1;
                // Eight pairs of prism facets gather inward. Their outer tips mark the fixed
                // gameplay boundary even before the pulse, then rise and fragment in place.
                for (int i = 0; i < 16 && g.quads.size() < g.limit; i++) {
                    double angle = i * Math.PI / 8;
                    Vec3 ray = sweep(fwd, side, angle);
                    Vec3 across = sweep(side, fwd.scale(-1), angle);
                    double span = i % 2 == 0 ? .28 : .15;
                    double rise = warning ? .03 + .09 * charge : .035 + flash * (.28 + span);
                    Vec3 tip = floor.add(ray.scale(radius)).add(0, .04, 0);
                    Vec3 root = floor.add(ray.scale(radius * (warning ? .80 - .46 * charge : .25 + .63 * (1 - flash))));
                    Vec3 cap = tip.subtract(ray.scale(.32)).add(0, rise, 0);
                    Vec3 left = cap.add(across.scale(span)), right = cap.subtract(across.scale(span));
                    double opacity = a * (warning ? .32 + .37 * charge : .55 + .45 * flash);
                    g.surfaceGradient(root, left, tip, right, tint(spine, .02 * opacity), tint(cyan, .53 * opacity),
                            tint(0xB7FFF8, opacity), tint(0x238F9A, .77 * opacity), 2);
                    // The camera-facing strokes have thickness. Inset them so the surface tip
                    // remains the outermost vertex for every camera angle.
                    Vec3 inset = tip.subtract(ray.scale(.041));
                    g.line(left, inset, .034, tint(cyan, opacity));
                    g.line(inset, right, .034, tint(0xA1F7E9, opacity));
                    if (!warning) {
                        Vec3 keel = cap.subtract(ray.scale(.18)).add(0, .24 * flash, 0);
                        g.surface(left, keel, right, tip, tint(0x166575, opacity * .8), 0);
                        g.line(keel, inset, .04, tint(i % 2 == 0 ? gold : cyan, opacity));
                        if (i % 2 == 0) {
                            Vec3 shard = floor.add(ray.scale(radius * (.43 + .43 * (1 - flash))))
                                    .add(0, .15 + .67 * Math.sin(flash * Math.PI), 0);
                            crystal(g, shard, .11 * flash, .21 * flash, 0x71FCE1, opacity * flash, 2);
                        }
                    }
                }
            }
            case "scale", "prism" -> {
                // Handled exclusively by EngineV2Signatures (Guardian E 90° T-Split Bolt & R Mouse-Steerable Fusion Beam, #9a/#9b)!
            }
        }
    }

    private static void drawIronGolem(GpuSkillFx.Geometry g, String skill, JsonObject area, boolean warning,
                                      Vec3 floor, Vec3 fwd, Vec3 side, double age, double progress, double a) {
        // Cool silver-gray forged steel palette (crimson poppy preserved only on W poppy!)
        int steelBright = 0xEEF5FA, steel = 0xCBD6E0, steelMid = 0x8C9BA8, steelDark = 0x424D57, poppy = 0xFF334B;
        switch (skill) {
            case "uppercut" -> { // Iron Golem 1: GIANT FORGED DARK-STEEL UPPERCUT FIST punching up out of shattered stone (matches uppercut.png!)
                double len = ClientRoster.number(area, "length", 5.5);
                double halfW = ClientRoster.number(area, "radius", 1.0);
                double ext = warning ? .18 + .35 * progress : easeOut(Math.min(1, .28 + age / 5.0));
                if (warning) {
                    for (int s = -1; s <= 1; s += 2) {
                        Vec3 start = floor.add(side.scale(s * halfW * .9));
                        g.line(start, start.add(fwd.scale(len * progress)), .054, tint(steelBright, a * .84));
                    }
                } else {
                    // Massive forged dark-steel uppercut fist bursting skyward along the punch path!
                    double punchY = -0.35 + 1.15 * easeOut(Math.min(1, age / 4.2));
                    Vec3 fistBase = floor.add(fwd.scale(len * Math.min(0.82, 0.25 + 0.58 * ext))).add(0, punchY, 0);
                    giantFist(g, fistBase, fwd, side, 1.38, 0.22, 1.0, steelDark, steelMid, steelBright, a);
                    shockRing(g, floor.add(fwd.scale(len * Math.min(0.82, 0.25 + 0.58 * ext))).add(0, .14, 0),
                            1.55 * ext, .28, steelBright, steelMid, a * .92, 24);
                    for (int step = 1; step <= 3; step++) {
                        double frac = step / 3.4;
                        Vec3 p = floor.add(fwd.scale(len * frac * ext));
                        stoneSlab(g, p.add(side.scale((step % 2 == 0 ? 1 : -1) * halfW * .65)), fwd, side,
                                .62, .75 + .35 * frac, .28, steelDark, steel, a * .94);
                    }
                }
            }
            case "poppy" -> {
                // Seal the oath at the golem's chest. Only the authoritative bond
                // may identify the selected ally. There is no area shield pulse.
                double wave = warning ? .22 * unit(progress) : .22 + .78 * easeOut(age / 5);
                Vec3 bloom = floor.add(fwd.scale(.64)).add(0, 1.38 + .45 * wave, 0);
                Vec3 crest = bloom.add(0, -.26, 0);
                for (int s = -1; s <= 1; s += 2) {
                    Vec3 ray = sweep(fwd, side, s * (1.78 - 1.45 * wave));
                    wardWisp(g, crest, ray, .78 - .48 * wave, -1.2 * s, .55, poppy, steelBright, a * .88);
                    Vec3 brace = crest.add(side.scale(s * (.86 - .54 * wave)));
                    fistBox(g, brace, fwd, side, UP, .10, .08, .29, steelDark, steelMid, steelBright, a);
                    g.line(brace, bloom.add(0, -.57, 0), .088, tint(steel, a));
                }
                crystal(g, bloom, .12, .13, 0xFFD168, a, 2);
                for (int i = 0; i < 6; i++) {
                    double ang = i * Math.PI / 3 + wave * .4;
                    Vec3 petal = sweep(side, UP, ang).scale(.1 + .16 * wave);
                    crystal(g, bloom.add(petal), .15, .145, i % 2 == 0 ? poppy : 0xB51833, a * .95, 0);
                }
            }
            case "repair" -> { // Iron Golem 3: GIANT FORGED STEEL FIST planted upright + golden forging hammer sparks & emerald heal wave (matches repair.png!)
                double r = ClientRoster.number(area, "radius", 3.4);
                double wave = warning ? .35 * progress : easeOut(Math.min(1, age / 5.5));
                shockRing(g, floor.add(0, .12, 0), .5 + (r - .5) * wave, .36, steelBright, steelMid, a, 28);
                shockRing(g, floor.add(0, .16, 0), .4 + r * .65 * wave, .20, 0x52FF9A, steel, a * .86, 24);
                // Giant forged iron fist rising & slamming upright right beside/in front of Iron Golem!
                Vec3 fistPos = floor.add(fwd.scale(1.15)).add(0, -0.25 + 0.65 * wave, 0);
                giantFist(g, fistPos, fwd, side, 1.32, 0.08, 1.0, steelDark, steelMid, steelBright, a);
                // Golden forging sparks + emerald repair motes bursting around the fist (matching repair.png!)
                for (int i = 0; i < 8; i++) {
                    double ang = i * Math.PI / 4 + age * .18;
                    Vec3 sp = fistPos.add(Math.cos(ang) * (0.85 + 0.65 * wave), 0.55 + 0.75 * wave, Math.sin(ang) * (0.85 + 0.65 * wave));
                    g.line(fistPos.add(0, 0.85, 0), sp, 0.048, tint(i % 2 == 0 ? 0xFFD84A : 0x52FF9A, a * 0.92));
                    crystal(g, sp, .10, .14, i % 2 == 0 ? 0xFFE680 : 0x52FF9A, a * .9, 2);
                }
            }
            case "watch" -> { // Massive silver-steel clamping gauntlets wrapping & suppressing the target!
                if (warning) {
                    golemClampHands(g, floor.add(fwd.scale(.55)), fwd, side, progress * 2, a);
                    return;
                }
                double hit = 1 - ease(unit(pulseAge(area, age) / 4));
                golemClampHands(g, floor.add(0, .17 * hit, 0), fwd, side, 2.4 + 2.6 * hit, a);
                for (int i = 0; i < 6; i++) {
                    Vec3 dir = sweep(fwd, side, i * Math.PI / 3 + .21);
                    Vec3 p = floor.add(0, 1.14, 0).add(dir.scale(.54));
                    g.line(p, p.add(dir.scale(.45 + .52 * (1 - hit))).add(0, .26 + .12 * (i % 2), 0),
                            .066, tint(steelBright, a * hit));
                }
            }
        }
    }

    private static void drawKillerRabbit(GpuSkillFx.Geometry g, String skill, JsonObject area, boolean warning,
                                         Vec3 floor, Vec3 fwd, Vec3 side, double age, double progress, double a) {
        int blood = 0xB80B1A, crimson = 0xE8182C, rose = 0xFF7A88, ivory = 0xFFF2F2, spine = 0x260408;
        switch (skill) {
            case "roll" -> { // Blazing blood-crimson crescent claw leap slash + arterial blood droplets!
                double r = ClientRoster.number(area, "radius", 2.1);
                if (warning) {
                    for (int i = 0; i < 3; i++) {
                        double offset = i * Math.TAU / 3;
                        shockArc(g, floor, sweep(fwd, side, offset), sweep(side, fwd.scale(-1), offset), r,
                                .44 + .41 * progress, .095, rose, blood, a * .82, 9);
                    }
                    return;
                }
                double wave = easeOut(Math.min(1, age / 5.5));
                slashRibbon(g, floor.add(0, .55, 0), fwd, side, r * .92, .54, -1.5, 1.5, .45, crimson, blood, a, 18);
                shockRing(g, floor.add(0, .10, 0), .4 + (r - .4) * wave, .28, rose, blood, a * .95, 24);
                for (int i = 0; i < 6; i++) {
                    double ang = i * Math.PI / 3 + age * .15;
                    Vec3 drop = floor.add(Math.cos(ang) * r * .75 * wave, .35 + .6 * Math.sin(wave * Math.PI), Math.sin(ang) * r * .75 * wave);
                    crystal(g, drop, .12, .16, blood, a * .92, 0);
                }
            }
            case "nap" -> {
                // #15a Killer Bunny Skill 2 (交叉断筋): 4 converging 3D crimson-obsidian curved guillotine fangs + blood crystals & gouged stone crags!
                double reach = ClientRoster.number(area, "length", 3.4);
                double half = ClientRoster.number(area, "radius", .65);
                double cut = warning ? 0 : easeOut(age / 3.4);
                for (int i = 0; i < 4 && g.quads.size() + 24 < g.limit; i++) {
                    Vec3 arm = sweep(fwd, side, i * Math.PI / 2);
                    Vec3 armSide = rightOf(arm);
                    Vec3 edge = armSide.scale(half);
                    Vec3 joint = floor.add(arm.scale(half));
                    Vec3 end = floor.add(arm.scale(reach));
                    double rim = a * (warning ? .44 + .45 * unit(progress) : .86 - .43 * cut);
                    g.line(joint.add(edge), end.add(edge), .028, tint(rose, rim));
                    g.line(joint.subtract(edge), end.subtract(edge), .028, tint(rose, rim));
                    g.line(end.add(edge), end.subtract(edge), .028, tint(rose, rim));
                    if (warning) continue;
                    // Sweeping 3D curved razor-claw ribbon along each cross arm
                    clawTrajectory3D(g, floor.add(0, 0.48, 0), arm, armSide, reach * (0.45 + 0.52 * cut),
                            0.20, 0.25 * ((i & 1) == 0 ? 1 : -1), -0.45, 0.45, cut, rose, crimson, spine, a * 0.94);
                    // Sculpted curved ivory-blood predator fang erupting along the tendon-sever line + upturned stone crag at tip
                    Vec3 fangPos = floor.add(arm.scale(reach * (0.38 + 0.48 * cut)));
                    matteBoneStake(g, fangPos, UP.subtract(arm.scale(0.38)).normalize(),
                            0.78 * (1.0 - 0.24 * cut), 0.105, ivory, blood, a * 0.96);
                    stoneSlab(g, end, arm, armSide, 0.36, 0.44 * (1.0 - 0.3 * cut), 0.25, 0x3C282E, crimson, a * 0.88);
                    crystal(g, fangPos.add(0, 0.52 * Math.sin(Math.PI * cut), 0), .095, .13, blood, a, 2);
                }
                if (!warning && g.quads.size() + 8 < g.limit) {
                    // Central arterial blood-rose burst at the X-intersection
                    crystal(g, floor.add(0, 0.36, 0), 0.24 * (1.0 - 0.4 * cut), 0.38 * (1.0 - 0.3 * cut), rose, a * 0.92, 2);
                    g.ring(floor.add(0, 0.08, 0), UP, 1.15 * cut + 0.25, 0.09 * (1.0 - 0.4 * cut), tint(crimson, a * 0.85), 22);
                }
            }
            case "sneeze" -> {
                // The kick is planted at take-off. No second hit or reticle at the landing site.
                double radius = ClientRoster.number(area, "radius", 3.2);
                double wave = easeOut(unit(age / 4.5));
                double reach = .45 + (radius - .45) * wave;
                for (int i = 0; i < 6; i++) {
                    Vec3 dir = sweep(fwd, side, i * Math.PI / 3);
                    shockArc(g, floor.add(0, .13, 0), dir, rightOf(dir), reach, .48, .21, rose, blood, a, 8);
                    Vec3 mark = floor.add(dir.scale(.8 * reach)).add(0, .13 + .52 * Math.sin(wave * Math.PI), 0);
                    crystal(g, mark, .12, .22, spine, a, 0);
                    g.line(mark, mark.subtract(dir.scale(.56)), .047, tint(crimson, a));
                }
                for (int s = -1; s <= 1; s += 2) {
                    Vec3 paw = floor.add(side.scale(s * .29)).add(0, .14, 0);
                    for (int i = -1; i <= 1; i++) {
                        Vec3 root = paw.add(side.scale(i * .12));
                        g.line(root, root.add(fwd.scale(.7 + wave * .52)).add(0, .36 * wave, 0),
                                .048, tint(ivory, a * .88));
                    }
                }
            }
            case "grove" -> {
                // #15b Killer Bunny Skill 4 (赤瞳锁喉): Sculpted 3D Vorpal Jaws & Twin Curved Crimson Claw-Tip Guillotine
                // (Eliminates the 5 rigid 3.8m white-tipped lines & giant X decal!)
                double len = ClientRoster.number(area, "length", 3.6);
                double half = Math.toRadians(ClientRoster.number(area, "angle", 70) * 0.5);
                double snap = warning ? 0.15 + 0.25 * progress : easeOut(Math.min(1.0, age / 3.2));
                Vec3 pivot = floor.add(0, 0.62, 0).add(fwd.scale(0.18));
                if (!warning) {
                    // Twin opposing 3D curved crimson-ivory claw-tip trajectory arcs raking inward across the throat!
                    clawTrajectory3D(g, pivot, fwd, side, len * (0.48 + 0.44 * snap), 0.24, 0.34,
                            -half * 1.05, half * 0.85, snap, ivory, crimson, blood, a * 0.96);
                    clawTrajectory3D(g, pivot.add(0, -0.10, 0), fwd, side, len * (0.48 + 0.44 * snap), 0.24, -0.34,
                            half * 1.05, -half * 0.85, snap, rose, crimson, spine, a * 0.96);
                    // Upper & lower sculpted curved 3D ivory-and-crimson vorpal fangs clamping shut at the cone apex!
                    int teeth = 4;
                    for (int tIdx = 0; tIdx < teeth && g.quads.size() + 28 < g.limit; tIdx++) {
                        double frac = (tIdx / (double) (teeth - 1)) * 2.0 - 1.0;
                        double ang = frac * half * 0.76;
                        Vec3 ray = sweep(fwd, side, ang);
                        Vec3 jawPos = floor.add(ray.scale(len * (0.58 + 0.26 * snap)));
                        double fangH = (0.76 - 0.16 * Math.abs(frac)) * (1.0 - 0.25 * Math.max(0.0, age - 2.2) / 3.0);
                        // Lower upward-snapping fang
                        matteBoneStake(g, jawPos, UP.subtract(ray.scale(0.42 * snap)).normalize(),
                                fangH, 0.10, ivory, crimson, a * 0.96);
                        // Upper downward-clamping crimson vorpal fang
                        Vec3 upperBase = jawPos.add(0, 1.32 - 0.48 * snap, 0);
                        spear(g, upperBase, jawPos.add(0, 0.48 * (1.0 - snap) + 0.22, 0),
                                0.58, spine, blood, crimson, ivory, a * 0.94);
                    }
                    // Shattered blood-ruby crystals & gouged stone crags inside the bite impact zone
                    for (int k = -1; k <= 1; k++) {
                        Vec3 cragPos = floor.add(sweep(fwd, side, k * half * 0.55).scale(len * 0.84));
                        stoneSlab(g, cragPos, fwd, side, 0.38, 0.48 * snap, 0.24, 0x352228, rose, a * 0.88);
                    }
                }
            }
        }
    }

    private static void drawMagmaCube(GpuSkillFx.Geometry g, String skill, JsonObject area, int phase, boolean warning,
                                      Vec3 floor, Vec3 fwd, Vec3 side, double age, double progress, double a) {
        int lava = 0xFF5E14, gold = 0xFFE054, white = 0xFFF7D1, basalt = 0x1E1210;
        switch (skill) {
            case "hearth" -> { // Passive magma splash burst
                double r = ClientRoster.number(area, "radius", 2.8);
                double wave = easeOut(Math.min(1, age / 5.5));
                shockRing(g, floor.add(0, .10, 0), .5 + (r - .5) * wave, .28, gold, lava, a * .9, 24);
            }
            case "splash" -> {
                double len = ClientRoster.number(area, "length", 5.2) * .5;
                double wid = ClientRoster.number(area, "width", 3.0) * .5;
                double beat = pulseAge(area, age);
                double wave = warning ? .3 + .7 * progress : .28 + .72 * easeOut(unit(beat / 4));
                double flare = warning ? .5 : 1 - ease(unit((beat - 3) / 7));
                boolean second = age >= ClientRoster.number(area, "every", 14);
                double sweep = ClientRoster.number(area, "startSweepRadius", 0);
                if (sweep > 0 && (phase == Wire.CUE_FIELD_START || phase == Wire.CUE_FIELD_END)) {
                    Vec3 foot = floor.subtract(fwd.scale(ClientRoster.number(area, "forwardOffset", 0)));
                    shockArc(g, foot.add(0, .10, 0), fwd.scale(-1), side, sweep - .07, Math.PI * .55, .20,
                            second ? white : gold, lava, a * (.26 + .55 * flare), 12);
                }
                for (int i = 0; i < 28 && g.quads.size() < g.limit; i++) {
                    double a0 = Math.PI * 2 * i / 28, a1 = Math.PI * 2 * (i + 1) / 28;
                    Vec3 p0 = floor.add(side.scale(Math.cos(a0) * wid * wave)).add(fwd.scale(Math.sin(a0) * len * wave));
                    Vec3 p1 = floor.add(side.scale(Math.cos(a1) * wid * wave)).add(fwd.scale(Math.sin(a1) * len * wave));
                    g.line(p0.add(0, .12, 0), p1.add(0, .12, 0), .10 + .08 * flare, tint(lava, a * (.28 + .64 * flare)));
                    g.line(p0.add(0, .15, 0), p1.add(0, .15, 0), .07, tint(second ? white : gold, a * flare));
                }
                if (!warning) {
                    for (int i = 0; i < 6; i++) {
                        double ang = i * Math.PI / 3 + (second ? .42 : 0);
                        Vec3 outDir = sweep(side, fwd, ang);
                        Vec3 tan = new Vec3(-outDir.z, 0, outDir.x);
                        Vec3 p = floor.add(side.scale(Math.cos(ang) * wid * .74 * wave)).add(fwd.scale(Math.sin(ang) * len * .74 * wave));
                        stoneSlab(g, p, outDir, tan, .57, .18 + .94 * flare * wave, .22, basalt, second ? gold : lava, a * .95);
                        g.line(floor.add(0, .1, 0), p.add(0, .12, 0), .09, tint(gold, a * (.28 + .66 * flare)));
                    }
                }
            }
            case "spring" -> { // Blazing vertical lava-spring coils + fiery splash crater on landing
                double radius = ClientRoster.number(area, "radius", 3);
                if (warning) {
                    shockRing(g, floor.add(0, .10, 0), radius, .13, gold, lava, a * .85, 24);
                    for (int i = 0; i < 5; i++) {
                        Vec3 dir = sweep(fwd, side, i * Math.TAU / 5);
                        Vec3 p = floor.add(dir.scale(radius * (1 - progress * .68)));
                        crystal(g, p.add(0, .14, 0), .12, .19, gold, a, 2);
                    }
                    return;
                }
                double wave = easeOut(unit(age / 6));
                for (int i = 0; i < 7; i++) {
                    Vec3 dir = sweep(fwd, side, i * Math.TAU / 7);
                    Vec3 p = floor.add(dir.scale(radius * .83 * wave)).add(0, .16 + 1.46 * Math.sin(wave * Math.PI), 0);
                    g.line(p, p.subtract(dir.scale(.61)), .11, tint(lava, a));
                    crystal(g, p, .19, .24, i % 2 == 0 ? gold : basalt, a, i % 2 == 0 ? 2 : 0);
                }
                shockRing(g, floor.add(0, .10, 0), radius * wave, .31, white, lava, a, 28);
            }
            case "vent" -> {
                // Magma Cube E (#7b): Sculpted 3D Molten Volcanic Magma River with raised cracked-basalt banks,
                // floating crusted lava rocks, erupting miniature geysers & glowing molten currents!
                if (phase == Wire.CUE_CAST) return;
                double len = ClientRoster.number(area, "length", 8.5);
                double halfW = ClientRoster.number(area, "radius", 1.1);
                boolean tail = phase == Wire.CUE_FIELD_END;
                Vec3 edge = side.scale(halfW);
                Vec3 start = floor.add(0, .06, 0), end = start.add(fwd.scale(len));
                double heat = tail ? .35 : 1 - .36 * ease((progress - .85) / .15);
                if (warning) {
                    // Cracking superheated magma seam splitting open along the exact trench footprint
                    for (int i = 0; i < 6; i++) {
                        double f0 = i / 6.0, f1 = (i + 1) / 6.0;
                        double z0 = Math.sin(i * 2.1) * halfW * 0.25, z1 = Math.sin((i + 1) * 2.1) * halfW * 0.25;
                        g.line(start.lerp(end, f0).add(side.scale(z0)), start.lerp(end, f1).add(side.scale(z1)),
                                0.14 + 0.12 * progress, tint(lava, a * 0.86));
                        g.line(start.lerp(end, f0).add(side.scale(z0)), start.lerp(end, f1).add(side.scale(z1)),
                                0.05, tint(white, a * 0.94));
                    }
                    // Keep perimeter basalt chunks rising cleanly along exact boundary from warning -> final contact tick
                    for (int s : new int[]{-1, 1}) {
                        Vec3 r0 = start.add(edge.scale(s)), r1 = end.add(edge.scale(s));
                        g.line(r0, r1, 0.09, tint(basalt, a * 0.72));
                        g.line(r0.add(0, 0.02, 0), r1.add(0, 0.02, 0), 0.035, tint(gold, a * 0.65 * progress));
                    }
                    return;
                }
                if (!tail) {
                    // 1. Undulating segmented incandescent molten magma river surface + cracked basalt riverbanks!
                    int segs = 8;
                    for (int i = 0; i < segs && g.quads.size() < g.limit; i++) {
                        double f0 = i / (double) segs, f1 = (i + 1) / (double) segs;
                        double w0 = halfW * (0.86 + 0.12 * Math.sin(i * 1.9 + age * 0.22));
                        double w1 = halfW * (0.86 + 0.12 * Math.sin((i + 1) * 1.9 + age * 0.22));
                        Vec3 c0 = start.lerp(end, f0), c1 = start.lerp(end, f1);
                        g.surfaceGradient(c0.subtract(side.scale(w0)), c0.add(side.scale(w0)),
                                c1.add(side.scale(w1)), c1.subtract(side.scale(w1)),
                                tint(lava, a * heat * 0.78), tint(lava, a * heat * 0.78),
                                tint(gold, a * heat * 0.82), tint(gold, a * heat * 0.82), 2);
                        // Raised dark cooled-basalt crusted bank slabs flanking both edges of the magma river
                        if (i % 2 == 0) {
                            for (int s : new int[]{-1, 1}) {
                                Vec3 bank = c0.lerp(c1, 0.5).add(side.scale(s * (halfW * 0.92)));
                                stoneSlab(g, bank, side.scale(s), fwd, 0.44, 0.34 * heat, 0.28, basalt, lava, a * heat * 0.94);
                            }
                        }
                    }
                    // 2. 4 erupting miniature molten lava geysers pulsing down the volcanic trench!
                    for (int gIdx = 0; gIdx < 4 && g.quads.size() < g.limit; gIdx++) {
                        double frac = 0.14 + gIdx * 0.24;
                        double cycle = (age * 0.095 + gIdx * 0.27) % 1.0;
                        double geyserH = (0.55 + 1.15 * Math.sin(cycle * Math.PI)) * heat;
                        Vec3 gp = start.lerp(end, frac).add(side.scale(Math.sin(gIdx * 2.5) * halfW * 0.32));
                        SculptedVfxProps.frustumBand(g, gp, 7, 0.0, 0.22, geyserH, 0.09, age * 0.3 + gIdx,
                                lava, gold, a * heat * 0.86, 2);
                        crystal(g, gp.add(0, geyserH + 0.14, 0), 0.13, 0.18, white, a * heat * Math.sin(cycle * Math.PI), 2);
                    }
                }
                // 3. Initial volcanic surge burst spears on cast impact
                if (!tail && age < 8) {
                    double burst = 1 - ease((age - 3) / 5);
                    double ext = easeOut(.25 + age / 4);
                    for (int i = -1; i <= 1; i++) {
                        Vec3 root = start.add(0, .58 * burst, 0).add(edge.scale(i * .48));
                        Vec3 tip = root.add(fwd.scale(len * ext)).add(edge.scale(i * .20));
                        spear(g, root, tip, 1.55, basalt, lava, gold, white, a * burst);
                    }
                }
                // 4. Floating dark crusted lava chunks + bright molten surface flow streaks + rising ember wisps
                for (int i = 0; i < 10 && g.quads.size() < g.limit; i++) {
                    double flow = (age * .042 + i * .618) % 1;
                    double glow = a * heat * Math.sin(Math.PI * flow);
                    double lat = .58 * Math.sin(2.4 * i + .7 * flow);
                    Vec3 pos = start.lerp(end, .05 + .88 * flow).add(edge.scale(lat));
                    if (!tail && i % 2 == 0) {
                        stoneBoulder(g, pos.add(0, 0.10, 0), 0.16, age * 0.2 + i, a * heat * 0.88);
                    }
                    Vec3 spark = pos.add(0, .14 + flow * .85, 0);
                    g.line(pos.add(0, 0.04, 0), pos.add(fwd.scale(0.11 * len)).add(0, 0.04, 0), 0.055,
                            tint(i % 3 == 0 ? white : gold, glow * 0.86));
                    crystal(g, spark, 0.065, 0.095, tail ? lava : gold, glow * 0.82, 2);
                }
            }
            case "caldera" -> { // Solid basalt volcano crater + superheated bullseye core + rising erupting magma plumes!
                double outer = ClientRoster.number(area, "radius", 4.0);
                if (warning) {
                    shockRing(g, floor.add(0, .10, 0), outer, .24, gold, lava, a * .92, 36);
                    shockRing(g, floor.add(0, .11, 0), outer * .45, .18, white, gold, a * .85, 28);
                    shockRing(g, floor.add(0, .12, 0), outer * (1.0 - .78 * progress), .22, white, lava, a * .95, 28);
                } else {
                    double eruption = 1 - ease(unit(pulseAge(area, age) / 6));
                    lavaFountain(g, floor, outer * .96, 0, age, basalt, lava, gold, a * (.64 + .32 * eruption));
                    crystal(g, floor.add(0, .48 + eruption * .46, 0), .46 + .26 * eruption,
                            .52 + eruption * .94, white, a * (.35 + .54 * eruption), 2);
                }
            }
        }
    }

    private static void drawMutantZombie(GpuSkillFx.Geometry g, String skill, JsonObject area, boolean warning,
                                         Vec3 floor, Vec3 fwd, Vec3 side, Entity actor, double age, double progress, double a, float partial) {
        // Dark, gritty decayed olive-ochre & bruised rot-slate palette (distinctly darker than Cave Spider!)
        int olive = 0x526134, ochre = 0x7A6642, pale = 0x9EAA76, slate = 0x262922;
        switch (skill) {
            case "lunge" -> { // Mutant Zombie 1: GIANT DECAYED OLIVE-GREEN ZOMBIE FIST smashing down (matches lunge.png!)
                double len = ClientRoster.number(area, "length", 4.5);
                double halfW = ClientRoster.number(area, "width", 2.8) * .5;
                double ext = warning ? .2 + .4 * progress : easeOut(Math.min(1, .25 + age / 4.5));
                Vec3 slamSpot = floor.add(fwd.scale(len * 0.58 * ext));
                if (warning) {
                    boolean launch = progress >= .5;
                    Vec3 hand = floor.add(fwd.scale(.71)).add(0, 1.45 + 1.05 * progress, 0);
                    for (int s = -1; s <= 1; s += 2) {
                        Vec3 base = floor.add(side.scale(s * halfW * .82));
                        for (int i = 0; i < 3; i++) {
                            double t = (age * .085 + i / 3d) % 1;
                            Vec3 chunk = base.add(fwd.scale(.5 + i * .7)).lerp(hand.add(side.scale(.52 * s)), easeOut(t));
                            crystal(g, chunk, .10, .14, ochre, a, 0);
                            if (launch) g.line(chunk, chunk.add(0, -.24, 0), .043, tint(0xE6C650, a));
                        }
                    }
                    return;
                }
                double dropY = 2.45 * (1.0 - easeOut(unit(age / 2.4))) + 1.55;
                giantFist(g, slamSpot.add(0, dropY, 0), fwd, side, 1.48, 0.14, -1.0, 0x2B3B1A, olive, 0xE6C650, a);
                shockRing(g, slamSpot.add(0, .14, 0), halfW * ext, .26, 0xE6C650, olive, a * .94, 24);
                for (int row = 1; row <= 3; row++) {
                    for (int s = -1; s <= 1; s += 2) {
                        Vec3 p = floor.add(fwd.scale(len * row / 3.2 * ext)).add(side.scale(s * halfW * .58));
                        stoneSlab(g, p, fwd, side, .82, .85 + .30 * row, .18, 0x363A30, ochre, a * .96);
                    }
                }
            }
            case "rend" -> { // Mutant Zombie 2: DIGS giant stone boulder UP from under Mutant Zombie's feet -> hurls in parabolic arc to target!
                double r = ClientRoster.number(area, "radius", 2.4);
                if (warning) {
                    double t = Math.clamp(progress, 0, 1);
                    shockRing(g, floor.add(0, .09, 0), r, .18, ochre, slate, a * .86, 24);
                    shockRing(g, floor.add(0, .11, 0), r * Math.max(.08, t), .14, olive, ochre, a * .84, 24);
                    if (actor == null) return;
                    Vec3 casterPos = actor.getPosition(partial);
                    Vec3 rockPos;
                    if (t < 0.28) {
                        // Phase 1 (0..0.28): Rip boulder straight UP out of the ground beneath Mutant Zombie's feet!
                        double dig = t / 0.28;
                        rockPos = casterPos.add(fwd.scale(0.55)).add(0, 0.15 + 2.15 * easeOut(dig), 0);
                        shockRing(g, casterPos.add(0, .10, 0), 1.35 * dig, .22, ochre, slate, a * (1 - dig * 0.4), 18);
                        stoneBoulder(g, rockPos, 0.48 + 0.30 * dig, dig * 1.4, a);
                    } else {
                        // Phase 2 (0.28..1.0): Soaring hurled boulder flying from Mutant Zombie's lifted hands to target center!
                        double fly = (t - 0.28) / 0.72;
                        Vec3 launch = casterPos.add(fwd.scale(0.55)).add(0, 2.30, 0);
                        Vec3 land = floor.add(0, 0.55, 0);
                        double arcH = Math.sin(fly * Math.PI) * Math.max(2.2, Math.min(4.6, launch.distanceTo(land) * 0.42));
                        rockPos = launch.lerp(land, fly).add(0, arcH, 0);
                        stoneBoulder(g, rockPos, 0.78, 1.4 + fly * 5.8, a);
                    }
                } else {
                    double wave = easeOut(Math.min(1, age / 5.0));
                    shockRing(g, floor.add(0, .12, 0), .5 + (r - .5) * wave, .32, ochre, slate, a * .95, 28);
                    for (int i = 0; i < 6; i++) {
                        double ang = i * Math.PI / 3;
                        Vec3 outDir = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                        Vec3 tan = new Vec3(-outDir.z, 0, outDir.x);
                        stoneSlab(g, floor.add(outDir.scale(r * .65 * wave)), outDir, tan,
                                .62, 1.05 * (1 - .3 * wave), .30, 0x3D4037, ochre, a * .95);
                    }
                }
            }
            case "ironhide" -> { // Dark gritty decayed-olive regenerative fortify aura
                for (int i = 0; i < 7; i++) {
                    Vec3 d = sweep(fwd, side, i * Math.TAU / 7);
                    Vec3 root = floor.add(d.scale(1.15)).add(0, .18, 0);
                    Vec3 chest = floor.add(d.scale(.55)).add(0, 1.35, 0);
                    double t = easeOut(unit(age / 7));
                    crystal(g, root.lerp(chest, t), .15, .28, olive, a, 0);
                    g.line(root.lerp(chest, Math.max(0, t - .3)), root.lerp(chest, t), .056, tint(pale, a));
                }
            }
            case "carrion" -> { // Heavy dark-earth seismic 3-hop slam shockwave + dark bruised terror ring!
                double r = ClientRoster.number(area, "radius", 2.6);
                if (warning) {
                    shockRing(g, floor.add(0, .12, 0), r, .13, pale, olive, a, 24);
                    for (int i = 0; i < 6; i++) {
                        Vec3 d = sweep(fwd, side, i * Math.PI / 3);
                        Vec3 tip = floor.add(d.scale(r * (1 - .73 * progress))).add(0, .14, 0);
                        g.line(tip, tip.add(d.scale(.24 + .45 * progress)), .075, tint(ochre, a));
                    }
                    return;
                }
                double wave = easeOut(unit(age / 5));
                shockRing(g, floor.add(0, .14, 0), .6 + (r - .6) * wave, .35, ochre, olive, a, 28);
                for (int i = 0; i < 6; i++) {
                    double ang = i * Math.PI / 3;
                    Vec3 outDir = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    Vec3 tan = new Vec3(-outDir.z, 0, outDir.x);
                    Vec3 fissure = floor.add(outDir.scale(r * .78 * wave));
                    stoneSlab(g, fissure, outDir, tan, .74, 1.25 * (1 - .25 * wave), .34, 0x363930, ochre, a * .96);
                    g.line(floor.add(0, .09, 0), fissure.add(0, .11, 0), .084, tint(pale, a));
                }
            }
        }
    }

    private static void drawPanda(GpuSkillFx.Geometry g, String skill, JsonObject area, boolean warning,
                                  Vec3 floor, Vec3 fwd, Vec3 side, double age, double progress, double a,
                                  ClientRegions.Sample region, Entity actor, float partial) {
        // Bold high-contrast Black & White Tai Chi Yin-Yang palette (gold ONLY as subtle trim; keep R bamboo green!)
        int ink = 0x101318, white = 0xFAFBFD, goldTrim = 0xE6C667, bamboo = 0x4EE856;
        switch (skill) {
            case "roll" -> { // High-contrast spinning Black & White Yin-Yang vortex!
                if (!warning && (region == null || actor == null)) return;
                double length = ClientRoster.number(area, "length", 3.5);
                double power = warning ? progress : unit((length - 3.5) / 4.5);
                double halfWidth = warning ? 1.5 - .9 * power : ClientRoster.number(area, "radius", 1.5);
                double moveTicks = region == null ? 12 : SkillShapeGeometry.travelTicks(region.definition(),
                        ClientRoster.number(region.definition(), "_castScale", 1), 12);
                Vec3 center = warning ? floor : actor.getPosition(partial).add(0, .06, 0);
                double distance = Math.min(length, center.subtract(floor).horizontalDistance());
                if (!warning) a *= 1 - ease(unit((age - moveTicks + 1) / 3));
                if (a < .01) return;
                double spin = age * (.28 + .42 * power);
                if (warning) {
                    yinYangDisc(g, floor, Math.max(1.05, halfWidth * 0.92), spin, a * .82);
                    // Swirling 3D bamboo leaves & kicked-up earth pebbles orbiting the rolling Panda ball while charging!
                    for (int k = 0; k < 5 && g.quads.size() + 12 < g.limit; k++) {
                        double ka = spin * 1.4 + k * (Math.TAU / 5.0);
                        double kr = 0.78 + 0.25 * power + 0.10 * Math.sin(age * 0.3 + k);
                        Vec3 leaf = center.add(Math.cos(ka) * kr, 0.22 + 0.48 * ((k * 0.31 + age * 0.06) % 1.0), Math.sin(ka) * kr);
                        crystal(g, leaf, 0.075, 0.12, k % 2 == 0 ? 0x5CE67A : goldTrim, a * 0.90, 1);
                    }
                    g.ring(center.add(0, 0.58, 0), side, 0.68 + 0.12 * power, 0.065, tint(white, a * 0.78), 18);
                }
                for (int s = -1; s <= 1; s += 2) {
                    double angle = spin + (s > 0 ? Math.PI : 0);
                    Vec3 pivot = center.add(0, .85, 0);
                    slashRibbon(g, pivot, fwd, side, halfWidth, .28, angle, angle + 2.55, s * .46,
                            s > 0 ? white : ink, power >= .5 ? goldTrim : white, a, 14);
                    Vec3 p = center.add(side.scale(s * halfWidth * .75)).add(0, .28, 0);
                    if (!warning) g.line(p, p.subtract(fwd.scale(Math.min(distance, 1.5 + power))), .088, tint(s > 0 ? white : ink, a));
                    crystal(g, p, .10, power >= .5 ? .31 : .15, power >= .5 ? goldTrim : white, a, 2);
                }
            }
            case "nap" -> {
                // #14b Authentic rotating Black & White Taiji Yin-Yang Koi Fish (太极阴阳鱼) on the ground!
                double radius = ClientRoster.number(area, "radius", 3.4);
                double beat = pulseAge(area, age);
                double t = easeOut(unit(beat / 6));
                if (age >= 30) {
                    yinYangDisc(g, floor, radius * (.48 + .52 * t), age * .18, a * .92);
                    for (int i = 0; i < 8; i++) {
                        Vec3 dir = sweep(fwd, side, i * Math.PI / 4);
                        Vec3 p = floor.add(dir.scale(radius * (.36 + .53 * t)));
                        stoneSlab(g, p, dir, rightOf(dir), .39, .18 + .74 * Math.sin(Math.PI * t), .32,
                                i % 2 == 0 ? ink : white, goldTrim, a);
                    }
                    return;
                }
                double inner = Math.min(2.95, radius);
                yinYangDisc(g, floor, inner, age * .14, a * .88);
                // Each refresh traces two opposed brush strokes around the outer part of the disc.
                Vec3 brush = floor.add(0, .15 + .16 * Math.sin(t * Math.PI), 0);
                for (int i = 0; i < 2; i++) {
                    Vec3 dir = sweep(fwd, side, i * Math.PI + age * .13 + .44 * t);
                    wardWisp(g, brush, dir, inner * (.91 - .14 * t), 1.91, .11,
                            i == 0 ? ink : white, goldTrim, a * (1 - .73 * t));
                }
            }
            case "sneeze" -> {
                // Stored force collects at the forepaws. The damage event owns
                // the separate straight punch and true-damage centre stripe.
                double tuck = warning ? ease(progress) : 1;
                double punch = warning ? 0 : easeOut(age / 2.3);
                Vec3 palm = floor.add(fwd.scale(.74 - .26 * tuck + .95 * punch)).add(0, .98, 0);
                for (int s = -1; s <= 1; s += 2) {
                    Vec3 arc = sweep(fwd, side, s * (2.65 - 2.17 * tuck - .41 * punch));
                    double radius = .89 - .57 * tuck + .12 * punch;
                    wardWisp(g, palm, arc, radius, -1.86 * s, .36, s < 0 ? ink : white, goldTrim, a);
                    crystal(g, palm.add(arc.scale(radius)), .13, .14, s < 0 ? white : ink, a, 0);
                }
                if (!warning) {
                    g.ring(palm, fwd, .32 + .18 * punch, .055, tint(goldTrim, a), 16);
                    for (int i = -1; i <= 1; i++) {
                        Vec3 knuckle = palm.add(side.scale(.18 * i));
                        fistBox(g, knuckle, fwd, side, UP, .22, .081, .13, ink, 0x524735, white, a);
                    }
                }
            }
            case "grove" -> { // Luminous emerald bamboo prison ring (kept lush green!)
                double r = ClientRoster.number(area, "radius", 3.6);
                double scale = warning ? .35 + .65 * progress : 1.0;
                shockRing(g, floor.add(0, .10, 0), r * scale, .30, white, bamboo, a * .95, 32);
                double beat = easeOut(unit(pulseAge(area, age) / 9));
                if (!warning && beat < 1) yinYangDisc(g, floor, r * (.25 + .74 * beat), age, a * .42 * (1 - beat));
                if (!warning) {
                    for (int i = 0; i < 8; i++) {
                        double ang = i * Math.PI / 4;
                        bambooStalk(g, floor.add(Math.cos(ang) * r * .92, 0, Math.sin(ang) * r * .92),
                                (2.7 + .42 * (i % 2)) * (.15 + .85 * easeOut(unit(age / 5))),
                                age, i, 0x1E6B24, bamboo, goldTrim, a * .92);
                    }
                }
            }
            case "tai_chi_strike" -> { // Bold Black & White Tai Chi palm shockwave
                double wave = easeOut(Math.min(1, age / 4.5));
                yinYangDisc(g, floor, 1.45 * wave, age * 1.4, a * .92);
                shockArc(g, floor.add(0, .75, 0), fwd, side, 2.2 * wave, Math.toRadians(60), .35, white, ink, a, 18);
            }
        }
    }

    private static void drawImpact(GpuSkillFx.Geometry g, String hero, String skill, Vec3 floor, double age, double a) {
        if (hero.equals("ghast") && (skill.equals("tear") || skill.equals("salvo"))) {
            // Blazing Nether Fireball max-range & impact detonation!
            double r = skill.equals("tear") ? 2.3 : 2.2;
            double wave = easeOut(Math.min(1, age / 5.5));
            double coreFade = Math.max(0, 1.0 - age / 9.5);
            Vec3 center = floor.add(0, 0.95, 0);
            // Blazing molten core flash (white-gold -> fiery orange -> crimson shell)
            if (coreFade > 0.02) {
                crystal(g, center, (0.45 + 0.75 * wave) * coreFade, (0.45 + 0.75 * wave) * coreFade, 0xFFF7D6, a * coreFade, 2);
                crystal(g, center, (0.72 + 1.15 * wave) * coreFade, (0.72 + 1.15 * wave) * coreFade, 0xFF6418, a * coreFade * 0.85, 2);
                crystal(g, center, (0.95 + 1.45 * wave) * coreFade, (0.95 + 1.45 * wave) * coreFade, 0xCC1824, a * coreFade * 0.55, 2);
            }
            // Twin tilted expanding blast shockwaves + ground scorch ring!
            shockRing(g, floor.add(0, .12, 0), 0.35 + (r - 0.35) * wave, 0.36 * (1 - 0.35 * wave), 0xFFE680, 0xFF4D14, a, 28);
            shockRing(g, floor.add(0, .75, 0), 0.30 + (r * 0.85) * wave, 0.24 * (1 - 0.4 * wave), 0xFFF7D6, 0xE02438, a * 0.92, 24);
            // 10 outward-shooting molten flame streaks & cinder fragments
            for (int i = 0; i < 10 && g.quads.size() < g.limit; i++) {
                double ang = i * (Math.PI * 2 / 10) + 0.31;
                double reach = r * (0.55 + 0.45 * (i % 3) / 2.0) * wave;
                double dy = 0.25 + 1.05 * Math.sin(wave * Math.PI * 0.85) * (0.6 + 0.4 * (i % 2));
                Vec3 tip = floor.add(Math.cos(ang) * reach, dy, Math.sin(ang) * reach);
                g.line(center, tip, 0.075 * (1 - 0.45 * wave), tint(i % 2 == 0 ? 0xFF6418 : 0xFFE680, a * 0.94));
                crystal(g, tip, 0.11 * (1 - 0.3 * wave), 0.14 * (1 - 0.3 * wave), i % 2 == 0 ? 0xFFE680 : 0xE02438, a * 0.9, 2);
            }
            return;
        }
        if (hero.equals("guardian") && skill.equals("prism")) {
            // Shattered mirror-glass reflection fragments bursting on bounced enemies!
            mirrorShards(g, floor.add(0, 1.0, 0), age, a);
            return;
        }
        if (hero.equals("killer_rabbit")) {
            // Vivid blood-red splatter burst on hit enemies!
            double wave = easeOut(Math.min(1, age / 4.5));
            shockRing(g, floor.add(0, .14, 0), .35 + 1.1 * wave, .26 * (1 - .4 * wave), 0xE8182C, 0x960814, a, 18);
            for (int i = 0; i < 6; i++) {
                double ang = i * Math.PI / 3 + .3;
                Vec3 tip = floor.add(Math.cos(ang) * (.5 + .95 * wave), .55 + .55 * wave, Math.sin(ang) * (.5 + .95 * wave));
                g.line(floor.add(0, .5, 0), tip, .048, tint(0xB80B1A, a));
                crystal(g, tip, .09, .12, 0xE8182C, a * .9, 0);
            }
            return;
        }
        int[] pal = switch (hero) {
            case "enderman" -> new int[]{0xD038FF, 0xF7B8FF};
            case "ghast" -> skill.equals("feint") || skill.equals("updraft")
                    ? new int[]{0x6CE6FF, 0xFFFFFF} : new int[]{0xFF5A1F, 0xFFE580};
            case "guardian" -> new int[]{0xFF8A2B, 0x25D8E8};
            case "iron_golem" -> new int[]{0x8C9BA8, 0xEEF5FA};
            case "magma_cube" -> new int[]{0xFF5E14, 0xFFE054};
            case "mutant_zombie" -> new int[]{0x526134, 0x7A6642};
            default -> new int[]{0x101318, 0xFAFBFD};
        };
        double wave = easeOut(Math.min(1, age / 5.0));
        shockRing(g, floor.add(0, .12, 0), .35 + 1.25 * wave, .24 * (1 - .45 * wave), pal[1], pal[0], a, 18);
        for (int i = 0; i < 4; i++) {
            double ang = i * Math.PI / 2 + .5;
            Vec3 tip = floor.add(Math.cos(ang) * (.6 + .9 * wave), .55 + .55 * wave, Math.sin(ang) * (.6 + .9 * wave));
            g.line(floor.add(0, .45, 0), tip, .040, tint(pal[0], a));
        }
    }
}
