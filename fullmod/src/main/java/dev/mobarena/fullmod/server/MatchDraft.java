package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.match.HeroRoles;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** One seat per UUID and one occupant per lane on each side. Flex picks are always allowed. */
final class MatchDraft {
    static final List<String> LANES = List.of("top", "jungle", "mid", "bot", "support");
    private static final List<String> BRIDGE_SEATS = List.of("mid", "top", "bot", "support", "jungle");
    private static final List<String> BOT_NAMES = List.of("Onyx", "Lynx", "Iris", "Nova", "Luna");
    static String botName(int roomSlot, int side, String lane) {
        return "AI-" + (roomSlot + 1) + (side == 0 ? "B-" : "R-") + BOT_NAMES.get(LANES.indexOf(lane));
    }
    private static final int[] PICK_SIDES = {0, 1, 1, 0, 0, 1, 1, 0, 0, 1};
    static final class Seat {
        final UUID id;
        final String name;
        final boolean bot;
        // One admission per group, independent of leadership or disconnects in the hub.
        final UUID partyId;
        final Set<String> unlocked = new LinkedHashSet<>();
        String frame = "default";
        final Map<UUID, Integer> contributors = new HashMap<>();
        int side, viewAngle;
        String lane = "auto";
        String ban = "", hero = "";
        boolean ready, banned;
        int kills, deaths, assists, reviveAt, offlineSince = -1;
        int streak, combo, lastKillTick;
        Vec3 recallOrigin;
        int recallAt;
        int recallArrival = -1;
        Seat(ServerPlayer player, int side, UUID partyId) {
            this.id = player.getUUID();
            this.name = player.getScoreboardName();
            this.side = side;
            this.bot = false;
            this.partyId = partyId;
            refresh(player);
        }
        private void refresh(ServerPlayer player) {
            unlocked.clear();
            for (String hero : heroes()) {
                if (HubEconomy.unlocked(player, hero)) unlocked.add(hero);
            }
            frame = HubEconomy.frame(player);
        }
        boolean ownsPick(String hero) { return bot || unlocked.contains(hero); }
        Seat(int roomSlot, int side, String lane) {
            // One stable, non-login identity per arena and lane. No world player save is created.
            int position = LANES.indexOf(lane);
            this.id = new UUID(0x4d6f624172658e61L, 0x8000000000000000L | roomSlot * 10L + 5 * side + position);
            this.name = botName(roomSlot, side, lane);
            this.side = side;
            this.lane = lane;
            this.bot = true;
            this.partyId = null;
            ready = banned = true;
        }
        JsonObject json(boolean hideBan) {
            var row = new JsonObject();
            row.addProperty("id", id.toString());
            row.addProperty("name", name);
            row.addProperty("bot", bot);
            row.addProperty("frame", frame);
            row.addProperty("side", side);
            row.addProperty("lane", lane);
            row.addProperty("ready", ready);
            row.addProperty("banned", banned);
            row.addProperty("ban", hideBan ? "" : ban);
            row.addProperty("hero", hero);
            row.addProperty("kills", kills);
            row.addProperty("deaths", deaths);
            row.addProperty("assists", assists);
            if (streak >= 2) row.addProperty("bounty", MatchAnnouncements.bounty(streak));
            return row;
        }
    }

    final Map<UUID, Seat> seats = new LinkedHashMap<>();
    private final List<Seat> order = new ArrayList<>();
    private int index;
    private final int roomSlot;
    private final boolean singleLane;
    private boolean bots;
    private String difficulty = "normal";

    MatchDraft(int roomSlot, boolean singleLane) {
        this.roomSlot = roomSlot;
        this.singleLane = singleLane;
    }

    // Keep one distinct role per player for the draft, Tab rows and persistent bot names.
    // Only the bridge's central lane can grant gameplay benefits or configure spells.
    private List<String> roleOrder() { return singleLane ? BRIDGE_SEATS : LANES; }
    String combatLane(Seat seat) { return seat == null ? "" : singleLane ? "mid" : seat.lane; }
    String recommendedLane(Seat seat) { return singleLane ? HeroRoles.bridgeRole(seat.hero) : seat.lane; }

    boolean bots() { return bots; }
    String difficulty() { return difficulty; }
    String configure(String action, String value) {
        if (action.equals("bots")) {
            if (!value.equals("on") && !value.equals("off")) return "人机模式设置无效";
            if (bots == value.equals("on")) return "";
            bots = value.equals("on");
        } else if (action.equals("difficulty")) {
            if (!List.of("easy", "normal", "hard").contains(value)) return "人机难度无效";
            if (difficulty.equals(value)) return "";
            difficulty = value;
        } else return "人机模式设置无效";
        // Never start immediately because everybody readied under different rules.
        seats.values().forEach(seat -> seat.ready = false);
        return "";
    }

    int humans(int side) {
        return (int) seats.values().stream().filter(p -> !p.bot && (side < 0 || p.side == side)).count();
    }

    // Preview seats are derived from the human layout and never claim a lane or block joining.
    private List<Seat> fillBots() {
        var fill = new ArrayList<Seat>();
        for (int side = 0; side < 2; side++) {
            var free = new ArrayList<>(roleOrder());
            int automatic = 0;
            for (var seat : seats.values()) {
                if (side != seat.side) continue;
                if (seat.lane.equals("auto")) automatic++;
                else free.remove(seat.lane);
            }
            for (int i = automatic; i < free.size(); i++) fill.add(new Seat(roomSlot, side, free.get(i)));
        }
        return fill;
    }

    int count(int side) { return (int) seats.values().stream().filter(p -> p.side == side).count(); }
    Seat seat(ServerPlayer player) { return seats.get(player.getUUID()); }
    boolean fullAndReady() {
        return !seats.isEmpty() && (bots || seats.size() == 10) && seats.values().stream().allMatch(s -> s.ready);
    }
    void refresh(ServerPlayer player) {
        Seat seat = seat(player);
        if (seat != null && !seat.bot) seat.refresh(player);
    }

    String joinParty(List<ServerPlayer> party) {
        if (party.isEmpty() || party.size() > LANES.size()) return "队伍人数应为 1 至 5 人";
        if (!order.isEmpty()) return "房间已经开始禁选";
        int blue = humans(0), red = humans(1);
        if (Math.min(blue, red) + party.size() > LANES.size())
            return party.size() == 1 ? "房间已满" : "没有足够的同队空位，请选择其他房间";
        int side = blue == red ? party.getFirst().getRandom().nextInt(2) : blue < red ? 0 : 1;
        UUID partyId = party.size() > 1 ? UUID.randomUUID() : null;
        // Build all seats before publishing any of them, including their private unlock snapshots.
        var joining = new LinkedHashMap<UUID, Seat>();
        for (ServerPlayer player : party) {
            UUID id = player.getUUID();
            if (seats.containsKey(id) || joining.containsKey(id)) return "队伍中有重复或已入房的玩家";
            joining.put(id, new Seat(player, side, partyId));
        }
        seats.putAll(joining);
        return "";
    }

    private List<Seat> teammates(Seat seat) {
        if (seat.partyId == null) return List.of(seat);
        return seats.values().stream().filter(other -> seat.partyId.equals(other.partyId)).toList();
    }
    private boolean occupied(int side, String lane) {
        return seats.values().stream().anyMatch(s -> s.side == side && s.lane.equals(lane));
    }
    String lane(Seat seat, String value) {
        if (singleLane) return "春日深渊全员走中路，无需选择分路";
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
        List<Seat> moving = teammates(seat);
        if (humans(side) + moving.size() > LANES.size()) {
            if (moving.size() > 1) return "对方阵营没有足够空位，不能拆分队伍";
            Seat other = seats.values().stream().filter(s -> !s.bot && s.side == side && teammates(s).size() == 1)
                    .min(Comparator.<Seat>comparingInt(s -> s.lane.equals(seat.lane) ? 0 : s.lane.equals("auto") ? 1 : 2)
                            .thenComparingInt(s -> s.ready ? 1 : 0)).orElse(null);
            if (other == null) return "对方阵营已满，不能拆分队伍";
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
        for (Seat member : moving) {
            if (occupied(side, member.lane)) member.lane = "auto";
            member.side = side;
            member.ready = false;
        }
        return "";
    }
    void reset() {
        seats.values().removeIf(s -> s.bot);
        order.clear();
        index = 0;
        for (Seat seat : seats.values()) {
            if (singleLane) seat.lane = "auto";
            seat.banned = false;
            seat.ready = false;
            seat.ban = "";
            seat.hero = "";
        }
    }
    boolean begin() {
        if (heroes().size() < (bots ? 10 : seats.size())) return false;
        for (Seat seat : seats.values()) {
            if (seat.lane.equals("auto"))
                seat.lane = roleOrder().stream().filter(l -> !occupied(seat.side, l)).findFirst().orElseThrow();
        }
        if (bots) for (var bot : fillBots()) seats.put(bot.id, bot);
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
        // Preserve the normal draft order among humans. Fill the remaining picks only after them.
        if (bots) order.sort(Comparator.comparing(s -> s.bot));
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
        if (!seat.ownsPick(id)) return "该英雄尚未解锁，且不在本周免费阵容中";
        seat.hero = id;
        index++;
        return "";
    }
    boolean autoPick() {
        Seat seat = current();
        if (seat == null) return true;
        var candidates = new ArrayList<>(heroes());
        if (seat.bot) Collections.shuffle(candidates);
        String hero = candidates.stream().filter(seat::ownsPick).filter(this::available).min(Comparator.comparingInt(id -> {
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
        if (bots && phase.equals("lobby")) {
            for (var bot : fillBots()) people.add(bot.json(false));
        }
        if (!self.bot && (banning || phase.equals("pick"))) {
            var unlocked = new JsonArray();
            self.unlocked.forEach(unlocked::add);
            view.add("unlocked", unlocked);
        }
        view.add("players", people);
        view.add("bans", bans);
        view.addProperty("turn", phase.equals("pick") && current() != null ? current().id.toString() : "");
    }
}
