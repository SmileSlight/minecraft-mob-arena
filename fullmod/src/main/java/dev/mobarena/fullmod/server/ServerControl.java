package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.match.TowerCollision;
import dev.mobarena.fullmod.movement.NativeAttackItems;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

/** Server-enforced control anchors. Horizontal roots never freeze falling or replace movement attributes. */
public final class ServerControl {
    private static final class Lease {
        final ServerPlayer player;
        final ServerLevel level;
        int flags;
        long until, sent;
        Vec3 anchor;
        Lease(ServerPlayer player) { this.player = player; level = player.level(); anchor = player.position(); }
    }
    private static final Map<UUID, Lease> LEASES = new HashMap<>();
    private static final Map<UUID, Integer> SERIALS = new HashMap<>();
    private ServerControl() {}

    public static void update(ServerPlayer player, int flags, int duration) {
        flags &= Wire.CONTROL_MOVE | Wire.CONTROL_JUMP | Wire.CONTROL_ATTACK | Wire.CONTROL_CAST
                | Wire.CONTROL_SUPPRESSION | Wire.CONTROL_KEEP_TARGET;
        long now = ArenaServer.now(player);
        var previous = LEASES.get(player.getUUID());
        if (previous != null && (previous.player != player || previous.level != player.level())) {
            LEASES.remove(player.getUUID()); previous = null;
        }
        if (flags == 0 || duration <= 0 || !player.isAlive() || player.isSpectator()) {
            if (previous != null) { LEASES.remove(player.getUUID()); send(player, 0, 0); ServerMotion.stopSteering(player); }
            return;
        }
        var lease = previous == null ? new Lease(player) : previous;
        boolean newlyAnchored = (flags & Wire.CONTROL_MOVE) != 0 && (lease.flags & Wire.CONTROL_MOVE) == 0;
        boolean newlyDisarmed = (flags & Wire.CONTROL_ATTACK) != 0 && (lease.flags & Wire.CONTROL_ATTACK) == 0;
        boolean changed = lease.flags != flags;
        if (newlyAnchored) lease.anchor = player.position();
        lease.flags = flags;
        lease.until = now + Math.clamp(duration, 1, 1200 * EngineClock.scale());
        LEASES.put(player.getUUID(), lease);
        if (newlyDisarmed && player.isUsingItem() && NativeAttackItems.offensive(player.getUseItem())) player.stopUsingItem();
        // Remaining time changes each tick. Refresh a bounded lease rather than broadcasting every countdown step.
        if (previous == null || changed || now - lease.sent >= EngineClock.targetTps()) {
            lease.sent = now;
            send(player, flags, (int)(lease.until - now) + EngineClock.legacyTicksToEngine(2));
            if (newlyAnchored && !ServerMotion.active(player)) ServerMotion.correct(player);
        }
    }

    private static void send(ServerPlayer player, int flags, int duration) {
        int serial = SERIALS.compute(player.getUUID(), (id, previous) -> previous == null || previous == Integer.MAX_VALUE ? 1 : previous + 1);
        if (ServerPlayNetworking.canSend(player, Wire.Control.TYPE))
            ServerPlayNetworking.send(player, new Wire.Control(player.getId(), serial, flags, duration));
    }

    public static int flags(ServerPlayer player) {
        var lease = LEASES.get(player.getUUID());
        return lease != null && lease.player == player && lease.level == player.level()
                && lease.until > ArenaServer.now(player) ? lease.flags : 0;
    }

    public static void reanchor(ServerPlayer player) {
        var lease = LEASES.get(player.getUUID());
        if (lease != null && lease.player == player) lease.anchor = player.position();
    }

    public static ServerboundMovePlayerPacket clamp(ServerPlayer player, ServerboundMovePlayerPacket packet) {
        if (!Double.isFinite(packet.getX(0)) || !Double.isFinite(packet.getY(0)) || !Double.isFinite(packet.getZ(0))
                || !Float.isFinite(packet.getYRot(0)) || !Float.isFinite(packet.getXRot(0))) return packet;
        if (ServerMotion.active(player) || ServerMotion.stalePosition(player, packet)) return new ServerboundMovePlayerPacket.Rot(
                packet.getYRot(player.getYRot()), packet.getXRot(player.getXRot()), player.onGround(), player.horizontalCollision);
        if (!packet.hasPosition()) return packet;
        int mask = flags(player);
        boolean lock = (mask & Wire.CONTROL_MOVE) != 0;
        var towers = MatchUnits.towerCenters(player);
        if (mask == 0 && towers.isEmpty()) return packet;
        Vec3 from = player.position();
        Vec3 wanted = lock ? LEASES.get(player.getUUID()).anchor
                : new Vec3(packet.getX(from.x), packet.getY(from.y), packet.getZ(from.z));
        // Vanilla can restore the raw packet coordinates after Entity.move. Constrain the packet
        // itself as well, including a long step whose two endpoints are both outside the tower.
        Vec3 end = TowerCollision.walk(towers, from, wanted, player.getBbWidth() * .5);
        if (mask == 0 && end == wanted) return packet;
        if (end.distanceToSqr(wanted) > .15 * .15) ServerMotion.correct(player);
        double y = packet.getY(player.getY());
        // No jump may be initiated, but existing upward impulses and ordinary falling stay native.
        if ((mask & Wire.CONTROL_JUMP) != 0 && player.getDeltaMovement().y <= 0 && y > player.getY() + .03) y = player.getY();
        return new ServerboundMovePlayerPacket.PosRot(end.x, y, end.z, packet.getYRot(player.getYRot()),
                packet.getXRot(player.getXRot()), packet.isOnGround(), end != wanted || packet.horizontalCollision());
    }

    public static Vec3 towerMovement(LivingEntity actor, Vec3 movement) {
        return TowerCollision.nativeStep(MatchUnits.towerCenters(actor), actor, movement);
    }

    public static Input clamp(ServerPlayer player, Input input) {
        int flags = flags(player);
        boolean move = (flags & Wire.CONTROL_MOVE) != 0 || ServerMotion.active(player);
        boolean jump = (flags & Wire.CONTROL_JUMP) != 0 || ServerMotion.active(player);
        return !move && !jump ? input : new Input(!move && input.forward(), !move && input.backward(),
                !move && input.left(), !move && input.right(), !jump && input.jump(), input.shift(), !move && input.sprint());
    }

    public static void remove(ServerPlayer player) {
        var lease = LEASES.remove(player.getUUID());
        if (lease != null) send(player, 0, 0);
        if (player.hasDisconnected()) SERIALS.remove(player.getUUID());
    }
    public static void forget(ServerPlayer player) { remove(player); SERIALS.remove(player.getUUID()); }
    public static void clear() {
        for (var lease : LEASES.values()) if (!lease.player.hasDisconnected())
            send(lease.player, 0, 0);
        LEASES.clear();
    }
    public static void reset() { clear(); SERIALS.clear(); }
}
