package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.MatchBuilds;
import dev.mobarena.fullmod.match.MatchItems;
import java.util.ArrayList;
import java.util.Collections;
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
    private final String hero, lane;
    private final boolean scout;
    private final MatchBotSummoners spells;
    private final int interval;
    private int nextDecision, nextVision, nextShop, nextBudget, lastVisit;
    private boolean wantsShop;

    MatchBotLoadout(MatchRoom room, ServerPlayer player, String hero, String lane, String difficulty) {
        this.room = room;
        this.player = player;
        this.hero = hero;
        // The bridge has no role-specific shop quests, even for heroes normally played as supports.
        this.lane = room.map().singleLane() ? "mid" : lane;
        this.spells = new MatchBotSummoners(room, player, this.lane);
        this.scout = "support".equals(this.lane) || "jungle".equals(this.lane);
        this.interval = switch (difficulty) {
            case "easy" -> 15;
            case "hard" -> 4;
            default -> 8;
        };
    }

    /** The six core cards before any in-match quest unlocks. */
    static List<String> build(String hero, String lane) {
        return MatchBuilds.recommend(hero, lane, Collections.nCopies(MatchItems.SLOTS, ""), 0, 0)
                .core().stream().map(MatchItems.Item::id).toList();
    }

    boolean wantsShop() { return wantsShop; }

    void tick(int now, LivingEntity target, boolean retreating) {
        if (now < nextDecision) return;
        nextDecision = now + interval;
        if (!room.active() || room.side(player) < 0 || !player.isAlive() || player.isSpectator()
                || MatchParticipant.waiting(player) || player.level() != room.level()) return;
        var combat = ArenaServer.combat(player);
        if (combat == null || busy(combat)) return;
        if (room.economy().atShop(player)) {
            lastVisit = now;
            wantsShop = false;
            if (now >= nextShop) {
                nextShop = now + SECOND;
                shop();
                spells.returnFromShop(now);
            }
            return;
        }

        var loadout = BattleLoadout.snapshot(player);
        if (!loadout.goldAvailable()) return;
        if (now >= nextBudget) {
            nextBudget = now + SECOND;
            wantsShop = false;
            if (now - lastVisit > 45 * SECOND && (loadout.gold() >= 450 || "support".equals(lane))) {
                var purchase = nextOrder(bag(loadout));
                wantsShop = purchase != null && (purchase.action().equals("sell")
                        || !MatchItems.find(purchase.value()).parts().isEmpty() || loadout.gold() >= 900 + interval * 30);
            }
        }
        if (cleanse(loadout) || spells.cleanse(loadout.summoners())) {
            combat.stop();
            return;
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
        long now = ArenaServer.now(combat.owner);
        var skills = combat.skills();
        if (combat.windingBasic() || MatchBotCombat.channeling(combat.owner)
                || ServerMotion.active(combat.owner) || skills.castBlocksBasic(now) || skills.hasJumpChainWaiting()
                || combat.pillager() != null && combat.pillager().salvo()) return true;
        for (int i = 0; i < 4; i++) if (skills.hasQueuedCharge(i)) return true;
        return skills.progressSnapshot(now) != null;
    }

    record Bag(List<String> equipment, int gold, String boots, boolean bootSlot, boolean petDone) {
        List<String> inventory() {
            if (!bootSlot) return equipment;
            var all = new ArrayList<>(equipment);
            all.add(boots);
            return all;
        }
    }

    record Order(String action, String value) {}

    private Bag bag(BattleLoadout.Snapshot state) {
        return new Bag(state.equipment().stream().map(BattleLoadout.Slot::id).toList(), (int)state.gold(),
                MatchEconomy.boots(player), MatchEconomy.bootSlot(player), MatchEconomy.petDone(player));
    }

    private void shop() {
        var state = BattleLoadout.snapshot(player);
        if (!state.goldAvailable()) return;
        var before = bag(state);
        // A quest evolution costs nothing and selling the starter increases gold. Compare slots too.
        for (int i = 0; i < MatchItems.TOTAL_SLOTS + 3; i++) {
            Order order = nextOrder(before);
            if (order == null) break;
            room.economy().action(player, order.action(), order.value());
            var after = bag(BattleLoadout.snapshot(player));
            if (after.equals(before)) break;
            before = after;
        }
        if (scout && MatchEconomy.wards(player) == 0 && before.gold() >= MatchItems.find(MatchItems.CONTROL_WARD).price())
            room.economy().action(player, "buy", MatchItems.CONTROL_WARD);
    }

    private Order nextOrder(Bag bag) {
        if (bag.equipment().contains("biscuit") && !bag.equipment().contains(""))
            return new Order("sell", Integer.toString(bag.equipment().indexOf("biscuit")));
        Gear gear = SeasonGear.get(player);
        if (gear != null && gear.effect(InspirationRunes.class).bootsLocked(gear))
            bag = reserveBoots(bag, build(hero, lane).get(1));
        return order(hero, lane, bag);
    }

    /** Reserve a slot in the planner only, so the bot saves room for Magical Footwear and buys
     * other components instead of waiting at the shop for a forbidden boot purchase. */
    static Bag reserveBoots(Bag bag, String shoes) {
        if (bag.equipment().stream().allMatch(String::isEmpty)) return bag;
        if (bag.bootSlot()) return new Bag(bag.equipment(), bag.gold(), shoes, true, bag.petDone());
        int slot = bag.equipment().lastIndexOf("");
        if (slot < 0) return bag;
        var copy = new ArrayList<>(bag.equipment());
        copy.set(slot, shoes);
        return new Bag(copy, bag.gold(), "", false, bag.petDone());
    }

    static Order order(String hero, String lane, Bag bag) {
        var advice = MatchBuilds.recommend(hero, lane, bag.equipment(), bag.gold(), 0,
                bag.boots(), bag.bootSlot(), bag.petDone());
        if (advice.target() != null) {
            var pick = advice.selection();
            return MatchItems.cost(pick, bag.inventory()) <= bag.gold() ? new Order("buy", pick.id()) : null;
        }
        // The sixth completed purchase can replace a starter, but do not sell just to buy a part.
        if (bag.equipment().contains("")) return null;
        for (int i = 0; i < MatchItems.SLOTS; i++) {
            var starter = MatchItems.find(bag.equipment().get(i));
            if (starter == null || !"出门".equals(starter.category())) continue;
            var free = new ArrayList<>(bag.equipment());
            free.set(i, "");
            int balance = bag.gold() + MatchItems.sellPrice(starter);
            var next = MatchBuilds.recommend(hero, lane, free, balance, 0, bag.boots(), bag.bootSlot(), bag.petDone());
            if (next.target() != null && !next.target().parts().isEmpty() && MatchItems.cost(next.target(), free) <= balance)
                return new Order("sell", Integer.toString(i));
        }
        return null;
    }

    private static boolean ready(BattleLoadout.Slot slot) {
        return slot.enabled() && slot.totalCooldownTicks() > 0 && slot.cooldownTicks() == 0;
    }

    private static final List<String> DISABLES = List.of("stun", "root", "fear", "sleep", "charm", "taunt",
            "silence", "disarm", "blind", "tether", "grab");

    static boolean disabled(LivingEntity unit) {
        return DISABLES.stream().anyMatch(key -> ArenaStatuses.has(unit, key));
    }

    private boolean cleanse(BattleLoadout.Snapshot state) {
        for (int slot = 0; slot < state.equipment().size(); slot++) {
            var item = state.equipment().get(slot);
            if (!item.id().equals("scimitar") || !ready(item)) continue;
            return !ArenaStatuses.has(player, "airborne") && (disabled(player) || ArenaStatuses.has(player, "suppression"))
                    && BattleLoadout.useEquipment(player, slot);
        }
        return false;
    }

    private static double health(LivingEntity actor) {
        return actor.getHealth() / Math.max(1, actor.getMaxHealth());
    }

    enum Focus { NONE, HERO, TOWER, MONSTER, MINION }

    /** Only visible targets within eight blocks enter the decision. No ally means +infinity. */
    record Fight(Focus focus, double distance, boolean basicRange, boolean retreating,
                 double hp, double allyHealth, boolean allyDisabled) {
        boolean use(String id) {
            boolean hero = focus == Focus.HERO;
            boolean threat = hero || focus == Focus.MONSTER || focus == Focus.TOWER;
            boolean hostile = focus != Focus.NONE && focus != Focus.TOWER;
            boolean buddy = Double.isFinite(allyHealth);
            double lowest = Math.min(hp, allyHealth);
            return switch (id) {
                case "biscuit" -> hp < .62;
                case "potion", "refillable" -> hp < .68;
                case "mikael" -> allyDisabled;
                case "vow" -> buddy;
                case "redemption" -> lowest < .54;
                case "locket" -> threat && lowest < .66;
                case "shurelya" -> hero && (retreating || buddy);
                case "zhonya" -> threat && hp < .25;
                case "youmuu" -> hero && (retreating || !basicRange);
                case "randuin" -> hero && distance <= 5;
                case "ravenous", "profane" -> hostile && !retreating && distance <= 3.5;
                case "titanic" -> hostile && !retreating && basicRange;
                case "stride" -> hero && distance <= 4.5;
                case "rocketbelt" -> hero && !retreating && distance > 3;
                default -> false;
            };
        }
    }

    private boolean activate(BattleLoadout.Snapshot state, LivingEntity target, boolean retreating) {
        double hp = health(player);
        ServerPlayer enemy = target instanceof ServerPlayer p && ArenaGeometry.centerInRange(player, p, 8, false)
                ? p : spells.nearbyEnemy();
        var tower = MatchUnits.tower(target) && room.units().targeting(target, player) ? target : null;
        if (spells.fight(state.summoners(), enemy, tower, retreating)) return true;
        if (retreating && target == null) target = enemy;
        boolean close = ArenaGeometry.centerInRange(player, target, 8, false);
        boolean neutral = target != null && room.units().jungle(target);
        double allyHealth = Double.POSITIVE_INFINITY;
        boolean allyDisabled = false;
        boolean canCleanse = false, activeReady = false;
        for (var item : state.equipment()) if (ready(item) && !"scimitar".equals(item.id())) {
            activeReady = true;
            if ("mikael".equals(item.id())) canCleanse = true;
        }
        if (!activeReady) return false;
        for (var ally : room.players()) {
            if (player == ally || room.side(ally) != room.side(player) || !ally.isAlive() || ally.isSpectator()
                    || MatchParticipant.waiting(ally) || !ArenaGeometry.centerInRange(player, ally, 7, false)) continue;
            allyHealth = Math.min(allyHealth, health(ally));
            if (canCleanse && !ArenaStatuses.has(ally, "airborne") && !ArenaStatuses.has(ally, "suppression"))
                allyDisabled |= disabled(ally);
        }
        var focus = !close ? Focus.NONE : target instanceof ServerPlayer ? Focus.HERO : neutral ? Focus.MONSTER
                : MatchUnits.building(target) ? Focus.TOWER : Focus.MINION;
        var fight = new Fight(focus, close ? Math.sqrt(ArenaGeometry.centerDistanceSqr(player, target)) : Double.POSITIVE_INFINITY,
                close && ArenaGeometry.basicInRange(player, target, ArenaServer.stat(player, "attack_range")),
                retreating, hp, allyHealth, allyDisabled);
        for (int slot = 0; slot < state.equipment().size(); slot++) {
            var item = state.equipment().get(slot);
            if (!ready(item) || !fight.use(item.id())) continue;
            if (item.id().equals("rocketbelt") && (!ArenaStatuses.canDash(player)
                    || player.getLookAngle().dot(target.position().subtract(player.position()).normalize()) <= .8
                    || !ArenaFields.sight(player, player.getEyePosition(), ArenaGeometry.actorCenter(player, target)))) continue;
            Vec3 aim = item.id().equals("rocketbelt") ? target.position() : null;
            if (BattleLoadout.useEquipment(player, slot, aim)) return true;
        }
        return false;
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
        if (point == null) {
            if (room.map().singleLane()) return false;
            point = MatchJungle.riverWard(room.map(), room.side(player), from);
            if (point == null || covered(point)) return false;
        }
        if (room.map().wall(point)) return false;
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
