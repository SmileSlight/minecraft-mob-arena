package dev.mobarena.fullmod.server;

import com.mojang.authlib.GameProfile;
import dev.mobarena.fullmod.Wire;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Action;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;

/** A real server-side combatant. The room owns its lifetime, never the login or player-save system. */
public final class MatchBot extends FakePlayer {
    private final MatchRoom room;
    private final MatchDraft.Seat seat;
    private final MatchBotPath path;
    private final MatchBotCombat combat;
    private final MatchBotTactics tactics;
    private final MatchBotLoadout loadout;
    private final int reaction;
    private GameType mode = GameType.ADVENTURE;
    private MatchBotTactics.Plan plan;
    private int thinkAt;
    private boolean spawned, wasRecalling;
    private double lastY, descent;

    MatchBot(MatchRoom room, MatchDraft.Seat seat, String difficulty) {
        super(room.level(), new GameProfile(seat.id, seat.name));
        if (!seat.bot) throw new IllegalArgumentException("Cannot spawn a bot for a human seat");
        this.room = room;
        this.seat = seat;
        reaction = switch (difficulty) { case "easy" -> 10; case "hard" -> 3; default -> 6; };
        path = new MatchBotPath(room.map());
        combat = new MatchBotCombat(this, seat.hero, seat.lane, difficulty);
        tactics = new MatchBotTactics(room, this, seat.hero, seat.lane, difficulty);
        loadout = new MatchBotLoadout(room, this, seat.hero, seat.lane, difficulty);
    }

    public static boolean isBot(ServerPlayer player) { return player instanceof MatchBot || player instanceof TrainingBot; }

    // FakePlayer has no keyboard state. Use the same current movement plan for the illusioner's release hop.
    Vec3 hopDirection() {
        return plan == null || plan.recall() ? Vec3.ZERO : tactics.hopDirection(plan);
    }

    /** Sent before pairing the visible body. Never add an AI seat to the online list. */
    public void introduce(ServerPlayer viewer) {
        if (!spawned || viewer == this || isBot(viewer) || viewer.hasDisconnected()
                || !room.contains(viewer.getUUID()) || !MatchVision.allowTracking(viewer, this)) return;
        viewer.connection.send(new ClientboundPlayerInfoUpdatePacket(
                EnumSet.of(Action.ADD_PLAYER, Action.UPDATE_GAME_MODE), List.of(this)));
    }

    static void forget(ServerPlayer viewer, Collection<UUID> ids) {
        if (viewer == null || isBot(viewer) || viewer.hasDisconnected() || ids.isEmpty()) return;
        var list = viewer.level().getServer().getPlayerList();
        var removable = ids.stream().filter(id -> list.getPlayer(id) == null).toList();
        if (!removable.isEmpty()) viewer.connection.send(new ClientboundPlayerInfoRemovePacket(removable));
    }

    void spawn() {
        if (spawned) return;
        var server = room.level().getServer();
        var online = server.getPlayerList();
        // ServerLevel.addNewPlayer can discard a body on UUID collision. Refuse before touching it.
        if (online.getPlayer(seat.id) != null || online.getPlayerByName(seat.name) != null)
            throw new IllegalStateException("Bot seat conflicts with an online player: " + seat.name);
        for (var world : server.getAllLevels()) {
            if (world.getEntity(seat.id) != null || world.players().stream()
                    .anyMatch(other -> other.getScoreboardName().equalsIgnoreCase(seat.name)))
                throw new IllegalStateException("Duplicate bot identity: " + seat.name);
        }
        Vec3 start = tactics.spawn(seat.side);
        snapTo(start.x, start.y, start.z, seat.side == 0 ? -135 : 45, 0);
        lastY = start.y;
        setGameMode(GameType.ADVENTURE);
        addTag("mobarena_bot");
        MatchTeams.enrollBot(room.team(seat.side), room.slot, seat, MatchRooms::ownsTeam);
        spawned = true;
        try {
            MatchParticipant.locator(this, true);
            room.level().addNewPlayer(this);
            if (room.level().getEntity(seat.id) != this) throw new IllegalStateException("Bot failed to enter the world");
            MatchParticipant.equipBot(this, seat.hero);
            room.level().getChunkSource().move(this);
        } catch (RuntimeException failure) {
            despawn();
            throw failure;
        }
    }

    @Override public PlayerTeam getTeam() {
        return room == null || !spawned ? null : room.team(seat.side);
    }

    @Override public boolean isInvulnerableTo(ServerLevel world, DamageSource source) {
        return !spawned || isRemoved() || world != room.level() || !room.active()
                || isSpectator() || MatchParticipant.waiting(this) || getAbilities().invulnerable;
    }

    @Override public GameType gameMode() { return mode == null ? GameType.ADVENTURE : mode; }

    @Override public boolean setGameMode(GameType next) {
        boolean changed = mode != next;
        mode = next;
        next.updatePlayerAbilities(getAbilities());
        noPhysics = next == GameType.SPECTATOR;
        if (changed && spawned) {
            for (var viewer : room.humans()) {
                if (MatchVision.allowTracking(viewer, this)) viewer.connection.send(
                        new ClientboundPlayerInfoUpdatePacket(Action.UPDATE_GAME_MODE, this));
            }
        }
        return changed;
    }

    /** FakePlayer.tick is empty. Supply the world-side player tick normally driven by a connection. */
    @Override public void tick() {
        if (!spawned || isRemoved()) return;
        doTick();
    }

    void play(int now, boolean recalling) {
        if (!spawned || isRemoved() || !isAlive() || isSpectator() || !room.active()
                || MatchParticipant.waiting(this) || level() != room.level()) return;
        setSprinting(false);
        getFoodData().setFoodLevel(20);
        if (now % 10 == 0) HeroKit.repair(this);
        try {
            if (MatchEconomy.channeling(this)) {
                plan = null;
                return;
            }
            if (recalling) {
                wasRecalling = true;
                plan = null;
                return;
            }
            if (wasRecalling) {
                wasRecalling = false;
                if (distanceToSqr(room.map().fountain(seat.side)) > 49) tactics.recallInterrupted(now);
                path.reset();
            }
            if (plan == null || now >= thinkAt || plan.target() != null && !plan.target().isAlive()) {
                var next = tactics.decide(now, loadout.wantsShop());
                if (plan != null && (next.retreating() != plan.retreating() || next.basicOnly() != plan.basicOnly()))
                    path.reset();
                plan = next;
                thinkAt = now + reaction;
            }
            if (plan.recall()) {
                // End a previous order without starting a new attack, spell or ward on the recall tick.
                if (combat.holding()) {
                    combat.tick(now, null, true, true);
                    return;
                }
                if (!ArenaStatuses.canCast(this) || !canWalk()) return;
                combat.stop();
                room.act(this, "recall", "");
                wasRecalling = seat.recallOrigin != null;
                if (!wasRecalling) tactics.recallInterrupted(now);
                plan = null;
                path.reset();
                return;
            }
            var intent = plan;
            if (!intent.basicOnly() && !MatchVision.isWard(intent.target()) && !V19SignatureMechanics.beingCarried(this)
                    && !SunPrismRework.boxed(this) && !combat.ambushing())
                loadout.tick(now, intent.target(), intent.retreating());
            // Do not issue a fresh attack or a single movement step after starting Teleport.
            if (MatchEconomy.channeling(this)) {
                plan = null;
                path.reset();
                return;
            }
            if (plan != intent || isSpectator() || !isAlive() || isRemoved()) return;
            combat.tick(now, intent.target(), intent.retreating(), intent.basicOnly());
            // Scripted perches own both horizontal motion and gravity until dismount.
            if (isRemoved() || !isAlive() || isSpectator() || ServerMotion.active(this)
                    || V19SignatureMechanics.beingCarried(this)) return;
            double dy = gravity();
            Vec3 walking = Vec3.ZERO;
            if (canWalk() && !combat.holding()) {
                double gap = intent.goal().subtract(position()).horizontalDistance();
                double step = Math.min(gap, getAttributeValue(Attributes.MOVEMENT_SPEED) * 2.15);
                if (gap > .12 && step > 0) {
                    Vec3 direction = path.next(this, intent.goal(), now);
                    if (direction.horizontalDistanceSqr() > .5) {
                        float yaw = (float)Math.toDegrees(Math.atan2(-direction.x, direction.z));
                        setYRot(yaw);
                        setYHeadRot(yaw);
                        yBodyRot = yaw;
                        setXRot(0);
                        walking = direction.scale(step);
                    }
                }
            }
            if (dy != 0 || walking.horizontalDistanceSqr() > 0) move(MoverType.SELF, walking.add(0, dy, 0));
            lastY = getY();
        } finally {
            if (spawned && !isRemoved()) level().getChunkSource().move(this);
        }
    }

    private boolean canWalk() {
        return !ServerMotion.active(this) && ArenaStatuses.canMove(this)
                && (ServerControl.flags(this) & Wire.CONTROL_MOVE) == 0;
    }

    /** Let native physics and scripted movement win. Supply gravity only for a stationary airborne body. */
    private double gravity() {
        double previous = lastY;
        lastY = getY();
        if (isNoGravity() || getAbilities().flying || getDeltaMovement().y > 0 || ArenaStatuses.has(this, "airborne")
                || Math.abs(getY() - previous) > .001) {
            descent = 0;
            return 0;
        }
        if (onGround()) {
            descent = 0;
            return -.01;
        }
        descent = Math.min(.8, descent + .08);
        return -descent;
    }

    void onDown() {
        combat.stop();
        path.reset();
        wasRecalling = false;
        plan = null;
        descent = 0;
    }

    void onRevive() {
        ServerCorpses.removeBot(this);
        path.reset();
        tactics.resetLife();
        wasRecalling = false;
        plan = null;
        lastY = getY();
        descent = 0;
        level().getChunkSource().move(this);
    }

    void despawn() {
        if (!spawned) return;
        spawned = false;
        var level = room.level();
        try {
            combat.stop();
            ArenaServer.clear(this);
            ArenaStatuses.clearSource(this);
            ArenaStatuses.clear(this);
            ServerControl.forget(this);
            ArenaGeometrySync.forget(this);
            ServerCorpses.removeBot(this);
        } finally {
            var board = level.getScoreboard();
            if (board.getPlayersTeam(seat.name) == room.team(seat.side)
                    && level.getServer().getPlayerList().getPlayerByName(seat.name) == null)
                board.removePlayerFromTeam(seat.name);
            if (level.getEntity(seat.id) == this)
                level.removePlayerImmediately(this, Entity.RemovalReason.DISCARDED);
        }
    }
}
