package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.client.HeroAppearance;
import dev.mobarena.fullmod.client.rig.RigSocketRegistry;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Resolves true anatomical emitter sockets per hero & skill (Spider abdomen spinneret,
 * gun muzzle, mouth/iris, melee weapon tip, throwing hand) instead of defaulting to front-center chest.
 */
final class SocketOrigins {
    private SocketOrigins() {}

    /** True when the given beam/projectile/lob visual originates directly from the caster's body/weapon. */
    static boolean snapsOrigin(String kind) {
        if (kind == null) return false;
        return switch (kind) {
            // Spiders (spinnerets & fangs)
            case "visual:v23_cave_fang", "visual:v23_cave_mire_lob",
                 "visual:v23_jockey_web_line", "visual:v23_jockey_arrow", "visual:v23_jockey_net",
            // Mouth / Eye-iris emitters
                 "visual:v23_guardian_laser", "visual:v23_guardian_laser_live", "visual:v23_guardian_laser_prism",
                 "visual:v23_guardian_fusion", "visual:v23_guardian_refract",
                 "visual:v23_ghast_fireball", "visual:v23_ghast_double_volley", "visual:v23_ghast_mortar_launch",
                 "visual:v23_blaze_salvo", "visual:v23_wither_blue_skull", "visual:v23_silverfish_bolt",
                 "visual:v23_zoglin_roar",
            // Gunners / Bow / Blowgun / Flintlocks
                 "visual:v20_sun_cast", "visual:v20_toxic_dart", "visual:v20_prism_cast",
                 "visual:v20_frost_chain", "visual:v20_hiss",
                 "visual:v23_bogged_vine", "visual:v23_parched_sand_wave",
            // Bee stinger
                 "visual:v23_bee_sting", "visual:v23_bee_hive_lob",
            // Throwing hands / Staffs / Chest
                 "visual:v23_witch_vial_toxic", "visual:v23_witch_vial_frost", "visual:v23_witch_vial_nectar",
                 "visual:v23_villager_tether", "visual:v23_villager_tether_live",
                 "visual:v23_warden_sonic", "visual:v23_breeze_charge_lob",
                 "visual:v23_phantom_sleep_lob", "visual:v23_husk_sand_lob",
                 "visual:v23_horse_hook", "visual:v23_horse_hook_live", "visual:v23_horse_hook_flight", "visual:v23_horse_saddle_lob",
                 "visual:v23_nautilus_hook", "visual:v23_nautilus_hook_live", "visual:v23_nautilus_hook_flight",
            // Armed melee weapon tips (wither_riposte stays fixed on server lunge line so counter swing doesn't jitter it!)
                 "visual:v23_drowned_stab", "visual:v23_drowned_harpoon" -> true;
            default -> false;
        };
    }

    /** Resolves the live anatomical socket world position for {@code actor}, falling back cleanly if unavailable. */
    static Vec3 resolve(Entity actor, String kind, float partial, Vec3 fallback) {
        if (!(actor instanceof LivingEntity living)) return fallback;
        int id = actor.getId();
        String hero = HeroAppearance.all().getOrDefault(id, "");

        // 1. Spider abdomen spinnerets & venom fangs!
        if ("visual:v23_cave_fang".equals(kind)) {
            Vec3 lf = RigSocketRegistry.position(id, RigSocketRegistry.LEFT_FANG, partial);
            Vec3 rf = RigSocketRegistry.position(id, RigSocketRegistry.RIGHT_FANG, partial);
            if (lf != null && rf != null) return lf.lerp(rf, 0.5);
            if (lf != null) return lf;
        }
        if (kind.contains("jockey_web") || kind.contains("jockey_net") || kind.equals("visual:v23_cave_mire_lob")
                || kind.equals("visual:v23_bee_sting") || kind.equals("visual:v23_bee_hive_lob")) {
            Vec3 spin = RigSocketRegistry.position(id, RigSocketRegistry.SPINNERET, partial);
            if (spin != null) return spin;
        }

        // 2. Mouth / Eye-iris emitters (Ghast, Guardian, Elder Guardian, Blaze, Wither, Dragon, Creeper)
        if (kind.contains("guardian_") || kind.contains("ghast_") || kind.contains("blaze_salvo")
                || kind.contains("wither_blue") || kind.contains("silverfish_bolt")
                || kind.contains("zoglin_roar") || kind.equals("visual:v20_hiss")) {
            Vec3 mouth = RigSocketRegistry.position(id, RigSocketRegistry.MOUTH, partial);
            if (mouth != null) return mouth;
            Vec3 head = RigSocketRegistry.position(id, RigSocketRegistry.HEAD, partial);
            if (head != null) return head;
        }

        // 3. Warden sonic chest / core
        if (kind.equals("visual:v23_warden_sonic") || kind.equals("visual:v23_breeze_charge_lob")) {
            Vec3 chest = RigSocketRegistry.position(id, RigSocketRegistry.CHEST, partial);
            if (chest != null) return chest;
        }

        // 4. Gunners / Archers / Melee Weapon Tips (Pillager cannon/muzzle, Parched flintlocks, Bogged blowgun,
        //    Illusioner/Skeleton/Stray/Spider Jockey bow, Drowned trident, Wither Skeleton sword, Nautilus anchor)
        if (kind.startsWith("visual:v20_") || kind.contains("jockey_arrow")
                || kind.contains("drowned_") || kind.contains("wither_riposte")
                || kind.contains("bogged_") || kind.contains("parched_")) {
            Vec3 tip = RigSocketRegistry.position(id, RigSocketRegistry.WEAPON_TIP, partial);
            if (tip != null) return tip;
        }

        // 5. Hand-thrown vials, hooks, saddles, tethers
        if (kind.contains("witch_vial") || kind.contains("villager_tether") || kind.contains("horse_")
                || kind.contains("nautilus_") || kind.contains("husk_sand_lob") || kind.contains("phantom_sleep_lob")) {
            Vec3 rh = RigSocketRegistry.position(id, RigSocketRegistry.RIGHT_HAND, partial);
            if (rh != null) return rh;
            Vec3 mouth = RigSocketRegistry.position(id, RigSocketRegistry.MOUTH, partial);
            if (mouth != null) return mouth;
        }

        // Default graceful fallback by hero rig class
        if ("spider".equals(hero) || "cave_spider".equals(hero)) {
            Vec3 spin = RigSocketRegistry.position(id, RigSocketRegistry.SPINNERET, partial);
            if (spin != null) return spin;
        }
        Vec3 tip = RigSocketRegistry.position(id, RigSocketRegistry.WEAPON_TIP, partial);
        if (tip != null) return tip;
        Vec3 rh = RigSocketRegistry.position(id, RigSocketRegistry.RIGHT_HAND, partial);
        return rh != null ? rh : fallback;
    }
}
