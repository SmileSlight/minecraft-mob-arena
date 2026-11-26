package dev.mobarena.fullmod.client;

import com.google.gson.JsonParser;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.movement.MotionCurve;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/** Follow approved waypoints through vanilla input/physics, never by applying client positions. */
public final class ClientNavigation {
    private static List<Vec3> path = List.of();
    private static String encoded = "";
    private static int sequence, index;
    private static long until;
    private static boolean attacking;

    private ClientNavigation() {}

    static void pending(int request) { sequence = request; path = List.of(); encoded = ""; index = 0; attacking = false; }

    static void receive(Wire.NavPath packet) {
        var client = Minecraft.getInstance();
        if (client.player == null || client.level == null || packet.actor() != client.player.getId()
                || packet.sequence() < sequence || packet.revision() != ArenaCatalog.clientSnapshot().revision()) return;
        if (packet.duration() <= 0) { clear(); sequence = packet.sequence(); return; }
        try {
            var json = JsonParser.parseString(packet.json()).getAsJsonArray();
            if (json.size() > 64) return;
            var points = new ArrayList<Vec3>();
            for (var value : json) {
                var node = value.getAsJsonArray();
                if (node.size() != 3) return;
                var point = new Vec3(node.get(0).getAsDouble(), node.get(1).getAsDouble(), node.get(2).getAsDouble());
                if (!MotionCurve.finite(point) || client.player.position().distanceToSqr(point) > 48 * 48
                        || !client.level.hasChunkAt(BlockPos.containing(point))) return;
                points.add(point);
            }
            if (packet.sequence() != sequence || !encoded.equals(packet.json())) {
                path = List.copyOf(points); index = 0; encoded = packet.json();
            }
            sequence = packet.sequence(); attacking = packet.attacking();
            until = System.nanoTime() + Math.clamp(packet.duration(), 1, 400) * 50_000_000L;
        } catch (RuntimeException ignored) { clear(); }
    }

    static void tick(Minecraft client) {
        if (!CombatPreferences.leagueControls() || !SkeletonClient.active() || client.player == null || client.level == null
                || !client.player.isAlive() || client.player.isSpectator() || client.screen != null || client.getOverlay() != null
                || !client.isWindowActive() || System.nanoTime() >= until) {
            if (until > 0 && client.player != null && SkeletonClient.active()) SkeletonClient.send(Wire.NAVIGATION_CANCEL, 0);
            clear(); return;
        }
        if (ClientControl.locksMove() || ClientMotion.driving()) return;
        while (index < path.size()) {
            Vec3 point = path.get(index);
            if (client.player.position().subtract(point).horizontalDistanceSqr() > .12
                    || Math.abs(client.player.getY() - point.y) > .8) break;
            index++;
        }
    }

    private static Vec3 desired() {
        var client = Minecraft.getInstance();
        if (client.player == null || attacking || index >= path.size() || System.nanoTime() >= until
                || ClientControl.locksMove() || ClientMotion.driving()) return Vec3.ZERO;
        return path.get(index).subtract(client.player.position());
    }

    public static Vec2 movement() {
        var player = Minecraft.getInstance().player;
        Vec3 delta = desired();
        if (player == null || delta.horizontalDistanceSqr() < .0001) return Vec2.ZERO;
        Vec3 direction = delta.multiply(1, 0, 1).normalize();
        if (SkeletonClient.actionFacing() == null) {
            player.setYRot((float)Math.toDegrees(Math.atan2(-direction.x, direction.z))); player.setXRot(0);
        } else MobaCamera.restoreFacing(Minecraft.getInstance());
        double yaw = Math.toRadians(player.getYRot()), c = Math.cos(yaw), s = Math.sin(yaw);
        double magnitude = Math.clamp(delta.horizontalDistance() / .35, 0, 1);
        return new Vec2((float)((direction.x * c + direction.z * s) * magnitude),
                (float)((direction.z * c - direction.x * s) * magnitude));
    }

    public static Input input(Input original) {
        Vec3 delta = desired();
        boolean move = delta.horizontalDistanceSqr() > .0001;
        boolean jump = move && delta.y > .35 && !ClientControl.locksJump();
        return new Input(move, false, false, false, jump, original.shift(), false);
    }

    public static void clear() { path = List.of(); encoded = ""; index = 0; until = 0; attacking = false; }
}
