package dev.mobarena.fullmod.data;

import com.google.gson.JsonObject;
import static dev.mobarena.fullmod.data.DataJson.*;

/** Authored 20 Hz action windows. Travel, charge and channel clocks retain their own lifetimes. */
public record FrameProfile(int windupTicks, int activeTicks, int recoveryTicks, int cancelableTicks,
                           int bufferTicks, double windupMoveSpeedMult, String interruptibleBy,
                           int interruptCooldownTicks, boolean earlyDash, String feedbackTier,
                           String soundFamily, String origin, String windupSource) {
    /** A missing profile selects the original timing of the action, including Bee Wardsting. */
    public static FrameProfile of(JsonObject skillOrWeapon) {
        if (skillOrWeapon == null || !skillOrWeapon.has("presentation")) return null;
        JsonObject presentation = obj(skillOrWeapon, "presentation");
        if (!presentation.has("frameProfile")) return null;
        JsonObject p = obj(presentation, "frameProfile");
        return new FrameProfile(integer(p, "windupTicks", 0), integer(p, "activeTicks", 1),
                integer(presentation, "castRecovery", 0), integer(p, "cancelableTicks", 0),
                integer(p, "bufferTicks", 0), num(p, "windupMoveSpeedMult", 1),
                str(p, "interruptibleBy", "NONE"), integer(p, "interruptCooldownTicks", 0),
                bool(p, "earlyDash", false), str(p, "feedbackTier", "normal"),
                str(p, "soundFamily", ""), str(p, "origin", "body"), str(p, "windupSource", "cast"));
    }
}
