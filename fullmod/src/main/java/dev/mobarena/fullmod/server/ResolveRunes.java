package dev.mobarena.fullmod.server;

import dev.mobarena.combat.api.stat.SourceKey;
import dev.mobarena.combat.api.stat.StatBlock;
import dev.mobarena.combat.api.stat.StatKey;
import dev.mobarena.combat.api.stat.StatModifier;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** Per-participant Resolve effects. Combat deadlines use the paused engine clock.
 * The 12 minute milestone uses the 20 Hz room clock. */
final class ResolveRunes implements GearEffect {
    private static final String GRASP = "grasp", AFTERSHOCK = "aftershock", GUARDIAN = "guardian";
    private static final String PLATING = "bone_plating", DEMOLISH = "demolish", FONT = "font";
    private static final Set<String> IMMOBILIZE = Set.of("root", "tether", "stun", "suppression",
            "airborne", "grab", "charm", "fear", "taunt", "sleep");
    private static final Set<String> CONTROL = Set.of("slow", "root", "tether", "grounded", "stun",
            "silence", "disarm", "suppression", "airborne", "grab", "charm", "fear", "taunt",
            "sleep", "blind", "attack_slow");
    private static final double GUARD_RANGE = 3.5, SHOCK_RADIUS = 3.5;
    private static final int CONDITION_AT = 12 * 60 * 20;

    private final Grasp grasp = new Grasp();
    private final Plating plates = new Plating();
    private final Wind wind = new Wind();
    private final Map<UUID, Pressure> pressure = new HashMap<>();
    private final Map<UUID, Long> charging = new HashMap<>();
    private long shockEnd, controlUntil;
    private int absorbed, permanentHealth;
    private boolean conditioned, withShield;
    private String bashLayer;
    private double bashAmount;

    static double graspDamage(boolean ranged, double maxHp) { return (ranged ? .021 : .035) * maxHp; }
    static double graspHeal(boolean ranged, double maxHp) { return (ranged ? .0078 : .013) * maxHp; }
    static int graspHealth(boolean ranged) { return ranged ? 4 : 7; }
    static double resist(double bonus, double cap) { return Math.min(cap, 35 + .80 * Math.max(0, bonus)); }
    static double shockDamage(double base, double hp) { return base + .08 * Math.max(0, hp); }
    static double ward(double base, double ap, double hp) { return base + .125 * Math.max(0, ap) + .08 * Math.max(0, hp); }
    static double towerBonus(double maxHp) { return 100 + maxHp * .35; }
    static boolean towerReady(Long started, long now, long duration, boolean nearby) {
        return nearby && started != null && now - started >= duration;
    }

    static long grace(long now, long previous, long duration, long linger) {
        return Math.max(previous, now + duration + linger);
    }
    static double bash(double base, double hp, double shield) { return base + .015 * Math.max(0, hp) + .085 * shield; }
    static double windHeal(double missing) { return 3 + .04 * Math.max(0, missing); }
    static int growth(int absorbed) { return absorbed / 8 * 3; }
    static boolean immobilizes(String status) { return IMMOBILIZE.contains(status); }
    static boolean fontTrigger(String status) { return immobilizes(status) || "slow".equals(status); }

    /** Grasp charges on any combat, but only a champion basic attack can consume it. */
    static final class Grasp {
        long start = -1, end;
        boolean armed(long now, long delay) { return start >= 0 && now < end && now - start >= delay; }
        boolean contact(long now, long delay, long combat, boolean eligible) {
            boolean consume = eligible && armed(now, delay);
            if (start < 0 || now >= end || consume) start = now;
            end = now + combat;
            return consume;
        }
        void reset() { start = -1; end = 0; }
    }

    static final class Plating {
        UUID opponent;
        long end;
        int charges;
        void arm(UUID attacker, long until) { opponent = attacker; end = until; charges = 3; }
        double protect(UUID attacker, long now, double hit, double reduction) {
            if (now >= end || charges <= 0 || hit <= 0 || !attacker.equals(opponent)) return hit;
            charges--;
            return Math.max(0, hit - reduction);
        }
    }

    /** Refreshes the regeneration rate on a new hit, preserving elapsed time between payouts. */
    static final class Wind {
        private long last, end, next;
        private double rate, unpaid;
        private void accrue(long now) {
            if (last < end) {
                long at = Math.min(end, now);
                unpaid += rate * Math.max(0, at - last);
                last = at;
            }
        }
        void renew(long now, long duration, long interval, double missing) {
            accrue(now);
            if (now >= end && unpaid == 0) next = now + interval;
            rate = windHeal(missing) / duration;
            last = now;
            end = now + duration;
        }
        double payout(long now, long interval) {
            if (last >= end && unpaid == 0 || now < next && now < end) return 0;
            accrue(now);
            double amount = unpaid;
            unpaid = 0;
            next = now + interval;
            return amount;
        }
        void reset() { end = last = next = 0; rate = unpaid = 0; }
    }

    /** Track the incoming burst independently for each hero in Guardian's radius. */
    static final class Pressure {
        private record Pulse(long time, double damage) {}
        private final ArrayDeque<Pulse> hits = new ArrayDeque<>();
        private double total;
        boolean threatened(long now, long window, double damage, double threshold, double remaining) {
            while (!hits.isEmpty() && now - hits.getFirst().time >= window) total -= hits.removeFirst().damage;
            boolean lethal = damage >= remaining;
            total += damage;
            if (!hits.isEmpty() && hits.getLast().time == now) damage += hits.removeLast().damage;
            hits.addLast(new Pulse(now, damage));
            return total >= threshold || lethal;
        }
    }

    static void percent(Gear g, StatBlock stats) {
        var resolve = g.effect(ResolveRunes.class);
        percent(stats, g.runes.has("conditioning") && g.room.age() >= CONDITION_AT, resolve.absorbed);
    }

    static void percent(StatBlock stats, boolean conditioned, int absorbed) {
        if (conditioned) {
            multiply(stats, "armor", 1.03);
            multiply(stats, "magic_resist", 1.03);
        }
        if (absorbed >= 120) multiply(stats, "health", 1.035);
    }

    private static void multiply(StatBlock stats, String key, double factor) {
        stats.put(new StatModifier(new SourceKey("match/runes/resolve"), new StatKey(key),
                StatModifier.Operation.MULTIPLY, factor));
    }

    @Override public void stats(Gear g, Map<String,Double> extra) {
        int hp = permanentHealth + growth(absorbed);
        if (hp > 0) extra.merge("health", (double) hp, Double::sum);
        conditioned = g.runes.has("conditioning") && g.room.age() >= CONDITION_AT;
        double defense = conditioned ? 8 : 0;
        if (withShield) defense += RuneEffects.scale(g, 1, 10);
        if (controlUntil > g.now) defense += RuneEffects.scale(g, 2, 10);
        if (defense > 0) {
            extra.merge("armor", defense, Double::sum);
            extra.merge("magic_resist", defense, Double::sum);
        }
    }

    void nearbyDeath(Gear g) {
        if (g.runes.has("overgrowth") && ++absorbed % 8 == 0) g.refresh();
    }

    void controlled(Gear g, double seconds) {
        if (!g.runes.has("unflinching") || seconds <= 0) return;
        if (controlUntil <= g.now) g.refresh();
        controlUntil = grace(g.now, controlUntil, g.ticks(seconds), g.ticks(2));
    }

    void shielded(Gear g, double amount) {
        if (!g.runes.has("shield_bash") || amount <= 0) return;
        var layers = ArenaShields.layers(g.p);
        if (layers.isEmpty()) return;
        var latest = layers.getLast();
        if (!latest.capacity()) return;
        bashLayer = latest.id;
        bashAmount = amount;
        if (!withShield) {
            withShield = true;
            g.refresh();
        }
    }

    private void checkShield(Gear g) {
        if (!withShield) return;
        boolean shield = false, armed = false;
        for (var layer : ArenaShields.layers(g.p)) if (layer.capacity() && layer.amount > layer.reserved) {
            shield = true;
            if (layer.id.equals(bashLayer)) armed = true;
        }
        if (!armed) bashLayer = null;
        if (!shield) {
            withShield = false;
            g.refresh();
        }
    }

    @Override public void tick(Gear g) {
        if (shockEnd > 0 && g.now >= shockEnd) {
            shockEnd = 0;
            double damage = shockDamage(RuneEffects.scale(g, 25, 120), g.bonus("health"));
            burst(g);
            for (var victim : g.enemies(g.p.position(), SHOCK_RADIUS)) g.damage(victim, damage, "magic");
        }
        if (g.runes.has(DEMOLISH) && g.ready(DEMOLISH)) updateTowers(g);
        if (!conditioned && g.runes.has("conditioning") && g.room.age() >= CONDITION_AT) g.refresh();
        checkShield(g);
        if (controlUntil > 0) {
            // A cleanse ends the CC early. Only the two-second grace period should remain.
            if (controlUntil > g.now + g.ticks(2) && CONTROL.stream().noneMatch(key -> ArenaStatuses.has(g.p, key)))
                controlUntil = g.now + g.ticks(2);
            if (controlUntil <= g.now) {
                controlUntil = 0;
                g.refresh();
            }
        }
        if (g.runes.has("second_wind")) {
            double healing = wind.payout(g.now, g.ticks(.5));
            if (healing > 0) g.heal(healing);
        }
        if (grasp.start >= 0 && g.now >= grasp.end) {
            grasp.reset();
            g.runes.clear(GRASP);
        } else if (grasp.start >= 0) showGrasp(g);
    }

    private void updateTowers(Gear g) {
        var p = g.p;
        int enemy = 1 - g.room.side(p);
        var nearby = p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(6, 8, 6),
                e -> MatchUnits.tower(e) && e.isAlive() && g.room.units().side(e) == enemy
                     && ArenaGeometry.centerInRange(p, e, 6, false));
        charging.keySet().removeIf(id -> nearby.stream().noneMatch(tower -> tower.getUUID().equals(id)));
        for (var tower : nearby) charging.putIfAbsent(tower.getUUID(), g.now);
    }

    @Override public double outgoing(Gear g, GearHit h, double amount) {
        if (!h.siege() || !h.basic() || !MatchUnits.tower(h.target()) || !g.runes.has(DEMOLISH) || !g.ready(DEMOLISH)) return amount;
        Long start = charging.get(h.target().getUUID());
        if (!towerReady(start, g.now, g.ticks(3), ArenaGeometry.centerInRange(g.p, h.target(), 6, false))) return amount;
        charging.clear();
        g.cd(DEMOLISH, 45);
        // Use the original siege hit so both plating and the no-minion protection see the bonus.
        return amount + towerBonus(g.hp());
    }

    @Override public void hit(Gear g, GearHit h, double dealt) {
        if (dealt <= 0 || h.siege() || h.proc()) return;
        boolean heroAttack = h.hero() && h.basic();
        if (h.basic() && bashLayer != null) {
            checkShield(g);
            if (bashLayer != null) {
                bashLayer = null;
                g.runes.adaptive(g, h.target(), bash(RuneEffects.scale(g, 5, 30), g.bonus("health"), bashAmount));
            }
        }
        if (g.runes.has(GRASP)) {
            boolean consume = grasp.contact(g.now, g.ticks(4), g.ticks(5), heroAttack);
            if (consume) {
                double hp = g.hp();
                boolean ranged = g.ranged();
                permanentHealth += graspHealth(ranged);
                g.refresh();
                g.heal(graspHeal(ranged, hp));
                g.damage(h.target(), graspDamage(ranged, hp), "magic");
            }
            showGrasp(g);
        }
    }

    private void showGrasp(Gear g) {
        int stacks = Math.clamp((g.now - grasp.start) / g.ticks(1), 1, 4);
        g.runes.display(g, GRASP, stacks, (grasp.end - g.now) / (double) g.ticks(1));
    }

    @Override public void hurt(Gear g, GearHit h, double dealt) {
        if (dealt <= 0) return;
        if (g.runes.has(GRASP)) {
            grasp.contact(g.now, g.ticks(4), g.ticks(5), false);
            showGrasp(g);
        }
        if (h.source() == null || h.source() == g.p) return;
        if (g.runes.has("second_wind"))
            wind.renew(g.now, g.ticks(10), g.ticks(.5), g.hp() - g.p.getHealth());
        if (g.runes.has(PLATING) && g.ready(PLATING)) {
            plates.arm(h.source().getUUID(), g.now + g.ticks(1.5));
            g.cd(PLATING, 55);
        }
    }

    @Override public double mitigated(Gear g, GearHit h, double amount) {
        if (h.source() == null || h.proc() || h.periodic() || plates.charges == 0) return amount;
        return plates.protect(h.source().getUUID(), g.now, amount, RuneEffects.scale(g, 30, 60));
    }

    @Override public void control(Gear g, ServerPlayer target, String status) {
        if (g.runes.has(AFTERSHOCK) && immobilizes(status) && g.ready(AFTERSHOCK)) {
            g.cd(AFTERSHOCK, 20);
            shockEnd = g.now + g.ticks(2.5);
            double cap = RuneEffects.scale(g, 80, 150);
            for (String stat : new String[]{"armor", "magic_resist"})
                g.bonus(AFTERSHOCK, stat, resist(g.bonus(stat), cap), 2.5);
            g.runes.display(g, AFTERSHOCK, 1, 2.5);
        }
        if (g.runes.has(FONT) && fontTrigger(status) && g.ready(FONT)) {
            g.cd(FONT, 20);
            double heal = RuneEffects.scale(g, 10, 50) * (g.ranged() ? .7 : 1);
            g.heal(heal);
            g.allies(8.5).stream().filter(ally -> ally != g.p)
                    .min(Comparator.comparingDouble(ServerPlayer::getHealth))
                    .ifPresent(ally -> ArenaServer.heal(g.p, ally, heal));
        }
    }

    @Override public double incoming(Gear g, GearHit h, double amount) {
        if (amount <= 0 || !h.hero() || h.source() == g.p) return amount;
        // Any ally in range can own Guardian, even if the victim has a different keystone.
        ServerPlayer closest = null;
        double best = Double.POSITIVE_INFINITY;
        for (var ally : g.allies(GUARD_RANGE)) {
            if (ally == g.p) continue;
            double distance = ArenaGeometry.centerDistanceSqr(g.p, ally);
            if (distance < best) { best = distance; closest = ally; }
            Gear partner = SeasonGear.get(ally);
            if (partner != null && partner.runes.has(GUARDIAN))
                partner.effect(ResolveRunes.class).guard(partner, g.p, g.p, amount);
        }
        if (closest != null && g.runes.has(GUARDIAN)) guard(g, closest, g.p, amount);
        return amount;
    }

    private void guard(Gear owner, ServerPlayer ally, ServerPlayer victim, double incoming) {
        if (!owner.ready(GUARDIAN) || owner.stasisEnd > owner.now) return;
        var danger = pressure.computeIfAbsent(victim.getUUID(), ignored -> new Pressure());
        if (!danger.threatened(owner.now, owner.ticks(2.5), incoming, RuneEffects.scale(owner, 90, 250),
                victim.getHealth() + ArenaStatuses.shieldAmount(victim))) return;
        pressure.clear();
        owner.cd(GUARDIAN, RuneEffects.scale(owner, 90, 40));
        double amount = ward(RuneEffects.scale(owner, 45, 120), owner.ap(), owner.bonus("health"));
        String id = "guardian/" + owner.p.getUUID();
        owner.shield(owner.p, id, amount, 1.5);
        owner.shield(ally, id, amount, 1.5);
        owner.runes.display(owner, GUARDIAN, 1, 1.5);
    }

    private void burst(Gear g) {
        var pos = g.p.position().add(0, .18, 0);
        for (var viewer : g.room.players()) {
            if (MatchBot.isBot(viewer) || viewer.level() != g.p.level() || viewer.distanceToSqr(pos) > 32 * 32
                    || viewer != g.p && !CombatVision.entity(viewer, g.p)) continue;
            g.room.level().sendParticles(viewer, ParticleTypes.HAPPY_VILLAGER, false, false,
                    pos.x, pos.y, pos.z, 16, 1.5, .08, 1.5, .04);
        }
    }

    @Override public void death(Gear g, ServerPlayer killer) {
        grasp.reset();
        wind.reset();
        pressure.clear();
        charging.clear();
        plates.charges = 0;
        if (withShield || controlUntil > 0) g.refresh();
        withShield = false;
        bashLayer = null;
        shockEnd = controlUntil = 0;
        g.bonus(AFTERSHOCK, "armor", 0, 0);
        g.bonus(AFTERSHOCK, "magic_resist", 0, 0);
    }
}
