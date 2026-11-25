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
    private static JsonObject read() {
        try (var reader = new InputStreamReader(Objects.requireNonNull(SkillPresentation.class.getResourceAsStream(
                "/assets/mobarena/player_actions.json"), "Missing built-in player action profiles"), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (java.io.IOException failure) { throw new IllegalStateException("Cannot read player action profiles", failure); }
    }
}
