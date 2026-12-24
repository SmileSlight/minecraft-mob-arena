package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mobarena.combat.api.stat.SourceKey;
import dev.mobarena.combat.api.stat.StatBlock;
import dev.mobarena.combat.api.stat.StatKey;
import dev.mobarena.combat.api.stat.StatModifier;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.match.MatchItems;
import dev.mobarena.fullmod.match.MatchItems.Item;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** All balances, loadouts and per-item cooldowns belong to one round on the server thread. */
final class MatchEconomy {
    private static final int INITIAL_GOLD = 500;
    private static final int SHOP_RANGE = 8;
    private static final SourceKey MATCH_STATS = new SourceKey("match/economy");
    private static final StatKey MOVE_SPEED = new StatKey("move_speed");

    private record Blessing(String name, String description, Map<String, Double> stats) {}
    private record Grant(long start, long expiry) {}
    private static final Map<String, Blessing> BLESSINGS = Map.of(
            "red", new Blessing("赤焰之力", "攻击力 +16，每秒额外回复 4 生命。",
                    Map.of("attack_damage", 16d, "health_regen", 4d)),
            "blue", new Blessing("澄泉之力", "技能急速 +18，每秒回复最大法力或能量的 1%，每秒最多回复 2 点。",
                    Map.of("ability_haste", 18d)),
            "scuttle", new Blessing("河道加速", "河蟹视野区域内移动速度提高 30%。", Map.of("move_speed", .30)),
            "dragon1", dragon(1), "dragon2", dragon(2), "dragon3", dragon(3),
            "dragonSoul", dragon(4),
            "dragon", new Blessing("龙息余烬", "攻击力 +12，法术强度 +18。",
                    Map.of("attack_damage", 12d, "ability_power", 18d)),
            "ancient", new Blessing("远古龙威", "攻击力 +28，法强 +42，护甲和魔抗各 +20。",
                    Map.of("attack_damage", 28d, "ability_power", 42d, "armor", 20d, "magic_resist", 20d)));

    private static Blessing dragon(int count) {
        int damage = count * 4, power = count * 6, armor = count == 4 ? 15 : 0;
        return new Blessing(count == 4 ? "龙魂" : "亚龙之力 × " + count,
                "攻击力 +" + damage + "，法术强度 +" + power + (armor > 0 ? "，护甲与魔抗各 +15。" : "。"),
                Map.of("attack_damage",(double)damage,"ability_power",(double)power,
                        "armor",(double)armor,"magic_resist",(double)armor));
    }

    static double blueRecovery(double capacity) {
        return Math.clamp(capacity * .01, 0, 2);
    }

    private final class Account {
        final List<String> equipment = new ArrayList<>(Collections.nCopies(MatchItems.SLOTS, ""));
        final Map<String, Integer> castDurations = new HashMap<>();
        final Map<String, Long> cooldowns = new HashMap<>();
        final Map<String, Grant> blessings = new LinkedHashMap<>();
        final LaneQuest quest = new LaneQuest();
        final SummonerRuntime spells = new SummonerRuntime();
        final Gear gear = new Gear(room, equipment, quest);
        double burstSpeedRatio;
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
    private final int[] earned = new int[2];
    private final Map<UUID, Account> accounts = new HashMap<>();

    MatchEconomy(MatchRoom room) {
        this.room = room;
    }

    private long combatTime() { return room.localTime(ArenaServer.now()); }

    TeleportMarkers teleports() {
        var markers = new TeleportMarkers(combatTime());
        for (var account : accounts.values()) account.spells.collectTeleport(account.gear, markers);
        return markers;
    }

    void start() {
        java.util.Arrays.fill(earned,0);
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

    static Gear gear(ServerPlayer p) {
        Account data = account(p);
        return data == null ? null : data.gear.bind(p);
    }

    static boolean bootSlot(ServerPlayer p) { var data=account(p); return data!=null && data.quest.bootSlot(); }
    static String boots(ServerPlayer p) {
        var data=account(p);
        return data!=null && data.quest.bootSlot() ? data.equipment.get(MatchItems.BOOT_SLOT) : "";
    }
    static boolean petDone(ServerPlayer p) { var data=account(p); return data!=null && data.quest.petDone(); }
    static String pet(ServerPlayer p) { var data=account(p); return data==null ? "" : data.quest.pet(data.equipment); }
    static int smiteDamage(ServerPlayer p) {
        Gear g=gear(p);
        return g == null ? 600 : g.quest().smiteDamage(g);
    }
    static int camp(ServerPlayer p) {
        Gear g=gear(p);
        return g==null ? 0 : g.quest().camp(g);
    }
    static double laneFactor(ServerPlayer p,String lane) {
        Gear g=gear(p);
        return g==null ? 1 : g.quest().laneFactor(g,lane);
    }
    static int minionGold(ServerPlayer p,String lane,int baseGold) {
        Gear g=gear(p);
        return g==null ? baseGold : g.quest().minionGold(g,lane,baseGold);
    }
    int takedownBonus(ServerPlayer player,boolean assist) {
        Gear g=gear(player);
        return g==null ? 0 : g.quest().takedownBonus(g) + (!assist && g.has("collector") ? 25 : 0);
    }
    int teamGold(int side) { return side==0 || side==1 ? earned[side] : 0; }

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
        int side=room.side(player);
        if (side==0 || side==1) earned[side]=Math.clamp((long)earned[side]+paid,0,Integer.MAX_VALUE);
        return paid;
    }

    void grant(ServerPlayer player, String buff, long expiryTick) {
        Account data = accounts.get(player.getUUID());
        long now = combatTime();
        if (current(player) != this || data == null || !BLESSINGS.containsKey(buff) || expiryTick <= now) return;
        if (buff.startsWith("dragon")) data.blessings.keySet().removeIf(id -> id.startsWith("dragon") && !id.equals(buff));
        Grant previous = data.blessings.get(buff);
        if (previous != null && previous.expiry >= expiryTick) return;
        data.blessings.put(buff, new Grant(now, expiryTick));
        if (previous != null && previous.expiry > now) return;
        refresh(player);
    }

    /** The room clock runs at 20 Hz. Buff expiry and loadout cooldowns use the engine clock. */
    void tick() {
        if (!room.active() || room.paused()) return;
        long now = combatTime();
        for (ServerPlayer player : room.players()) {
            Account data = accounts.get(player.getUUID());
            if (data == null) continue;
            boolean lost = data.blessings.entrySet().removeIf(entry -> entry.getValue().expiry <= now);
            boolean down = !player.isAlive() || MatchParticipant.waiting(player);
            if (down) {
                lost |= data.blessings.keySet().removeIf(id -> !id.startsWith("dragon"));
            }
            if (lost) refresh(player);
            data.gear.bind(player).tick(down);
            data.spells.tick(data.gear, down);
            if (room.age() % 20 != 0) continue;
            if (room.age() >= 45 * 20) {
                // Salary from the support quest is earned by landing attacks, not by choosing a role.
                reward(player, 2);
            }
            if (!down && data.blessings.containsKey("blue")) {
                var combat = ArenaServer.combat(player);
                if (combat == null) continue;
                String type = ArenaJson.str(ArenaJson.obj(combat.hero, "resource"), "type", "");
                if ("mana".equals(type) || "energy".equals(type)) combat.resource(blueRecovery(combat.maximumResource()));
            }
        }
    }

    /** Reapplied after level-up, respawn and catalog rebuild, before native max HP and movement are read. */
    static void applyStats(ServerPlayer player, StatBlock stats) {
        stats.clearSourcePrefix(new SourceKey("match/runes"));
        stats.clearSourcePrefix(MATCH_STATS);
        Account data = account(player);
        if (data == null) return;
        modifiers(stats, "items", data.gear.bind(player).modifiers());
        // Snapshot the same bonuses and clock used by this stat rebuild. The
        // native attribute split must not re-evaluate timers or spell ranks.
        data.burstSpeedRatio = data.gear.burstSpeedRatio();
        ResolveRunes.percent(data.gear, stats);
        if (data.blessings.isEmpty()) return;
        long now = ArenaServer.now(player);
        for (var blessing : data.blessings.entrySet()) {
            if (blessing.getValue().expiry > now)
                data.burstSpeedRatio += applyBlessing(stats, blessing.getKey(), data.gear.runes.has("celerity"));
        }
    }

    /** Return the temporary speed share of the exact buff applied to the engine. */
    static double applyBlessing(StatBlock stats, String key, boolean celerity) {
        var bonus = BLESSINGS.get(key).stats();
        if ("scuttle".equals(key) && celerity)
            bonus = Map.of("move_speed", SorceryRunes.amplifiedSpeed(bonus.get("move_speed")));
        modifiers(stats, "buff/" + key, bonus);
        return "scuttle".equals(key) ? bonus.get("move_speed") : 0;
    }

    /** Absolute attribute contributions. The base already includes hero level growth. */
    record MovementSpeed(double base, double equipment, double burst) {
        static MovementSpeed split(StatBlock stats, double burstRatio) {
            double base = stats.base(MOVE_SPEED);
            double burst = base * burstRatio;
            // Keep the exact aggregate computed by the engine. Status slows
            // and skill haste are applied separately by ArenaStatuses.
            double equipment = stats.value(MOVE_SPEED) - base - burst;
            return new MovementSpeed(base, equipment, burst);
        }
    }

    static MovementSpeed movementSpeed(ServerPlayer player, StatBlock stats) {
        Account data = account(player);
        return MovementSpeed.split(stats, data == null ? 0 : data.burstSpeedRatio);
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
        root.addProperty("gearAim", true);
        root.addProperty("bootSlot", data.quest.bootSlot());
        root.addProperty("boots", boots(player));
        root.addProperty("petDone", data.quest.petDone());
        root.addProperty("supportDone", data.quest.supportDone());
        Gear gear = data.gear.bind(player);
        data.quest.write(gear,root);
        data.spells.write(gear, root);
        var details = new JsonObject();
        gear.describe(details);
        root.add("gearInfo", details);
        root.addProperty("atShop", atShop(player));
        var equipment = new JsonArray();
        for (int i=0;i<MatchItems.SLOTS;i++) equipment.add(data.equipment.get(i));
        root.add("equipment", equipment);
        long now = combatTime();
        root.addProperty("shopNote", data.noteUntil > now ? data.note : "");
        var active = new JsonArray();
        data.blessings.forEach((id, grant) -> {
            long expiry = grant.expiry;
            if (expiry <= now) return;
            var buff = BLESSINGS.get(id);
            var row = new JsonObject();
            row.addProperty("id", id);
            row.addProperty("name", buff.name());
            row.addProperty("description", buff.description());
            row.addProperty("seconds", expiry == Long.MAX_VALUE ? 0 : (int) Math.ceil(EngineClock.ticksToSeconds(expiry - now)));
            row.addProperty("remaining", expiry == Long.MAX_VALUE ? -1 : expiry - now);
            row.addProperty("duration", expiry == Long.MAX_VALUE ? 0 : expiry - grant.start);
            active.add(row);
        });
        root.add("buffs", active);
    }

    void action(ServerPlayer player, String action, String value) {
        Account data = accounts.get(player.getUUID());
        if (data == null || current(player) != this || room.paused()) return;
        // Slot order is independent of trading and can be changed outside the fountain.
        // Cooldowns, counters and modifiers belong to the item, not the hotkey.
        if ("move_gear".equals(action)) {
            if (!EquipmentMove.apply(data.equipment, value)) data.notice("装备栏已更新，请重新拖动");
            return;
        }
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
        if (slot < 0 || slot >= data.equipment.size()) return;
        Item item = MatchItems.find(data.equipment.get(slot));
        if (item == null) return;
        data.equipment.set(slot, "");
        data.gear.bind(player).equip(item.id(),false);
        data.gear.effect(ConsumableRunes.class).sold(data.gear, item, slot);
        int refund = MatchItems.sellPrice(item);
        data.gold += refund;
        data.notice("售出" + item.name() + "  +" + refund + " 金币");
        refresh(player);
    }

    private static void buy(ServerPlayer player, Account data, String value) {
        Item item = MatchItems.find(value);
        if (item == null || item.price() <= 0) return;
        Gear gear = data.gear.bind(player);
        if (MatchItems.boot(value) && gear.effect(InspirationRunes.class).bootsLocked(gear)) {
            data.notice("神奇之鞋送达前无法购买鞋靴");
            return;
        }
        if (MatchItems.pet(value) && data.quest.petDone()) { data.notice("打野宠物已进化"); return; }
        if ("atlas".equals(value) && data.quest.supportDone()) { data.notice("工资任务已完成"); return; }
        String reason=MatchItems.restriction(value,data.equipment,gear.room.lane(player));
        if (!reason.isEmpty()) { data.notice(reason); return; }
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
            int slot = data.quest.bootSlot() && MatchItems.boot(value) ? MatchItems.BOOT_SLOT
                    : recipe.consumed().isEmpty() ? next.subList(0,MatchItems.SLOTS).indexOf("") : recipe.consumed().getFirst();
            if (slot < 0) {
                data.notice("装备已满，出售或合成后再购买");
                return;
            }
            next.set(slot, value);
            var replaced = recipe.consumed().stream().map(data.equipment::get).toList();
            Collections.copy(data.equipment, next);
            for (String id : replaced) gear.equip(id,false);
            gear.equip(value,true);
        }
        data.gold -= recipe.cost();
        gear.effect(ConsumableRunes.class).purchased(gear, item);
        gear.effect(InspirationRunes.class).purchased(gear, item);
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
                return economy != null && !economy.room.paused() && economy.summoner(player, slot, yaw, pitch, cursor, -1);
            }
            @Override public boolean useTeleport(ServerPlayer player, int slot, int anchor) {
                var economy = current(player);
                return economy != null && !economy.room.paused() && economy.summoner(player, slot, 0, 0, null, anchor);
            }
        });
    }

    private BattleLoadout.Snapshot loadout(ServerPlayer player) {
        var data = accounts.get(player.getUUID());
        if (data == null) return null;
        long now = combatTime();
        var equipment = new ArrayList<BattleLoadout.Slot>(MatchItems.SLOTS);
        for (int i=0;i<MatchItems.SLOTS;i++) equipment.add(slot(data,MatchItems.find(data.equipment.get(i)),now));
        var spells = data.spells.slots(data.gear.bind(player));
        return new BattleLoadout.Snapshot(equipment, spells, data.gold, true, true, true);
    }

    private static BattleLoadout.Slot slot(Account data, Item item, long now) {
        if (item == null) return BattleLoadout.Slot.empty();
        int total = data.castDurations.getOrDefault(item.id(), EngineClock.secondsToTicks(item.cooldownSeconds()));
        int remaining = Math.clamp(data.cooldowns.getOrDefault(item.id(), 0L) - now, 0, total);
        return new BattleLoadout.Slot(item.id(), item.name(), true, remaining, total);
    }

    private static boolean ready(Account data, Item item, long now) {
        return data != null && item != null && item.cooldownSeconds() > 0
                && data.cooldowns.getOrDefault(item.id(), 0L) <= now;
    }

    private static void cooldown(Account data, Item item, long now) {
        // Selling and buying again must not reset an ability in the same round.
        int duration = data.gear.itemCooldown(item.cooldownSeconds());
        data.castDurations.put(item.id(), duration);
        data.cooldowns.put(item.id(), now + duration);
    }

    private boolean equipment(ServerPlayer player, int index) {
        var data = accounts.get(player.getUUID());
        if (data == null || index < 0 || index >= data.equipment.size()) return false;
        var item = MatchItems.find(data.equipment.get(index));
        long now = combatTime();
        if (!ready(data, item, now)) return false;
        Gear gear = data.gear.bind(player);
        if (gear.stasisEnd > now) return false;
        for (var e:gear.effects) {
            if (!e.active(gear, item.id(), index)) continue;
            cooldown(data,item,now);
            return true;
        }
        return false;
    }

    private boolean summoner(ServerPlayer player, int index, float yaw, float pitch, Vec3 cursor, int anchor) {
        Account data = accounts.get(player.getUUID());
        return data != null && data.spells.cast(data.gear.bind(player), index, yaw, pitch, cursor, anchor);
    }

    /** Read-only AI preflight. The cast validates terrain, vision and cooldowns again. */
    Vec3 blinkDestination(ServerPlayer player, Vec3 direction) {
        return SummonerRuntime.blinkDestination(room, player, direction, null, "blink");
    }

    String swapSpell(ServerPlayer player, String request) {
        var data = accounts.get(player.getUUID());
        if (data == null || room.paused() || !room.active() || MatchParticipant.waiting(player)
                || player.isSpectator() || !player.isAlive() || current(player) != this) return "";
        return data.spells.swap(data.gear.bind(player), request);
    }

    static SummonerRuntime spells(ServerPlayer p) {
        var data = account(p);
        return data == null ? null : data.spells;
    }

    static boolean ghosting(ServerPlayer p) {
        var spells = spells(p);
        return spells != null && spells.ghostUntil > ArenaServer.now(p);
    }

    static boolean ignited(ServerPlayer p) {
        var spells = spells(p);
        return spells != null && spells.ignited(ArenaServer.now(p));
    }

    static boolean trueSight(ServerPlayer p, int side) {
        var spells = spells(p);
        return spells != null && spells.trueSight(side, ArenaServer.now(p));
    }

    static boolean exhausted(ServerPlayer p) {
        var spells = spells(p);
        return spells != null && spells.exhaustUntil > ArenaServer.now(p)
                && (ArenaStatuses.has(p, "weaken") || ArenaStatuses.has(p, "slow"));
    }

    static boolean channeling(ServerPlayer p) {
        var spells = spells(p);
        return spells != null && spells.channeling();
    }

    static void interruptSpell(ServerPlayer p) {
        var data = account(p);
        if (data != null) data.spells.interrupt(data.gear.room);
    }

    static int smiteCharges(ServerPlayer p) {
        var data = account(p);
        return data == null ? 0 : data.spells.charges(data.gear.bind(p));
    }
}
