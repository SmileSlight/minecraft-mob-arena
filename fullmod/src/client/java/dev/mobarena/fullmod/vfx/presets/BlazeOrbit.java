package dev.mobarena.fullmod.vfx.presets;

import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientArenaGeometry;
import dev.mobarena.fullmod.client.ClientStatusCounts;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.client.HeroAppearance;
import dev.mobarena.fullmod.client.MatchClient;
import dev.mobarena.fullmod.data.BlazeOrbitRange;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.vfx.math.Easing;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.data.BlazeOrbitRange.*;

/** One travelling footprint per visible Blaze. The rods mark the track, not the outer damage edge. */
public final class BlazeOrbit {
    private static final Map<Integer, BlazeOrbit> ACTIVE = new HashMap<>();
    private static final int RODS = 12;
    private long expandedUntil, overheatedUntil;
    private double expandedRadius = EXPANDED.track, overheatedRadius = OVERHEATED.track;
    private double angle, lastTick = -1;

    private BlazeOrbit() {}

    public static void clear() { ACTIVE.clear(); }
    public static void endActor(int actor) { ACTIVE.remove(actor); }

    public static boolean fx(Wire.Fx fx) {
        boolean overheat = OVERHEATED.kind().equals(fx.kind());
        if (!overheat && !EXPANDED.kind().equals(fx.kind())) return false;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !RosterVfx.enabled("blaze")) return false;
        long until = MatchClient.gameTime(level.getGameTime()) + Math.max(0, fx.duration());
        BlazeOrbit orbit = ACTIVE.computeIfAbsent(fx.owner(), id -> new BlazeOrbit());
        // A Q can also trigger overheat. Keep both clocks, but submit only the winning footprint.
        if (overheat) {
            orbit.overheatedUntil = until;
            if (fx.dx() > 0 && Float.isFinite(fx.dx())) orbit.overheatedRadius = fx.dx();
        } else {
            orbit.expandedUntil = until;
            if (fx.dx() > 0 && Float.isFinite(fx.dx())) orbit.expandedRadius = fx.dx();
        }
        return true;
    }

    public static void frame(ClientLevel level, float partial) {
        if (!RosterVfx.enabled("blaze")) return;
        var client = Minecraft.getInstance();
        var heroes = HeroAppearance.all();
        double tick = MatchClient.gameTime(level.getGameTime()) + partial;
        ACTIVE.entrySet().removeIf(e -> !"blaze".equals(heroes.get(e.getKey()))
                && tick >= Math.max(e.getValue().overheatedUntil, e.getValue().expandedUntil));
        for (var hero : heroes.entrySet()) {
            if (!"blaze".equals(hero.getValue())) continue;
            int id = hero.getKey();
            if (!(level.getEntity(id) instanceof LivingEntity actor) || !CombatVisibility.entity(client, actor)
                    || ClientStatusCounts.count(id, "break_passive") > 0) continue;
            Vec3 at = ClientArenaGeometry.groundAnchor(actor, actor.getPosition(partial));
            if (!CombatVisibility.region(client, at)) continue;
            ACTIVE.computeIfAbsent(id, ignored -> new BlazeOrbit()).draw(level, id, at, tick);
        }
    }

    static CombatFootprint footprint(BlazeOrbitRange orbit, Vec3 at, double track) {
        float radius = (float)orbit.outer(track);
        float inner = (float)(orbit.inner(track) / radius);
        return new CombatFootprint(inner > 0 ? "ring" : "round", at, new Vec3(0, 0, 1), radius, radius, 360, inner);
    }

    private void draw(ClientLevel level, int id, Vec3 at, double tick) {
        var mode = BlazeOrbitRange.active(overheatedUntil > tick, expandedUntil > tick);
        double track = switch (mode) {
            case NORMAL -> NORMAL.track;
            case EXPANDED -> expandedRadius;
            case OVERHEATED -> overheatedRadius;
        };
        double seconds = EngineClock.ticksToSeconds(tick, level);
        double remaining = mode == NORMAL ? 1 : EngineClock.ticksToSeconds(
                (mode == OVERHEATED ? overheatedUntil : expandedUntil) - tick, level);
        double age = mode == NORMAL ? seconds : Math.max(0, mode.seconds() - remaining);
        // In default NORMAL state, the 12 orbiting 3D Blaze rods cleanly define the ring without a loud floor circle.
        if (mode != NORMAL) {
            RosterVfx.field("blaze", "cage", id, footprint(mode, at, track), age, remaining, true, false);
        }

        // The combat edge stays fixed until expiry. Only the twelve light shafts fold back inward.
        if (lastTick >= 0) angle = (angle + Math.max(0, tick - lastTick) * mode.radiansPerTick()) % Math.TAU;
        lastTick = tick;
        double height = 1 - Easing.EASE_OUT_CUBIC.apply((float)(1 - remaining / RosterVfx.timing().collapse()));
        double radius = NORMAL.track + (track - NORMAL.track) * height;
        for (int i = 0; i < RODS; i++) {
            double phase = angle + Math.TAU * i / RODS;
            double bob = .54 + (i % 3) * .22 + .11 * Math.sin(4 * seconds + i);
            Vec3 center = at.add(radius * Math.cos(phase), .45 + (bob - .45) * height, radius * Math.sin(phase));
            RosterVfx.rod(center, (float)(seconds + i * .089));
        }
    }
}
