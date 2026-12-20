package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.CueIds;
import dev.mobarena.fullmod.BasicAttackTiming;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.client.rig.ActorAnimatorStore;
import dev.mobarena.fullmod.client.rig.AnimationClip;
import dev.mobarena.fullmod.client.rig.AnimationNotify;
import dev.mobarena.fullmod.visual.GpuSkillFx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import java.util.LinkedHashMap;
import java.util.Map;

/** All three views (hands, player model and bow mesh) sample the same server-accepted attack. */
public final class BowCycle {
    public record Pose(int frame, float raise, float draw, float recoil) {}
    private static final Pose REST = new Pose(-1, 0, 0, 0);
    private static final int MAX_ATTACKS = 1024;
    private static final Map<Integer, BowCycle> attacks = new LinkedHashMap<>();
    private static ClientLevel world;
    private static Object generation;
    private final double start;
    private final Entity owner;
    private final int windup;
    private final int visualRecovery;
    private final int period;
    private final int serial;
    private final String hero;
    private final boolean charged;
    private double released = -1;

    private BowCycle(double start, int period, String hero, boolean charged, Entity owner, int serial) {
        this.start = start;
        this.owner = owner;
        this.hero = hero;
        this.charged = charged;
        this.serial = serial;
        BasicAttackTiming timing = BasicAttackTiming.of(period, ClientRoster.ranged(hero, owner.getId()),
                ClientRoster.object(ClientRoster.hero(hero), "weapon"), charged);
        this.period = timing.periodTicks();
        windup = timing.windupTicks();
        visualRecovery = timing.visualRecoveryTicks();
    }

    static void effect(Wire.Fx effect, long tick) {
        checkWorld();
        var level = Minecraft.getInstance().level;
        Entity owner = level == null ? null : level.getEntity(effect.owner());
        if (owner == null) return;
        var basic = ClientRoster.parseBasic(effect.kind());
        if (!basic.event().equals("basic_draw") && !basic.event().equals("basic") && !basic.event().equals("basic_cancel")) return;
        BowCycle previous = attacks.get(effect.owner());
        if (previous != null && (previous.owner != owner || !previous.hero.equals(basic.hero()))) {
            attacks.remove(effect.owner()); previous = null;
        }
        int serial = serial(basic.serial());
        // Epoch, release and mesh age use the same actor-only clock as the six-bone action stack.
        // BASIC owns the full period; a matching release only confirms contact and never supplies another period.
        double visualTick = visualTick(effect.owner());
        switch (basic.event()) {
            case "basic_draw" -> {
                if (previous != null && serial > 0 && previous.serial == serial) return;
                if (attacks.size() >= MAX_ATTACKS && previous == null) attacks.remove(attacks.keySet().iterator().next());
                attacks.put(effect.owner(), new BowCycle(visualTick, effect.duration(), basic.hero(), basic.charged(), owner, serial));
            }
            case "basic" -> {
                if (previous != null && matches(previous, serial) && previous.released < 0) previous.released = visualTick;
            }
            case "basic_cancel" -> {
                if (previous != null && (serial == 0 || matches(previous, serial))) attacks.remove(effect.owner());
            }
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
                cue.actor(), cue.x(), cue.y(), cue.z(), cue.dx(), cue.dy(), cue.dz(), cue.duration()), MatchClient.gameTime(level.getGameTime()));
    }

    public static boolean charged(int entity) { checkWorld(); var cycle = attacks.get(entity); return cycle != null && cycle.charged; }

    static void clear() { attacks.clear(); world = Minecraft.getInstance().level; generation = ArenaCatalog.clientSnapshot(); }
    static void clear(int entity) { attacks.remove(entity); }

    private static void checkWorld() {
        if (world != Minecraft.getInstance().level || generation != ArenaCatalog.clientSnapshot()) clear();
    }

    static void tick(long now) {
        checkWorld();
        // A viewer may stop tracking the attacker before its contact packet.
        var level = Minecraft.getInstance().level;
        attacks.entrySet().removeIf(entry -> {
            BowCycle cycle = entry.getValue();
            if (level == null || level.getEntity(entry.getKey()) != cycle.owner || !cycle.owner.isAlive()) return true;
            double visualTick = visualTick(entry.getKey());
            return cycle.released >= 0 ? visualTick >= cycle.released + cycle.visualRecovery
                    : visualTick > cycle.start + cycle.windup + 20;
        });
    }

    /** Skill strings follow the same retimed skeleton as the fingers, even when an area cue skips WINDUP. */
    public static int weaponFrame(String hero, int entity, float partialTick) {
        if (ClientRoster.hasBasicIcon(hero) && ClientRoster.bow(hero)) {
            var animator = ActorAnimatorStore.get(entity);
            if (animator != null) {
                var clip = animator.activeClip();
                if (clip != null && clip.id().startsWith(hero + "/") && !clip.id().endsWith("/attack"))
                    return skillFrame(clip, animator.activeClipMs(ActorAnimatorStore.nowMs(entity)));
            }
        }
        return pose(entity, partialTick).frame();
    }

    static int skillFrame(AnimationClip clip, double elapsedMs) {
        if (elapsedMs < 0) return -1;
        if (clip.id().equals("parched/q_charge")) {
            // The draw has no release event. Match the wrist samples, then hold the
            // nocked arrow until the separate shot or a cancellation arrives.
            var hand = clip.tracks().get("hand_l");
            if (hand == null || hand.size() < 4) return -1;
            for (int i = 0; i < 3; i++)
                if (elapsedMs < (hand.get(i).timeMs() + hand.get(i+1).timeMs()) * .5) return i;
            return 3;
        }
        if (clip.notifies().isEmpty()) return -1;
        var release = clip.notifies().getFirst();
        if (AnimationNotify.SOCKET_VFX.equals(release.type()) && "socket=LeftHandSocket".equals(release.payload()))
            return castFrame(elapsedMs, release.timeMs());
        // A free-hand spell or trap must not inherit a prior basic attack's arrow.
        return -1;
    }

    static int castFrame(double elapsedMs, double releaseMs) {
        if (elapsedMs < 0 || releaseMs <= 0) return -1;
        if (elapsedMs >= releaseMs) {
            double recoil = elapsedMs - releaseMs;
            return recoil < 65 ? 4 : recoil < 135 ? 5 : -1;
        }
        // Nearest sample of the nock (.25), pull (.54), and full draw (.82).
        double t = elapsedMs / releaseMs;
        return t < .125 ? 0 : t < .395 ? 1 : t < .68 ? 2 : 3;
    }

    public static Pose pose(int entity, float partialTick) {
        checkWorld();
        BowCycle cycle = attacks.get(entity);
        var level = Minecraft.getInstance().level;
        if (cycle == null || level == null || level.getEntity(entity) != cycle.owner || !cycle.owner.isAlive()) return REST;
        double now = visualTick(entity);
        var basic = PlayerActions.basicView(entity);
        boolean matching = basic != null && basic.serial() == cycle.serial;
        boolean released = matching ? basic.released() : cycle.released >= 0;
        float load = matching ? basic.windupProgress() : (float)Math.clamp((now-cycle.start)/cycle.windup,0,1);
        float recovery = matching ? basic.recoveryProgress() : released
                ? (float)Math.clamp((now-cycle.released)/cycle.visualRecovery,0,1) : 0;
        if (released && recovery >= 1) return REST;
        if (!ClientRoster.bow(cycle.hero)) {
            // Existing generic meshes keep their period frame mapping; the active rig supplies the exact same contact stage.
            float contact = (float)cycle.windup / cycle.period;
            float phase = released ? contact+(1-contact)*recovery : contact*load;
            return new Pose(Math.min(5,(int)(phase*6)),(float)Math.sin(Math.PI*phase),0,
                    released ? (float)Math.sin(Math.PI*recovery) : 0);
        }
        if (!released) {
            float raise = smooth(Math.min(1, (load + .03F) / .52F));
            float draw = smooth(Math.clamp((load - .14F) / .75F, 0, 1));
            return new Pose(Math.min(3, (int)(load * 4)), raise, draw, 0);
        }
        float phase = recovery;
        float recoil = (float)(Math.sin(Math.PI * Math.min(1, phase * 2.1)) * (1 - phase));
        return new Pose(phase < .42F ? 4 : 5, 1 - smooth(phase), 1 - smooth(Math.min(1, phase * 3)), recoil);
    }

    private static double visualTick(int actor) {
        // Same sub-tick epoch as PlayerActions; integer world ticks can skip most of a one-tick draw on packet arrival.
        return ClientHitFeedback.animationTicks(actor, GpuSkillFx.visualTimeNanos()/50_000_000.0);
    }

    private static boolean matches(BowCycle cycle, int serial) { return cycle.serial == serial; }
    private static int serial(String value) {
        try { return value.isEmpty() ? 0 : Math.max(0,Integer.parseInt(value)); }
        catch (NumberFormatException ignored) { return 0; }
    }
    private static float smooth(float value) { return value * value * (3 - 2 * value); }
}
