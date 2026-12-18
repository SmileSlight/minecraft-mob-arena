package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.Wire;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

/** A single, freshly authorised read. No selection is retained or entered into the combat input queue. */
final class HeroInspection {
    private HeroInspection() {}

    static void register() {
        var limits = new WeakHashMap<ServerPlayer, Budget>();
        ServerPlayNetworking.registerGlobalReceiver(Wire.Inspect.TYPE, (request, context) -> {
            var viewer = context.player();
            if (viewer.hasDisconnected() || viewer.level().getServer().getPlayerList().getPlayer(viewer.getUUID()) != viewer
                    || !ServerPlayNetworking.canSend(viewer, Wire.Inspected.TYPE)
                    || !limits.computeIfAbsent(viewer, ignored -> new Budget()).take(ArenaServer.now())) return;
            var json = snapshot(viewer, request.entityId());
            ServerPlayNetworking.send(viewer, new Wire.Inspected(json));
        });
    }

    // Network rate limiting uses server ticks so inspection still works in a paused match.
    // Allow rapid changes of selection and small network bursts, then one poll per four engine ticks.
    static final class Budget {
        private static final int COST = 4, CAPACITY = 4 * COST;
        private long credit = CAPACITY, last;

        boolean take(long tick) {
            credit = tick < last ? CAPACITY : Math.min(CAPACITY, credit + (tick - last));
            last = tick;
            if (credit < COST) return false;
            credit -= COST;
            return true;
        }
    }

    private static String snapshot(ServerPlayer viewer, int id) {
        String absent = "{\"id\":" + id + "}";
        if (id < 0 || !(viewer.level().getEntity(id) instanceof ServerPlayer target)
                || target.isRemoved() || MatchParticipant.waiting(target) || !ArenaServer.hoverReady(target)
                || !MatchBot.isBot(target) && target.hasDisconnected()) return absent;
        MatchRoom room = MatchRooms.room(viewer);
        if (!visible(viewer, target, room)) return absent;
        var actor = ArenaServer.combat(target);
        if (actor == null || actor.owner != target || !actor.heroId.equals(ArenaServer.heroId(target))) return absent;
        var out = CombatStats.publicStats(actor);
        out.addProperty("id", id);
        out.addProperty("uuid", target.getUUID().toString());
        out.addProperty("player", target.getScoreboardName());
        out.addProperty("ally", viewer == target || (room == null ? viewer.isAlliedTo(target)
                : room.side(viewer) == room.side(target)));
        MatchScorebook.writeLoadout(room, target, out, true);
        String json = out.toString();
        return json.length() <= Wire.Inspected.MAX_LENGTH ? json : absent;
    }

    private static boolean visible(ServerPlayer viewer, ServerPlayer target, MatchRoom room) {
        if (viewer.isRemoved() || viewer.level() != target.level() || room != MatchRooms.room(target)
                || !viewer.level().hasChunkAt(target.blockPosition())) return false;
        if (room != null) {
            // Remote camera views can show an authorised unit outside the native entity tracking distance.
            if (!room.active() || room.level() != viewer.level() || !MatchParticipant.saved(viewer)
                    || !MatchParticipant.saved(target) || room.side(viewer) < 0 || room.side(target) < 0
                    || !MatchParticipant.waiting(viewer) && !ArenaServer.hoverReady(viewer)
                    || !room.vision().sees(viewer, target)) return false;
        } else {
            if (MatchParticipant.saved(viewer) || MatchParticipant.saved(target)
                    || HubTraining.enrolled(viewer) != HubTraining.enrolled(target) || !ArenaServer.hoverReady(viewer))
                return false;
            if (viewer != target && (viewer.distanceToSqr(target) > 72 * 72
                    || !PlayerLookup.tracking(target).contains(viewer) || !viewer.hasLineOfSight(target))) return false;
        }
        return (viewer == target || !target.isInvisibleTo(viewer) || PillagerRuntime.revealed(viewer, target))
                && CombatVision.entity(viewer, target);
    }
}
