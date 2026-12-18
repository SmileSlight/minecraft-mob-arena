package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.engine.EngineClock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/** Frame-time visuals for server-owned objects, with no client damage authority. */
public final class ClientObjects {
    public record Sample(int actor, int serial, String kind, Vec3 center, Vec3 direction, double age,
                         int remaining, double windupRemaining) {}
    private record Segment(Wire.ObjectCue cue, double received, double born) {}
    private static final String[] KINDS = {"tear", "feint", "salvo", "bank", "blob", "hop_blob", "pad"};
    private static final Map<Integer, Segment> OBJECTS = new LinkedHashMap<>();
    private ClientObjects() {}

    public static void receive(Wire.ObjectCue cue) {
        var level = Minecraft.getInstance().level;
        if (level == null || cue.kind() < 0 || cue.kind() >= KINDS.length || cue.duration() < 0 || cue.duration() > 12000 * EngineClock.scale(level)
                || cue.delay() < 0 || cue.age() < 0 || !finite(new Vec3(cue.x(), cue.y(), cue.z()))
                || !finite(new Vec3(cue.dx(), cue.dy(), cue.dz())) || !Float.isFinite(cue.speed())
                || cue.speed() < 0 || cue.speed() > 10 || !Float.isFinite(cue.distance()) || cue.distance() < 0 || cue.distance() > 256) return;
        if (cue.mode() == Wire.REGION_END) { OBJECTS.remove(cue.serial()); return; }
        if (cue.mode() != Wire.REGION_START && cue.mode() != Wire.REGION_REDIRECT) return;
        if (OBJECTS.size() >= 256 && !OBJECTS.containsKey(cue.serial())) OBJECTS.remove(OBJECTS.keySet().iterator().next());
        double now = MatchClient.gameTime(level.getGameTime());
        OBJECTS.put(cue.serial(), new Segment(cue, now, now - cue.age()));
    }
    public static void clear() { OBJECTS.clear(); }
    public static void clear(int actor) { OBJECTS.values().removeIf(segment -> segment.cue.actor() == actor); }
    public static void tick() {
        var level = Minecraft.getInstance().level;
        if (level == null) { clear(); return; }
        OBJECTS.values().removeIf(segment -> MatchClient.gameTime(level.getGameTime()) >= segment.received + segment.cue.duration());
    }
    public static List<Sample> sample(double frameTick) {
        var level = Minecraft.getInstance().level;
        if (level == null || !Double.isFinite(frameTick)) return List.of();
        List<Sample> samples = new ArrayList<>(OBJECTS.size());
        for (Segment segment : OBJECTS.values()) {
            Wire.ObjectCue cue = segment.cue;
            if (frameTick >= segment.received + cue.duration()) continue;
            Vec3 direction = new Vec3(cue.dx(), cue.dy(), cue.dz()).normalize();
            double distance = Math.min(cue.distance(), EngineClock.engineTicksToLegacy(Math.max(0, frameTick - segment.received - cue.delay()), level) * cue.speed());
            Vec3 center = new Vec3(cue.x(), cue.y(), cue.z()).add(direction.scale(distance));
            samples.add(new Sample(cue.actor(), cue.serial(), KINDS[cue.kind()], center, direction,
                    EngineClock.engineTicksToLegacy(Math.max(0, frameTick - segment.born), level),
                    (int)Math.max(0, Math.ceil(EngineClock.engineTicksToLegacy(segment.received + cue.duration() - frameTick, level))),
                    EngineClock.engineTicksToLegacy(Math.max(0, cue.delay() - (frameTick - segment.received)), level)));
        }
        return samples;
    }
    private static boolean finite(Vec3 value) { return Double.isFinite(value.x) && Double.isFinite(value.y) && Double.isFinite(value.z); }
}
