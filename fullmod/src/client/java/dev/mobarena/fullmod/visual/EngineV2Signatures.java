package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.visual.ExpansionVisualsA.Shot;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/** Confirmed GPU VFX renderer for all Engine V2 (0.23.0 A+ 52-hero refactor) visual events. */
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
                 "visual:v23_creaking_heart", "visual:v23_wither_eclipse",
                 "visual:v23_ghast_bell", "visual:v23_ghast_ritual_stance", "visual:v23_ghast_mortar_warn",
                 "visual:v23_evoker_soldier", "visual:v23_zombie_grave", "visual:v23_cave_tripwire",
                 "visual:v23_drowned_phantom", "visual:v23_husk_quicksand", "visual:v23_husk_sandstorm",
                 "visual:v23_bee_flower", "visual:v23_bee_hive",
                 "visual:v23_witch_puddle_toxic", "visual:v23_witch_puddle_frost", "visual:v23_witch_puddle_nectar",
                 "visual:v23_witch_cauldron", "visual:v23_giant_door", "visual:v23_breeze_windwall",
                 "visual:v23_elder_bullet_time", "visual:v23_golem_anti_dash", "visual:v23_golem_drop_warn",
                 "visual:v23_horse_saddle", "visual:v23_rider_lightning_ring" -> true;
            default -> false;
        };
    }

    static boolean followsActor(String id) {
        return switch (id) {
            case "visual:v23_shulker_box", "visual:v23_blaze_overheat", "visual:v23_wither_eclipse",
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
        int body = primaryColor(id);
        int light = lightColor(body);
        double u = easeOut(t);
        if (beam(id)) {
            Vec3 end = at.add(data);
            double width = id.contains("fusion") || id.contains("sonic") || id.contains("corridor")
                    || id.contains("highway") || id.contains("berserk") || id.contains("carpet") ? .19 : .085;
            g.line(at, end, width, tint(body, a * .62));
            g.line(at, end, width * .36, tint(light, a));
            if (id.contains("warn")) {
                g.ring(end, UP, .65, .04, tint(light, a * .85), 18);
            } else {
                Vec3 head = at.lerp(end, unit(t * 1.8));
                crystal(g, head, width * 1.4, width * 2.4, light, a * .9, 1);
            }
            return;
        }
        // Directional wall/shield/cone visuals
        if (id.equals("visual:v23_giant_door") || id.equals("visual:v23_breeze_windwall")) {
            Vec3 dir = flatDir(data);
            Vec3 side = rightOf(dir);
            double halfW = Math.clamp(data.horizontalDistance() * 0.5, 1.2, 2.6);
            Vec3 a1 = at.add(side.scale(-halfW)).add(0, -0.8, 0);
            Vec3 b1 = at.add(side.scale(halfW)).add(0, -0.8, 0);
            Vec3 c1 = b1.add(0, 2.3, 0);
            Vec3 d1 = a1.add(0, 2.3, 0);
            g.surface(a1, b1, c1, d1, tint(body, a * .42), 0);
            g.line(a1, b1, .06, tint(light, a));
            g.line(c1, d1, .06, tint(light, a));
            g.line(a1, d1, .05, tint(light, a));
            g.line(b1, c1, .05, tint(light, a));
            return;
        }
        if (id.equals("visual:v23_cave_petrify_cone")) {
            Vec3 dir = flatDir(data);
            double r = Math.clamp(data.horizontalDistance(), 2.5, 8.0);
            shockArc(g, at.add(0, 0.12, 0), dir, rightOf(dir), r * u, Math.toRadians(40), .09, light, body, a, 16);
            return;
        }
        // Anchor crystals / prisms / cores / areas / warnings
        double radius = Math.clamp(data.x > 0.05 ? data.x : 1.6, 0.5, 12.0);
        Vec3 floor = at.add(0, 0.08, 0);
        if (id.equals("visual:v23_shulker_core") || id.equals("visual:v23_guardian_prism")
                || id.equals("visual:v23_creaking_heart") || id.equals("visual:v23_evoker_soldier")
                || id.equals("visual:v23_ghast_bell") || id.equals("visual:v23_bee_flower")
                || id.equals("visual:v23_bee_hive") || id.equals("visual:v23_horse_saddle")) {
            Vec3 bob = at.add(0, 0.25 + 0.12 * Math.sin(age * 0.22), 0);
            crystal(g, bob, 0.28, 0.56, body, a * 0.92, 1);
            g.ring(floor, UP, radius, .042, tint(light, a * 0.72), 28);
            return;
        }
        if (id.endsWith("_warn")) {
            g.ring(floor, UP, radius, .052, tint(light, a * .88), 36);
            g.ring(floor, UP, Math.max(0.15, radius * (1 - t)), .07, tint(body, a), 30);
            return;
        }
        // General persistent domain or impact shockwave
        double ringR = persistent(id) ? radius : radius * (0.25 + 0.75 * u);
        shockRing(g, floor, ringR, persistent(id) ? .055 : .11, light, body, a * (persistent(id) ? .68 : .95), 36);
        if (persistent(id)) {
            g.ring(floor.add(0, 0.04, 0), UP, ringR * 0.65, .03, tint(body, a * .45), 24);
        } else {
            var shot = new Shot(g, at, new Vec3(0, 0, 1), age, t, a, radius);
            shot.chips(at, 6, radius * 0.75, body, light);
        }
    }
}
