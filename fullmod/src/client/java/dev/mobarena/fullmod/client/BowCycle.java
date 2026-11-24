package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.Wire;
import net.minecraft.client.Minecraft;
import java.util.HashMap;
import java.util.Map;

/** All three views (hands, player model and bow mesh) sample the same server-accepted attack. */
public final class BowCycle {
    public record Pose(int frame, float raise, float draw, float recoil) {}
    private static final Pose REST = new Pose(-1, 0, 0, 0);
    private static final Map<Integer, BowCycle> attacks = new HashMap<>();
    private final long start;
    private final int windup;
    private final int recovery;
    private long released = -1;

    private BowCycle(long start, int period) {
        this.start = start;
        windup = Math.clamp(period * 2 / 3, 1, period - 1);
        recovery = period - windup;
    }

    static void effect(Wire.Fx effect, long tick) {
        switch (effect.kind()) {
            case "basic_draw" -> attacks.put(effect.owner(), new BowCycle(tick, Math.max(2, effect.duration())));
            case "basic" -> attacks.computeIfAbsent(effect.owner(), id -> new BowCycle(tick, 12)).released = tick;
            case "basic_cancel" -> attacks.remove(effect.owner());
        }
    }

    static void clear() { attacks.clear(); }
    static void clear(int entity) { attacks.remove(entity); }

    static void tick(long now) {
        // A viewer may stop tracking the attacker before its release packet.
        attacks.values().removeIf(cycle -> cycle.released >= 0 ? now >= cycle.released + cycle.recovery
                : now > cycle.start + cycle.windup + 20);
    }

    public static Pose pose(int entity, float partialTick) {
        BowCycle cycle = attacks.get(entity);
        var level = Minecraft.getInstance().level;
        if (cycle == null || level == null) return REST;
        double now = level.getGameTime() + partialTick;
        if (cycle.released < 0) {
            float phase = (float)Math.clamp((now - cycle.start) / cycle.windup, 0, 1);
            float raise = smooth(Math.min(1, (phase + .03F) / .52F));
            float draw = smooth(Math.clamp((phase - .14F) / .75F, 0, 1));
            return new Pose(Math.min(3, (int)(phase * 4)), raise, draw, 0);
        }
        float phase = (float)Math.clamp((now - cycle.released) / cycle.recovery, 0, 1);
        float recoil = (float)(Math.sin(Math.PI * Math.min(1, phase * 2.1)) * (1 - phase));
        return new Pose(phase < .42F ? 4 : 5, 1 - smooth(phase), 1 - smooth(Math.min(1, phase * 3)), recoil);
    }

    private static float smooth(float value) { return value * value * (3 - 2 * value); }
}
