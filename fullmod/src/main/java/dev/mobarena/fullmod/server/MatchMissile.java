package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.MatchPackets.Flight;
import net.minecraft.world.phys.Vec3;

/** Homing unit attacks advance at the room clock (20 Hz), independently of native tick rate. */
final class MatchMissile {
    enum Kind {
        TOWER(0, .87), ARCHER(1, .68), CANNON(2, .59);
        final int wire;
        final double step;
        Kind(int wire, double step) { this.wire = wire; this.step = step; }
    }

    // Room steps are 50 ms. Keep the familiar launch speed, then let long shots catch up.
    private static final int TOWER_STEPS = 40, MINION_STEPS = 32;
    private static final double TOWER_TOP_SPEED = 25.0 / 20;
    private final int id, side;
    private final Kind kind;
    private Vec3 head;
    private int steps;
    private boolean done;

    MatchMissile(int id, int side, Kind kind, Vec3 origin) {
        this.id = id;
        this.side = side;
        this.kind = kind;
        head = origin;
    }

    Flight launch() { return new Flight(id, kind.wire, side, head, head, false); }

    private double speed() {
        if (kind != Kind.TOWER) return kind.step;
        double t = Math.clamp((steps - 9) / 16.0, 0, 1);
        return kind.step + (TOWER_TOP_SPEED - kind.step) * t * t * (3 - 2 * t);
    }

    Flight advance(Vec3 aim) {
        if (done || ++steps > (kind == Kind.TOWER ? TOWER_STEPS : MINION_STEPS)) return null;
        Vec3 from = head;
        double distance = from.distanceTo(aim);
        if (!Double.isFinite(distance)) return null;
        double travel = speed();
        done = distance <= travel;
        head = done ? aim : from.lerp(aim, travel / distance);
        return new Flight(id, kind.wire, side, from, head, done);
    }

    /** Heat belongs to the tower. A switch of target cannot erase a recent champion contact. */
    static final class TowerHeat {
        private int stacks, expiry;
        static double base(int roomAge) {
            // Scale to the arena's champion health pool, reaching the cap at 13:30.
            return 150 + 90 * Math.clamp((roomAge - 30 * 20) / (780.0 * 20), 0, 1);
        }

        float contact(int now) {
            if (now >= expiry) stacks = 0;
            float power = (float)(base(now) * (1 + .5 * stacks));
            stacks = Math.min(3, stacks + 1);
            expiry = now + 5 * 20;
            return power;
        }
    }
}
