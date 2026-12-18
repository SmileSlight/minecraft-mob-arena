package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.movement.MotionCurve;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Attack direction is separate from a fixed camera-facing avatar and never grants a target or a hit. */
public final class ServerAimIntent {
    private record Intent(ServerPlayer player, ServerLevel world, long revision, long until, Vec3 direction) {}
    private static final Map<UUID, Intent> INTENTS = new HashMap<>();

    private ServerAimIntent() {}

    static void accept(ServerPlayer player, Vec3 direction) {
        if (MatchRooms.paused(player) || !MotionCurve.finite(direction) || direction.lengthSqr() < .25 || direction.lengthSqr() > 4) return;
        INTENTS.put(player.getUUID(), new Intent(player, player.level(), ArenaCatalog.snapshot().revision(),
                ArenaServer.now(player) + 80, direction.normalize()));
    }

    public static Vec3 direction(ServerPlayer player) {
        var intent = INTENTS.get(player.getUUID());
        return intent != null && intent.player == player && intent.world == player.level()
                && intent.revision == ArenaCatalog.snapshot().revision() && intent.until >= ArenaServer.now(player)
                ? intent.direction : null;
    }

    static void forget(ServerPlayer player) { INTENTS.remove(player.getUUID()); }
    static void clear() { INTENTS.clear(); }
}
