package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientRoster;

/** A skill's targeting data describes a path, not the current animation phase. */
final class ProjectilePresentation {
    private ProjectilePresentation() {}

    static boolean mobile(JsonObject area) {
        String anchor = ClientRoster.string(area, "anchor", "");
        return anchor.equals("projectile") || anchor.equals("path") || ClientRoster.flag(area, "_regionProjectile");
    }

    static boolean flight(int phase, JsonObject area, boolean warning) {
        return !warning && (phase == Wire.CUE_PROJECTILE || phase == Wire.CUE_FIELD_START && mobile(area));
    }

    static boolean suppressCast(int phase, int flags, JsonObject area, boolean live, boolean released) {
        // A paired region owns its geometry even after collision. A CAST often lasts longer
        // than the flight, especially for a point-blank shot. Keep actual detonation cues.
        return phase == Wire.CUE_CAST && (flags & Wire.CUE_TERMINAL) == 0
                && (live || released || mobile(area));
    }

    static boolean powderTrail(String hero, String skill, JsonObject definition) {
        return hero.equals("pillager") && skill.equals("powder_bolt") && ClientRoster.flag(definition, "_dragged");
    }
}
