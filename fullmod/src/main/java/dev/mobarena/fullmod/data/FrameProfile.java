package dev.mobarena.fullmod.data;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.engine.EngineClock;
import static dev.mobarena.fullmod.data.DataJson.*;

/**
 * Millisecond-native action frame profile with true dual-recovery
 * ({@code logicRecoveryMs} vs {@code animRecoveryMs}) and full backward compatibility
 * with legacy 20Hz tick-authored hero JSONs.
 */
public record FrameProfile(int windupTicks, int activeTicks, int recoveryTicks, int cancelableTicks,
                           int bufferTicks, double windupMoveSpeedMult, String interruptibleBy,
                           int interruptCooldownTicks, boolean earlyDash, String feedbackTier,
                           String soundFamily, String origin, String windupSource,
                           int windupMs, int activeMs, int logicRecoveryMs, int animRecoveryMs,
                           int cancelableMs, int bufferMs) {
    /** Backward-compatible 13-argument constructor deriving millisecond timelines from legacy 20Hz ticks. */
    public FrameProfile(int windupTicks, int activeTicks, int recoveryTicks, int cancelableTicks,
                        int bufferTicks, double windupMoveSpeedMult, String interruptibleBy,
                        int interruptCooldownTicks, boolean earlyDash, String feedbackTier,
                        String soundFamily, String origin, String windupSource) {
        this(windupTicks, activeTicks, recoveryTicks, cancelableTicks, bufferTicks, windupMoveSpeedMult,
                interruptibleBy, interruptCooldownTicks, earlyDash, feedbackTier, soundFamily, origin, windupSource,
                Math.max(0, windupTicks) * 50,
                Math.max(0, activeTicks) * 50,
                deriveLogicRecoveryMs(recoveryTicks, cancelableTicks),
                deriveAnimRecoveryMs(recoveryTicks, cancelableTicks),
                Math.max(0, cancelableTicks) * 50,
                Math.max(0, bufferTicks) * 50);
    }

    private static int deriveLogicRecoveryMs(int recoveryTicks, int cancelableTicks) {
        int recoveryMs = Math.max(0, recoveryTicks) * 50;
        return cancelableTicks > 0 ? Math.min(recoveryMs, 100) : recoveryMs;
    }

    private static int deriveAnimRecoveryMs(int recoveryTicks, int cancelableTicks) {
        int recoveryMs = Math.max(0, recoveryTicks) * 50;
        int cancelableMs = Math.max(0, cancelableTicks) * 50;
        return recoveryMs + cancelableMs;
    }

    /** Engine-tick windup duration at the active {@link EngineClock} TPS. */
    public int windupEngineTicks() { return EngineClock.msToTicks(windupMs); }

    /** Engine-tick active hit/release duration at the active {@link EngineClock} TPS. */
    public int activeEngineTicks() { return EngineClock.msToTicks(activeMs); }

    /** Engine-tick hard logic lock duration before movement/attacks/combos unlock. */
    public int logicRecoveryEngineTicks() { return EngineClock.msToTicks(logicRecoveryMs); }

    /** Engine-tick full visual follow-through recovery duration if not cancelled. */
    public int animRecoveryEngineTicks() { return EngineClock.msToTicks(animRecoveryMs); }

    /** Engine-tick cancelable tail duration at the active {@link EngineClock} TPS. */
    public int cancelableEngineTicks() { return EngineClock.msToTicks(cancelableMs); }

    /** Engine-tick input buffer window at the active {@link EngineClock} TPS. */
    public int bufferEngineTicks() { return EngineClock.msToTicks(bufferMs); }

    /** Total visual post-release animation duration in engine ticks ({@code active + animRecovery}). */
    public int totalAnimEngineTicks() {
        return Math.max(1, activeEngineTicks() + animRecoveryEngineTicks());
    }

    /** Engine-tick interrupt cooldown penalty at the active {@link EngineClock} TPS. */
    public int interruptCooldownEngineTicks() {
        return EngineClock.legacyTicksToEngine(interruptCooldownTicks);
    }

    /** A missing profile selects the original timing of the action, including Bee Wardsting. */
    public static FrameProfile of(JsonObject skillOrWeapon) {
        if (skillOrWeapon == null || !skillOrWeapon.has("presentation")) return null;
        JsonObject presentation = obj(skillOrWeapon, "presentation");
        if (!presentation.has("frameProfile")) return null;
        JsonObject p = obj(presentation, "frameProfile");

        int legacyWindup = Math.max(0, integer(p, "windupTicks", 0));
        int legacyActive = Math.max(0, integer(p, "activeTicks", 1));
        int legacyRecovery = Math.max(0, integer(presentation, "castRecovery", 0));
        int legacyCancelable = Math.max(0, integer(p, "cancelableTicks", 0));
        int legacyBuffer = Math.max(0, integer(p, "bufferTicks", 0));

        int windupMs = p.has("windupMs") ? Math.max(0, integer(p, "windupMs", 0)) : legacyWindup * 50;
        int activeMs = p.has("activeMs") ? Math.max(0, integer(p, "activeMs", 50)) : legacyActive * 50;
        // A charged dash can take longer (horse) or less time (panda) than a tap.
        // End its active phase on arrival, keeping both authored recovery windows intact.
        if (skillOrWeapon.has("_castScale") && skillOrWeapon.has("travel")
                && "line".equals(str(obj(skillOrWeapon, "travel"), "impact", ""))
                && obj(skillOrWeapon, "area").has("chargeGeometry")) {
            legacyActive = SkillShapeGeometry.travelTicks(skillOrWeapon,
                    num(skillOrWeapon, "_castScale", 1), legacyActive);
            activeMs = legacyActive * 50;
        }
        int cancelableMs = p.has("cancelableMs") ? Math.max(0, integer(p, "cancelableMs", 0)) : legacyCancelable * 50;
        int bufferMs = p.has("bufferMs") ? Math.max(0, integer(p, "bufferMs", 0)) : legacyBuffer * 50;

        int logicRecoveryMs;
        if (p.has("logicRecoveryMs")) logicRecoveryMs = Math.max(0, integer(p, "logicRecoveryMs", 0));
        else if (presentation.has("logicRecoveryMs")) logicRecoveryMs = Math.max(0, integer(presentation, "logicRecoveryMs", 0));
        else logicRecoveryMs = deriveLogicRecoveryMs(legacyRecovery, legacyCancelable);

        int animRecoveryMs;
        if (p.has("animRecoveryMs")) animRecoveryMs = Math.max(logicRecoveryMs, integer(p, "animRecoveryMs", logicRecoveryMs));
        else if (presentation.has("animRecoveryMs")) animRecoveryMs = Math.max(logicRecoveryMs, integer(presentation, "animRecoveryMs", logicRecoveryMs));
        else animRecoveryMs = Math.max(logicRecoveryMs, legacyRecovery * 50 + cancelableMs);

        return new FrameProfile(legacyWindup, legacyActive, legacyRecovery, legacyCancelable, legacyBuffer,
                num(p, "windupMoveSpeedMult", 1),
                str(p, "interruptibleBy", "NONE"),
                integer(p, "interruptCooldownTicks", 0),
                bool(p, "earlyDash", false),
                str(p, "feedbackTier", "normal"),
                str(p, "soundFamily", ""),
                str(p, "origin", "body"),
                str(p, "windupSource", "cast"),
                windupMs, activeMs, logicRecoveryMs, animRecoveryMs, cancelableMs, bufferMs);
    }
}
