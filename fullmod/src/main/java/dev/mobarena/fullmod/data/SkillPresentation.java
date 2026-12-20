package dev.mobarena.fullmod.data;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import static dev.mobarena.fullmod.data.DataJson.*;

/** Server and client share built-in clip durations without loading any client-only model classes. */
public final class SkillPresentation {
    private static final JsonObject DEFAULTS = read();
    private SkillPresentation() {}

    public static int duration(String hero, String id, JsonObject skill) {
        JsonObject presentation = obj(skill, "presentation"), animation = obj(presentation, "animation");
        JsonObject binding = obj(obj(obj(DEFAULTS, "skills"), hero), id);
        return Math.clamp(integer(presentation, "animationTicks", integer(animation, "duration", integer(binding, "duration", 18))), 2, 120);
    }
    public static boolean castTiming(JsonObject skill) {
        JsonObject presentation = obj(skill, "presentation");
        return presentation.has("castWindup") || presentation.has("castRecovery");
    }
    /** Existing charge, channel and delayed areas already own their wait; never add a second windup. */
    public static int castWindup(JsonObject skill) {
        if (selfCleanse(skill) || !obj(skill,"charge").isEmpty() || !obj(skill,"channel").isEmpty()
                || integer(obj(skill,"area"),"delay",0)>0) return 0;
        return Math.clamp(integer(obj(skill,"presentation"),"castWindup",0),0,40);
    }
    public static boolean selfCleanse(JsonObject skill) {
        JsonObject area = obj(skill,"area");
        if (!obj(skill,"charge").isEmpty() || !obj(skill,"channel").isEmpty() || skill.has("travel")
                || num(skill,"delay",0)>0 || num(area,"delay",0)>0 || area.has("aura")
                || java.util.Set.of("ground","lock","projectile","path").contains(str(area,"anchor","fixed"))) return false;
        return array(skill,"effects").asList().stream().anyMatch(row -> row.isJsonObject()
                && str(row.getAsJsonObject(),"type","").equals("cleanse")
                && !row.getAsJsonObject().has("allyRadius")
                && str(row.getAsJsonObject(),"target","self").equals("self")
                && java.util.Set.of("control","debuff","all").contains(str(row.getAsJsonObject(),"key","debuff"))
                && !bool(row.getAsJsonObject(),"firstPulse",false) && !bool(row.getAsJsonObject(),"finishOnly",false)
                && !bool(row.getAsJsonObject(),"requireHit",false) && num(row.getAsJsonObject(),"delay",0)<=0
                && str(obj(row.getAsJsonObject(),"condition"),"type","always").equals("always"));
    }
    public static int castRecovery(JsonObject skill) {
        return Math.clamp(integer(obj(skill,"presentation"),"castRecovery",6),0,40);
    }
    public static boolean releaseAim(JsonObject skill) {
        return str(obj(skill,"presentation"),"castAim","accept").equals("release");
    }
    private static JsonObject read() {
        try (var reader = new InputStreamReader(Objects.requireNonNull(SkillPresentation.class.getResourceAsStream(
                "/assets/mobarena/player_actions.json"), "Missing built-in player action profiles"), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (java.io.IOException failure) { throw new IllegalStateException("Cannot read player action profiles", failure); }
    }
}
