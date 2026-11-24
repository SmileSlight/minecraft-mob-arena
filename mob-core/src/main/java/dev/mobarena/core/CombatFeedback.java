package dev.mobarena.core;

import dev.mobarena.combat.api.actor.ActorId;
import dev.mobarena.combat.api.damage.DamageResult;
import dev.mobarena.combat.api.geometry.Vec3;
import dev.mobarena.combat.api.tick.TickPhase;
import dev.mobarena.combat.api.vfx.VfxCue;
import dev.mobarena.platform.display.PacketDisplayRenderer;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Set;

/** Bounded, scope-owned feedback; presentation never grants a hit or changes health. */
final class CombatFeedback {
    private final MobCorePlugin core;
    private final Set<String> profiles = new HashSet<>();
    private long sequence;

    CombatFeedback(MobCorePlugin core) { this.core = core; }

    void phase(Player source, String appearance, VfxCue.Phase phase) {
        if (source == null || !source.isOnline()) return;
        emit(source, null, source.getLocation(), appearance, phase, null);
    }

    void hit(Player source, LivingEntity target, Location position, DamageResult result) {
        if (!result.landed()) return;
        String appearance = result.source().value();
        emit(source, target, position, appearance, VfxCue.Phase.HIT, result);
        if (result.killed()) emit(source, target, position, appearance, VfxCue.Phase.KILL, result);
    }

    private void emit(Player source, LivingEntity target, Location at, String appearance,
                      VfxCue.Phase phase, DamageResult result) {
        boolean critical = result != null && result.critical();
        String profile = critical ? appearance + "/critical" : appearance;
        configure(profile, critical);
        var scope = core.loop().scope().child("feedback/" + ++sequence);
        var facing = source == null ? at.getDirection() : source.getEyeLocation().getDirection();
        DamageResult shown = core.getConfig().getBoolean("combat-presentation.damage-numbers", true)
                ? result : null;
        core.loop().platform().displays().emit(new VfxCue(phase, scope.id(),
                source == null ? null : new ActorId(source.getUniqueId()),
                target == null ? null : new ActorId(target.getUniqueId()), at.getWorld().getUID(),
                new Vec3(at.getX(), at.getY(), at.getZ()), new Vec3(facing.getX(), facing.getY(), facing.getZ()),
                profile, core.loop().now(), 24, shown), scope);
        core.loop().platform().ticker().afterTicks(40, TickPhase.PRESENTATION, scope, scope::close);
    }

    private void configure(String appearance, boolean critical) {
        if (!profiles.add(appearance)) return;
        var sounds = new EnumMap<VfxCue.Phase, PacketDisplayRenderer.Sound>(VfxCue.Phase.class);
        if (core.getConfig().getBoolean("combat-presentation.audio", true)) {
            sounds.put(VfxCue.Phase.CHARGE, sound("minecraft:block.beacon.power_select", .25f, 1.4f));
            sounds.put(VfxCue.Phase.RELEASE, sound("minecraft:entity.player.attack.sweep", .4f, 1.1f));
            sounds.put(VfxCue.Phase.CANCEL, sound("minecraft:block.note_block.bass", .2f, .7f));
            sounds.put(VfxCue.Phase.KILL, sound("minecraft:entity.player.levelup", .5f, 1.4f));
            sounds.put(VfxCue.Phase.HIT, sound(critical ? "minecraft:entity.player.attack.crit"
                    : "minecraft:entity.player.attack.strong", critical ? .6f : .35f, critical ? 1.15f : 1f));
            for (var phase : VfxCue.Phase.values()) {
                String path = "combat-presentation.sounds." + phase.name().toLowerCase(java.util.Locale.ROOT);
                String key = core.getConfig().getString(path + ".key");
                if (key == null) continue;
                if (key.isBlank() || key.equals("none")) sounds.remove(phase);
                else sounds.put(phase, sound(key,
                        (float) Math.clamp(core.getConfig().getDouble(path + ".volume", .4), 0, 2),
                        (float) Math.clamp(core.getConfig().getDouble(path + ".pitch", 1), .5, 2)));
            }
        }
        core.loop().platform().displays().registerSounds(appearance, sounds);
    }

    private static PacketDisplayRenderer.Sound sound(String key, float volume, float pitch) {
        return new PacketDisplayRenderer.Sound(key, volume, pitch);
    }
}
