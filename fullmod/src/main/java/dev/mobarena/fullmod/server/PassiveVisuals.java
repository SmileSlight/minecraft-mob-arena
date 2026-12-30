package dev.mobarena.fullmod.server;

import java.util.LinkedHashMap;

/** Presentation policy for confirmed server actions. Per combat instance, never shared by
 * two casters. Does not hold entities, amend gameplay statuses or create a new damage event. */
final class PassiveVisuals {
    private record Contact(String skill, int recipient) {}
    private final LinkedHashMap<Contact, Long> seen = new LinkedHashMap<>();

    /** A damage event and a mark/root on the same victim may describe one proc. Multi-target
     * casts still get feedback on each recipient. Paused/replaced match clocks can go backwards. */
    boolean admit(String skill, int recipient, long now, int interval) {
        Contact key = new Contact(skill, recipient);
        Long previous = seen.get(key);
        if (previous != null && now >= previous && now - previous < interval) return false;
        if (previous == null && seen.size() >= 128) seen.pollFirstEntry();
        seen.putLast(key, now);
        return true;
    }

    boolean alreadySent(String skill, int recipient, long now) {
        Long tick = seen.get(new Contact(skill, recipient));
        return tick != null && tick == now;
    }

    // The gameplay "passive" bit also governs dispels, immunities and periodic effects.
    // Bind only known indicators produced OUTSIDE the ordinary skill/area routes.
    static boolean indicator(String hero, String key) {
        return switch (key) {
            case EngineV2Mechanics.STATUS_PRISM_BRAND -> hero.equals("guardian");
            case EngineV2Mechanics.STATUS_ELDER_FATIGUE -> hero.equals("elder_guardian");
            case SixHeroReworkMechanics.STRAY_BLIGHT -> hero.equals("stray");
            case "magma_split_stasis_v19" -> hero.equals("magma_cube");
            case "root" -> hero.equals("zombie_nautilus");
            case "enderman_offended_060" -> hero.equals("enderman");
            case SixHeroReworkMechanics.ILLUSION_SPEAR -> hero.equals("illusioner");
            case SixHeroReworkMechanics.BOGGED_VENOM -> hero.equals("bogged");
            case "poison" -> hero.equals("cave_spider");
            case V8RoleERuntime.SPIDER_AMBUSH -> hero.equals("spider");
            case "panda_tai_chi_v6" -> hero.equals("panda");
            case SixHeroReworkMechanics.VOLI_STORM -> hero.equals("charged_creeper");
            case V8RoleERuntime.HORSE_FRACTURE -> hero.equals("skeleton_horse_rider");
            case EngineV2Mechanics.STATUS_PHANTOM_MARK -> hero.equals("phantom");
            case "sculk_echo" -> hero.equals("warden");
            case "wither" -> hero.equals("wither");
            case "haste" -> hero.equals("zombie_horse");
            case "silence" -> hero.equals("vex");
            case "pillager_finale_stride" -> hero.equals("pillager");
            case EngineV2Mechanics.STATUS_VIND_BLEED, EngineV2Mechanics.STATUS_VIND_FURY -> hero.equals("vindicator");
            case "zoglin_bleed_v23" -> hero.equals("zoglin");
            case "zombified_piglin_grudge" -> hero.equals("zombified_piglin");
            default -> false;
        };
    }

    static boolean eligibleLayer(String key, boolean passive) {
        // Panda's ordinary hurt trigger already has a cue. The active grove also adds stacks.
        if (key.equals("panda_tai_chi_v6")) return !passive;
        // These marks are also applied by active abilities with the gameplay passive bit off.
        return passive || key.equals(SixHeroReworkMechanics.ILLUSION_SPEAR)
                || key.equals("poison") || key.equals("sculk_echo") || key.equals("wither")
                || key.equals("zombified_piglin_grudge");
    }

    static boolean ownerOnly(String key, boolean privateMark) {
        return privateMark || key.equals(V8RoleERuntime.SPIDER_AMBUSH) || key.equals("pillager_finale_stride");
    }

    /** Catalogue entries which supplement their hero's main passive. Use their own
     * visuals only when the additional effect actually changes a live resource or layer. */
    static boolean auxiliary(String hero, String skill) {
        return switch (hero) {
            case "blaze" -> skill.equals("heat_indicator_v6");
            case "enderman" -> skill.equals("rift_return");
            case "piglin" -> skill.equals("credit_return");
            case "piglin_brute" -> skill.equals("anger_hurt") || skill.equals("full_anger");
            case "zombie" -> skill.equals("rot_resilience");
            case "zombified_piglin" -> skill.equals("feud_return") || skill.equals("feud_pursuit");
            default -> false;
        };
    }

    static boolean statusOwnsProc(String hero, String skill) {
        // The confirmed stack already carries the signal. A subsequent resource refund or
        // duration refresh in the same skill must never publish a second, potentially private mark.
        return hero.equals("enderman") && skill.equals("gaze")
                || hero.equals("cave_spider") && skill.equals("poison")
                || hero.equals("charged_creeper") && skill.equals("relentless_storm")
                || hero.equals("warden") && skill.equals("vibration")
                || hero.equals("zombified_piglin") && skill.equals("feud")
                // A real stance transition emits silverfish_burrow. A pulse can grant haste
                // even if combat prevented burrowing, so cannot indicate a new stance.
                || hero.equals("silverfish") && skill.equals("hide");
    }

    static boolean rose(String key, int before, int after) {
        // On the third brand the prism immediately shatters. The dedicated brand_pop owns that burst.
        return after > before && (!EngineV2Mechanics.STATUS_PRISM_BRAND.equals(key) || after < 3);
    }

    static String impactId(String hero, String passiveId, String skill, boolean existingSkill) {
        if (existingSkill || !"passive".equals(skill) || "wither_skeleton".equals(hero)
                || passiveId == null || passiveId.isBlank()) return skill;
        // Some native handlers label a hit "passive" while the catalogue uses a named entry.
        // Preserve the combat attribution and remap only the outgoing visual packet.
        return passiveId;
    }

    static boolean showDamageProc(String hero, String passiveId, String skill, boolean area) {
        // A field or explicit pop/ricochet already owns the burst. The confirmed hit spark
        // remains independent, even when no extra passive pulse should be drawn.
        return !area && !passiveId.isEmpty() && passiveId.equals(skill) && switch (hero) {
            case "wither_skeleton", "stray", "parched", "evoker", "wither", "killer_rabbit" -> false;
            default -> true;
        };
    }
}
