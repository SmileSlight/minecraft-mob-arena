package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.match.MatchMap;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Team;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** A room owns one map lease, a draft, and at most one live match. Its clock is always 20 Hz. */
final class MatchRoom implements AutoCloseable {
    private static final Logger LOGGER = LoggerFactory.getLogger("MobArena/Match");
    private static final int SECOND = 20;
    private static final int RECONNECT = 180 * SECOND;
    private static final int ASSIST = 10 * SECOND;
    private final MatchDraft draft = new MatchDraft();
    private final int id;
    private final String name;
    private final ServerLevel level;
    private final MatchMap map;
    private final MatchTerrain terrain;
    private final MatchEconomy economy;
    private final MatchUnits units;
    private final MatchVision vision;
    private final PlayerTeam[] teams = new PlayerTeam[2];
    private final int[] kills = new int[2];
    private String phase = "lobby";
    private String notice = "";
    private int round, elapsed, remaining, winner = -1, emptyTicks;
    private boolean dirty = true, bothSides, closed, released;
    final int slot;

    MatchRoom(int id, int slot, String name, ServerLevel level) {
        this.id = id;
        this.slot = slot;
        this.name = name;
        this.level = level;
        map = new MatchMap(8192 + slot * 512, 276, 8192);
        economy = new MatchEconomy(this);
        units = new MatchUnits(this);
        vision = new MatchVision(this);
        terrain = new MatchTerrain(level, map);
    }

    int id() { return id; }
    int round() { return round; }
    int age() { return elapsed; }
    ServerLevel level() { return level; }
    MatchMap map() { return map; }
    boolean active() { return phase.equals("playing"); }
    boolean closed() { return closed; }
    boolean mapFailed() { return !terrain.error().isEmpty(); }
    String summary() {
        String state = switch (phase) {
            case "lobby" -> terrain.ready() ? "等待准备" : "地图 " + terrain.progress() + "%";
            case "ban" -> "禁用";
            case "pick" -> "选人";
            case "playing" -> "对战 " + elapsed / SECOND + " 秒";
            default -> mapFailed() ? terrain.error() : "结算";
        };
        return "#" + id + " " + name + "   蓝 " + draft.count(0) + " / 红 " + draft.count(1) + "   " + state;
    }
    boolean contains(UUID player) { return draft.seats.containsKey(player); }
    MatchUnits units() { return units; }
    MatchEconomy economy() { return economy; }
    MatchVision vision() { return vision; }
    PlayerTeam team(int side) { return teams[side]; }
    int side(ServerPlayer player) {
        var seat = draft.seat(player);
        return seat == null ? -1 : seat.side;
    }
    String lane(ServerPlayer player) {
        var seat = draft.seat(player);
        return seat == null ? "" : seat.lane;
    }
    List<ServerPlayer> players() {
        return level.getServer().getPlayerList().getPlayers().stream()
                .filter(p -> contains(p.getUUID()) && !p.hasDisconnected()).toList();
    }

    String join(ServerPlayer player) {
        if (!phase.equals("lobby") || closed) return "该房间已经开始禁选";
        if (draft.seats.size() >= 10) return "房间已满";
        if (!player.isAlive() || player.isSpectator() || MatchParticipant.saved(player)) return "请先回到可操作的角色";
        draft.join(player);
        emptyTicks = 0;
        dirty = true;
        return "";
    }

    void leave(ServerPlayer player, boolean disconnect) {
        var seat = draft.seat(player);
        if (seat == null) return;
        if (disconnect && active()) {
            seat.recallOrigin = null;
            seat.offlineSince = elapsed;
            return;
        }
        draft.seats.remove(seat.id);
        if (MatchParticipant.saved(player)) {
            vision.leave(seat.id);
            economy.remove(player);
            restore(player);
            if (active()) checkSides();
        } else if (phase.equals("ban") || phase.equals("pick")) {
            cancelDraft("有玩家离开，请重新准备");
        } else if (phase.equals("result") && draft.seats.isEmpty()) close();
        dirty = true;
    }

    private void checkSides() {
        if (draft.seats.isEmpty()) finish(-1);
        else if (bothSides && (draft.count(0) == 0 || draft.count(1) == 0)) finish(draft.count(0) == 0 ? 1 : 0);
    }

    boolean reconnect(ServerPlayer player) {
        var seat = draft.seat(player);
        if (seat == null || !active()) return false;
        if (!MatchParticipant.saved(player) || !seat.hero.equals(HeroProfile.get(player).hero())) {
            draft.seats.remove(seat.id);
            vision.leave(seat.id);
            economy.remove(player);
            checkSides();
            dirty = true;
            return false;
        }
        seat.offlineSince = -1;
        level.getScoreboard().addPlayerToTeam(player.getScoreboardName(), teams[seat.side]);
        if (seat.reviveAt > elapsed) MatchParticipant.down(player);
        else if (seat.reviveAt > 0 || MatchParticipant.waiting(player)) respawn(player, seat);
        else MatchParticipant.reconnect(player, level, map.fountain(seat.side));
        dirty = true;
        return true;
    }

    String act(ServerPlayer player, String action, String value) {
        var seat = draft.seat(player);
        if (seat == null) return "你已离开房间";
        dirty = true;
        if (active()) {
            if (MatchParticipant.waiting(player) || !player.isAlive() || player.isSpectator()) return "";
            switch (action) {
                case "buy", "sell" -> economy.action(player, action, value);
                case "recall" -> {
                    if (seat.recallOrigin != null) seat.recallOrigin = null;
                    else if (ArenaStatuses.canCast(player)) {
                        var combat = ArenaServer.combat(player);
                        if (combat != null) {
                            combat.stop();
                            combat.skills().interruptChannelByAction(ArenaServer.now());
                        }
                        seat.recallOrigin = player.position();
                        seat.recallAt = elapsed + 8 * SECOND;
                    }
                }
                case "ward", "control" -> {
                    var coords = value.split(",", -1);
                    if (coords.length != 2) return "请选择地面位置";
                    try {
                        double x = Double.parseDouble(coords[0]), z = Double.parseDouble(coords[1]);
                        if (!Double.isFinite(x) || !Double.isFinite(z)) return "落点无效";
                        vision.place(player, new Vec3(x, map.groundY(), z), action.equals("control"));
                    } catch (NumberFormatException e) { return "落点无效"; }
                }
            }
            return "";
        }
        if (phase.equals("lobby")) {
            return switch (action) {
                case "side" -> HeroKit.op(player) ? draft.switchTeam(seat, value) : "只有管理员可以换边";
                case "lane" -> draft.lane(seat, value);
                case "ready" -> { seat.ready = !seat.ready; yield ""; }
                case "start" -> HeroKit.op(player) ? startDraft() : "需要管理员权限";
                default -> "";
            };
        }
        if (phase.equals("ban") && action.equals("ban")) {
            String message = draft.ban(seat, value);
            if (draft.bansComplete()) transition("pick", 30);
            return message;
        }
        if (phase.equals("pick") && action.equals("pick")) {
            String message = draft.pick(seat, value);
            if (message.isEmpty()) nextPick();
            return message;
        }
        return "";
    }

    private void transition(String next, int seconds) {
        phase = next;
        remaining = seconds * SECOND;
        round++;
        dirty = true;
    }

    private void cancelDraft(String reason) {
        draft.reset();
        transition("lobby", 0);
        notice = reason;
    }

    String startDraft() {
        if (!phase.equals("lobby") || closed) return "该房间已开始禁选或已关闭";
        if (!terrain.ready()) return "地形准备中";
        if (draft.seats.isEmpty()) return "至少需要一位玩家";
        if (!draft.begin()) return "当前目录的可选英雄不足";
        notice = "";
        transition("ban", 25);
        return "";
    }

    private void nextPick() {
        if (draft.current() != null) transition("pick", 30);
        else {
            try {
                begin();
            } catch (RuntimeException failure) {
                LOGGER.error("Could not start match {}", id, failure);
                notice = "对局启动失败，已取消并恢复对局前的角色";
                finish(-1);
                release();
            }
        }
    }

    private void begin() {
        var players = players();
        if (players.size() != draft.seats.size() || players.stream().anyMatch(p ->
                !p.isAlive() || p.isSpectator() || MatchParticipant.saved(p))) {
            cancelDraft("参赛玩家状态已变更，请重新准备");
            return;
        }
        var board = level.getScoreboard();
        for (int side = 0; side < 2; side++) {
            String key = "mba_" + slot + (side == 0 ? "_blue" : "_red");
            var existing = board.getPlayerTeam(key);
            if (existing != null) {
                // Never repurpose another group's scoreboard team, including one from a previous crash.
                key = "mba_" + UUID.randomUUID().toString().substring(0, 10);
            }
            teams[side] = board.getPlayerTeam(key);
            if (teams[side] == null) teams[side] = board.addPlayerTeam(key);
            teams[side].setColor(side == 0 ? ChatFormatting.AQUA : ChatFormatting.RED);
            teams[side].setAllowFriendlyFire(false);
            teams[side].setSeeFriendlyInvisibles(true);
            teams[side].setCollisionRule(Team.CollisionRule.NEVER);
            teams[side].setNameTagVisibility(Team.Visibility.HIDE_FOR_OTHER_TEAMS);
        }
        bothSides = draft.count(0) > 0 && draft.count(1) > 0;
        transition("playing", 0);
        economy.start();
        vision.begin();
        for (var player : players) {
            var seat = draft.seat(player);
            if (!MatchParticipant.begin(player, seat.hero, teams[seat.side], level, map.fountain(seat.side)))
                throw new IllegalStateException("Unable to equip " + seat.name);
        }
        units.start();
        vision.tick();
    }

    void tick(int clock) {
        if (closed) return;
        if (phase.equals("lobby")) {
            if (!terrain.ready()) {
                terrain.tick();
                if (!terrain.error().isEmpty()) {
                    notice = terrain.error();
                    finish(-1);
                }
            }
            if (draft.seats.isEmpty() && ++emptyTicks >= 5 * 60 * SECOND) close();
            else if (terrain.ready() && draft.fullAndReady()) notice = startDraft();
        } else if (phase.equals("ban") && --remaining <= 0) {
            for (var s : draft.seats.values()) if (!s.banned) draft.ban(s, "");
            transition("pick", 30);
        } else if (phase.equals("pick") && --remaining <= 0) {
            if (draft.autoPick()) nextPick();
            else cancelDraft("可选英雄不足，请重新准备");
        } else if (active()) tickMatch();
        else if (phase.equals("result")) {
            if (!released) release();
            if (--remaining <= 0) close();
        }
        if (closed) return;
        if (dirty || clock % (active() ? 4 : 10) == 0) {
            dirty = false;
            for (var player : players()) MatchRooms.send(player, view(player, ""));
        }
    }

    private void tickMatch() {
        elapsed++;
        for (var seat : List.copyOf(draft.seats.values())) {
            if (seat.offlineSince >= 0 && elapsed - seat.offlineSince >= RECONNECT) {
                draft.seats.remove(seat.id);
                vision.leave(seat.id);
                checkSides();
            }
        }
        if (!active()) return;
        for (var player : players()) {
            var seat = draft.seat(player);
            Vec3 spawn = map.fountain(seat.side);
            if (seat.reviveAt > 0) {
                if (elapsed >= seat.reviveAt) respawn(player, seat);
                else MatchParticipant.hold(player, level, spawn);
                continue;
            }
            if (player.level() != level || !map.inside(player.position()) || player.getY() < map.groundY() - 4
                    || player.getY() > map.groundY() + 30) {
                teleport(player, spawn);
                seat.recallOrigin = null;
            }
            if (seat.recallOrigin != null) {
                if (player.distanceToSqr(seat.recallOrigin) > .09 || !ArenaStatuses.canCast(player)) seat.recallOrigin = null;
                else if (elapsed >= seat.recallAt) {
                    seat.recallOrigin = null;
                    teleport(player, spawn);
                }
            }
            if (elapsed % 10 == 0) {
                if (player.distanceToSqr(spawn) <= 49) {
                    player.heal(player.getMaxHealth() * .12f);
                    var combat = ArenaServer.combat(player);
                    if (combat != null) {
                        String resource = ArenaJson.str(ArenaJson.obj(combat.hero, "resource"), "type", "");
                        if (resource.equals("energy") || resource.equals("mana")) combat.resource(combat.maximumResource() * .16);
                    }
                }
                if (player.distanceToSqr(map.fountain(1 - seat.side)) < 49)
                    player.hurtServer(level, player.damageSources().magic(), Math.max(100, player.getMaxHealth() * .45f));
            }
        }
        economy.tick();
        vision.tick();
        units.tick();
    }

    private void teleport(ServerPlayer player, Vec3 destination) {
        ServerMotion.cancel(player);
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        player.teleportTo(level, destination.x, destination.y, destination.z, Set.of(),
                player.getYRot(), player.getXRot(), true);
    }

    void cancelRecall(ServerPlayer player) {
        var seat = draft.seat(player);
        if (seat != null) seat.recallOrigin = null;
    }

    void hit(ServerPlayer source, LivingEntity target) {
        if (!active()) return;
        if (source != null && side(source) >= 0) {
            cancelRecall(source);
            if (target != source) MatchVision.attacked(source);
            units.hit(source, target);
        }
        if (target instanceof ServerPlayer victim && side(victim) >= 0) {
            cancelRecall(victim);
            if (source != null && side(source) == 1 - side(victim))
                draft.seat(victim).contributors.put(source.getUUID(), elapsed);
        }
    }

    boolean down(ServerPlayer victim, DamageSource source) {
        if (!active() || !MatchParticipant.saved(victim)) return false;
        var dying = draft.seat(victim);
        if (dying == null || dying.reviveAt > 0) return false;
        dying.deaths++;
        dying.recallOrigin = null;
        dying.reviveAt = elapsed + SECOND * (6 + ArenaServer.level(victim) * 2);
        var killer = source.getEntity() instanceof ServerPlayer p ? p : null;
        if (killer == null || side(killer) != 1 - dying.side) {
            killer = dying.contributors.entrySet().stream().filter(e -> elapsed - e.getValue() <= ASSIST)
                    .sorted(java.util.Map.Entry.<UUID, Integer>comparingByValue().reversed())
                    .map(e -> level.getServer().getPlayerList().getPlayer(e.getKey()))
                    .filter(p -> p != null && side(p) == 1 - dying.side).findFirst().orElse(null);
        }
        if (killer != null) {
            int payout = kills[0] + kills[1] == 0 ? 400 : 300;
            draft.seat(killer).kills++;
            kills[1 - dying.side]++;
            reward(killer, payout, 160 + 35 * ArenaServer.level(victim));
            for (var ally : players()) {
                if (ally == killer || side(ally) == dying.side) continue;
                Integer when = dying.contributors.get(ally.getUUID());
                if (when != null && elapsed - when <= ASSIST) {
                    draft.seat(ally).assists++;
                    reward(ally, 75, 95);
                }
            }
            ArenaServer.onKill(killer, victim, source);
        }
        dying.contributors.clear();
        ServerCorpses.matchDeath(victim);
        MatchParticipant.down(victim);
        dirty = true;
        return true;
    }

    private void respawn(ServerPlayer player, MatchDraft.Seat seat) {
        seat.reviveAt = 0;
        MatchParticipant.revive(player, level, map.fountain(seat.side));
    }

    void reward(ServerPlayer player, int gold, int xp) {
        if (!active() || side(player) < 0) return;
        if (gold > 0) economy.reward(player, gold);
        if (xp > 0 && ArenaServer.active(player)) ArenaServer.gain(player, xp);
    }

    void finish(int side) {
        if (closed || phase.equals("result")) return;
        winner = side;
        transition("result", 20);
    }

    private void restore(ServerPlayer player) {
        try {
            MatchParticipant.restore(player);
        } catch (RuntimeException failure) {
            LOGGER.error("Failed to restore {} in match {}. Retry from saved attachment on login.",
                    player.getUUID(), id, failure);
            if (!player.hasDisconnected()) player.connection.disconnect(
                    Component.literal("角色恢复中断，请重新连接以恢复对局前的角色"));
        }
    }

    private void cleanup(String part, Runnable task) {
        try {
            task.run();
        } catch (RuntimeException failure) {
            LOGGER.error("Error releasing {} in match {}", part, id, failure);
        }
    }

    private void release() {
        if (released) return;
        released = true;
        cleanup("units", units::close);
        cleanup("vision", vision::close);
        cleanup("economy", economy::close);
        for (var p : players()) restore(p);
        for (var team : teams) if (team != null)
            cleanup("team", () -> level.getScoreboard().removePlayerTeam(team));
        cleanup("terrain", terrain::close);
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        phase = "closed";
        release();
        for (var p : players()) MatchRooms.browse(p, "");
        draft.seats.clear();
    }

    JsonObject listing() {
        var json = new JsonObject();
        json.addProperty("id", id);
        json.addProperty("name", name);
        json.addProperty("phase", phase);
        json.addProperty("blue", draft.count(0));
        json.addProperty("red", draft.count(1));
        json.addProperty("progress", terrain.progress());
        return json;
    }

    JsonObject view(ServerPlayer player, String message) {
        var seat = draft.seat(player);
        JsonObject json = listing();
        json.addProperty("room", id);
        json.addProperty("round", round);
        json.addProperty("op", HeroKit.op(player));
        json.addProperty("self", player.getUUID().toString());
        json.addProperty("side", seat.side);
        json.addProperty("seconds", (remaining + SECOND - 1) / SECOND);
        json.addProperty("winner", winner);
        json.addProperty("mapError", terrain.error());
        json.addProperty("time", elapsed / SECOND);
        json.addProperty("blueKills", kills[0]);
        json.addProperty("redKills", kills[1]);
        json.addProperty("message", message.isBlank() ? notice : message);
        draft.write(json, seat, phase);
        if (active()) {
            json.addProperty("respawn", Math.max(0, (seat.reviveAt - elapsed + SECOND - 1) / SECOND));
            json.addProperty("recall", seat.recallOrigin == null ? -1 : seat.recallAt - elapsed);
            json.addProperty("centerX", map.centerX());
            json.addProperty("centerZ", map.centerZ());
            json.addProperty("groundY", map.groundY());
            economy.write(player, json);
            units.write(player, json);
            vision.write(player, json);
        }
        return json;
    }
}
