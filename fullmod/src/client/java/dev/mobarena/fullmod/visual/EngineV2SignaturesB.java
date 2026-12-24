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
                for (int s : new int[]{-1, 1}) {
                    Vec3 off = side.scale(s * 0.24);
                    spear(g, at.add(off), at.lerp(end, unit(t * 1.9)).add(off), 0.9,
                            0x143822, 0x36D95A, 0x9EFF8A, 0xF2FFE6, a);
                }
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
                shockRing(g, floor, 1.15 + 0.25 * Math.sin(age * 0.35), 0.11, 0x9EFFF5, 0x289E9A, a * 0.72, 24);
                wardWisp(g, floor.add(0, 0.24, 0), new Vec3(Math.cos(age * 0.22), 0, Math.sin(age * 0.22)),
                        1.05, 1.6, 0.18, 0x34C4BE, 0xC6FFFA, a * 0.85);
                return true;
            }
            case "visual:v23_drowned_phantom" -> {
                Vec3 core = floor.add(0, 0.9, 0);
                crystal(g, core, 0.32, 0.72, 0x4CE6DC, a * 0.88, 2);
                shockRing(g, floor, 1.15, 0.08, 0xB4FFF8, 0x268E8C, a * 0.85, 22);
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
                // Iconic Pyke X-cross blades on ground + vertical eruption blades on strike!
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
                    executionBlade(g, floor, dA, dB, u, age, a);
                    shockRing(g, floor, arm * u, 0.16, 0xFFF2AA, 0x2BC4BC, a, 32);
                } else {
                    g.ring(floor, UP, arm * (1 - 0.35 * t), 0.055, tint(0xA6FFF6, a * 0.85), 28);
                }
                return true;
            }

            // ==================== HUSK ====================
            case "visual:v23_husk_quicksand" -> {
                whirlpoolEye(g, floor, radius, age, 0x5C431C, 0xC99844, 0xFFE6A6, a * 0.86);
                return true;
            }
            case "visual:v23_husk_pool" -> {
                double len = Math.clamp(data.horizontalDistance(), 1.5, 6.0);
                energyLane(g, floor, fwd, side, len, 0.95, 0.05, 0x5E431E, 0xD4A148, 0xFFE9A8, a * 0.88);
                return true;
            }
            case "visual:v23_husk_siphon" -> {
                Vec3 mid = at.lerp(end, 0.5).add(0, 0.55, 0);
                g.line(at, mid, 0.09, tint(0xE06040, a * 0.85));
                g.line(mid, end, 0.09, tint(0xFFD670, a * 0.95));
                crystal(g, at.lerp(end, u), 0.15, 0.24, 0xFFE28A, a, 2);
                return true;
            }
            case "visual:v23_husk_sandstorm" -> {
                shockRing(g, floor, radius, 0.14, 0xFFE8A8, 0xBA8632, a * 0.78, 40);
                for (int tier = 0; tier < 3; tier++) {
                    double h = 0.45 + tier * 0.85;
                    double r = radius * (0.58 + tier * 0.18);
                    double ang = age * (0.18 + tier * 0.06) + tier * 2.1;
                    wardWisp(g, floor.add(0, h, 0), new Vec3(Math.cos(ang), 0, Math.sin(ang)),
                            r, 2.3, 0.35, 0xD4A048, 0xFFF0BE, a * 0.76);
                }
                return true;
            }

            // ==================== BEE ====================
            case "visual:v23_bee_flower" -> {
                for (int i = 0; i < 6; i++) {
                    double ang = i * Math.TAU / 6 + age * 0.04;
                    Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    Vec3 p = floor.add(d.scale(0.42)).add(0, 0.16, 0);
                    crystal(g, p, 0.15, 0.09, i % 2 == 0 ? 0xFFE052 : 0xFFF6A8, a * 0.92, 2);
                }
                crystal(g, floor.add(0, 0.24 + 0.06 * Math.sin(age * 0.2), 0), 0.16, 0.18, 0xFF9E22, a, 2);
                g.ring(floor, UP, 0.85, 0.035, tint(0xFFE066, a * 0.62), 20);
                return true;
            }
            case "visual:v23_bee_hive" -> {
                double ripen = Math.clamp(age / 100.0, 0.25, 1.0);
                Vec3 hivePos = floor.add(0, 0.42, 0);
                fistBox(g, hivePos, new Vec3(0, 0, 1), new Vec3(1, 0, 0), UP,
                        0.32 + 0.14 * ripen, 0.32 + 0.14 * ripen, 0.36 + 0.14 * ripen,
                        0x7A4B12, 0xE6A422, 0xFFF296, a * 0.94);
                g.ring(floor, UP, radius * (0.7 + 0.3 * ripen), 0.048, tint(0xFFD94A, a * 0.8), 24);
                for (int i = 0; i < 3; i++) {
                    double ang = age * 0.15 + i * Math.TAU / 3;
                    crystal(g, hivePos.add(Math.cos(ang) * 0.58, 0.35 + 0.12 * Math.sin(age * 0.2 + i), Math.sin(ang) * 0.58),
                            0.08, 0.14, 0xFFE870, a * 0.9, 2);
                }
                return true;
            }
            case "visual:v23_bee_sting", "visual:v23_bee_bind" -> {
                if (id.endsWith("bind")) {
                    chainLinkLine(g, at, end, 7, 0.08, 0xD9961E, 0xFFF49E, a);
                    shockRing(g, at, 0.85, 0.07, 0xFFF6B0, 0xE6A428, a, 18);
                    shockRing(g, end, 0.85, 0.07, 0xFFF6B0, 0xE6A428, a, 18);
                } else {
                    spear(g, at, at.lerp(end, unit(t * 1.9)), 1.1, 0x5C3A0E, 0xF0B224, 0xFFE878, 0xFFFFFF, a);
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
            case "visual:v23_witch_puddle_toxic", "visual:v23_witch_puddle_frost", "visual:v23_witch_puddle_nectar" -> {
                boolean frost = id.endsWith("frost"), nectar = id.endsWith("nectar");
                int rim = frost ? 0x4EB8FF : nectar ? 0xFF6B9E : 0x4ED64A;
                int core = frost ? 0xD6F6FF : nectar ? 0xFFD6E8 : 0xC4FF94;
                shockRing(g, floor, radius, 0.09, core, rim, a * 0.76, 32);
                g.ring(floor.add(0, 0.04, 0), UP, radius * 0.62, 0.04, tint(rim, a * 0.5), 24);
                for (int i = 0; i < 4; i++) {
                    double k = (age * 0.055 + i * 0.25) % 1.0;
                    double ang = i * 1.57 + age * 0.08;
                    Vec3 bPos = floor.add(Math.cos(ang) * radius * 0.55, 0.1 + k * 0.85, Math.sin(ang) * radius * 0.55);
                    if (frost) iceSpire(g, bPos.add(0, -k * 0.85, 0), 0.14, 0.55, ang, a * 0.75);
                    else crystal(g, bPos, 0.12 * (1 - 0.5 * k), 0.14 * (1 - 0.5 * k), core, Math.sin(k * Math.PI) * a, 2);
                }
                return true;
            }
            case "visual:v23_witch_cauldron" -> {
                // 3D Steaming Obsidian Cauldron + glowing catalytic brew ring
                fistBox(g, floor.add(0, 0.48, 0), new Vec3(0, 0, 1), new Vec3(1, 0, 0), UP,
                        0.55, 0.55, 0.48, 0x1A1822, 0x332C42, 0x8F5CE6, a * 0.96);
                g.ring(floor.add(0, 0.98, 0), UP, 0.52, 0.09, tint(0xA6FF7A, a * 0.92), 18);
                shockRing(g, floor, radius, 0.10, 0xD6A6FF, 0x7E42E0, a * 0.74, 36);
                steamCloud(g, floor.add(0, 0.9, 0), 1.4, (age * 0.05) % 1.0, age, a * 0.52);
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
                silkStrand3D(g, at, end, 0.14, 0.06, 0.05, age, 0xD8F2A8, 0xFFFFFF, a * 0.95, 14);
                crystal(g, end, 0.2, 0.2, 0xD8F596, a, 2);
                return true;
            }
            case "visual:v23_jockey_perch" -> {
                shockRing(g, floor, 1.35, 0.06, 0xE6FFAC, 0x9AC44E, a * 0.78, 24);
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
                energyLane(g, floor, fwd, side, len, 2.25, 0.05, 0x2E3B1C, 0xA8CE5A, 0xEFFFBA, a * 0.56);
                for (int i = 0; i < 3; i++) {
                    orbWeaverWeb3D(g, floor.add(fwd.scale(len * (0.2 + i * 0.3))), 2.1, 8, 2, 1.0, age, 0xBEDE74, 0xF5FFD0, false, a * 0.52);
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
                for (int i = 0; i < 5; i++) {
                    Vec3 p = at.lerp(end, i / 4.0).add(0, -0.45, 0);
                    stoneSlab(g, p, side, fwd, 0.88, 1.75 + (i == 2 ? 0.4 : 0), 0.15, 0x525C64, 0xB8CDD8, a * 0.92);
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
                // Braum Obsidian Tower Door with golden iron ribs!
                double halfW = Math.clamp(data.horizontalDistance() * 0.5, 1.4, 2.5);
                Vec3 center = at.add(fwd.scale(1.1));
                for (int i = -1; i <= 1; i++) {
                    stoneSlab(g, center.add(side.scale(i * halfW * 0.62)).add(0, -0.95, 0),
                            fwd, side, halfW * 0.64, 2.35, 0.0, 0x262C38, 0xF2B84B, a * 0.86);
                }
                Vec3 l0 = center.add(side.scale(-halfW)).add(0, -0.9, 0), r0 = center.add(side.scale(halfW)).add(0, -0.9, 0);
                g.line(l0, r0, 0.08, tint(0xFFCF68, a));
                g.line(l0.add(0, 2.3, 0), r0.add(0, 2.3, 0), 0.09, tint(0xFFCF68, a));
                g.line(l0, l0.add(0, 2.3, 0), 0.07, tint(0xFFE6A6, a));
                g.line(r0, r0.add(0, 2.3, 0), 0.07, tint(0xFFE6A6, a));
                return true;
            }
            case "visual:v23_giant_block" -> {
                shockRing(g, at, radius * u, 0.16, 0xFFF2B2, 0xE8A838, a, 24);
                return true;
            }
            case "visual:v23_giant_clap" -> {
                Vec3 mid = at.lerp(end, 0.5);
                Vec3 clapDir = flatDir(end.subtract(at));
                Vec3 perp = rightOf(clapDir);
                golemClampHands(g, mid, perp, clapDir, t * 14.0, a);
                shockRing(g, mid.add(0, 0.1, 0), 2.8 * u, 0.16, 0xE4F0F6, 0x7A8E9A, a, 28);
                return true;
            }

            // ==================== BREEZE ====================
            case "visual:v23_breeze_windwall" -> {
                // Yasuo swirling cyan vortex windwall with layered translucent gale sheets & spinning eddies
                double halfW = Math.clamp(data.horizontalDistance() * 0.5, 1.3, 2.4);
                Vec3 a1 = at.add(side.scale(-halfW)).add(0, -0.9, 0);
                Vec3 b1 = at.add(side.scale(halfW)).add(0, -0.9, 0);
                Vec3 c1 = b1.add(0, 2.5, 0), d1 = a1.add(0, 2.5, 0);
                g.surface(a1, b1, c1, d1, tint(0x7AEBFF, a * 0.36), 2);
                g.surface(a1.add(fwd.scale(0.18)), b1.add(fwd.scale(0.18)), c1.add(fwd.scale(0.18)), d1.add(fwd.scale(0.18)),
                        tint(0xD4FFFF, a * 0.24), 2);
                for (int band = 0; band < 5; band++) {
                    double h = 0.22 + band * 0.50 + 0.14 * Math.sin(age * 0.35 + band);
                    Vec3 p0 = a1.add(0, h, 0), p1 = b1.add(0, h + 0.14 * Math.cos(age * 0.3 + band), 0);
                    g.line(p0, p1, 0.075, tint(band % 2 == 0 ? 0xE6FFFF : 0x6EE0FF, a * 0.92));
                }
                for (int eddy = -1; eddy <= 1; eddy++) {
                    Vec3 ePos = at.add(side.scale(eddy * halfW * 0.58)).add(0, 0.35 + 0.22 * Math.sin(age * 0.4 + eddy), 0);
                    g.ring(ePos, fwd, 0.48, 0.045, tint(0xD8FFFF, a * 0.78), 14);
                }
                g.line(a1, d1, 0.06, tint(0xE8FFFF, a));
                g.line(b1, c1, 0.06, tint(0xE8FFFF, a));
                g.line(a1, b1, 0.07, tint(0x9EF2FF, a * 0.85));
                return true;
            }
            case "visual:v23_breeze_charge", "visual:v23_breeze_absorb" -> {
                shockRing(g, floor, radius * u, 0.14, 0xECFFFF, 0x7AE8FF, a, 28);
                steamCloud(g, floor, radius * 0.85, u, age, a * 0.72);
                return true;
            }
            case "visual:v23_breeze_windbeam", "visual:v23_breeze_air_dive", "visual:v23_breeze_dash", "visual:v23_breeze_corridor" -> {
                double len = Math.clamp(data.horizontalDistance(), 2.0, 16.0);
                boolean wide = id.endsWith("corridor") || id.endsWith("windbeam");
                energyLane(g, at.add(0, -0.5, 0), fwd, side, len, wide ? 1.45 : 0.65, 0.35,
                        0x3A8AB0, 0x82ECFF, 0xF0FFFF, a * (wide ? 0.72 : 0.9));
                g.line(at, end, wide ? 0.16 : 0.09, tint(0xDCFFFF, a));
                return true;
            }

            // ==================== ELDER GUARDIAN ====================
            case "visual:v23_elder_bullet_time" -> {
                // Ribbed geodesic Bullet-Time deep-sea stasis dome!
                shockRing(g, floor, radius, 0.11, 0xC6FFF8, 0x3BB2BE, a * 0.82, 40);
                g.ring(floor.add(0, 0.06, 0), UP, radius * 0.55, 0.045, tint(0x9CFFF0, a * 0.62), 28);
                // Geodesic meridian ribs arching smoothly over the dome
                for (int rib = 0; rib < 6; rib++) {
                    double ang = rib * Math.PI / 6 + age * 0.02;
                    Vec3 axis = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    Vec3 prev = null;
                    for (int s = 0; s <= 10; s++) {
                        double th = Math.PI * s / 10.0;
                        Vec3 p = floor.add(axis.scale(Math.cos(th) * radius)).add(0, Math.sin(th) * radius * 0.62, 0);
                        if (prev != null) g.line(prev, p, 0.045, tint(0x7CE8E6, a * 0.54));
                        prev = p;
                    }
                }
                // Slow-ticking clock hand inside stasis dome
                double handAng = age * 0.04;
                g.line(floor.add(0, 0.1, 0), floor.add(Math.cos(handAng) * radius * 0.78, 0.1, Math.sin(handAng) * radius * 0.78),
                        0.065, tint(0xE8FFFF, a * 0.82));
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
            case "visual:v23_horse_saddle" -> {
                Vec3 lantern = floor.add(0, 0.85 + 0.14 * Math.sin(age * 0.24), 0);
                crystal(g, lantern, 0.28, 0.42, 0x62FFE0, a * 0.95, 2);
                g.ring(floor, UP, radius, 0.055, tint(0x5CE0C4, a * 0.82), 32);
                g.line(lantern, lantern.add(0, 1.8, 0), 0.05, tint(0xB8FFF2, a * 0.65));
                return true;
            }
            case "visual:v23_horse_saddle_pull" -> {
                metalChain3D(g, at, end, 0.45, 0.14, 0x14453E, 0x4ADBC4, 0xCCFFF6, a);
                return true;
            }
            case "visual:v23_horse_highway" -> {
                double len = Math.clamp(data.horizontalDistance(), 4.0, 28.0);
                energyLane(g, floor, fwd, side, len, 1.75, 0.06, 0x123D3A, 0x42D4BA, 0xC8FFF4, a * 0.76);
                for (int i = 1; i <= 5; i++) {
                    Vec3 p = floor.add(fwd.scale(len * ((i / 6.0 + age * 0.025) % 1.0))).add(0, 0.12, 0);
                    shockArc(g, p, fwd, side, 1.45, 0.75, 0.14, 0xD4FFF8, 0x3BC8B0, a * 0.72, 12);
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
            case "visual:v23_vindicator_guillotine" -> {
                executionBlade(g, floor, fwd, side, u, age, a);
                shockRing(g, floor, radius * u, 0.18, 0xFFD4B8, 0xD9242E, a, 30);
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
            case "visual:v23_nautilus_hook" -> {
                Vec3 tip = at.lerp(end, unit(t * 1.75));
                metalChain3D(g, at, tip, 0.52, 0.10, 0x1A343B, 0x4B9DA8, 0xC6FFF8, a);
                fistBox(g, tip, fwd, side, UP, 0.32, 0.42, 0.22, 0x1E343A, 0x4A98A0, 0x9EFFF5, a);
                return true;
            }
            case "visual:v23_nautilus_roll" -> {
                oceanWaveCrest(g, floor, fwd, side, age, 1.35, true, 0x123842, 0x3CC4CA, 0xD8FFFF, a * 0.9);
                shockRing(g, floor, 1.45, 0.12, 0xC6FFFA, 0x32A8B5, a * 0.85, 24);
                return true;
            }
            case "visual:v23_nautilus_geyser" -> {
                pillar(g, floor, radius * 0.38, 3.6 * (1 - 0.35 * t), 0x10384A, 0x3AC8D8, 0xE2FFFF, a);
                shockRing(g, floor, radius * u, 0.16, 0xDCFFFF, 0x32B8C8, a, 30);
                return true;
            }
            case "visual:v23_brute_shatter" -> {
                spear(g, at, end, 1.4, 0x5A2414, 0xF08B2E, 0xFFE28A, 0xFFFFFF, a);
                shockRing(g, end, 1.8 * u, 0.14, 0xFFF2B2, 0xE86C28, a, 22);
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
