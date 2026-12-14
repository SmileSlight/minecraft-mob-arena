package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.HeroRoles;
import dev.mobarena.fullmod.match.MatchItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Per-seat decisions in room ticks. All purchases, casts and ward placements go through player rules. */
final class MatchBotLoadout {
    private static final int SECOND = 20;
    private final MatchRoom room;
    private final ServerPlayer player;
    private final List<String> build;
    private final boolean scout;
    private final int interval;
    private int nextDecision, nextVision, nextShop, lastVisit;
    private boolean wantsShop;

    MatchBotLoadout(MatchRoom room, ServerPlayer player, String hero, String lane, String difficulty) {
        this.room = room;
        this.player = player;
        this.build = build(hero, lane);
        this.scout = "support".equals(lane) || "jungle".equals(lane);
        this.interval = switch (difficulty) {
            case "easy" -> 15;
            case "hard" -> 4;
            default -> 8;
        };
    }

    private static List<String> build(String hero, String lane) {
        String role = HeroRoles.profession(hero);
        if (HeroRoles.role(hero).endsWith("软辅"))
            return List.of("bloom", "tide", "shell", "waystone", "river", "bastion");
        if ("support".equals(lane) && ("辅助".equals(role) || "坦克".equals(role) || "战士".equals(role)))
            return List.of("waystone", "march", "bastion", "bloom", "scale", "oak");
        return switch (role) {
            case "射手" -> "pillager".equals(hero)
                    ? List.of("night", "gale", "falcon", "sunwing", "harvest", "rally")
                    : List.of("sunwing", "runner", "falcon", "harvest", "crosswind", "night");
            case "法师", "辅助" -> switch (hero) {
                case "blaze", "wither", "silverfish" -> List.of("prism", "tide", "rime", "ink", "bastion", "root");
                default -> List.of("river", "tide", "prism", "rime", "ink", "bastion");
            };
            case "刺客" -> "cave_spider".equals(hero)
                    ? List.of("rime", "tide", "prism", "ink", "bastion", "rally")
                    : List.of("night", "gale", "rally", "harvest", "sunwing", "bastion");
            case "坦克" -> switch (hero) {
                case "creeper", "charged_creeper", "slime", "magma_cube", "warden" ->
                        List.of("bastion", "march", "rime", "root", "scale", "oak");
                default -> List.of("bastion", "march", "rally", "oak", "scale", "root");
            };
            default -> List.of("rally", "march", "harvest", "bastion", "night", "scale");
        };
    }

    boolean wantsShop() { return wantsShop; }

    void tick(int now, LivingEntity target, boolean retreating) {
        if (now < nextDecision) return;
        nextDecision = now + interval;
        wantsShop = false;
        if (!room.active() || room.side(player) < 0 || !player.isAlive() || player.isSpectator()
                || MatchParticipant.waiting(player) || player.level() != room.level()) return;
        var combat = ArenaServer.combat(player);
        if (combat == null || busy(combat)) return;
        if (room.economy().atShop(player)) {
            lastVisit = now;
            if (now >= nextShop) {
                nextShop = now + SECOND;
                shop();
            }
            return;
        }

        var loadout = BattleLoadout.snapshot(player);
        if (!loadout.goldAvailable()) return;
        if (now - lastVisit > 45 * SECOND && loadout.gold() >= 450) {
            var purchase = purchase(loadout);
            wantsShop = purchase != null && (!MatchItems.find(purchase).parts().isEmpty()
                    || loadout.gold() >= 900 + interval * 30);
        }
        if (!ArenaStatuses.canCast(player)) return;
        if (target != null && (!ArenaCombat.target(player, target) || !CombatVision.entity(player, target)
                || MatchVision.isWard(target))) target = null;
        if (activate(loadout, target, retreating)) {
            combat.stop();
            return;
        }
        if (now >= nextVision && !retreating && !(target instanceof ServerPlayer)) {
            nextVision = now + SECOND;
            if (ward()) nextVision = now + (scout ? 30 : 45) * SECOND;
        }
    }

    private static boolean busy(ArenaCombat combat) {
        long now = ArenaServer.now();
        var skills = combat.skills();
        if (combat.windingBasic() || ServerMotion.active(combat.owner) || skills.castBlocksBasic(now) || skills.hasJumpChainWaiting()
                || combat.pillager() != null && combat.pillager().salvo()) return true;
        for (int i = 0; i < 4; i++) if (skills.hasQueuedCharge(i)) return true;
        return skills.progressSnapshot(now) != null;
    }

    private void shop() {
        var state = BattleLoadout.snapshot(player);
        if (!state.goldAvailable()) return;
        for (int i = 0; i <= MatchItems.SLOTS; i++) {
            String item = purchase(state);
            if (item == null) break;
            room.economy().action(player, "buy", item);
            var after = BattleLoadout.snapshot(player);
            if (after.gold() >= state.gold()) break;
            state = after;
        }
        if (scout && MatchEconomy.wards(player) == 0 && state.gold() >= MatchItems.find(MatchItems.CONTROL_WARD).price())
            room.economy().action(player, "buy", MatchItems.CONTROL_WARD);
    }

    /** Work on one recipe at a time. Reserve a slot for boots, then merge even when all slots are full. */
    private String purchase(BattleLoadout.Snapshot state) {
        List<String> owned = state.equipment().stream().map(BattleLoadout.Slot::id).toList();
        for (String id : build) {
            if (owned.contains(id)) continue;
            var item = MatchItems.find(id);
            var recipe = MatchItems.recipe(item, owned);
            boolean space = owned.contains("");
            if (state.gold() >= recipe.cost() && (space || !recipe.consumed().isEmpty())) return id;
            if (!space) return null;
            if (id.equals(build.getFirst()) && !recipe.consumed().isEmpty() && !owned.contains("boots")
                    && !owned.contains(build.get(1)) && state.gold() >= MatchItems.find("boots").price()) return "boots";
            var missing = new ArrayList<>(item.parts());
            for (int slot : recipe.consumed()) missing.remove(owned.get(slot));
            for (var part : missing) if (state.gold() >= MatchItems.find(part).price()) return part;
            return null;
        }
        return null;
    }

    private static boolean ready(BattleLoadout.Slot slot) {
        return slot.enabled() && slot.totalCooldownTicks() > 0 && slot.cooldownTicks() == 0;
    }

    private static double health(LivingEntity actor) {
        return actor.getHealth() / Math.max(1, actor.getMaxHealth());
    }

    private boolean activate(BattleLoadout.Snapshot state, LivingEntity target, boolean retreating) {
        double hp = health(player);
        // The movement planner drops its offensive lock while fleeing. Only react to visible pursuers.
        if (retreating && target == null) {
            double nearest = 8 * 8;
            for (var other : room.players()) {
                if (room.side(other) == room.side(player) || !CombatVision.entity(player, other)
                        || !ArenaCombat.target(player, other) || !ArenaGeometry.centerInRange(player, other, 8, false)) continue;
                double distance = ArenaGeometry.centerDistanceSqr(player, other);
                if (distance <= nearest) {
                    nearest = distance;
                    target = other;
                }
            }
        }
        boolean close = ArenaGeometry.centerInRange(player, target, 8, false);
        boolean neutral = target != null && room.units().jungle(target);
        var second = state.summoners().get(1);
        if (ready(second) && "smite".equals(second.id()) && neutral && ArenaGeometry.centerInRange(player, target, 6, false)
                && (target.getHealth() <= 450 + 25 * ArenaServer.level(player) || hp < .23)
                && BattleLoadout.useSummoner(player, 1, yaw(target.position().subtract(player.position())), 0)) return true;

        double allyHealth = 1;
        for (var ally : room.players()) {
            if (player == ally || room.side(ally) != room.side(player) || !ally.isAlive() || ally.isSpectator()
                    || MatchParticipant.waiting(ally) || !ArenaGeometry.centerInRange(player, ally, 7, false)) continue;
            allyHealth = Math.min(allyHealth, health(ally));
        }
        double lowest = Math.min(hp, allyHealth);
        if (ready(second) && "heal".equals(second.id()) && lowest < (close ? .43 : .28)
                && BattleLoadout.useSummoner(player, 1)) return true;
        if (close && retreating && hp < .33 && (target instanceof ServerPlayer || MatchUnits.building(target))
                && ready(state.summoners().getFirst()) && escape(target)) return true;
        for (int slot = 0; slot < state.equipment().size(); slot++) {
            var item = state.equipment().get(slot);
            if (!ready(item)) continue;
            boolean use = switch (item.id()) {
                case "bloom" -> lowest < .52;
                case "waystone" -> close && (retreating || allyHealth < .7 || target instanceof ServerPlayer);
                case "gale" -> close && (retreating || ArenaStatuses.has(player, "slow"));
                case "rally" -> close && !retreating && (target instanceof ServerPlayer || neutral || MatchUnits.building(target));
                case "bastion" -> close && hp < .56;
                case "rime" -> (target instanceof ServerPlayer || neutral) && ArenaGeometry.centerInRange(player, target, 5, false)
                        && ArenaFields.sight(player, player.getEyePosition(), ArenaGeometry.actorCenter(player, target));
                default -> false;
            };
            if (use && BattleLoadout.useEquipment(player, slot)) return true;
        }
        return false;
    }

    private static float yaw(Vec3 delta) { return (float) Math.toDegrees(Math.atan2(-delta.x, delta.z)); }

    /** Escape only toward home, with a walkable corridor extending two blocks past the real landing. */
    private boolean escape(LivingEntity enemy) {
        Vec3 from = player.position();
        Vec3 home = room.map().fountain(room.side(player));
        float heading = yaw(home.subtract(from));
        Vec3 direction = ArenaGeometry.basicHeading(player, Vec3.directionFromRotation(0, heading));
        Vec3 end = room.economy().blinkDestination(player, direction);
        if (end == null || from.distanceToSqr(end) < 16 || Math.abs(end.y - room.map().groundY()) > .1
                || end.distanceTo(enemy.position()) < from.distanceTo(enemy.position()) + 2) return false;
        Vec3 exit = end.add(direction.scale(2));
        if (!room.map().inside(exit) || room.map().wall(end) || room.map().wall(exit)) return false;
        var corridor = player.getBoundingBox().expandTowards(exit.subtract(from));
        if (!room.level().noCollision(player, corridor)) return false;
        return BattleLoadout.useSummoner(player, 0, heading, 0);
    }

    private boolean ward() {
        int charges = room.vision().wardCharges(player);
        int controls = MatchEconomy.wards(player);
        if (charges <= 0 && controls <= 0) return false;
        Vec3 from = player.position();
        Vec3 home = room.map().fountain(room.side(player));
        if (home.distanceToSqr(from) < 48 * 48) return false;
        Vec3 point = null;
        double best = Double.POSITIVE_INFINITY;
        for (var brush : room.map().brushes()) {
            Vec3 delta = brush.center().subtract(from).multiply(1, 0, 1);
            double distance = delta.horizontalDistance();
            if (distance > best || distance > 8.8 + Math.max(brush.radiusX(), brush.radiusZ())) continue;
            Vec3 candidate = distance <= 8.8 ? brush.center() : from.add(delta.normalize().scale(8.8));
            if (!room.map().sameBrush(brush.center(), candidate) || covered(candidate)) continue;
            best = distance;
            point = candidate;
        }
        // The middle lane crosses the open river farther from brush than the placement radius.
        Vec3 river = room.map().at(0, 0);
        if (point == null && from.distanceToSqr(river) <= 10 * 10) {
            double side = room.side(player) == 0 ? 1 : -1;
            point = from.add(river.add(12 * side, 0, 12 * side).subtract(from).normalize().scale(8));
            if (covered(point)) return false;
        }
        if (point == null || room.map().wall(point)) return false;
        boolean control = controls > 0 && (charges == 0 || room.map().brush(point));
        room.vision().place(player, point, control);
        return control ? MatchEconomy.wards(player) < controls : room.vision().wardCharges(player) < charges;
    }

    private boolean covered(Vec3 point) {
        return !room.level().getEntitiesOfClass(LivingEntity.class, new AABB(point, point).inflate(12),
                entity -> MatchVision.isWard(entity) && player.isAlliedTo(entity)
                        && (room.map().sameBrush(point, entity.position()) || entity.distanceToSqr(point) < 9 * 9)).isEmpty();
    }
}
