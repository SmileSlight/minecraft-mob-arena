package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.visual.ExpansionVisualsA.Shot;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/**
 * Bespoke multi-layer GPU VFX for Engine V2 Modules 3 & 4 (Evoker, Zombie, Cave Spider,
 * Drowned, Husk, Bee, Witch, Spider Jockey, Giant, Breeze, Elder Guardian, Iron Golem,
 * Zombie Villager, Zombie Horse, Mutant Zombie, Zoglin, Killer Rabbit, Vindicator,
 * Skeleton Horse Rider, Zombie Nautilus, Piglin Brute, Camel Husk, Slime & Hoglin).
 */
final class EngineV2SignaturesB {
    private EngineV2SignaturesB() {}

    static boolean draw(GpuSkillFx.Geometry g, String id, Vec3 at, Vec3 data, double age, double t, double a) {
        double u = easeOut(t);
        double radius = Math.clamp(data.x > 0.05 ? data.x : 2.2, 0.5, 12.0);
        Vec3 floor = at.add(0, 0.08, 0);
        Vec3 end = at.add(data);
        Vec3 fwd = flatDir(data);
        Vec3 side = rightOf(fwd);

        switch (id) {
            // ==================== EVOKER ====================
            case "visual:v23_evoker_soldier" -> {
                Vec3 core = floor.add(0, 0.95 + 0.12 * Math.sin(age * 0.24), 0);
                // Spectral armored blade-soldier silhouette + hovering spear + golden Azir command circle
                fistBox(g, core, fwd, side, UP, 0.22, 0.28, 0.42, 0x1E2E4A, 0x4A9CE6, 0xBCEEFF, a * 0.9);
                crystal(g, core.add(0, 0.56, 0), 0.18, 0.26, 0x9EEBFF, a * 0.95, 2);
                for (int s : new int[]{-1, 1}) {
                    Vec3 wing = core.add(side.scale(s * 0.55)).add(0, 0.28 + 0.08 * Math.sin(age * 0.35), 0);
                    spear(g, core.add(side.scale(s * 0.24)), wing, 0.75, 0x1E3050, 0x5AB8FF, 0xA8F2FF, 0xFFFFFF, a * 0.85);
                }
                spear(g, core.add(side.scale(0.35)).add(0, -0.35, 0),
                        core.add(side.scale(0.35)).add(fwd.scale(0.95)).add(0, 0.45, 0),
                        1.0, 0x263B58, 0x62C4FF, 0xD6F8FF, 0xFFFFFF, a);
                g.ring(floor, UP, Math.min(radius, 1.9), 0.045, tint(0x7CD5FF, a * 0.78), 28);
                g.ring(floor.add(0, 0.04, 0), UP, 0.68, 0.03, tint(0xFFE082, a * 0.72), 20);
                return true;
            }
            case "visual:v23_evoker_charge", "visual:v23_evoker_slash" -> {
                boolean slash = id.endsWith("slash");
                Vec3 head = at.lerp(end, unit(t * 1.9));
                spear(g, at.lerp(end, Math.max(0, t * 1.9 - 0.55)), head, slash ? 1.15 : 1.45,
                        0x1C3554, 0x52B8FF, 0xB8F5FF, 0xFFFFFF, a);
                g.line(at, end, slash ? 0.06 : 0.11, tint(0x7CD5FF, a * 0.65));
                if (slash) slashRibbon(g, end, fwd, side, 1.35, 0.32, -1.2, 1.2, 0.25, 0x58BFFF, 0xE8FFFF, a, 12);
                return true;
            }
            case "visual:v23_evoker_jaw_warn", "visual:v23_evoker_jaw" -> {
                double len = Math.clamp(data.horizontalDistance(), 1.5, 11.0);
                if (id.endsWith("warn")) {
                    energyLane(g, floor, fwd, side, len, 0.45, 0.06, 0x243A5E, 0x64B8F0, 0xD4F6FF, a * 0.72);
                } else {
                    dragonJaws(g, floor.add(fwd.scale(len * 0.35)), fwd, side, len * 0.68, 0.55, u,
                            0x334054, 0x72C4FF, 0xF0FDFF, a);
                }
                return true;
            }

            // ==================== ZOMBIE ====================
            case "visual:v23_zombie_grave" -> {
                stoneSlab(g, floor, new Vec3(0, 0, 1), new Vec3(1, 0, 0), 0.58, 0.85, 0.12, 0x3D4642, 0x74E668, a * 0.92);
                crystal(g, floor.add(0, 0.95 + 0.08 * Math.sin(age * 0.25), 0), 0.12, 0.22, 0x8AFF6E, a * 0.9, 2);
                g.ring(floor, UP, 0.78, 0.04, tint(0x52A84B, a * 0.68), 18);
                return true;
            }
            case "visual:v23_zombie_grave_cage" -> {
                // Yorick-style circular ring of grasping necrotic grave hands trapping enemies inside!
                shockRing(g, floor, radius, 0.12, 0xA8FF8C, 0x3D8236, a * 0.88, 32);
                int pillars = 8;
                for (int i = 0; i < pillars; i++) {
                    double ang = i * Math.TAU / pillars;
                    Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    Vec3 p = floor.add(d.scale(radius));
                    graveHand(g, p, d.scale(-1), 1.35, 0.45 + 0.15 * Math.sin(age * 0.2 + i), a * 0.94);
                    Vec3 nextP = floor.add(Math.cos(ang + Math.TAU / pillars) * radius, 0, Math.sin(ang + Math.TAU / pillars) * radius);
                    g.line(p.add(0, 0.9, 0), nextP.add(0, 0.9, 0), 0.055, tint(0x74E668, a * 0.72));
                }
                return true;
            }
            case "visual:v23_zombie_flesh_strike" -> {
                // 1:1 6.5m x 2.2m forward rectangular graveyard eruption: 4 3D stone tombstones + 8 grasping undead grave hands!
                double len = Math.clamp(data.horizontalDistance(), 2.0, 7.5);
                double rise = Math.sin(Math.min(1.0, u * 1.35) * Math.PI * 0.5) * (1.0 - 0.35 * Math.max(0.0, (t - 0.65) / 0.35));
                for (int i = 1; i <= 4 && g.quads.size() + 20 < g.limit; i++) {
                    double d = len * (i / 4.3);
                    int s = (i & 1) == 0 ? 1 : -1;
                    Vec3 slabPos = floor.add(fwd.scale(d)).add(side.scale(s * 0.58));
                    stoneSlab(g, slabPos, sweep(fwd, side, s * 0.18), side, 0.42, 0.92 * rise, 0.16, 0x353D38, 0x82E65C, a * 0.94);
                }
                for (int hIdx = 0; hIdx < 8 && g.quads.size() + 14 < g.limit; hIdx++) {
                    double d = 0.65 + (len - 0.95) * (hIdx / 7.0);
                    double lat = Math.sin(hIdx * 2.3 + 0.5) * 0.82;
                    Vec3 handPos = floor.add(fwd.scale(d)).add(side.scale(lat));
                    graveHand(g, handPos, sweep(fwd, side, Math.cos(hIdx * 1.7) * 0.75),
                            (0.85 + (hIdx % 3) * 0.18) * rise, 0.45 + 0.35 * Math.sin(age * 0.4 + hIdx), a * 0.95);
                }
                return true;
            }
            case "visual:v23_zombie_grave_raise", "visual:v23_zombie_abomination" -> {
                boolean mega = id.endsWith("abomination");
                int hands = mega ? 4 : 3;
                double r = mega ? Math.min(1.15, radius) * 0.82 : 1.05;
                for (int i = 0; i < hands; i++) {
                    double ang = i * Math.TAU / hands + age * 0.06;
                    Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    graveHand(g, floor.add(d.scale(r * (0.45 + 0.45 * u))), d.scale(-1),
                            (mega ? 1.35 : 1.1) * (1 - 0.35 * t), 0.5 + 0.4 * u, a);
                }
                shockRing(g, floor, r * u, mega ? 0.12 : 0.09, 0xA8FF8C, 0x438C3B, a, 24);
                return true;
            }

            // ==================== CAVE SPIDER ====================
            case "visual:v23_cave_bite_cone" -> {
                // #12a Unmistakable Sculpted 3D Curved Arachnid Chelicerae & Venomous Fangs clamping shut!
                // Dark obsidian chitin basal mandibles -> curved ivory-bone fang tusks -> glowing emerald venom tips + dripping venom threads!
                double reach = Math.clamp(data.horizontalDistance(), 2.4, 3.8);
                double clampU = easeOut(Math.min(1.0, t * 1.45));
                // Open wide (48°) -> snap inward tightly across centerline (-10° overlap!)
                double jawAng = Math.toRadians(48.0 * (1.0 - clampU) - 8.0 * clampU);
                Vec3 mouth = at.add(0, 0.56, 0).add(fwd.scale(0.26));
                int chitinRoot = 0x161B22, chitinMid = 0x2B333E;
                int fangBone = 0xEAE3CC, fangShadow = 0x9C927A;
                int venomCore = 0x38F274, venomGlow = 0xD8FFBA;

                for (int s : new int[]{-1, 1}) {
                    Vec3 root = mouth.add(side.scale(s * (0.44 - 0.12 * clampU))).add(0, 0.08, 0);
                    Vec3 outward = sweep(fwd, side, s * (jawAng + 0.42));
                    Vec3 midJoint = root.add(outward.scale(reach * 0.48)).add(0, 0.10 * (1.0 - clampU), 0);
                    Vec3 hookAxis = sweep(fwd, side, s * (jawAng - 0.36));
                    Vec3 fangKnee = midJoint.add(hookAxis.scale(reach * 0.30));
                    Vec3 fangTip = fangKnee.add(sweep(fwd, side, -s * (0.58 + 0.28 * clampU)).scale(reach * 0.26))
                            .add(0, -0.10 * clampU, 0);

                    // Basal dark-chitin mandible segment
                    fistBox(g, root.lerp(midJoint, 0.5), outward, rightOf(outward), UP,
                            root.distanceTo(midJoint) * 0.54, 0.15, 0.14, chitinRoot, chitinMid, fangShadow, a);
                    // Curved 3D ivory-bone fang shaft + razor-hooked venomous tip!
                    fistBox(g, midJoint.lerp(fangKnee, 0.5), hookAxis, rightOf(hookAxis), UP,
                            midJoint.distanceTo(fangKnee) * 0.55, 0.115, 0.105, fangShadow, fangBone, 0xFFFDF4, a);
                    spear(g, fangKnee, fangTip, 0.72, fangShadow, fangBone, venomCore, venomGlow, a);
                    // Inner serrated chitin denticles along the fang's inner curve
                    for (int tooth = 1; tooth <= 2; tooth++) {
                        Vec3 tb = midJoint.lerp(fangKnee, tooth / 3.0);
                        Vec3 tp = tb.add(side.scale(-s * 0.18)).add(fwd.scale(0.08));
                        g.surface(tb.subtract(fwd.scale(0.07)), tb.add(fwd.scale(0.07)), tp, tp, tint(fangBone, a * 0.96), 0);
                    }
                    // Venom channel groove & dripping emerald toxin globules at the fang tip!
                    g.line(midJoint.add(0, 0.03, 0), fangTip, 0.045, tint(venomCore, a * 0.94));
                    crystal(g, fangTip, 0.075, 0.11, venomGlow, a * 0.96, 2);
                }
                // Bite clamp shock burst & flying venom droplets at jaw collision point!
                if (clampU > 0.55) {
                    double bite = (clampU - 0.55) / 0.45;
                    Vec3 biteCenter = mouth.add(fwd.scale(reach * 0.78));
                    crystal(g, biteCenter, 0.18 * (1.0 - 0.5 * bite), 0.26 * (1.0 - 0.4 * bite), venomGlow, a * (1.0 - 0.4 * bite), 2);
                    for (int d = 0; d < 5; d++) {
                        double da = (d - 2) * 0.42;
                        Vec3 drop = biteCenter.add(sweep(fwd, side, da).scale(0.25 + 0.65 * bite))
                                .add(0, 0.18 * Math.sin(bite * Math.PI) - 0.12 * bite, 0);
                        crystal(g, drop, 0.052, 0.072, d % 2 == 0 ? venomCore : venomGlow, a * (1.0 - 0.5 * bite), 2);
                    }
                }
                return true;
            }
            case "visual:v23_cave_petrify_target" -> {
                // #12c 3D Petrified Stone Crust encasing targets hit by Cave Spider R!
                double hw = Math.clamp(data.x * 0.62, 0.34, 0.95);
                double hh = Math.clamp(data.y, 0.85, 2.6);
                boolean fullStone = data.z >= 0.85;
                int stoneDark = 0x3A3F3D, stoneMid = 0x5E6461, stoneLight = 0x8A918D, venomVein = 0x42EA78;
                double crustA = a * (fullStone ? 0.92 : 0.68);
                // Multi-faceted jagged grey stone plates wrapping lower legs, torso & shoulders
                int plates = fullStone ? 6 : 4;
                for (int i = 0; i < plates && g.quads.size() + 16 < g.limit; i++) {
                    double ang = i * (Math.TAU / plates) + 0.3;
                    Vec3 radial = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    Vec3 plateBase = floor.add(radial.scale(hw * 0.78));
                    double ph = hh * (0.48 + 0.24 * (i % 2));
                    stoneSlab(g, plateBase, radial, rightOf(radial), hw * 0.85, ph, -0.14,
                            (i % 2 == 0) ? stoneMid : stoneDark, venomVein, crustA);
                }
                // Glowing emerald petrification fissure lines & crumbling calcified dust motes
                for (int k = 0; k < 4; k++) {
                    double ka = age * 0.08 + k * (Math.PI * 0.5);
                    Vec3 mote = floor.add(Math.cos(ka) * (hw + 0.16), hh * (0.25 + 0.55 * ((k * 0.37 + age * 0.03) % 1.0)), Math.sin(ka) * (hw + 0.16));
                    crystal(g, mote, 0.055, 0.065, k % 2 == 0 ? stoneLight : venomVein, crustA * 0.88, 0);
                }
                return true;
            }
            case "visual:v23_cave_fang" -> {
                // Compact E-trap venom needle dart flying from triggered venom box to victim (NOT giant green poles!)
                double p = unit(t * 1.65);
                Vec3 head = at.lerp(end, p);
                Vec3 tail = at.lerp(end, Math.max(0.0, p - 0.28));
                spear(g, tail, head, 0.52, 0x0A3316, 0x22B84A, 0x8CFF68, 0xF2FFE0, a * 0.95);
                crystal(g, head, 0.08, 0.11, 0x9EFF7A, a * 0.90, 2);
                return true;
            }
            case "visual:v23_cave_mire_lob" -> {
                // High-arcing glowing toxic venom glob lobbed from Cave Spider to landing zone!
                double p = unit(t * 1.45);
                Vec3 cur = at.lerp(end, p).add(0, Math.sin(p * Math.PI) * 1.45, 0);
                Vec3 prev = at.lerp(end, Math.max(0.0, p - 0.18)).add(0, Math.sin(Math.max(0.0, p - 0.18) * Math.PI) * 1.45, 0);
                crystal(g, cur, 0.26, 0.26, 0x72FF68, a, 2);
                crystal(g, cur, 0.14, 0.14, 0xF0FFD6, a, 2);
                g.line(prev, cur, 0.11, tint(0x34D854, a * 0.85));
                g.line(prev, cur, 0.045, tint(0xDCFFAC, a * 0.95));
                return true;
            }
            case "visual:v23_cave_toxic_mire" -> {
                // Organic irregular bubbling dark-emerald toxic swamp (ZERO hard circle rims or geometric web grids!)
                double r = Math.clamp(data.horizontalDistance(), 2.2, 4.0);
                double grow = easeOut(Math.min(1.0, 0.35 + age / 4.5));
                // Low drifting toxic swamp vapor lobes arranged with Golden-Angle irregularity
                for (int m = 0; m < 8 && g.quads.size() + 24 < g.limit; m++) {
                    double ang = m * 2.39996 + age * ((m & 1) == 0 ? 0.018 : -0.015);
                    double dist = r * (0.18 + 0.52 * ((m * 5 + 1) % 7) / 6.0) * grow;
                    double puffR = (0.48 + 0.16 * (m % 3)) * grow;
                    Vec3 vapor = floor.add(Math.cos(ang) * dist, 0.12 + 0.06 * Math.sin(age * 0.14 + m), Math.sin(ang) * dist);
                    roundSmokePuff3D(g, vapor, puffR, puffR * 0.36, 0x072612, 0x1B6E34, a * 0.46);
                }
                // Irregular rising & popping 3D toxic acid blisters across the mire!
                for (int i = 0; i < 9 && g.quads.size() + 16 < g.limit; i++) {
                    double cycle = (age * 0.062 + i * 0.137) % 1.0;
                    double ang = i * 2.39996 + Math.floor(age * 0.062 + i * 0.137) * 0.9;
                    double dist = r * (0.14 + 0.68 * ((i * 11 + 3) % 9) / 8.0) * grow;
                    double blisterR = (0.11 + 0.14 * Math.sin(cycle * Math.PI)) * grow;
                    Vec3 bPos = floor.add(Math.cos(ang) * dist, 0.07 + cycle * 0.32, Math.sin(ang) * dist);
                    roundSmokePuff3D(g, bPos, blisterR, blisterR * 0.86, 0x145C2A, (i % 3 == 0) ? 0x7CFF68 : 0x2CE062,
                            Math.sin(cycle * Math.PI) * a * 0.86);
                    if (cycle > 0.78) {
                        double pop = (cycle - 0.78) / 0.22;
                        for (int sp = 0; sp < 3; sp++) {
                            double sa = ang + sp * (Math.TAU / 3.0);
                            Vec3 drop = bPos.add(Math.cos(sa) * 0.24 * pop, 0.14 * Math.sin(pop * Math.PI), Math.sin(sa) * 0.24 * pop);
                            crystal(g, drop, 0.045 * (1.0 - pop), 0.065 * (1.0 - pop), 0xB8FF7C, a * (1.0 - pop) * 0.9, 2);
                        }
                    }
                }
                return true;
            }
            case "visual:v23_cave_venom_box", "visual:v23_cave_venom_box_stealth", "visual:v23_cave_venom_box_pop" -> {
                SculptedVfxProps.sculptedVenomBox(g, floor, radius,
                        id.endsWith("pop"), id.endsWith("stealth"), age, a);
                return true;
            }
            case "visual:v23_cave_tripwire" -> {
                silkStrand3D(g, at, end, 0.06, 0.045, 0.03, age, 0x62E66E, 0xD8FFD4, a * 0.88, 12);
                crystal(g, at, 0.16, 0.22, 0x6EFF78, a * 0.9, 2);
                crystal(g, end, 0.16, 0.22, 0x6EFF78, a * 0.9, 2);
                return true;
            }
            case "visual:v23_cave_wire_snap" -> {
                orbWeaverWeb3D(g, floor, radius * (0.5 + 0.5 * u), 8, 2, u, age, 0x58E864, 0xD4FF9E, false, a);
                shockRing(g, floor, radius * u, 0.12, 0xC4FF94, 0x2EB845, a, 24);
                return true;
            }
            case "visual:v23_cave_petrify_cone", "visual:v23_cave_petrify" -> {
                // #12c Gorgon Petrifying Venom Miasma + Calcified Dust/Sandstone Gravel + Petrified Corroded Ground Crust
                // (Fixed golden-angle distribution & removed the bugged 1-sided row of 7 vertical spikes!)
                double r = Math.clamp(data.horizontalDistance() > 0.5 ? data.horizontalDistance() : radius, 3.0, 7.2);
                double half = Math.toRadians(41.0);
                Vec3 eyes = at.add(0, 0.58, 0).add(fwd.scale(0.28));

                // 1. Twin blazing Gorgon spider-eye flares
                double eyeFlash = Math.max(0.0, 1.0 - t * 1.15);
                if (eyeFlash > 0.04) {
                    for (int s : new int[]{-1, 1}) {
                        Vec3 ep = eyes.add(side.scale(s * 0.17));
                        crystal(g, ep, 0.12 * eyeFlash, 0.18 * eyeFlash, 0xECFFD4, a * eyeFlash, 2);
                        g.ring(ep, fwd, 0.18 + 0.24 * u, 0.045, tint(0x52F274, a * eyeFlash * 0.90), 12);
                    }
                }

                // 2. Corroded & Petrified Cracked Grey-Stone Ground Crust across the entire cone that slowly fades back!
                int radSteps = 4, angSteps = 7;
                double reachNow = r * Math.min(1.0, 0.25 + 0.75 * u);
                for (int ri = 0; ri < radSteps && g.quads.size() + 14 < g.limit; ri++) {
                    double r0 = reachNow * (ri / (double) radSteps);
                    double r1 = reachNow * ((ri + 1) / (double) radSteps);
                    for (int ai = 0; ai < angSteps && g.quads.size() + 2 < g.limit; ai++) {
                        double a0 = -half + (2.0 * half) * (ai / (double) angSteps);
                        double a1 = -half + (2.0 * half) * ((ai + 1) / (double) angSteps);
                        Vec3 d0 = sweep(fwd, side, a0), d1 = sweep(fwd, side, a1);
                        Vec3 p00 = floor.add(d0.scale(r0)).add(0, 0.014, 0);
                        Vec3 p10 = floor.add(d0.scale(r1)).add(0, 0.014, 0);
                        Vec3 p11 = floor.add(d1.scale(r1)).add(0, 0.014, 0);
                        Vec3 p01 = floor.add(d1.scale(r0)).add(0, 0.014, 0);
                        int petrifiedTile = ((ri + ai) & 1) == 0 ? 0x525855 : 0x3D4340;
                        double tileFade = a * (1.0 - 0.22 * (ri / (double) radSteps)) * 0.76;
                        g.surface(p00, p10, p11, p01, tint(petrifiedTile, tileFade), 0);
                        if (((ri * 3 + ai) % 4) == 0) {
                            g.line(p00.add(0, 0.008, 0), p11.add(0, 0.008, 0), 0.026, tint(0x46E076, tileFade * 0.82));
                        }
                    }
                }

                // 3. Volumetric Billowing Venom-Miasma Clouds & Swirling Calcified Ash/Sandstone Gravel Dust!
                int miasmaClouds = 14;
                for (int m = 0; m < miasmaClouds && g.quads.size() + 18 < g.limit; m++) {
                    double frac = 0.16 + 0.80 * ((m + 0.5) / miasmaClouds);
                    if (frac > u * 1.12) continue;
                    // Balanced symmetric spread across [-0.88, +0.88] of cone angle!
                    double lat = Math.sin(m * 2.39996 + 0.7) * 0.86;
                    Vec3 ray = sweep(fwd, side, half * lat);
                    double puffR = (0.44 + 0.26 * frac + 0.12 * (m % 3));
                    double lift = 0.22 + 0.42 * frac + 0.12 * Math.sin(age * 0.25 + m);
                    Vec3 cloudPos = floor.add(ray.scale(r * frac)).add(0, lift, 0);
                    int mDark = (m % 3 == 0) ? 0x2F3633 : 0x103820;
                    int mMid = (m % 3 == 0) ? 0x6E7570 : 0x2DB85E;
                    roundSmokePuff3D(g, cloudPos, puffR, puffR * 0.52, mDark, mMid, a * 0.52);
                }

                // 4. Swirling Calcified Sand, Pebble & Petrified Gravel Particles tumbling through the toxic gale!
                int gravelCount = 16;
                for (int k = 0; k < gravelCount && g.quads.size() + 10 < g.limit; k++) {
                    double kf = ((k * 0.381966 + t * 0.85) % 1.0);
                    double kLat = Math.cos(k * 1.93 + age * 0.06) * 0.90;
                    Vec3 kRay = sweep(fwd, side, half * kLat);
                    Vec3 gPos = floor.add(kRay.scale(r * (0.14 + 0.84 * kf)))
                            .add(0, 0.12 + 0.68 * Math.sin(kf * Math.PI) + 0.10 * (k % 3), 0);
                    int dustCol = (k % 3 == 0) ? 0x9E9684 : ((k % 3 == 1) ? 0x6C726E : 0x66F08A);
                    crystal(g, gPos, 0.06 + 0.03 * (k % 2), 0.055 + 0.025 * (k % 3), dustCol, a * 0.88, 0);
                }
                return true;
            }

            // ==================== DROWNED (PYKE) ====================
            case "visual:v23_drowned_stab", "visual:v23_drowned_harpoon" -> {
                boolean harpoon = id.endsWith("harpoon");
                double totalDist = Math.max(0.4, at.distanceTo(end));
                double flown;
                if (harpoon && g.propsOnly()) {
                    // Match server EngineV2Projectile & RosterSignatures.flight (1.25 blocks/tick = 25.0 m/s) 1:1 in live gameplay!
                    flown = 1.25 * age;
                    if (flown >= totalDist) return true;
                } else {
                    flown = totalDist * (harpoon ? unit(t * 1.04) : unit(t * 1.65));
                }
                double flight = unit(flown / totalDist);
                Vec3 pos = at.lerp(end, flight);
                Vec3 dir = end.subtract(at).scale(1.0 / totalDist);
                Vec3 right = rightOf(dir);
                Vec3 up = right.cross(dir).normalize();
                thrownTrident(g, at, end, flight, 0, a);

                // Water wake strictly anchored BEHIND the rear butt of the 3D trident shaft (pos - 1.25*dir)!
                double shaftButtOffset = harpoon ? 1.25 : 0.85;
                double buttTravelled = Math.max(0.0, flown - shaftButtOffset);
                double wakeLen = Math.min(buttTravelled, harpoon ? 3.1 : 1.9);
                if (wakeLen > 0.16) {
                    Vec3 shaftButt = pos.subtract(dir.scale(shaftButtOffset));
                    Vec3 wakeTail = shaftButt.subtract(dir.scale(wakeLen));
                    // Central pressurized hydro-core stream trailing strictly behind shaftButt
                    g.line(wakeTail, shaftButt, 0.095, tint(0x0E7C86, a * 0.60));
                    g.line(shaftButt.subtract(dir.scale(wakeLen * 0.62)), shaftButt, 0.048, tint(0x9EFFF8, a * 0.88));
                    int segs = harpoon ? 11 : 7;
                    for (int strand = -1; strand <= 1; strand += 2) {
                        Vec3 prev = wakeTail;
                        for (int s = 1; s <= segs; s++) {
                            double f = s / (double) segs;
                            double swirl = f * 5.8 - age * 0.90 + (strand > 0 ? 0 : Math.PI);
                            double rad = (harpoon ? 0.16 : 0.11) * (1.0 - f) * (0.35 + 0.65 * f) * 1.6;
                            Vec3 cur = wakeTail.lerp(shaftButt, f)
                                    .add(right.scale(Math.cos(swirl) * rad))
                                    .add(up.scale(Math.sin(swirl) * rad));
                            g.line(prev, cur, 0.032 + 0.020 * f,
                                    tint(strand > 0 ? 0x2CE8DC : 0xD8FFFF, a * (0.18 + 0.72 * f)));
                            prev = cur;
                        }
                    }
                }
                return true;
            }
            case "visual:v23_drowned_harpoon_hit" -> {
                // Explosive 3D ocean water-geyser & bursting seafoam droplets on harpoon/stab target impact!
                double pop = easeOut(Math.min(1.0, 0.22 + t * 1.4));
                double fade = a * (1.0 - 0.55 * t);
                Vec3 hitCenter = floor.add(0, 0.72, 0);
                for (int i = 0; i < 8 && g.quads.size() + 6 < g.limit; i++) {
                    double ang = i * (Math.TAU / 8.0) + 0.25;
                    Vec3 radial = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    Vec3 jetTip = hitCenter.add(radial.scale(radius * 0.85 * pop))
                            .add(0, 0.55 * Math.sin(pop * Math.PI) + (i % 2) * 0.22, 0);
                    g.line(hitCenter, jetTip, 0.075 * (1.0 - 0.35 * t), tint(i % 2 == 0 ? 0x2CE8DC : 0xE6FFFF, fade * 0.95));
                    crystal(g, jetTip, 0.11 * (1.0 - 0.3 * t), 0.15 * (1.0 - 0.3 * t),
                            i % 2 == 0 ? 0x58FFF0 : 0xFFFFFF, fade * 0.92, 2);
                }
                return true;
            }
            case "visual:v23_drowned_swim" -> {
                // Submerged abyssal shark-fin & glowing stealth water ripples circling Drowned's feet
                double r = 1.25 + 0.18 * Math.sin(age * 0.35);
                shockRing(g, floor, r, 0.10, 0x9EFFF5, 0x208C8A, a * 0.72, 26);
                g.ring(floor.add(0, 0.05, 0), UP, r * 0.68, 0.055, tint(0x46F2E8, a * 0.68), 22);
                double finAng = age * 0.24;
                Vec3 finDir = new Vec3(Math.cos(finAng), 0, Math.sin(finAng));
                Vec3 finTan = new Vec3(-finDir.z, 0, finDir.x);
                Vec3 finBase = floor.add(finDir.scale(r * 0.82));
                g.surface(finBase.subtract(finTan.scale(0.28)), finBase.add(finTan.scale(0.32)),
                        finBase.add(finTan.scale(0.08)).add(0, 0.56, 0), finBase.subtract(finTan.scale(0.12)).add(0, 0.28, 0),
                        tint(0x2AE6DC, a * 0.84), 2);
                g.line(finBase.add(finTan.scale(0.32)), finBase.add(finTan.scale(0.08)).add(0, 0.56, 0), 0.045, tint(0xD8FFFA, a * 0.92));
                return true;
            }
            case "visual:v23_drowned_waterway" -> {
                // 4-second tidal waterway segment left along Drowned's stealth swim path for allies
                shockRing(g, floor, radius, 0.085, 0x98FFF6, 0x1C8E8C, a * 0.56, 22);
                g.ring(floor.add(0, 0.04, 0), UP, radius * 0.58, 0.045, tint(0x4CF2E6, a * 0.52), 18);
                return true;
            }
            case "visual:v23_drowned_phantom" -> {
                // High-precision sculpted 3D Abyssal Sea-Wraith Phantom holding a glowing 3-pronged spectral trident!
                Vec3 pFwd = data.horizontalDistanceSqr() > 1e-4 ? flatDir(data) : new Vec3(0, 0, 1);
                Vec3 pSide = rightOf(pFwd);
                SculptedVfxProps.sculptedDrownedWraith(g, floor, pFwd, pSide, age, a);
                return true;
            }
            case "visual:v23_feud_drag" -> {
                // Zombified Piglin E 3D chain & hook are rendered with live victim tracking by ArmChainHookVisuals (zero fallback ring!)
                return true;
            }
            case "visual:v23_drowned_phantom_return" -> {
                // 3D Spectral Sea-Wraith Phantom surging back into Drowned inside a crashing tidal wave (ZERO laser beam pillar!)
                Vec3 cur = at.lerp(end, u);
                Vec3 surfFloor = new Vec3(cur.x, floor.y, cur.z);
                SculptedVfxProps.sculptedDrownedWraith(g, surfFloor, fwd, side, age * 1.6, a * 0.96);
                oceanWaveCrest(g, surfFloor.add(0, 0.05, 0), fwd, side, age, 1.25, true, 0x0D363E, 0x2CC8C0, 0xD8FFFA, a * 0.92);
                // Trailing spectral afterimage echo + foaming ground wake behind the rushing phantom
                if (u > 0.16) {
                    Vec3 echoPos = at.lerp(end, Math.max(0.0, u - 0.18));
                    SculptedVfxProps.sculptedDrownedWraith(g, new Vec3(echoPos.x, floor.y, echoPos.z), fwd, side, age, a * 0.38);
                }
                for (int s : new int[]{-1, 1}) {
                    Vec3 wakeBack = surfFloor.subtract(fwd.scale(Math.min(1.6, at.distanceTo(cur) * 0.55)))
                            .add(side.scale(s * 0.62)).add(0, 0.08, 0);
                    g.line(surfFloor.add(fwd.scale(0.35)).add(0, 0.14, 0), wakeBack, 0.065, tint(0x8EFFF4, a * 0.78));
                }
                return true;
            }
            case "visual:v23_drowned_x_warn", "visual:v23_drowned_x_strike" -> {
                boolean strike = id.endsWith("strike");
                double arm = Math.clamp(radius, 2.2, 3.6);
                Vec3 dA = new Vec3(0.7071, 0, 0.7071), dB = new Vec3(0.7071, 0, -0.7071);
                int rimCol = strike ? 0x26C4B8 : 0x1E8F8A;
                int coreCol = strike ? 0xFFF2AA : 0x9CFFF4;
                // Iconic X-cross blades on ground + vertical aqua eruption sheets on strike
                for (Vec3 axis : new Vec3[]{dA, dB}) {
                    Vec3 p0 = floor.subtract(axis.scale(arm)), p1 = floor.add(axis.scale(arm));
                    Vec3 perp = rightOf(axis);
                    double w = strike ? 0.36 * (1 - 0.35 * t) : 0.24;
                    g.surface(p0.subtract(perp.scale(w)), p0.add(perp.scale(w)),
                            p1.add(perp.scale(w)), p1.subtract(perp.scale(w)), tint(rimCol, a * (strike ? 0.78 : 0.56)), 2);
                    g.line(p0, p1, strike ? 0.16 : 0.08, tint(coreCol, a));
                    if (strike) {
                        double h = 2.4 * (1 - 0.45 * t);
                        g.surface(p0, p1, p1.add(0, h, 0), p0.add(0, h, 0), tint(0x4EE8DC, a * 0.58), 2);
                        g.line(p0.add(0, h, 0), p1.add(0, h, 0), 0.07, tint(0xFFF6C2, a * 0.92));
                    }
                }
                if (strike) {
                    giantLightningTrident(g, floor, dA, dB, u, age, a);
                    shockRing(g, floor, arm * u, 0.16, 0xFFF2AA, 0x2BC4BC, a, 32);
                } else {
                    g.ring(floor, UP, arm * (1 - 0.35 * t), 0.055, tint(0xA6FFF6, a * 0.85), 28);
                }
                return true;
            }

            // ==================== HUSK ====================
            case "visual:v23_husk_aura" -> {
                // Subtle golden desiccation passive boundary showing 6m healing-theft aura!
                shockRing(g, floor.add(0, 0.04, 0), radius, 0.075, 0xFFE296, 0x9C6822, a * 0.42, 36);
                return true;
            }
            case "visual:v23_husk_sand_lob" -> {
                double p = unit(t * 1.45);
                Vec3 cur = at.lerp(end, p).add(0, Math.sin(p * Math.PI) * 1.25, 0);
                stoneBoulder(g, cur, 0.24, age * 0.5, a);
                g.line(at.lerp(end, Math.max(0, p - 0.2)), cur, 0.09, tint(0xE0AE4E, a * 0.85));
                return true;
            }
            case "visual:v23_husk_quicksand" -> {
                // Dynamically expands 2.2 -> 3.6m: realistic swirling wind-driven desert sand-sheets & funneling sand grains (#18a)!
                double liveR = 2.2 + 1.4 * Math.min(1.0, age / 60.0);
                SculptedVfxProps.capDisc(g, floor, 18, 0.02, liveR * 0.96, age * 0.08, 0x5E4018, 0xC89642, a * 0.56, 0);
                SculptedVfxProps.capDisc(g, floor, 14, 0.03, 1.35, -age * 0.14, 0x2B1A08, 0x7A541E, a * 0.72, 0);
                // 4 spiraling curved sand-drift curtains funneling inward toward the sinkhole eye
                for (int arm = 0; arm < 4; arm++) {
                    double baseAng = arm * Math.PI * 0.5 - age * 0.18;
                    Vec3 prev = null;
                    for (int k = 0; k <= 8; k++) {
                        double f = k / 8.0;
                        double ang = baseAng + f * 2.5;
                        double rr = liveR * (0.98 - 0.80 * f);
                        double yy = 0.06 + 0.26 * (1.0 - f) * Math.sin(f * Math.PI);
                        Vec3 cur = floor.add(Math.cos(ang) * rr, yy, Math.sin(ang) * rr);
                        if (prev != null) {
                            g.surfaceGradient(prev, cur, cur.add(0, 0.26 * (1 - 0.5 * f), 0), prev.add(0, 0.26 * (1 - 0.5 * f), 0),
                                    tint(0xC99848, a * 0.68), tint(0xE8BE6E, a * 0.68),
                                    tint(0xFFF0C4, 0.0), tint(0xFFF0C4, 0.0), 2);
                        }
                        prev = cur;
                    }
                }
                // Swirling wind-blown sand grains & tumbling desert grit
                for (int i = 0; i < 8; i++) {
                    double k = (age * 0.06 + i * 0.125) % 1.0;
                    double ang = i * 0.785 - age * 0.24 - k * 2.2;
                    double rr = liveR * (0.95 - 0.72 * k);
                    Vec3 grain = floor.add(Math.cos(ang) * rr, 0.14 + 0.45 * Math.sin(k * Math.PI), Math.sin(ang) * rr);
                    crystal(g, grain, 0.075, 0.055, i % 2 == 0 ? 0xE8C276 : 0xB88638, a * Math.sin(k * Math.PI) * 0.86, 0);
                }
                return true;
            }
            case "visual:v23_husk_pool", "visual:v23_husk_sand_dive" -> {
                // Churning realistic sand-wake & wind-blown dust cloud moving with Husk (#18a)!
                SculptedVfxProps.capDisc(g, floor, 12, 0.03, 1.25, age * 0.16, 0x7A5420, 0xD8AA58, a * 0.68, 0);
                for (int i = 0; i < 6; i++) {
                    double ang = i * Math.TAU / 6.0 + age * 0.34;
                    double k = (age * 0.08 + i * 0.17) % 1.0;
                    Vec3 p = floor.add(Math.cos(ang) * (0.45 + 0.65 * k), 0.12 + 0.52 * Math.sin(k * Math.PI), Math.sin(ang) * (0.45 + 0.65 * k));
                    crystal(g, p, 0.16 * (1 - 0.3 * k), 0.11, i % 2 == 0 ? 0xE6BE72 : 0xA87A34, a * 0.78 * Math.sin(k * Math.PI), 0);
                }
                return true;
            }
            case "visual:v23_husk_siphon" -> {
                Vec3 mid = at.lerp(end, 0.5).add(0, 0.65, 0);
                g.line(at, mid, 0.12, tint(0xE86A38, a * 0.90));
                g.line(mid, end, 0.12, tint(0xFFE478, a * 0.96));
                crystal(g, at.lerp(end, u), 0.22, 0.28, 0xFFF29A, a, 2);
                return true;
            }
            case "visual:v23_husk_sandstorm" -> {
                // Realistic howling desert haboob sandstorm: layered sweeping opaque/translucent ochre sand-sheets,
                // whipping horizontal wind-ribbons & dense flying grit clouds (#18a)!
                SculptedVfxProps.frustumBand(g, floor, 18, 0.04, radius, 2.35, radius * 1.08, age * 0.07,
                        0x8E6024, 0xE6BA66, a * 0.28, 2);
                SculptedVfxProps.frustumBand(g, floor, 16, 0.25, radius * 0.78, 1.85, radius * 0.92, -age * 0.09,
                        0xB07E34, 0xF5D28A, a * 0.22, 2);
                // 5 multi-altitude whipping horizontal curved desert sand-gust ribbons
                for (int band = 0; band < 5; band++) {
                    double baseAng = age * (0.24 + band * 0.04) + band * 1.28;
                    double bh = 0.22 + band * 0.44;
                    double br = radius * (0.46 + (band % 3) * 0.24);
                    Vec3 prev = null;
                    for (int k = 0; k <= 7; k++) {
                        double f = k / 7.0;
                        double ang = baseAng + f * 1.65;
                        Vec3 cur = floor.add(Math.cos(ang) * br, bh + 0.16 * Math.sin(age * 0.3 + k + band), Math.sin(ang) * br);
                        if (prev != null) {
                            double fade = Math.sin(f * Math.PI);
                            g.surfaceGradient(prev, cur, cur.add(0, 0.34, 0), prev.add(0, 0.34, 0),
                                    tint(0xC69242, a * 0.56 * fade), tint(0xEDD08C, a * 0.56 * fade),
                                    tint(0xFFF2CC, 0.0), tint(0xFFF2CC, 0.0), 2);
                        }
                        prev = cur;
                    }
                }
                // Swirling wind-driven fine sand grains whipping across the storm
                for (int gIdx = 0; gIdx < 10; gIdx++) {
                    double k = (age * 0.075 + gIdx * 0.10) % 1.0;
                    double ang = age * 0.32 + gIdx * 0.628;
                    double rr = radius * (0.25 + 0.70 * ((gIdx * 3) % 7) / 6.0);
                    Vec3 p0 = floor.add(Math.cos(ang) * rr, 0.25 + k * 2.1, Math.sin(ang) * rr);
                    Vec3 tan = new Vec3(-Math.sin(ang), 0.12, Math.cos(ang));
                    g.line(p0, p0.add(tan.scale(0.85)), 0.045, tint(0xF5D998, a * 0.72 * Math.sin(k * Math.PI)));
                }
                return true;
            }

            // ==================== BEE ====================
            case "visual:v23_bee_flower" -> {
                SculptedVfxProps.sculptedFlower(g, floor, age, a);
                return true;
            }
            case "visual:v23_bee_hive" -> {
                SculptedVfxProps.sculptedBeehive(g, floor, data.y > 0 ? data.y : radius, age, a);
                return true;
            }
            case "visual:v23_bee_hive_lob" -> {
                double p = unit(t * 1.45);
                Vec3 cur = at.lerp(end, p).add(0, Math.sin(p * Math.PI) * 1.35, 0);
                crystal(g, cur, 0.24, 0.26, 0xFFD448, a, 2);
                g.line(at.lerp(end, Math.max(0, p - 0.22)), cur, 0.09, tint(0xF0A822, a * 0.85));
                return true;
            }
            case "visual:v23_bee_pollen_pickup", "visual:v23_bee_evolution" -> {
                boolean evo = id.endsWith("evolution");
                shockRing(g, floor, (evo ? 2.4 : radius) * u, evo ? 0.22 : 0.14, 0xFFF8B8, 0xFFAE22, a, 26);
                for (int i = 0; i < (evo ? 8 : 5); i++) {
                    double ang = i * Math.TAU / (evo ? 8 : 5) + age * 0.2;
                    Vec3 pt = floor.add(Math.cos(ang) * (evo ? 1.8 : 1.0) * u, 0.25 + 1.2 * u, Math.sin(ang) * (evo ? 1.8 : 1.0) * u);
                    crystal(g, pt, 0.12, 0.16, 0xFFE866, a * (1.0 - 0.4 * t), 2);
                }
                return true;
            }
            case "visual:v23_bee_evolution_aura" -> {
                int tier = Math.clamp((int) Math.round(data.x), 1, 3);
                shockRing(g, floor.add(0, 0.08, 0), 0.85 + tier * 0.14, 0.075, 0xFFF6A8, 0xFFAA1E, a * 0.72, 20);
                for (int i = 0; i < tier + 1; i++) {
                    double ang = age * 0.24 + i * Math.TAU / (tier + 1);
                    crystal(g, floor.add(Math.cos(ang) * 0.85, 0.85 + 0.25 * Math.sin(age * 0.3 + i), Math.sin(ang) * 0.85),
                            0.10, 0.14, 0xFFE65C, a * 0.90, 2);
                }
                return true;
            }
            case "visual:v23_bee_sting", "visual:v23_bee_bind" -> {
                if (id.endsWith("bind")) {
                    chainLinkLine(g, at, end, 7, 0.08, 0xD9961E, 0xFFF49E, a);
                    shockRing(g, at, 0.85, 0.07, 0xFFF6B0, 0xE6A428, a, 18);
                    shockRing(g, end, 0.85, 0.07, 0xFFF6B0, 0xE6A428, a, 18);
                } else {
                    // Golden nectar & glowing pollen stream (NO tiny bees!)
                    double p = unit(t * 1.65);
                    Vec3 head = at.lerp(end, p);
                    Vec3 tail = at.lerp(end, Math.max(0.0, p - 0.36));
                    spear(g, tail, head, 1.15, 0x8A520C, 0xF5B824, 0xFFF088, 0xFFFFFF, a);
                    for (int k = 0; k < 4; k++) {
                        double kf = Math.max(0.0, p - k * 0.09);
                        Vec3 drop = at.lerp(end, kf).add(side.scale(Math.sin(age + k * 2.1) * 0.22)).add(0, Math.cos(age + k) * 0.14, 0);
                        crystal(g, drop, 0.09, 0.11, 0xFFE864, a * (1.0 - k * 0.2), 2);
                    }
                }
                return true;
            }
            case "visual:v23_bee_pollen" -> {
                shockRing(g, floor, radius * u, 0.11, 0xFFF6B2, 0x86E868, a, 28);
                for (int i = 0; i < 4; i++) {
                    wardWisp(g, floor.add(0, 0.85, 0), new Vec3(Math.cos(i * 1.57 + age * 0.25), 0, Math.sin(i * 1.57 + age * 0.25)),
                            radius * 0.65, 1.3, 0.4, 0xFFD94A, 0xFFFFFF, a * 0.88);
                }
                return true;
            }
            case "visual:v23_bee_berserk_cloud" -> {
                double len = Math.clamp(data.horizontalDistance(), 4.0, 14.0);
                Vec3 waveCenter = floor.add(fwd.scale(len * u));
                // Wide surging crimson-gold Renata Hostile Takeover berserk pollen wall!
                breathPlume(g, at, floor, fwd, side, len * u, 0.42, age, 0x6E1828, 0xE84B3C, 0xFFD65E, a * 0.92);
                shockArc(g, floor.add(0, 0.25, 0), fwd, side, len * u, 0.45, 0.42, 0xFFE27A, 0xE03A44, a, 20);
                for (int i = -2; i <= 2; i++) {
                    Vec3 p = waveCenter.add(side.scale(i * 1.15)).add(0, 0.75 + 0.3 * Math.sin(age * 0.4 + i), 0);
                    crystal(g, p, 0.24, 0.32, i % 2 == 0 ? 0xFF5656 : 0xFFD44E, a * 0.88, 2);
                }
                return true;
            }

            // ==================== WITCH ====================
            case "visual:v23_witch_vial_toxic", "visual:v23_witch_vial_frost", "visual:v23_witch_vial_nectar" -> {
                // Tumbling arcing 3D glowing potion bottle thrown from Witch's hand!
                boolean frost = id.endsWith("frost"), nectar = id.endsWith("nectar");
                int rim = frost ? 0x52C8FF : nectar ? 0xFF6B9E : 0x5CE84E;
                int core = frost ? 0xE8FFFF : nectar ? 0xFFE4F0 : 0xDCFFA8;
                double p = unit(t * 1.15);
                Vec3 cur = at.lerp(end, p).add(0, Math.sin(p * Math.PI) * 1.65, 0);
                Vec3 prev = at.lerp(end, Math.max(0.0, p - 0.18)).add(0, Math.sin(Math.max(0.0, p - 0.18) * Math.PI) * 1.65, 0);
                // Glass bottle body + cork neck + trailing luminous arc
                crystal(g, cur, 0.22, 0.24, rim, a * 0.96, 2);
                crystal(g, cur.add(0, 0.20, 0), 0.10, 0.12, 0xC8A476, a * 0.94, 0);
                g.line(prev, cur, 0.10, tint(rim, a * 0.78));
                g.line(prev, cur, 0.04, tint(core, a * 0.95));
                return true;
            }
            case "visual:v23_witch_puddle_toxic", "visual:v23_witch_puddle_frost", "visual:v23_witch_puddle_nectar" -> {
                // Bespoke rich 3D alchemy puddle surfaces & props (ZERO empty neon double-rings, #14a)!
                int kind = id.endsWith("frost") ? 1 : id.endsWith("nectar") ? 2 : 0;
                SculptedVfxProps.sculptedWitchPuddle(g, floor, radius, kind, age, a);
                return true;
            }
            case "visual:v23_witch_cauldron" -> {
                SculptedVfxProps.sculptedCauldron(g, floor, radius, age, a);
                return true;
            }
            case "visual:v23_witch_react_shatter", "visual:v23_witch_react_swamp", "visual:v23_witch_react_balm" -> {
                boolean sh = id.endsWith("shatter"), balm = id.endsWith("balm");
                int rim = sh ? 0x52C8FF : balm ? 0xFF70A6 : 0x58E050;
                int core = sh ? 0xECFFFF : balm ? 0xFFE8F2 : 0xDAFFA6;
                shockRing(g, floor, radius * u, 0.18, core, rim, a, 32);
                for (int i = 0; i < 6; i++) {
                    double ang = i * Math.TAU / 6;
                    Vec3 p = floor.add(Math.cos(ang) * radius * 0.65 * u, 0, Math.sin(ang) * radius * 0.65 * u);
                    if (sh) iceSpire(g, p, 0.22, 1.35 * (1 - 0.5 * t), ang, a);
                    else pillar(g, p, 0.24, 1.2 * (1 - 0.5 * t), 0x203824, rim, core, a * 0.85);
                }
                return true;
            }

            // ==================== SPIDER JOCKEY ====================
            case "visual:v23_jockey_anchor_stake" -> {
                // Sculpted 3D Bone-and-Silk Grapple Anchor Spire planted visibly into the arena floor during open-field Q swings!
                double pop = easeOut(Math.min(1.0, 0.28 + age / 2.2));
                double stakeH = 1.28 * pop;
                matteBoneStake(g, floor, UP, stakeH, 0.16, 0x8F8672, 0xEAE4D0, a * 0.98);
                // 3 angled carved bone barbs + crimson silk tie-ring around the grapple collar
                Vec3 collar = floor.add(0, stakeH * 0.72, 0);
                g.ring(collar, UP, 0.22 * pop, 0.045, tint(0xD83858, a * 0.94), 12);
                for (int i = 0; i < 4; i++) {
                    double ang = i * (Math.PI * 0.5) + 0.38;
                    Vec3 dir = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    Vec3 guyPin = floor.add(dir.scale(0.68 * pop)).add(0, 0.04, 0);
                    silkStrand3D(g, collar, guyPin, 0.04, 0.026, 0.018, age + i, 0xF4F2FA, 0xD2C8E8, a * 0.88, 4);
                    crystal(g, guyPin, 0.06, 0.09, 0xD83858, a * 0.86, 1);
                }
                return true;
            }
            case "visual:v23_jockey_web_line" -> {
                silkStrand3D(g, at, end, 0.04, 0.048, 0.036, age, 0xF4F0FA, 0xFFFFFF, a * 0.98, 12);
                g.line(at, end, 0.032, tint(0xFFFFFF, a * 0.94));
                crystal(g, end, 0.16, 0.20, 0xEAE4D0, a * 0.94, 1);
                return true;
            }
            case "visual:v23_jockey_swing_arc" -> {
                // Gossamer pearl-white & amethyst silk ribbon trailing along Spider Jockey's Q swing path!
                silkStrand3D(g, at, end, 0.03, 0.055, 0.04, age, 0xE6DCF5, 0xFFFFFF, a * 0.90, 6);
                g.line(at.add(0, -0.18, 0), end.add(0, -0.18, 0), 0.042, tint(0xB88CE8, a * 0.72));
                return true;
            }
            case "visual:v23_jockey_perch", "visual:v23_jockey_perch_nest", "visual:v23_jockey_perch_elevated" -> {
                if (id.endsWith("elevated")) return true; // actor elevation marker consumed by MotionPose
                // #11a Sculpted 1.42m-Tall 3D Carved Bone-Tripod & Gossamer-Silk Watchtower Platform (织网骨柱高台)!
                double r = id.endsWith("nest") ? Math.clamp(radius, 1.9, 2.9) : 1.75;
                double open = easeOut(Math.min(1.0, 0.32 + age / 3.2));
                double towerH = 1.38 * open;
                Vec3 canopy = floor.add(0, towerH, 0);

                // 1. 6 Tall Curved Leviathan Bone-Rib Support Columns angling up from ground anchors to the elevated canopy!
                int pillars = 6;
                for (int i = 0; i < pillars && g.quads.size() + 20 < g.limit; i++) {
                    double ang = i * (Math.TAU / pillars);
                    Vec3 radial = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    Vec3 foot = floor.add(radial.scale(r * 0.82 * open));
                    Vec3 rimNode = canopy.add(radial.scale(r * 0.58 * open));
                    Vec3 lean = rimNode.subtract(foot).normalize();
                    matteBoneStake(g, foot, lean, foot.distanceTo(rimNode) * 1.05, 0.115, 0xDFD8C2, 0x7A715E, a * 0.96);
                    // Cross-braced silk guy-lines lashing adjacent support pillars into a rigid watchtower truss!
                    double nextAng = (i + 1) * (Math.TAU / pillars);
                    Vec3 nextMid = floor.add(Math.cos(nextAng) * r * 0.70 * open, towerH * 0.52, Math.sin(nextAng) * r * 0.70 * open);
                    silkStrand3D(g, foot.lerp(rimNode, 0.25), nextMid, 0.04, 0.028, 0.020, age + i, 0xF4F0FA, 0xC8A4F0, a * 0.84, 5);
                    crystal(g, rimNode.add(0, 0.08, 0), 0.065, 0.095, (i & 1) == 0 ? 0xD83858 : 0xEAE4D0, a * 0.92, 2);
                }

                // 2. Central Twisted Silk-Cocoon Spire Core & Elevated Taut Gossamer Sniper Canopy Platform at y = +1.38m!
                SculptedVfxProps.frustumBand(g, floor, 6, 0.04, 0.34 * open, towerH * 0.96, 0.52 * open, age * 0.04,
                        0x2C2238, 0x8E74B8, a * 0.64, 1);
                orbWeaverWeb3D(g, canopy, r * 0.62 * open, 8, 3, open, age, 0xFAF8FF, 0xC288F0, true, a * 0.95);
                g.ring(canopy.add(0, 0.03, 0), UP, r * 0.60 * open, 0.055, tint(0xEAE4D0, a * 0.92), 24);
                // Subtle ground perimeter tether ring showing the 3.1m perch zone
                g.ring(floor.add(0, 0.03, 0), UP, r * 0.98 * open, 0.040, tint(0xB88CE8, a * 0.58), 28);
                return true;
            }
            case "visual:v23_jockey_pounce", "visual:v23_jockey_net", "visual:v23_jockey_arrow" -> {
                if (id.endsWith("arrow")) {
                    // Sculpted 3D carved ivory-bone arrow with crimson fletching!
                    Vec3 d = end.subtract(at);
                    double dist = Math.max(0.4, d.length());
                    Vec3 dir = d.scale(1.0 / dist);
                    double p = unit(t * 1.45);
                    Vec3 head = at.lerp(end, p);
                    Vec3 tail = head.subtract(dir.scale(Math.min(1.15, dist * 0.65)));
                    spear(g, tail, head, 0.78, 0x6E6454, 0xEAE4D0, 0xFFFFFF, 0xFFFFFF, a * 0.98);
                    g.line(tail, tail.add(dir.scale(0.24)).add(side.scale(0.14)), 0.032, tint(0xD83858, a * 0.92));
                    g.line(tail, tail.add(dir.scale(0.24)).subtract(side.scale(0.14)), 0.032, tint(0xD83858, a * 0.92));
                } else if (data.y == 0 && Math.abs(data.x - 1.6) < 0.05 && data.z == 0) {
                    // Mounted E enemy impact: 3D Bone-Pinned Gossamer Silk Cocoon Snare!
                    orbWeaverWeb3D(g, floor.add(0, 0.08, 0), 1.55 * u, 8, 3, u, age, 0xF4F2FA, 0xD83858, true, a * 0.94);
                    for (int k = 0; k < 4; k++) {
                        double ang = k * (Math.PI * 0.5) + 0.35;
                        Vec3 pin = floor.add(Math.cos(ang) * 1.35 * u, 0, Math.sin(ang) * 1.35 * u);
                        matteBoneStake(g, pin, UP.subtract(new Vec3(Math.cos(ang) * 0.3, 0, Math.sin(ang) * 0.3)).normalize(),
                                0.68 * (1.0 - 0.25 * t), 0.085, 0x8F8672, 0xEAE4D0, a * 0.95);
                    }
                } else {
                    // Forward pounce silk lines / dismounted weighted bone-bola net throw!
                    for (int s : new int[]{-1, 1}) {
                        Vec3 from = at.add(side.scale(s * 0.24));
                        Vec3 to = at.lerp(end, u).add(side.scale(s * 0.62 * u));
                        silkStrand3D(g, from, to, 0.08, 0.05, 0.035, age + s, 0xF4F2FA, 0xFFFFFF, a * 0.92, 8);
                        crystal(g, to, 0.085, 0.12, 0xEAE4D0, a * 0.94, 1);
                    }
                    orbWeaverWeb3D(g, at.lerp(end, u).add(0, -0.25, 0), 1.45 * u, 8, 2, u, age, 0xF4F2FA, 0xB87CE8, false, a * 0.88);
                }
                return true;
            }
            case "visual:v23_jockey_hunt_field" -> {
                // Unified 5.0s, 12.0m x 4.5m Carved Ivory Bone-Rib Palisade & Gossamer Pearl-Silk Hunting Corridor!
                double len = Math.clamp(data.horizontalDistance(), 3.0, 14.0);
                double halfW = 2.25;
                double rollout = easeOut(Math.min(1.0, 0.22 + age / 4.5));
                double activeLen = len * rollout;
                // 7 pairs of curved 3D matte ivory bone rib-stakes + crimson dew knots + criss-crossing pearl silk canopy!
                int pairs = 6;
                Vec3 prevL = null, prevR = null;
                for (int i = 0; i <= pairs && g.quads.size() + 22 < g.limit; i++) {
                    double z = len * (i / (double) pairs);
                    if (z > activeLen + 0.05) break;
                    Vec3 center = floor.add(fwd.scale(z));
                    Vec3 baseL = center.subtract(side.scale(halfW));
                    Vec3 baseR = center.add(side.scale(halfW));
                    double stakeH = (0.96 + 0.22 * ((i & 1) == 0 ? 1 : 0)) * easeOut(Math.clamp((activeLen - z + 0.8) / 1.4, 0.2, 1.0));
                    matteBoneStake(g, baseL, UP.add(side.scale(0.32)).add(fwd.scale(0.10)).normalize(), stakeH, 0.105, 0x8F8672, 0xEAE4D0, a * 0.96);
                    matteBoneStake(g, baseR, UP.subtract(side.scale(0.32)).add(fwd.scale(0.10)).normalize(), stakeH, 0.105, 0x8F8672, 0xEAE4D0, a * 0.96);
                    crystal(g, baseL.add(0, 0.10, 0), 0.068, 0.095, 0xD83858, a * 0.88, 2);
                    crystal(g, baseR.add(0, 0.10, 0), 0.068, 0.095, 0xD83858, a * 0.88, 2);

                    Vec3 midL = baseL.add(side.scale(0.18)).add(0, stakeH * 0.62, 0);
                    Vec3 midR = baseR.subtract(side.scale(0.18)).add(0, stakeH * 0.62, 0);
                    silkStrand3D(g, midL, midR, 0.16, 0.032, 0.022, age + i, 0xECE6F6, 0xFFFFFF, a * 0.84, 6);
                    if (prevL != null) {
                        silkStrand3D(g, prevL, midR, 0.14, 0.024, 0.015, age, 0xE2D8F2, 0xFFFFFF, a * 0.72, 5);
                        silkStrand3D(g, prevR, midL, 0.14, 0.024, 0.015, age, 0xE2D8F2, 0xFFFFFF, a * 0.72, 5);
                        g.line(prevL, midL, 0.024, tint(0xF4F2FA, a * 0.78));
                        g.line(prevR, midR, 0.024, tint(0xF4F2FA, a * 0.78));
                        if ((i & 1) == 1) {
                            orbWeaverWeb3D(g, center.subtract(fwd.scale(len / (2.0 * pairs))).add(0, 0.05, 0),
                                    2.08, 8, 2, 1.0, age + i, 0xECE6F8, 0xB87CE8, false, a * 0.62);
                        }
                    }
                    prevL = midL;
                    prevR = midR;
                }
                // 6 animated scurrying 3D dark-chitin crimson-eyed spiderlings patrolling the 12m x 4.5m hunting ground!
                for (int sp = 0; sp < 6 && g.quads.size() + 14 < g.limit; sp++) {
                    double frac = ((age * 0.024 + sp * 0.17) % 1.0);
                    double along = (sp % 2 == 0 ? frac : 1.0 - frac) * activeLen;
                    double lat = Math.sin(age * 0.14 + sp * 1.9) * (halfW * 0.74);
                    Vec3 sPos = floor.add(fwd.scale(along)).add(side.scale(lat)).add(0, 0.16, 0);
                    Vec3 sDir = (sp % 2 == 0 ? fwd : fwd.scale(-1));
                    Vec3 sSide = rightOf(sDir);
                    fistBox(g, sPos, sDir, sSide, UP, 0.14, 0.18, 0.10, 0x1A1822, 0x342A3E, 0xE83848, a * 0.94);
                    for (int leg = -1; leg <= 1; leg++) {
                        double wiggle = Math.sin(age * 0.78 + sp + leg) * 0.08;
                        Vec3 lEnd = sPos.add(sSide.scale(-0.34)).add(sDir.scale(leg * 0.12 + wiggle)).add(0, -0.13, 0);
                        Vec3 rEnd = sPos.add(sSide.scale(0.34)).add(sDir.scale(leg * 0.12 - wiggle)).add(0, -0.13, 0);
                        g.line(sPos, lEnd, 0.024, tint(0x282230, a * 0.90));
                        g.line(sPos, rEnd, 0.024, tint(0x282230, a * 0.90));
                    }
                    crystal(g, sPos.add(sDir.scale(0.16)).add(0, 0.05, 0), 0.05, 0.05, 0xFF3A44, a, 2);
                }
                return true;
            }
            case "visual:v23_jockey_dismount", "visual:v23_jockey_remount" -> {
                boolean re = id.endsWith("remount");
                // 3D Silk-and-Earth Burrow Burst as the Spider Mount digs away or erupts back beneath the rider!
                shockRing(g, floor.add(0, 0.08, 0), radius * u, 0.16, re ? 0xFFF4D8 : 0xF4EEF8, re ? 0xD83858 : 0x8F8672, a, 28);
                orbWeaverWeb3D(g, floor.add(0, 0.06, 0), radius * 0.85 * (re ? u : (1.0 - 0.5 * t)), 8, 2, 1.0, age,
                        0xF4F2FA, re ? 0xD83858 : 0x9B79B7, false, a * 0.82);
                for (int i = 0; i < 6 && g.quads.size() + 8 < g.limit; i++) {
                    double ang = i * (Math.TAU / 6.0) + 0.3;
                    Vec3 radial = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    Vec3 clod = floor.add(radial.scale(radius * 0.68 * u)).add(0, 0.45 * Math.sin(t * Math.PI), 0);
                    crystal(g, clod, 0.12 * (1.0 - 0.4 * t), 0.16 * (1.0 - 0.4 * t),
                            (i & 1) == 0 ? 0xEAE4D0 : 0x342A3E, a * (1.0 - 0.5 * t), 0);
                }
                return true;
            }

            // ==================== GIANT ====================
            case "visual:v23_giant_ridge" -> {
                double emerge = easeOut(unit(age / 5.0));
                for (int i = 0; i < 5; i++) {
                    Vec3 p = at.lerp(end, i / 4.0);
                    double h = (1.75 + (i == 2 ? 0.45 : 0)) * emerge;
                    stoneSlab(g, p, side, fwd, 0.88, h, 0.15, 0x4E5860, 0xB8CDD8, a * 0.94);
                }
                return true;
            }
            case "visual:v23_giant_shatter" -> {
                for (int i = -2; i <= 2; i++) {
                    Vec3 dir = sweep(fwd, side, i * 0.18);
                    Vec3 p = at.add(dir.scale(data.horizontalDistance() * u)).add(0, 0.25 + 0.5 * Math.sin(t * Math.PI), 0);
                    stoneBoulder(g, p, 0.34, age * 0.4 + i, a);
                }
                shockArc(g, floor, fwd, side, data.horizontalDistance() * u, 0.52, 0.28, 0xE2EEF5, 0x7A8C96, a, 18);
                return true;
            }
            case "visual:v23_giant_door" -> {
                double halfW = Math.clamp(data.horizontalDistance() * 0.5, 1.4, 2.5);
                SculptedVfxProps.sculptedObsidianGate(g, at, fwd, side, halfW, age, a);
                return true;
            }
            case "visual:v23_giant_block" -> {
                shockRing(g, at, radius * u, 0.16, 0xFFF2B2, 0xE8A838, a, 24);
                return true;
            }
            case "visual:v23_giant_quake_warn", "visual:v23_giant_quake" -> {
                // Giant R (#20b): Colossal tectonic mountain-quake with radiating cracked fault rifts, towering bedrock monoliths & flying boulders!
                boolean boom = id.endsWith("quake");
                if (!boom) {
                    shockRing(g, floor, radius, 0.14, 0xFFE69A, 0x6A7A86, a * 0.88, 38);
                    shockRing(g, floor.add(0, 0.05, 0), radius * 0.52, 0.11, 0xFFF4BE, 0xB89448, a * 0.90, 28);
                    // 8 cracking tectonic fault seams lighting up across the ground before impact
                    for (int i = 0; i < 8; i++) {
                        double ang = i * Math.TAU / 8.0 + 0.2;
                        Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                        Vec3 mid = floor.add(d.scale(radius * 0.48)).add(rightOf(d).scale(0.32 * (i % 2 == 0 ? 1 : -1))).add(0, 0.04, 0);
                        Vec3 tip = floor.add(d.scale(radius * 0.95 * Math.min(1.0, t * 1.25))).add(0, 0.04, 0);
                        g.line(floor.add(0, 0.04, 0), mid, 0.09, tint(0xFFD670, a * 0.88));
                        g.line(mid, tip, 0.06, tint(0x889BA8, a * 0.82));
                    }
                    g.ring(floor.add(0, 0.08, 0), UP, Math.max(0.4, radius * (1 - t)), 0.11, tint(0xFFE48E, a), 32);
                } else {
                    for (int ringIdx = 0; ringIdx < 3; ringIdx++) {
                        double rStep = radius * (0.35 + ringIdx * 0.32) * u;
                        shockRing(g, floor.add(0, ringIdx * 0.10, 0), rStep, 0.28 - ringIdx * 0.05, 0xFFF6C6, 0x5C6E7C, a, 38);
                    }
                    // 12 towering jagged bedrock monoliths erupting outward + airborne bouncing boulders!
                    for (int i = 0; i < 12; i++) {
                        double ang = i * Math.TAU / 12.0;
                        Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                        double dist = radius * ((i % 2 == 0 ? 0.42 : 0.78) * u);
                        double mh = (i % 2 == 0 ? 2.45 : 1.75) * (1 - 0.38 * t);
                        stoneSlab(g, floor.add(d.scale(dist)), d, rightOf(d), 0.88, mh, 0.36, 0x3A444E, 0xFFE296, a * 0.96);
                        if (i % 2 == 0) {
                            Vec3 bPos = floor.add(d.scale(radius * (0.25 + 0.72 * u))).add(0, 0.35 + 2.15 * Math.sin(t * Math.PI), 0);
                            stoneBoulder(g, bPos, 0.34 * (1 - 0.2 * t), age * 0.55 + i, a);
                        }
                    }
                }
                return true;
            }
            case "visual:v23_giant_clap" -> {
                // Giant E (#20b): Massive Titan gauntlets slamming together with huge sonic shockwave cone & flying stone debris!
                Vec3 mid = at.lerp(end, 0.5);
                Vec3 clapDir = flatDir(end.subtract(at));
                Vec3 perp = rightOf(clapDir);
                golemClampHands(g, mid, perp, clapDir, t * 14.0, a);
                // Explosive forward & radial concussive white-slate air-clap rings + shattering rock chunks!
                shockRing(g, mid.add(0, 0.12, 0), 3.4 * u, 0.24, 0xFFF4CE, 0x6B8294, a, 32);
                g.ring(mid.add(0, 1.15, 0), clapDir, 0.85 + 2.45 * u, 0.16 * (1 - 0.4 * t), tint(0xF0FAFF, a * 0.92), 24);
                g.ring(mid.add(0, 1.15, 0), perp, 0.65 + 1.85 * u, 0.12 * (1 - 0.4 * t), tint(0xFFE498, a * 0.85), 20);
                for (int i = 0; i < 6; i++) {
                    double ang = i * Math.TAU / 6.0 + 0.3;
                    Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    Vec3 sp = mid.add(d.scale(2.8 * u)).add(0, 0.45 + 1.15 * Math.sin(t * Math.PI), 0);
                    stoneBoulder(g, sp, 0.24 * (1 - 0.3 * t), age * 0.6 + i, a);
                    g.line(mid.add(0, 0.65, 0), sp, 0.06, tint(0xE8F4FA, a * 0.72));
                }
                return true;
            }

            // ==================== BREEZE (#11a: 4 sharply distinct high-craft 3D wind forms!) ====================
            case "visual:v23_breeze_windwall" -> {
                // Breeze W: Arched curved Gale Curtain Shield + billowing horizontal wind-banners + twin fast-spinning vertical side vortices!
                double halfW = Math.clamp(data.horizontalDistance() * 0.5, 1.4, 2.6);
                int segs = 8;
                for (int i = 0; i < segs; i++) {
                    double f0 = -1.0 + 2.0 * i / segs, f1 = -1.0 + 2.0 * (i + 1) / segs;
                    double bow0 = 0.48 * (1.0 - f0 * f0), bow1 = 0.48 * (1.0 - f1 * f1);
                    Vec3 b0 = at.add(side.scale(f0 * halfW)).add(fwd.scale(bow0)).add(0, -0.85, 0);
                    Vec3 b1 = at.add(side.scale(f1 * halfW)).add(fwd.scale(bow1)).add(0, -0.85, 0);
                    Vec3 t0 = b0.add(0, 2.65, 0), t1 = b1.add(0, 2.65, 0);
                    g.surfaceGradient(b0, b1, t1, t0,
                            tint(0x38C6F0, a * 0.44), tint(0x38C6F0, a * 0.44),
                            tint(0xE8FFFF, a * 0.18), tint(0xE8FFFF, a * 0.18), 2);
                }
                // Flowing arched translucent wind-stream ribbons racing along the curved wall
                for (int band = 0; band < 5; band++) {
                    double h = 0.22 + band * 0.52;
                    Vec3 prev = null;
                    for (int k = 0; k <= 8; k++) {
                        double f = -1.0 + 2.0 * k / 8.0;
                        double bow = 0.52 * (1.0 - f * f);
                        double ripple = 0.14 * Math.sin(age * 0.45 - f * 3.5 + band * 1.2);
                        Vec3 cur = at.add(side.scale(f * halfW)).add(fwd.scale(bow + 0.08)).add(0, -0.85 + h + ripple, 0);
                        if (prev != null) {
                            g.line(prev, cur, band % 2 == 0 ? 0.085 : 0.055, tint(band % 2 == 0 ? 0xECFFFF : 0x62DEFF, a * 0.94));
                        }
                        prev = cur;
                    }
                }
                // Twin spinning vertical tornado anchor-pillars framing both edges of the windwall!
                for (int s : new int[]{-1, 1}) {
                    Vec3 edgeBase = at.add(side.scale(s * halfW)).add(0, -0.85, 0);
                    SculptedVfxProps.frustumBand(g, edgeBase, 8, 0.0, 0.20, 2.65, 0.44, age * 0.38 * s, 0x2690C8, 0xD8FFFF, a * 0.62, 2);
                    g.ring(edgeBase.add(0, 2.60, 0), UP, 0.44, 0.055, tint(0xF0FFFF, a * 0.90), 14);
                }
                return true;
            }
            case "visual:v23_breeze_charge", "visual:v23_breeze_absorb" -> {
                // Breeze Q Burst: Vertical Updraft Sky-Vortex Column (spiraling ascending cloud rings + lifting shear blades)!
                double r = radius * u;
                shockRing(g, floor, r, 0.16, 0xF4FFFF, 0x4ED8FF, a, 32);
                SculptedVfxProps.frustumBand(g, floor, 12, 0.06, r * 0.52, 3.2 * u, r * 0.96, age * 0.42, 0x3AA6D8, 0xECFFFF, a * 0.54, 2);
                for (int ring = 0; ring < 3; ring++) {
                    double rk = (t * 1.45 + ring * 0.30) % 1.0;
                    g.ring(floor.add(0, 0.25 + rk * 2.8, 0), UP, r * (0.45 + 0.48 * rk), 0.09 * (1 - 0.5 * rk),
                            tint(ring % 2 == 0 ? 0xF2FFFF : 0x74EAFF, a * Math.sin(rk * Math.PI)), 22);
                }
                // Spiraling upward wind-shear crescent blades launching targets skyward
                for (int i = 0; i < 4; i++) {
                    double ang = i * Math.PI * 0.5 + age * 0.38;
                    Vec3 p0 = floor.add(Math.cos(ang) * r * 0.58, 0.20 + 0.8 * u, Math.sin(ang) * r * 0.58);
                    Vec3 p1 = floor.add(Math.cos(ang + 1.1) * r * 0.78, 1.55 + 1.4 * u, Math.sin(ang + 1.1) * r * 0.78);
                    g.line(p0, p1, 0.075, tint(0xECFFFF, a * 0.92));
                }
                return true;
            }
            case "visual:v23_breeze_charge_lob" -> {
                // Breeze Q Projectile: Spinning pressurized miniature cyclone orb with twin orbiting wind bands!
                double p = unit(t * 1.45);
                Vec3 cur = at.lerp(end, p).add(0, Math.sin(p * Math.PI) * 1.25, 0);
                crystal(g, cur, 0.26, 0.26, 0xECFFFF, a, 2);
                g.ring(cur, UP, 0.40, 0.055, tint(0x76EBFF, a * 0.94), 16);
                g.ring(cur, fwd, 0.34, 0.045, tint(0xFFFFFF, a * 0.88), 14);
                Vec3 tail = at.lerp(end, Math.max(0, p - 0.26)).add(0, Math.sin(Math.max(0, p - 0.26) * Math.PI) * 1.25, 0);
                g.line(tail, cur, 0.14, tint(0x88EEFF, a * 0.78));
                return true;
            }
            case "visual:v23_breeze_corridor" -> {
                // Breeze R: Monumental Supercell Funnel Tornado + orbiting torn debris chunks + cloud anvil collar!
                double len = Math.clamp(data.horizontalDistance(), 4.0, 14.0);
                SculptedVfxProps.sculptedFunnelTornado(g, at, fwd, side, len, age, a);
                Vec3 eye = floor.add(fwd.scale(len * ((age * 0.025) % 1.0)));
                for (int d = 0; d < 6; d++) {
                    double ang = age * 0.35 + d * Math.TAU / 6.0;
                    double h = 0.55 + (d % 3) * 0.95;
                    double rOrb = 1.05 + h * 0.32;
                    stoneBoulder(g, eye.add(Math.cos(ang) * rOrb, h, Math.sin(ang) * rOrb), 0.17, age * 0.6 + d, a * 0.86);
                }
                return true;
            }
            case "visual:v23_breeze_windbeam", "visual:v23_breeze_air_dive", "visual:v23_breeze_dash" -> {
                // Breeze E: Mach-Cone Sonic Slipstream — layered expanding vapor cones + twin aerodynamic wingtip vortex trails!
                double len = Math.clamp(data.horizontalDistance(), 2.0, 16.0);
                boolean wide = id.endsWith("windbeam");
                Vec3 tip = at.lerp(end, u);
                // 3 crisp expanding Mach sonic-boom vapor rings punched along the dive path
                for (int m = 0; m < 3; m++) {
                    double frac = 0.18 + m * 0.32;
                    if (u < frac * 0.65) continue;
                    double ringExpand = 0.45 + (wide ? 1.45 : 0.85) * unit((u - frac * 0.5) * 1.8);
                    Vec3 mp = at.lerp(end, frac);
                    g.ring(mp, fwd, ringExpand, wide ? 0.11 : 0.075, tint(0xF0FFFF, a * (1.0 - 0.35 * t)), 20);
                    g.ring(mp.subtract(fwd.scale(0.18)), fwd, ringExpand * 0.72, 0.055, tint(0x52D8FF, a * 0.82), 16);
                }
                // Twin razor-sharp aerodynamic slipstream wingtip ribbons & central jet core
                for (int s : new int[]{-1, 1}) {
                    Vec3 wStart = at.add(side.scale(s * (wide ? 1.15 : 0.62)));
                    Vec3 wEnd = tip.add(side.scale(s * (wide ? 0.55 : 0.24)));
                    g.line(wStart, wEnd, wide ? 0.12 : 0.07, tint(0x7AEBFF, a * 0.88));
                    g.line(wStart, wEnd, 0.035, tint(0xFFFFFF, a * 0.96));
                }
                g.line(at, tip, wide ? 0.20 : 0.10, tint(0xD8FFFF, a * 0.92));
                return true;
            }

            // ==================== ELDER GUARDIAN ====================
            case "visual:v23_elder_bullet_time" -> {
                SculptedVfxProps.sculptedDeepSeaDome(g, floor, radius, age, a);
                return true;
            }

            // ==================== IRON GOLEM ====================
            case "visual:v23_golem_anti_dash" -> {
                // Poppy Steadfast Presence golden fortress anti-dash ring
                shockRing(g, floor, radius, 0.13, 0xFFF4B8, 0xE6A232, a * 0.86, 36);
                for (int i = 0; i < 8; i++) {
                    double ang = i * Math.TAU / 8 + age * 0.08;
                    Vec3 p = floor.add(Math.cos(ang) * radius, 0, Math.sin(ang) * radius);
                    Vec3 tangent = new Vec3(-Math.sin(ang), 0, Math.cos(ang));
                    g.line(p, p.add(0, 0.95, 0), 0.07, tint(0xFFD66E, a * 0.82));
                    g.line(p.add(0, 0.95, 0), p.add(tangent.scale(0.5)).add(0, 0.95, 0), 0.045, tint(0xFFF6C2, a * 0.7));
                }
                return true;
            }
            case "visual:v23_golem_dash_stop" -> {
                shockRing(g, floor, radius * u, 0.18, 0xFFF8CC, 0xF0A62C, a, 28);
                pillar(g, floor, 0.45, 2.2 * (1 - 0.5 * t), 0x4A3214, 0xF2B238, 0xFFF8D6, a);
                return true;
            }
            case "visual:v23_golem_drop_warn" -> {
                targetBullseye(g, floor, age, 0xE6A232, 0xFFF6C2, a * 0.92);
                shockRing(g, floor, radius, 0.10, 0xFFF2AA, 0xD99228, a * 0.85, 40);
                g.ring(floor.add(0, 0.05, 0), UP, Math.max(0.3, radius * (1 - t)), 0.09, tint(0xFFD25A, a), 32);
                pillar(g, floor, 0.55 * (1 - 0.4 * t), 9.5, 0x6B4818, 0xF2B83E, 0xFFF8D6, a * 0.45);
                return true;
            }
            case "visual:v23_golem_shoulder" -> {
                double len = Math.clamp(data.horizontalDistance(), 1.5, 5.0);
                energyLane(g, floor, fwd, side, len, 1.25, 0.25, 0x5A4834, 0xE6A832, 0xFFF4B8, a * 0.88);
                shockArc(g, end.add(0, -0.5, 0), fwd, side, 1.9 * u, 0.85, 0.24, 0xFFF6C4, 0xE89E28, a, 16);
                return true;
            }
            case "visual:v23_golem_drop_land" -> {
                shockRing(g, floor, radius * u, 0.24, 0xFFF8CC, 0xE69A28, a, 38);
                for (int i = 0; i < 8; i++) {
                    double ang = i * Math.TAU / 8;
                    Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    stoneSlab(g, floor.add(d.scale(radius * 0.78 * u)), d, rightOf(d),
                            0.72, 1.35 * (1 - 0.5 * t), 0.35, 0x5E5850, 0xFFD262, a);
                }
                return true;
            }

            // ==================== ZOMBIE VILLAGER ====================
            case "visual:v23_villager_bailout", "visual:v23_villager_bailout_burn", "visual:v23_villager_bailout_revive" -> {
                boolean burn = id.endsWith("burn"), rev = id.endsWith("revive");
                int rim = burn ? 0xE64242 : 0x4CE07C;
                int core = burn ? 0xFFB8A6 : 0xFFE878;
                shockRing(g, floor.add(0, 0.2, 0), rev ? radius * u : 1.15, rev ? 0.18 : 0.08, core, rim, a * 0.9, 28);
                if (rev) pillar(g, floor, 0.65, 3.8 * (1 - 0.4 * t), 0x1E5E38, 0x5EE886, 0xFFF6B0, a);
                else g.ring(floor.add(0, 2.05, 0), UP, 0.55, 0.055, tint(core, a * 0.95), 20);
                return true;
            }
            case "visual:v23_villager_tether" -> {
                metalChain3D(g, at, end, 0.46, 0.12, 0x1B4A2E, 0x4ED67C, 0xE8FFA8, a);
                return true;
            }
            case "visual:v23_villager_bell" -> {
                for (int w = 0; w < 3; w++) {
                    double phase = (t * 1.6 - w * 0.28);
                    if (phase > 0 && phase < 1) {
                        shockRing(g, floor, radius * easeOut(phase), 0.16, 0xFFF4A8, 0x5CE088, a * (1 - phase * 0.7), 44);
                    }
                }
                crystal(g, floor.add(0, 2.4, 0), 0.42, 0.55, 0xFFE266, a * 0.92, 2);
                return true;
            }

            // ==================== ZOMBIE HORSE ====================
            case "visual:v23_horse_hoofprint" -> {
                // #9a Zombie Horse passive: High-precision sculpted 3D spectral iron horseshoe imprint + recessed frog cleft + 6 nail studs + ghostly mist!
                Vec3 hFwd = data.horizontalDistanceSqr() > 1e-4 ? flatDir(data) : new Vec3(0, 0, 1);
                Vec3 hSide = rightOf(hFwd);
                for (int hoof = -1; hoof <= 1; hoof += 2) {
                    Vec3 center = floor.add(hSide.scale(hoof * 0.36)).add(hFwd.scale(hoof * 0.22)).add(0, 0.02, 0);
                    // U-shaped 10-segment sculpted spectral iron horseshoe arch (open at the rear!)
                    double rOut = 0.26, rIn = 0.16;
                    for (int seg = 0; seg < 10; seg++) {
                        double a0 = -Math.PI * 0.78 + seg * (Math.PI * 1.56 / 10.0);
                        double a1 = -Math.PI * 0.78 + (seg + 1) * (Math.PI * 1.56 / 10.0);
                        Vec3 d0 = hFwd.scale(Math.cos(a0)).add(hSide.scale(Math.sin(a0)));
                        Vec3 d1 = hFwd.scale(Math.cos(a1)).add(hSide.scale(Math.sin(a1)));
                        g.surface(center.add(d0.scale(rIn)), center.add(d0.scale(rOut)),
                                center.add(d1.scale(rOut)), center.add(d1.scale(rIn)),
                                tint(0x2AE2C4, a * 0.90), 0);
                        g.line(center.add(d0.scale(rOut)).add(0, 0.015, 0), center.add(d1.scale(rOut)).add(0, 0.015, 0),
                                0.028, tint(0xD8FFF8, a * 0.94));
                        // 6 glowing nail studs along the shoe arch
                        if (seg == 1 || seg == 3 || seg == 4 || seg == 5 || seg == 6 || seg == 8) {
                            Vec3 stud = center.add(d0.scale((rIn + rOut) * 0.5)).add(0, 0.028, 0);
                            crystal(g, stud, 0.022, 0.022, 0xFFF4A8, a * 0.95, 2);
                        }
                    }
                    // Recessed dark V-shaped hoof frog cleft in the center + rising jade soul wisp
                    Vec3 frogTip = center.add(hFwd.scale(0.06)).add(0, 0.012, 0);
                    Vec3 frogL = center.subtract(hFwd.scale(0.14)).subtract(hSide.scale(0.08)).add(0, 0.012, 0);
                    Vec3 frogR = center.subtract(hFwd.scale(0.14)).add(hSide.scale(0.08)).add(0, 0.012, 0);
                    g.surface(frogL, frogTip, frogR, frogL, tint(0x0E2B28, a * 0.85), 0);
                    g.line(center, center.add(0, 0.24 * (1 - 0.4 * t), 0), 0.032, tint(0x8EFFF0, a * 0.65));
                }
                return true;
            }
            case "visual:v23_horse_saddle_lob" -> {
                double p = unit(t * 1.45);
                Vec3 cur = at.lerp(end, p).add(0, Math.sin(p * Math.PI) * 1.65, 0);
                crystal(g, cur, 0.24, 0.32, 0x62FFE0, a, 2);
                g.line(at.lerp(end, Math.max(0, p - 0.22)), cur, 0.09, tint(0x4ADBC4, a * 0.85));
                return true;
            }
            case "visual:v23_horse_hook", "visual:v23_horse_hook_flight" -> {
                // #8a: Server-authoritative exact hook-head tip (end IS the live server tip for _flight & _live)!
                Vec3 tip = id.endsWith("flight") ? end : at.lerp(end, unit(t));
                metalChain3D(g, at, tip, 0.45, 0.11, 0x10443E, 0x4CE4CA, 0xD8FFF8, a);
                crystal(g, tip, 0.28, 0.38, 0x9EFFF0, a, 2);
                g.ring(tip, fwd, 0.32, 0.055, tint(0xDCFFF8, a * 0.94), 12);
                return true;
            }
            case "visual:v23_horse_charge" -> {
                double len = Math.clamp(data.horizontalDistance(), 2.0, 7.0);
                energyLane(g, floor, fwd, side, len, 1.45, 0.16, 0x10423E, 0x44DAC0, 0xD6FFF8, a * 0.88);
                shockArc(g, floor.add(fwd.scale(len * u)), fwd, side, 1.8, 0.95, 0.22, 0xD8FFF8, 0x3AC4AA, a, 16);
                return true;
            }
            case "visual:v23_horse_saddle" -> {
                SculptedVfxProps.sculptedPhantomSaddle(g, floor, radius, age, a);
                return true;
            }
            case "visual:v23_horse_saddle_pull" -> {
                metalChain3D(g, at, end, 0.45, 0.14, 0x14453E, 0x4ADBC4, 0xCCFFF6, a);
                return true;
            }
            case "visual:v23_horse_highway" -> {
                // Zombie Horse R (#13b): Spectral Nether-Cavalry Ghost-Highway with twin glowing war-lantern banners,
                // surging jade slipstream rails & galloping phantom hoof-burst waves!
                double len = Math.clamp(data.horizontalDistance(), 4.0, 28.0);
                double halfW = 1.95;
                // Twin spectral jade slipstream rails flanking the highway
                for (int s : new int[]{-1, 1}) {
                    Vec3 r0 = floor.add(side.scale(s * halfW)).add(0, 0.08, 0);
                    Vec3 r1 = r0.add(fwd.scale(len));
                    g.line(r0, r1, 0.14, tint(0x2AD2B8, a * 0.80));
                    g.line(r0.add(0, 0.06, 0), r1.add(0, 0.06, 0), 0.05, tint(0xD4FFF8, a * 0.92));
                }
                // Sculpted spectral war-banner lantern posts lining both sides of the cavalry road
                int posts = Math.clamp((int) (len / 4.2), 2, 6);
                for (int i = 0; i <= posts; i++) {
                    Vec3 c = floor.add(fwd.scale(len * i / (double) posts));
                    for (int s : new int[]{-1, 1}) {
                        Vec3 bp = c.add(side.scale(s * (halfW + 0.18)));
                        Vec3 top = bp.add(0, 1.85, 0);
                        g.line(bp, top, 0.07, tint(0x183A38, a * 0.94));
                        // Fluttering tattered emerald spectral war-pennant
                        double flutter = 0.18 * Math.sin(age * 0.35 + i * 1.4 + s);
                        Vec3 flagTip = top.add(fwd.scale(0.82)).add(side.scale(flutter)).add(0, -0.45, 0);
                        g.surfaceGradient(top.add(0, -0.10, 0), top.add(0, -0.78, 0), flagTip, top.add(0, -0.10, 0),
                                tint(0x166A60, a * 0.86), tint(0x166A60, a * 0.86),
                                tint(0x78FFE8, a * 0.55), tint(0x78FFE8, a * 0.55), 2);
                        crystal(g, top.add(0, 0.14, 0), 0.13, 0.18, 0x9CFFF0, a, 2);
                    }
                }
                // 5 rushing forward chevron slipstream waves + glowing phantom hoofprints galloping along the lane!
                for (int i = 0; i < 5; i++) {
                    double frac = (i / 5.0 + age * 0.036) % 1.0;
                    Vec3 p = floor.add(fwd.scale(len * frac)).add(0, 0.14, 0);
                    double fade = Math.sin(frac * Math.PI);
                    shockArc(g, p, fwd, side, 1.55, 0.82, 0.18, 0xD8FFF8, 0x36D8BE, a * 0.88 * fade, 14);
                    for (int h : new int[]{-1, 1}) {
                        Vec3 hp = p.add(side.scale(h * 0.52)).subtract(fwd.scale(h * 0.25));
                        g.ring(hp, UP, 0.24, 0.055, tint(0x9AFFF0, a * 0.78 * fade), 10);
                    }
                }
                return true;
            }
            case "visual:v23_horse_crash" -> {
                shockRing(g, floor, radius * u, 0.20, 0xD8FFF8, 0x36C4AA, a, 34);
                return true;
            }

            // ==================== MUTANT ZOMBIE / ZOGLIN / RABBIT / VINDICATOR ====================
            case "visual:v23_mutant_throw" -> {
                Vec3 head = at.lerp(end, u).add(0, Math.sin(u * Math.PI) * 1.8, 0);
                g.line(at, head, 0.14, tint(0xE84E4E, a * 0.82));
                crystal(g, head, 0.32, 0.32, 0xFFAE8C, a, 2);
                return true;
            }
            case "visual:v23_mutant_slam" -> {
                shockRing(g, floor, radius * u, 0.22, 0xFFD4B2, 0xD93838, a, 36);
                for (int i = 0; i < 6; i++) {
                    double ang = i * Math.TAU / 6;
                    Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    stoneSlab(g, floor.add(d.scale(radius * 0.7 * u)), d, rightOf(d), 0.65, 1.15 * (1 - 0.5 * t), 0.3, 0x4A3030, 0xFF6A52, a);
                }
                return true;
            }
            case "visual:v23_mutant_revenge" -> {
                shockRing(g, floor, 1.45, 0.10, 0xFF9C7A, 0xC82828, a * 0.86, 26);
                return true;
            }
            case "visual:v23_zoglin_pounce" -> {
                shockRing(g, floor, radius * u, 0.20, 0xFFD2C4, 0xDC2636, a, 30);
                slashRibbon(g, floor.add(0, 0.85, 0), fwd, side, radius * 0.95, 0.38, -1.2, 1.2, 0.15, 0xDF2A3A, 0xFFE6C8, a, 16);
                return true;
            }
            case "visual:v23_zoglin_roar" -> {
                sonicBoomRings(g, at, fwd, side, Math.clamp(data.horizontalDistance(), 2.5, 7.5), u, a);
                shockArc(g, floor.add(0, 0.25, 0), fwd, side, data.horizontalDistance() * u, 0.58, 0.25, 0xFFD4D4, 0xDF2C3E, a, 18);
                return true;
            }
            case "visual:v23_zoglin_undying" -> {
                shockRing(g, floor, radius * u, 0.20, 0xFFC2B8, 0xD41C2C, a, 34);
                for (int i = 0; i < 5; i++) {
                    double ang = i * Math.TAU / 5 + age * 0.1;
                    Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    bloodGraveHand(g, floor.add(d.scale(radius * 0.65)), d.scale(-1), 1.35 * (1 - 0.35 * t), 0.5, a);
                }
                return true;
            }
            case "visual:v23_rabbit_vital_pop" -> {
                for (int i = 0; i < 4; i++) {
                    double ang = i * Math.PI / 2 + 0.785;
                    Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    spear(g, at.subtract(d.scale(0.3)), at.add(d.scale(radius * u)), 0.9, 0x5E141C, 0xF03C4C, 0xFFE296, 0xFFFFFF, a);
                }
                g.ring(at.add(0, 0.12, 0), UP, radius * u, 0.08, tint(0xE83244, a * 0.88), 24);
                return true;
            }
            case "visual:v23_rabbit_leap" -> {
                // #15a Killer Bunny Skill 1 (裂爪飞扑): Twin 3D curved crimson-ivory claw-tip trajectories + gouged stone crags & blood crystals!
                double r = Math.clamp(radius, 1.4, 2.5);
                Vec3 mid = floor.add(0, 0.56, 0);
                clawTrajectory3D(g, mid, fwd, side, r * 0.92 * u, 0.22, 0.36, -1.25, 1.05, t,
                        0xFFF4F6, 0xF02E46, 0x580C18, a * 0.96);
                clawTrajectory3D(g, mid, fwd, side, r * 0.92 * u, 0.22, -0.36, 1.25, -1.05, t,
                        0xFFE0E6, 0xDC1C34, 0x460812, a * 0.95);
                g.ring(floor.add(0, 0.06, 0), UP, r * u, 0.12 * (1.0 - 0.35 * t), tint(0xE62840, a * 0.86), 24);
                for (int i = 0; i < 5 && g.quads.size() + 16 < g.limit; i++) {
                    double ang = i * (Math.TAU / 5.0) + 0.35;
                    Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    stoneSlab(g, floor.add(d.scale(r * 0.78 * u)), d, rightOf(d),
                            0.32, 0.42 * (1.0 - 0.3 * t), 0.24, 0x3A262C, 0xF0384E, a * 0.90);
                    crystal(g, floor.add(d.scale(r * 0.62 * u)).add(0, 0.28 + 0.48 * Math.sin(t * Math.PI), 0),
                            0.075, 0.11, i % 2 == 0 ? 0xFF4258 : 0xFFF2F4, a * 0.92, 2);
                }
                return true;
            }
            case "visual:v23_rabbit_spin" -> {
                // #15a Killer Bunny Skill 3 (蹬跃脱身): 360° 3D airborne crimson crescent-kick claw hurricane + blood-moon shards & crater chips!
                double r = Math.clamp(radius, 2.0, 3.2);
                Vec3 mid = floor.add(0, 0.62, 0);
                clawTrajectory3D(g, mid, fwd, side, r * 0.90 * u, 0.24, 0.18, 0.0, Math.PI * 1.65, t,
                        0xFFF4F6, 0xF22E48, 0x5E0E1A, a * 0.95);
                clawTrajectory3D(g, mid.add(0, -0.12, 0), fwd.scale(-1), side.scale(-1), r * 0.84 * u, 0.20, -0.18,
                        0.0, Math.PI * 1.65, t, 0xFFD2DA, 0xD81B32, 0x480812, a * 0.92);
                g.ring(floor.add(0, 0.07, 0), UP, r * u, 0.14 * (1.0 - 0.35 * t), tint(0xF0324A, a * 0.85), 28);
                for (int i = 0; i < 6 && g.quads.size() + 16 < g.limit; i++) {
                    double ang = i * (Math.TAU / 6.0) + t * 1.8;
                    Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    Vec3 shard = floor.add(d.scale(r * (0.35 + 0.58 * u))).add(0, 0.24 + 0.62 * Math.sin(t * Math.PI), 0);
                    spear(g, shard.subtract(d.scale(0.45)), shard, 0.52, 0x4A0A14, 0xE6263E, 0xFF8C9E, 0xFFFFFF, a * 0.92);
                    if ((i & 1) == 0) {
                        stoneSlab(g, floor.add(d.scale(r * 0.52 * u)), d, rightOf(d), 0.30, 0.38 * (1.0 - 0.3 * t), 0.26,
                                0x3C2A30, 0xFF4E64, a * 0.86);
                    }
                }
                return true;
            }
            case "visual:v23_zoglin_frenzy" -> {
                // Blood-Frenzy swirling crimson mist & fang aura around Zoglin (#32b)!
                shockRing(g, floor.add(0, 0.14, 0), 1.45, 0.12, 0xFF7280, 0xA81424, a * 0.84, 24);
                for (int i = 0; i < 3; i++) {
                    double ang = age * 0.34 + i * Math.TAU / 3.0;
                    wardWisp(g, floor.add(0, 0.65, 0), new Vec3(Math.cos(ang), 0, Math.sin(ang)),
                            1.15, 1.4, 0.28, 0xE6283C, 0xFFD4C8, a * 0.86);
                }
                return true;
            }
            case "visual:v23_zoglin_throat_rip" -> {
                // W2 Recast crimson twin-fang execute chomp (#32b)!
                for (int s : new int[]{-1, 1}) {
                    Vec3 root = at.subtract(fwd.scale(0.5)).add(side.scale(s * 0.65)).add(0, 0.45, 0);
                    Vec3 tip = at.add(fwd.scale(0.65)).add(side.scale(s * 0.12)).add(0, -0.15, 0);
                    spear(g, root, tip, 1.4, 0x420810, 0xE82438, 0xFF9C88, 0xFFFFFF, a);
                }
                shockRing(g, at.add(0, -0.5, 0), 2.2 * u, 0.20, 0xFFD4C8, 0xDC1C30, a, 26);
                return true;
            }
            case "visual:v23_hoglin_rush" -> {
                // Hoglin E (#19a): Bulldozing Twin-Tusk Flaming Plow (distinct from W upward toss & R seismic fan!)
                double len = Math.clamp(data.horizontalDistance(), 2.5, 11.0);
                double curDist = len * u;
                Vec3 head = floor.add(fwd.scale(curDist));
                // Twin parallel blazing hoof-plow trenches torn into the earth
                for (int s : new int[]{-1, 1}) {
                    Vec3 r0 = floor.add(side.scale(s * 0.72)).add(0, 0.06, 0);
                    Vec3 r1 = head.add(side.scale(s * 0.72)).add(0, 0.06, 0);
                    g.line(r0, r1, 0.26, tint(0xD84C1A, a * 0.78));
                    g.line(r0.add(0, 0.04, 0), r1.add(0, 0.04, 0), 0.10, tint(0xFFEE96, a * 0.94));
                    // Sculpted giant charging ivory-ember tusk rams leading the charge
                    Vec3 tRoot = head.add(side.scale(s * 0.62)).add(0, 0.55, 0);
                    Vec3 tMid = tRoot.add(fwd.scale(0.82)).add(side.scale(s * 0.18)).add(0, -0.10, 0);
                    Vec3 tTip = tMid.add(fwd.scale(0.68)).add(0, 0.42, 0);
                    g.line(tRoot, tMid, 0.16, tint(0xE8D8B8, a * 0.96));
                    g.line(tMid, tTip, 0.11, tint(0xFFF6DC, a));
                    g.line(tMid, tTip, 0.19, tint(0xFF6A1E, a * 0.55));
                }
                // Flying torn Netherrack chunks & roaring amber dust wake kicked up on both sides
                for (int k = 0; k < 6; k++) {
                    double frac = (k + 0.5) / 6.0;
                    if (frac > u) continue;
                    int s = (k % 2 == 0) ? 1 : -1;
                    Vec3 bp = floor.add(fwd.scale(len * frac)).add(side.scale(s * (0.95 + 0.55 * (u - frac))))
                            .add(0, 0.22 + 0.95 * Math.sin(unit((u - frac) * 2.2) * Math.PI), 0);
                    stoneBoulder(g, bp, 0.22, age * 0.6 + k, a * 0.92);
                }
                shockArc(g, head.add(0, 0.38, 0), fwd, side, 2.05, 0.85, 0.28, 0xFFF4C8, 0xE85A1E, a, 18);
                return true;
            }
            case "visual:v23_vindicator_pull" -> {
                // Inward-raking crimson hook streaks & dragged dust furrows (#29b)!
                double r = Math.clamp(data.horizontalDistance(), 2.5, 4.5);
                shockArc(g, floor.add(0, 0.25, 0), fwd, side, r * (1.05 - 0.65 * u), 0.74, 0.26, 0xFFE0C2, 0xD8242E, a, 18);
                slashRibbon(g, floor.add(0, 0.95, 0), fwd, side, r * (1.0 - 0.42 * u), 0.40, -0.78, 0.78, 0.0, 0xD8242E, 0xFFF0D4, a, 16);
                for (int ray = -2; ray <= 2; ray++) {
                    Vec3 d = sweep(fwd, side, ray * 0.28);
                    Vec3 outer = floor.add(d.scale(r)).add(0, 0.35, 0);
                    Vec3 inner = floor.add(d.scale(r * (0.25 + 0.75 * (1.0 - u)))).add(0, 0.35, 0);
                    g.line(outer, inner, 0.075, tint(0xFF424E, a * 0.90));
                    g.line(outer, inner, 0.032, tint(0xFFF2D6, a * 0.96));
                }
                return true;
            }
            case "visual:v23_vindicator_guillotine" -> {
                // #12a: Axe haft butt pinned right to Vindicator's live body (at), dynamically reaching targetPos (end)!
                giantExecutionAxe(g, at, end, u, age, a);
                shockRing(g, new Vec3(end.x, Math.min(at.y - 1.1, end.y) + 0.08, end.z), 2.3 * u, 0.18, 0xFFD4B8, 0xD9242E, a, 30);
                return true;
            }

            // ==================== RIDER / NAUTILUS / BRUTE / CAMEL ====================
            case "visual:v23_rider_whirl" -> {
                slashRibbon(g, floor.add(0, 1.08, 0), fwd, side, radius, 0.62, 0, Math.TAU * 0.88, 0.05, 0x6E8CFF, 0xFFF2C8, a * 0.92, 26);
                shockRing(g, floor.add(0, 0.08, 0), radius, 0.09, 0xE6ECFF, 0x4E6CE8, a * 0.62, 34);
                return true;
            }
            case "visual:v23_rider_lightning_ring" -> {
                shockRing(g, floor, radius, 0.11, 0xF2F4FF, 0x7A94FF, a * 0.82, 36);
                for (int i = 0; i < 4; i++) {
                    double a0 = i * Math.PI / 2 + age * 0.12;
                    double a1 = a0 + 0.95;
                    bolt(g, floor.add(Math.cos(a0) * radius, 0.35, Math.sin(a0) * radius),
                            floor.add(Math.cos(a1) * radius, 0.45, Math.sin(a1) * radius),
                            5, 0.22, 0.06, 0x6E8CFF, 0xFFF6D6, a * 0.9, age + i);
                }
                return true;
            }
            case "visual:v23_nautilus_hook", "visual:v23_nautilus_hook_flight" -> {
                // #8a: Server-authoritative exact anchor-head tip (end IS the live server projectile pos)!
                Vec3 tip = id.endsWith("flight") ? end : at.lerp(end, unit(t));
                metalChain3D(g, at, tip, 0.52, 0.10, 0x1A343B, 0x4B9DA8, 0xC6FFF8, a);
                SculptedVfxProps.sculptedAnchorHead(g, tip, fwd, side, a);
                return true;
            }
            case "visual:v23_nautilus_roll" -> {
                // Bespoke rotating 3D Chambered Nautilus Armor Shell & Coral-Spike Shield (ZERO Drowned wave reuse, #12b)!
                SculptedVfxProps.sculptedNautilusShellShield(g, floor, fwd, side, age, a);
                return true;
            }
            case "visual:v23_rider_charge_aura" -> {
                shockRing(g, floor, 1.25, 0.10, 0xF0F4FF, 0x7A94FF, a * 0.84, 24);
                for (int i = 0; i < 3; i++) {
                    double ang = age * 0.28 + i * Math.TAU / 3;
                    Vec3 p = floor.add(Math.cos(ang) * 0.95, 0.35 + 0.4 * ((age * 0.08 + i * 0.33) % 1.0), Math.sin(ang) * 0.95);
                    g.line(p, p.add(0, 0.45, 0), 0.055, tint(0xFFE6A8, a * 0.88));
                }
                return true;
            }
            case "visual:v23_rider_charge_hit" -> {
                shockRing(g, floor, radius * u, 0.22, 0xFFF4D4, 0x6E8CFF, a, 28);
                return true;
            }
            case "visual:v23_nautilus_riptide" -> {
                shockRing(g, floor, radius * (0.45 + 0.55 * u), 0.18, 0xD8FFFF, 0x28A8C0, a, 34);
                g.ring(floor.add(0, 0.32, 0), UP, radius * u, 0.08, tint(0x8CF4FF, a * 0.76), 28);
                return true;
            }
            case "visual:v23_nautilus_depth_trail" -> {
                // Travelling sculpted brass-coral Abyssal Depth-Mines erupting along chase trail (#12c)!
                SculptedVfxProps.sculptedDepthCharge(g, floor, radius, u, t, age, a, true);
                return true;
            }
            case "visual:v23_nautilus_depth_lock" -> {
                // Pulsing sonar abyssal target lock-on beacon on R target (#12c)!
                double pulse = 0.82 + 0.18 * Math.sin(age * 0.45);
                targetBullseye(g, floor, age, 0x38D4E6, 0xECFFFF, a * 0.94);
                shockRing(g, floor.add(0, 0.15, 0), 1.45 * pulse, 0.12, 0xE6FFFF, 0x1E9CB8, a * 0.90, 24);
                return true;
            }
            case "visual:v23_nautilus_geyser" -> {
                // Monumental 3D Abyssal Brass-Coral Depth Charge Mine & Leviathan Seabed Eruption (#12c)!
                SculptedVfxProps.sculptedDepthCharge(g, floor, radius, u, t, age, a, false);
                return true;
            }
            case "visual:v23_brute_shatter" -> {
                // Exact 4.0m 82° sweeping golden-ember axe cleave cone matching hitbox & aiming guide 1:1!
                double r = Math.clamp(data.horizontalDistance(), 3.2, 4.4);
                double half = Math.toRadians(41.0);
                slashRibbon(g, floor.add(0, 1.05, 0), fwd, side, r, 0.62, -half, half, 0.06, 0xF07824, 0xFFF4B8, a, 18);
                shockArc(g, floor.add(0, 0.14, 0), fwd, side, r * u, half, 0.30, 0xFFF4B8, 0xE86420, a, 20);
                shockArc(g, floor.add(0, 0.16, 0), fwd, side, r * 0.62 * u, half, 0.18, 0xFFD878, 0xB83C18, a * 0.85, 16);
                return true;
            }
            case "visual:v23_magma_meteor", "visual:v23_magma_bounce" -> {
                shockRing(g, floor, radius * u, 0.24, 0xFFF2AA, 0xFF5618, a, 36);
                lavaFountain(g, floor, radius * 0.85 * u, 0.45, age, 0x3D1C14, 0xFF6218, 0xFFE878, a * 0.92);
                return true;
            }
            case "visual:v23_brute_ragnarok" -> {
                shockRing(g, floor, 1.65, 0.12, 0xFFE88C, 0xE84B24, a * 0.92, 28);
                for (int i = 0; i < 3; i++) {
                    double ang = age * 0.25 + i * Math.TAU / 3;
                    bolt(g, floor.add(Math.cos(ang) * 1.1, 0.1, Math.sin(ang) * 1.1),
                            floor.add(Math.cos(ang) * 0.85, 2.1, Math.sin(ang) * 0.85),
                            5, 0.18, 0.055, 0xF07824, 0xFFF4B8, a * 0.9, age + i);
                }
                return true;
            }
            case "visual:v23_camel_sandstorm", "visual:v23_camel_rally_burst" -> {
                // Camel Husk R1: swirling golden sandstorm rally aura + war-bell expansion (#35a)!
                boolean burst = id.endsWith("burst");
                double r = burst ? radius * u : radius;
                shockRing(g, floor, r, burst ? 0.22 : 0.12, 0xFFF2B2, 0xE09C34, a * (burst ? 0.95 : 0.76), 34);
                for (int i = 0; i < 4; i++) {
                    double ang = age * 0.22 + i * Math.PI / 2.0;
                    wardWisp(g, floor.add(0, 0.55 + (i % 2) * 0.5, 0), new Vec3(Math.cos(ang), 0, Math.sin(ang)),
                            r * 0.65, 2.0, 0.35, 0xE8AE48, 0xFFF6C4, a * 0.84);
                }
                return true;
            }
            // ==================== ILLUSIONER R (#26) & BOGGED/PARCHED (#28) ====================
            case "visual:v23_illusioner_mirror_clone" -> {
                // Shimmering crystal-blue Mirror Clone silhouette hovering above a prismatic reflection ring!
                double bob = 0.08 * Math.sin(age * 0.24);
                Vec3 body = floor.add(0, 0.88 + bob, 0);
                SculptedVfxProps.frustumBand(g, floor.add(0, bob, 0), 6, 0.08, 0.34, 1.38, 0.22, age * 0.08,
                        0x26346E, 0x8AA8FF, a * 0.72, 2);
                crystal(g, body.add(0, 0.74, 0), 0.24, 0.28, 0xDCE8FF, a * 0.92, 2);
                shockRing(g, floor.add(0, 0.04, 0), 0.95, 0.065, 0xE8F0FF, 0x6280F0, a * 0.84, 20);
                return true;
            }
            case "visual:v23_bogged_shroom" -> {
                double sc = Math.clamp(radius, 0.95, 1.85);
                SculptedVfxProps.sculptedGlowMushroom(g, floor, sc * 1.15, age, a);
                shockRing(g, floor.add(0, 0.04, 0), 0.75 * sc, 0.055, 0xB8FF78, 0x2A8A3E, a * 0.62, 20);
                return true;
            }
            case "visual:v23_bogged_spore_lob" -> {
                double p = unit(t * 1.35);
                Vec3 cur = at.lerp(end, p).add(0, Math.sin(p * Math.PI) * 1.55, 0);
                crystal(g, cur, 0.24, 0.22, 0x76F64E, a, 2);
                crystal(g, cur.add(0, 0.10, 0), 0.14, 0.12, 0xECFFB8, a, 2);
                g.line(at.lerp(end, Math.max(0, p - 0.22)).add(0, Math.sin(Math.max(0, p - 0.22) * Math.PI) * 1.55, 0), cur, 0.08, tint(0x6CE848, a * 0.82));
                return true;
            }
            case "visual:v23_bogged_spore_plant" -> {
                shockRing(g, floor.add(0, 0.05, 0), radius * u, 0.14, 0xD8FF96, 0x38B844, a * 0.88, 24);
                for (int i = 0; i < 6; i++) {
                    double ang = i * Math.TAU / 6.0 + age * 0.12;
                    Vec3 p = floor.add(Math.cos(ang) * radius * 0.65 * u, 0.15 + 0.65 * Math.sin(t * Math.PI), Math.sin(ang) * radius * 0.65 * u);
                    crystal(g, p, 0.09, 0.12, 0xB2FF6E, a * (1 - 0.4 * t), 2);
                }
                return true;
            }
            case "visual:v23_bogged_spore_dart" -> {
                // Bogged W: High-velocity spinning bone-thorn spore-breaker dart!
                double p = unit(t * 1.65);
                Vec3 head = at.lerp(end, p);
                Vec3 tail = at.lerp(end, Math.max(0, p - 0.36));
                spear(g, tail, head, 1.35, 0x1A421C, 0x62EC4E, 0xDEFF9A, 0xFFFFFF, a);
                g.ring(head.subtract(fwd.scale(0.35)), fwd, 0.28, 0.045, tint(0xB8FF78, a * 0.92), 12);
                return true;
            }
            case "visual:v23_bogged_mycelium", "visual:v23_bogged_mycelium_surge", "visual:v23_bogged_vine" -> {
                boolean surge = id.endsWith("surge");
                bolt(g, at, end, 9, surge ? 0.22 : 0.14, surge ? 0.11 : 0.055, 0x269E4E, surge ? 0xF4FFC2 : 0xAEFF92, a * 0.94, age * (surge ? 0.95 : 0.35));
                g.line(at, end, surge ? 0.075 : 0.025, tint(0xE0FFC4, a * 0.92));
                if (surge) {
                    Vec3 pulse = at.lerp(end, unit(t * 1.45));
                    crystal(g, pulse, 0.24, 0.24, 0xECFFB8, a, 2);
                }
                return true;
            }
            case "visual:v23_bogged_shroom_burst", "visual:v23_bogged_blind_pop" -> {
                // 360-degree Glow-Mushroom Spore Detonation (rising luminous mushroom-cloud dome + 8 radiating spore needles)!
                boolean blind = id.endsWith("blind_pop");
                double r = radius * u;
                int outerCol = blind ? 0x9C44E8 : 0x3CE04E;
                int coreCol = blind ? 0xF0C8FF : 0xDCFFA0;
                SculptedVfxProps.frustumBand(g, floor, 12, 0.08, r * 0.28, 1.85 * u, r * 0.72, age * 0.22,
                        blind ? 0x361458 : 0x164E22, outerCol, a * (0.72 * (1 - 0.35 * t)), 2);
                shockRing(g, floor.add(0, 0.08, 0), r, 0.24, coreCol, outerCol, a, 32);
                shockRing(g, floor.add(0, 0.55 * u, 0), r * 0.74, 0.16, 0xFFFFFF, coreCol, a * 0.86, 24);
                for (int i = 0; i < 8; i++) {
                    double ang = i * Math.TAU / 8.0 + 0.2;
                    Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    spear(g, floor.add(0, 0.55, 0), floor.add(d.scale(r)).add(0, 0.42, 0),
                            1.05, blind ? 0x2E1248 : 0x14421C, outerCol, coreCol, 0xFFFFFF, a * 0.92);
                }
                return true;
            }
            case "visual:v23_bogged_bounce_arc" -> {
                Vec3 prev = null;
                for (int i = 0; i <= 8; i++) {
                    double f = i / 8.0;
                    if (f > u) break;
                    Vec3 cur = at.lerp(end, f).add(0, Math.sin(f * Math.PI) * 2.1, 0);
                    if (prev != null) {
                        g.line(prev, cur, 0.16 * (1 - 0.3 * f), tint(0x6EF562, a * 0.85));
                        g.line(prev, cur, 0.06, tint(0xECFFB8, a * 0.95));
                    }
                    prev = cur;
                }
                return true;
            }
            case "visual:v23_bogged_peat_pool" -> {
                shockRing(g, floor, radius, 0.14, 0xA8F672, 0x2A4824, a * 0.82, 30);
                SculptedVfxProps.capDisc(g, floor, 14, 0.04, radius * 0.92, age * 0.04, 0x1C341A, 0x3E682C, a * 0.42, 0);
                return true;
            }
            case "visual:v23_bogged_giant_canopy" -> {
                // Towering 4.5m Giant Mother-Mushroom Canopy dome + glowing pulsating spore cap & drifting spores!
                SculptedVfxProps.sculptedGlowMushroom(g, floor, 3.25, age, a * 0.92);
                shockRing(g, floor.add(0, 0.06, 0), radius, 0.18, 0xC6FF8A, 0x28A842, a * 0.86, 36);
                for (int i = 0; i < 8; i++) {
                    double k = (age * 0.06 + i * 0.125) % 1.0;
                    double ang = i * Math.TAU / 8.0 + age * 0.09;
                    Vec3 sp = floor.add(Math.cos(ang) * radius * 0.68, 2.55 * (1.0 - k), Math.sin(ang) * radius * 0.68);
                    crystal(g, sp, 0.14, 0.18, i % 2 == 0 ? 0xB8FF78 : 0xD488FF, a * Math.sin(k * Math.PI), 2);
                }
                return true;
            }
            case "visual:v23_parched_obelisk" -> {
                // Parched W (#16a): Faceted Solar Desert-Glass Obelisk + orbiting golden mirror-lens rings + heat mirage!
                SculptedVfxProps.sculptedGlassObelisk(g, floor, age, a);
                g.ring(floor.add(0, 1.35 + 0.12 * Math.sin(age * 0.25), 0), UP, 1.05, 0.055, tint(0xFFE878, a * 0.88), 20);
                for (int i = 0; i < 3; i++) {
                    double ang = age * 0.24 + i * Math.TAU / 3.0;
                    crystal(g, floor.add(Math.cos(ang) * 0.95, 1.15 + 0.25 * Math.sin(age * 0.3 + i), Math.sin(ang) * 0.95),
                            0.12, 0.24, 0xFFF4B4, a * 0.92, 2);
                }
                return true;
            }
            case "visual:v23_parched_sand_wave" -> {
                // Parched E (#16a): Angled blazing sand-slide wake + golden kicked-up desert sand plumes!
                double len = Math.clamp(data.horizontalDistance(), 2.0, 10.0);
                Vec3 tip = floor.add(fwd.scale(len * u));
                for (int s : new int[]{-1, 1}) {
                    Vec3 a0 = floor.add(side.scale(s * 0.45)).add(0, 0.08, 0);
                    Vec3 b0 = tip.add(side.scale(s * 0.95)).add(0, 0.14, 0);
                    g.surfaceGradient(a0, b0, b0.add(0, 0.72, 0), a0.add(0, 0.45, 0),
                            tint(0xD87A1E, a * 0.76), tint(0xFFD664, a * 0.84),
                            tint(0xFFF6C2, 0.0), tint(0xFFF6C2, 0.0), 2);
                }
                shockArc(g, tip.add(0, 0.22, 0), fwd, side, 1.65, 0.82, 0.24, 0xFFF6C4, 0xF08820, a, 16);
                return true;
            }
            case "visual:v23_parched_dust_fan" -> {
                // Parched E Blind Fan (#16a): Swirling golden hot-sand billowing fan + blazing embers!
                SculptedVfxProps.capDisc(g, floor, 14, 0.04, radius * u, age * 0.12, 0xB86214, 0xFFCE54, a * 0.56, 2);
                shockRing(g, floor.add(0, 0.08, 0), radius * u, 0.22, 0xFFF8C6, 0xE87A1E, a * 0.90, 28);
                for (int i = 0; i < 8; i++) {
                    double ang = i * Math.TAU / 8.0 + age * 0.16;
                    Vec3 ep = floor.add(Math.cos(ang) * radius * 0.72 * u, 0.25 + 0.85 * Math.sin(t * Math.PI), Math.sin(ang) * radius * 0.72 * u);
                    crystal(g, ep, 0.14, 0.18, i % 2 == 0 ? 0xFFF29C : 0xFF8C22, a * (1 - 0.35 * t), 2);
                }
                return true;
            }
            case "visual:v23_parched_glass_trench" -> {
                // Parched R (#16a): Blazing Solar-Kiln Superbeam & molten vitrified golden-obsidian glass fissure studded with razor crystal blades!
                double len = Math.clamp(data.horizontalDistance(), 4.0, 15.0);
                Vec3 beamEnd = floor.add(fwd.scale(len));
                lolPlasmaLaser(g, floor.add(0, 0.55, 0), beamEnd.add(0, 0.55, 0), 0.34, age, 0xFF7E16, 0xFFF8C8, a * 0.90, true);
                for (int i = 0; i < 7; i++) {
                    double frac = 0.08 + i * 0.14;
                    int s = (i % 2 == 0) ? 1 : -1;
                    Vec3 base = floor.add(fwd.scale(len * frac)).add(side.scale(s * 0.62));
                    iceSpire(g, base, 0.20, 0.82 + 0.28 * (i % 3), Math.atan2(fwd.z, fwd.x) + s * 0.4, a * 0.45);
                    crystal(g, base.add(0, 0.48, 0), 0.22, 0.68, i % 2 == 0 ? 0xFFAA28 : 0xFFF49C, a * 0.94, 2);
                }
                return true;
            }
            case "visual:v23_parched_glass_nova" -> {
                // Parched R Obelisk Shatter (#16a): 12 blazing golden prism-glass spears + double solar shockwave!
                double r = radius * u;
                shockRing(g, floor.add(0, 0.08, 0), r, 0.30, 0xFFFFE6, 0xFF8C1E, a, 38);
                shockRing(g, floor.add(0, 0.55, 0), r * 0.72, 0.18, 0xFFF4A8, 0xD85A14, a * 0.88, 28);
                for (int i = 0; i < 12; i++) {
                    double ang = i * Math.TAU / 12.0;
                    Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    spear(g, floor.add(0, 0.85, 0), floor.add(d.scale(r)).add(0, 0.40, 0),
                            1.30, 0x8E380C, 0xFFA224, 0xFFF6AE, 0xFFFFFF, a);
                }
                return true;
            }
            case "visual:v23_camel_dune_slam" -> {
                shockRing(g, floor, radius * u, 0.22, 0xFFF0B4, 0xC9903A, a, 36);
                for (int i = 0; i < 6; i++) {
                    double ang = i * Math.TAU / 6;
                    Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    stoneSlab(g, floor.add(d.scale(radius * 0.72 * u)), d, rightOf(d), 0.72, 1.25 * (1 - 0.5 * t), 0.32, 0x7A5C2E, 0xFFE294, a);
                }
                return true;
            }
            default -> {
                return false;
            }
        }
    }
}
