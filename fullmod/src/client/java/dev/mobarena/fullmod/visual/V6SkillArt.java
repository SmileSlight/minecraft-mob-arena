package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.client.MatchClient;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientRoster;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Authored meshes and costume attachments projected onto the server's cast lifecycle. */
public final class V6SkillArt {
    private record Form(int serial, String hero, String style, float weight, long start, int duration, boolean windingUp) {}

    private static final JsonObject ART = load();
    private static final JsonObject SKILLS = ClientRoster.object(ART, "skills");
    private static final JsonObject VISUALS = ClientRoster.object(ART, "visuals");
    private static final JsonObject STATUSES = ClientRoster.object(ART, "statuses");
    private static final Set<String> OBJECTS = kinds("objects");
    private static final Set<String> SHIELDS = kinds("shields");
    private static final Set<String> SUMMONS = kinds("summons");
    private static final Map<Integer, Form> FORMS = new HashMap<>();
    private static ClientLevel timeline;

    private V6SkillArt() {}

    static JsonObject profile(String hero, String skill) {
        return ClientRoster.object(ClientRoster.object(SKILLS, hero), skill);
    }

    static String object(String kind) {
        return OBJECTS.contains(kind) ? "fx/v6/object/" + kind : "fx/object/" + kind;
    }

    static boolean shield(String kind) { return SHIELDS.contains(kind); }
    static boolean summon(String hero) { return SUMMONS.contains(hero); }

    static JsonObject visual(String kind) { return ClientRoster.object(VISUALS, kind); }
    static String statusPlacement(String id) { return ClientRoster.string(STATUSES, id, ""); }

    static boolean hasHero(String hero) {
        return SKILLS.has(hero);
    }

    static void clear() {
        FORMS.clear();
        timeline = Minecraft.getInstance().level;
    }

    static void clear(int actor) {
        FORMS.remove(actor);
    }

    static void tick(ClientLevel level, long now) {
        if (timeline != level) clear();
        FORMS.values().removeIf(form -> now - form.start >= form.duration);
    }

    static void cue(Wire.Cue cue, String hero, String skill, ClientLevel level) {
        if (timeline != level) clear();
        if (level == null || skill.isEmpty()) return;
        if (cue.phase() == Wire.CUE_CANCEL) {
            var prior = FORMS.get(cue.actor());
            if (prior != null && prior.serial == cue.serial() && prior.windingUp) FORMS.remove(cue.actor());
            return;
        }
        boolean preparing = cue.phase() == Wire.CUE_WINDUP;
        if ((cue.flags() & Wire.CUE_TERMINAL) != 0) return;
        if (!preparing && cue.phase() != Wire.CUE_CAST) return;
        var style = profile(hero, skill);
        if (style.isEmpty() || cue.duration() <= 0) return;
        int duration = Math.min(12000 * dev.mobarena.fullmod.engine.EngineClock.scale(level), cue.duration());
        FORMS.put(cue.actor(), new Form(cue.serial(), hero, ClientRoster.string(style, "form", ""),
                (float)ClientRoster.number(style, "weight", .6), MatchClient.gameTime(level.getGameTime()), duration, preparing));
    }

    public static void poseCostume(ModelPart root, int actor, float castWeight) {
        var form = FORMS.get(actor);
        if (form == null || timeline == null || !root.hasChild("body")) return;
        float phase = (MatchClient.gameTime(timeline.getGameTime()) - form.start + .5f) / form.duration;
        if (phase < 0 || phase >= 1) return;
        float weight = form.weight * (form.windingUp ? .22f + .78f * phase
                : Math.max(castWeight, (float)Math.sin(Math.PI * phase)));
        var body = root.getChild("body");
        ModelPart head = root.hasChild("head") ? root.getChild("head") : null;
        switch (form.style) {
            case "spread" -> {
                body.xRot += .08f * weight;
                pair(body, "ornament", -.44f, .52f, .78f, weight);
                tilt(body, "tail_base", -.48f, weight);
            }
            case "brace" -> {
                body.xRot += .095f * weight;
                pair(body, "ornament", -.19f, -.22f, -.32f, weight);
                pair(body, "cell", 0, .34f, .21f, weight);
                tilt(root, "head", .23f, weight);
            }
            case "reach" -> {
                body.xRot += .065f * weight;
                pair(body, "ornament", -.23f, .16f, .25f, weight);
                tilt(body, "tail_base", .28f, weight);
                tilt(root, "head", -.18f, weight);
            }
            case "charge" -> {
                body.xRot -= .09f * weight;
                pair(body, "ornament", -.34f, .31f, .41f, weight);
                pair(body, "cell", -.18f, .41f, .30f, weight);
                for (int i = 0; i < 4; i++) {
                    pair(body, "torch", "_" + i, -.20f, .11f * (i + 1), .30f, weight);
                    arms(root, "socket", i, 0, .28f, weight);
                }
            }
            case "swing" -> {
                pair(body, "ornament", -.18f, .24f, .22f, weight);
                tilt(body, "quiver", -.22f, weight);
                tilt(body, "tail_base", -.19f, weight);
            }
            default -> { }
        }
        switch (form.hero) {
            case "bee", "phantom", "ender_dragon", "chicken_jockey" ->
                    pair(body, "ornament", -.17f, 0, .22f * (float)Math.sin(phase * Math.PI * 4), weight);
            case "ravager", "killer_rabbit", "spider", "cave_spider" -> {
                if (head != null) tilt(head, "jaw", .69f, weight);
                for (int i = 0; i < 3; i++) arms(root, "spike", i, -.15f, .20f, weight);
            }
            case "elder_guardian", "guardian" -> {
                for (int i = 0; i < 4; i++) arms(root, "spike", i, -.18f, .34f, weight);
                for (int i = 0; i < 6; i++) pair(body, "scale", "_" + i, -.12f, .12f, .18f, weight);
            }
            case "wither", "wither_skeleton", "spider_jockey", "skeleton_horse_rider" -> {
                pair(body, "ornament", -.15f, .28f, .38f, weight);
                for (int i = 0; i < 5; i++) pair(body, "rib", "_" + i, -.09f, .19f, .24f, weight);
            }
            case "ghast" -> {
                for (int i = 0; i < 6; i++) pair(body, "feather", "_" + i, -.22f, .18f, .21f + i * .035f, weight);
                pair(body, "sash", -.1f, .12f, .32f, weight);
            }
            case "slime", "magma_cube" -> {
                float squeeze = form.windingUp ? -weight : .72f * weight;
                swell(body, "insignia", .21f, -.16f, squeeze);
                for (int i = 0; i < 3; i++) arms(root, "spike", i, -.15f, .19f, weight);
            }
            case "panda" -> {
                for (int i = 0; i < 3; i++) tilt(body, "bamboo_" + i, .13f + .085f * i, weight);
                if (head != null) pair(head, "ear", -.15f, .09f, .20f, weight);
            }
            case "warden" -> {
                if (head != null) pair(head, "horn_base", -.082f, .14f, .21f, weight);
                swell(body, "insignia", .29f, .24f, weight);
            }
            case "creeper", "charged_creeper" -> {
                pair(body, "cell", -.32f, .19f, .16f, weight);
                swell(body, "insignia", .19f, .19f, weight);
            }
            case "piglin", "piglin_brute", "zombified_piglin", "iron_golem", "mutant_zombie", "enderman" -> {
                pair(body, "ornament", -.14f, .17f, .25f, weight);
                swell(body, "insignia", .16f, .12f, weight);
            }
            default -> { }
        }
    }

    private static void pair(ModelPart body, String prefix, float pitch, float yaw, float roll, float weight) {
        pair(body, prefix, "", pitch, yaw, roll, weight);
    }

    private static void pair(ModelPart body, String prefix, String suffix, float pitch, float yaw, float roll, float weight) {
        move(body, prefix + "_left" + suffix, pitch, yaw, roll, weight);
        move(body, prefix + "_right" + suffix, pitch, -yaw, -roll, weight);
    }

    private static void tilt(ModelPart parent, String name, float pitch, float weight) {
        move(parent, name, pitch, 0, 0, weight);
    }

    private static void arms(ModelPart root, String prefix, int index, float pitch, float roll, float weight) {
        if (root.hasChild("left_arm")) move(root.getChild("left_arm"), prefix + "_left_" + index, pitch, 0, roll, weight);
        if (root.hasChild("right_arm")) move(root.getChild("right_arm"), prefix + "_right_" + index, pitch, 0, -roll, weight);
    }

    private static void swell(ModelPart parent, String name, float width, float height, float weight) {
        if (!parent.hasChild(name)) return;
        var part = parent.getChild(name);
        part.xScale *= 1 + width * weight;
        part.yScale *= 1 + height * weight;
    }

    private static void move(ModelPart parent, String name, float pitch, float yaw, float roll, float weight) {
        if (!parent.hasChild(name)) return;
        var part = parent.getChild(name);
        part.xRot += pitch * weight;
        part.yRot += yaw * weight;
        part.zRot += roll * weight;
    }

    private static Set<String> kinds(String key) {
        var names = new HashSet<String>();
        for (var kind : ART.getAsJsonArray(key)) names.add(kind.getAsString());
        return Set.copyOf(names);
    }

    private static JsonObject load() {
        var stream = V6SkillArt.class.getResourceAsStream("/assets/mobarena/v6_skill_effects.json");
        if (stream == null) throw new IllegalStateException("Missing v6 skill effects manifest");
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return new Gson().fromJson(reader, JsonObject.class);
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot load v6 skill effects manifest", exception);
        }
    }
}
