package dev.mobarena.fullmod.server;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.engine.EngineClock;
import java.util.LinkedHashMap;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Only accepted actions play sound. Match visibility applies at the caster and at the sound origin. */
public final class CombatSounds {
    private record Voice(int actor, String event) {}
    record Cue(String sound, float volume, float pitch) {}
    private static final LinkedHashMap<Voice, Long> RECENT = new LinkedHashMap<>();

    private CombatSounds() {}

    public static void reset() { RECENT.clear(); }

    public static void basic(ServerPlayer owner, String phase) {
        var hero = ArenaServer.definition(owner);
        if (phase.equals("kill") || custom(hero, phase) || FrameProfile.of(obj(hero, "weapon")) == null)
            play(owner, hero, null, phase, owner.position());
    }

    public static void hit(ServerPlayer owner, LivingEntity target, String skillId, boolean basic, boolean critical) {
        JsonObject hero = ArenaServer.definition(owner);
        JsonObject skill = basic || skillId == null ? null : obj(obj(hero, "skills"), skillId);
        String phase = basic ? (critical ? "crit" : "hit") : hitPhase(skill);
        if (phase == null) return;
        if (custom(basic ? hero : skill, phase)) {
            play(owner, hero, skill, phase, target.position());
        } else if (FrameProfile.of(basic ? obj(hero, "weapon") : skill) == null && !custom(hero, "hit")) {
            // Legacy, unframed datapack actions used the hero's default impact.
            play(owner, hero, null, critical ? "crit" : "hit", target.position());
        }
    }

    static String hitPhase(JsonObject skill) {
        if (custom(skill, "hit") || !custom(skill, "impact")) return "hit";
        return SkillFieldAudio.runtimeOwnsTimeline(skill) ? null : "impact";
    }

    public static void hurt(ServerPlayer victim, Vec3 at) {
        heroAt(victim, "hurt", at);
    }

    public static void heroAt(ServerPlayer owner, String phase, Vec3 at) {
        if (owner == null) return;
        var hero = ArenaServer.definition(owner);
        if (custom(hero, phase)) play(owner, hero, null, phase, at);
    }

    public static void skill(ServerPlayer owner, JsonObject skill, String phase) {
        skillAt(owner, skill, phase, owner.position());
    }

    public static void skillById(ServerPlayer owner, String skillId, String phase, Vec3 at) {
        if (owner == null || skillId == null) return;
        var skill = obj(obj(ArenaServer.definition(owner), "skills"), skillId);
        if (!skill.isEmpty()) skillAt(owner, skill, phase, at);
    }

    public static void skillAt(ServerPlayer owner, JsonObject skill, String phase, Vec3 at) {
        if (owner == null || skill == null || skill.isEmpty()) return;
        var hero = ArenaServer.definition(owner);
        String stage = switch (phase) {
            case "charge" -> "windup";
            case "cast" -> "release";
            default -> phase;
        };
        // An instant defensive action can have a short attack transient but no separate windup cue.
        if (stage.equals("release") && custom(skill, "windup") && !skill.has("charge")
                && integer(obj(skill, "area"), "delay", 0) == 0) {
            var frame = FrameProfile.of(skill);
            if (frame != null && frame.windupMs() == 0) play(owner, hero, skill, "windup", at);
        }
        play(owner, hero, skill, stage, at);
    }

    private static JsonElement option(JsonObject source, String phase) {
        if (source == null || !source.has("sounds")) return null;
        JsonObject sounds = obj(source, "sounds");
        JsonElement cue = sounds.get(phase);
        return cue == null && phase.equals("release") ? sounds.get("cast") : cue;
    }

    private static String key(JsonElement cue, String fallback) {
        if (cue == null) return fallback;
        if (cue.isJsonPrimitive()) return cue.getAsString();
        return cue.isJsonObject() ? str(cue.getAsJsonObject(), "sound", fallback) : fallback;
    }

    static boolean custom(JsonObject source, String phase) {
        return key(option(source, phase), "").startsWith("mobarena:");
    }

    static Cue resolve(JsonObject hero, JsonObject skill, String phase) {
        JsonElement cue = option(skill == null ? hero : skill, phase);
        if (skill != null && cue == null) {
            if (phase.equals("cancel")) cue = option(hero, "cancel");
            else if (custom(skill, "release") || custom(hero, "release")) return null;
            else if (phase.equals("release")) cue = option(hero, "cast");
            if (cue == null && (phase.equals("windup") || phase.equals("release"))) cue = option(hero, phase);
        }
        String fallback = switch (phase) {
            case "windup" -> "minecraft:item.crossbow.loading_start";
            case "release" -> str(obj(hero, "weapon"), "mode", "melee").equals("ranged")
                    ? "minecraft:entity.arrow.shoot" : "minecraft:entity.player.attack.sweep";
            case "crit" -> "minecraft:entity.player.attack.crit";
            case "kill" -> "minecraft:entity.player.levelup";
            case "cancel" -> "minecraft:block.note_block.bass";
            case "hit" -> "minecraft:entity.player.attack.strong";
            default -> "";
        };
        String sound = key(cue, fallback);
        if (sound.isEmpty()) return null;
        JsonObject options = cue != null && cue.isJsonObject() ? cue.getAsJsonObject() : obj(hero, "sounds");
        double gain = switch (phase) {
            case "windup" -> .52;
            case "loop" -> .42;
            case "end" -> .48;
            case "impact", "crit", "kill" -> .88;
            case "hurt" -> .55;
            case "hit" -> .76;
            default -> .72;
        };
        return new Cue(sound, (float)Math.clamp(num(options, "volume", gain), 0, 4),
                (float)Math.clamp(num(options, "pitch", phase.equals("kill") ? 1.05 : 1), .1, 4));
    }

    // Use the paused match clock. A single AoE striking several units must not multiply the volume.
    static boolean allow(int actor, String event, String phase, long now) {
        int gapMs = switch (phase) {
            case "loop" -> 650; // The authored one-shot beds last 820–970 ms.
            case "hurt", "passive_proc" -> 140;
            case "hit", "crit", "impact", "kill" -> 65;
            default -> 1;
        };
        Voice key = new Voice(actor, event);
        Long last = RECENT.get(key);
        if (last != null && now >= last && now - last < EngineClock.msToTicks(gapMs)) return false;
        if (last == null && RECENT.size() >= 2048) RECENT.pollFirstEntry();
        RECENT.putLast(key, now);
        return true;
    }

    private static void play(ServerPlayer owner, JsonObject hero, JsonObject skill, String phase, Vec3 at) {
        Cue cue = resolve(hero, skill, phase);
        if (cue == null || cue.volume() <= 0 || at == null || !allow(owner.getId(), cue.sound(), phase, ArenaServer.now(owner))) return;
        var id = Identifier.tryParse(cue.sound());
        if (id == null) return;
        // Resource-pack events need no registry sync. The client resolves each variant from sounds.json.
        var sound = BuiltInRegistries.SOUND_EVENT.containsKey(id) ? BuiltInRegistries.SOUND_EVENT.getValue(id)
                : SoundEvent.createVariableRangeEvent(id);
        var audioRandom = ThreadLocalRandom.current();
        float pitch = phase.equals("windup") ? cue.pitch()
                : (float)Math.clamp(cue.pitch() * audioRandom.nextDouble(.95, 1.05), .1, 4);
        double range = sound.getRange(cue.volume());
        var packet = new ClientboundSoundPacket(Holder.direct(sound), SoundSource.PLAYERS, at.x, at.y, at.z,
                cue.volume(), pitch, audioRandom.nextLong());
        for (var viewer : owner.level().players())
            if (viewer.distanceToSqr(at) < range * range && MatchVision.allowEffect(viewer, owner.getId(), at))
                viewer.connection.send(packet);
    }
}
