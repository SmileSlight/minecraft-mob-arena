package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.HeroHover;
import dev.mobarena.fullmod.visual.GpuSkillFx;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;

/** Server-owned form state, sampled as a render offset without moving the real player. */
public final class ClientHover {
    private static final int MAX_ACTORS = 1024;
    private static final long TRANSITION_NANOS = 300_000_000L, PENDING_NANOS = 10_000_000_000L;
    private static final Map<Integer, Hover> ACTORS = new LinkedHashMap<>();
    private static ClientLevel world;
    private static ArenaCatalog.Snapshot catalog;

    private static final class Hover {
        final String hero;
        final HeroHover definition;
        final long received;
        Player owner;
        boolean active;
        double from, target;
        long changed;

        Hover(String hero, HeroHover definition, boolean active, long now) {
            this.hero = hero;
            this.definition = definition;
            this.active = active;
            received = changed = now;
        }

        double weight(long now) {
            double time = Math.clamp((now - changed) / (double) TRANSITION_NANOS, 0, 1);
            return from + (target - from) * time * time * (3 - 2 * time);
        }

        void target(double value, long now) {
            if (target == value) return;
            from = weight(now);
            target = value;
            changed = now;
        }
    }

    private ClientHover() {}

    public static void receive(Wire.HoverState value) {
        checkContext();
        if (world == null || value.entity() < 0 || value.revision() != catalog.revision()) return;
        Hover previous = ACTORS.get(value.entity());
        if (value.hero().isEmpty()) {
            if (!value.active()) clear(value.entity());
            return;
        }
        var hero = catalog.hero(value.hero());
        String appearance = HeroAppearance.all().get(value.entity());
        if (hero == null || appearance != null && !appearance.equals(value.hero())) return;
        HeroHover definition = HeroHover.read(hero);
        if (!definition.enabled()) { clear(value.entity()); return; }
        var entity = world.getEntity(value.entity());
        boolean sameOwner = previous != null && (previous.owner == null
                || previous.owner == entity && !previous.owner.isRemoved());
        if (sameOwner && previous.hero.equals(value.hero())) {
            previous.active = value.active();
            updateTarget(previous, previous.owner, now());
            return;
        }
        if (!value.active()) { clear(value.entity()); return; }
        if (!ACTORS.containsKey(value.entity()) && ACTORS.size() >= MAX_ACTORS)
            ACTORS.remove(ACTORS.keySet().iterator().next());
        // Tracking packets may precede the vanilla entity spawn; retain a bounded pending entry.
        ACTORS.put(value.entity(), new Hover(value.hero(), definition, true, now()));
    }

    public static void tick() {
        checkContext();
        if (world == null || ACTORS.isEmpty()) return;
        long now = now();
        ACTORS.entrySet().removeIf(entry -> {
            Hover hover = entry.getValue();
            var entity = world.getEntity(entry.getKey());
            String appearance = HeroAppearance.all().get(entry.getKey());
            if (appearance != null && !appearance.equals(hover.hero)) return true;
            if (entity == null) return hover.owner != null || now - hover.received > PENDING_NANOS;
            if (!(entity instanceof Player player) || hover.owner != null && hover.owner != player) return true;
            hover.owner = player;
            if (appearance == null && now - hover.received > PENDING_NANOS) return true;
            updateTarget(hover, player, now);
            return !hover.active && hover.weight(now) <= .0001;
        });
    }

    /** Logical form, independent of the current visual lift and pose suppression. */
    public static boolean active(int actor) {
        var corpse = CorpseCaptureScope.actor(actor);
        if (corpse != null) return corpse.dragonHover();
        checkContext();
        Hover hover = ACTORS.get(actor);
        if (hover == null || !hover.active || world == null
                || !hover.hero.equals(HeroAppearance.all().get(actor))) return false;
        var entity = world.getEntity(actor);
        return entity instanceof Player && (hover.owner == null || hover.owner == entity);
    }

    /** World-Y displacement shared by the avatar root, held model and ribbon endpoints. */
    public static double offset(int actor) {
        if (CorpseCaptureScope.actor(actor) != null) return 0;
        checkContext();
        Hover hover = ACTORS.get(actor);
        if (hover == null || world == null || !hover.hero.equals(HeroAppearance.all().get(actor))) return 0;
        if (!(world.getEntity(actor) instanceof Player player)) return 0;
        if (hover.owner != null && hover.owner != player) { clear(actor); return 0; }
        hover.owner = player;
        long now = now();
        updateTarget(hover, player, now);
        if (!visible(player) || poseSuppressed(player)) return 0;
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        if (camera.entity() == player && !camera.isDetached()) return 0;
        double ticks = hover.hero.equals("wither")
                ? dev.mobarena.fullmod.engine.EngineClock.engineTicksToLegacy(
                        MatchClient.gameTime(world.getGameTime()) + (MatchClient.paused() ? 0
                                : Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false)), world)
                : now / 50_000_000.0;
        return hover.weight(now)*dev.mobarena.fullmod.data.WitherCastOrigins.hover(hover.definition,ticks,actor);
    }

    static void appearanceChanged(int actor, String hero) {
        Hover hover = ACTORS.get(actor);
        if (hero.isEmpty() || hover != null && !hover.hero.equals(hero)) clear(actor);
    }

    public static void clear(int actor) { ACTORS.remove(actor); }

    public static void clear() {
        ACTORS.clear();
        world = Minecraft.getInstance().level;
        catalog = ArenaCatalog.clientSnapshot();
    }

    private static void checkContext() {
        var level = Minecraft.getInstance().level;
        var snapshot = ArenaCatalog.clientSnapshot();
        if (world == level && catalog == snapshot) return;
        ACTORS.clear();
        world = level;
        catalog = snapshot;
    }

    private static void updateTarget(Hover hover, Player player, long now) {
        boolean ready = player != null && visible(player) && !poseSuppressed(player)
                && player.onGround() && !ClientMotion.motionActive(player.getId());
        hover.target(hover.active && ready ? 1 : 0, now);
    }

    private static boolean visible(Player player) {
        var viewer = Minecraft.getInstance().player;
        return player.isAlive() && !player.isSpectator() && !player.isInvisible()
                && (viewer == null || !player.isInvisibleTo(viewer));
    }

    private static boolean poseSuppressed(Player player) {
        return player.isSleeping() || player.isPassenger() || player.isSwimming()
                || player.getPose() == Pose.SWIMMING || player.isFallFlying() || player.getAbilities().flying;
    }

    private static long now() { return GpuSkillFx.visualTimeNanos(); }
}
