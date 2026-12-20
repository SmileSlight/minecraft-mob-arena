package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.match.SummonerBook;
import dev.mobarena.fullmod.match.MatchItems;
import dev.mobarena.fullmod.match.MatchMap;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** One ledger per seat. Room age counts at 20 Hz; charges and temporary stats use the paused gear clock. */
final class LaneQuest {
    private static final int BOTTOM_TARGET = 100, PET_TARGET = 35;
    private static final int SECOND = MatchPhaseClock.SECOND;
    private static final int EARLY = 14 * 60 * SECOND, WINDOW = 60 * SECOND;
    private static final String PATH = "jungle_path";
    // Up to ten lane last hits in the trailing minute are free before 14:00.
    private final int[] lastHits = new int[10];
    private int cursor, logged;
    private int bottom, camps;
    private String evolved = "";
    private double speed;
    private long renew;
    private final Wages wages = new Wages();

    boolean bootSlot() { return bottom >= BOTTOM_TARGET; }
    boolean petDone() { return !evolved.isEmpty(); }
    boolean supportDone() { return wages.done(); }

    double laneFactor(Gear g, String lane) {
        return factor(g.room.lane(g.p), lane, g.room.age());
    }

    double factor(String role, String lane, int age) {
        if (role.equals("bot") && !bootSlot() && !lane.equals("bot")) return .5;
        if (role.equals("jungle") && age < EARLY && logged == lastHits.length && age - lastHits[cursor] < WINDOW)
            return .5;
        return 1;
    }

    int minionGold(Gear g, String lane, int baseGold) {
        boolean wasDone = bootSlot();
        int gold = minion(g.room.lane(g.p), lane, baseGold, g.room.age());
        if (!wasDone && bootSlot()) {
            unlockBoots(g.inventory());
            g.room.economy().reward(g.p, 300);
            g.refresh();
        }
        return gold;
    }

    int minion(String role, String lane, int baseGold, int age) {
        if (baseGold <= 0) return 0;
        int gold = (int) (baseGold * factor(role, lane, age));
        if (role.equals("jungle") && age < EARLY) {
            lastHits[cursor] = age;
            cursor = (cursor + 1) % lastHits.length;
            logged = Math.min(logged + 1, lastHits.length);
        }
        if (role.equals("bot")) {
            if (bootSlot()) return gold + 2;
            if (lane.equals("bot")) bottom++;
        }
        return gold;
    }

    static void unlockBoots(List<String> bag) {
        if (bag.size() != MatchItems.SLOTS) return;
        bag.add("");
        for (int i = 0; i < MatchItems.SLOTS; i++) {
            if (MatchItems.boot(bag.get(i))) {
                bag.set(MatchItems.BOOT_SLOT, bag.set(i, ""));
                return;
            }
        }
    }

    int takedownBonus(Gear g) { return bootSlot() ? 50 : 0; }

    String pet(Gear g) { return pet(g.inventory()); }

    String pet(List<String> bag) {
        if (petDone()) return evolved;
        for (String id : bag) if (MatchItems.pet(id)) return id;
        return "";
    }

    /** The camp completing the quest evolves the pet. Subsequent large monsters pay both bonuses. */
    int camp(Gear g) {
        if (!g.room.lane(g.p).equals("jungle")) return 0;
        boolean before = petDone();
        int extra = camp(g.inventory());
        if (!before && petDone()) g.refresh();
        if (petDone() && g.p.isAlive() && !MatchParticipant.waiting(g.p)) g.effect(StarterGear.class).camp(g);
        return extra;
    }

    int camp(List<String> bag) {
        if (petDone()) return 10;
        String id = pet(bag);
        if (!id.isEmpty() && ++camps == PET_TARGET) {
            evolved = id;
            bag.set(bag.indexOf(id), "");
        }
        return 0;
    }

    int smiteDamage(Gear g) { return smite(g.level()); }
    int smite(int level) { return SummonerBook.smite(camps); }

    static boolean wild(MatchMap map, Vec3 at) {
        if (map.singleLane() || !map.inside(at) || map.wall(at)) return false;
        if (map.river(at.x, at.z)) return true;
        if (map.distanceToLane(at.x, at.z) <= 5.5) return false;
        for (int side = 0; side < 2; side++)
            if (map.nexus(side).subtract(at).horizontalDistanceSqr() < 24 * 24) return false;
        return true;
    }

    void tick(Gear g) {
        if (petDone()) {
            double value = wild(g.room.map(), g.p.position()) ? (g.inCombat(5) ? .04 : .08) : 0;
            if (value != speed || value > 0 && g.now >= renew) {
                speed = value;
                g.bonus(PATH, "move_speed", value, value > 0 ? .4 : 0);
                renew = g.now + g.ticks(.25);
            }
        }
        if (!supportDone() && g.room.lane(g.p).equals("support")) {
            boolean worn = g.has("atlas") || g.has("compass");
            wages.update(worn, g.now, g.ticks(18));
            if (worn && wages.upgrade(g.inventory())) g.refresh();
        }
    }

    static final class Wages {
        private int charges, earned;
        private long next = -1;
        private UUID pendingTarget;
        private long pendingAt;

        boolean done() { return earned >= 800; }

        int update(boolean worn, long now, long step) {
            if (!worn || done() || charges >= 3) next = -1;
            else if (next < 0) next = now + step;
            else if (now >= next) {
                int gained = (int) Math.min(3 - charges, 1 + (now - next) / step);
                charges += gained;
                next = charges == 3 ? -1 : next + gained * step;
            }
            return charges;
        }

        void spend(int paid, long now, long step) {
            if (charges <= 0 || paid <= 0 || done()) return;
            earned = Math.min(800, earned + paid);
            if (charges-- == 3) next = now + step;
        }

        boolean upgrade(List<String> bag) {
            int slot = bag.indexOf("atlas");
            if (slot == -1) slot = bag.indexOf("compass");
            if (slot < 0 || earned < 400) return false;
            String upgraded = done() ? "bounty_world" : "compass";
            if (upgraded.equals(bag.get(slot))) return false;
            bag.set(slot, upgraded);
            return true;
        }

        void mark(UUID target, long now) {
            pendingTarget = target;
            pendingAt = now;
        }

        boolean claim(UUID target, long now) {
            if (pendingAt != now || !target.equals(pendingTarget)) return false;
            pendingTarget = null;
            return true;
        }
    }

    private boolean ready(Gear g) {
        return !supportDone() && (g.has("atlas") || g.has("compass")) && g.room.lane(g.p).equals("support")
                && wages.update(true, g.now, g.ticks(18)) > 0;
    }

    private void pay(Gear g, int amount) {
        int actual = g.room.farm(g.p, amount);
        wages.spend(actual, g.now, g.ticks(18));
        if (wages.upgrade(g.inventory())) g.refresh();
    }

    static boolean low(double health, double max, boolean ranged) {
        return health > 0 && health < max * (ranged ? .30 : .50);
    }

    /** Applied after mitigation. The charge is spent only when the kill callback confirms the same hit. */
    double execute(Gear g, GearHit h, double amount) {
        if (amount <= 0 || !h.basic() || h.proc() || h.periodic() || !ready(g)) return amount;
        LivingEntity target = h.target();
        if (h.siege()) {
            // On a lethal attack the tower is removed from the room before the hit callback.
            if (MatchUnits.tower(target)) wages.mark(target.getUUID(), g.now);
            return amount;
        }
        if (!MatchUnits.objective(target) || target.getCustomName() == null
                || !(target.getCustomName().getContents() instanceof TranslatableContents name)
                || !StarterGear.laneUnit(name.getKey()) || g.room.units().side(target) != 1 - g.room.side(g.p)
                || !low(target.getHealth(), target.getMaxHealth(), g.ranged()) || partner(g, target) == null)
            return amount;
        wages.mark(target.getUUID(), g.now);
        return Math.max(amount, target.getHealth() + target.getAbsorptionAmount());
    }

    private static ServerPlayer partner(Gear g, LivingEntity minion) {
        ServerPlayer nearest = null;
        double best = 15 * 15;
        for (ServerPlayer ally : g.room.players()) {
            if (ally == g.p || !ally.isAlive() || ally.isSpectator() || ally.level() != g.room.level()
                    || g.room.side(ally) != g.room.side(g.p) || MatchParticipant.waiting(ally)) continue;
            double distance = minion.position().subtract(ally.position()).horizontalDistanceSqr();
            if (distance <= best) {
                nearest = ally;
                best = distance;
            }
        }
        return nearest;
    }

    /** MatchUnits routes the one real last hit (including lane progress) to the nearest living ally. */
    static ServerPlayer sharedKill(MatchRoom room, ServerPlayer killer, LivingEntity dead) {
        if (!room.lane(killer).equals("support")) return killer;
        Gear g = SeasonGear.get(killer);
        if (g == null || g.room != room) return killer;
        LaneQuest quest = g.quest();
        if (!quest.wages.claim(dead.getUUID(), g.now) || !quest.ready(g)) return killer;
        ServerPlayer ally = partner(g, dead);
        if (ally == null) return killer;
        quest.pay(g, 20);
        return ally;
    }

    void hit(Gear g, GearHit h) {
        if (h.proc() || h.periodic() || !ready(g)) return;
        boolean hero = h.hero() && h.target() instanceof ServerPlayer enemy && g.room.side(enemy) == 1 - g.room.side(g.p);
        boolean tower = h.siege() && (wages.claim(h.target().getUUID(), g.now) || MatchUnits.tower(h.target()));
        if (hero || tower) pay(g, g.ranged() ? 20 : 22);
    }

    void write(Gear g, JsonObject root) {
        String text = switch (g.room.lane(g.p)) {
            case "bot" -> bootSlot() ? "下路达成 · 补刀 +2 参战 +50" : "下路补刀 " + bottom + "/" + BOTTOM_TARGET;
            case "jungle" -> petDone() ? "打野达成 · 惩戒 1200" :
                    pet(g).isEmpty() ? "打野 · 购买宠物" : "大型野怪 " + camps + "/" + PET_TARGET;
            case "support" -> supportDone() ? (g.has("bounty_world") ? "世界之图 · 免费进化" : "工资任务已完成")
                    : g.has("atlas") || g.has("compass") ? "工资 " + wages.earned + "/800 · " + wages.charges + "/3 次"
                    : "辅助 · 购买云游图鉴";
            default -> "";
        };
        if (!text.isEmpty()) root.addProperty("laneTask", text);
    }
}
