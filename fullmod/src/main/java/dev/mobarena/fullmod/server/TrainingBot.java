package dev.mobarena.fullmod.server;

import com.mojang.authlib.GameProfile;
import dev.mobarena.fullmod.Wire;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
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

/**
 * Blank-slate training character (白板训练角色) inside {@link HubTraining}:
 * <ul>
 *   <li>{@link Kind#ALLY}: stationary friendly hero on the player's team for testing ally shields, heals, tethers, leaps, revives, and mounts.</li>
 *   <li>{@link Kind#ENEMY_MELEE}: stationary hostile melee hero that basic-attacks nearby players in range without moving or casting skills.</li>
 *   <li>{@link Kind#ENEMY_RANGED}: stationary hostile ranged hero that fires real basic-attack projectiles at nearby players without moving or casting skills.</li>
 * </ul>
 */
public final class TrainingBot extends FakePlayer {
    public enum Kind {
        ALLY("zombie", "友方白板", false, 0x81efda, ChatFormatting.AQUA),
        ENEMY_MELEE("zombie", "敌方近战白板", true, 0xff9682, ChatFormatting.RED),
        ENEMY_RANGED("skeleton", "敌方远程白板", true, 0xffc66d, ChatFormatting.GOLD);

        public final String heroId;
        public final String label;
        public final boolean hostile;
        public final int accentColor;
        public final ChatFormatting nameColor;

        Kind(String heroId, String label, boolean hostile, int accentColor, ChatFormatting nameColor) {
            this.heroId = heroId;
            this.label = label;
            this.hostile = hostile;
            this.accentColor = accentColor;
            this.nameColor = nameColor;
        }
    }

    private static int serialCounter = 1;
    private final ServerLevel world;
    private final Kind kind;
    private final PlayerTeam assignedTeam;
    private final Vec3 homePos;
    private final float homeYaw;
    private GameType mode = GameType.ADVENTURE;
    private boolean spawned;
    private double lastY;
    private double descent;
    public long lastCombatClock = -1000;

    private TrainingBot(ServerLevel level, GameProfile profile, Kind kind, PlayerTeam team, Vec3 pos, float yaw) {
        super(level, profile);
        this.world = level;
        this.kind = kind;
        this.assignedTeam = team;
        this.homePos = pos;
        this.homeYaw = yaw;
    }

    public Kind kind() { return kind; }
    public boolean hostile() { return kind.hostile; }
    public String label() { return kind.label; }

    static TrainingBot createAndSpawn(ServerLevel level, Kind kind, PlayerTeam team, Vec3 pos, float yaw) {
        var server = level.getServer();
        String name;
        UUID id;
        do {
            int n = serialCounter++;
            if (serialCounter > 9999) serialCounter = 1;
            String prefix = switch (kind) {
                case ALLY -> "友方白板";
                case ENEMY_MELEE -> "近战敌方";
                case ENEMY_RANGED -> "远程敌方";
            };
            name = prefix + "#" + n;
            id = UUID.randomUUID();
        } while (server.getPlayerList().getPlayer(id) != null
                || server.getPlayerList().getPlayerByName(name) != null);

        var bot = new TrainingBot(level, new GameProfile(id, name), kind, team, pos, yaw);
        bot.spawn();
        return bot.spawned ? bot : null;
    }

    public void introduce(ServerPlayer viewer) {
        if (!spawned || viewer == this || MatchBot.isBot(viewer) || viewer.hasDisconnected()) return;
        viewer.connection.send(new ClientboundPlayerInfoUpdatePacket(
                EnumSet.of(Action.ADD_PLAYER, Action.UPDATE_GAME_MODE), List.of(this)));
    }

    static void forget(ServerLevel level, Collection<UUID> ids) {
        if (ids.isEmpty()) return;
        var list = level.getServer().getPlayerList();
        var removable = ids.stream().filter(id -> list.getPlayer(id) == null).toList();
        if (removable.isEmpty()) return;
        for (ServerPlayer viewer : list.getPlayers()) {
            if (!MatchBot.isBot(viewer) && !viewer.hasDisconnected()) {
                viewer.connection.send(new ClientboundPlayerInfoRemovePacket(removable));
            }
        }
    }

    private void spawn() {
        if (spawned) return;
        snapTo(homePos.x, homePos.y, homePos.z, homeYaw, 0);
        setYRot(homeYaw);
        setYHeadRot(homeYaw);
        yBodyRot = homeYaw;
        lastY = homePos.y;
        setGameMode(GameType.ADVENTURE);
        addTag("mobarena_training_bot");
        var board = world.getScoreboard();
        if (assignedTeam != null) {
            board.addPlayerToTeam(getScoreboardName(), assignedTeam);
        }
        setCustomName(Component.literal(kind.label).withStyle(kind.nameColor));
        spawned = true;
        try {
            MatchParticipant.locator(this, true);
            world.addNewPlayer(this);
            if (world.getEntity(getUUID()) != this) {
                throw new IllegalStateException("TrainingBot failed to enter world");
            }
            new HeroProfile("", Map.of(), List.of(), 0, Optional.empty()).choose(kind.heroId).save(this);
            HeroKit.equip(this);
            MatchParticipant.activate(this, true);
            // Set generous blank-slate HP (2400 max; ally starts at 70% HP so healing skills show real numbers immediately!)
            var maxHp = getAttribute(Attributes.MAX_HEALTH);
            if (maxHp != null && maxHp.getBaseValue() < 2400.0) {
                maxHp.setBaseValue(2400.0);
            }
            setHealth(kind == Kind.ALLY ? getMaxHealth() * 0.70f : getMaxHealth());
            world.getChunkSource().move(this);
        } catch (RuntimeException failure) {
            despawn();
            throw failure;
        }
    }

    @Override
    public PlayerTeam getTeam() {
        return spawned ? assignedTeam : null;
    }

    @Override
    public boolean isInvulnerableTo(ServerLevel level, DamageSource source) {
        return !spawned || isRemoved() || level != world || isSpectator() || getAbilities().invulnerable;
    }

    @Override
    public GameType gameMode() {
        return mode == null ? GameType.ADVENTURE : mode;
    }

    @Override
    public boolean setGameMode(GameType next) {
        boolean changed = mode != next;
        mode = next;
        next.updatePlayerAbilities(getAbilities());
        noPhysics = next == GameType.SPECTATOR;
        return changed;
    }

    @Override
    public void tick() {
        if (!spawned || isRemoved()) return;
        doTick();
    }

    void keepAlive() {
        setHealth(1.0f);
    }

    void maintainAndAct(long courtClock, int resetTicks, Collection<ServerPlayer> enrolledPlayers) {
        if (!spawned || isRemoved() || !isAlive()) return;
        setSprinting(false);
        getFoodData().setFoodLevel(20);
        if (courtClock % 20 == 0) {
            HeroKit.repair(this);
            if (getInventory().getSelectedSlot() != 0) HeroKit.selectWeapon(this, 0);
        }

        // Apply vertical gravity when not driven by scripted airborne/pull motion; never walk autonomously.
        if (!ServerMotion.active(this) && !V19SignatureMechanics.beingCarried(this)) {
            double dy = gravity();
            if (dy != 0) move(MoverType.SELF, new Vec3(0, dy, 0));
        }
        lastY = getY();
        world.getChunkSource().move(this);

        // Out-of-combat maintenance: restore enemy HP to 100%, or reset ally HP to 70% so heals can be tested repeatedly.
        if (courtClock - lastCombatClock >= resetTicks) {
            float targetHp = kind == Kind.ALLY ? getMaxHealth() * 0.70f : getMaxHealth();
            if (Math.abs(getHealth() - targetHp) > 1.0f && ArenaStatuses.shieldAmount(this) <= 0.1) {
                setHealth(targetHp);
            }
        }

        // Allied blank character does nothing at all (stands completely still).
        if (!kind.hostile) return;

        // Hostile blank character: never moves and never casts skills; basic-attacks nearest in-range player.
        var combat = ArenaServer.combat(this);
        if (combat == null || !ArenaServer.active(this) || !ArenaStatuses.canAttack(this)) return;
        if (combat.windingBasic() || ServerMotion.active(this)) return;

        long now = ArenaServer.now(this);
        if (!combat.basicReady(now)) return;

        double attackRange = combat.stat("attack_range");
        ServerPlayer nearest = null;
        double bestDistSq = Double.POSITIVE_INFINITY;
        for (ServerPlayer candidate : enrolledPlayers) {
            if (candidate == null || !candidate.isAlive() || candidate.isSpectator()
                    || candidate.level() != world || this.isAlliedTo(candidate)) continue;
            if (!ServerAutoTarget.selectableForBasic(this, candidate)) continue;
            if (!ArenaGeometry.basicInRange(this, candidate, attackRange)) continue;
            double dSq = ArenaGeometry.centerDistanceSqr(this, candidate);
            if (dSq < bestDistSq) {
                bestDistSq = dSq;
                nearest = candidate;
            }
        }

        if (nearest != null) {
            Vec3 delta = nearest.getEyePosition().subtract(getEyePosition());
            if (delta.horizontalDistanceSqr() > 1e-5) {
                float yaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
                float pitch = (float) -Math.toDegrees(Math.atan2(delta.y, delta.horizontalDistance()));
                setYRot(yaw);
                setYHeadRot(yaw);
                yBodyRot = yaw;
                setXRot(pitch);
            }
            Vec3 dir = delta.lengthSqr() > 1e-5 ? delta.normalize() : getLookAngle();
            combat.tapTarget(now, nearest, dir);
            lastCombatClock = courtClock;
        }
    }

    private double gravity() {
        double previous = lastY;
        lastY = getY();
        if (isNoGravity() || getAbilities().flying || getDeltaMovement().y > 0
                || ArenaStatuses.has(this, "airborne") || Math.abs(getY() - previous) > 0.001) {
            descent = 0;
            return 0;
        }
        if (onGround()) {
            descent = 0;
            return -0.01;
        }
        descent = Math.min(0.8, descent + 0.08);
        return -descent;
    }

    void despawn() {
        if (!spawned) return;
        spawned = false;
        UUID id = getUUID();
        String scoreName = getScoreboardName();
        try {
            var combat = ArenaServer.combat(this);
            if (combat != null) combat.stop();
            ArenaServer.clear(this);
            ArenaStatuses.clearSource(this);
            ArenaStatuses.clear(this);
            ServerControl.forget(this);
            ArenaGeometrySync.forget(this);
        } finally {
            var board = world.getScoreboard();
            if (assignedTeam != null && board.getPlayersTeam(scoreName) == assignedTeam
                    && world.getServer().getPlayerList().getPlayerByName(scoreName) == null) {
                board.removePlayerFromTeam(scoreName);
            }
            if (world.getEntity(id) == this) {
                world.removePlayerImmediately(this, Entity.RemovalReason.DISCARDED);
            }
            forget(world, List.of(id));
        }
    }
}
