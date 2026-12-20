package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.match.MatchItems;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** One match account. Timed rewards use room age, potion recovery uses the paused combat clock. */
final class ConsumableRunes implements GearEffect {
    private static final String POTION = "potion", REFILL = "refillable", BISCUIT = "biscuit";
    private final Tonics tonic = new Tonics();
    private final Biscuits biscuits = new Biscuits();
    private final List<Dose> doses = new ArrayList<>();
    private int charges;
    private boolean inFountain;

    static final class Tonics {
        private long greedEnd = -1, powerEnd = -1;
        private boolean skillGranted;
        static final int GOLD = 1, POWER_CHANGE = 2, POINT = 4;

        /** Each level threshold can be crossed once, including when one XP gain skips levels. */
        int update(int level, long now, long minute) {
            int effects = 0;
            if (level >= 3 && greedEnd < 0) greedEnd = now + minute;
            if (greedEnd > 0 && now >= greedEnd) {
                greedEnd = 0;
                effects |= GOLD;
            }
            if (level >= 6 && powerEnd < 0) {
                powerEnd = now + minute;
                effects |= POWER_CHANGE;
            }
            if (powerEnd > 0 && now >= powerEnd) {
                powerEnd = 0;
                effects |= POWER_CHANGE;
            }
            if (level >= 9 && !skillGranted) {
                skillGranted = true;
                effects |= POINT;
            }
            return effects;
        }

        boolean greed(long now) { return greedEnd > now; }
        boolean power(long now) { return powerEnd > now; }
    }

    /** The stack has a single physical slot. Delivery never overwrites a full bag or the shoe slot. */
    static final class Biscuits {
        private int available, used;

        boolean deliver(List<String> slots, int roomAge) {
            int due = Math.clamp(roomAge / (120 * MatchPhaseClock.SECOND), 0, 3);
            if (due <= available + used) return false;
            if (available == 0) {
                int slot = slots.subList(0, MatchItems.SLOTS).indexOf("");
                if (slot < 0) return false;
                slots.set(slot, BISCUIT);
            }
            available = due - used;
            return true;
        }

        // A sale has already removed this slot. Keep the rest of the stack in precisely that slot.
        boolean consume(List<String> slots, int slot, boolean sold) {
            if (available <= 0 || slot < 0 || slot >= MatchItems.SLOTS
                    || !(sold ? "" : BISCUIT).equals(slots.get(slot))) return false;
            slots.set(slot, --available == 0 ? "" : BISCUIT);
            used++;
            return true;
        }

        int count() { return available; }
        double bonusHealth() { return used * 30d; }
    }

    /** Front-load 40% with Time Warp but spread the remaining 60% over the full original duration. */
    static final class Dose {
        private final long start;
        private final int duration;
        private final double amount, immediate;
        private int applied;

        Dose(long start, boolean refillable, boolean warp) {
            this.start = start;
            duration = refillable ? 12 : 15;
            amount = refillable ? 100 : 120;
            immediate = warp ? amount * .4 : 0;
        }

        double immediate() { return immediate; }
        boolean finished() { return applied == duration; }
        double tick(long now, long second) {
            int elapsed = Math.clamp((now - start) / second, applied, duration);
            double heal = (amount - immediate) * (elapsed - applied) / duration;
            applied = elapsed;
            return heal;
        }
    }

    void purchased(Gear g, MatchItems.Item item) {
        if (REFILL.equals(item.id())) {
            charges = 2;
            inFountain = true;
        }
    }

    void sold(Gear g, MatchItems.Item item, int slot) {
        if (BISCUIT.equals(item.id())) useBiscuit(g, slot, true);
        if (REFILL.equals(item.id())) charges = 0;
    }

    private boolean useBiscuit(Gear g, int slot, boolean sold) {
        if (!biscuits.consume(g.inventory(), slot, sold)) return false;
        double heal = Math.max(0, g.hp() - g.p.getHealth()) * .12;
        // Apply the permanent bonus before healing so it cannot multiply the 12% recovery.
        MatchEconomy.refresh(g.p);
        if (heal > 0) g.heal(heal);
        return true;
    }

    @Override public boolean active(Gear g, String id, int slot) {
        if (!MatchItems.consumable(id) || slot < 0 || slot >= MatchItems.SLOTS
                || !id.equals(g.inventory().get(slot))) return false;
        if (BISCUIT.equals(id)) return useBiscuit(g, slot, false);
        if (REFILL.equals(id)) {
            if (charges < 1) return false;
            charges--;
        } else if (POTION.equals(id)) {
            g.inventory().set(slot, "");
            g.equip(id, false);
        } else return false;
        var dose = new Dose(g.now, REFILL.equals(id), g.runes.has("timewarp"));
        doses.add(dose);
        if (dose.immediate() > 0) g.heal(dose.immediate());
        return true;
    }

    @Override public void tick(Gear g) {
        if (g.runes.has("tonic")) {
            int events = tonic.update(g.level(), g.now, g.ticks(60));
            if ((events & Tonics.GOLD) != 0) g.room.economy().reward(g.p, 40);
            if ((events & Tonics.POWER_CHANGE) != 0) g.refresh();
            if ((events & Tonics.POINT) != 0) {
                HeroProfile.get(g.p).grantSkillTonic().save(g.p);
                ArenaServer.sync(g.p);
            }
        }
        if (g.runes.has(BISCUIT)) biscuits.deliver(g.inventory(), g.room.age());
        if (g.has(REFILL)) {
            boolean atFountain = !MatchParticipant.waiting(g.p) && g.room.economy().atShop(g.p);
            if (atFountain && !inFountain) charges = 2;
            inFountain = atFountain;
        }
        if (!doses.isEmpty()) {
            double recovery = 0;
            for (var dose : doses) recovery += dose.tick(g.now, g.ticks(1));
            doses.removeIf(Dose::finished);
            if (recovery > 0) g.heal(recovery);
        }
    }

    @Override public void death(Gear g, ServerPlayer killer) {
        doses.clear();
        inFountain = false;
    }

    @Override public void kill(Gear g, LivingEntity target) {
        if (tonic.greed(g.now) && StarterGear.minion(target)) g.gold(5);
    }

    @Override public void stats(Gear g, Map<String, Double> extra) {
        if (tonic.power(g.now)) g.runes.adaptive(g, extra, 20);
        if (biscuits.bonusHealth() > 0) extra.merge("health", biscuits.bonusHealth(), Double::sum);
    }

    @Override public void describe(Gear g, JsonObject out) {
        if (g.has(REFILL)) out.addProperty(REFILL, "剩余 " + charges + "/2 层 · 回到泉水补满"
                + (g.runes.has("timewarp") ? " · 立即回复 40 生命" : ""));
        if (g.has(POTION) && g.runes.has("timewarp")) out.addProperty(POTION, "立即回复 48 生命，余下 72 点在 15 秒内回复");
        if (biscuits.count() > 0) out.addProperty(BISCUIT, "剩余 " + biscuits.count() + " 块 · 每次食用或售出 1 块");
    }
}
