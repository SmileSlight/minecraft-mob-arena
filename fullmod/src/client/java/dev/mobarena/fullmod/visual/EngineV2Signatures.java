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
            case "visual:v23_shulker_move", "visual:v23_shulker_bolt", "visual:v23_shulker_tp", "visual:v23_shulker_resonance",
                 "visual:v23_guardian_laser", "visual:v23_guardian_laser_live", "visual:v23_guardian_laser_prism",
                 "visual:v23_guardian_refract", "visual:v23_guardian_prism_link", "visual:v23_guardian_slice_warn",
                 "visual:v23_guardian_slice", "visual:v23_guardian_fusion",
                 "visual:v23_guardian_tsplit_bolt", "visual:v23_guardian_tsplit_arm",
                 "visual:v23_blaze_salvo", "visual:v23_blaze_wire", "visual:v23_blaze_siphon", "visual:v23_blaze_carpet",
                 "visual:v23_creaking_roots", "visual:v23_creaking_trail",
                 "visual:v23_wither_blue_skull", "visual:v23_wither_side_skull",
                 "visual:v23_ghast_fireball", "visual:v23_ghast_double_volley", "visual:v23_ghast_mortar_launch",
                 "visual:v23_silverfish_bolt", "visual:v23_silverfish_fault",
                 "visual:v23_vex_infest_exit", "visual:v23_vex_crimson_rift",
                 "visual:v23_phantom_glide", "visual:v23_phantom_raid", "visual:v23_phantom_sleep_lob", "visual:v23_warden_sonic",
                 "visual:v23_evoker_charge", "visual:v23_evoker_jaw_warn", "visual:v23_evoker_jaw", "visual:v23_evoker_slash",
                 "visual:v23_cave_fang", "visual:v23_cave_mire_lob", "visual:v23_cave_tripwire",
                 "visual:v23_drowned_stab", "visual:v23_drowned_harpoon", "visual:v23_drowned_phantom_return",
                 "visual:v23_husk_pool", "visual:v23_husk_siphon", "visual:v23_husk_sand_lob",
                 "visual:v23_bee_sting", "visual:v23_bee_bind", "visual:v23_bee_berserk_cloud", "visual:v23_bee_hive_lob",
                 "visual:v23_witch_vial_toxic", "visual:v23_witch_vial_frost", "visual:v23_witch_vial_nectar",
                 "visual:v23_jockey_web_line", "visual:v23_jockey_swing_arc", "visual:v23_jockey_net", "visual:v23_jockey_pounce",
                 "visual:v23_jockey_hunt_field", "visual:v23_jockey_arrow",
                 "visual:v23_giant_ridge", "visual:v23_giant_shatter", "visual:v23_giant_clap",
                 "visual:v23_breeze_windbeam", "visual:v23_breeze_air_dive", "visual:v23_breeze_dash",
                 "visual:v23_breeze_corridor", "visual:v23_breeze_charge_lob",
                 "visual:v23_golem_shoulder",
                 "visual:v23_villager_tether", "visual:v23_villager_tether_live",
                 "visual:v23_horse_hook", "visual:v23_horse_hook_live", "visual:v23_horse_hook_flight", "visual:v23_horse_charge",
                 "visual:v23_horse_highway", "visual:v23_horse_saddle_pull", "visual:v23_horse_saddle_lob",
                 "visual:v23_mutant_throw", "visual:v23_zoglin_roar", "visual:v23_hoglin_rush",
                 "visual:v23_nautilus_hook", "visual:v23_nautilus_hook_live", "visual:v23_nautilus_hook_flight",
                 "visual:v23_wither_riposte",
                 "visual:v23_bogged_mycelium", "visual:v23_bogged_mycelium_surge", "visual:v23_bogged_vine",
                 "visual:v23_bogged_spore_lob", "visual:v23_bogged_spore_dart", "visual:v23_bogged_bounce_arc",
                 "visual:v23_parched_sand_wave", "visual:v23_parched_glass_trench" -> true;
            default -> false;
        };
    }

    static boolean persistent(String id) {
        return switch (id) {
            case "visual:v23_shulker_core", "visual:v23_guardian_prism", "visual:v23_guardian_laser_live", "visual:v23_guardian_laser_prism",
                 "visual:v23_blaze_overheat", "visual:v23_blaze_orbit_expand", "visual:v23_blaze_wire", "visual:v23_blaze_carpet",
                 "visual:v23_creaking_heart", "visual:v23_wither_eclipse",
                 "visual:v23_ghast_bell", "visual:v23_ghast_ritual_stance", "visual:v23_ghast_artillery_orbs", "visual:v23_ghast_mortar_warn",
                 "visual:v23_evoker_soldier", "visual:v23_zombie_grave", "visual:v23_zombie_grave_cage",
                 "visual:v23_cave_tripwire", "visual:v23_cave_toxic_mire",
                 "visual:v23_cave_venom_box", "visual:v23_cave_venom_box_stealth", "visual:v23_cave_venom_box_pop",
                 "visual:v23_drowned_phantom", "visual:v23_drowned_waterway",
                 "visual:v23_husk_quicksand", "visual:v23_husk_sandstorm", "visual:v23_husk_aura",
                 "visual:v23_bee_flower", "visual:v23_bee_hive", "visual:v23_bee_evolution_aura",
                 "visual:v23_witch_puddle_toxic", "visual:v23_witch_puddle_frost", "visual:v23_witch_puddle_nectar",
                 "visual:v23_witch_cauldron", "visual:v23_giant_door", "visual:v23_giant_ridge", "visual:v23_giant_quake_warn",
                 "visual:v23_breeze_windwall", "visual:v23_breeze_corridor",
                 "visual:v23_elder_bullet_time", "visual:v23_golem_anti_dash", "visual:v23_golem_drop_warn",
                 "visual:v23_villager_tether_live",
                 "visual:v23_horse_saddle", "visual:v23_horse_highway", "visual:v23_horse_hoofprint", "visual:v23_jockey_hunt_field",
                 "visual:v23_rider_lightning_ring", "visual:v23_rider_charge_aura",
                 "visual:v23_zoglin_frenzy", "visual:v23_camel_sandstorm", "visual:v23_nautilus_depth_lock",
                 "visual:v23_nautilus_hook_flight", "visual:v23_horse_hook_flight",
                 "visual:v23_illusioner_mirror_clone",
                 "visual:v23_bogged_shroom", "visual:v23_bogged_peat_pool", "visual:v23_bogged_giant_canopy",
                 "visual:v23_parched_obelisk", "visual:v23_parched_glass_trench" -> true;
            default -> false;
        };
    }

    static boolean followsActor(String id) {
        return switch (id) {
            case "visual:v23_shulker_box", "visual:v23_blaze_overheat", "visual:v23_blaze_orbit_expand",
                 "visual:v23_wither_eclipse", "visual:v23_phantom_darkness",
                 "visual:v23_vex_phase", "visual:v23_vex_perch", "visual:v23_vex_infest",
                 "visual:v23_drowned_swim", "visual:v23_jockey_perch", "visual:v23_golem_anti_dash",
                 "visual:v23_villager_bailout", "visual:v23_villager_bailout_burn", "visual:v23_mutant_revenge",
                 "visual:v23_rider_lightning_ring", "visual:v23_rider_charge_aura", "visual:v23_nautilus_roll",
                 "visual:v23_brute_ragnarok", "visual:v23_giant_door", "visual:v23_husk_aura", "visual:v23_husk_sand_dive",
                 "visual:v23_bee_evolution", "visual:v23_bee_evolution_aura", "visual:v23_zoglin_frenzy",
                 "visual:v23_camel_sandstorm", "visual:v23_nautilus_depth_lock",
                 "visual:v23_nautilus_hook_flight", "visual:v23_horse_hook_flight",
                 "visual:v23_vindicator_guillotine", "visual:v23_ghast_artillery_orbs" -> true;
            default -> false;
        };
    }

    static ParticleOptions particleType(String id) {
        if (id.contains("wither_riposte") || id.contains("blaze") || id.contains("ghast") || id.contains("zoglin")) return ParticleTypes.SMALL_FLAME;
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
        if (id.contains("wither_riposte")) return 0xFF4500;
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
            // ==================== SHULKER (EVOLVING 1->3 PURPUR SHELL TURRETS) ====================
            case "visual:v23_shulker_core" -> {
                SculptedVfxProps.sculptedShulkerTurret(g, at, radius, age, a);
            }
            case "visual:v23_shulker_resonance" -> {
                lolPlasmaLaser(g, at, end, 0.16, age, 0xA84EFF, 0xF8E4FF, a, false);
                bolt(g, at, end, 7, 0.14, 0.055, 0xCC7AFF, 0xFFFFFF, a * 0.92, age * 0.6);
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
            case "visual:v23_guardian_prism_link" -> {
                // Faint cyan optical resonance thread indicating two W Prisms are within 7.0m chain range!
                double pulse = 0.55 + 0.45 * Math.sin(age * 0.35);
                g.line(at, end, 0.036, tint(0x52F2EA, a * 0.48 * pulse));
                g.line(at, end, 0.016, tint(0xD8FFFF, a * 0.62 * pulse));
            }
            case "visual:v23_guardian_laser", "visual:v23_guardian_refract", "visual:v23_guardian_fusion" -> {
                boolean fusion = id.endsWith("fusion"), refract = id.endsWith("refract");
                lolPlasmaLaser(g, at, end, fusion ? 0.38 : refract ? 0.16 : 0.13, age,
                        fusion ? 0x22E8DF : 0x3AD4E0, fusion ? 0xFFF4AA : 0xB8FFF8, a, fusion);
                if (fusion) {
                    // Rotating 3D Atlantean prismarine focusing lens rings at Guardian's eye + helical plasma ribbons!
                    Vec3 muzzle = at.add(fwd.scale(0.85));
                    g.ring(muzzle, fwd, 0.54, 0.065, tint(0xFFE888, a * 0.94), 16);
                    g.ring(muzzle.add(fwd.scale(0.55)), fwd, 0.36, 0.048, tint(0x7CFFF4, a * 0.90), 14);
                    double len = Math.max(2.0, at.distanceTo(end));
                    int steps = 14;
                    Vec3 prevA = null, prevB = null;
                    for (int i = 0; i <= steps; i++) {
                        double frac = i / (double) steps;
                        double ang = frac * 11.0 - age * 0.55;
                        double hr = 0.28 + 0.12 * Math.sin(frac * Math.PI);
                        Vec3 base = at.lerp(end, frac);
                        Vec3 off = side.scale(Math.cos(ang) * hr).add(0, Math.sin(ang) * hr, 0);
                        Vec3 pA = base.add(off), pB = base.subtract(off);
                        if (prevA != null) {
                            g.line(prevA, pA, 0.055, tint(0x78FFF6, a * 0.88));
                            g.line(prevB, pB, 0.045, tint(0xFFF098, a * 0.82));
                        }
                        prevA = pA; prevB = pB;
                    }
                    shockRing(g, end.add(0, -0.35, 0), 1.05, 0.14, 0xFFF6C2, 0x2CE0D8, a * 0.90, 20);
                }
                if (refract || fusion) crystal(g, end, 0.28, 0.42, 0xECFFFF, a, 2);
            }
            case "visual:v23_guardian_tsplit_bolt" -> {
                // Vel'Koz Q style Refracting Sea-Prism Orb flying 1:1 linearly with server Projectile!
                double p = unit(t);
                Vec3 head = at.lerp(end, p);
                Vec3 tail = at.lerp(end, Math.max(0.0, p - 0.34));
                emeraldSeaGem(g, head, 0.30, 0.54, age * 1.4, a);
                g.ring(head, fwd, 0.42, 0.052, tint(0x9CFFF8, a * 0.92), 14);
                g.line(tail, head, 0.16, tint(0x28D4DC, a * 0.78));
                g.line(tail.lerp(head, 0.35), head, 0.065, tint(0xECFFFF, a));
            }
            case "visual:v23_guardian_tsplit_node" -> {
                // Crisp 90-degree T-Refraction Diamond Pivot Flash!
                emeraldSeaGem(g, at, 0.44 * (1 - 0.4 * t), 0.78 * (1 - 0.4 * t), age * 1.8, a);
                shockRing(g, at, 1.45 * u, 0.15, 0xFFF8C6, 0x3CECE6, a, 22);
            }
            case "visual:v23_guardian_tsplit_arm" -> {
                // High-velocity 90-degree perpendicular refracted prism lance arms!
                double p = easeOut(unit(t * 1.75));
                Vec3 head = at.lerp(end, p);
                lolPlasmaLaser(g, at, head, 0.19 * (1 - 0.35 * t), age, 0x28E2E0, 0xFFF4B0, a, true);
                spear(g, at.lerp(head, 0.55), head, 1.25, 0x104E56, 0x36E8E2, 0xFFF4B8, 0xFFFFFF, a);
                crystal(g, head, 0.22, 0.34, 0xECFFFF, a, 2);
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
                // Vivid blazing 3D molten fireball orb + spinning ember halo + fiery comet tail!
                double p = unit(t * 1.65);
                Vec3 head = at.lerp(end, p);
                Vec3 tail = at.lerp(end, Math.max(0.0, p - 0.34));
                crystal(g, head, 0.34, 0.34, 0xFF5A14, a * 0.96, 2);
                crystal(g, head, 0.22, 0.22, 0xFFE66B, a, 2);
                crystal(g, head, 0.12, 0.12, 0xFFFFFF, a, 2);
                g.ring(head, fwd, 0.36, 0.06, tint(0xFF9E2C, a * 0.85), 14);
                g.line(tail, head, 0.24, tint(0xFF5E16, a * 0.72));
                g.line(tail.lerp(head, 0.35), head, 0.12, tint(0xFFE878, a * 0.92));
                g.line(tail.lerp(head, 0.65), head, 0.055, tint(0xFFFFFF, a * 0.96));
            }
            case "visual:v23_blaze_wire" -> {
                // Sculpted 3D ornate Nether-Fortress Brazier Pylons & roaring multi-layer flame curtain (#4a)!
                SculptedVfxProps.sculptedBlazeTripwire(g, at, end, fwd, side, age, a);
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
                // Organic blazing 13.5m volcanic magma fissures & erupting fire plumes (NO artificial rectangular box rails!)
                double len = Math.clamp(data.horizontalDistance(), 4.0, 15.0);
                energyLane(g, floor, fwd, side, len, 1.45, 0.08, 0x5A1608, 0xF55E14, 0xFFE678, a * 0.88);
                for (int i = 0; i < 6; i++) {
                    double frac = 0.08 + i * 0.168;
                    double zig = ((i % 2 == 0) ? 1 : -1) * 0.42;
                    Vec3 p = floor.add(fwd.scale(len * frac)).add(side.scale(zig));
                    double h = 0.95 + 0.45 * Math.sin(age * 0.35 + i * 1.3);
                    pillar(g, p, 0.36, h, 0x4A1810, 0xFF6418, 0xFFEE88, a * 0.84);
                    shockRing(g, p.add(0, 0.06, 0), 1.05, 0.10, 0xFFF2A4, 0xFF5A16, a * 0.72, 16);
                }
                lavaFountain(g, floor.add(fwd.scale(len * 0.30)), 1.15, 0.42, age, 0x4A1810, 0xFF6418, 0xFFEE88, a * 0.82);
                lavaFountain(g, floor.add(fwd.scale(len * 0.72)), 1.15, 0.42, age + 3.1, 0x4A1810, 0xFF6418, 0xFFEE88, a * 0.82);
            }

            // ==================== CREAKING ====================
            case "visual:v23_creaking_heart" -> {
                SculptedVfxProps.sculptedCreakingHeart(g, floor, age, a);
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
            case "visual:v23_creaking_nightmare" -> {
                // Pale Garden Horror R: dark shadow ring + 3 looming tri-eyed Creaking apparitions + grasping root spires!
                shockRing(g, floor, radius * u, 0.24, 0xFFB84D, 0x1E1A18, a, 36);
                shockRing(g, floor.add(0, 0.22, 0), radius * 0.65 * u, 0.14, 0xFFE29C, 0xD8681C, a * 0.90, 26);
                for (int i = 0; i < 3; i++) {
                    double ang = i * Math.TAU / 3.0 + age * 0.06;
                    Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    Vec3 s = rightOf(d);
                    Vec3 appPos = floor.add(d.scale(radius * 0.72 * u)).add(0, 1.45 * (1.0 - 0.2 * t), 0);
                    // Looming Pale Oak silhouette + iconic glowing 3 orange Creaking eyes!
                    fistBox(g, appPos, d.scale(-1), s, UP, 0.26, 0.42, 0.95, 0x1E1B1A, 0x4A443E, 0xF08C3A, a * 0.88);
                    crystal(g, appPos.add(s.scale(-0.14)).add(0, 0.34, 0), 0.08, 0.08, 0xFF9E22, a, 2);
                    crystal(g, appPos.add(s.scale(0.14)).add(0, 0.34, 0), 0.08, 0.08, 0xFF9E22, a, 2);
                    crystal(g, appPos.add(0, 0.16, 0), 0.09, 0.09, 0xFFF09A, a, 2);
                }
                for (int r = 0; r < 6; r++) {
                    double ang = r * Math.TAU / 6.0 + 0.52;
                    Vec3 p = floor.add(Math.cos(ang) * radius * 0.85 * u, 0, Math.sin(ang) * radius * 0.85 * u);
                    pillar(g, p, 0.22, 1.95 * (1 - 0.35 * t), 0x1C1816, 0x6A543E, 0xFFA84C, a * 0.90);
                }
            }
            case "visual:v23_creaking_reform" -> {
                shockRing(g, floor, radius * u, 0.18, 0xFFD88A, 0xDF7828, a, 32);
                SculptedVfxProps.sculptedCreakingHeart(g, floor, age, a);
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
            case "visual:v23_wither_eclipse" -> {
                // Single sustained 3-pillar black-sun eclipse aura (follows actor — never overlaps into a 6-point star!)
                witherChoirVortex(g, floor, radius, age, 0.88, a);
                Vec3 sun = floor.add(0, 2.75 + 0.10 * Math.sin(age * 0.25), 0);
                crystal(g, sun, 0.44, 0.44, 0x160E24, a * 0.96, 2);
                g.ring(sun, UP, 0.62, 0.09, tint(0xC688FF, a * 0.92), 20);
            }
            case "visual:v23_wither_eclipse_pulse" -> {
                // Clean expanding dark-violet drain pulse ONLY (NO second choir triangle!)
                shockRing(g, floor.add(0, 0.14, 0), radius * u, 0.16, 0xD8A8FF, 0x5828A8, a * 0.85, 34);
                shockRing(g, floor.add(0, 0.36, 0), radius * (1.0 - 0.55 * u), 0.10, 0xF0D8FF, 0x7E4AE0, a * 0.72, 24);
            }
            case "visual:v23_wither_eclipse_nova" -> {
                // Unmistakable 黑日爆裂 (Black Sun Supernova): pitch-black core collapse -> violet-white nova blast & 8 spears!
                double r = radius * u;
                pillar(g, floor, radius * 0.36 * (1.0 - 0.3 * t), 5.6 * (1.0 - 0.25 * t), 0x120A1E, 0x8244E8, 0xF6EAFF, a);
                shockRing(g, floor.add(0, 0.12, 0), r, 0.36, 0xF6EAFF, 0x6A34CC, a, 42);
                shockRing(g, floor.add(0, 0.68, 0), r * 0.82, 0.24, 0xFFD2FF, 0x9E5CFF, a * 0.94, 34);
                for (int i = 0; i < 8; i++) {
                    double ang = i * Math.TAU / 8.0 + 0.2;
                    Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    spear(g, floor.add(0, 0.9, 0), floor.add(d.scale(r)).add(0, 0.55, 0), 1.35,
                            0x140A24, 0x7A42DE, 0xE6C2FF, 0xFFFFFF, a * 0.94);
                }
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
                // Ornate sculpted 3D Spectral Nether Soul-Bell (#6b)!
                SculptedVfxProps.sculptedSoulBell(g, floor, radius, age, a);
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
            case "visual:v23_ghast_artillery_orbs" -> {
                // On-body ammo indicator: orbiting blazing Soul-Mortar Fireball Orbs showing exact remaining shots!
                int left = Math.clamp((int) Math.round(data.x), 0, 6);
                int total = Math.clamp((int) Math.round(data.y), Math.max(1, left), 6);
                double haloR = 1.75;
                double haloY = 2.65;
                for (int i = 0; i < total; i++) {
                    double ang = age * 0.14 + i * Math.TAU / total;
                    double bob = 0.14 * Math.sin(age * 0.28 + i * 1.3);
                    Vec3 orb = floor.add(Math.cos(ang) * haloR, haloY + bob, Math.sin(ang) * haloR);
                    if (i < left) {
                        // Armed blazing crimson-gold mortar orb with glowing ring & ember tail!
                        crystal(g, orb, 0.28, 0.28, 0xFF4A22, a * 0.96, 2);
                        crystal(g, orb, 0.16, 0.16, 0xFFF29C, a, 2);
                        g.ring(orb, UP, 0.34, 0.045, tint(0xFFD872, a * 0.90), 12);
                        Vec3 tail = floor.add(Math.cos(ang - 0.36) * haloR, haloY + bob - 0.08, Math.sin(ang - 0.36) * haloR);
                        g.line(tail, orb, 0.09, tint(0xFF6E32, a * 0.72));
                    } else {
                        // Spent slot: subtle dark-ember ring so remaining count reads effortlessly at a glance!
                        g.ring(orb, UP, 0.18, 0.032, tint(0x4A383A, a * 0.45), 10);
                    }
                }
            }
            case "visual:v23_ghast_mist" -> {
                double r = Math.clamp(data.horizontalDistance(), 2.5, 5.5);
                breathPlume(g, at.add(0, 0.75, 0), floor, fwd, side, r * u, 0.72, age, 0x3A2E44, 0xB8C6E8, 0xF4F8FF, a * 0.90);
                shockArc(g, floor.add(0, 0.14, 0), fwd, side, r * u, 0.72, 0.24, 0xF4FAFF, 0x8CA8DC, a, 18);
            }
            case "visual:v23_ghast_mortar_launch" -> {
                Vec3 head = at.lerp(end, u);
                crystal(g, head, 0.34, 0.52, 0xFF7648, a, 2);
                g.line(at, head, 0.16, tint(0xFFE696, a * 0.88));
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
            case "visual:v23_silverfish_burrow_trail" -> {
                // Live moving subterranean stone crack opening ahead & closing behind + kicked-up dust (#1a)!
                double open = Math.sin(unit(t) * Math.PI);
                Vec3 front = floor.add(fwd.scale(0.85));
                Vec3 rear = floor.subtract(fwd.scale(1.15));
                Vec3 mid = floor.subtract(fwd.scale(0.15));
                double w = 0.34 * open;
                // Dark jagged earth rift tearing open in front & pinching shut behind
                g.surface(rear, mid.subtract(side.scale(w)), front, mid.add(side.scale(w)), tint(0x0B0E14, a * 0.92 * open), 0);
                g.line(rear.add(0, 0.025, 0), front.add(0, 0.025, 0), 0.10 * open, tint(0x161B24, a * 0.95));
                // Tilted fractured rock lips pushing outward on left & right of the moving fissure
                for (int s : new int[]{-1, 1}) {
                    Vec3 lip = mid.add(side.scale(s * (0.28 + 0.12 * open)));
                    stoneSlab(g, lip, side.scale(s), fwd, 0.24, 0.22 * open, 0.36, 0x424B54, 0x9BB4C4, a * 0.90 * open);
                    // Kicked-up tan/slate stone dust & tumbling pebbles spraying sideways/back
                    Vec3 dust = lip.subtract(fwd.scale(0.35 * t)).add(side.scale(s * 0.25 * t)).add(0, 0.14 + 0.42 * open, 0);
                    crystal(g, dust, 0.14 * open, 0.12 * open, s > 0 ? 0x9EA8B0 : 0xB8AC9A, a * 0.68 * open, 0);
                }
            }
            case "visual:v23_silverfish_burrow" -> {
                // Dramatic diving stone spiral crunch into earth!
                double sink = 1.0 - 0.55 * u;
                shockRing(g, floor, radius * (1.0 - 0.45 * u), 0.14, 0x9CE8FF, 0x4C5E68, a, 28);
                for (int i = 0; i < 6; i++) {
                    double ang = i * Math.TAU / 6.0 + u * 2.1;
                    Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    stoneBoulder(g, floor.add(d.scale(radius * 0.65 * sink)).add(0, 0.18 + 0.35 * (1.0 - u), 0), 0.22, age + i, a);
                }
            }
            case "visual:v23_silverfish_unburrow" -> {
                // Explosive radial bedrock slabs + upward dust plume + shattering shockwave rings!
                shockRing(g, floor, radius * u, 0.24, 0xE8FAFF, 0x628090, a, 32);
                shockRing(g, floor.add(0, 0.28, 0), radius * 0.68 * u, 0.14, 0x8CE8FF, 0x38505C, a * 0.88, 24);
                pillar(g, floor, 0.62 * (1.0 - 0.45 * t), 2.4 * Math.sin(Math.min(1.0, t * 1.3) * Math.PI * 0.65),
                        0x26323A, 0x6B8494, 0xD4F6FF, a * 0.84);
                for (int i = 0; i < 8; i++) {
                    double ang = i * Math.TAU / 8.0 + 0.2;
                    Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    Vec3 s = rightOf(d);
                    Vec3 slabPos = floor.add(d.scale(radius * (0.35 + 0.55 * u))).add(0, 0.15 + 0.95 * Math.sin(t * Math.PI), 0);
                    stoneSlab(g, slabPos, d, s, 0.34, 0.58 * (1.0 - 0.3 * t), 0.16, 0x36424A, 0xA8E8FF, a * 0.95);
                }
            }
            case "visual:v23_silverfish_bolt" -> {
                Vec3 head = at.lerp(end, unit(t * 1.85));
                stoneBoulder(g, head, 0.28, age * 0.6, a);
                g.line(at, head, 0.10, tint(0x9EB4BD, a * 0.85));
            }
            case "visual:v23_silverfish_fault" -> {
                // Dramatic 12m jagged tectonic bedrock fissure matching Silverfish R description!
                double len = Math.clamp(data.horizontalDistance(), 2.0, 14.0);
                int crags = 8;
                Vec3 prev = floor;
                for (int i = 1; i <= crags; i++) {
                    double frac = (i / (double) crags) * Math.min(1.0, u * 1.45);
                    double zig = (i % 2 == 0 ? 1 : -1) * 0.32;
                    Vec3 next = floor.add(fwd.scale(len * frac)).add(side.scale(zig));
                    g.line(prev.add(0, 0.04, 0), next.add(0, 0.04, 0), 0.34, tint(0x161D22, a * 0.92));
                    g.line(prev.add(0, 0.08, 0), next.add(0, 0.08, 0), 0.09, tint(0x88E4FF, a * 0.85));
                    for (int s : new int[]{-1, 1}) {
                        Vec3 edgeP = next.add(side.scale(s * 0.58));
                        stoneSlab(g, edgeP, fwd, side, 0.38, (0.72 + 0.32 * (i % 3)) * (1.0 - 0.25 * t), 0.22 * s,
                                0x36424B, 0x9AD8EC, a * 0.92);
                    }
                    prev = next;
                }
            }
            case "visual:v23_silverfish_mana_void" -> {
                // Grounded tectonic sinkhole & jagged stone-shard collapse (NO circular blue dome or 6.2m sky pillar!)
                double r = radius * (0.28 + 0.72 * u);
                for (int i = 0; i < 8; i++) {
                    double ang = i * Math.TAU / 8.0 + 0.25;
                    Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    Vec3 crackEnd = floor.add(d.scale(r));
                    g.line(floor.add(0, 0.05, 0), crackEnd.add(0, 0.05, 0), 0.22, tint(0x182026, a * 0.90));
                    g.line(floor.add(0, 0.08, 0), crackEnd.add(0, 0.08, 0), 0.065, tint(0x9AE8FF, a * 0.85));
                    stoneSlab(g, floor.add(d.scale(r * 0.75)).add(0, 0.25 * (1.0 - 0.3 * t), 0), d, rightOf(d),
                            0.44, 1.15 * (1.0 - 0.35 * t), 0.32, 0x2E3840, 0xB8EEFF, a * 0.94);
                }
                for (int b = 0; b < 5; b++) {
                    double ang = b * Math.TAU / 5.0 + age * 0.12;
                    Vec3 rock = floor.add(Math.cos(ang) * r * 0.55, 0.35 + 1.1 * Math.sin(t * Math.PI), Math.sin(ang) * r * 0.55);
                    stoneBoulder(g, rock, 0.26, age * 0.5 + b, a * 0.92);
                }
            }

            // ==================== VEX / PHANTOM / WARDEN ====================
            case "visual:v23_vex_spin_slash" -> {
                // Full 360° cyan spectral blade spin-slash ring (#25a)!
                slashRibbon(g, at, new Vec3(0, 0, 1), new Vec3(1, 0, 0), radius, 0.48, 0, Math.TAU * 0.94, 0.10,
                        0x4AC4FF, 0xF0FFFF, a, 26);
                shockRing(g, at.add(0, -0.55, 0), radius * u, 0.14, 0xE6FAFF, 0x3EA6F2, a * 0.88, 28);
            }
            case "visual:v23_vex_crimson_rift" -> {
                // Crimson Charging Vex R1: 10m wall-piercing bloody crimson spectral rift + twin sweeping wraith arcs!
                double len = Math.clamp(data.horizontalDistance(), 3.0, 13.0);
                energyLane(g, floor, fwd, side, len, 1.55, 0.35, 0x420A16, 0xFF2E4C, 0xFFD4DC, a * 0.94);
                for (int w = 0; w < 3; w++) {
                    Vec3 p = at.lerp(end, (w + 1) / 4.0 * u);
                    slashRibbon(g, p, fwd, side, 1.75, 0.36, -1.45, 1.45, (w % 2 == 0 ? 0.28 : -0.28),
                            0xFF2848, 0xFFF0F4, a, 16);
                }
            }
            case "visual:v23_vex_crimson_exec" -> {
                // Crimson R2 X-shaped spectral sword execution burst!
                Vec3 dA = new Vec3(0.7071, 0, 0.7071), dB = new Vec3(0.7071, 0, -0.7071);
                for (Vec3 axis : new Vec3[]{dA, dB}) {
                    spear(g, at.subtract(axis.scale(radius)).add(0, 0.2, 0), at.add(axis.scale(radius)).add(0, 0.2, 0),
                            1.45, 0x380812, 0xFF2644, 0xFFB8C4, 0xFFFFFF, a);
                }
                shockRing(g, at.add(0, -0.4, 0), radius * u, 0.20, 0xFFE4EA, 0xE81E3C, a, 28);
            }
            case "visual:v23_phantom_sleep_lob" -> {
                double p = unit(t * 1.4);
                Vec3 cur = at.lerp(end, p).add(0, Math.sin(p * Math.PI) * 1.35, 0);
                crystal(g, cur, 0.22, 0.28, 0x9AAEFF, a, 2);
                g.line(at.lerp(end, Math.max(0, p - 0.2)), cur, 0.08, tint(0x6C7EE8, a * 0.85));
            }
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
            case "visual:v23_phantom_glide" -> {
                double len = Math.clamp(data.horizontalDistance(), 2.0, 8.0);
                energyLane(g, floor, fwd, side, len, 1.35, 0.20, 0x161E48, 0x4E64C7, 0xC6D4FF, a * 0.85);
                slashRibbon(g, at.lerp(end, u), fwd, side, 1.55, 0.30, -1.2, 1.2, 0.0, 0x5C78E8, 0xE6EEFF, a, 14);
            }
            case "visual:v23_phantom_darkness" -> {
                // Stage 1 Nocturne Darkness shroud pulsing around Phantom during the 3s recast window!
                double pulse = 0.82 + 0.18 * Math.sin(age * 0.35);
                shockRing(g, floor, 2.2 * pulse, 0.14, 0x96B0FF, 0x1B2252, a * 0.86, 28);
                shockRing(g, floor.add(0, 0.55, 0), 1.35, 0.10, 0xD2DCFF, 0x3D4FA8, a * 0.78, 22);
                for (int i = 0; i < 4; i++) {
                    double ang = age * 0.22 + i * Math.PI / 2;
                    Vec3 p = floor.add(Math.cos(ang) * 1.55, 0.45 + 0.35 * Math.sin(age * 0.3 + i), Math.sin(ang) * 1.55);
                    crystal(g, p, 0.16, 0.34, 0x627CE8, a * 0.88, 2);
                }
            }
            case "visual:v23_phantom_sleep_mist" -> {
                // Dreamy swirling indigo-lavender Nightmare Star-Mist zone!
                shockRing(g, floor, radius, 0.14, 0xC6D6FF, 0x4E5FD4, a * 0.88, 32);
                shockRing(g, floor.add(0, 0.18, 0), radius * (0.45 + 0.55 * u), 0.10, 0xE8EEFF, 0x7A62E8, a * 0.78, 24);
                for (int i = 0; i < 6; i++) {
                    double ang = age * 0.18 + i * Math.TAU / 6.0;
                    double k = (age * 0.08 + i * 0.16) % 1.0;
                    Vec3 star = floor.add(Math.cos(ang) * radius * 0.65, 0.15 + k * 1.15, Math.sin(ang) * radius * 0.65);
                    crystal(g, star, 0.14, 0.22, 0xD8E2FF, Math.sin(k * Math.PI) * a, 2);
                }
            }
            case "visual:v23_phantom_nightmare_pop" -> {
                // Dramatic Nightmare Shatter burst when waking a sleeping enemy!
                shockRing(g, at, radius * u, 0.26, 0xFFF2FF, 0x8C58FF, a, 32);
                shockRing(g, at.add(0, 0.35, 0), radius * 0.68 * u, 0.16, 0xB8CCFF, 0x4A62D8, a * 0.92, 24);
                slashRibbon(g, at, new Vec3(0, 0, 1), new Vec3(1, 0, 0), radius * 0.72, 0.34, -2.2, 2.2, 0.35, 0xA878FF, 0xFFFFFF, a, 16);
                crystal(g, at.add(0, 0.3, 0), 0.28 * (1.0 - 0.4 * t), 0.58 * (1.0 - 0.3 * t), 0xE6D8FF, a, 2);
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
