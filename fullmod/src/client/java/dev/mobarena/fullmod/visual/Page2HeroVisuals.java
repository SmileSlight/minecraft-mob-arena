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

    static void draw(GpuSkillFx.Geometry g, String hero, String skill, JsonObject area, int phase,
                     boolean warning, Vec3 at, Vec3 heading, Entity actor, double age, double progress,
                     float alpha, ClientRegions.Sample region, int flags, float partial) {
        if (!handles(hero) || alpha < 0.01 || g.quads.size() >= g.limit) return;
        Vec3 fwd = SkillShapeGeometry.footprintHeading(area, flatDir(heading));
        Vec3 side = rightOf(fwd);
        String anchor = ClientRoster.string(area, "anchor", "fixed");
        double originH = (phase == Wire.CUE_IMPACT || anchor.equals("ground") || anchor.equals("lock"))
                ? 0 : ClientRoster.number(area, "originHeight", 0);
        double floorY = region != null ? at.y - originH
                : (actor != null && !anchor.equals("ground") && !anchor.equals("lock") && phase != Wire.CUE_IMPACT
                        ? Math.min(at.y, actor.getPosition(partial).y) : at.y - originH);
        Vec3 floor = new Vec3(at.x, floorY + 0.06, at.z);
        double a = Math.clamp(alpha, 0, 1);

        if (phase == Wire.CUE_IMPACT) {
            drawImpact(g, hero, skill, floor, age, a);
            return;
        }
        switch (hero) {
            case "enderman" -> drawEnderman(g, skill, area, warning, floor, fwd, side, age, progress, a);
            case "ghast" -> drawGhast(g, skill, area, phase, warning, floor, fwd, side, age, progress, a);
            case "guardian" -> drawGuardian(g, skill, area, warning, floor, fwd, side, actor, age, progress, a, partial);
            case "iron_golem" -> drawIronGolem(g, skill, area, warning, floor, fwd, side, age, progress, a);
            case "killer_rabbit" -> drawKillerRabbit(g, skill, area, warning, floor, fwd, side, age, progress, a);
            case "magma_cube" -> drawMagmaCube(g, skill, area, warning, floor, fwd, side, age, progress, a);
            case "mutant_zombie" -> drawMutantZombie(g, skill, area, warning, floor, fwd, side, actor, age, progress, a, partial);
            case "panda" -> drawPanda(g, skill, area, warning, floor, fwd, side, age, progress, a);
        }
    }

    private static void drawEnderman(GpuSkillFx.Geometry g, String skill, JsonObject area, boolean warning,
                                     Vec3 floor, Vec3 fwd, Vec3 side, double age, double progress, double a) {
        int neon = 0xD038FF, pink = 0xF7B8FF, deep = 0x160724;
        switch (skill) {
            case "ambush", "frenzy_step", "rift_return" -> { // Razor neon-magenta X-slash blades + void blink streak
                boolean fast = !skill.equals("ambush");
                double scale = fast ? 1.05 : 1.35;
                Vec3 mid = floor.add(0, 1.15, 0).add(fwd.scale(.65));
                slashRibbon(g, mid, fwd, side, 1.85 * scale, .45, -1.25, 1.25, .62, neon, pink, a, 16);
                slashRibbon(g, mid, fwd, side, 1.85 * scale, .45, -1.25, 1.25, -.62, neon, pink, a, 16);
                spear(g, floor.add(0, 1.0, 0).add(fwd.scale(-2.4)), floor.add(0, 1.0, 0).add(fwd.scale(1.2)),
                        1.2, deep, 0x7E22CE, neon, pink, a * .9);
                shockRing(g, floor.add(0, .08, 0), 1.65 * scale, .20, pink, neon, a * .85, 22);
            }
            case "borrow" -> { // Glowing void brick gripped in violet lightning
                Vec3 hand = floor.add(0, 1.35, 0).add(fwd.scale(.65));
                crystal(g, hand, .42, .42, deep, a * .95, 0);
                crystal(g, hand, .50, .50, neon, a * .55, 2);
                for (int i = 0; i < 3; i++) {
                    bolt(g, floor.add(0, .2, 0), hand, 4, .28, .048, neon, pink, a * .9, age + i * 2);
                }
            }
            case "hurl" -> { // Tumbling void obsidian comet with blazing violet tail
                Vec3 center = floor.add(0, .95, 0);
                crystal(g, center, .44, .44, deep, a, 0);
                crystal(g, center, .56, .56, neon, a * .68, 2);
                spear(g, center.add(fwd.scale(-2.4)), center.add(fwd.scale(.5)), 1.4, deep, 0x7E22CE, neon, pink, a);
                shockRing(g, floor.add(0, .10, 0), 1.35, .20, pink, neon, a * .88, 20);
            }
            case "afterimage", "return_image" -> { // Swirling ender-mist portal + anchor rune ring
                shockRing(g, floor.add(0, .10, 0), 2.1, .26, pink, neon, a, 24);
                pillar(g, floor, .62, 3.0, deep, neon, pink, a * .82);
                for (int i = 0; i < 4; i++) {
                    double ang = age * .35 + i * Math.PI / 2;
                    bolt(g, floor.add(Math.cos(ang) * 1.2, .1, Math.sin(ang) * 1.2),
                            floor.add(Math.cos(ang) * .4, 2.4, Math.sin(ang) * .4), 4, .22, .052, neon, pink, a * .9, age + i);
                }
            }
            case "court" -> { // Dramatic 7-block wide dark-violet Night Court arena + 4 hollow Void Portal Monolith gates!
                double r = ClientRoster.number(area, "radius", 7.0);
                double scale = warning ? .35 + .65 * progress : 1.0;
                shockRing(g, floor.add(0, .10, 0), r * scale, .34, pink, neon, a * .95, 40);
                shockRing(g, floor.add(0, .12, 0), r * .48 * scale, .18, neon, 0x7E22CE, a * .82, 28);
                if (!warning) {
                    for (int i = 0; i < 4; i++) {
                        double ang = i * Math.PI / 2 + age * .025;
                        Vec3 radial = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                        Vec3 tangent = new Vec3(-radial.z, 0, radial.x);
                        Vec3 p = floor.add(radial.scale(r * .94));
                        voidGate(g, p, tangent, 1.55, 3.1, deep, 0x6B21A8, pink, a * .9);
                        bolt(g, floor.add(0, .2, 0), p.add(0, .35, 0), 5, .35, .052, neon, pink, a * .75, age * .4 + i);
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
                Vec3 core = floor.add(0, phase == Wire.CUE_PROJECTILE ? .15 : 1.35, 0)
                        .add(fwd.scale(phase == Wire.CUE_CAST ? 1.2 : 0));
                crystal(g, core, .46, .46, 0xFFF7D6, a, 2);
                crystal(g, core, .68, .68, fire, a * .78, 2);
                g.ring(core, fwd, .76, .14, tint(gold, a * .88), 18);
                g.ring(core.subtract(fwd.scale(.55)), fwd, .58, .12, tint(fire, a * .72), 16);
                g.line(core.subtract(fwd.scale(2.1)), core, .22, tint(fire, a * .65));
                g.line(core.subtract(fwd.scale(1.4)), core, .09, tint(gold, a * .85));
            }
            case "feint" -> { // Reworked W (哀嚎魂阵): ground-targeted cyan-white spectral soul-fire mortar!
                double r = ClientRoster.number(area, "radius", 3.0);
                if (warning) {
                    double t = Math.clamp(progress, 0, 1);
                    shockRing(g, floor.add(0, .10, 0), r, .20, mist, soul, a * .9, 28);
                    shockRing(g, floor.add(0, .12, 0), r * Math.max(.1, t), .22, 0xFFFFFF, soul, a * .95, 24);
                    Vec3 orb = floor.add(0, .5 + 4.8 * (1 - t * t), 0);
                    crystal(g, orb, .42, .42, 0xFFFFFF, a, 2);
                    crystal(g, orb, .62, .62, soul, a * .75, 2);
                } else {
                    double wave = easeOut(Math.min(1, age / 5.5));
                    shockRing(g, floor.add(0, .14, 0), .6 + (r - .4) * wave, .38, 0xFFFFFF, soul, a, 30);
                    shockRing(g, floor.add(0, .65, 0), r * .72 * wave, .24, mist, soul, a * .88, 24);
                    hexDome(g, floor, r * .62 * wave, 2.2 * (1 - .25 * wave), 6, age * .28, soul, mist, a * .72);
                }
            }
            case "updraft" -> { // Ethereal translucent spectral white-blue mist ribbons wrapping Ghast
                hexDome(g, floor, 1.75, 2.5, 6, age * .22, soul, mist, a * .85);
                for (int i = 0; i < 3; i++) {
                    shockRing(g, floor.add(0, .45 + i * .75, 0), 1.65 - i * .18, .20, 0xFFFFFF, soul, a * .82, 24);
                }
            }
            case "salvo" -> { // Completely redesigned Ghast R — ZERO 3-spike needles!
                if (phase == Wire.CUE_PROJECTILE) {
                    // Flying blazing crimson-gold molten soul-fire meteor sphere + orbiting ember rings & curved flame wake!
                    Vec3 orb = floor.add(0, .15, 0);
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
                // Channeling fear-roar concentric crimson-white sonic aura around Ghast!
                double r = ClientRoster.number(area, "radius", 4.0);
                if (warning) {
                    shockRing(g, floor.add(0, .16, 0), r, .22, 0xFFFFFF, crimson, a * .85, 32);
                    shockRing(g, floor.add(0, .20, 0), r * Math.max(.08, progress), .24, gold, fire, a * .92, 28);
                    return;
                }
                double wave = easeOut(Math.min(1, (age % 20) / 7.5));
                shockRing(g, floor.add(0, .20, 0), .8 + (r - .8) * wave, .40, 0xFFFFFF, crimson, a, 32);
                shockRing(g, floor.add(0, .85, 0), .6 + (r * .82) * wave, .26, gold, fire, a * .88, 28);
                // Orbiting blazing meteor wisps preparing to launch around Ghast
                for (int i = 0; i < 3; i++) {
                    double ang = age * .32 + i * (Math.PI * 2 / 3);
                    Vec3 wisp = floor.add(Math.cos(ang) * 1.65, 1.55 + Math.sin(ang * 2) * .25, Math.sin(ang) * 1.65);
                    crystal(g, wisp, .26, .26, gold, a * .95, 2);
                    crystal(g, wisp, .40, .40, crimson, a * .62, 2);
                }
            }
        }
    }

    private static void drawGuardian(GpuSkillFx.Geometry g, String skill, JsonObject area, boolean warning,
                                     Vec3 floor, Vec3 fwd, Vec3 side, Entity actor, double age, double progress, double a, float partial) {
        int laser = 0xFF8A2B, gold = 0xFFF3A0, cyan = 0x25D8E8, spine = 0x102830;
        switch (skill) {
            case "thread" -> { // LOL volumetric lock-on plasma laser beam from Guardian eye to target!
                Vec3 targetPt = floor.add(0, .95, 0);
                Vec3 eye = actor != null ? actor.getPosition(partial).add(0, .95, 0) : targetPt.subtract(fwd.scale(6));
                if (eye.distanceToSqr(targetPt) < 0.25) {
                    double len = ClientRoster.number(area, "range", 12);
                    targetPt = eye.add(fwd.scale(len));
                }
                if (warning) {
                    lolPlasmaLaser(g, eye, targetPt, 0.06 + 0.06 * progress, age, cyan, gold, a * 0.78, false);
                    shockRing(g, floor.add(0, .12, 0), 1.25 * (1.15 - .35 * progress), .12, gold, cyan, a * .88, 20);
                } else {
                    lolPlasmaLaser(g, eye, targetPt, 0.22, age, cyan, laser, a, false);
                    shockRing(g, floor.add(0, .12, 0), 1.15, .16, gold, cyan, a * .92, 20);
                }
            }
            case "flick" -> { // Rapidly spinning cyan-orange crystal focus rings around Guardian
                shockRing(g, floor.add(0, .85, 0), 1.35, .20, gold, cyan, a, 24);
                shockRing(g, floor.add(0, .14, 0), 1.65, .18, 0xE6FFFF, cyan, a * .9, 24);
                hexDome(g, floor, 1.05, 1.35, 5, age * .42, cyan, gold, a * .95);
            }
            case "scale" -> { // 12 bold blazing orange-gold 3D crystal spikes bursting radially outward!
                double r = ClientRoster.number(area, "radius", 3.2);
                double wave = warning ? .35 * progress : easeOut(Math.min(1, age / 5.0));
                shockRing(g, floor.add(0, .14, 0), .5 + (r - .5) * wave, .34, gold, laser, a, 28);
                for (int i = 0; i < 12; i++) {
                    double ang = i * Math.PI / 6;
                    Vec3 root = floor.add(Math.cos(ang) * .45, .75, Math.sin(ang) * .45);
                    Vec3 tip = floor.add(Math.cos(ang) * (.8 + (r - .5) * wave), .55 + .25 * (i % 2), Math.sin(ang) * (.8 + (r - .5) * wave));
                    spear(g, root, tip, 1.25, spine, laser, gold, 0xFFFFFF, a);
                }
            }
            case "prism" -> { // LOL razor-sharp thin volumetric prism laser (ZERO blue path circles!) + shattered mirror shards!
                double len = ClientRoster.number(area, "length", 14);
                Vec3 start = floor.add(0, .95, 0);
                Vec3 end = start.add(fwd.scale(len));
                if (warning) {
                    lolPlasmaLaser(g, start, end, 0.055, age, cyan, gold, a * 0.65, false);
                    return;
                }
                lolPlasmaLaser(g, start, end, 0.145, age, cyan, gold, a, false);
                // Shimmering shattered mirror-glass reflection fragments at refraction vertex!
                mirrorShards(g, end, age, a);
                crystal(g, end, .20, .34, 0xE6FFFF, a * .95, 2);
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
                    shockArc(g, floor.add(0, .08, 0), fwd, side, len * ext, Math.toRadians(28), .22, steelBright, steelMid, a * .82, 16);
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
            case "poppy" -> { // Glowing crimson poppy bloom + shimmering 5-block silver-steel ally shield pulse!
                double r = ClientRoster.number(area, "radius", 5.0);
                double wave = warning ? .35 * progress : easeOut(Math.min(1, age / 7.0));
                shockRing(g, floor.add(0, .10, 0), .8 + (r - .8) * wave, .36, steelBright, steel, a, 36);
                shockRing(g, floor.add(0, .14, 0), r * .65 * wave, .22, poppy, steelMid, a * .92, 28);
                hexDome(g, floor, 1.35, 2.35, 6, age * .18, steel, steelBright, a * .95);
                Vec3 bloom = floor.add(0, 2.85, 0);
                crystal(g, bloom, .26, .28, poppy, a, 2);
                for (int i = 0; i < 6; i++) {
                    double ang = i * Math.PI / 3 + age * .1;
                    crystal(g, bloom.add(Math.cos(ang) * .38, .08, Math.sin(ang) * .38), .16, .12, poppy, a * .95, 2);
                }
            }
            case "repair" -> { // Iron Golem 3: GIANT FORGED STEEL FIST planted upright + golden forging hammer sparks & emerald heal wave (matches repair.png!)
                double r = ClientRoster.number(area, "radius", 3.2);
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
                shockRing(g, floor.add(0, .14, 0), 1.75, .28, steelBright, steelMid, a, 24);
                hexDome(g, floor, 1.25, 2.15, 6, age * .08, steelMid, steelBright, a * .75);
                golemClampHands(g, floor, fwd, side, age, a);
            }
        }
    }

    private static void drawKillerRabbit(GpuSkillFx.Geometry g, String skill, JsonObject area, boolean warning,
                                         Vec3 floor, Vec3 fwd, Vec3 side, double age, double progress, double a) {
        int blood = 0xB80B1A, crimson = 0xE8182C, rose = 0xFF7A88, ivory = 0xFFF2F2, spine = 0x260408;
        switch (skill) {
            case "roll" -> { // Blazing blood-crimson crescent claw leap slash + arterial blood droplets!
                double r = ClientRoster.number(area, "radius", 2.3);
                double wave = warning ? .35 * progress : easeOut(Math.min(1, age / 5.5));
                slashRibbon(g, floor.add(0, .55, 0), fwd, side, r * .92, .54, -1.5, 1.5, .45, crimson, blood, a, 18);
                shockRing(g, floor.add(0, .10, 0), .4 + (r - .4) * wave, .28, rose, blood, a * .95, 24);
                for (int i = 0; i < 6; i++) {
                    double ang = i * Math.PI / 3 + age * .15;
                    Vec3 drop = floor.add(Math.cos(ang) * r * .75 * wave, .35 + .6 * Math.sin(wave * Math.PI), Math.sin(ang) * r * .75 * wave);
                    crystal(g, drop, .12, .16, blood, a * .92, 0);
                }
            }
            case "nap" -> { // Ferocious twin crossing blood-red fang-slashes + crimson burst!
                Vec3 mid = floor.add(0, .75, 0).add(fwd.scale(.85));
                slashRibbon(g, mid, fwd, side, 1.85, .54, -1.2, 1.2, .75, crimson, ivory, a, 14);
                slashRibbon(g, mid, fwd, side, 1.85, .54, -1.2, 1.2, -.75, blood, rose, a, 14);
                shockRing(g, floor.add(fwd.scale(.85)).add(0, .10, 0), 1.45, .26, rose, blood, a * .92, 20);
            }
            case "sneeze" -> { // Blood-flecked swift backward crescent arc + crimson droplets
                shockArc(g, floor.add(0, .48, 0), fwd, side, 2.0, Math.toRadians(75), .36, ivory, crimson, a, 18);
                for (int s : new int[]{-1, 1}) {
                    Vec3 p = floor.add(side.scale(s * .45)).add(0, .45, 0);
                    spear(g, p, p.add(fwd.scale(-2.6)), 1.05, spine, blood, crimson, rose, a * .92);
                }
            }
            case "grove" -> { // Iconic 5-blade blood-guillotine cone + twin crossing crimson X-slashes & splatter!
                double len = ClientRoster.number(area, "length", 3.2);
                double half = Math.toRadians(ClientRoster.number(area, "angle", 65) * 0.5);
                double ext = warning ? .22 + .35 * progress : .18 + .82 * easeOut(Math.min(1, age / 3.5));
                for (int i = -2; i <= 2; i++) {
                    Vec3 dir = sweep(fwd, side, (i / 2.0) * half * .92);
                    Vec3 root = floor.add(0, .72, 0);
                    Vec3 tip = root.add(dir.scale(len * ext)).add(0, .15, 0);
                    spear(g, root, tip, 1.75, spine, blood, crimson, ivory, a);
                }
                shockArc(g, floor.add(0, .42, 0), fwd, side, len * ext, half, .56, rose, blood, a, 24);
                shockArc(g, floor.add(0, .16, 0), fwd, side, len, half, .26, crimson, blood, a * .94, 24);
                if (!warning) {
                    slashRibbon(g, floor.add(0, .95, 0).add(fwd.scale(len * .45)), fwd, side, len * .78, .58,
                            -half * 1.15, half * 1.15, .55, blood, crimson, a, 16);
                    slashRibbon(g, floor.add(0, .95, 0).add(fwd.scale(len * .45)), fwd, side, len * .78, .58,
                            -half * 1.15, half * 1.15, -.55, crimson, ivory, a, 16);
                }
            }
        }
    }

    private static void drawMagmaCube(GpuSkillFx.Geometry g, String skill, JsonObject area, boolean warning,
                                      Vec3 floor, Vec3 fwd, Vec3 side, double age, double progress, double a) {
        int lava = 0xFF5E14, gold = 0xFFE054, white = 0xFFF7D1, basalt = 0x1E1210;
        switch (skill) {
            case "hearth" -> { // Passive magma splash burst
                double r = ClientRoster.number(area, "radius", 2.8);
                double wave = easeOut(Math.min(1, age / 5.5));
                shockRing(g, floor.add(0, .10, 0), .5 + (r - .5) * wave, .28, gold, lava, a * .9, 24);
            }
            case "splash" -> { // Instant 5.2x3.0 elliptical seismic magma fissure + basalt slabs!
                double len = ClientRoster.number(area, "length", 5.2) * .5;
                double wid = ClientRoster.number(area, "width", 3.0) * .5;
                double wave = warning ? .3 + .7 * progress : easeOut(Math.min(1, age / 5.0));
                for (int i = 0; i < 28 && g.quads.size() < g.limit; i++) {
                    double a0 = Math.PI * 2 * i / 28, a1 = Math.PI * 2 * (i + 1) / 28;
                    Vec3 p0 = floor.add(side.scale(Math.cos(a0) * wid * wave)).add(fwd.scale(Math.sin(a0) * len * wave));
                    Vec3 p1 = floor.add(side.scale(Math.cos(a1) * wid * wave)).add(fwd.scale(Math.sin(a1) * len * wave));
                    g.line(p0.add(0, .12, 0), p1.add(0, .12, 0), .18, tint(lava, a * .92));
                    g.line(p0.add(0, .15, 0), p1.add(0, .15, 0), .07, tint(gold, a));
                }
                if (!warning) {
                    for (int i = 0; i < 6; i++) {
                        double ang = i * Math.PI / 3;
                        Vec3 outDir = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                        Vec3 tan = new Vec3(-outDir.z, 0, outDir.x);
                        Vec3 p = floor.add(side.scale(Math.cos(ang) * wid * .74 * wave)).add(fwd.scale(Math.sin(ang) * len * .74 * wave));
                        stoneSlab(g, p, outDir, tan, .72, 1.15 * (1 - .28 * wave), .35, basalt, gold, a * .95);
                    }
                }
            }
            case "spring" -> { // Blazing vertical lava-spring coils + fiery splash crater on landing
                if (warning) {
                    shockRing(g, floor.add(0, .10, 0), 2.8, .18, gold, lava, a * .85, 24);
                    shockRing(g, floor.add(0, .14, 0), 2.8 * Math.max(.1, progress), .22, white, lava, a * .92, 24);
                    return;
                }
                for (int i = 0; i < 3; i++) {
                    shockRing(g, floor.add(0, .18 + i * .52, 0), 1.45 - i * .22, .22, gold, lava, a * .92, 22);
                }
                shockRing(g, floor.add(0, .10, 0), 2.8 * easeOut(Math.min(1, age / 6.0)), .34, white, lava, a, 28);
            }
            case "vent" -> { // Thick roaring 7-block molten magma river jet + scorching droplets
                double len = ClientRoster.number(area, "length", 7.0);
                double halfW = ClientRoster.number(area, "radius", .9);
                double ext = warning ? .2 + .35 * progress : easeOut(Math.min(1, .25 + age / 4.0));
                energyLane(g, floor, fwd, side, len * ext, halfW, .16, basalt, lava, gold, a);
                for (int i = -1; i <= 1; i++) {
                    Vec3 root = floor.add(0, .75, 0).add(side.scale(i * .45));
                    spear(g, root, root.add(fwd.scale(len * ext)).add(side.scale(i * .2)), 1.55, basalt, lava, gold, white, a);
                }
            }
            case "caldera" -> { // Solid basalt volcano crater + superheated bullseye core + rising erupting magma plumes!
                double outer = ClientRoster.number(area, "radius", 4.0);
                if (warning) {
                    shockRing(g, floor.add(0, .10, 0), outer, .24, gold, lava, a * .92, 36);
                    shockRing(g, floor.add(0, .11, 0), outer * .45, .18, white, gold, a * .85, 28);
                    shockRing(g, floor.add(0, .12, 0), outer * (1.0 - .78 * progress), .22, white, lava, a * .95, 28);
                } else {
                    lavaFountain(g, floor, outer * .82, 0.0, age, basalt, lava, gold, a * .92);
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
                if (!warning) {
                    // Massive decayed green fist slamming straight down from above into shattered earth!
                    double dropY = 2.45 * (1.0 - easeOut(Math.min(1, age / 3.8))) + 1.55;
                    giantFist(g, slamSpot.add(0, dropY, 0), fwd, side, 1.48, 0.14, -1.0, 0x2B3B1A, olive, 0xE6C650, a);
                    shockRing(g, slamSpot.add(0, .14, 0), 1.85 * ext, .34, 0xE6C650, olive, a * .94, 24);
                    for (int row = 1; row <= 3; row++) {
                        for (int s : new int[]{-1, 1}) {
                            Vec3 p = floor.add(fwd.scale(len * row / 3.2 * ext)).add(side.scale(s * halfW * .58));
                            stoneSlab(g, p, fwd, side, .82, .85 + .30 * row, .34, 0x363A30, ochre, a * .96);
                        }
                    }
                }
                shockArc(g, floor.add(0, .24, 0), fwd, side, len * ext, Math.toRadians(42), .34, pale, olive, a * .88, 18);
            }
            case "rend" -> { // Mutant Zombie 2: DIGS giant stone boulder UP from under Mutant Zombie's feet -> hurls in parabolic arc to target!
                double r = ClientRoster.number(area, "radius", 2.4);
                Vec3 casterPos = actor != null ? actor.getPosition(partial) : floor.subtract(fwd.scale(6.0));
                if (warning) {
                    double t = Math.clamp(progress, 0, 1);
                    shockRing(g, floor.add(0, .09, 0), r, .18, ochre, slate, a * .86, 24);
                    shockRing(g, floor.add(0, .11, 0), r * Math.max(.08, t), .14, olive, ochre, a * .84, 24);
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
                    shockRing(g, floor.add(0, .12, 0), .5 + (r + .25) * wave, .38, ochre, slate, a * .95, 28);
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
                shockRing(g, floor.add(0, .10, 0), 1.95, .24, pale, olive, a * .92, 24);
                hexDome(g, floor, 1.38, 2.15, 6, age * .26, olive, ochre, a * .88);
            }
            case "carrion" -> { // Heavy dark-earth seismic 3-hop slam shockwave + dark bruised terror ring!
                double r = ClientRoster.number(area, "radius", 2.6);
                double wave = warning ? .35 * progress : easeOut(Math.min(1, age / 6.0));
                shockRing(g, floor.add(0, .14, 0), .6 + (r + .45) * wave, .44, ochre, olive, a, 32);
                shockRing(g, floor.add(0, .20, 0), .4 + r * wave, .28, 0x5A3E63, slate, a * .92, 26);
                if (!warning) {
                    for (int i = 0; i < 6; i++) {
                        double ang = i * Math.PI / 3;
                        Vec3 outDir = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                        Vec3 tan = new Vec3(-outDir.z, 0, outDir.x);
                        stoneSlab(g, floor.add(outDir.scale(r * .78 * wave)), outDir, tan,
                                .74, 1.25 * (1 - .25 * wave), .34, 0x363930, ochre, a * .96);
                    }
                }
            }
        }
    }

    private static void drawPanda(GpuSkillFx.Geometry g, String skill, JsonObject area, boolean warning,
                                  Vec3 floor, Vec3 fwd, Vec3 side, double age, double progress, double a) {
        // Bold high-contrast Black & White Tai Chi Yin-Yang palette (gold ONLY as subtle trim; keep R bamboo green!)
        int ink = 0x101318, white = 0xFAFBFD, goldTrim = 0xE6C667, bamboo = 0x4EE856;
        switch (skill) {
            case "roll" -> { // High-contrast spinning Black & White Yin-Yang vortex!
                yinYangDisc(g, floor, 1.65, age * 1.6, a * .92);
                slashRibbon(g, floor.add(0, .85, 0), fwd, side, 1.55, .48, age * .6, age * .6 + 2.8, .25, white, goldTrim, a, 14);
                slashRibbon(g, floor.add(0, .85, 0), fwd, side, 1.55, .48, age * .6 + Math.PI, age * .6 + Math.PI + 2.8, -.25, ink, white, a * .95, 14);
                for (int s : new int[]{-1, 1}) {
                    Vec3 p = floor.add(side.scale(s * .8)).add(0, .45, 0);
                    g.line(p, p.add(fwd.scale(-2.8)), .065, tint(s > 0 ? white : ink, a * .94));
                }
            }
            case "nap" -> { // Swirling Black & White Yin-Yang Tai Chi meditation field!
                double r = ClientRoster.number(area, "radius", 3.2);
                if (warning) {
                    shockRing(g, floor.add(0, .10, 0), r, .20, white, ink, a * .88, 28);
                    shockRing(g, floor.add(0, .12, 0), r * Math.max(.1, progress), .18, goldTrim, white, a * .85, 24);
                    return;
                }
                yinYangDisc(g, floor, r * .92, age * .75, a * .92);
                shockRing(g, floor.add(0, .14, 0), r * (.25 + .75 * ((age * .09) % 1.0)), .18, white, ink, a * .88, 28);
                for (int s : new int[]{-1, 1}) {
                    double ang = age * .22 + (s < 0 ? Math.PI : 0);
                    Vec3 orb = floor.add(Math.cos(ang) * 1.55, .65, Math.sin(ang) * 1.55);
                    crystal(g, orb, .28, .28, s > 0 ? white : ink, a, s > 0 ? 2 : 0);
                    crystal(g, orb, .34, .34, goldTrim, a * .32, 2);
                }
            }
            case "sneeze" -> { // High-contrast Black & White Tai Chi conical ink-and-cloud shockwave!
                double len = ClientRoster.number(area, "length", 4.0);
                double half = Math.toRadians(ClientRoster.number(area, "angle", 85) * 0.5);
                double ext = warning ? .2 + .35 * progress : .18 + .82 * easeOut(Math.min(1, age / 4.5));
                shockArc(g, floor.add(0, .45, 0), fwd, side, len * ext, half, .52, white, ink, a, 24);
                shockArc(g, floor.add(0, .28, 0), fwd, side, len * Math.max(.1, ext - .18), half * .90, .26, goldTrim, white, a * .75, 20);
                for (int i = -2; i <= 2; i++) {
                    Vec3 dir = sweep(fwd, side, (i / 2.0) * half * .85);
                    boolean isYang = (i & 1) == 0;
                    spear(g, floor.add(0, .75, 0), floor.add(dir.scale(len * ext)).add(0, .55, 0),
                            1.15, ink, isYang ? white : ink, isYang ? goldTrim : white, white, a * .94);
                }
            }
            case "grove" -> { // Luminous emerald bamboo prison ring (kept lush green!)
                double r = ClientRoster.number(area, "radius", 3.6);
                double scale = warning ? .35 + .65 * progress : 1.0;
                shockRing(g, floor.add(0, .10, 0), r * scale, .30, white, bamboo, a * .95, 32);
                shockRing(g, floor.add(0, .12, 0), r * .52 * scale, .16, goldTrim, bamboo, a * .85, 24);
                if (!warning) {
                    for (int i = 0; i < 8; i++) {
                        double ang = i * Math.PI / 4;
                        bambooStalk(g, floor.add(Math.cos(ang) * r * .92, 0, Math.sin(ang) * r * .92),
                                2.8 + .4 * (i % 2), age, i, 0x1E6B24, bamboo, goldTrim, a * .92);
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
            double r = skill.equals("tear") ? 2.6 : 2.2;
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
            case "ghast" -> skill.equals("feint") ? new int[]{0x6CE6FF, 0xFFFFFF} : new int[]{0xFF5A1F, 0xFFE580};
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
