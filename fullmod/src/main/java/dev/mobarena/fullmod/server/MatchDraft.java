package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.match.HeroRoles;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** One seat per UUID and one occupant per lane on each side. Flex picks are always allowed. */
final class MatchDraft {
    static final List<String> LANES = List.of("top", "jungle", "mid", "bot", "support");
    private static final int[] PICK_SIDES = {0, 1, 1, 0, 0, 1, 1, 0, 0, 1};
    static final class Seat {
        final UUID id;
        final String name;
        final Map<UUID, Integer> contributors = new HashMap<>();
        int side;
        String lane = "auto";
        String ban = "", hero = "";
        boolean ready, banned;
        int kills, deaths, assists, reviveAt, offlineSince = -1;
        Vec3 recallOrigin;
        int recallAt;
        Seat(ServerPlayer player, int side) {
            this.id = player.getUUID();
            this.name = player.getScoreboardName();
            this.side = side;
        }
        JsonObject json(boolean hideBan) {
            var row = new JsonObject();
            row.addProperty("id", id.toString());
            row.addProperty("name", name);
            row.addProperty("side", side);
            row.addProperty("lane", lane);
            row.addProperty("ready", ready);
            row.addProperty("banned", banned);
            row.addProperty("ban", hideBan ? "" : ban);
            row.addProperty("hero", hero);
            row.addProperty("kills", kills);
            row.addProperty("deaths", deaths);
            row.addProperty("assists", assists);
            return row;
        }
    }

    final Map<UUID, Seat> seats = new LinkedHashMap<>();
    private final List<Seat> order = new ArrayList<>();
    private int index;

    int count(int side) { return (int) seats.values().stream().filter(p -> p.side == side).count(); }
    Seat seat(ServerPlayer player) { return seats.get(player.getUUID()); }
    boolean fullAndReady() { return seats.size() == 10 && seats.values().stream().allMatch(s -> s.ready); }
    void join(ServerPlayer p) {
        int blue = count(0), red = count(1);
        int side = blue == red ? p.getRandom().nextInt(2) : blue < red ? 0 : 1;
        seats.put(p.getUUID(), new Seat(p, side));
    }
    private boolean occupied(int side, String lane) {
        return seats.values().stream().anyMatch(s -> s.side == side && s.lane.equals(lane));
    }
    String lane(Seat seat, String value) {
        if (seat.ready) return "请先取消准备";
        if (!value.equals("auto") && !LANES.contains(value)) return "分路无效";
        if (!value.equals("auto") && !value.equals(seat.lane) && occupied(seat.side, value)) return "该分路已有队友";
        seat.lane = value;
        return "";
    }
    String switchTeam(Seat seat, String value) {
        if (!value.equals("0") && !value.equals("1")) return "阵营无效";
        int side = Integer.parseInt(value);
        if (seat.side == side) return "";
        if (count(side) >= 5) {
            Seat other = seats.values().stream().filter(s -> s.side == side)
                    .min(Comparator.<Seat>comparingInt(s -> s.lane.equals(seat.lane) ? 0 : s.lane.equals("auto") ? 1 : 2)
                            .thenComparingInt(s -> s.ready ? 1 : 0)).orElseThrow();
            other.side = seat.side;
            seat.side = side;
            if (!other.lane.equals(seat.lane)) {
                if (seats.values().stream().anyMatch(s -> s != other && s.side == other.side && s.lane.equals(other.lane)))
                    other.lane = "auto";
                if (seats.values().stream().anyMatch(s -> s != seat && s.side == side && s.lane.equals(seat.lane)))
                    seat.lane = "auto";
            }
            other.ready = seat.ready = false;
            return "";
        }
        if (occupied(side, seat.lane)) seat.lane = "auto";
        seat.side = side;
        seat.ready = false;
        return "";
    }
    void reset() {
        order.clear();
        index = 0;
        for (Seat seat : seats.values()) {
            seat.banned = false;
            seat.ready = false;
            seat.ban = "";
            seat.hero = "";
        }
    }
    boolean begin() {
        if (heroes().size() < seats.size()) return false;
        for (Seat seat : seats.values()) {
            if (seat.lane.equals("auto"))
                seat.lane = LANES.stream().filter(l -> !occupied(seat.side, l)).findFirst().orElseThrow();
        }
        order.clear();
        index = 0;
        var pending = new ArrayList<>(seats.values());
        pending.sort(Comparator.comparingInt(s -> LANES.indexOf(s.lane)));
        for (int side : PICK_SIDES) {
            Seat next = pending.stream().filter(s -> s.side == side).findFirst().orElse(null);
            if (next != null) {
                order.add(next);
                pending.remove(next);
            }
        }
        return true;
    }
    private static List<String> heroes() {
        var catalog = ArenaCatalog.snapshot();
        return catalog.professions().keySet().stream().filter(id -> !ArenaJson.bool(catalog.hero(id), "hidden", false))
                .sorted().toList();
    }
    private boolean available(String id) {
        var hero = ArenaCatalog.snapshot().hero(id);
        return hero != null && !ArenaJson.bool(hero, "hidden", false)
                && seats.values().stream().noneMatch(s -> id.equals(s.hero) || id.equals(s.ban));
    }
    String ban(Seat seat, String id) {
        if (seat.banned) return "已提交禁用";
        if (!id.isEmpty()) {
            var hero = ArenaCatalog.snapshot().hero(id);
            if (hero == null || ArenaJson.bool(hero, "hidden", false)) return "英雄不可用";
            if (heroes().stream().filter(this::available).count() <= seats.size()) return "剩余英雄不足，请跳过禁用";
        }
        seat.ban = id;
        seat.banned = true;
        return "";
    }
    boolean bansComplete() { return seats.values().stream().allMatch(s -> s.banned); }
    Seat current() { return index < order.size() ? order.get(index) : null; }
    String pick(Seat seat, String id) {
        if (seat != current()) return "还未轮到你选择";
        if (!available(id)) return "英雄已被禁用或锁定";
        seat.hero = id;
        index++;
        return "";
    }
    boolean autoPick() {
        Seat seat = current();
        if (seat == null) return true;
        String hero = heroes().stream().filter(this::available).min(Comparator.comparingInt(id -> {
            int priority = HeroRoles.lanes(id).indexOf(seat.lane);
            return priority >= 0 ? priority : 10;
        })).orElse("");
        return !hero.isEmpty() && pick(seat, hero).isEmpty();
    }
    void write(JsonObject view, Seat self, String phase) {
        var people = new JsonArray();
        var bans = new JsonArray();
        boolean banning = phase.equals("ban");
        for (Seat seat : seats.values()) {
            boolean hidden = banning && self.side != seat.side;
            people.add(seat.json(hidden));
            if (!hidden && !seat.ban.isEmpty()) bans.add(seat.ban);
        }
        view.add("players", people);
        view.add("bans", bans);
        view.addProperty("turn", phase.equals("pick") && current() != null ? current().id.toString() : "");
    }
}
