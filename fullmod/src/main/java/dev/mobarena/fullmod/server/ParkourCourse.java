package dev.mobarena.fullmod.server;

import java.util.List;
import net.minecraft.world.phys.Vec3;

/** Shared course coordinates, landing rules and personal obstacle timers. Time is the 20 Hz hub clock. */
final class ParkourCourse {
    static final int X = 4352, Y = 224, Z = 4096, HALF = 75, LOW = -23, HIGH = 46;
    enum Kind { GATE, STEP, ICE, TUNNEL, DROP, EMBER, BRIDGE, SIGNAL, RELAY, PIN }
    record Stage(String name, String hint, int color) {}
    static final List<Stage> STAGES = List.of(
            new Stage("晨曦前庭", "沿金箭疾跑跳，水晶台存档", 0x78EAFF),
            new Stage("冰川飞渡", "冰面助跑，白石台收步转向", 0x8FFFFF),
            new Stage("翠竹低廊", "按住潜行过低檐，出廊再跳", 0x92F69C),
            new Stage("紫晶落谷", "低头看紫晶台，从边缘跃下", 0xDE9CFF),
            new Stage("熔炉快线", "红台限时离开，青台可休息", 0xFF9062),
            new Stage("风铃栈道", "沿独木桥走到金色末端起跳", 0xFFE4A6),
            new Stage("星罗灯阵", "绿灯起跳，空中变红也安全", 0x9DE9FF),
            new Stage("王冠试炼", "滑冰过桥，跳过金柱和红台", 0xFFE171));

    record Pad(int x, int z, int height, int rx, int rz, Kind kind) {
        Pad(int x, int z, int height, int rx, int rz) { this(x, z, height, rx, rz, Kind.STEP); }
        boolean gate() { return kind == Kind.GATE; }
        boolean checkpoint() { return gate() || kind == Kind.RELAY; }
        Vec3 center() { return new Vec3(X + x + .5, Y + height, Z + z + .5); }
        Vec3 approachFrom(Pad previous) {
            int mx = Math.max(0, rx - 1), mz = Math.max(0, rz - 1);
            return center().add(Math.clamp(previous.x - x, -mx, mx), 0, Math.clamp(previous.z - z, -mz, mz));
        }
        boolean over(Vec3 at) {
            // Include the edge where the player's collision box is still supported.
            return Math.abs(at.x - (X + x + .5)) < rx + .801 && Math.abs(at.z - (Z + z + .5)) < rz + .801;
        }
    }

    static Pad gate(int x, int z, int h) { return new Pad(x, z, h, 4, 4, Kind.GATE); }
    static Pad step(int x, int z, int h) { return new Pad(x, z, h, 1, 1); }
    static Pad pin(int x, int z, int h) { return new Pad(x, z, h, 0, 0, Kind.PIN); }
    private static Pad ice(int x, int z, int h) { return new Pad(x, z, h, 2, 2, Kind.ICE); }
    private static Pad tunnel(int x, int z, int h) { return new Pad(x, z, h, 4, 2, Kind.TUNNEL); }
    private static Pad drop(int x, int z, int h) { return new Pad(x, z, h, 2, 2, Kind.DROP); }
    private static Pad ember(int x, int z, int h) { return new Pad(x, z, h, 1, 1, Kind.EMBER); }
    private static Pad relay(int x, int z, int h) { return new Pad(x, z, h, 1, 1, Kind.RELAY); }
    private static Pad signal(int x, int z, int h) { return new Pad(x, z, h, 1, 1, Kind.SIGNAL); }

    static final List<Pad> COURSE = List.of(
            gate(0, 0, 0), step(7, 0, 0), step(11, 1, 0), step(15, 3, 1), step(19, 2, 1),
            step(24, 0, 1), step(28, -1, 2), step(33, 0, 2),
            gate(40, 0, 2), ice(40, -9, 2), ice(40, -16, 2), new Pad(40, -23, 2, 2, 2),
            ice(41, -29, 3), ice(43, -36, 3),
            gate(44, -44, 3), tunnel(34, -44, 3), step(27, -45, 3), step(23, -46, 4),
            tunnel(16, -46, 4), step(9, -46, 5),
            gate(2, -46, 5), step(-5, -46, 5), drop(-10, -48, 2), step(-15, -50, 2),
            drop(-20, -51, -1), new Pad(-26, -49, -1, 2, 1), drop(-32, -46, -4), step(-37, -45, -4),
            gate(-44, -45, -4), ember(-44, -38, -4), ember(-45, -34, -3), ember(-47, -30, -3),
            relay(-49, -25, -3), ember(-51, -21, -2), ember(-52, -17, -2), ember(-50, -13, -1), ember(-49, -9, -1),
            gate(-49, -2, -1), new Pad(-49, 7, -1, 0, 3, Kind.BRIDGE), step(-47, 13, -1),
            new Pad(-46, 19, 0, 0, 3, Kind.BRIDGE), step(-45, 25, 0), new Pad(-47, 30, 1, 0, 2, Kind.BRIDGE),
            gate(-47, 38, 1), signal(-40, 38, 1), step(-35, 38, 1), signal(-31, 36, 2),
            relay(-26, 35, 2), signal(-22, 36, 3), step(-17, 37, 3), signal(-12, 36, 3),
            gate(-5, 36, 4), ice(4, 36, 4), relay(10, 36, 4), new Pad(15, 36, 5, 2, 0, Kind.BRIDGE),
            step(20, 37, 5), pin(23, 37, 5), relay(26, 37, 5), ember(30, 38, 6), ember(35, 39, 6),
            step(40, 38, 6), gate(47, 38, 7));
    static final int FINISH = COURSE.size() - 1;
    static final int FIRST_RED = 18, GREEN = 34, PERIOD = FIRST_RED + GREEN;

    private ParkourCourse() {}

    // The allowed gap is the distance between real block edges, not marker centers.
    static void checkJump(Pad a, Pad b) {
        int dx = Math.max(0, Math.abs(a.x - b.x) - a.rx - b.rx - 1);
        int dz = Math.max(0, Math.abs(a.z - b.z) - a.rz - b.rz - 1);
        int gap = dx * dx + dz * dz, rise = b.height - a.height;
        if (rise < -3 || rise > 1 || (rise < 0) != (b.kind == Kind.DROP) || gap == 0 || gap > (rise > 0 ? 1 : 4))
            throw new IllegalStateException("Unsafe parkour jump " + a + " -> " + b);
    }

    enum Result { MOVING, LANDED, SAVED, STAGE, FINISHED, FELL, MISSED, CLOSED, BURNED, OUT_OF_RANGE }

    /** A private clock per runner prevents one player's traffic lights or embers from affecting others. */
    static class Progress {
        int checkpoint, pad, stage, air, sinceLanding, grace;
        private int lastGreen;
        private double burst;
        private Vec3 last;
        boolean started;

        Vec3 reset() {
            pad = checkpoint;
            last = COURSE.get(pad).center();
            sinceLanding = air = 0;
            lastGreen = -100;
            burst = 0;
            grace = 4;
            return last;
        }

        boolean green() { return sinceLanding % PERIOD >= FIRST_RED; }
        int signalTicks() { return (green() ? PERIOD : FIRST_RED) - sinceLanding % PERIOD; }
        int emberTicks() { return (stage == STAGES.size() - 1 ? 32 : 46) - sinceLanding; }

        Result sample(Vec3 pos, boolean onGround) {
            if (pad == FINISH) return Result.FINISHED;
            if (!started && pos.distanceToSqr(COURSE.getFirst().center()) > .3) started = true;
            if (grace > 0) {
                grace--;
                last = pos;
                return Result.MOVING;
            }
            Pad here = COURSE.get(pad), next = COURSE.get(pad + 1);
            Vec3 delta = pos.subtract(last);
            last = pos;
            sinceLanding++;
            burst = Math.max(0, burst + delta.horizontalDistance() - .47);
            if (pos.y < Y + LOW || Math.abs(Math.floor(pos.x) - X) > HALF || Math.abs(Math.floor(pos.z) - Z) > HALF
                    || burst > 2.2 || delta.y > 1.55 || pos.y > Y + here.height + 1.95) return Result.OUT_OF_RANGE;
            if (pos.y < Y + Math.min(here.height, next.height) - 2.2) return Result.FELL;

            double dy = pos.y - (Y + next.height);
            // A fast runner can already be jumping again at the next 20 Hz sample.
            // Only start a signal's departure clock once the player is actually supported.
            boolean touched = next.over(pos) && dy >= -.03 && (dy <= .08 && onGround
                    || next.kind != Kind.SIGNAL && pad + 1 < FINISH && dy <= .23 && delta.y < 0);
            if (touched) {
                if (sinceLanding < 5) return Result.MISSED;
                pad++;
                sinceLanding = air = 0;
                lastGreen = -100;
                if (pad == FINISH) return Result.FINISHED;
                if (next.checkpoint()) checkpoint = pad;
                if (next.gate()) {
                    stage++;
                    return Result.STAGE;
                }
                return next.checkpoint() ? Result.SAVED : Result.LANDED;
            }
            boolean supported = here.over(pos) && Math.abs(pos.y - Y - here.height) <= .08 && onGround;
            if (supported) {
                air = 0;
                if (here.kind == Kind.EMBER && emberTicks() <= 0) return Result.BURNED;
                if (here.kind == Kind.SIGNAL && green()) lastGreen = sinceLanding;
            } else {
                // Judge departure, never the color seen while airborne or on arrival.
                if (air == 0 && here.kind == Kind.SIGNAL && !green() && sinceLanding - lastGreen > 3)
                    return Result.CLOSED;
                if (++air > 22 || onGround && !here.over(pos) && !next.over(pos)) return Result.MISSED;
            }
            return Result.MOVING;
        }
    }
}
