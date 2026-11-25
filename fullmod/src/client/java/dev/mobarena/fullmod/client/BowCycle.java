package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.CueIds;
import dev.mobarena.fullmod.data.ArenaCatalog;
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
    private final int period;
    private final String hero;
    private final boolean charged;
    private long released = -1;

    private BowCycle(long start, int period, String hero, boolean charged) {
        this.start = start;
        this.period = period;
        this.hero = hero;
        this.charged = charged;
        windup = Math.max(1, period * 2 / 3);
        recovery = Math.max(1, period - windup);
    }

    static void effect(Wire.Fx effect, long tick) {
        var basic = ClientRoster.parseBasic(effect.kind());
        switch (basic.event()) {
            case "basic_draw" -> attacks.put(effect.owner(), new BowCycle(tick, Math.max(1, effect.duration()), basic.hero(), basic.charged()));
            case "basic" -> attacks.computeIfAbsent(effect.owner(), id -> new BowCycle(tick, 12, basic.hero(), basic.charged())).released = tick;
            case "basic_cancel" -> attacks.remove(effect.owner());
        }
    }
    static void cue(Wire.Cue cue) {
        var level = Minecraft.getInstance().level;
        if (level == null || cue.skill() != -1) return;
        String event = switch (cue.phase()) {
            case Wire.CUE_BASIC -> "basic_draw";
            case Wire.CUE_CAST, Wire.CUE_PROJECTILE -> "basic";
            case Wire.CUE_CANCEL -> "basic_cancel";
            default -> "";
        };
        if (event.isEmpty()) return;
        String hero = CueIds.hero(ArenaCatalog.clientSnapshot(), cue.hero());
        effect(new Wire.Fx(event + ":" + hero + "|" + cue.serial() + ((cue.flags() & Wire.CUE_EMPOWERED) != 0 ? "|charged" : ""),
                cue.actor(), cue.x(), cue.y(), cue.z(), cue.dx(), cue.dy(), cue.dz(), cue.duration()), level.getGameTime());
    }

    public static boolean charged(int entity) { var cycle = attacks.get(entity); return cycle != null && cycle.charged; }

    static void clear() { attacks.clear(); }
    static void clear(int entity) { attacks.remove(entity); }

    static void tick(long now) {
        // A viewer may stop tracking the attacker before its release packet.
        attacks.values().removeIf(cycle -> !ClientRoster.bow(cycle.hero) ? now >= cycle.start + cycle.period
                : cycle.released >= 0 ? now >= cycle.released + cycle.recovery
                : now > cycle.start + cycle.windup + 20);
    }

    public static Pose pose(int entity, float partialTick) {
        BowCycle cycle = attacks.get(entity);
        var level = Minecraft.getInstance().level;
        if (cycle == null || level == null) return REST;
        double now = level.getGameTime() + partialTick;
        if (!ClientRoster.bow(cycle.hero) || cycle.period <= 2) {
            float phase = (float)Math.clamp((now - cycle.start) / cycle.period, 0, 1);
            if (phase >= 1) return REST;
            return new Pose(Math.min(5, (int)(phase * 6)), (float)Math.sin(Math.PI * phase), 0,
                    cycle.released >= 0 ? (float)Math.sin(Math.PI * Math.min(1, (now - cycle.released) / cycle.recovery)) : 0);
        }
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
