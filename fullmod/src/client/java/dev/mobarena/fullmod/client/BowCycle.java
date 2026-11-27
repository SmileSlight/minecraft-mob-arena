package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.CueIds;
import dev.mobarena.fullmod.data.ArenaCatalog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import java.util.HashMap;
import java.util.Map;

/** All three views (hands, player model and bow mesh) sample the same server-accepted attack. */
public final class BowCycle {
    public record Pose(int frame, float raise, float draw, float recoil) {}
    private static final Pose REST = new Pose(-1, 0, 0, 0);
    private static final Map<Integer, BowCycle> attacks = new HashMap<>();
    private static ClientLevel world;
    private static Object generation;
    private final double start;
    private final Entity owner;
    private final int windup;
    private final int recovery;
    private final int period;
    private final String hero;
    private final boolean charged;
    private double released = -1;

    private BowCycle(double start, int period, String hero, boolean charged, Entity owner) {
        this.start = start;
        this.owner = owner;
        this.period = period;
        this.hero = hero;
        this.charged = charged;
        windup = Math.max(1, period * 2 / 3);
        recovery = Math.max(1, period - windup);
    }

    static void effect(Wire.Fx effect, long tick) {
        checkWorld();
        var level = Minecraft.getInstance().level;
        Entity owner = level == null ? null : level.getEntity(effect.owner());
        if (owner == null) return;
        var basic = ClientRoster.parseBasic(effect.kind());
        if (!basic.event().equals("basic_draw") && !basic.event().equals("basic") && !basic.event().equals("basic_cancel")) return;
        BowCycle previous = attacks.get(effect.owner());
        if (previous != null && (previous.owner != owner || !previous.hero.equals(basic.hero()))) attacks.remove(effect.owner());
        // Epoch, release and mesh age use the same actor-only clock as the six-bone action stack.
        // The caller's world-tick values and all attack/input packets remain untouched.
        double visualTick = ClientHitFeedback.animationTicks(effect.owner(), tick);
        switch (basic.event()) {
            case "basic_draw" -> attacks.put(effect.owner(), new BowCycle(visualTick, Math.max(1, effect.duration()), basic.hero(), basic.charged(), owner));
            case "basic" -> attacks.computeIfAbsent(effect.owner(), id -> new BowCycle(visualTick, 12, basic.hero(), basic.charged(), owner)).released = visualTick;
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

    public static boolean charged(int entity) { checkWorld(); var cycle = attacks.get(entity); return cycle != null && cycle.charged; }

    static void clear() { attacks.clear(); world = Minecraft.getInstance().level; generation = ArenaCatalog.clientSnapshot(); }
    static void clear(int entity) { attacks.remove(entity); }

    private static void checkWorld() {
        if (world != Minecraft.getInstance().level || generation != ArenaCatalog.clientSnapshot()) clear();
    }

    static void tick(long now) {
        checkWorld();
        // A viewer may stop tracking the attacker before its release packet.
        var level = Minecraft.getInstance().level;
        attacks.entrySet().removeIf(entry -> {
            BowCycle cycle = entry.getValue();
            if (level == null || level.getEntity(entry.getKey()) != cycle.owner || !cycle.owner.isAlive()) return true;
            double visualTick = ClientHitFeedback.animationTicks(entry.getKey(), now);
            return !ClientRoster.bow(cycle.hero) ? visualTick >= cycle.start + cycle.period
                    : cycle.released >= 0 ? visualTick >= cycle.released + cycle.recovery
                    : visualTick > cycle.start + cycle.windup + 20;
        });
    }

    public static Pose pose(int entity, float partialTick) {
        checkWorld();
        BowCycle cycle = attacks.get(entity);
        var level = Minecraft.getInstance().level;
        if (cycle == null || level == null || level.getEntity(entity) != cycle.owner || !cycle.owner.isAlive()) return REST;
        double now = ClientHitFeedback.animationTicks(entity, level.getGameTime() + partialTick);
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
