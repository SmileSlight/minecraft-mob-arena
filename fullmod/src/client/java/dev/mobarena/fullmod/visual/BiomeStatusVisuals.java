package dev.mobarena.fullmod.visual;

import net.minecraft.world.phys.Vec3;
import dev.mobarena.fullmod.visual.ExpansionVisualsA.Shot;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/** Recipient-local effects. Liveness, visibility and colour-independent alpha come from the status lease. */
final class BiomeStatusVisuals {
    private BiomeStatusVisuals() {}

    /** Authorized source stacks only. A poison stack from another archer must not promise a root. */
    static void hunterMark(GpuSkillFx.Geometry g, Vec3 feet, double height, boolean frost, int stacks, double age) {
        if (stacks <= 0 || g.quads.size() >= g.limit) return;
        Vec3 center = feet.add(0, height + .32 + Math.sin(age * .24) * .07, 0);
        Vec3 face = flatDir(g.eye.subtract(center)), across = rightOf(face);
        int count = Math.min(stacks, 4);
        if (!frost && count == 4) {
            // A dark stem and pale gills make the ripe mushroom readable from overhead.
            Vec3 cap = center.add(0, .24, 0);
            fistBox(g, center, face, across, UP, .09, .09, .16, 0x33564A, 0x9BC75B, 0xEFFFC4, 1);
            for (int i = 0; i < 8; ++i) {
                Vec3 a = center.add(sweep(face, across, i * Math.TAU / 8).scale(.36));
                Vec3 b = center.add(sweep(face, across, (i + 1) * Math.TAU / 8).scale(.36));
                g.surface(cap, a, b, cap, tint(i % 2 == 0 ? 0x729C29 : 0x8CC53E, .98), 0);
                g.line(a, b, .026, tint(0xD4FFA1, 1));
                if (i % 2 == 0) crystal(g, a.lerp(cap, .48), .044, .047, 0xE3FF98, 1, 2);
            }
            return;
        }
        for (int i = 0; i < count; ++i) {
            Vec3 p = center.add(across.scale(.19 * (i - (count - 1) * .5)));
            crystal(g, p, .073, frost ? .18 : .093, frost ? 0x82D8FA : 0x98D144, .95, 0);
            g.line(p.add(0, -.06, 0), p.add(0, .055, 0), .022, tint(frost ? 0xDAFDFF : 0xEAFFB4, .94));
        }
    }

    static boolean handles(String key) {
        return switch (key) {
            case "undying_totem_v18", "void_phase_v18", "creaking_heartwood_v18",
                 "famine_regen_v18", "creeper_aftershock_v18", "caravan_escort_v18", "duelist_focus_v18",
                 "evoker_undying_totem_v19", "evoker_totem_grace_v19", "magma_split_stasis_v19",
                 "iron_golem_bond_v19", "camel_caravan_shelter_v19", "endermite_gnaw_armor_v19",
                 "zombie_plague_v19", "wither_skeleton_duel_v19", "breeze_wind_curtain_v19",
                 "witch_brew_acid_v19", "witch_brew_frost_v19", "witch_brew_nectar_v19",
                 "piglin_coin_shred_v19" -> true;
            default -> false;
        };
    }

    static void draw(GpuSkillFx.Geometry g, String key, Vec3 feet, Vec3 look, double height,
                     double age, double alpha) {
        if (alpha <= .01 || g.quads.size() >= g.limit) return;
        Vec3 forward = flatDir(look), side = rightOf(forward);
        double t = age * .24, pulse = .5 + .5 * Math.sin(t);
        switch (key) {
            case "undying_totem_v18", "evoker_undying_totem_v19", "evoker_totem_grace_v19" -> {
                // A gilded, winged charm faces the viewer. It follows the protected ally, not the remote strike.
                Vec3 center = feet.add(0, height + .47 + .085 * pulse, 0);
                Vec3 face = flatDir(g.eye.subtract(center)), across = rightOf(face);
                Vec3 up = across.cross(g.eye.subtract(center).normalize()).normalize().scale(-1);
                if (up.lengthSqr() < 1e-5) up = UP;
                Vec3 normal = across.cross(up);
                Vec3 crown = center.add(up.scale(.18));
                if (key.equals("evoker_totem_grace_v19")) {
                    for (int i = 0; i < 5; ++i) {
                        Vec3 ray = sweep(forward, side, i * Math.TAU / 5 + age * .09);
                        Vec3 foot = feet.add(ray.scale(.77)).add(0, .09, 0);
                        Vec3 tip = foot.add(0, .54 + .42 * pulse, 0);
                        g.line(foot, tip, .034, tint(0xFFF18F, alpha));
                        crystal(g, tip, .07, .12, 0x8EFFAD, alpha, 2);
                    }
                }
                fistBox(g, crown, normal, across, up, .09, .155, .112, 0x8D4D17, 0xF4B344, 0xFFF8B4, alpha);
                crystal(g, center, .138, .226, 0xFFCE57, alpha, 0);
                for (int sign = -1; sign <= 1; sign += 2) {
                    Vec3 eye = crown.add(across.scale(sign * .073)).add(normal.scale(.106));
                    crystal(g, eye, .042, .047, 0x55FF9C, alpha, 2);
                    for (int i = 0; i < 3; ++i) {
                        Vec3 joint = center.add(up.scale(.05 - i * .07)).add(across.scale(.092 * sign));
                        Vec3 tip = joint.add(across.scale(sign * (.42 - .085 * i)))
                                .add(up.scale(.08 + .12 * pulse - .065 * i));
                        Vec3 bend = joint.lerp(tip, .56);
                        g.surfaceGradient(joint, bend.add(up.scale(.042)), tip, bend.subtract(up.scale(.052)),
                                tint(0xBC7827, alpha), tint(0xFFEEAC, alpha), tint(0xFFFFED, alpha), tint(0xD78F32, alpha), 0);
                        g.line(joint, tip, .017, tint(0xFFF6AF, alpha));
                    }
                }
            }
            case "magma_split_stasis_v19" -> {
                Vec3 core = feet.add(0, .52, 0);
                crystal(g, core, .29, .37 + .06 * pulse, 0xFF872E, alpha, 2);
                for (int i = 0; i < 6; i++) {
                    Vec3 ray = sweep(forward, side, i * Math.TAU / 6);
                    Vec3 shell = core.add(ray.scale(.51 + .05 * pulse)).add(0, -.13, 0);
                    fistBox(g, shell, ray, rightOf(ray), UP, .105, .23, .24 + .094 * (i % 2),
                            0x2D1A1E, 0x57272A, 0xFC712D, alpha);
                    Vec3 glint = shell.add(ray.scale(.115));
                    g.line(glint.add(0, -.21, 0), glint.add(0, .19, 0), .022, tint(0xFFE355, alpha * (.46 + .53 * pulse)));
                }
            }
            case "iron_golem_bond_v19", "piglin_coin_shred_v19", "endermite_gnaw_armor_v19" -> {
                // A matched badge on the two protected actors avoids guessing a partner through fog.
                boolean guard = key.equals("iron_golem_bond_v19"), gold = key.equals("piglin_coin_shred_v19");
                int color = guard ? 0xD4E1E7 : gold ? 0xFFCD49 : 0xB586FF;
                int edge = guard ? 0x88F1CB : gold ? 0xFF932F : 0xCF60F0;
                Vec3 face = flatDir(g.eye.subtract(feet)), axis = rightOf(face);
                Vec3 p = feet.add(face.scale(.54)).add(0, .55 * height, 0);
                if (gold) goldCoin(g, p, .18, age * .16, alpha);
                if (guard) crystal(g, p, .12, .19, 0x98FFA4, alpha, 2);
                for (int sign = -1; sign <= 1; sign += 2) {
                    Vec3 seam = p.add(axis.scale(sign * (guard ? .012 : .09 + .04 * pulse)));
                    Vec3 crown = seam.add(0, .3, 0), tip = seam.add(0, -.27, 0);
                    Vec3 top = seam.add(axis.scale(.23 * sign)).add(0, .2, 0);
                    Vec3 bottom = top.add(0, -.29, 0);
                    g.surfaceGradient(crown, top, bottom, tip, tint(color, alpha), tint(color, .76 * alpha),
                            tint(0x423C49, alpha), tint(edge, alpha), 0);
                    g.line(top, crown, .019, tint(0xFFF5DA, alpha));
                    g.line(bottom, tip, .028, tint(edge, alpha));
                    if (!guard) g.line(crown, tip, .023, tint(edge, alpha));
                    if (!guard && !gold) {
                        Vec3 jaw = bottom.add(axis.scale(sign * .18)).add(0, -.14, 0);
                        g.line(top, jaw, .044, tint(0x472076, alpha));
                        g.line(jaw, tip, .029, tint(0xDE95FF, alpha));
                    }
                }
            }
            case "camel_caravan_shelter_v19" -> {
                Vec3 ridge = feet.add(0, height + .26 + .046 * pulse, 0);
                for (int sign = -1; sign <= 1; sign += 2) {
                    Vec3 lip = ridge.add(side.scale(sign * .76)).add(0, -.36, 0);
                    for (int i = 0; i < 5; i++) {
                        Vec3 start = forward.scale(.28 * i - .7), end = forward.scale(.28 * (i + 1) - .7);
                        g.surface(ridge.add(start), ridge.add(end), lip.add(end), lip.add(start),
                                tint(i % 2 == 0 ? 0xC97933 : 0xFFF0BD, alpha * .68), 0);
                        g.line(lip.add(start), lip.add(end), .035, tint(0xFEDD6A, alpha));
                        if (i % 2 == 0) {
                            Vec3 bell = lip.add(start).add(forward.scale(.14));
                            g.line(bell, bell.add(0, -.21, 0), .02, tint(0x78421F, alpha));
                            crystal(g, bell.add(0, -.25, 0), .063, .081, 0xFFD96F, alpha, 0);
                        }
                    }
                }
            }
            case "zombie_plague_v19" -> {
                for (int i = 0; i < 7; i++) {
                    double k = (age * .053 + .31 * i) % 1;
                    Vec3 d = sweep(forward, side, i * Math.TAU / 7 + k);
                    Vec3 p = feet.add(d.scale(.61 + k * .17)).add(0, .1 + k * height * .78, 0);
                    double a = alpha * Math.sin(k * Math.PI);
                    crystal(g, p, .084, .112, i % 2 == 0 ? 0x7DBC41 : 0x607839, a, 0);
                    g.line(p, p.add(0, -.27, 0), .032, tint(0xA9D35C, a * .77));
                }
            }
            case "wither_skeleton_duel_v19" -> {
                for (int sign = -1; sign <= 1; sign += 2) {
                    Vec3 wrist = feet.add(side.scale(.59 * sign)).add(0, .65 + .085 * pulse, 0);
                    Vec3 end = wrist.subtract(forward.scale(.72)).add(0, .28, 0);
                    chainLinkLine(g, wrist, end, 4, .046, 0x1A0E0E, 0xFF4500, alpha);
                    crystal(g, wrist, .09, .15, 0xFF7B00, alpha, 2);
                }
            }
            case "breeze_wind_curtain_v19" -> {
                // Sparse rotating wind sheets mark the actual interception perimeter without obscuring actors.
                Vec3 front = new Vec3(0, 0, 1), across = rightOf(front);
                for (int i = 0; i < 4; ++i) {
                    double start = age * .16 + i * Math.PI * .5;
                    Vec3 last = null;
                    for (int j = 0; j <= 9; ++j) {
                        double k = j / 9d;
                        Vec3 ray = sweep(front, across, start + k * 1.45);
                        Vec3 node = feet.add(ray.scale(2.8)).add(0, .12 + .53 * k + .69 * (i % 2), 0);
                        if (last != null) {
                            Vec3 rise = UP.scale(.45 * (1.05 - k));
                            g.surfaceGradient(last, node, node.add(rise), last.add(rise), tint(0x57CAD8, alpha * .36),
                                    tint(0xA7FFF6, alpha * .39), tint(0x8BEDFF, 0), tint(0x8BEDFF, 0), 2);
                            g.line(last, node, .025, tint(0xC2FFFB, alpha * k));
                        }
                        last = node;
                    }
                }
            }
            case "witch_brew_acid_v19", "witch_brew_frost_v19", "witch_brew_nectar_v19" -> {
                int liquid = key.equals("witch_brew_acid_v19") ? 0x92DB62
                        : key.equals("witch_brew_frost_v19") ? 0x6BCBFF : 0xFF85B7;
                Vec3 vial = feet.add(side.scale(.73)).add(0, height * .67 + .075 * pulse, 0);
                Hexwork.bottle(new Shot(g, feet, forward, age, 0, alpha, 1), vial, .56, .13 * Math.cos(t), liquid);
            }
            case "creaking_heartwood_v18" -> {
                for (int i = 0; i < 6; ++i) {
                    Vec3 ray = sweep(forward, side, i * Math.TAU / 6);
                    Vec3 bark = feet.add(ray.scale(.71 + pulse * .04)).add(0, .73 + .14 * (i % 2), 0);
                    fistBox(g, bark, ray, rightOf(ray), UP, .078, .145, .33, 0x402E24, 0x86523A, 0xC19763, alpha);
                    Vec3 seam = bark.add(ray.scale(.09));
                    g.line(seam.add(0, -.26, 0), seam.add(0, .14 + pulse * .12, 0), .04,
                            tint(0xFF963B, alpha * (.58 + .41 * pulse)));
                }
            }
            case "famine_regen_v18" -> {
                for (int i = 0; i < 6; ++i) {
                    double k = (age * .075 + i * .37) % 1;
                    Vec3 spark = feet.add(sweep(forward, side, t + i * Math.TAU / 6).scale(.71 - .32 * k))
                            .add(0, .08 + k, 0);
                    crystal(g, spark, .054, .088, i % 2 == 0 ? 0xF8CB71 : 0xBCFF90, Math.sin(k * Math.PI) * alpha, 2);
                }
            }
            case "duelist_focus_v18" -> {
                // Four inward-pointing charred-lava facets frame the vulnerable unit without covering its face.
                for (int i = 0; i < 4; ++i) {
                    Vec3 d = sweep(forward, side, i * Math.PI / 2 + Math.PI / 4);
                    Vec3 base = feet.add(d.scale(.88 + .08 * pulse)).add(0, .13, 0);
                    Vec3 arm = rightOf(d).scale(.145), apex = base.subtract(d.scale(.32));
                    g.surface(base.add(arm), base, base.subtract(arm), apex, tint(0x5C1108, alpha), 0);
                    g.line(base.add(arm), apex, .032, tint(0xFF4500, alpha));
                    g.line(base.subtract(arm), apex, .032, tint(0xFF7B00, alpha));
                }
            }
            case "caravan_escort_v18", "void_phase_v18", "creeper_aftershock_v18" -> {
                boolean caravan = key.equals("caravan_escort_v18"), heat = key.equals("creeper_aftershock_v18");
                int body = caravan ? 0xC78533 : heat ? 0x658734 : 0x7752D8;
                int rim = caravan ? 0xFFE7A6 : heat ? 0xC6F67D : 0xE5ACFF;
                for (int sign = -1; sign <= 1; sign += 2) {
                    Vec3 offset = side.scale(sign * .58);
                    for (int i = 0; i < 3; ++i) {
                        double k = (age * .1 + i / 3d) % 1;
                        Vec3 joint = feet.add(offset).add(0, .11 + .22 * i, 0);
                        Vec3 tip = joint.subtract(forward.scale(.35 + .68 * k)).add(0, heat ? .58 * k : 0, 0);
                        g.line(joint, tip, .067, tint(body, alpha * (1 - k)));
                        g.line(joint, tip, .025, tint(rim, alpha * (1 - k)));
                        if (caravan && i == 1) crystal(g, joint, .105, .137, rim, alpha, 0);
                        if (heat) crystal(g, tip, .047, .052, 0xFF9139, alpha * (1 - k), 2);
                    }
                }
            }
        }
    }
}
