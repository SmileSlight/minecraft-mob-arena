package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.match.MatchMap;
import dev.mobarena.fullmod.match.RecallTiming;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** A room owns one map lease, a draft, and at most one live match. Its clock is always 20 Hz. */
final class MatchRoom implements AutoCloseable {
    private static final Logger LOGGER = LoggerFactory.getLogger("MobArena/Match");
    private static final int SECOND = MatchPhaseClock.SECOND;
    private static final int RECONNECT = MatchVacancy.GRACE_SECONDS * SECOND;
    private final MatchDraft draft;
    private final MatchPauseClock combatClock = new MatchPauseClock();
    private final MatchPauseVote pauseVote = new MatchPauseVote();
    private final MatchVacancy vacancy = new MatchVacancy();
    private final MatchPhaseClock phaseClock = new MatchPhaseClock();
    private final MatchRunes runes = new MatchRunes();
    private final MatchAnnouncements announcements = new MatchAnnouncements();
    private final MatchScorebook scorebook = new MatchScorebook();
    private final SeasonRewards season = new SeasonRewards();
    private final Map<UUID, MatchBot> bots = new LinkedHashMap<>();
    private final Map<UUID, String> rewards = new LinkedHashMap<>();
    private final Map<UUID, Vec3> deaths = new LinkedHashMap<>();
    private final Map<UUID, RespawnPanel> respawnPanels = new LinkedHashMap<>();
    private final Map<UUID, UUID> observing = new LinkedHashMap<>();
    private final MatchBallot[] ballots = new MatchBallot[2];
    private boolean soloExit;
    private String reason = "";
    private String startError = "";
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
    private int round, elapsed, winner = -1, management, pauseEpoch;
    private boolean dirty = true, bothSides, closed, released;
    final int slot;
    final MatchRooms.MapChoice choice;

    MatchRoom(int id, int slot, MatchRooms.MapChoice choice, ServerLevel level) {
        this.id = id;
        vacancy.tick(false, System.nanoTime());
        this.slot = slot;
        this.choice = choice;
        this.name = choice.title + " · " + id;
        this.level = level;
        map = choice.layout(slot);
        draft = new MatchDraft(slot, map.singleLane());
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
    boolean paused() { return active() && combatClock.paused(); }
    int pauseEpoch() { return pauseEpoch; }
    long localTime(long raw) { return combatClock.localTime(raw); }
    private boolean pauseAllowed() { return active() && draft.bots() && !bots.isEmpty(); }
    boolean soloExit() { return active() && soloExit; }
    boolean preparing() { return !closed && phase.equals("lobby"); }
    boolean closed() { return closed; }
    boolean mapFailed() { return !terrain.error().isEmpty(); }
    String summary() {
        String state = switch (phase) {
            case "lobby" -> terrain.ready() ? "等待准备" : "地图 " + terrain.progress() + "%";
            case "ban" -> "禁用";
            case "pick" -> "选人";
            case "runes" -> "配置符文";
            case "playing" -> (paused() ? "暂停 " : "对战 ") + elapsed / SECOND + " 秒";
            default -> mapFailed() ? terrain.error() : "结算";
        };
        return "#" + id + " " + name + "   蓝 " + draft.humans(0) + " / 红 " + draft.humans(1)
                + (draft.bots() ? "   人机 " + difficultyName() + " × " + (phase.equals("lobby") ?
                10 - draft.humans(-1) : draft.seats.size() - draft.humans(-1)) : "") + "   " + state;
    }
    private String difficultyName() {
        return switch (draft.difficulty()) { case "hard" -> "困难"; case "easy" -> "简单"; default -> "普通"; };
    }
    String configure(String action, String value) {
        if (closed || !phase.equals("lobby")) return "仅准备阶段可以更改人机设置";
        String result = draft.configure(action, value);
        if (result.isEmpty()) { dirty = true; notice = ""; }
        return result;
    }
    MatchBot bot(UUID id) { return bots.get(id); }
    int viewAngle(ServerPlayer player) {
        var seat = draft.seat(player);
        return seat == null ? 0 : seat.viewAngle;
    }
    void rotate(ServerPlayer player) {
        var seat = draft.seat(player);
        if (seat == null || !active() || paused() || seat.reviveAt > 0) return;
        seat.viewAngle = (seat.viewAngle + 1) % 3;
        dirty = true;
    }
    boolean contains(UUID player) { return draft.seats.containsKey(player); }
    MatchUnits units() { return units; }
    MatchEconomy economy() { return economy; }
    void teleportChanged() { dirty = true; }
    MatchRunes runes() { return runes; }
    MatchVision vision() { return vision; }
    PlayerTeam team(int side) { return teams[side]; }
    int side(ServerPlayer player) {
        var seat = draft.seat(player);
        return seat == null ? -1 : seat.side;
    }
    String lane(ServerPlayer player) {
        return draft.combatLane(draft.seat(player));
    }
    String role(ServerPlayer player) {
        var seat = draft.seat(player);
        return seat == null ? "" : seat.lane;
    }
    private boolean onlineHuman(ServerPlayer player) {
        var seat = draft.seat(player);
        return seat != null && !seat.bot && seat.offlineSince < 0 && !player.hasDisconnected();
    }
    private boolean occupied() {
        for (var p : level.getServer().getPlayerList().getPlayers()) if (onlineHuman(p)) return true;
        return false;
    }
    private int onlineCount() {
        int count = 0;
        for (var p : level.getServer().getPlayerList().getPlayers()) if (onlineHuman(p)) count++;
        return count;
    }
    boolean expiredWhileEmpty(long now) {
        return !closed && vacancy.expired(now) && !occupied();
    }
    void closeVacant() {
        LOGGER.info("Closing vacant match {} after {} seconds without human players ({})",
                id, MatchVacancy.GRACE_SECONDS, phase);
        close();
    }
    List<ServerPlayer> humans() {
        return level.getServer().getPlayerList().getPlayers().stream().filter(this::onlineHuman).toList();
    }
    private Set<UUID> voters() {
        var voters = new java.util.HashSet<UUID>();
        for (var p : level.getServer().getPlayerList().getPlayers()) if (onlineHuman(p)) voters.add(p.getUUID());
        return voters;
    }
    List<ServerPlayer> players() {
        var humans = humans();
        if (bots.isEmpty()) return humans;
        var all = new ArrayList<>(humans);
        all.addAll(bots.values());
        return all;
    }

    String join(List<ServerPlayer> party) {
        if (!phase.equals("lobby") || closed) return "该房间已经开始禁选";
        for (var player : party) {
            if (!player.isAlive() || player.isSpectator() || player.hasDisconnected()
                    || MatchParticipant.saved(player) || MatchRooms.room(player) != null)
                return "队员 " + player.getScoreboardName() + " 暂时无法加入";
        }
        String error = draft.joinParty(party);
        if (!error.isEmpty()) return error;
        vacancy.occupied();
        dirty = true;
        return "";
    }

    void leave(ServerPlayer player, boolean disconnect) {
        var seat = draft.seat(player);
        if (seat == null) return;
        if (disconnect && active()) {
            seat.recallOrigin = null;
            MatchEconomy.interruptSpell(player);
            seat.offlineSince = management;
            if (!occupied()) vacancy.tick(false, System.nanoTime());
            checkPauseVote();
            dirty = true;
            if (ballots[seat.side].disconnect(seat.id)) {
                reason = (seat.side == 0 ? "蓝方" : "红方") + "至少四名玩家掉线，本局平局";
                finish(-1);
            }
            return;
        }
        draft.seats.remove(seat.id);
        V19SignatureMechanics.forgetMatch(seat.id);
        if (!occupied()) vacancy.tick(false, System.nanoTime());
        deaths.remove(seat.id);
        respawnPanels.remove(seat.id);
        observing.remove(seat.id);
        if (!bots.isEmpty() && !disconnect) cleanup("bot list", () -> MatchBot.forget(player, bots.keySet()));
        if (MatchParticipant.saved(player)) {
            vision.leave(seat.id);
            economy.remove(player);
            restore(player);
            if (active() && soloExit) close();
            else if (active()) checkSides();
        } else if (phase.equals("ban") || phase.equals("pick") || phase.equals("runes")) {
            cancelDraft("有玩家离开，请重新准备");
        } else if (phase.equals("result") && draft.humans(-1) == 0) close();
        dirty = true;
    }

    private void checkSides() {
        if (draft.humans(-1) == 0) finish(-1);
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
        vacancy.occupied();
        checkPauseVote();
        ballots[seat.side].reconnect(seat.id);
        MatchParticipant.locator(player, true);
        level.getScoreboard().addPlayerToTeam(player.getScoreboardName(), teams[seat.side]);
        if (seat.reviveAt > elapsed) MatchParticipant.down(player);
        else if (seat.reviveAt > 0 || MatchParticipant.waiting(player)) respawn(player, seat);
        else MatchParticipant.reconnect(player, level, map.fountain(seat.side));
        if (paused()) ServerMotion.pauseChanged(player, true);
        dirty = true;
        return true;
    }

    String act(ServerPlayer player, String action, String value) {
        var seat = draft.seat(player);
        if (seat == null) return "你已离开房间";
        dirty = true;
        if (active()) {
            if (action.equals("surrender")) return surrender(seat, value);
            if (action.equals("pause") || action.equals("resume")) return votePause(seat, action, value);
            if (paused()) return "";
            if ("spell_swap".equals(action)) return economy.swapSpell(player, value);
            if (action.equals("buy") || action.equals("sell") || action.equals("move_gear")) {
                economy.action(player, action, value);
                return "";
            }
            if (action.equals("spectate") && seat.reviveAt > elapsed && MatchParticipant.waiting(player)) {
                observing.remove(seat.id);
                if (!value.isBlank()) {
                    for (var ally : draft.seats.values()) {
                        if (ally.side == seat.side && ally.reviveAt == 0 && ally.offlineSince < 0
                                && ally.id.toString().equals(value)) observing.put(seat.id, ally.id);
                    }
                }
                return "";
            }
            if (MatchParticipant.waiting(player) || !player.isAlive() || player.isSpectator()) return "";
            switch (action) {
                case "recall" -> {
                    if (seat.recallOrigin != null) seat.recallOrigin = null;
                    else if (ArenaStatuses.canCast(player)) {
                        var combat = ArenaServer.combat(player);
                        if (combat != null) {
                            combat.stop();
                            combat.skills().interruptChannelByAction(ArenaServer.now(player));
                        }
                        MatchEconomy.interruptSpell(player);
                        seat.recallOrigin = player.position();
                        seat.recallAt = elapsed + (SeasonGear.has(player, "symbiotic") ? 4 * MatchPhaseClock.SECOND : RecallTiming.CHANNEL);
                        seat.recallArrival = -1;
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
                case "bots", "difficulty" -> HeroKit.op(player) ? configure(action, value) : "仅管理员可以更改人机设置";
                case "lane" -> draft.lane(seat, value);
                case "ready" -> { seat.ready = !seat.ready; yield ""; }
                case "start" -> HeroKit.op(player) ? startDraft() : "需要管理员权限";
                default -> "";
            };
        }
        if (phase.equals("ban") && action.equals("ban")) {
            String message = draft.ban(seat, value);
            if (draft.bansComplete()) nextPick();
            return message;
        }
        if (phase.equals("pick") && action.equals("pick")) {
            String message = draft.pick(seat, value);
            if (message.isEmpty()) nextPick();
            return message;
        }
        if (phase.equals("runes")) return runes.act(player, action, value);
        return "";
    }

    private void notifyHumans(String text) {
        for (var member : humans()) member.sendSystemMessage(Component.literal(text).withColor(0xF2D28D));
    }

    private void checkPauseVote() {
        if (!pauseVote.open()) return;
        var result = pauseVote.tick(voters());
        if (result == MatchPauseVote.Result.ROSTER_CHANGED) notifyHumans("在线玩家发生变化，请重新发起表决");
        if (result == MatchPauseVote.Result.EXPIRED) notifyHumans("表决已超时，比赛状态不变");
        if (!pauseVote.open()) dirty = true;
    }

    private String votePause(MatchDraft.Seat seat, String action, String value) {
        if (!pauseAllowed()) return "仅人机对战可以暂停";
        if (seat.bot || seat.offlineSince >= 0 || paused() != action.equals("resume")
                || !value.equals("yes") && !value.equals("no")) return "当前表决不可用";
        String label = paused() ? "继续比赛" : "暂停比赛";
        switch (pauseVote.cast(seat.id, value.equals("yes"), voters())) {
            case PASSED -> {
                boolean next = !paused();
                var players = humans();
                if (next) for (var player : players) {
                    var combat = ArenaServer.combat(player);
                    if (combat != null) combat.pauseInput();
                }
                combatClock.setPaused(next, ArenaServer.now());
                pauseEpoch++;
                MatchRooms.clockChanged(this);
                for (var player : players) ServerMotion.pauseChanged(player, next);
                if (players.size() > 1) notifyHumans(next ? "比赛已暂停" : "比赛继续");
            }
            case OPENED -> notifyHumans("有人提议" + label + "，请在 30 秒内表决");
            case FAILED -> notifyHumans(label + "表决未通过");
            case REJECTED -> { return "你已投票或表决已结束"; }
            case ROSTER_CHANGED -> notifyHumans("在线玩家发生变化，请重新发起表决");
            case EXPIRED, RECORDED -> { }
        }
        return "";
    }

    private String surrender(MatchDraft.Seat seat, String value) {
        if (soloExit || seat.bot || seat.offlineSince >= 0) return "单人局可直接退出";
        if (!value.equals("yes") && !value.equals("no")) return "投票选项无效";
        var result = ballots[seat.side].cast(seat.id, value.equals("yes"), management);
        switch (result) {
            case PASSED -> {
                reason = (seat.side == 0 ? "蓝方" : "红方") + "通过投降表决";
                finish(1 - seat.side);
            }
            case REJECTED -> { return "本次投票不可用，请查看表决状态"; }
            case OPENED -> announce(seat.side, "本队发起投降表决，请在 30 秒内投票");
            case FAILED, EXPIRED -> announce(seat.side, "本队投降未通过，60 秒后可重新发起");
            case RECORDED -> { }
        }
        return "";
    }

    private void announce(int team, String text) {
        for (var member : humans()) if (side(member) == team)
            member.sendSystemMessage(Component.literal(text).withColor(0xF2D28D));
    }

    private void transition(String next) {
        phase = next;
        phaseClock.start(next, draft.bots(), draft.humans(-1));
        round++;
        dirty = true;
    }

    private void cancelDraft(String reason) {
        draft.reset();
        transition("lobby");
        notice = reason;
    }

    String startDraft() {
        if (!phase.equals("lobby") || closed) return "该房间已开始禁选或已关闭";
        if (!terrain.ready()) return "地形准备中";
        if (draft.seats.isEmpty()) return "至少需要一位玩家";
        for (var human : humans()) draft.refresh(human);
        if (!draft.begin()) return "当前目录的可选英雄不足";
        for (var human : humans()) HubServer.drafting(human);
        notice = "";
        transition("ban");
        return "";
    }

    private void nextPick() {
        // Bots are ordered after all humans and never wait on a turn timer.
        while (draft.current() != null && draft.current().bot) {
            if (!draft.autoPick()) {
                cancelDraft("可选英雄不足，请重新准备");
                return;
            }
        }
        if (draft.current() != null) {
            transition("pick");
            return;
        }
        runes.prepare(draft, humans());
        transition("runes");
    }

    private void startMatch() {
        try {
            begin();
        } catch (RuntimeException failure) {
            LOGGER.error("Could not start match {}", id, failure);
            startError = "本局未开始，不计胜负。请返回大厅重新创建房间。";
            reason = startError;
            finish(-1);
            release();
        }
    }

    private void begin() {
        var players = humans();
        if (players.size() != draft.humans(-1) || players.stream().anyMatch(p ->
                !p.isAlive() || p.isSpectator() || MatchParticipant.saved(p))) {
            cancelDraft("参赛玩家状态已变更，请重新准备");
            return;
        }
        var board = level.getScoreboard();
        for (int side = 0; side < 2; side++) teams[side] = MatchTeams.create(board, slot, side);
        bothSides = draft.count(0) > 0 && draft.count(1) > 0;
        soloExit = players.size() == 1;
        for (int team : new int[]{0, 1}) {
            var roster = new java.util.HashSet<UUID>();
            for (var human : players) if (side(human) == team) roster.add(human.getUUID());
            ballots[team] = new MatchBallot(roster);
        }
        transition("playing");
        for (var seat : draft.seats.values()) if (seat.bot)
            bots.put(seat.id, new MatchBot(this, seat, draft.difficulty()));
        economy.start();
        vision.begin();
        for (var player : players) {
            var seat = draft.seat(player);
            if (!MatchParticipant.begin(player, seat.hero, teams[seat.side], level, map.fountain(seat.side)))
                throw new IllegalStateException("Unable to equip " + seat.name);
        }
        for (var bot : bots.values()) bot.spawn();
        units.start();
        vision.tick();
    }

    void tick(int clock) {
        if (closed) return;
        if (vacancy.tick(occupied(), System.nanoTime())) {
            closeVacant();
            return;
        }
        if (phase.equals("lobby")) {
            if (!terrain.ready()) {
                terrain.tick();
                if (!terrain.error().isEmpty()) {
                    notice = terrain.error();
                    finish(-1);
                }
            }
            if (terrain.ready() && draft.fullAndReady()) notice = startDraft();
        } else if (phase.equals("ban") && phaseClock.expiredOnTick()) {
            for (var s : draft.seats.values()) if (!s.banned) draft.ban(s, "");
            nextPick();
        } else if (phase.equals("pick") && phaseClock.expiredOnTick()) {
            if (draft.autoPick()) nextPick();
            else cancelDraft("可选英雄不足，请重新准备");
        } else if (phase.equals("runes")) {
            if (runes.ready() || phaseClock.expiredOnTick()) startMatch();
        } else if (active()) {
            tickManagement();
            if (active() && !paused()) tickMatch();
        } else if (phase.equals("result")) {
            if (!released) release();
            if (phaseClock.expiredOnTick()) close();
        }
        if (closed) return;
        if (dirty || clock % (active() ? 4 : 10) == 0) {
            dirty = false;
            for (var player : humans()) MatchRooms.send(player, view(player, ""));
        }
    }

    private void tickManagement() {
        management++;
        checkPauseVote();
        for (int team = 0; team < ballots.length; team++)
            if (ballots[team].tick(management) == MatchBallot.Result.EXPIRED)
                announce(team, "投降表决超时，60 秒后可重新发起");
        for (var seat : List.copyOf(draft.seats.values())) {
            if (seat.offlineSince >= 0 && management - seat.offlineSince >= RECONNECT) {
                draft.seats.remove(seat.id);
                deaths.remove(seat.id);
                respawnPanels.remove(seat.id);
                observing.remove(seat.id);
                observing.values().removeIf(seat.id::equals);
                economy.expire(seat.id);
                vision.leave(seat.id);
                checkSides();
            }
        }
    }

    private void tickMatch() {
        elapsed++;
        for (var player : players()) {
            var seat = draft.seat(player);
            Vec3 spawn = map.fountain(seat.side);
            if (seat.reviveAt > 0) {
                if (elapsed >= seat.reviveAt) respawn(player, seat);
                else MatchParticipant.hold(player, level, viewpoint(seat, spawn));
                continue;
            }
            if (player.level() != level || !map.inside(player.position()) || player.getY() < map.groundY() - 4
                    || player.getY() > map.groundY() + 30) {
                teleport(player, spawn);
                cancelRecall(player);
            }
            if (seat.recallOrigin != null) {
                if (player.distanceToSqr(seat.recallOrigin) > .09 || !ArenaStatuses.canCast(player)) cancelRecall(player);
                else if (elapsed >= seat.recallAt) {
                    seat.recallOrigin = null;
                    teleport(player, spawn);
                    if (player.distanceToSqr(spawn) < .25) seat.recallArrival = elapsed;
                    dirty = true;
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
        for (var bot : bots.values()) {
            if (!active()) break;
            var seat = draft.seat(bot);
            if (seat.reviveAt == 0) bot.play(elapsed, seat.recallOrigin != null);
        }
    }

    private void teleport(ServerPlayer player, Vec3 destination) {
        ServerMotion.cancel(player);
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        player.teleportTo(level, destination.x, destination.y, destination.z, Set.of(),
                player.getYRot(), player.getXRot(), true);
    }

    private Vec3 viewpoint(MatchDraft.Seat seat, Vec3 spawn) {
        var watched = observing.get(seat.id);
        if (watched != null) {
            var peer = draft.seats.get(watched);
            var ally = MatchRooms.actor(level.getServer(), watched);
            if (peer != null && peer.side == seat.side && peer.reviveAt == 0 && peer.offlineSince < 0
                    && ally != null && ally.level() == level && !ally.isSpectator() && ally.isAlive()
                    && map.inside(ally.position())) return ally.position();
            observing.remove(seat.id);
        }
        return deaths.getOrDefault(seat.id, spawn);
    }

    void cancelRecall(ServerPlayer player) {
        var seat = draft.seat(player);
        if (seat != null && seat.recallOrigin != null && !paused()) {
            seat.recallOrigin = null;
            dirty = true;
        }
    }

    // Only called after hero visibility checks. Never send the channel origin to another player.
    void writeRecall(ServerPlayer hero, JsonObject point) {
        var seat = draft.seat(hero);
        if (seat == null) return;
        if (seat.recallOrigin != null) point.addProperty("recall", seat.recallAt - elapsed);
        else if (seat.recallArrival >= 0 && elapsed - seat.recallArrival < RecallTiming.ARRIVAL)
            point.addProperty("arrival", elapsed - seat.recallArrival);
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

    private boolean liveParticipant(ServerPlayer actor) {
        return actor != null && actor.level() == level && side(actor) >= 0 && actor.isAlive()
                && !MatchParticipant.waiting(actor) && draft.seat(actor).reviveAt == 0;
    }

    void aid(ServerPlayer source, ServerPlayer target) {
        if (!active() || paused() || !liveParticipant(source) || !liveParticipant(target)) return;
        if (side(source) == side(target)) season.aid(source.getUUID(), target.getUUID(), elapsed);
    }

    void control(ServerPlayer source, ServerPlayer target) {
        if (!active() || paused() || !liveParticipant(source) || !liveParticipant(target)) return;
        if (side(source) != side(target)) {
            season.control(source.getUUID(), target.getUUID(), elapsed);
        }
    }

    boolean down(ServerPlayer victim, DamageSource source) {
        if (!active() || !MatchParticipant.saved(victim)) return false;
        var dying = draft.seat(victim);
        if (dying == null || dying.reviveAt > 0) return false;
        dying.deaths++;
        if (!(victim instanceof MatchBot) && map.inside(victim.position()))
            deaths.put(dying.id, new Vec3(victim.getX(), map.groundY(), victim.getZ()));
        dying.recallOrigin = null;
        int victimLevel = ArenaServer.level(victim);
        dying.reviveAt = elapsed + SECOND * (6 + victimLevel * 2);
        var killer = source.getEntity() instanceof ServerPlayer p ? p
                : source.getEntity() instanceof LivingEntity mob ? ArenaSummons.owner(mob) : null;
        if (killer == null || side(killer) != 1 - dying.side) {
            killer = dying.contributors.entrySet().stream().filter(e -> elapsed - e.getValue() <= SeasonRewards.ASSIST)
                    .sorted(java.util.Map.Entry.<UUID, Integer>comparingByValue().reversed())
                    .map(e -> MatchRooms.actor(level.getServer(), e.getKey()))
                    .filter(p -> p != null && side(p) == 1 - dying.side).findFirst().orElse(null);
        }
        var credited = killer == null ? null : draft.seat(killer);
        var contributors = season.assistTicks(dying.id, credited == null ? null : credited.id, dying.contributors, elapsed);
        var price = season.price(dying.id, victimLevel, elapsed, lead(dying.side));
        var payout = announcements.down(credited, dying, elapsed, price);
        var receipts = new LinkedHashMap<UUID, Integer>();
        if (payout != null) {
            credited.kills++;
            kills[credited.side]++;
            var assists = new ArrayList<ServerPlayer>();
            var participants = new ArrayList<ServerPlayer>();
            participants.add(killer);
            for (var ally : players()) {
                if (side(ally) != credited.side || !contributors.containsKey(ally.getUUID())) continue;
                draft.seat(ally).assists++;
                assists.add(ally);
                // Spectators may move their camera to a teammate. Never use that for nearby XP.
                if (!MatchParticipant.waiting(ally) && ally.level() == level
                        && ally.position().subtract(victim.position()).horizontalDistanceSqr() <= 15 * 15)
                    participants.add(ally);
            }
            int paid = payHero(killer, victim, payout.gold(), false, receipts);
            int pool = price.assistPool(elapsed);
            for (int i = 0; i < assists.size(); i++)
                paid += payHero(assists.get(i), victim, SeasonRewards.share(pool, assists.size(), i), true, receipts);
            season.death(dying.id, victimLevel, paid);
            for (var actor : participants)
                xp(actor, SeasonRewards.killXp(victimLevel, ArenaServer.level(actor)) / participants.size());
            SeasonGear.death(victim, killer);
            SeasonGear.takedown(killer, victim, false, 0);
            FrostVenomRework.takedown(killer);
            for (var ally : assists) {
                SeasonGear.takedown(ally, victim, true, elapsed - contributors.get(ally.getUUID()));
                FrostVenomRework.takedown(ally);
            }
            ArenaServer.onKill(killer, victim, source);
        } else SeasonGear.death(victim, null);
        // Match knockouts keep a live spectator body, so Fabric AFTER_DEATH will not fire.
        V19SignatureMechanics.onDefeat(victim);
        SixHeroReworkMechanics.onEntityDeath(victim, source);
        EngineV2Mechanics.onEntityDeath(victim, source);
        announcements.hero(elapsed, credited, dying, payout, receipts);
        dying.contributors.clear();
        ServerCorpses.matchDeath(victim);
        if (victim instanceof MatchBot bot) bot.onDown();
        else {
            var actor = ArenaServer.combat(victim);
            if (actor != null) respawnPanels.put(dying.id, new RespawnPanel(actor));
        }
        MatchParticipant.down(victim);
        vision.lifeChanged(victim);
        dirty = true;
        return true;
    }

    private int payHero(ServerPlayer player, ServerPlayer victim, int price, boolean assist,
                        Map<UUID, Integer> receipts) {
        int paid = reward(player, price + economy.takedownBonus(player, assist), 0);
        season.takedown(player.getUUID(), paid);
        if (paid <= 0 || MatchBot.isBot(player)) return paid;
        receipts.put(player.getUUID(), paid);
        if (vision.sees(player, victim) && CombatVision.region(player, victim.position())
                && net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(player,
                dev.mobarena.fullmod.MinionBountyPacket.TYPE)) {
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player,
                    new dev.mobarena.fullmod.MinionBountyPacket(id, round, victim.getId(),
                            victim.position().add(0, victim.getBbHeight() + .4, 0), paid, assist));
        }
        return paid;
    }

    void structureFell(int winningSide, boolean tower, int lane, int tier, ServerPlayer player, Map<UUID, Integer> receipts) {
        announcements.structure(elapsed, winningSide, tower, lane, tier, player == null ? null : draft.seat(player), receipts);
        dirty = true;
    }

    private void respawn(ServerPlayer player, MatchDraft.Seat seat) {
        seat.reviveAt = 0;
        deaths.remove(seat.id);
        respawnPanels.remove(seat.id);
        observing.remove(seat.id);
        MatchParticipant.revive(player, level, map.fountain(seat.side));
        vision.lifeChanged(player);
        if (player instanceof MatchBot bot) bot.onRevive();
    }

    private int lead(int side) {
        return economy.teamGold(side) - economy.teamGold(1 - side);
    }

    int bounty(MatchDraft.Seat seat) {
        return seat.reviveAt > 0 ? 0 : season.bonus(seat.id, elapsed, lead(seat.side));
    }

    int reward(ServerPlayer player, int gold, int xp) {
        if (!active() || side(player) < 0) return 0;
        int paid = gold > 0 ? economy.reward(player, gold) : 0;
        if (xp > 0) xp(player, xp);
        return paid;
    }

    /** Use for last hits, camps and support income. Passive gold and tower payouts bypass this. */
    int farm(ServerPlayer player, int gold) {
        int side = side(player);
        boolean behind = side >= 0 && lead(side) < 0;
        int paid = reward(player, gold, 0);
        season.farm(player.getUUID(), paid, behind);
        return paid;
    }

    void xp(ServerPlayer player, double amount) {
        if (!active() || side(player) < 0 || !ArenaServer.active(player)) return;
        int whole = season.xp(player.getUUID(), amount);
        if (whole > 0) ArenaServer.gain(player, whole);
    }

    void shareXp(List<ServerPlayer> recipients, double total) {
        if (recipients.isEmpty()) return;
        double share = total / recipients.size();
        for (var player : recipients) xp(player, share);
    }

    /** Sample the deficit before distributing the tower or epic monster's ordinary rewards. */
    void objectiveBounty(int side) {
        if (!active() || side < 0 || side > 1) return;
        int pool = SeasonRewards.objective(elapsed, -lead(side));
        if (pool == 0) return;
        var members = players().stream().filter(player -> side(player) == side).toList();
        int paid = 0;
        for (int i = 0; i < members.size(); i++)
            paid += reward(members.get(i), SeasonRewards.share(pool, members.size(), i), 0);
        if (paid > 0) announce(side, "已领取战略点赏金，全队共获得 " + paid + " 金币");
    }

    void finish(int side) {
        if (closed || phase.equals("result")) return;
        boolean completed = active() && bothSides && (side == 0 || side == 1);
        winner = side;
        transition("result");
        MatchRooms.clockChanged(this);
        if (completed) {
            var online = humans();
            for (int team : new int[]{0, 1}) {
                var members = online.stream().filter(p -> side(p) == team && MatchParticipant.saved(p)).toList();
                var best = members.stream().max(java.util.Comparator.comparingInt(p -> {
                    var s = draft.seat(p);
                    return 3 * s.kills + 2 * s.assists - s.deaths;
                })).orElse(null);
                for (var p : members) cleanup("settlement", () -> rewards.put(p.getUUID(),
                        HubEconomy.reward(p, draft.seat(p).hero, team == side, p == best)));
            }
        }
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
        draft.seats.keySet().forEach(V19SignatureMechanics::forgetMatch);
        for (var bot : bots.values()) cleanup("bot", bot::despawn);
        if (!bots.isEmpty()) for (var p : humans())
            cleanup("bot list", () -> MatchBot.forget(p, bots.keySet()));
        bots.clear();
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
        MatchRooms.clockChanged(this);
        release();
        for (var p : players()) cleanup("room browser", () -> MatchRooms.browse(p, ""));
        draft.seats.clear();
    }

    JsonObject listing() {
        var json = new JsonObject();
        json.addProperty("id", id);
        json.addProperty("name", name);
        json.addProperty("mapId", map.key());
        json.addProperty("mapName", choice.title);
        json.addProperty("phase", phase);
        int blue = draft.humans(0), red = draft.humans(1);
        json.addProperty("blue", blue);
        json.addProperty("red", red);
        json.addProperty("bots", draft.bots());
        json.addProperty("difficulty", draft.difficulty());
        boolean preview = draft.bots() && phase.equals("lobby");
        json.addProperty("botBlue", (preview ? 5 : draft.count(0)) - blue);
        json.addProperty("botRed", (preview ? 5 : draft.count(1)) - red);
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
        json.addProperty("seconds", phaseClock.seconds());
        json.addProperty("winner", winner);
        if (phase.equals("result")) {
            json.addProperty("reward", rewards.getOrDefault(seat.id, ""));
            json.addProperty("reason", reason);
            if (!startError.isEmpty()) json.addProperty("startError", startError);
        }
        json.addProperty("mapError", terrain.error());
        json.addProperty("time", elapsed / SECOND);
        json.addProperty("blueKills", kills[0]);
        json.addProperty("redKills", kills[1]);
        json.addProperty("message", message.isBlank() ? notice : message);
        draft.write(json, seat, phase);
        if (phase.equals("runes")) runes.write(player, json);
        if (active()) {
            json.addProperty("respawn", Math.max(0, (seat.reviveAt - elapsed + SECOND - 1) / SECOND));
            if (seat.reviveAt > elapsed) {
                var panel = respawnPanels.get(player.getUUID());
                if (panel != null) json.add("respawnHud", panel.view(player));
                var origin = deaths.getOrDefault(seat.id, map.fountain(seat.side));
                json.addProperty("deathX", origin.x);
                json.addProperty("deathZ", origin.z);
                json.addProperty("spectating", observing.containsKey(seat.id) ? observing.get(seat.id).toString() : "");
            }
            json.addProperty("recall", seat.recallOrigin == null ? -1 : seat.recallAt - elapsed);
            json.addProperty("centerX", map.centerX());
            json.addProperty("centerZ", map.centerZ());
            json.addProperty("groundY", map.groundY());
            json.addProperty("viewAngle", seat.viewAngle);
            json.addProperty("soloExit", soloExit);
            if (!soloExit) ballots[seat.side].write(json, seat.id, management);
            json.addProperty("pauseAllowed", pauseAllowed());
            json.addProperty("paused", paused());
            if (pauseAllowed()) {
                long raw = ArenaServer.now();
                json.addProperty("pauseOffset", combatClock.offset(raw));
                json.addProperty("pausedAt", localTime(raw));
                json.add("pauseVote", pauseVote.view(seat.id, onlineCount()));
            }
            economy.write(player, json);
            json.addProperty("objectiveBounty", SeasonRewards.objective(elapsed, -lead(seat.side)));
            runes.writeBuff(player, json, elapsed);
            var teleports = economy.teleports();
            units.write(player, json, teleports);
            vision.write(player, json, teleports);
            scorebook.write(this, draft, player, json);
            announcements.write(json, seat.id, elapsed);
        }
        return json;
    }
}
