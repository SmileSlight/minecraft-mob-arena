package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.engine.EngineClock;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Round-local Tab data. Each seat has only one opposing team, hence one last known loadout. */
final class MatchScorebook {
    private final Map<UUID, History> entries = new HashMap<>();
    private int sampledAt = -1;

    // Draft rows already carry public names, picks, lanes and K/D/A. Only append score information.
    void write(MatchRoom room, MatchDraft draft, ServerPlayer viewer, JsonObject view) {
        int side = room.side(viewer);
        int now = room.age();
        if (sampledAt != now) {
            sampledAt = now;
            for (var seat : draft.seats.values()) {
                var actor = seat.offlineSince < 0 ? MatchRooms.actor(room.level().getServer(), seat.id) : null;
                var record = entries.computeIfAbsent(seat.id, ignored -> new History());
                boolean online = actor != null && MatchParticipant.saved(actor);
                boolean seen = online && room.vision().sees(1 - seat.side, actor);
                record.update(now / 20, seen, online ? sample(room, actor) : null);
            }
        }
        for (var element : arr(view, "players")) {
            var row = element.getAsJsonObject();
            var seat = draft.seats.get(UUID.fromString(row.get("id").getAsString()));
            if (seat == null) continue;
            // Shutdown gold is public. Neither the hidden buffer nor a negative balance is sent.
            int bounty = room.bounty(seat);
            if (bounty > 0) row.addProperty("bounty", bounty);
            var history = entries.get(seat.id);
            if (history == null) continue;
            boolean allied = seat.side == side;
            var data = history.read(allied);
            // Team vision can outlast an individual's sight inside a smoke screen.
            // Reuse the stripped history without modifying the snapshot seen by teammates.
            if (!allied && data != null && data.has("effects")) {
                var target = MatchRooms.actor(room.level().getServer(), seat.id);
                if (target == null || !room.vision().sees(viewer, target)) data = history.enemyLast;
            }
            if (data != null) row.add("score", data);
            row.addProperty("keystone", room.runes().keystone(seat.id));
            row.addProperty("runePath", room.runes().path(seat.id));
            row.addProperty("runeKey", room.runes().key(seat.id));
            if (seat.offlineSince >= 0) row.addProperty("offline", true);
            if (seat.reviveAt > now) row.addProperty("respawn", (seat.reviveAt - now + 19) / 20);
        }
    }

    static final class History {
        private JsonObject current, ownLast, enemyLast;
        private boolean exposed;

        void update(int seconds, boolean seen, JsonObject live) {
            current = live;
            exposed = seen && live != null;
            if (live == null) return;
            // Freeze only durable facts. No cooldowns, health, gold, ward counts or lingering buffs in fog.
            var known = new JsonObject();
            known.addProperty("seen", seconds);
            known.add("level", live.get("level"));
            copyEquipment(live, known);
            ownLast = known;
            if (seen) enemyLast = known;
        }

        JsonObject read(boolean allied) {
            if (allied) return current != null ? current : ownLast;
            return exposed ? current : enemyLast;
        }
    }

    private static JsonObject sample(MatchRoom room, ServerPlayer actor) {
        var data = new JsonObject();
        data.addProperty("level", ArenaServer.level(actor));
        writeLoadout(room, actor, data, false);
        return data;
    }

    /** Share the public projection, never a viewer’s cached Tab history or the actor's wallet. */
    static void writeLoadout(MatchRoom room, ServerPlayer actor, JsonObject data, boolean detailed) {
        var account = new JsonObject();
        if (room != null) room.economy().write(actor, account);
        var rune = room == null ? null : room.runes().buff(actor.getUUID(), room.age());
        copyEquipment(account, data);
        var effects = effects(arr(account, "buffs"), rune, ArenaStatuses.reading(actor, false), detailed);
        if (detailed || !effects.isEmpty()) data.add("effects", effects);
    }

    private static void copyEquipment(JsonObject account, JsonObject out) {
        out.add("equipment", arr(account, "equipment"));
        if (account.has("boots")) out.add("boots", account.get("boots"));
        if (account.has("bootSlot")) out.add("bootSlot", account.get("bootSlot"));
    }

    static JsonArray effects(JsonArray blessings, JsonObject rune, JsonArray statuses, boolean detailed) {
        var effects = new JsonArray();
        for (var blessing : blessings) addBlessing(effects, blessing.getAsJsonObject());
        if (rune != null) addBlessing(effects, rune);
        // The HUD includes catalog effects and shields in addition to monster buffs.
        for (var entry : statuses) {
            var raw = entry.getAsJsonObject();
            int ticks = integer(raw, "remaining", 0);
            if (ticks == 0) continue;
            var status = new JsonObject();
            if (raw.has("shieldType")) {
                status.addProperty("id", "shield");
                status.addProperty("name", str(raw, "name", "护盾"));
                status.addProperty("description", str(raw, "description", ""));
                if (num(raw, "shield", 0) > 0) status.add("shield", raw.get("shield"));
            } else status.addProperty("id", str(raw, "id", "mark"));
            if (integer(raw, "stacks", 1) > 1) status.add("stacks", raw.get("stacks"));
            status.addProperty("seconds", ticks < 0 ? -1 : (int) Math.ceil(EngineClock.ticksToSeconds(ticks)));
            copyTimer(raw, status);
            // Tab resolves regular statuses through the local catalog. Dynamic shield and
            // objective descriptions are not in that catalog, so include them on both views.
            if (detailed && !raw.has("shieldType")) {
                status.addProperty("name", str(raw, "name", "状态"));
                status.addProperty("description", str(raw, "description", ""));
            }
            if (detailed) status.addProperty("kind", str(raw, "kind", "buff"));
            effects.add(status);
            if (!detailed && effects.size() >= 16) break;
        }
        return effects;
    }

    private static void copyTimer(JsonObject raw, JsonObject out) {
        if (raw.has("remaining")) out.add("remaining", raw.get("remaining"));
        if (raw.has("duration")) out.add("duration", raw.get("duration"));
    }

    private static void addBlessing(JsonArray out, JsonObject raw) {
        var effect = new JsonObject();
        effect.addProperty("id", str(raw, "id", "mark"));
        effect.addProperty("name", str(raw, "name", "增益"));
        if (raw.has("runeIcon")) effect.addProperty("runeIcon", str(raw, "runeIcon", ""));
        effect.addProperty("seconds", integer(raw, "seconds", -1));
        effect.addProperty("description", str(raw, "description", ""));
        copyTimer(raw, effect);
        out.add(effect);
    }
}
