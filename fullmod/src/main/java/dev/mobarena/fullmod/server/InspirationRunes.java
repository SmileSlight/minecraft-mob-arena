package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.match.MatchItems;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** One seat's inspiration effects. Delivery uses the 20 Hz match clock, combat uses the paused engine clock. */
final class InspirationRunes implements GearEffect {
    private static final String FIRST = "first_strike", GLACIAL = "glacial";
    private static final Set<String> LEGENDARY = Set.of("战士", "射手", "刺客", "法师", "坦克", "辅助");
    private static final List<String> IMPAIRED = List.of("slow", "stun", "root", "tether", "grab", "airborne",
            "suppression", "charm", "fear", "taunt", "sleep");
    private final Opening opening = new Opening();
    private final Footwear footwear = new Footwear();
    private final List<Ice> friendlyFields = new ArrayList<>();
    private Ice field;
    private long glacialReady, nextPulse;
    private Vec3 previous;
    private double approach;

    /** The opening quarter-second is inclusive. One victim, one payout and one cooldown per trade. */
    static final class Opening {
        private long last = Long.MIN_VALUE / 2, grace = -1, ready, until;
        private UUID opponent;
        private double residue;

        boolean contact(UUID target, boolean attacking, long now, long second, long cooldown) {
            if (now - last >= 6 * second && now >= ready) {
                grace = now + second / 4;
                ready = now + cooldown;
            }
            last = now;
            if (!attacking || now > grace) return false;
            grace = -1;
            opponent = target;
            until = now + 3 * second;
            return true;
        }

        double bonus(UUID target, double dealt, long now) {
            return now < until && target.equals(opponent) ? dealt * .07 : 0;
        }

        int coins(boolean ranged, double landed) {
            // Pool fractions from small hits so rapid attacks and damage over time can award gold.
            residue += Math.max(0, landed) * (ranged ? .35 : .50);
            int paid = (int) Math.floor(residue + 1e-9);
            residue -= paid;
            return paid;
        }

        void reset() {
            opponent = null;
            last = Long.MIN_VALUE / 2;
            grace = -1;
            until = 0;
        }
    }

    @Override public void hurt(Gear g, GearHit h, double dealt) {
        if (dealt > 0 && g.runes.has(FIRST) && h.source() != null && h.source() != g.p)
            opening.contact(h.source().getUUID(), false, g.now, g.ticks(1), g.ticks(g.runes.scale(g, 25, 15)));
    }

    @Override public void hit(Gear g, GearHit h, double dealt) {
        if (!g.runes.has(FIRST) || h.proc() || dealt <= 0 || !(h.target() instanceof ServerPlayer victim)
                || victim == g.p || g.room.side(victim) != 1 - g.room.side(g.p)) return;
        UUID id = victim.getUUID();
        if (opening.contact(id, true, g.now, g.ticks(1), g.ticks(g.runes.scale(g, 25, 15)))) {
            g.room.economy().reward(g.p, 10);
            g.runes.display(g, FIRST, 1, 3);
            if (!MatchBot.isBot(g.p)) g.room.level().sendParticles(g.p, ParticleTypes.WAX_ON, false, false,
                    g.p.getX(), g.p.getY() + 1, g.p.getZ(), 12, .28, .4, .28, .02);
        }
        double bonus = opening.bonus(id, dealt, g.now);
        if (bonus <= 0 || !victim.isAlive() || MatchParticipant.waiting(victim)) return;
        double before = victim.getHealth() + victim.getAbsorptionAmount();
        if (!g.damage(victim, bonus, "true")) return;
        double left = MatchParticipant.waiting(victim) ? 0 : victim.getHealth() + victim.getAbsorptionAmount();
        int gold = opening.coins(g.ranged(), Math.min(bonus, before - left));
        if (gold > 0) g.room.economy().reward(g.p, gold);
    }

    /** Each ray is a ground capsule. Particle points and collision share the very same segments. */
    static final class Ice {
        static final double LENGTH = 6.5, WIDTH = .80;
        final Vec3 origin;
        final List<Vec3> tips;
        final double slow;
        long until;

        Ice(Vec3 origin, Vec3 caster, long until, double slow) {
            this.origin = origin;
            this.until = until;
            this.slow = slow;
            var direction = caster.subtract(origin).multiply(1, 0, 1).normalize();
            if (direction.lengthSqr() < .001) direction = new Vec3(0, 0, 1);
            Vec3 arm = direction.scale(LENGTH);
            float angle = (float) (2 * Math.PI / 3);
            tips = List.of(origin.add(arm), origin.add(arm.yRot(angle)), origin.add(arm.yRot(-angle)));
        }

        boolean covers(Vec3 point, long now) {
            if (now >= until) return false;
            for (var tip : tips)
                if (Double.isFinite(PlanarGeometry.segmentContact(origin.x, origin.z, tip.x, tip.z,
                        point.x, point.z, WIDTH))) return true;
            return false;
        }

        void draw(Gear g, boolean onset) {
            var viewers = g.room.humans();
            if (viewers.isEmpty()) return;
            for (var tip : tips) for (int i = 1; i <= 8; i++) {
                Vec3 at = origin.lerp(tip, i / 8d);
                if (!onset && (i & 1) != 0) continue;
                for (var viewer : viewers) {
                    if (viewer.distanceToSqr(at) > 48 * 48 || !MatchVision.allowEffect(viewer, -1, at)) continue;
                    g.room.level().sendParticles(viewer, ParticleTypes.SNOWFLAKE, false, false,
                            at.x, at.y + .2, at.z, onset ? 3 : 1, .23, .08, .23, .008);
                }
            }
        }
    }

    static double glacialSlow(double ap, double bonusAd, double power) {
        return Math.clamp(.2 + .0009 * ap + .0006 * bonusAd + .9 * power, 0, 1);
    }

    void immobilize(Gear g, ServerPlayer target, double seconds) {
        if (!g.runes.has(GLACIAL) || g.now < glacialReady || seconds <= 0
                || g.room.side(target) != 1 - g.room.side(g.p)) return;
        glacialReady = g.now + g.ticks(25);
        field = new Ice(target.position(), g.p.position(), g.now + g.ticks(3 + seconds),
                glacialSlow(g.ap(), g.bonus("attack_damage"), g.stat("heal_shield_power")));
        // Only allies benefit. A hit covered by two teammates' fields is reduced just once.
        for (var ally : g.room.players()) {
            if (ally == g.p || g.room.side(ally) != g.room.side(g.p)) continue;
            Gear other = SeasonGear.get(ally);
            if (other != null) other.effect(InspirationRunes.class).friendlyFields.add(field);
        }
        g.runes.display(g, GLACIAL, 1, 3 + seconds);
        pulse(g, true);
    }

    private void pulse(Gear g, boolean onset) {
        long step = g.ticks(.2);
        nextPulse = g.now + step;
        int duration = (int) Math.min(step + g.ticks(.05), field.until - g.now);
        String lease = "glacial/" + g.p.getUUID();
        for (var enemy : g.enemies(field.origin, Ice.LENGTH + Ice.WIDTH)) {
            if (field.covers(enemy.position(), g.now))
                ArenaStatuses.applyEngineTicks(g.p, enemy, "slow", field.slow, duration, 1, lease, 1, false, g.now);
        }
        field.draw(g, onset);
    }

    @Override public double incoming(Gear g, GearHit h, double amount) {
        if (h.source() == null || friendlyFields.isEmpty() || g.room.side(h.source()) != 1 - g.room.side(g.p))
            return amount;
        for (var zone : friendlyFields) if (zone.covers(h.source().position(), g.now)) return amount * .85;
        return amount;
    }

    /** A full pack delays delivery. Boots may be upgraded in place, and selling them cannot cause another grant. */
    static final class Footwear {
        private int due = 720 * MatchPhaseClock.SECOND;
        private boolean delivered, enchanted;

        void takedown() { due = Math.max(0, due - 45 * MatchPhaseClock.SECOND); }
        boolean pending() { return !delivered; }
        int remaining(int age) { return Math.ceilDiv(Math.max(0, due - age), MatchPhaseClock.SECOND); }

        boolean deliver(List<String> inventory, int age) {
            if (delivered || age < due) return false;
            if (inventory.stream().anyMatch(MatchItems::boot)) {
                delivered = true;
                return false;
            }
            int slot = inventory.size() > MatchItems.BOOT_SLOT ? MatchItems.BOOT_SLOT : inventory.indexOf("");
            if (slot < 0 || !inventory.get(slot).isEmpty()) return false;
            inventory.set(slot, "boots");
            enchanted = delivered = true;
            return true;
        }

        void replaced(List<String> inventory) {
            if (enchanted && inventory.stream().noneMatch(MatchItems::boot)) enchanted = false;
        }

        boolean enchanted() { return enchanted; }
    }

    boolean bootsLocked(Gear g) { return g.runes.has("footwear") && footwear.pending(); }

    @Override public void takedown(Gear g, ServerPlayer victim, boolean assist) {
        if (bootsLocked(g)) footwear.takedown();
    }

    @Override public void equip(Gear g, String id, boolean worn) {
        if (!worn && MatchItems.boot(id)) footwear.replaced(g.inventory());
    }

    static int cashback(MatchItems.Item item) {
        return item != null && LEGENDARY.contains(item.category()) ? item.price() * 6 / 100 : 0;
    }

    void purchased(Gear g, MatchItems.Item item) {
        if (g.runes.has("cashback")) {
            int coins = cashback(item);
            if (coins > 0) g.room.economy().reward(g.p, coins);
        }
    }

    static double jack(List<String> inventory) {
        var attributes = new HashSet<String>();
        for (var id : inventory) {
            var item = MatchItems.find(id);
            if (item != null) item.stats().forEach((key, value) -> {
                if (value > 0) attributes.add(key);
            });
        }
        int n = attributes.size();
        return 2.5 * n + (n >= 10 ? 25 : n >= 5 ? 10 : 0);
    }

    static boolean approaching(Vec3 motion, Vec3 delta) {
        double along = motion.x * delta.x + motion.z * delta.z;
        return along > 0 && along * along >= .25 * motion.horizontalDistanceSqr() * delta.horizontalDistanceSqr();
    }

    private double approach(Gear g) {
        Vec3 at = g.p.position(), from = previous;
        previous = at;
        if (from == null) return 0;
        Vec3 motion = at.subtract(from);
        if (motion.horizontalDistanceSqr() < .00001 || motion.horizontalDistanceSqr() > 4) return 0;
        double speed = 0;
        for (var enemy : g.room.players()) {
            if (g.room.side(enemy) != 1 - g.room.side(g.p) || MatchParticipant.waiting(enemy)
                    || !ArenaGeometry.centerInRange(g.p, enemy, 10, false)
                    || !approaching(motion, enemy.position().subtract(at)) || !CombatVision.entity(g.p, enemy)) continue;
            for (var status : IMPAIRED) {
                if (!ArenaStatuses.has(enemy, status)) continue;
                if (ArenaStatuses.hasFrom(enemy, status, g.p)
                        || status.equals("slow") && ArenaStatuses.hasFrom(enemy, "stray_frost_v19", g.p)) return .15;
                speed = .075;
            }
        }
        return speed;
    }

    @Override public void stats(Gear g, Map<String, Double> extra) {
        if (g.runes.has("cosmic")) {
            extra.merge("summoner_haste", 18d, Double::sum);
            extra.merge("item_haste", 10d, Double::sum);
        }
        if (g.runes.has("jack")) g.runes.adaptive(g, extra, jack(g.inventory()));
        if (footwear.enchanted()) extra.merge("flat_move_speed", 10d, Double::sum);
        if (approach > 0) extra.merge("move_speed", approach, Double::sum);
    }

    @Override public void describe(Gear g, JsonObject out) {
        if (bootsLocked(g)) {
            int seconds = footwear.remaining(g.room.age());
            String text = seconds > 0 ? "神奇之鞋 · " + seconds + " 秒后免费送达，送达前无法购买"
                    : "神奇之鞋 · 请腾出一个装备栏位";
            for (var item : MatchItems.ALL) if (MatchItems.boot(item.id())) out.addProperty(item.id(), text);
        } else if (footwear.enchanted()) for (var key : g.inventory()) {
            if (!MatchItems.boot(key)) continue;
            String existing = out.has(key) ? out.get(key).getAsString() + " · " : "";
            out.addProperty(key, existing + "神奇之鞋 · 额外移速 +10");
        }
    }

    @Override public void tick(Gear g) {
        // Delivery and shopping continue even while the player's camera is spectating.
        if (bootsLocked(g) && footwear.deliver(g.inventory(), g.room.age())) {
            g.equip("boots", true);
            g.refresh();
        }
        if (!g.p.isAlive() || g.p.isSpectator() || MatchParticipant.waiting(g.p)) return;
        if (field != null) {
            if (g.now >= field.until) field = null;
            else if (g.now >= nextPulse) pulse(g, false);
        }
        if (!friendlyFields.isEmpty()) friendlyFields.removeIf(zone -> g.now >= zone.until);
        if (g.runes.has("approach")) {
            double speed = approach(g);
            if (speed != approach) {
                approach = speed;
                g.refresh();
            }
        }
    }

    @Override public void death(Gear g, ServerPlayer killer) {
        if (field != null) field.until = g.now;
        field = null;
        previous = null;
        opening.reset();
        if (approach > 0) {
            approach = 0;
            g.refresh();
        }
    }
}
