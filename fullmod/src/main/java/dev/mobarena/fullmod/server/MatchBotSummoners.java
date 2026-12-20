package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.SummonerBook;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Room-clock decisions only. Every cast still uses the selected slot and the player's validation path. */
final class MatchBotSummoners {
    private final MatchRoom room;
    private final ServerPlayer player;
    private final int lane;
    private int nextDefense;

    MatchBotSummoners(MatchRoom room, ServerPlayer player, String role) {
        this.room = room;
        this.player = player;
        lane = MatchBotFormation.of(room.map().singleLane(), role).lane();
    }

    static int available(List<BattleLoadout.Slot> spells, String id) {
        for (int slot = 0; slot < spells.size(); slot++) {
            var spell = spells.get(slot);
            if (spell.enabled() && spell.cooldownTicks() == 0 && id.equals(spell.id())) return slot;
        }
        return -1;
    }

    private boolean cast(int slot, Vec3 point) {
        if (slot < 0) return false;
        if (point == null) return BattleLoadout.useSummoner(player, slot);
        Vec3 delta = point.subtract(player.position());
        float yaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
        return BattleLoadout.useSummoner(player, slot, yaw, 0, point);
    }

    private boolean visibleEnemy(ServerPlayer enemy) {
        return room.side(enemy) == 1 - room.side(player) && ArenaCombat.target(player, enemy)
                && CombatVision.entity(player, enemy);
    }

    static boolean canCleanse(boolean airborne, boolean suppressed, boolean disabled,
                              boolean exhausted, boolean ignited, double health) {
        return !airborne && !suppressed && (disabled || exhausted || ignited && health < .55);
    }

    boolean cleanse(List<BattleLoadout.Slot> spells) {
        int slot = available(spells, "cleanse");
        return slot >= 0 && canCleanse(ArenaStatuses.has(player, "airborne"), ArenaStatuses.has(player, "suppression"),
                MatchBotLoadout.disabled(player), MatchEconomy.exhausted(player), MatchEconomy.ignited(player), fraction(player))
                && cast(slot, null);
    }

    // Return only after a trip home. Never spend a five-minute cooldown on opening lane setup.
    static boolean returnReady(int age, double health, double distance, double towerHp, int attackers) {
        return age >= 90 * 20 && health >= .93 && distance >= 40 && towerHp >= .35 && attackers <= 1;
    }

    void returnFromShop(int now) {
        if (now < 90 * 20 || fraction(player) < .93 || !ArenaStatuses.canDash(player)) return;
        int slot = available(BattleLoadout.snapshot(player).summoners(), "teleport");
        if (slot < 0) return;
        int side = room.side(player);
        var map = room.map();
        var enemies = room.players().stream().filter(this::visibleEnemy).toList();
        if (enemies.stream().anyMatch(enemy -> enemy.distanceToSqr(map.nexus(side)) < 28 * 28)) return;
        var units = room.units().visibleUnits(side);
        // Tiers start at the outer tower. Fall back to the next tower if the landing is being overrun.
        for (int tier = 0; tier < map.laneTowerCount(); tier++) {
            var spot = map.tower(side, lane, tier);
            for (var tower : units) {
                if (room.units().side(tower) != side || !MatchUnits.tower(tower)
                        || spot.subtract(tower.position()).horizontalDistanceSqr() >= 1) continue;
                int attackers = 0;
                for (var enemy : enemies)
                    if (enemy.position().subtract(spot).horizontalDistanceSqr() < 12 * 12) attackers++;
                if (returnReady(now, fraction(player), spot.subtract(player.position()).horizontalDistance(),
                        fraction(tower), attackers) && cast(slot, tower.position())) return;
            }
        }
    }

    private static double fraction(LivingEntity unit) {
        return unit.getHealth() / Math.max(1, unit.getMaxHealth());
    }

    static boolean smiteHero(int damage, int charges, double enemyHp, boolean retreating, boolean inReach) {
        return damage >= SummonerBook.smite(SummonerBook.FINAL_EVOLUTION) && charges > 0
                && (enemyHp <= 40 || charges == SummonerBook.SMITE_CHARGES && (retreating || !inReach));
    }

    /** Secure a large monster even if the combat AI is currently fighting a champion in the pit. */
    private boolean smite(int slot, ServerPlayer enemy, boolean retreating) {
        int damage = MatchEconomy.smiteDamage(player);
        double reach = SummonerBook.range("smite");
        LivingEntity best = null;
        for (var unit : room.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(reach),
                room.units()::largeMonster)) {
            if (unit.getHealth() > damage || !room.units().canSiege(unit) || !CombatVision.entity(player, unit)
                    || !ArenaGeometry.centerInRange(player, unit, reach, false)) continue;
            if (best == null || unit.getMaxHealth() > best.getMaxHealth()) best = unit;
        }
        if (best != null && cast(slot, best.position())) return true;
        return enemy != null && ArenaGeometry.centerInRange(player, enemy, reach, false)
                && smiteHero(damage, MatchEconomy.smiteCharges(player), enemy.getHealth() + enemy.getAbsorptionAmount(),
                        retreating, ArenaGeometry.basicInRange(player, enemy, ArenaServer.stat(player, "attack_range")))
                && cast(slot, enemy.position());
    }

    static boolean ignite(int level, double enemyHp, double enemyHealth, boolean burning, boolean retreating) {
        return !burning && (enemyHp <= SummonerBook.ignite(level)
                || !retreating && enemyHealth < .35 && enemyHp <= 2 * SummonerBook.ignite(level));
    }

    static boolean needGhost(boolean retreating, boolean inReach, double hp, double enemyHealth) {
        return retreating || !inReach && hp > .4 && enemyHealth < .55;
    }

    /** The movement planner drops its lock while fleeing. Check visible pursuers even if
     * the current attack is aimed at an ordinary creep. */
    ServerPlayer nearbyEnemy() {
        ServerPlayer enemy = null;
        double nearest = 8 * 8;
        for (var other : room.players()) {
            if (player == other || room.side(other) == room.side(player)) continue;
            double distance = ArenaGeometry.centerDistanceSqr(player, other);
            if (distance <= nearest && visibleEnemy(other)
                    && ArenaGeometry.centerInRange(player, other, 8, false)) {
                nearest = distance;
                enemy = other;
            }
        }
        return enemy;
    }

    private LivingEntity pursuingTower() {
        for (var mob : room.units().visibleUnits(room.side(player)))
            if (MatchUnits.tower(mob) && room.units().targeting(mob, player)) return mob;
        return null;
    }

    boolean fight(List<BattleLoadout.Slot> spells, ServerPlayer enemy, LivingEntity tower, boolean retreating) {
        int slot = available(spells, "smite");
        if (slot >= 0 && smite(slot, enemy, retreating)) return true;
        if (enemy != null) {
            slot = available(spells, "ignite");
            if (slot >= 0 && ArenaGeometry.centerInRange(player, enemy, SummonerBook.range("ignite"), false)
                    && ignite(ArenaServer.level(player), enemy.getHealth() + enemy.getAbsorptionAmount(), fraction(enemy),
                    MatchEconomy.ignited(enemy), retreating) && cast(slot, enemy.position())) return true;
        }
        if (room.age() < nextDefense) return false;
        double hp = fraction(player);
        if (tower == null && retreating && enemy == null && hp < .35) tower = pursuingTower();
        boolean danger = enemy != null || tower != null || MatchEconomy.ignited(player) || player.hurtTime > 0;
        boolean saved = false;
        slot = available(spells, "heal");
        if (slot >= 0) {
            ServerPlayer weakest = null;
            double lowest = 1;
            for (var ally : room.players()) {
                if (ally == player || room.side(ally) != room.side(player) || !ally.isAlive() || ally.isSpectator()
                        || MatchParticipant.waiting(ally) || !ArenaGeometry.centerInRange(player, ally, SummonerBook.range("heal"), false)) continue;
                if (fraction(ally) < lowest) {
                    weakest = ally;
                    lowest = fraction(ally);
                }
            }
            if (Math.min(hp, lowest) < (danger || weakest != null && weakest.hurtTime > 0 ? .43 : .25))
                saved = cast(slot, weakest == null ? null : weakest.position());
        }
        if (!saved && danger && hp < .35) saved = cast(available(spells, "barrier"), null);
        if (!saved && enemy != null) {
            slot = available(spells, "exhaust");
            if (slot >= 0 && !MatchEconomy.exhausted(enemy) && fraction(enemy) > .12
                    && ArenaGeometry.centerInRange(player, enemy, SummonerBook.range("exhaust"), false)
                    && (retreating || hp < .65 || threatenedAlly(enemy))) saved = cast(slot, enemy.position());
        }
        if (!saved && retreating && hp < .33 && (enemy != null || tower != null)) {
            slot = available(spells, "blink");
            if (slot >= 0) saved = escape(slot, enemy == null ? tower : enemy);
        }
        if (!saved && enemy != null && needGhost(retreating,
                ArenaGeometry.basicInRange(player, enemy, ArenaServer.stat(player, "attack_range")), hp, fraction(enemy)))
            saved = cast(available(spells, "ghost"), null);
        if (saved) nextDefense = room.age() + 20;
        if (saved || retreating || enemy == null) return saved;
        slot = available(spells, "hexflash");
        return slot >= 0 && ambush(slot, enemy);
    }

    static boolean canAmbush(boolean concealed, double hp, double gap, int friends, int foes) {
        return concealed && hp >= .7 && gap >= 1.5 && gap <= SummonerBook.range("hexflash")
                && friends > 0 && friends >= foes;
    }

    /** Use the two-second channel from brush with backup, never as an emergency escape. */
    private boolean ambush(int slot, ServerPlayer enemy) {
        double gap = Math.sqrt(ArenaGeometry.centerDistanceSqr(player, enemy))
                - ArenaServer.stat(player, "attack_range") - ArenaRadii.hit(player) - ArenaRadii.hit(enemy);
        int friends = 0, foes = 0;
        for (var other : room.players()) {
            if (other == player || !other.isAlive() || other.isSpectator() || MatchParticipant.waiting(other)
                    || !ArenaGeometry.centerInRange(player, other, 10, false)) continue;
            if (room.side(player) == room.side(other)) friends++;
            else if (visibleEnemy(other)) foes++;
        }
        boolean brush = room.map().brush(player.position())
                && !room.map().sameBrush(player.position(), enemy.position());
        if (!canAmbush(brush, fraction(player), gap, friends, foes)) return false;
        var landing = SummonerRuntime.blinkDestination(room, player, null, enemy.position(), "hexflash");
        if (landing == null || !ArenaGeometry.edgeInRange(player, landing, enemy, ArenaServer.stat(player, "attack_range")))
            return false;
        int side = room.side(player);
        for (var tower : room.units().visibleUnits(side)) {
            if (room.units().side(tower) != side && MatchUnits.tower(tower)
                    && tower.position().distanceTo(landing) <= MatchUnits.towerReach(tower, player)) return false;
        }
        return cast(slot, enemy.position());
    }

    private boolean threatenedAlly(ServerPlayer enemy) {
        for (var ally : room.players()) {
            if (ally != player && room.side(ally) == room.side(player) && ally.isAlive()
                    && !ally.isSpectator() && !MatchParticipant.waiting(ally) && fraction(ally) < .65
                    && ArenaGeometry.centerInRange(enemy, ally, 8.5, false)) return true;
        }
        return false;
    }

    static boolean usefulBlink(double distance, double separationGain) {
        return distance >= SummonerBook.range("blink") * .7 && separationGain >= 2;
    }

    /** Validate the exit corridor after the landing. The intervening wall may be blinked through. */
    private boolean escape(int slot, LivingEntity enemy) {
        Vec3 from = player.position();
        Vec3 home = room.map().fountain(room.side(player));
        Vec3 direction = home.subtract(from).multiply(1, 0, 1).normalize();
        Vec3 end = room.economy().blinkDestination(player, direction);
        if (end == null || !usefulBlink(end.subtract(from).horizontalDistance(),
                end.distanceTo(enemy.position()) - from.distanceTo(enemy.position()))) return false;
        Vec3 exit = end.add(direction.scale(2));
        if (!room.map().inside(exit) || room.map().wall(end) || room.map().wall(exit)) return false;
        var corridor = player.getBoundingBox().move(end.subtract(from)).expandTowards(exit.subtract(end));
        return room.level().noCollision(player, corridor)
                && cast(slot, from.add(direction.scale(SummonerBook.range("blink"))));
    }
}
