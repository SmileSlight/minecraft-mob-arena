package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.visual.ExpansionVisualsA.Shot;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/**
 * Bespoke multi-layer GPU VFX renderer for all Engine V2 (0.24.0 A+ 52-hero refactor) visual events.
 * Module 1 & 2 heroes live here; Module 3 & 4 heroes delegate to {@link EngineV2SignaturesB}.
 */
final class EngineV2Signatures {
    private EngineV2Signatures() {}

    static boolean handles(String id) {
        return id != null && id.startsWith("visual:v23_");
    }

    static boolean beam(String id) {
        return switch (id) {
            case "visual:v23_shulker_move", "visual:v23_shulker_bolt", "visual:v23_shulker_tp",
                 "visual:v23_guardian_laser", "visual:v23_guardian_refract", "visual:v23_guardian_slice_warn",
                 "visual:v23_guardian_slice", "visual:v23_guardian_fusion",
                 "visual:v23_blaze_salvo", "visual:v23_blaze_wire", "visual:v23_blaze_siphon", "visual:v23_blaze_carpet",
                 "visual:v23_creaking_roots", "visual:v23_creaking_trail",
                 "visual:v23_wither_blue_skull", "visual:v23_wither_side_skull",
                 "visual:v23_ghast_fireball", "visual:v23_ghast_double_volley",
                 "visual:v23_silverfish_bolt", "visual:v23_silverfish_fault",
                 "visual:v23_vex_infest_exit", "visual:v23_phantom_raid", "visual:v23_warden_sonic",
                 "visual:v23_evoker_charge", "visual:v23_evoker_jaw_warn", "visual:v23_evoker_jaw", "visual:v23_evoker_slash",
                 "visual:v23_cave_fang", "visual:v23_cave_tripwire",
                 "visual:v23_drowned_stab", "visual:v23_drowned_harpoon", "visual:v23_drowned_phantom_return",
                 "visual:v23_husk_pool", "visual:v23_husk_siphon",
                 "visual:v23_bee_sting", "visual:v23_bee_bind", "visual:v23_bee_berserk_cloud",
                 "visual:v23_jockey_web_line", "visual:v23_jockey_net", "visual:v23_jockey_pounce",
                 "visual:v23_jockey_hunt_field", "visual:v23_jockey_arrow",
                 "visual:v23_giant_ridge", "visual:v23_giant_shatter", "visual:v23_giant_clap",
                 "visual:v23_breeze_windbeam", "visual:v23_breeze_air_dive", "visual:v23_breeze_dash", "visual:v23_breeze_corridor",
                 "visual:v23_villager_tether", "visual:v23_horse_highway", "visual:v23_horse_saddle_pull",
                 "visual:v23_mutant_throw", "visual:v23_zoglin_roar", "visual:v23_nautilus_hook",
                 "visual:v23_brute_shatter" -> true;
            default -> false;
        };
    }

    static boolean persistent(String id) {
        return switch (id) {
            case "visual:v23_shulker_core", "visual:v23_guardian_prism", "visual:v23_blaze_overheat",
                 "visual:v23_blaze_orbit_expand", "visual:v23_blaze_wire", "visual:v23_blaze_carpet",
                 "visual:v23_creaking_heart", "visual:v23_wither_eclipse",
                 "visual:v23_ghast_bell", "visual:v23_ghast_ritual_stance", "visual:v23_ghast_mortar_warn",
                 "visual:v23_evoker_soldier", "visual:v23_zombie_grave", "visual:v23_cave_tripwire",
                 "visual:v23_drowned_phantom", "visual:v23_husk_quicksand", "visual:v23_husk_sandstorm",
                 "visual:v23_bee_flower", "visual:v23_bee_hive",
                 "visual:v23_witch_puddle_toxic", "visual:v23_witch_puddle_frost", "visual:v23_witch_puddle_nectar",
                 "visual:v23_witch_cauldron", "visual:v23_giant_door", "visual:v23_giant_ridge",
                 "visual:v23_breeze_windwall", "visual:v23_breeze_corridor",
                 "visual:v23_elder_bullet_time", "visual:v23_golem_anti_dash", "visual:v23_golem_drop_warn",
                 "visual:v23_horse_saddle", "visual:v23_horse_highway", "visual:v23_jockey_hunt_field",
                 "visual:v23_rider_lightning_ring" -> true;
            default -> false;
        };
    }

    static boolean followsActor(String id) {
        return switch (id) {
            case "visual:v23_shulker_box", "visual:v23_blaze_overheat", "visual:v23_blaze_orbit_expand",
                 "visual:v23_wither_eclipse",
                 "visual:v23_vex_phase", "visual:v23_vex_perch", "visual:v23_vex_infest",
                 "visual:v23_drowned_swim", "visual:v23_jockey_perch", "visual:v23_golem_anti_dash",
                 "visual:v23_villager_bailout", "visual:v23_villager_bailout_burn", "visual:v23_mutant_revenge",
                 "visual:v23_rider_lightning_ring", "visual:v23_nautilus_roll", "visual:v23_brute_ragnarok" -> true;
            default -> false;
        };
    }

    static ParticleOptions particleType(String id) {
        if (id.contains("blaze") || id.contains("ghast") || id.contains("zoglin")) return ParticleTypes.SMALL_FLAME;
        if (id.contains("shulker") || id.contains("vex") || id.contains("wither")) return ParticleTypes.REVERSE_PORTAL;
        if (id.contains("guardian") || id.contains("elder") || id.contains("drowned") || id.contains("nautilus") || id.contains("warden"))
            return ParticleTypes.GLOW;
        if (id.contains("breeze") || id.contains("phantom")) return ParticleTypes.CLOUD;
        if (id.contains("witch") || id.contains("cave") || id.contains("zombie")) return ParticleTypes.SPORE_BLOSSOM_AIR;
        if (id.contains("bee") || id.contains("villager") || id.contains("golem")) return ParticleTypes.HAPPY_VILLAGER;
        return ParticleTypes.ELECTRIC_SPARK;
    }

    private static int primaryColor(String id) {
        if (id.contains("shulker")) return 0xB86BFF;
        if (id.contains("guardian") || id.contains("elder")) return 0x4BE3D6;
        if (id.contains("blaze")) return 0xFF7B29;
        if (id.contains("creaking")) return 0xF08C3A;
        if (id.contains("wither")) return 0x7A57B8;
        if (id.contains("ghast")) return 0xFF5D47;
        if (id.contains("silverfish") || id.contains("giant")) return 0x9EB4BD;
        if (id.contains("vex")) return 0x5CC5FF;
        if (id.contains("phantom")) return 0x4E64C7;
        if (id.contains("warden")) return 0x2AD6CC;
        if (id.contains("evoker")) return 0x7CD5FF;
        if (id.contains("zombie_horse") || id.contains("horse")) return 0x5CE0C4;
        if (id.contains("zombie_villager") || id.contains("villager")) return 0x4AE07C;
        if (id.contains("zombie") || id.contains("cave")) return 0x6FD65A;
        if (id.contains("drowned") || id.contains("nautilus")) return 0x4DC8C2;
        if (id.contains("husk") || id.contains("camel")) return 0xE6B95C;
        if (id.contains("bee")) return 0xFFD24A;
        if (id.contains("witch_puddle_frost") || id.contains("shatter")) return 0x6BCBFF;
        if (id.contains("witch_puddle_nectar") || id.contains("balm")) return 0xFF7BA9;
        if (id.contains("witch")) return 0x64E35B;
        if (id.contains("jockey")) return 0xC9E874;
        if (id.contains("breeze")) return 0x98F2FF;
        if (id.contains("golem") || id.contains("brute")) return 0xFFB84D;
        if (id.contains("vindicator") || id.contains("zoglin") || id.contains("rabbit") || id.contains("mutant"))
            return 0xEE4A4A;
        if (id.contains("rider")) return 0x8CE8FF;
        return 0x8DE8D0;
    }

    private static int lightColor(int body) {
        int r = Math.min(255, ((body >> 16) & 0xFF) + 70);
        int g = Math.min(255, ((body >> 8) & 0xFF) + 70);
        int b = Math.min(255, (body & 0xFF) + 70);
        return (r << 16) | (g << 8) | b;
    }

    static void draw(GpuSkillFx.Geometry g, String id, Vec3 at, Vec3 data, double age, double t, double a) {
        if (EngineV2SignaturesB.draw(g, id, at, data, age, t, a)) return;
        double u = easeOut(t);
        double radius = Math.clamp(data.x > 0.05 ? data.x : 1.8, 0.5, 12.0);
        Vec3 floor = at.add(0, 0.08, 0);
        Vec3 end = at.add(data);
        Vec3 fwd = flatDir(data);
        Vec3 side = rightOf(fwd);

        switch (id) {
            // ==================== SHULKER (ORIANNA BALL COMMANDER) ====================
            case "visual:v23_shulker_core" -> {
                Vec3 core = at.add(0, 0.16 * Math.sin(age * 0.22), 0);
                var shot = new Shot(g, core, new Vec3(0, 0, 1), age, t, a, radius);
                SixHeroSignatures.box(shot, core, 0.36);
                crystal(g, core, 0.22, 0.34, 0xF5D6FF, a, 2);
                g.ring(core, new Vec3(Math.sin(age * 0.16), 0.7, Math.cos(age * 0.16)).normalize(), 0.62, 0.04, tint(0xD492FF, a * 0.88), 22);
                g.ring(floor, UP, radius, 0.042, tint(0xB86BFF, a * 0.62), 28);
            }
            case "visual:v23_shulker_move", "visual:v23_shulker_bolt" -> {
                boolean bolt = id.endsWith("bolt");
                Vec3 head = at.lerp(end, unit(t * 1.85));
                g.line(at, end, bolt ? 0.07 : 0.11, tint(0x9C4AF2, a * 0.62));
                g.line(at, end, bolt ? 0.025 : 0.042, tint(0xF6DEFF, a));
                crystal(g, head, bolt ? 0.18 : 0.28, bolt ? 0.26 : 0.40, 0xE8B8FF, a, 2);
                if (!bolt) shockRing(g, end, 0.95 * u, 0.07, 0xF2D4FF, 0xA252F0, a * 0.85, 20);
            }
            case "visual:v23_shulker_levitate_warn" -> {
                g.ring(floor, UP, radius, 0.058, tint(0xE8C2FF, a * 0.9), 34);
                g.ring(floor.add(0, 0.06, 0), UP, Math.max(0.2, radius * (1 - t)), 0.06, tint(0xA44DF5, a), 28);
            }
            case "visual:v23_shulker_levitate" -> {
                shockRing(g, floor, radius, 0.12, 0xF4DAFF, 0xA24EF2, a * 0.88, 34);
                for (int i = 0; i < 6; i++) {
                    double ang = i * Math.TAU / 6 + age * 0.14;
                    double k = (t * 1.4 + i * 0.18) % 1.0;
                    Vec3 p = floor.add(Math.cos(ang) * radius * 0.68, k * 2.6, Math.sin(ang) * radius * 0.68);
                    g.line(p.add(0, -0.45, 0), p, 0.06, tint(0xE2B8FF, a * Math.sin(k * Math.PI)));
                    crystal(g, p, 0.11, 0.18, 0xF6E4FF, a * Math.sin(k * Math.PI), 2);
                }
            }
            case "visual:v23_shulker_box" -> {
                Vec3 center = at.add(0, 0.2, 0);
                var shot = new Shot(g, center, new Vec3(0, 0, 1), age, t, a, 1.2);
                SixHeroSignatures.box(shot, center, 0.72);
                g.ring(floor, UP, 1.15, 0.05, tint(0xE0B0FF, a * 0.85), 24);
            }
            case "visual:v23_shulker_tp" -> {
                voidGate(g, at, side, 1.3, 2.2, 0x3D1C66, 0xB86BFF, 0xF4DEFF, a);
                voidGate(g, end, side, 1.3, 2.2, 0x3D1C66, 0xB86BFF, 0xF4DEFF, a);
                g.line(at.add(0, 1.0, 0), end.add(0, 1.0, 0), 0.12, tint(0xE8C4FF, a));
            }
            case "visual:v23_shulker_singularity_warn" -> {
                shockRing(g, floor, radius, 0.075, 0xF2D4FF, 0x8F3CE6, a * 0.9, 38);
                shockRing(g, floor.add(0, 0.08, 0), Math.max(0.25, radius * (1 - t)), 0.11, 0xFFFFFF, 0xB86BFF, a, 32);
                crystal(g, floor.add(0, 0.8, 0), 0.3 + 0.25 * t, 0.45 + 0.3 * t, 0xD898FF, a, 2);
            }
            case "visual:v23_shulker_singularity" -> {
                double impl = 1.0 - 0.75 * ease(unit(t * 1.4));
                shockRing(g, floor, radius * impl, 0.22, 0xFFFFFF, 0x9B3EF0, a, 36);
                for (int arm = 0; arm < 6; arm++) {
                    double ang = arm * Math.TAU / 6 + age * 0.28;
                    Vec3 outer = floor.add(Math.cos(ang) * radius * impl, 0.65, Math.sin(ang) * radius * impl);
                    g.line(outer, floor.add(0, 0.6, 0), 0.09, tint(0xD89CFF, a));
                }
                crystal(g, floor.add(0, 0.75, 0), 0.48 * (1 - 0.5 * t), 0.68 * (1 - 0.5 * t), 0x4B1682, a, 0);
                mirrorShards(g, floor.add(0, 0.75, 0), age, a);
            }

            // ==================== GUARDIAN (PRISM REFRACTOR) ====================
            case "visual:v23_guardian_prism" -> {
                Vec3 core = at.add(0, 0.12 * Math.sin(age * 0.25), 0);
                emeraldSeaGem(g, core, 0.42, 0.78, age, a);
                g.ring(floor, UP, Math.max(1.0, radius), 0.048, tint(0x6CFFF0, a * 0.78), 24);
                for (int i = 0; i < 3; i++) {
                    double ang = age * 0.18 + i * Math.TAU / 3;
                    crystal(g, core.add(Math.cos(ang) * 0.62, 0.08 * Math.sin(age * 0.3 + i), Math.sin(ang) * 0.62),
                            0.10, 0.18, 0xA8FFF6, a * 0.92, 2);
                }
            }
            case "visual:v23_guardian_laser", "visual:v23_guardian_refract", "visual:v23_guardian_fusion" -> {
                boolean fusion = id.endsWith("fusion"), refract = id.endsWith("refract");
                lolPlasmaLaser(g, at, end, fusion ? 0.34 : refract ? 0.16 : 0.13, age,
                        fusion ? 0x2AE0D8 : 0x3AD4E0, fusion ? 0xFFF2AA : 0xB8FFF8, a, fusion);
                if (refract || fusion) crystal(g, end, 0.26, 0.38, 0xECFFFF, a, 2);
            }
            case "visual:v23_guardian_slice_warn", "visual:v23_guardian_slice" -> {
                double len = Math.clamp(data.horizontalDistance(), 2.0, 12.0);
                if (id.endsWith("warn")) {
                    energyLane(g, at.add(0, -0.25, 0), fwd, side, len, 0.38, 0.1, 0x164E54, 0x4EE8DC, 0xDCFFFF, a * 0.78);
                } else {
                    lolPlasmaLaser(g, at, end, 0.26, age, 0x36D8CE, 0xFFF2B0, a, true);
                    for (int i = 0; i < 5; i++) {
                        pillar(g, at.lerp(end, i / 4.0).add(0, -0.35, 0), 0.22, 1.45 * (1 - 0.5 * t), 0x16444C, 0x4CE6DA, 0xE4FFFF, a);
                    }
                }
            }
            case "visual:v23_guardian_brand_pop", "visual:v23_guardian_prism_flash" -> {
                shockRing(g, at, radius * u, 0.16, 0xFFF6C2, 0x4CE8DC, a, 30);
                emeraldSeaGem(g, at, 0.38 * (1 - 0.5 * t), 0.72 * (1 - 0.5 * t), age, a);
            }

            // ==================== BLAZE (12-ROD ORBIT + TRIPWIRE + CARPET) ====================
            case "visual:v23_blaze_orbit_expand", "visual:v23_blaze_overheat" -> {
                boolean over = id.endsWith("overheat");
                int rods = 12;
                double orbitR = over ? 2.4 : radius * 0.82;
                for (int i = 0; i < rods; i++) {
                    double ang = age * (over ? 0.28 : 0.18) + i * Math.TAU / rods;
                    double bob = 0.65 + (i % 3) * 0.36 + 0.15 * Math.sin(age * 0.35 + i);
                    Vec3 p = floor.add(Math.cos(ang) * orbitR, bob, Math.sin(ang) * orbitR);
                    fistBox(g, p, new Vec3(Math.cos(ang), 0, Math.sin(ang)), new Vec3(-Math.sin(ang), 0, Math.cos(ang)), UP,
                            0.085, 0.085, 0.36, 0x6E260A, over ? 0xFF4818 : 0xFF9E22, over ? 0xFFF4B8 : 0xFFE878, a * 0.94);
                }
                shockRing(g, floor, orbitR, over ? 0.15 : 0.08, 0xFFF0A6, over ? 0xFF3E18 : 0xFF8C24, a * 0.78, 36);
            }
            case "visual:v23_blaze_salvo" -> {
                spear(g, at, at.lerp(end, unit(t * 1.9)), 1.35, 0x6E2208, 0xFF7B22, 0xFFD85E, 0xFFFFFF, a);
            }
            case "visual:v23_blaze_wire" -> {
                // Two staked Blaze Rod posts connected by a scorching fire tripwire!
                for (Vec3 post : new Vec3[]{at, end}) {
                    fistBox(g, post, fwd, side, UP, 0.14, 0.14, 0.62, 0x5E1E0A, 0xF07A22, 0xFFE680, a * 0.95);
                    crystal(g, post.add(0, 0.68, 0), 0.14, 0.2, 0xFFF29C, a, 2);
                }
                g.line(at, end, 0.12, tint(0xFF6B1E, a * 0.82));
                g.line(at, end, 0.045, tint(0xFFF4B0, a));
                bolt(g, at, end, 7, 0.12, 0.05, 0xFF9428, 0xFFF8CC, a * 0.85, age * 0.5);
            }
            case "visual:v23_blaze_siphon" -> {
                Vec3 mid = at.lerp(end, 0.5).add(0, 0.65, 0);
                g.line(at, mid, 0.10, tint(0xFF7B24, a * 0.85));
                g.line(mid, end, 0.10, tint(0xFFE87C, a));
                crystal(g, at.lerp(end, u), 0.18, 0.28, 0xFFF09A, a, 2);
            }
            case "visual:v23_blaze_siphon_ring" -> {
                shockRing(g, floor, radius * (1 - 0.72 * u), 0.16, 0xFFF2AA, 0xFF6A1E, a, 36);
            }
            case "visual:v23_blaze_carpet" -> {
                double len = Math.clamp(data.horizontalDistance(), 4.0, 15.0);
                energyLane(g, floor, fwd, side, len, 1.55, 0.08, 0x54180A, 0xF0681C, 0xFFE678, a * 0.82);
                for (int i = 0; i < 3; i++) {
                    Vec3 p = floor.add(fwd.scale(len * (0.18 + i * 0.32)));
                    lavaFountain(g, p, 1.45, 0.5, age + i * 4.0, 0x3D1A14, 0xFF6218, 0xFFE878, a * 0.82);
                }
            }

            // ==================== CREAKING ====================
            case "visual:v23_creaking_heart" -> {
                Vec3 heart = floor.add(0, 0.62, 0);
                fistBox(g, heart, new Vec3(0, 0, 1), new Vec3(1, 0, 0), UP, 0.34, 0.34, 0.44, 0x3A3632, 0x625B54, 0xF29438, a * 0.94);
                double beat = 0.18 + 0.07 * Math.sin(age * 0.42);
                crystal(g, heart, beat, beat * 1.4, 0xFFB84D, a, 2);
                g.ring(floor, UP, 0.95, 0.04, tint(0xF08C3A, a * 0.72), 20);
            }
            case "visual:v23_creaking_trail" -> {
                Vec3 mid = at.lerp(end, 0.5).add(0, 0.55, 0);
                g.line(at, mid, 0.075, tint(0xF08C3A, a * 0.82));
                g.line(mid, end, 0.075, tint(0xFFD688, a));
                crystal(g, at.lerp(end, (age * 0.06) % 1.0), 0.14, 0.22, 0xFFC266, a, 2);
            }
            case "visual:v23_creaking_roots" -> {
                for (int i = 1; i <= 5; i++) {
                    Vec3 p = at.lerp(end, i / 5.0 * u).add(0, -0.35, 0);
                    pillar(g, p, 0.18, 1.15 * (1 - 0.35 * t), 0x2E2A26, 0x8F6842, 0xFFA84C, a);
                }
                g.line(at, end, 0.09, tint(0xF08C3A, a * 0.85));
            }
            case "visual:v23_creaking_nightmare", "visual:v23_creaking_reform" -> {
                shockRing(g, floor, radius * u, 0.18, 0xFFD88A, 0xDF7828, a, 34);
                for (int i = 0; i < 6; i++) {
                    double ang = i * Math.TAU / 6;
                    pillar(g, floor.add(Math.cos(ang) * radius * 0.6, 0, Math.sin(ang) * radius * 0.6),
                            0.22, 1.8 * (1 - 0.4 * t), 0x2B2825, 0x7A5A3A, 0xFFA84C, a * 0.88);
                }
            }

            // ==================== WITHER ====================
            case "visual:v23_wither_blue_skull", "visual:v23_wither_side_skull" -> {
                boolean blue = id.endsWith("blue_skull");
                Vec3 head = at.lerp(end, unit(t * 1.65));
                witherSkull3D(g, head, fwd, blue, age, a);
                g.line(at, head, blue ? 0.12 : 0.07, tint(blue ? 0x5CE0FF : 0x7A57B8, a * 0.72));
            }
            case "visual:v23_wither_blue_boom" -> {
                shockRing(g, at, radius * u, 0.18, 0xC8FFFF, 0x4A98E8, a, 30);
                var shot = new Shot(g, at, new Vec3(0, 0, 1), age, t, a, radius);
                shot.chips(at, 8, radius * 0.9, 0x3A2E54, 0x8CE8FF);
            }
            case "visual:v23_wither_eclipse", "visual:v23_wither_eclipse_pulse", "visual:v23_wither_eclipse_nova" -> {
                witherChoirVortex(g, floor, radius, age, id.endsWith("nova") ? u : 0.85, a);
                if (id.endsWith("nova")) shockRing(g, floor, radius * u, 0.24, 0xE8D2FF, 0x6236B8, a, 40);
            }

            // ==================== GHAST (BELL + XERATH ARTILLERY) ====================
            case "visual:v23_ghast_fireball", "visual:v23_ghast_double_volley" -> {
                boolean dbl = id.endsWith("volley");
                Vec3 head = at.lerp(end, unit(t * 1.65));
                crystal(g, head, dbl ? 0.42 : 0.30, dbl ? 0.42 : 0.30, dbl ? 0xFFF2AA : 0xFF6B42, a, 2);
                g.line(at, head, dbl ? 0.15 : 0.09, tint(0xFF5D47, a * 0.78));
                if (dbl) bolt(g, at, head, 7, 0.18, 0.06, 0xFF8844, 0xFFF6C2, a, age);
            }
            case "visual:v23_ghast_fireball_boom", "visual:v23_ghast_echo", "visual:v23_ghast_mortar_boom" -> {
                shockRing(g, floor, radius * u, 0.22, 0xFFF0B2, 0xF04A30, a, 34);
                lavaFountain(g, floor, radius * 0.72 * u, 0.3, age, 0x4A1E1E, 0xFF5838, 0xFFE898, a * 0.88);
            }
            case "visual:v23_ghast_bell" -> {
                // Hanging 3D Spectral Resonance Bell oscillating above target zone!
                double sway = 0.14 * Math.sin(age * 0.28);
                Vec3 bellPos = floor.add(sway, 1.35, 0);
                pillar(g, bellPos.add(0, -0.45, 0), 0.56, 1.05, 0x3D2E42, 0x9BBCE8, 0xF2FAFF, a * 0.92);
                crystal(g, bellPos.add(sway * 1.4, -0.58, 0), 0.16, 0.22, 0xFF7A5A, a, 2);
                shockRing(g, floor, radius, 0.07, 0xDCEEFF, 0x6E98D8, a * 0.74, 32);
            }
            case "visual:v23_ghast_bell_boom" -> {
                for (int w = 0; w < 2; w++) {
                    shockRing(g, floor.add(0, w * 0.25, 0), radius * (0.4 + 0.6 * u) * (1 - w * 0.2), 0.20, 0xF4FAFF, 0xFF6648, a, 36);
                }
            }
            case "visual:v23_ghast_ritual_stance" -> {
                shockRing(g, floor, radius, 0.09, 0xFFE2B0, 0xE84B36, a * 0.82, 36);
                for (int i = 0; i < 4; i++) {
                    double ang = i * Math.PI / 2 + age * 0.04;
                    Vec3 p = floor.add(Math.cos(ang) * radius, 0, Math.sin(ang) * radius);
                    g.line(p, p.add(0, 3.2, 0), 0.06, tint(0xFF7B54, a * 0.65));
                }
            }
            case "visual:v23_ghast_mortar_warn" -> {
                targetBullseye(g, floor, age, 0xF04E36, 0xFFF2B0, a * 0.95);
                shockRing(g, floor, radius, 0.08, 0xFFF0B4, 0xE64430, a * 0.86, 36);
                g.ring(floor.add(0, 0.05, 0), UP, Math.max(0.2, radius * (1 - t)), 0.08, tint(0xFF6242, a), 28);
                // Falling Xerath mortar shell streaking down from sky!
                Vec3 shell = floor.add(0, 11.5 * (1 - t * t), 0);
                crystal(g, shell, 0.34, 0.56, 0xFF7648, a, 2);
                g.line(shell, shell.add(0, 2.2, 0), 0.14, tint(0xFFE696, a * 0.88));
            }

            // ==================== SILVERFISH ====================
            case "visual:v23_silverfish_burrow", "visual:v23_silverfish_unburrow" -> {
                shockRing(g, floor, radius * u, 0.16, 0xE8F2F6, 0x7A8C96, a, 30);
                for (int i = 0; i < 5; i++) {
                    double ang = i * Math.TAU / 5;
                    Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    stoneBoulder(g, floor.add(d.scale(radius * 0.65 * u)).add(0, 0.3 + 0.6 * Math.sin(t * Math.PI), 0), 0.24, age + i, a);
                }
            }
            case "visual:v23_silverfish_bolt" -> {
                Vec3 head = at.lerp(end, unit(t * 1.85));
                stoneBoulder(g, head, 0.28, age * 0.6, a);
                g.line(at, head, 0.10, tint(0x9EB4BD, a * 0.85));
            }
            case "visual:v23_silverfish_fault" -> {
                double len = Math.clamp(data.horizontalDistance(), 3.0, 14.0);
                voidCurtain(g, floor, fwd, side, len, 1.15, 1.45, age, 0x1E252B, 0x8CA2AE, 0xE6F4FA, a);
            }
            case "visual:v23_silverfish_mana_void" -> {
                // Anti-Mage Mana Void explosive arcane dome + sky pillar
                pillar(g, floor, radius * 0.32 * (1 - 0.3 * t), 4.8 * (1 - 0.3 * t), 0x1D2842, 0x70C8FF, 0xF4FFFF, a);
                shockRing(g, floor, radius * u, 0.22, 0xEEFFFF, 0x6AA8E8, a, 38);
                shockRing(g, floor.add(0, 0.55, 0), radius * 0.72 * u, 0.12, 0xD4B8FF, 0x7852E0, a * 0.88, 30);
            }

            // ==================== VEX / PHANTOM / WARDEN ====================
            case "visual:v23_vex_phase" -> {
                for (int i = 0; i < 3; i++) {
                    double ang = age * 0.22 + i * Math.TAU / 3;
                    wardWisp(g, floor.add(0, 0.85, 0), new Vec3(Math.cos(ang), 0, Math.sin(ang)),
                            0.95, 1.5, 0.32, 0x5CC5FF, 0xE0F8FF, a * 0.88);
                }
            }
            case "visual:v23_vex_perch" -> {
                crystal(g, at.add(0, -0.5, 0), 0.18, 0.85, 0x8CE0FF, a, 2);
                g.ring(at.add(0, -0.9, 0), UP, 1.05, 0.07, tint(0x66CEFF, a * 0.9), 24);
            }
            case "visual:v23_vex_dive_cross" -> {
                Vec3 dA = new Vec3(0.7071, 0, 0.7071), dB = new Vec3(0.7071, 0, -0.7071);
                for (Vec3 axis : new Vec3[]{dA, dB}) {
                    spear(g, floor.subtract(axis.scale(radius)).add(0, 0.4, 0), floor.add(axis.scale(radius)).add(0, 0.4, 0),
                            1.35, 0x183454, 0x56BFFF, 0xC8F6FF, 0xFFFFFF, a);
                }
                shockRing(g, floor, radius * u, 0.16, 0xE4FAFF, 0x4EAEE8, a, 30);
            }
            case "visual:v23_vex_infest" -> {
                // Kayn chest-infestation overhead spectral scythe mark!
                Vec3 mark = at.add(0, 1.45 + 0.12 * Math.sin(age * 0.35), 0);
                slashRibbon(g, mark, new Vec3(0, 0, 1), new Vec3(1, 0, 0), 0.72, 0.24, -1.6, 1.6, 0.4, 0xFF4C6A, 0x7CE0FF, a, 14);
                crystal(g, mark, 0.22, 0.42, 0x70D4FF, a, 2);
            }
            case "visual:v23_vex_infest_exit" -> {
                spear(g, at, end, 1.6, 0x201C48, 0x5CC5FF, 0xE6F8FF, 0xFFFFFF, a);
                mirrorShards(g, at.add(0, 0.8, 0), age, a);
                shockRing(g, at, 2.2 * u, 0.16, 0xE2FAFF, 0x52B8F2, a, 26);
            }
            case "visual:v23_phantom_raid" -> {
                double len = Math.clamp(data.horizontalDistance(), 4.0, 18.0);
                energyLane(g, floor, fwd, side, len, 2.2, 0.22, 0x1A2252, 0x4E64C7, 0xB8C8FF, a * 0.82);
                Vec3 head = floor.add(fwd.scale(len * u)).add(0, 0.85, 0);
                slashRibbon(g, head, fwd, side, 2.4, 0.42, -1.35, 1.35, 0.0, 0x4E64C7, 0xDCE6FF, a, 18);
            }
            case "visual:v23_warden_sonic" -> {
                double len = Math.clamp(data.horizontalDistance(), 3.0, 16.0);
                sonicBoomRings(g, at, fwd, side, len, u, a);
                lolPlasmaLaser(g, at, end, 0.32, age, 0x16808A, 0x9EFFF8, a * 0.9, false);
            }

            // ==================== FALLBACK FOR ANY FUTURE V23 EVENT ====================
            default -> {
                int body = primaryColor(id);
                int light = lightColor(body);
                if (beam(id)) {
                    g.line(at, end, 0.10, tint(body, a * 0.7));
                    g.line(at, end, 0.04, tint(light, a));
                } else {
                    shockRing(g, floor, radius * (persistent(id) ? 1.0 : u), 0.12, light, body, a, 32);
                }
            }
        }
    }
}
