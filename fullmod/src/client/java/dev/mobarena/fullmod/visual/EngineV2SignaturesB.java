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
            case "visual:v23_zombie_grave_raise", "visual:v23_zombie_abomination" -> {
                boolean mega = id.endsWith("abomination");
                int hands = mega ? 6 : 3;
                double r = mega ? radius * 0.82 : 1.05;
                for (int i = 0; i < hands; i++) {
                    double ang = i * Math.TAU / hands + age * 0.06;
                    Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    graveHand(g, floor.add(d.scale(r * (0.45 + 0.45 * u))), d.scale(-1),
                            (mega ? 1.8 : 1.1) * (1 - 0.35 * t), 0.5 + 0.4 * u, a);
                }
                shockRing(g, floor, radius * u, mega ? 0.16 : 0.09, 0xA8FF8C, 0x438C3B, a, 28);
                return true;
            }

            // ==================== CAVE SPIDER ====================
            case "visual:v23_cave_fang" -> {
                // Curved snapping 3D twin venomous pincer-fangs biting tightly around the target!
                double snap = easeOut(Math.min(1.0, t * 2.1));
                double spread = 0.58 * (1.0 - 0.72 * snap);
                Vec3 biteCenter = end;
                Vec3 baseOff = biteCenter.subtract(fwd.scale(0.52));
                for (int s : new int[]{-1, 1}) {
                    Vec3 root = baseOff.add(side.scale(s * (spread + 0.14))).add(0, 0.18, 0);
                    Vec3 elbow = biteCenter.subtract(fwd.scale(0.12)).add(side.scale(s * (spread + 0.24))).add(0, 0.12, 0);
                    Vec3 tip = biteCenter.add(fwd.scale(0.22)).add(side.scale(s * (0.06 + spread * 0.25))).add(0, -0.06, 0);
                    // Curved upper fang blade + glowing neon-venom edge
                    g.surface(root, elbow, tip, root.add(0, -0.14, 0), tint(0x164024, a * 0.94), 2);
                    g.line(root, elbow, 0.085, tint(0x36E860, a * 0.96));
                    g.line(elbow, tip, 0.065, tint(0xD8FFA8, a));
                    g.line(elbow, tip, 0.030, tint(0xFFFFFF, a * 0.95));
                }
                if (snap > 0.45) {
                    double burst = (snap - 0.45) / 0.55;
                    shockRing(g, biteCenter, 0.22 + 0.65 * burst, 0.08, 0xE6FFB8, 0x32DC58, a * (1.0 - 0.5 * burst), 16);
                    crystal(g, biteCenter, 0.14, 0.20, 0x9EFF7A, a, 2);
                }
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
                double r = Math.clamp(data.horizontalDistance(), 2.2, 4.0);
                shockRing(g, floor, r, 0.14, 0xC8FF90, 0x26A83C, a * 0.88, 32);
                g.ring(floor.add(0, 0.05, 0), UP, r * 0.62, 0.06, tint(0x4EE860, a * 0.68), 24);
                orbWeaverWeb3D(g, floor.add(0, 0.03, 0), r * 0.92, 8, 2, 1.0, age, 0x3CD452, 0xD2FFA8, false, a * 0.52);
                for (int i = 0; i < 6; i++) {
                    double k = (age * 0.06 + i * 0.17) % 1.0;
                    double ang = i * Math.TAU / 6 + age * 0.06;
                    Vec3 bPos = floor.add(Math.cos(ang) * r * (0.3 + 0.5 * (i % 2)), 0.08 + k * 0.78, Math.sin(ang) * r * (0.3 + 0.5 * (i % 2)));
                    crystal(g, bPos, 0.12 * (1 - 0.4 * k), 0.15 * (1 - 0.4 * k), 0xB8FF7C, Math.sin(k * Math.PI) * a * 0.9, 2);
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
            case "visual:v23_cave_petrify_cone" -> {
                double r = Math.clamp(data.horizontalDistance(), 3.0, 8.0);
                double half = Math.toRadians(40);
                shockArc(g, floor.add(0, 0.14, 0), fwd, side, r * u, half, 0.22, 0xF4FFE0, 0x58E86B, a, 20);
                shockArc(g, floor.add(0, 0.36, 0), fwd, side, r * (0.45 + 0.55 * u), half, 0.14, 0xC8FFAA, 0x2AA844, a * 0.82, 16);
                breathPlume(g, at.add(0, 0.75, 0), floor, fwd, side, r * u, half, age, 0x164224, 0x45D95E, 0xDCFFC4, a * 0.88);
                for (int i = -2; i <= 2; i++) {
                    Vec3 ray = sweep(fwd, side, half * i / 2.2);
                    g.line(at.add(0, 0.65, 0), at.add(0, 0.45, 0).add(ray.scale(r * u)), 0.055, tint(0xD8FFBA, a * 0.85));
                }
                return true;
            }

            // ==================== DROWNED (PYKE) ====================
            case "visual:v23_drowned_stab", "visual:v23_drowned_harpoon" -> {
                boolean harpoon = id.endsWith("harpoon");
                thrownTrident(g, at, end, unit(t * 1.75), Math.max(0, t - 0.65) * 2.5, a);
                if (harpoon) {
                    metalChain3D(g, at, at.lerp(end, unit(t * 1.75)), 0.48, 0.08, 0x16383B, 0x3EB8B5, 0xB8FFF8, a * 0.92);
                } else {
                    spear(g, at, end, 1.3, 0x12383D, 0x36C8C2, 0x9EFFF5, 0xFFFFFF, a);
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
            case "visual:v23_drowned_phantom_return" -> {
                Vec3 cur = at.lerp(end, u);
                oceanWaveCrest(g, cur.add(0, -0.5, 0), fwd, side, age, 1.15, true, 0x10363C, 0x32C4BE, 0xCCFFFA, a);
                g.line(at, end, 0.14, tint(0x3ACBC4, a * 0.65));
                g.line(at, end, 0.05, tint(0xD8FFFA, a));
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
                SculptedVfxProps.sculptedBeehive(g, floor, radius, age, a);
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
            case "visual:v23_jockey_web_line" -> {
                silkStrand3D(g, at, end, 0.05, 0.055, 0.04, age, 0xE6FFB8, 0xFFFFFF, a * 0.98, 12);
                g.line(at, end, 0.038, tint(0xFFFFFF, a * 0.92));
                crystal(g, end, 0.22, 0.22, 0xD8F596, a, 2);
                return true;
            }
            case "visual:v23_jockey_swing_arc" -> {
                // Curved bright spider-silk arc trailing along Spider Jockey's Q swing path!
                silkStrand3D(g, at, end, 0.04, 0.065, 0.045, age, 0xD8F6A4, 0xFFFFFF, a * 0.92, 6);
                g.line(at.add(0, -0.22, 0), end.add(0, -0.22, 0), 0.055, tint(0xC8F088, a * 0.76));
                return true;
            }
            case "visual:v23_jockey_perch" -> {
                shockRing(g, floor, 1.35, 0.06, 0xE6FFAC, 0x9AC44E, a * 0.78, 24);
                orbWeaverWeb3D(g, floor.add(0, 0.04, 0), 1.45, 8, 2, 1.0, age, 0xD2F092, 0xFFFFFF, false, a * 0.65);
                targetBullseye(g, floor, age, 0x9AC44E, 0xF4FFCC, a * 0.72);
                return true;
            }
            case "visual:v23_jockey_pounce", "visual:v23_jockey_net", "visual:v23_jockey_arrow" -> {
                if (id.endsWith("arrow")) {
                    spear(g, at, end, 0.85, 0x3A4A24, 0xC9E874, 0xF4FFC4, 0xFFFFFF, a);
                } else {
                    silkStrand3D(g, at, end, 0.1, 0.07, 0.06, age, 0xD4F09A, 0xFFFFFF, a, 10);
                    orbWeaverWeb3D(g, end.add(0, -0.4, 0), 1.6 * u, 8, 2, u, age, 0xCBE882, 0xFFFFFF, false, a * 0.9);
                }
                return true;
            }
            case "visual:v23_jockey_hunt_field" -> {
                double len = Math.clamp(data.horizontalDistance(), 3.0, 14.0);
                double halfW = 2.25;
                energyLane(g, floor, fwd, side, len, halfW, 0.05, 0x263218, 0x9CC452, 0xEFFFBA, a * 0.62);
                // Dense criss-crossing spider-silk canopy strands + bone stakes along both borders!
                for (int i = 0; i <= 4; i++) {
                    Vec3 center = floor.add(fwd.scale(len * i / 4.0));
                    Vec3 left = center.subtract(side.scale(halfW)), right = center.add(side.scale(halfW));
                    g.line(left, left.add(0, 1.15, 0), 0.065, tint(0xE8E2C8, a * 0.92));
                    g.line(right, right.add(0, 1.15, 0), 0.065, tint(0xE8E2C8, a * 0.92));
                    silkStrand3D(g, left.add(0, 0.85, 0), right.add(0, 0.85, 0), 0.16, 0.042, 0.03, age + i, 0xDCEFA8, 0xFFFFFF, a * 0.82, 6);
                    if (i < 4) {
                        Vec3 nextCenter = floor.add(fwd.scale(len * (i + 1) / 4.0));
                        Vec3 nLeft = nextCenter.subtract(side.scale(halfW)), nRight = nextCenter.add(side.scale(halfW));
                        g.line(left.add(0, 0.72, 0), nRight.add(0, 0.25, 0), 0.034, tint(0xF4FFE0, a * 0.76));
                        g.line(right.add(0, 0.72, 0), nLeft.add(0, 0.25, 0), 0.034, tint(0xF4FFE0, a * 0.76));
                        orbWeaverWeb3D(g, center.lerp(nextCenter, 0.5), 2.15, 8, 2, 1.0, age + i, 0xCBE882, 0xFFFFFF, false, a * 0.70);
                    }
                }
                // Animated scurrying 3D spiderlings patrolling the web domain!
                for (int sp = 0; sp < 6; sp++) {
                    double frac = ((age * 0.022 + sp * 0.17) % 1.0);
                    double along = (sp % 2 == 0 ? frac : 1.0 - frac) * len;
                    double lat = Math.sin(age * 0.14 + sp * 1.9) * (halfW * 0.72);
                    Vec3 sPos = floor.add(fwd.scale(along)).add(side.scale(lat)).add(0, 0.18, 0);
                    Vec3 sDir = (sp % 2 == 0 ? fwd : fwd.scale(-1));
                    Vec3 sSide = rightOf(sDir);
                    fistBox(g, sPos, sDir, sSide, UP, 0.14, 0.18, 0.10, 0x1A1820, 0x342A3A, 0xE83848, a * 0.94);
                    for (int leg = -1; leg <= 1; leg++) {
                        double wiggle = Math.sin(age * 0.75 + sp + leg) * 0.08;
                        Vec3 lEnd = sPos.add(sSide.scale(-0.34)).add(sDir.scale(leg * 0.12 + wiggle)).add(0, -0.14, 0);
                        Vec3 rEnd = sPos.add(sSide.scale(0.34)).add(sDir.scale(leg * 0.12 - wiggle)).add(0, -0.14, 0);
                        g.line(sPos, lEnd, 0.024, tint(0x28222C, a * 0.90));
                        g.line(sPos, rEnd, 0.024, tint(0x28222C, a * 0.90));
                    }
                    crystal(g, sPos.add(sDir.scale(0.16)).add(0, 0.05, 0), 0.05, 0.05, 0xFF3A44, a, 2);
                }
                return true;
            }
            case "visual:v23_jockey_dismount", "visual:v23_jockey_remount" -> {
                boolean re = id.endsWith("remount");
                shockRing(g, floor, radius * u, 0.14, re ? 0xFFF2A6 : 0xE0F2A0, re ? 0xE69E2E : 0x8CA852, a, 28);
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
                shockRing(g, at, radius * u, 0.10, 0xFFF0A6, 0xE83244, a, 24);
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
                slashRibbon(g, floor.add(0, 0.9, 0), fwd, side, radius, 0.55, 0, Math.TAU * 0.92, 0.08, 0x5CD6FF, 0xECFFFF, a, 24);
                shockRing(g, floor, radius, 0.12, 0xD8FFFF, 0x4EC4F0, a * 0.85, 34);
                return true;
            }
            case "visual:v23_rider_lightning_ring" -> {
                shockRing(g, floor, radius, 0.11, 0xDCFFFF, 0x56D0FF, a * 0.82, 36);
                for (int i = 0; i < 4; i++) {
                    double a0 = i * Math.PI / 2 + age * 0.12;
                    double a1 = a0 + 0.95;
                    bolt(g, floor.add(Math.cos(a0) * radius, 0.35, Math.sin(a0) * radius),
                            floor.add(Math.cos(a1) * radius, 0.45, Math.sin(a1) * radius),
                            5, 0.22, 0.06, 0x52C8FF, 0xF2FFFF, a * 0.9, age + i);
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
                shockRing(g, floor, 1.25, 0.10, 0xE6FFFF, 0x52C8FF, a * 0.84, 24);
                for (int i = 0; i < 3; i++) {
                    double ang = age * 0.28 + i * Math.TAU / 3;
                    Vec3 p = floor.add(Math.cos(ang) * 0.95, 0.35 + 0.4 * ((age * 0.08 + i * 0.33) % 1.0), Math.sin(ang) * 0.95);
                    g.line(p, p.add(0, 0.45, 0), 0.055, tint(0x9EF0FF, a * 0.88));
                }
                return true;
            }
            case "visual:v23_rider_charge_hit" -> {
                shockRing(g, floor, radius * u, 0.22, 0xECFFFF, 0x4EC4F0, a, 28);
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
            case "visual:v23_wither_riposte" -> {
                // Single conical molten sword-qi + helical wind-pressure ribbon (zero double pink-white bars!)
                double len = Math.clamp(data.horizontalDistance(), 2.5, 4.8);
                String key = Math.round(at.x * 8) + ":" + Math.round(at.z * 8) + ":" + Math.round(fwd.x * 10) + ":" + Math.round(fwd.z * 10);
                dev.mobarena.fullmod.vfx.presets.WitherSkeletonVfx.spawnRiposteLance(key, -1, at, fwd, (float) len);
                // Crisp ground-hugging charred scorch cut line + helical molten wind-spark trails peeling off the lance
                double thrust = easeOut(unit(t * 2.8));
                double curLen = len * thrust;
                Vec3 gStart = floor.add(0, 0.05, 0);
                Vec3 gEnd = floor.add(fwd.scale(curLen)).add(0, 0.05, 0);
                double fade = a * Math.max(0.0, 1.0 - t * 1.10);
                if (fade > 0.02) {
                    g.line(gStart, gEnd, 0.16 * (1 - 0.5 * t), tint(0x5C1108, fade * 0.78));
                    g.line(gStart.add(0, 0.01, 0), gEnd.add(0, 0.01, 0), 0.055 * (1 - 0.45 * t), tint(0xFF4500, fade * 0.88));
                    Vec3 prevSpiral = null;
                    for (int i = 0; i <= 12 && g.quads.size() + 2 < g.limit; i++) {
                        double f = i / 12.0;
                        double ang = f * Math.TAU * 1.65 - age * 0.45;
                        double env = Math.sin(f * Math.PI);
                        double rad = (0.06 + 0.24 * env) * (1.0 - 0.35 * f);
                        Vec3 pt = at.add(fwd.scale(curLen * f))
                                .add(side.scale(Math.cos(ang) * rad))
                                .add(0, Math.sin(ang) * rad, 0);
                        if (prevSpiral != null) {
                            g.line(prevSpiral, pt, 0.028 * (0.4 + 0.6 * env),
                                    tint(i % 3 == 0 ? 0xFF7B00 : 0xFF4500, fade * (0.45 + 0.50 * env)));
                        }
                        prevSpiral = pt;
                    }
                }
                return true;
            }
            case "visual:v23_wither_riposte_hit" -> {
                // Instant horizontal cross-slash molten spark burst at struck target
                String key = Math.round(at.x * 8) + ":" + Math.round(at.y * 8) + ":" + Math.round(at.z * 8);
                dev.mobarena.fullmod.vfx.presets.WitherSkeletonVfx.spawnRiposteCrossSpark(key, -1, at);
                double fade = a * Math.max(0.0, 1.0 - t * 1.35);
                if (fade > 0.02) {
                    double hReach = 0.65 + 0.95 * u;
                    double vReach = 0.35 + 0.48 * u;
                    // Wide horizontal molten slash spark + crisp vertical cross
                    g.line(at.subtract(side.scale(hReach)), at.add(side.scale(hReach)), 0.075 * (1 - 0.55 * t), tint(0xFF4500, fade * 0.92));
                    g.line(at.subtract(side.scale(hReach * 0.82)), at.add(side.scale(hReach * 0.82)), 0.026 * (1 - 0.5 * t), tint(0xFFF3CC, fade * 0.94));
                    g.line(at.add(0, -vReach, 0), at.add(0, vReach, 0), 0.048 * (1 - 0.55 * t), tint(0xFF7B00, fade * 0.88));
                    for (int i = 0; i < 6; i++) {
                        double ang = i * Math.TAU / 6.0 + 0.35;
                        Vec3 ray = side.scale(Math.cos(ang) * 1.15).add(0, Math.sin(ang) * 0.65, 0).add(fwd.scale(0.28)).normalize();
                        Vec3 tip = at.add(ray.scale(0.28 + 0.88 * u));
                        g.line(tip.subtract(ray.scale(0.24 * (1 - 0.5 * t))), tip, 0.024, tint(i % 2 == 0 ? 0xFF7B00 : 0xFF4500, fade * 0.90));
                    }
                }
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
