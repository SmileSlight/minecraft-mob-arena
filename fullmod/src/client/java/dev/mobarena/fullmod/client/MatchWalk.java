package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.data.CombatRadii;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.match.MatchMap;
import dev.mobarena.fullmod.match.MatchPath;
import dev.mobarena.fullmod.visual.MatchStructureArt;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/** Ground orders feed normal movement, with lane navigation in matches and direct steering in practice. */
public final class MatchWalk {
    private static MatchWalk current;
    private static MoveMarker marker;
    private final LocalPlayer owner;
    private final String hero;
    private final boolean classic;
    private final int room, round;
    private final MatchMap map;
    private final MatchPath path;
    private final double push;
    private Vec3 goal, origin;
    private int started, progressed;

    private MatchWalk(LocalPlayer owner) {
        this.owner = owner;
        hero = SkeletonClient.hero();
        classic = CombatPreferences.classic();
        room = number("room");
        round = number("round");
        map = MatchClient.playing() ? ClientMatchMap.from(MatchClient.state()) : null;
        path = map == null ? null : new MatchPath(map);
        var profile = CombatRadii.of(ClientRoster.hero(hero));
        push = profile == null ? owner.getBbWidth() * .5 : profile.push();
    }

    private static int number(String key) {
        return (int)ClientRoster.number(MatchClient.state(), key, 0);
    }

    private static boolean ready(Minecraft mc) {
        return mc.level != null && mc.player != null && mc.player.isAlive() && !mc.player.isSpectator()
                && SkeletonClient.active() && !MatchClient.paused() && MobaCamera.active()
                && (MatchClient.playing() ? number("respawn") <= 0 : CombatPreferences.classic())
                && mc.screen == null && mc.getOverlay() == null && mc.isWindowActive();
    }

    private boolean sameOrder(LocalPlayer player) {
        return owner == player && classic == CombatPreferences.classic() && hero.equals(SkeletonClient.hero())
                && room == number("room") && round == number("round")
                && map == (MatchClient.playing() ? ClientMatchMap.from(MatchClient.state()) : null);
    }

    static void init() {
        WorldRenderEvents.BEFORE_ENTITIES.register(context -> {
            if (marker == null) return;
            var mc = Minecraft.getInstance();
            var frame = marker.frame(System.nanoTime());
            if (frame == null || !ready(mc) || !CombatPreferences.classic()) marker = null;
            else if (!mc.options.hideGui) marker.draw(context, frame);
        });
    }

    static boolean go(Vec3 ground) {
        var mc = Minecraft.getInstance();
        if (!ready(mc) || !Double.isFinite(ground.x) || !Double.isFinite(ground.y) || !Double.isFinite(ground.z)) return false;
        var walk = current != null && current.sameOrder(mc.player) ? current : new MatchWalk(mc.player);
        var map = walk.map;
        walk.origin = mc.player.position();
        if (map == null) {
            // Practice and free hero selection have no match terrain or tower snapshot.
            walk.goal = ground;
        } else {
            if (!map.inside(walk.origin)) { cancel(); return false; }
            double edge = MatchMap.HALF - 2;
            double cx = map.centerX() + .5, cz = map.centerZ() + .5;
            Vec3 request = new Vec3(Math.clamp(ground.x, cx - edge, cx + edge), map.groundY(), Math.clamp(ground.z, cz - edge, cz + edge));
            walk.path.towers(ClientTowers.centers());
            walk.goal = walk.path.clickGoal(walk.origin, request, mc.player.getBbWidth() * .5, walk.push);
        }
        walk.started = walk.progressed = mc.player.tickCount;
        current = walk.goal == null ? null : walk;
        marker = MoveMarker.forOrder(walk.classic, walk.goal, System.nanoTime());
        return current != null;
    }

    static Vec3 destination() { return current == null ? null : current.goal; }

    static void cancel() {
        current = null;
        marker = null;
    }

    /** A cast key held across a focus or control change must never feed movement or cancel a walk. */
    public static Input withoutDirections(Input keys) {
        if (!keys.forward() && !keys.backward() && !keys.left() && !keys.right()) return keys;
        return new Input(false, false, false, false, keys.jump(), keys.shift(), keys.sprint());
    }

    /** Called after vanilla polls the keyboard, before camera compensation and movement locks. */
    public static Vec2 input(Input keys) {
        var walk = current;
        if (walk == null) return null;
        var mc = Minecraft.getInstance();
        if (keys.forward() || keys.backward() || keys.left() || keys.right() || (keys.jump() && !ClientControl.locksJump())
                || !ready(mc) || !walk.sameOrder(mc.player) || ClientMotion.driving()) {
            cancel();
            return null;
        }
        if (ClientControl.locksMove()) return null;
        return walk.step(mc);
    }

    private Vec2 step(Minecraft mc) {
        Vec3 from = owner.position();
        int tick = owner.tickCount, scale = EngineClock.scale(mc.level);
        if (from.subtract(origin).horizontalDistanceSqr() > .25) {
            origin = from;
            progressed = tick;
        }
        // Stop inside a fraction of a block. Abandon an obstructed order instead of endlessly
        // walking into a temporary wall, or resuming a stale order after the next respawn.
        if (arrived(from, goal)) {
            // Even a click at our feet should finish its short confirmation pulse.
            current = null;
            return null;
        }
        if (map != null && !map.inside(from)
                || tick - progressed > 50 * scale || tick - started > 2400 * scale) {
            cancel();
            return null;
        }
        Vec3 direction;
        if (path == null) {
            direction = goal.subtract(from);
        } else {
            path.towers(ClientTowers.centers());
            direction = path.next(owner, goal, tick / scale, push,
                    unit -> MatchStructureArt.anchor(unit) && CombatVisibility.entity(mc, unit));
        }
        return screenInput(direction, MobaCamera.yaw());
    }

    // Input transmits discrete directions for passives (e.g. the illusioner's post-shot hop).
    // Keep the analog move vector for travel, but send the closest of the eight screen directions.
    public static Input directionKeys(Vec2 order, boolean shift) {
        float threshold = .38268343f; // sin(22.5°) on a normalized vector
        return new Input(order.y >= threshold, order.y <= -threshold,
                order.x >= threshold, order.x <= -threshold, false, shift, false);
    }

    static boolean arrived(Vec3 from, Vec3 goal) {
        return from.subtract(goal).horizontalDistanceSqr() <= .30 * .30;
    }

    // Movement and facing both consume screen-space input, independently of the hero's combat yaw.
    static Vec2 screenInput(Vec3 direction, float yaw) {
        if (direction.horizontalDistanceSqr() < .01) return null;
        Vec3 input = direction.multiply(1, 0, 1).normalize().yRot((float)Math.toRadians(yaw));
        return new Vec2((float)input.x, (float)input.z);
    }
}
