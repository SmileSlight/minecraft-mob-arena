package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.data.CombatRadii;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.match.MatchMap;
import dev.mobarena.fullmod.match.MatchPath;
import dev.mobarena.fullmod.visual.MatchStructureArt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/** A remote ground click issues one walk order. No teleports, forced velocities or chunk requests. */
public final class MatchWalk {
    private static MatchWalk current;
    private final LocalPlayer owner;
    private final int room, round;
    private final MatchMap map;
    private final MatchPath path;
    private final double push;
    private Vec3 goal, origin;
    private int started, progressed;

    private MatchWalk(LocalPlayer owner) {
        this.owner = owner;
        room = number("room");
        round = number("round");
        map = ClientMatchMap.from(MatchClient.state());
        path = new MatchPath(map);
        var profile = CombatRadii.of(ClientRoster.hero(SkeletonClient.hero()));
        push = profile == null ? owner.getBbWidth() * .5 : profile.push();
    }

    private static int number(String key) {
        return (int)ClientRoster.number(MatchClient.state(), key, 0);
    }

    private static boolean ready(Minecraft mc) {
        return mc.level != null && mc.player != null && mc.player.isAlive() && !mc.player.isSpectator()
                && MatchClient.playing() && !MatchClient.paused() && MobaCamera.active() && number("respawn") <= 0
                && mc.screen == null && mc.getOverlay() == null;
    }

    private boolean sameOrder(LocalPlayer player) {
        return owner == player && room == number("room") && round == number("round")
                && map == ClientMatchMap.from(MatchClient.state());
    }

    static boolean go(double x, double z) {
        var mc = Minecraft.getInstance();
        if (!ready(mc) || !Double.isFinite(x) || !Double.isFinite(z)) return false;
        var walk = current != null && current.sameOrder(mc.player) ? current : new MatchWalk(mc.player);
        var map = walk.map;
        if (!map.inside(mc.player.position())) return false;
        double edge = MatchMap.HALF - 2;
        double cx = map.centerX() + .5, cz = map.centerZ() + .5;
        Vec3 request = new Vec3(Math.clamp(x, cx - edge, cx + edge), map.groundY(), Math.clamp(z, cz - edge, cz + edge));
        walk.origin = mc.player.position();
        walk.path.towers(ClientTowers.centers());
        walk.goal = walk.path.clickGoal(walk.origin, request, mc.player.getBbWidth() * .5, walk.push);
        walk.started = walk.progressed = mc.player.tickCount;
        current = walk.goal == null ? null : walk;
        return current != null;
    }

    static Vec3 destination() { return current == null ? null : current.goal; }

    static void cancel() { current = null; }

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
        if (!map.inside(from) || from.subtract(goal).horizontalDistanceSqr() <= .30 * .30
                || tick - progressed > 50 * scale || tick - started > 2400 * scale) {
            cancel();
            return null;
        }
        path.towers(ClientTowers.centers());
        var direction = path.next(owner, goal, tick / scale, push,
                unit -> MatchStructureArt.anchor(unit) && CombatVisibility.entity(mc, unit));
        if (direction.horizontalDistanceSqr() < .01) return null;
        // The next stage expects WASD in screen space. Invert its rotation for all three cameras.
        Vec3 input = direction.yRot((float)Math.toRadians(MobaCamera.yaw()));
        return new Vec2((float)input.x, (float)input.z);
    }
}
