package dev.mobarena.platform.display;

import dev.mobarena.combat.api.Registration;
import dev.mobarena.combat.api.scope.LifecycleScope;
import dev.mobarena.combat.api.vfx.VfxCue;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Domain cues only affect representation. They can never produce or modify damage. */
final class CuePresentation {
    private record SoundKey(UUID actor, VfxCue.Phase phase, String appearance, boolean critical) {}
    private final PacketDisplayRenderer renderer;
    private final List<Floating> floating = new ArrayList<>();
    private final List<Floating> pending = new ArrayList<>();
    private final Map<String, Map<VfxCue.Phase, PacketDisplayRenderer.Sound>> sounds = new HashMap<>();
    private final Map<SoundKey, Long> sounded = new HashMap<>();
    private int soundBudget = 64;
    private long soundTick = Long.MIN_VALUE;
    private boolean stepping, closed;

    private static final class Floating {
        final String scope;
        final PacketDisplayRenderer.Handle label;
        final long born, end;
        final float size;
        final Vector3f drift;
        Registration registration;
        boolean closed;
        Floating(String scope, PacketDisplayRenderer.Handle label, long born, long end, float size, Vector3f drift) {
            this.scope = scope; this.label = label; this.born = born; this.end = end; this.size = size; this.drift = drift;
        }
        void close() {
            if (closed) return;
            closed = true;
            label.close();
            if (registration != null) { var owned = registration; registration = null; owned.close(); }
        }
    }

    CuePresentation(PacketDisplayRenderer renderer) { this.renderer = renderer; }

    Registration emit(VfxCue cue, LifecycleScope scope) {
        if (closed || scope.closed()) return Registration.EMPTY;
        if ((cue.phase() == VfxCue.Phase.HIT || cue.phase() == VfxCue.Phase.KILL)
                && cue.damage() != null && !cue.damage().landed()) return Registration.EMPTY;
        var world = renderer.world(cue.worldId());
        if (world == null) return Registration.EMPTY;
        Location at = new Location(world, cue.position().x(), cue.position().y(), cue.position().z());
        Entity observed = cue.target() != null ? renderer.entity(cue.target().value())
                : cue.source() == null ? null : renderer.entity(cue.source().value());
        var audience = PacketDisplayRenderer.Audience.nearby(observed, true, 48);
        playSound(cue, at, audience);
        if (cue.phase() == VfxCue.Phase.CANCEL) {
            clearScope(cue.scopeId());
            return Registration.EMPTY;
        }
        if (cue.phase() != VfxCue.Phase.HIT || cue.damage() == null || !cue.damage().landed())
            return Registration.EMPTY;
        double health = cue.damage().healthDamage(), absorbed = cue.damage().absorbedDamage();
        if (health <= 0 && absorbed <= 0) return Registration.EMPTY;
        if (floating.size() + pending.size() >= 256) return Registration.EMPTY;
        boolean critical = cue.damage().critical() && health > 0;
        Component number = Component.empty();
        if (health > 0) {
            int color = critical ? 0xFFD568 : switch (cue.damage().type()) {
                case MAGIC -> 0x98D9FF;
                case TRUE -> 0xE6C8FF;
                default -> 0xF7F2E5;
            };
            number = Component.text(format(health), TextColor.color(color));
            if (critical) number = number.decorate(TextDecoration.BOLD);
        }
        if (absorbed > 0) {
            if (health > 0) number = number.append(Component.newline());
            number = number.append(Component.text("[" + format(absorbed) + "]", TextColor.color(0xACB9C5)));
        }
        if (observed != null && observed.getWorld() == world)
            at.setY(Math.max(at.getY(), observed.getBoundingBox().getMaxY() + .25));
        else at.add(0, 1.4, 0);
        var label = renderer.text(scope, at, number, audience);
        if (!label.alive()) return Registration.EMPTY;
        label.settings(PacketDisplayRenderer.Settings.defaults().billboard(Display.Billboard.CENTER)
                .brightness(15, 15).culling(2.4f, 2.4f).teleportDuration(3)
                .textStyle(0, (byte) 255, true, false, 160));
        long born = Math.max(renderer.now(), cue.tick());
        long end = born + Math.clamp(cue.lifetimeTicks(), 12, 40);
        long mix = cue.tick() * 31 + (cue.target() == null ? 0 : cue.target().value().getLeastSignificantBits());
        float x = ((mix & 7) - 3.5f) * .045f;
        float z = (((mix >>> 3) & 7) - 3.5f) * .035f;
        var flight = new Floating(cue.scopeId(), label, born, end, critical ? .95f : .67f, new Vector3f(x, 0, z));
        label.expiresAt(end);
        pose(flight, born);
        flight.registration = scope.onClose(flight::close);
        if (stepping) pending.add(flight); else floating.add(flight);
        return flight::close;
    }

    private static String format(double value) {
        long tenths = Math.max(1, Math.round(value * 10));
        return tenths % 10 == 0 ? Long.toString(tenths / 10) : tenths / 10 + "." + tenths % 10;
    }

    private void pose(Floating value, long tick) {
        float age = Math.max(0, tick - value.born);
        float fraction = Math.clamp(age / (value.end - value.born), 0, 1);
        float growth = age < 3 ? .75f + .25f * age / 3 : 1;
        var offset = new Vector3f(value.drift).mul(fraction).add(0, .68f * fraction, 0);
        value.label.transform(new Transformation(offset, new Quaternionf(),
                new Vector3f(value.size * growth), new Quaternionf()), 2);
        byte alpha = (byte) Math.round(255 * (fraction < .65f ? 1 : (1 - fraction) / .35f));
        value.label.settings(PacketDisplayRenderer.Settings.defaults().billboard(Display.Billboard.CENTER)
                .brightness(15, 15).culling(2.4f, 2.4f).teleportDuration(3)
                .textStyle(0, alpha, true, false, 160));
    }

    void tick(long tick) {
        stepping = true;
        try {
            var entries = floating.iterator();
            while (entries.hasNext()) {
                var entry = entries.next();
                if (entry.closed || !entry.label.alive() || tick >= entry.end) { entry.close(); entries.remove(); }
                else if (tick % 2 == 0) pose(entry, tick);
            }
        } finally {
            stepping = false;
            if (closed) { floating.clear(); pending.clear(); }
            else {
                pending.removeIf(value -> value.closed);
                floating.addAll(pending); pending.clear();
            }
        }
        if (tick % 20 == 0) sounded.values().removeIf(last -> tick - last > 40);
    }

    void registerSounds(String key, Map<VfxCue.Phase, PacketDisplayRenderer.Sound> profile) {
        sounds.put(key, Map.copyOf(profile));
    }

    private void playSound(VfxCue cue, Location at, PacketDisplayRenderer.Audience audience) {
        if (soundTick != renderer.now()) { soundTick = renderer.now(); soundBudget = 64; }
        if (soundBudget <= 0) return;
        boolean critical = cue.damage() != null && cue.damage().critical();
        UUID actor = cue.source() == null ? null : cue.source().value();
        var stamp = new SoundKey(actor, cue.phase(), cue.appearanceKey(), critical);
        if (cue.tick() - sounded.getOrDefault(stamp, Long.MIN_VALUE / 2) < 2) return;
        var profile = sounds.get(cue.appearanceKey());
        var sound = profile == null ? fallback(cue.phase(), critical) : profile.get(cue.phase());
        if (sound == null) return;
        sounded.put(stamp, cue.tick()); soundBudget--;
        renderer.playSound(at, sound.key(), sound.volume(), sound.pitch(), audience);
    }

    private static PacketDisplayRenderer.Sound fallback(VfxCue.Phase phase, boolean critical) {
        return switch (phase) {
            case CHARGE -> new PacketDisplayRenderer.Sound("minecraft:block.beacon.power_select", .28f, 1.4f);
            case RELEASE -> new PacketDisplayRenderer.Sound("minecraft:entity.player.attack.sweep", .4f, 1.1f);
            case HIT -> new PacketDisplayRenderer.Sound(critical ? "minecraft:entity.player.attack.crit"
                    : "minecraft:entity.player.attack.strong", critical ? .6f : .35f, critical ? 1.15f : 1f);
            case CANCEL -> new PacketDisplayRenderer.Sound("minecraft:block.note_block.bass", .22f, .7f);
            case KILL -> new PacketDisplayRenderer.Sound("minecraft:entity.player.levelup", .55f, 1.4f);
        };
    }

    void clearScope(String id) {
        for (Floating value : List.copyOf(floating)) if (value.scope.equals(id)) value.close();
        for (Floating value : List.copyOf(pending)) if (value.scope.equals(id)) value.close();
    }
    void close() {
        if (closed) return;
        closed = true;
        for (Floating value : List.copyOf(floating)) value.close();
        for (Floating value : List.copyOf(pending)) value.close();
        if (!stepping) { floating.clear(); pending.clear(); }
        sounds.clear(); sounded.clear();
    }
}
