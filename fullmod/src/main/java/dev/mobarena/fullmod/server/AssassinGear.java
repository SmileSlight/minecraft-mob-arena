package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.engine.EngineClock;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** One player's assassin effects. Edge of Night uses the shared spell-shield/refresh path. */
final class AssassinGear implements GearEffect {
    private static final String ECLIPSE = "eclipse", AXIOM = "axiom", SERPENT = "serpent", PROFANE = "profane",
            UMBRAL = "umbral", OPPORTUNITY = "opportunity", VOLTAIC = "voltaic", HUBRIS = "hubris",
            YOUMUU = "youmuu", LETHALITY = "armor_penetration", MOVE = "move_speed", AD = "attack_damage";
    private final EclipseMarks eclipse = new EclipseMarks();
    private final Map<UUID, Long> axiom = new HashMap<>();
    private final ShieldReaver reaver = new ShieldReaver();
    private final Preparation preparation = new Preparation();
    private int statues;
    private double energy;
    private Vec3 previous;
    private long hasteUntil, statueUntil, sweepUntil;

    // The cast counter belongs to the skill, not the target. One cast can hit multiple champions,
    // but extra projectiles from it cannot count as a second independent attack on one champion.
    static final class EclipseMarks {
        private record Mark(String skill, long cast, long at) {}
        private final Map<UUID, Mark> first = new HashMap<>();
        private final Map<String, Long> casts = new HashMap<>();
        void cast(String id) { casts.merge(id, 1L, Long::sum); }
        void clear() { first.clear(); casts.clear(); }
        boolean trigger(UUID target, boolean basic, String id, long now, long window) {
            String skill = basic ? "" : (id == null || id.isEmpty() ? "spell" : id);
            long cast = basic ? now : casts.getOrDefault(skill, 0L);
            Mark old = first.get(target);
            if (old == null || !recent(old.at, now, window)) {
                first.put(target, new Mark(skill, cast, now));
                return false;
            }
            if (skill.equals(old.skill) && cast == old.cast) return false;
            first.clear();
            return true;
        }
    }

    // Track the debuff on its recipient. Repeated hits only extend it. If a second assassin
    // supplies a stronger cut, multiply by the ratio, never stack two full reductions.
    static final class ShieldReaver {
        private long meleeUntil, rangedUntil;
        double scale(long now) { return now < meleeUntil ? .50 : now < rangedUntil ? .65 : 1; }
        void clear() { meleeUntil = rangedUntil = 0; }
        double apply(boolean ranged, long now, long duration) {
            double before = scale(now);
            if (ranged) rangedUntil = now + duration;
            else meleeUntil = now + duration;
            return 1 - scale(now) / before;
        }
    }

    static double shieldScale(LivingEntity target) {
        if (!(target instanceof ServerPlayer p)) return 1;
        Gear targetGear = SeasonGear.get(p);
        return targetGear == null ? 1 : targetGear.effect(AssassinGear.class).reaver.scale(ArenaServer.now(p));
    }

    static double cut(ArenaShields.Layer layer, double reduction) {
        if (!layer.capacity() || reduction <= 0) return 0;
        double taken = Math.max(0, layer.amount - layer.reserved) * reduction;
        layer.amount -= taken;
        return taken;
    }

    private static void weaken(Gear g, ServerPlayer victim) {
        Gear targetGear = SeasonGear.get(victim);
        if (targetGear == null) return;
        double loss = targetGear.effect(AssassinGear.class).reaver.apply(g.ranged(), g.now, g.ticks(3));
        if (loss <= 0) return;
        for (var layer : ArenaShields.layers(victim)) {
            double taken = cut(layer, loss);
            if (taken > 0) ArenaHitFeedback.shield(g.p, victim, layer.type.key, taken, false, false);
        }
    }

    static final class Preparation {
        private boolean armed;
        private long until;
        void clear() { armed = false; until = 0; }
        boolean update(boolean inCombat, long now, long grace) {
            if (!inCombat) armed = true;
            else if (armed) { armed = false; until = now + grace; }
            return armed || now < until;
        }
    }

    static boolean recent(long hit, long now, long window) { return hit >= 0 && now >= hit && now - hit <= window; }
    static double eclipseDamage(boolean ranged, double max) { return (ranged ? .04 : .06) * max; }
    static double eclipseShield(double bonus) { return 160 + .40 * Math.max(0, bonus); }
    static double cleave(boolean ranged, double ad) { return (ranged ? .20 : .40) * ad; }
    static double activeDamage(double ad, boolean low) { return low ? ad : .80 * ad; }
    static double rush(long left, long duration) { return 200d / 340 * Math.clamp((double)left / duration, 0, 1); }
    static double glory(int statues) { return 15 + 2d * statues; }
    static double charge(double old, double distance, boolean accelerated, boolean attack) {
        double gain = distance > 0 && distance <= 6 ? distance / .24 * (accelerated ? 1.75 : 1) : 0;
        return Math.min(100, old + gain + (attack ? 6 : 0));
    }
    static long refundTicks(int total, double lethality) {
        return Math.round(total * Math.min(1, .15 + .0015 * Math.max(0, lethality)));
    }

    private static void refundUltimate(Gear g) {
        var combat = ArenaServer.combat(g.p);
        if (combat == null) return;
        var skills = combat.skills();
        String id = skills.activeSkill(3);
        if (id == null) return;
        var skill = ArenaJson.obj(ArenaJson.obj(ArenaServer.definition(g.p), "skills"), id);
        int hz = EngineClock.targetTps();
        int total = SkillValues.cooldownTicks(skill, ArenaServer.rank(g.p, 3), g.stat("ability_haste"), hz);
        long ticks = refundTicks(total, g.stat(LETHALITY));
        // Pass absolute seconds: reduceCooldown's percentage parameter scales the remaining CD.
        if (ticks > 0) skills.reduceCooldown(id, (double)ticks / hz, 0, g.now);
    }

    @Override public void equip(Gear g, String id, boolean worn) {
        if (worn) return;
        switch (id) {
            case ECLIPSE -> eclipse.clear();
            case AXIOM -> axiom.clear();
            case VOLTAIC -> { previous = null; energy = 0; }
            case OPPORTUNITY -> {
                preparation.clear();
                hasteUntil = 0;
                g.bonus(OPPORTUNITY, LETHALITY, 0, 0);
                g.bonus(OPPORTUNITY, MOVE, 0, 0);
            }
            case HUBRIS -> { statueUntil = 0; g.bonus(HUBRIS, AD, 0, 0); }
            case YOUMUU -> g.bonus("youmuu_roam", MOVE, 0, 0);
            case UMBRAL -> sweepUntil = 0;
            default -> {}
        }
    }

    @Override public void death(Gear g, ServerPlayer killer) {
        eclipse.clear();
        preparation.clear();
        reaver.clear();
        previous = null;
        energy = 0;
        sweepUntil = hasteUntil = 0;
        // Axiom can refund through an assist after death. Statues persist for the match.
    }

    @Override public void tick(Gear g) {
        if (g.has(YOUMUU)) g.bonus("youmuu_roam", MOVE, g.inCombat(5) ? 0 : 20d / 340, .1);
        if (g.has(OPPORTUNITY)) {
            boolean prepared = preparation.update(g.inCombat(8), g.now, g.ticks(3));
            g.bonus(OPPORTUNITY, LETHALITY, prepared ? (g.ranged() ? 7 : 11) : 0, .1);
            if (hasteUntil > g.now) g.bonus(OPPORTUNITY, MOVE, rush(hasteUntil - g.now, g.ticks(1.5)), .05);
        }
        if (g.has(VOLTAIC)) {
            Vec3 at = g.p.position();
            if (previous != null && energy < 100) {
                double moved = previous.subtract(at).horizontalDistance();
                boolean fast = moved > .7 || ServerMotion.active(g.p) || ArenaStatuses.has(g.p, "camouflage")
                        || ArenaStatuses.has(g.p, "invisible");
                energy = charge(energy, moved, fast, false);
            }
            previous = at;
        }
        if (g.has(UMBRAL)) {
            var vision = g.room.vision();
            if (g.now < sweepUntil) vision.sweep(g.p, true);
            else if (g.ready(UMBRAL) && vision.sweep(g.p, false)) {
                g.cd(UMBRAL, 50);
                sweepUntil = g.now + g.ticks(8);
                vision.sweep(g.p, true);
            }
        }
    }

    @Override public void cast(Gear g, String skill, int slot) {
        if (g.has(ECLIPSE)) eclipse.cast(skill);
    }

    @Override public double outgoing(Gear g, GearHit h, double amount) {
        if (amount > 0 && !h.siege() && !h.proc() && h.hero() && h.target() instanceof ServerPlayer victim) {
            // A lethal hit can settle takedowns inside hurtServer before the post-damage callback.
            if (g.has(AXIOM)) axiom.put(victim.getUUID(), g.now);
            if (g.has(SERPENT)) weaken(g, victim);
        }
        return amount;
    }

    private static boolean low(LivingEntity target) { return target.getHealth() < .5 * target.getMaxHealth(); }
    private static boolean alive(LivingEntity target) {
        return target.isAlive() && !target.isRemoved() && !(target instanceof ServerPlayer p && MatchParticipant.waiting(p));
    }

    @Override public void hit(Gear g, GearHit h, double dealt) {
        if (dealt <= 0 || h.siege() || h.proc()) return;
        LivingEntity victim = h.target();
        if (g.has("serylda") && h.spell() && alive(victim) && low(victim)) g.buff(victim, "slow", .3, 1);
        if (g.has(ECLIPSE) && h.hero() && !h.periodic() && g.ready(ECLIPSE)
                && eclipse.trigger(victim.getUUID(), h.basic(), h.skill(), g.now, g.ticks(1.5))) {
            g.cd(ECLIPSE, 6);
            g.shield(g.p, ECLIPSE, eclipseShield(g.bonus(AD)), 2);
            if (alive(victim)) g.damage(victim, eclipseDamage(g.ranged(), victim.getMaxHealth()), "physical");
        }
        if (!h.basic() || h.periodic()) return;
        if (g.has(VOLTAIC)) {
            if (energy < 100) energy = charge(energy, 0, false, true);
            else {
                energy = 0;
                if (alive(victim)) {
                    g.damage(victim, 100, "physical");
                    if (alive(victim)) g.buff(victim, "slow", .99, .75);
                }
            }
        }
        if (g.has(PROFANE)) {
            double damage = cleave(g.ranged(), g.ad());
            for (var other : g.enemies(victim.position(), 3.5))
                if (other != victim && alive(other)) g.damage(other, damage, "physical");
        }
    }

    @Override public boolean active(Gear g, String id) {
        if (!g.has(id)) return false;
        if (YOUMUU.equals(id)) {
            g.bonus(YOUMUU, MOVE, .20, 6);
            g.buff(g.p, "void_phase_v18", 1, 6);
            return true;
        }
        if (!PROFANE.equals(id)) return false;
        double ad = g.ad();
        for (var enemy : g.enemies(g.p.position(), 4.5))
            g.damage(enemy, activeDamage(ad, low(enemy)), "physical");
        return true;
    }

    @Override public void takedown(Gear g, ServerPlayer victim, boolean assist) {
        Long last = axiom.remove(victim.getUUID());
        if (g.has(AXIOM) && last != null && recent(last, g.now, g.ticks(3))) refundUltimate(g);
        if (g.has(OPPORTUNITY)) {
            hasteUntil = g.now + g.ticks(1.5);
            g.bonus(OPPORTUNITY, MOVE, 200d / 340, .05);
        }
        if (g.has(HUBRIS)) {
            statueUntil = g.now + g.ticks(90);
            g.bonus(HUBRIS, AD, glory(++statues), 90);
        }
    }

    @Override public void describe(Gear g, JsonObject out) {
        if (g.has(VOLTAIC)) out.addProperty(VOLTAIC, "盈能 " + (int)energy + "/100");
        if (g.has(HUBRIS)) out.addProperty(HUBRIS, "雕像 " + statues + (statueUntil > g.now ? " · 攻击力 +" + (int)glory(statues) : ""));
        if (g.has(UMBRAL)) out.addProperty(UMBRAL, sweepUntil > g.now ? "正在探测" : g.ready(UMBRAL) ? "探测就绪" : "探测冷却中");
        if (g.has(ECLIPSE)) out.addProperty(ECLIPSE, g.ready(ECLIPSE) ? "星蚀就绪" : "星蚀冷却中");
    }
}
