package dev.mobarena.fullmod.vfx.presets;

/** Routes legacy visual layers only. Gameplay, sound and animation events remain independent. */
public final class AuthoredVfx {
    private AuthoredVfx() {}

    public static boolean owns(String hero) {
        if (hero == null || hero.isEmpty()) return false;
        return "wither_skeleton".equals(hero)
                || RosterVfx.enabled("ender_dragon_grounded".equals(hero) ? "ender_dragon" : hero);
    }

    /** Dedicated clips use hero/action IDs. Shared templates use the actor's appearance. */
    public static boolean ownsClip(String clip, String appearance) {
        if (owns(appearance)) return true;
        int slash = clip == null ? -1 : clip.indexOf('/');
        return slash > 0 && owns(clip.substring(0, slash));
    }
}
