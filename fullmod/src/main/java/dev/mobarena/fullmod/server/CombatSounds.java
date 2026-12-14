package dev.mobarena.fullmod.server;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.FrameProfile;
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

/** Only accepted server actions play sound; local aim previews are silent. */
public final class CombatSounds {
    private CombatSounds() {}

    public static void basic(ServerPlayer owner, String phase) {
        if (phase.equals("kill") || FrameProfile.of(obj(ArenaServer.definition(owner),"weapon")) == null)
            play(owner,null,phase,owner.position());
    }
    public static void hit(ServerPlayer owner, LivingEntity target, String skill, boolean basic, boolean critical) {
        JsonObject hero = ArenaServer.definition(owner);
        JsonObject action = basic ? obj(hero,"weapon") : skill == null ? null : obj(obj(hero,"skills"),skill);
        if (FrameProfile.of(action) != null) return;
        play(owner, null, critical ? "crit" : "hit", target.position());
    }
    public static void skill(ServerPlayer owner, JsonObject skill, String phase) {
        play(owner, skill, phase.equals("charge") ? "windup" : phase, owner.position());
    }
    private static void play(ServerPlayer owner, JsonObject skill, String phase, Vec3 at) {
        var hero = ArenaServer.definition(owner);
        JsonElement cue = obj(skill, "sounds").get(phase);
        if (cue == null && skill != null && phase.equals("release")) cue = obj(skill, "sounds").get("cast");
        if (cue == null && skill != null && phase.equals("release")) cue = obj(hero, "sounds").get("cast");
        if (cue == null) cue = obj(hero, "sounds").get(phase);
        String fallback = switch (phase) {
            case "windup" -> "minecraft:item.crossbow.loading_start";
            case "release" -> str(obj(hero, "weapon"), "mode", "melee").equals("ranged")
                    ? "minecraft:entity.arrow.shoot" : "minecraft:entity.player.attack.sweep";
            case "crit" -> "minecraft:entity.player.attack.crit";
            case "kill" -> "minecraft:entity.player.levelup";
            case "cast" -> "minecraft:block.beacon.power_select";
            case "cancel" -> "minecraft:block.note_block.bass";
            default -> "minecraft:entity.player.attack.strong";
        };
        String key = cue != null && cue.isJsonPrimitive() ? cue.getAsString()
                : str(cue != null && cue.isJsonObject() ? cue.getAsJsonObject() : null, "sound", fallback);
        if (key.isEmpty()) return;
        var id = Identifier.tryParse(key);
        if (id == null) return;
        // Resource-pack sound IDs need not be registered on a dedicated server.
        var sound = BuiltInRegistries.SOUND_EVENT.containsKey(id) ? BuiltInRegistries.SOUND_EVENT.getValue(id)
                : SoundEvent.createVariableRangeEvent(id);
        JsonObject options = cue != null && cue.isJsonObject() ? cue.getAsJsonObject() : obj(hero, "sounds");
        float volume = (float) Math.clamp(num(options, "volume", phase.equals("windup") ? .25 : .65), 0, 4);
        float pitch = (float) Math.clamp(num(options, "pitch", phase.equals("kill") ? 1.2 : 1), .1, 4);
        var room = MatchRooms.room(owner);
        if (room == null || !room.active()) {
            owner.level().playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch);
            return;
        }
        // Ordinary level broadcasts include the exact origin even for a caster hidden in brush.
        double range = sound.getRange(volume);
        var event = new ClientboundSoundPacket(Holder.direct(sound), SoundSource.PLAYERS, at.x, at.y, at.z,
                volume, pitch, owner.level().getRandom().nextLong());
        for (var viewer : owner.level().players())
            if (viewer.distanceToSqr(at) < range * range && MatchVision.allowEffect(viewer, owner.getId(), at))
                viewer.connection.send(event);
    }
}
