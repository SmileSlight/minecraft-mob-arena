package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mobarena.combat.api.stat.SourceKey;
import dev.mobarena.combat.api.stat.StatBlock;
import dev.mobarena.combat.api.stat.StatKey;
import dev.mobarena.combat.api.stat.StatModifier;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.match.MatchItems;
import dev.mobarena.fullmod.match.MatchItems.Item;
import dev.mobarena.fullmod.movement.ArenaLanding;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** All balances, loadouts and per-item cooldowns belong to one round on the server thread. */
final class MatchEconomy {
    private static final int INITIAL_GOLD = 500;
    private static final int SHOP_RANGE = 8;
    private static final SourceKey MATCH_STATS = new SourceKey("match/economy");

    private record Blessing(String name, String description, Map<String, Double> stats) {}
    private static final Map<String, Blessing> BLESSINGS = Map.of(
            "red", new Blessing("赤焰之力", "攻击力 +16，每秒额外回复 4 生命。",
                    Map.of("attack_damage", 16d, "health_regen", 4d)),
            "blue", new Blessing("澄泉之力", "技能急速 +18，每秒回复最大法力或能量的 3%。",
                    Map.of("ability_haste", 18d)),
            "dragon", new Blessing("龙息余烬", "攻击力 +12，法术强度 +18。",
                    Map.of("attack_damage", 12d, "ability_power", 18d)),
            "ancient", new Blessing("远古龙威", "攻击力 +28，法强 +42，护甲和魔抗各 +20。",
                    Map.of("attack_damage", 28d, "ability_power", 42d, "armor", 20d, "magic_resist", 20d)));

    private final class Account {
        final List<String> equipment = new ArrayList<>(Collections.nCopies(MatchItems.SLOTS, ""));
        final Map<String, Long> cooldowns = new HashMap<>();
        final Map<String, Long> blessings = new LinkedHashMap<>();
        int gold = INITIAL_GOLD;
        int wards;
        String note = "";
        long noteUntil;

        void notice(String text) {
            note = text;
            noteUntil = combatTime() + EngineClock.secondsToTicks(3);
        }
    }

    private final MatchRoom room;
    private final Map<UUID, Account> accounts = new HashMap<>();

    MatchEconomy(MatchRoom room) {
        this.room = room;
    }

    private long combatTime() { return room.localTime(ArenaServer.now()); }

    void start() {
        accounts.clear();
        for (var player : room.players()) accounts.put(player.getUUID(), new Account());
    }

    void remove(ServerPlayer player) {
        if (accounts.remove(player.getUUID()) != null) refresh(player);
    }

    void expire(UUID player) {
        accounts.remove(player);
    }

    void close() {
        accounts.clear();
        for (var player : room.players()) refresh(player);
    }

    private static MatchEconomy current(ServerPlayer player) {
        if (!MatchParticipant.saved(player)) return null;
        var room = MatchRooms.room(player);
        return room != null && room.active() && player.level() == room.level() ? room.economy() : null;
    }

    private static Account account(ServerPlayer player) {
        var economy = current(player);
        return economy == null ? null : economy.accounts.get(player.getUUID());
    }

    static int wards(ServerPlayer player) {
        Account data = account(player);
        return data == null ? 0 : data.wards;
    }

    static boolean consumeWard(ServerPlayer player) {
        Account data = account(player);
        if (data == null || data.wards <= 0 || MatchRooms.paused(player)) return false;
        data.wards--;
        return true;
    }

    static int credit(int balance, int requested) {
        return Math.clamp(requested, 0, Math.max(0, 1_000_000 - balance));
    }

    int reward(ServerPlayer player, int gold) {
        Account data = accounts.get(player.getUUID());
        if (data == null) return 0;
        int paid = credit(data.gold, gold);
        data.gold += paid;
        return paid;
    }

    void grant(ServerPlayer player, String buff, long expiryTick) {
        Account data = accounts.get(player.getUUID());
        if (current(player) != this || data == null || !BLESSINGS.containsKey(buff) || expiryTick <= combatTime()) return;
        data.blessings.merge(buff, expiryTick, Math::max);
        refresh(player);
    }

    /** The room clock runs at 20 Hz. Buff expiry and loadout cooldowns use the engine clock. */
    void tick() {
        if (!room.active() || room.paused()) return;
        long now = combatTime();
        for (ServerPlayer player : room.players()) {
            Account data = accounts.get(player.getUUID());
            if (data == null) continue;
            boolean lost = data.blessings.entrySet().removeIf(entry -> entry.getValue() <= now);
            boolean down = !player.isAlive() || MatchParticipant.waiting(player);
            if (down) {
                lost |= data.blessings.keySet().removeIf(id -> !id.equals("dragon"));
            }
            if (lost) refresh(player);
            if (room.age() % 20 != 0) continue;
            if (room.age() >= 45 * 20) {
                int income = "support".equals(room.lane(player)) ? 3 : 2;
                reward(player, income);
            }
            if (!down && data.blessings.containsKey("blue")) {
                var combat = ArenaServer.combat(player);
                if (combat == null) continue;
                String type = ArenaJson.str(ArenaJson.obj(combat.hero, "resource"), "type", "");
                if ("mana".equals(type) || "energy".equals(type)) combat.resource(combat.maximumResource() * .03);
            }
        }
    }

    /** Reapplied after level-up, respawn and catalog rebuild, before native max HP and movement are read. */
    static void applyStats(ServerPlayer player, StatBlock stats) {
        MatchRunes.applyStats(player, stats);
        stats.clearSourcePrefix(MATCH_STATS);
        Account data = account(player);
        if (data == null) return;
        for (int i = 0; i < data.equipment.size(); i++) {
            var item = MatchItems.find(data.equipment.get(i));
            if (item != null) modifiers(stats, "slot/" + i, item.stats());
        }
        if (data.blessings.isEmpty()) return;
        long now = ArenaServer.now(player);
        for (var blessing : data.blessings.entrySet()) {
            if (blessing.getValue() > now) {
                modifiers(stats, "buff/" + blessing.getKey(), BLESSINGS.get(blessing.getKey()).stats());
            }
        }
    }

    private static void modifiers(StatBlock stats, String suffix, Map<String, Double> bonuses) {
        var source = new SourceKey(MATCH_STATS.value() + "/" + suffix);
        bonuses.forEach((name, value) -> {
            var operation = "attack_speed".equals(name) || "move_speed".equals(name)
                    ? StatModifier.Operation.ADD_PERCENT : StatModifier.Operation.FLAT;
            stats.put(new StatModifier(source, new StatKey(name), operation, value));
        });
    }

    static void refresh(ServerPlayer player) {
        if (!MatchParticipant.saved(player)) return;
        var combat = ArenaServer.combat(player);
        if (combat == null) return;
        applyStats(player, combat.statBlock());
        combat.resource(0);
        if (player.isAlive()) ArenaServer.attributes(player, false);
    }

    boolean atShop(ServerPlayer player) {
        int side = room.side(player);
        if (side < 0 || side > 1 || !room.active() || room.paused() || player.level() != room.level()) return false;
        // A downed participant is a temporary spectator. Their new stats are applied by revive().
        return MatchParticipant.waiting(player) || player.isAlive() && !player.isSpectator()
                && player.position().distanceToSqr(room.map().fountain(side)) <= SHOP_RANGE * SHOP_RANGE;
    }

    void write(ServerPlayer player, JsonObject root) {
        Account data = accounts.get(player.getUUID());
        if (data == null) return;
        root.addProperty("gold", data.gold);
        root.addProperty("cursorAim", true);
        root.addProperty("atShop", atShop(player));
        var equipment = new JsonArray();
        for (String item : data.equipment) equipment.add(item);
        root.add("equipment", equipment);
        long now = combatTime();
        root.addProperty("shopNote", data.noteUntil > now ? data.note : "");
        var active = new JsonArray();
        data.blessings.forEach((id, expiry) -> {
            if (expiry <= now) return;
            var buff = BLESSINGS.get(id);
            var row = new JsonObject();
            row.addProperty("id", id);
            row.addProperty("name", buff.name());
            row.addProperty("description", buff.description());
            row.addProperty("seconds", (int) Math.ceil(EngineClock.ticksToSeconds(expiry - now)));
            active.add(row);
        });
        root.add("buffs", active);
    }

    void action(ServerPlayer player, String action, String value) {
        Account data = accounts.get(player.getUUID());
        if (data == null || current(player) != this || room.paused()) return;
        if (!atShop(player)) {
            data.notice("请回到己方泉水交易");
            return;
        }
        if ("buy".equals(action)) buy(player, data, value);
        if ("sell".equals(action)) sell(player, data, value);
    }

    private static void sell(ServerPlayer player, Account data, String value) {
        if (value == null || value.length() != 1) return;
        int slot = value.charAt(0) - '0';
        if (slot < 0 || slot >= MatchItems.SLOTS) return;
        Item item = MatchItems.find(data.equipment.get(slot));
        if (item == null) return;
        data.equipment.set(slot, "");
        int refund = MatchItems.sellPrice(item);
        data.gold += refund;
        data.notice("售出" + item.name() + "  +" + refund + " 金币");
        refresh(player);
    }

    private static void buy(ServerPlayer player, Account data, String value) {
        Item item = MatchItems.find(value);
        if (item == null || item.price() <= 0) return;
        var recipe = MatchItems.recipe(item, data.equipment);
        if (data.gold < recipe.cost()) {
            data.notice("还差 " + (recipe.cost() - data.gold) + " 金币");
            return;
        }
        if (MatchItems.CONTROL_WARD.equals(value)) {
            if (data.wards >= MatchItems.WARD_LIMIT) {
                data.notice("探隐守卫已达携带上限");
                return;
            }
            data.wards++;
        } else {
            // Calculate a complete replacement before mutating the live inventory.
            var next = new ArrayList<>(data.equipment);
            for (int index : recipe.consumed()) next.set(index, "");
            if ("鞋靴".equals(item.category()) && next.stream().map(MatchItems::find)
                    .anyMatch(other -> other != null && "鞋靴".equals(other.category()))) {
                data.notice("只能装备一双鞋靴");
                return;
            }
            if (!item.parts().isEmpty() && next.contains(value)) {
                data.notice("同一件成装限购一件");
                return;
            }
            int slot = recipe.consumed().isEmpty() ? next.indexOf("") : recipe.consumed().getFirst();
            if (slot < 0) {
                data.notice("装备已满，出售或合成后再购买");
                return;
            }
            next.set(slot, value);
            Collections.copy(data.equipment, next);
        }
        data.gold -= recipe.cost();
        data.notice("购入" + item.name() + "  −" + recipe.cost() + " 金币");
        if (!MatchItems.CONTROL_WARD.equals(value)) refresh(player);
    }

    /** One shared provider resolves the lobby before every read and cast. */
    static void install() {
        BattleLoadout.install(new BattleLoadout.Provider() {
            @Override public BattleLoadout.Snapshot snapshot(ServerPlayer player) {
                var economy = current(player);
                return economy == null ? null : economy.loadout(player);
            }
            @Override public boolean useEquipment(ServerPlayer player, int slot) {
                var economy = current(player);
                return economy != null && !economy.room.paused() && economy.equipment(player, slot);
            }
            @Override public boolean useSummoner(ServerPlayer player, int slot) {
                return useSummoner(player, slot, player.getYRot(), player.getXRot(), null);
            }
            @Override public boolean useSummoner(ServerPlayer player, int slot, float yaw, float pitch, Vec3 cursor) {
                var economy = current(player);
                return economy != null && !economy.room.paused() && economy.summoner(player, slot, yaw, pitch, cursor);
            }
        });
    }

    private Item secondSpell(ServerPlayer player) {
        return "jungle".equals(room.lane(player)) ? MatchItems.SMITE : MatchItems.HEAL;
    }

    private BattleLoadout.Snapshot loadout(ServerPlayer player) {
        var data = accounts.get(player.getUUID());
        if (data == null) return null;
        long now = combatTime();
        var equipment = new ArrayList<BattleLoadout.Slot>(MatchItems.SLOTS);
        for (String id : data.equipment) equipment.add(slot(data, MatchItems.find(id), now));
        var spells = List.of(slot(data, MatchItems.BLINK, now), slot(data, secondSpell(player), now));
        return new BattleLoadout.Snapshot(equipment, spells, data.gold, true, true, true);
    }

    private static BattleLoadout.Slot slot(Account data, Item item, long now) {
        if (item == null) return BattleLoadout.Slot.empty();
        int total = EngineClock.secondsToTicks(item.cooldownSeconds());
        int remaining = Math.clamp(data.cooldowns.getOrDefault(item.id(), 0L) - now, 0, total);
        return new BattleLoadout.Slot(item.id(), item.name(), true, remaining, total);
    }

    private static boolean ready(Account data, Item item, long now) {
        return data != null && item != null && item.cooldownSeconds() > 0
                && data.cooldowns.getOrDefault(item.id(), 0L) <= now;
    }

    private static void cooldown(Account data, Item item, long now) {
        // Selling and buying again must not reset an ability in the same round.
        data.cooldowns.put(item.id(), now + EngineClock.secondsToTicks(item.cooldownSeconds()));
    }

    private boolean equipment(ServerPlayer player, int index) {
        var data = accounts.get(player.getUUID());
        if (data == null || index < 0 || index >= data.equipment.size()) return false;
        var item = MatchItems.find(data.equipment.get(index));
        long now = combatTime();
        if (!ready(data, item, now)) return false;
        boolean cast = switch (item.id()) {
            case "rally" -> {
                boolean attack = buff(player, player, "attack_haste", .30, 80, now);
                boolean move = buff(player, player, "haste", .18, 80, now);
                yield attack || move;
            }
            case "gale" -> {
                boolean cleansed = ArenaStatuses.cleanse(player, "slow");
                yield buff(player, player, "haste", .35, 40, now) || cleansed;
            }
            case "bastion" -> ArenaStatuses.shield(player, player, 100 + .18 * player.getMaxHealth(), 60,
                    "timed", 0, 0, now, "", "match_bastion", "universal", "replace", false);
            case "bloom" -> {
                double amount = 100 + .25 * ArenaServer.stat(player, "ability_power");
                for (var ally : allies(player, 7)) {
                    ArenaServer.heal(player, ally, amount);
                    burst(ally, ParticleTypes.HAPPY_VILLAGER);
                }
                yield true;
            }
            case "waystone" -> {
                boolean applied = false;
                for (var ally : allies(player, 7)) {
                    applied |= buff(player, ally, "haste", .30, 60, now);
                    burst(ally, ParticleTypes.END_ROD);
                }
                yield applied;
            }
            case "rime" -> frostNova(player, now);
            default -> MatchEquipmentEffects.activate(room, player, item.id(), now);
        };
        if (cast) {
            cooldown(data, item, now);
            switch (item.id()) {
                case "gale" -> burst(player, ParticleTypes.CLOUD);
                case "rally" -> burst(player, ParticleTypes.WAX_ON);
                case "bastion" -> burst(player, ParticleTypes.ENCHANTED_HIT);
            }
        }
        return cast;
    }

    private List<ServerPlayer> allies(ServerPlayer player, int radius) {
        return room.players().stream().filter(ally -> ally.isAlive() && !ally.isSpectator()
                && room.side(ally) == room.side(player) && ArenaGeometry.centerInRange(player, ally, radius, false)).toList();
    }

    private static boolean buff(ServerPlayer player, LivingEntity target, String key, double value, int ticks, long now) {
        return ArenaStatuses.apply(player, target, key, value, ticks, 1, "", 1, false, now);
    }

    private static boolean visibleTarget(ServerPlayer player, LivingEntity target, int radius) {
        return ArenaCombat.target(player, target) && ArenaGeometry.centerInRange(player, target, radius, false)
                && CombatVision.entity(player, target)
                && ArenaFields.sight(player, player.getEyePosition(), ArenaGeometry.actorCenter(player, target));
    }

    /** Use per-viewer emission so an item proc cannot broadcast a hidden hero's coordinates. */
    private void burst(LivingEntity target, SimpleParticleType type) {
        Vec3 at = target.getBoundingBox().getCenter();
        for (ServerPlayer viewer : room.players()) {
            if (viewer.distanceToSqr(at) > 32 * 32 || viewer != target && !CombatVision.entity(viewer, target)) continue;
            room.level().sendParticles(viewer, type, false, false, at.x, at.y, at.z, 9, .32, .37, .32, .045);
        }
    }

    private boolean frostNova(ServerPlayer player, long now) {
        double amount = 85 + .25 * ArenaServer.stat(player, "ability_power");
        burst(player, ParticleTypes.SNOWFLAKE);
        for (var target : player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(5),
                entity -> visibleTarget(player, entity, 5))) {
            if (ArenaServer.damage(player, target, amount, "magic_area", false) && target.isAlive()) {
                buff(player, target, "slow", .35, 40, now);
                burst(target, ParticleTypes.SNOWFLAKE);
            }
        }
        return true;
    }

    private boolean summoner(ServerPlayer player, int index, float yaw, float pitch, Vec3 cursor) {
        if (index < 0 || index > 1 || !Float.isFinite(yaw) || !Float.isFinite(pitch)) return false;
        Account data = accounts.get(player.getUUID());
        Item item = index == 0 ? MatchItems.BLINK : secondSpell(player);
        long now = combatTime();
        if (!ready(data, item, now)) return false;
        Vec3 direction = cursor == null ? ArenaGeometry.basicHeading(player, Vec3.directionFromRotation(pitch, yaw))
                : TargetCastRules.cursorHeading(player.position(), cursor);
        if (direction == null || cursor != null && index != 0) return false;
        boolean cast = switch (item.id()) {
            case "blink" -> blink(player, direction, cursor);
            case "smite" -> smite(player, direction);
            case "heal" -> {
                heal(player, player, now);
                allies(player, 8).stream().filter(ally -> ally != player)
                        .min(Comparator.comparingDouble(ally -> ally.getHealth() / ally.getMaxHealth()))
                        .ifPresent(ally -> heal(player, ally, now));
                yield true;
            }
            default -> false;
        };
        if (cast) cooldown(data, item, now);
        return cast;
    }

    private void heal(ServerPlayer player, ServerPlayer target, long now) {
        ArenaServer.heal(player, target, 80 + 12 * ArenaServer.level(player));
        buff(player, target, "haste", .25, 40, now);
        burst(target, ParticleTypes.HEART);
    }

    /** Read-only preflight. The actual summoner cast always resolves the landing again. */
    Vec3 blinkDestination(ServerPlayer player, Vec3 direction) {
        Vec3 forward = direction.multiply(1, 0, 1).normalize();
        if (forward.lengthSqr() < .0001) return null;
        return blinkAt(player, player.position().add(forward.scale(TargetCastRules.BLINK_RANGE)));
    }

    private Vec3 blinkAt(ServerPlayer player, Vec3 cursor) {
        if (!ArenaStatuses.canDash(player) || ServerMotion.active(player)) return null;
        var point = TargetCastRules.blinkPoint(player.position(), cursor);
        return point == null ? null : ArenaLanding.resolve(player, room.map(), player.position(), point, TargetCastRules.BLINK_RANGE,
                at -> MatchUnits.towerClear(player, at));
    }

    private boolean blink(ServerPlayer player, Vec3 direction, Vec3 cursor) {
        var destination = cursor == null ? blinkDestination(player, direction) : blinkAt(player, cursor);
        if (destination == null || !ServerMotion.commitWallBlink(player, destination, ArenaServer.inputSequence(player))) return false;
        burst(player, ParticleTypes.REVERSE_PORTAL);
        return true;
    }

    private boolean smite(ServerPlayer player, Vec3 direction) {
        var from = player.position();
        var to = from.add(direction.scale(6));
        var candidates = room.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(6),
                entity -> room.units().jungle(entity) && visibleTarget(player, entity, 6));
        LivingEntity target = null;
        double first = Double.POSITIVE_INFINITY;
        for (var candidate : candidates) {
            double contact = ArenaGeometry.contactFraction(player, candidate, from, to, .3, true);
            if (contact < first) {
                target = candidate;
                first = contact;
            }
        }
        if (target == null || !ArenaServer.damage(player, target, 450 + 25 * ArenaServer.level(player),
                "true_execute", false)) return false;
        burst(target, ParticleTypes.ELECTRIC_SPARK);
        return true;
    }
}
