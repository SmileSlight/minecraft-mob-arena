package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.Wire;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.Map;

/** Spatial wing, puncture and ward cues, all on the user's normal players sound channel. */
public final class BeeStingAudio {
    private static final SoundEvent WINGS = sound("mobarena:cast.bee_wing_frenzy_hiss");
    private static final SoundEvent HISS = sound("minecraft:block.candle.extinguish");
    private static final SoundEvent STING = sound("mobarena:hit.stinger_pierce_snap");
    private static final SoundEvent IMPACT = sound("minecraft:block.note_block.basedrum");
    private static final SoundEvent CHORD = sound("mobarena:sub.honeycomb_warm_chord");
    private static final SoundEvent WARD = sound("mobarena:cue.honeycomb_ward_chime");
    private record Chord(LivingEntity owner, Vec3 origin, long tick, float tuning) {}
    private static final Map<Integer, Chord> pending = new LinkedHashMap<>();

    private BeeStingAudio() {}

    static void cue(Wire.Cue cue, LivingEntity owner) {
        // The new sting has its own authored server audio. The independent ward remains local.
        if (CastAudio.serverVoice(ClientRoster.skill("bee", "sting"), "release")) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 at = new Vec3(cue.x(), cue.y(), cue.z());
        if (!audible(mc, owner, at)) return;
        float tuning = tuning(mc);
        if (cue.phase() == Wire.CUE_WINDUP) {
            play(mc, WINGS, at, .42F, 1.48F * tuning);
            play(mc, HISS, at, .15F, 1.35F * tuning);
        } else if (cue.phase() == Wire.CUE_CAST) {
            play(mc, STING, at, .60F, 1.12F * tuning);
            play(mc, IMPACT, at, .26F, .77F * tuning);
            if (pending.size() >= 256 && !pending.containsKey(owner.getId()))
                pending.remove(pending.keySet().iterator().next());
            pending.put(owner.getId(), new Chord(owner, at, MatchClient.gameTime(mc.level.getGameTime()) + dev.mobarena.fullmod.engine.EngineClock.legacyTicksToEngine(3, mc.level), tuning));
        }
    }

    static void tick() {
        if (pending.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) { pending.clear(); return; }
        pending.values().removeIf(chord -> {
            if (chord.owner.level() != mc.level || !chord.owner.isAlive()) return true;
            if (MatchClient.gameTime(mc.level.getGameTime()) < chord.tick) return false;
            if (audible(mc, chord.owner, chord.origin)) {
                play(mc, CHORD, chord.origin, .22F, .84F * chord.tuning);
                play(mc, CHORD, chord.origin, .15F, 1.06F * chord.tuning);
                play(mc, CHORD, chord.origin, .12F, 1.26F * chord.tuning);
            }
            return true;
        });
    }

    public static void ward(int recipient) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getEntity(recipient) instanceof LivingEntity ally)) return;
        Vec3 at = ally.position().add(0, ally.getBbHeight() * .58, 0);
        if (audible(mc, ally, at)) play(mc, WARD, at, .29F, 1.22F * tuning(mc));
    }

    private static float tuning(Minecraft mc) { return .95F + mc.level.random.nextFloat() * .10F; }
    private static boolean audible(Minecraft mc, LivingEntity owner, Vec3 at) {
        return mc.level != null && mc.options.getSoundSourceVolume(SoundSource.MASTER) > 0
                && CombatVisibility.entity(mc, owner) && CombatVisibility.region(mc, at);
    }
    private static SoundEvent sound(String id) { return SoundEvent.createVariableRangeEvent(Identifier.parse(id)); }
    private static void play(Minecraft mc, SoundEvent sound, Vec3 at, float volume, float pitch) {
        mc.level.playLocalSound(at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch, false);
    }

    static void clear() { pending.clear(); }
    static void clear(int actor) { pending.remove(actor); }
}
