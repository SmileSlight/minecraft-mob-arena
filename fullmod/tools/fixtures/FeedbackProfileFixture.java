import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.FeedbackProfile;
import java.nio.file.Files;
import java.nio.file.Path;

/** Pure focused fixture: hostile hot-reload values and partial weapon/skill inheritance. */
public final class FeedbackProfileFixture {
    private static JsonObject json(String text) { return JsonParser.parseString(text).getAsJsonObject(); }
    private static void require(boolean value, String message) { if (!value) throw new AssertionError(message); }
    private static void reject(String feedback) {
        try { FeedbackProfile.validate(json("{\"presentation\":{\"feedback\":" + feedback + "}}"), "fixture"); }
        catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Accepted unsafe feedback: " + feedback);
    }
    public static void main(String[] args) throws Exception {
        for (String alias : new String[]{"humanoid", "melee", "ranged", "caster", "tank", "monster"})
            FeedbackProfile.validate(json("{\"presentation\":{\"feedback\":{\"archetype\":\"" + alias + "\"}}}"), "fixture");
        reject("{\"hitstopMs\":121}"); reject("{\"hitstopMs\":4.5}"); reject("{\"hitstopMs\":\"60\"}");
        reject("{\"cameraShake\":{\"amplitude\":0.36}}"); reject("{\"cameraShake\":{\"durationMs\":251}}");
        reject("{\"soundLayers\":{\"pitchVariance\":[1.08,0.92]}}"); reject("{\"soundLayers\":{\"pitchVariance\":[0.5,1.08]}}");
        reject("{\"hitFlash\":{\"color\":\"red\"}}"); reject("{\"groundAnchor\":{\"decalDurationMs\":1001}}");
        reject("{\"soundLayers\":{\"cast\":\"../../bad\"}}"); reject("{\"cameraShkae\":{}}"); reject("{\"archetype\":\"unknown\"}");
        var hero = json("{\"presentation\":{\"hurtProfile\":\"floating_hover\",\"feedback\":{\"archetype\":\"tank\",\"hitstopMs\":75,\"cameraShake\":{\"amplitude\":0.2,\"durationMs\":180}}}}");
        var weapon = json("{\"presentation\":{\"feedback\":{\"hitstopMs\":10,\"cameraShake\":{\"durationMs\":0}}}}");
        var merged = FeedbackProfile.read(hero, weapon);
        require(merged.hurtProfile().equals("floating_hover") && merged.archetype().equals("heavy"), "hero adaptation inheritance");
        require(merged.hitstopMs() == 10 && merged.cameraShake().durationMs() == 0 && merged.cameraShake().amplitude() == .2, "partial nested override");
        require(FeedbackProfile.read(hero).hitstopMs() == 75, "merge must not mutate catalog");
        if (args.length > 0) {
            var heroes = json(Files.readString(Path.of(args[0]))).getAsJsonObject("professions");
            require(heroes.size() == 34, "v7 requires 34 hero presentation profiles");
            for (var entry : heroes.entrySet()) {
                var definition = entry.getValue().getAsJsonObject();
                FeedbackProfile.validate(definition, entry.getKey());
                FeedbackProfile.read(definition, definition.getAsJsonObject("weapon"));
                for (var skill : definition.getAsJsonObject("skills").entrySet()) {
                    FeedbackProfile.validate(skill.getValue().getAsJsonObject(), entry.getKey() + "." + skill.getKey());
                    FeedbackProfile.read(definition, skill.getValue().getAsJsonObject());
                }
            }
            System.out.println("FeedbackProfileFixture: all 34 authored hero/weapon/skill profiles resolved");
        }
        System.out.println("FeedbackProfileFixture: aliases, bounded types, inheritance and immutable reload passed");
    }
}
