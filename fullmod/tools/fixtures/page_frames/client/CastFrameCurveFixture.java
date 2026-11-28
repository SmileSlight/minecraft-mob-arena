package dev.mobarena.fullmod.client;

import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.FrameProfile;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** Sample the client's actual pose clock at quarter ticks around server windup/contact/recovery boundaries. */
public final class CastFrameCurveFixture {
    private static int checks;

    private static void check(String id, boolean ok, String reason) {
        checks++;
        if (!ok) throw new AssertionError(id + ": " + reason);
    }

    private static boolean near(float a, float b) { return Math.abs(a - b) < .0001F; }

    public static void main(String[] args) throws Exception {
        int casts = 0;
        var resource = CastFrameCurveFixture.class.getResourceAsStream("/data/mobarena/mobarena/catalog/default.json");
        if (resource == null) throw new IllegalStateException("Missing built catalog");
        try (var reader = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
            var heroes = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("professions");
            for (var hero : heroes.entrySet()) {
                var skills = hero.getValue().getAsJsonObject().getAsJsonObject("skills");
                for (var entry : skills.entrySet()) {
                    var skill = entry.getValue().getAsJsonObject();
                    var profile = FrameProfile.of(skill);
                    String trigger = skill.get("trigger").getAsString();
                    if (profile == null || (!trigger.equals("cast") && !trigger.equals("variant"))) continue;
                    String id = hero.getKey() + "/" + entry.getKey();
                    int windup = profile.windupTicks();
                    int post = profile.activeTicks() + profile.recoveryTicks() + profile.cancelableTicks();
                    for (boolean beforeContact : new boolean[]{true, false}) {
                        int duration = beforeContact ? windup : post;
                        if (duration == 0) continue;
                        float last = -1;
                        for (int quarter = 0; quarter <= duration * 4; quarter++) {
                            float phase = CastFrames.phase(profile, beforeContact, quarter / 4., duration);
                            check(id, phase >= last && phase >= 0 && phase <= 1.0001F, "pose time jumped backwards");
                            float drive = CastFrames.stroke(phase), weight = CastFrames.weight(phase);
                            check(id, Float.isFinite(drive) && weight >= 0 && weight <= 1, "invalid pose blend");
                            last = phase;
                        }
                    }
                    float contact = CastFrames.phase(profile, false, 0, post);
                    float tail = CastFrames.phase(profile, false, post, post);
                    check(id, near(CastFrames.stroke(contact), 1), "contact missed its strike pose");
                    check(id, near(CastFrames.stroke(tail), 0) && near(CastFrames.weight(tail), 0),
                            "recovery left the actor posed");
                    casts++;
                }
            }
        }
        check("catalog", casts == 68, "revised cast/variant coverage differs");
        System.out.printf("CastFrameCurveFixture PASS: %d skill clips, %d assertions%n", casts, checks);
    }
}
