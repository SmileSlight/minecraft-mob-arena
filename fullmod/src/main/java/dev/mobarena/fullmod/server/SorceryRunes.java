package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.ArenaCatalog;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** One rune page in one match. Short cooldowns use the paused combat clock, long milestones the room clock. */
final class SorceryRunes implements GearEffect {
    private static final double COMET_SECONDS = .825;
    private static final double COMET_RADIUS = 1.4;
    private static final int TEN_MINUTES = 600 * 20;

    private record Flight(Vec3 start, Vec3 end, long launch, long land, double damage) {}
    private record Burn(ServerPlayer target, long at, double damage) {}
    private Flight comet;
    private Flight returning;
    private Burn scorch;
    private long aeryReady, cometReady, phaseReady, orbReady, scorchReady;
    private final Map<UUID, Combo> phaseHits = new HashMap<>();
    private final Manaflow mana = new Manaflow();
    private boolean inRiver, focused;
    private int stormPeriod;

    /** A three-hit rolling window per enemy. Older contacts expire without losing the next one. */
    static final class Combo {
        private long older = Long.MIN_VALUE, newer = Long.MIN_VALUE;
        boolean add(long now, long window) {
            if (older >= now - window) return true;
            older = newer;
            newer = now;
            return false;
        }
    }

    static final class Manaflow {
        private int stacks;
        private long ready;
        boolean stack(long now, long second) {
            if (now < ready || stacks >= 10) return false;
            ready = now + (++stacks == 10 ? 5 : 15) * second;
            return true;
        }
        int bonus() { return stacks * 25; }
        double restore(long now, long second, double missing) {
            if (stacks < 10 || now < ready) return 0;
            ready = now + 5 * second;
            return .01 * Math.max(0, missing);
        }
    }

    static boolean area(JsonObject skill) {
        if (skill == null) return false;
        // Some ultimates resolve an area after a single-target hit or without a generic area.
        for (var effect : arr(skill, "effects")) {
            if (!effect.isJsonObject()) continue;
            switch (str(effect.getAsJsonObject(), "type", "")) {
                case "dragon_perch_cataclysm", "chain_damage", "frost_tendril_spread",
                        "piercing_barrage_buff", "magic_box_fate_call" -> { return true; }
            }
        }
        JsonObject area = obj(skill, "area");
        if (!area.isEmpty()) {
            if (bool(area, "lockedTargetOnly", false) || integer(area, "maxTargets", 2) <= 1) return false;
            if (bool(area, "consumeOnHit", false) && integer(obj(area, "projectile"), "penetration", 0) <= 0)
                return false;
            return true;
        }
        return false;
    }

    static double axiomMultiplier(JsonObject skill) {
        return integer(skill, "slot", 0) == 4 ? area(skill) ? 1.09 : 1.14 : 1;
    }

    @Override public double outgoing(Gear g, GearHit hit, double amount) {
        if (!hit.spell() || !g.runes.has("axiom")) return amount;
        return amount * axiomMultiplier(ArenaCatalog.snapshot().skill(ArenaServer.heroId(g.p), hit.skill()));
    }

    static double arcane(double base, double bonusAd, double ap) {
        return base + .10 * Math.max(0, bonusAd) + .05 * ap;
    }

    static double orb(double base, double bonusAd, double ap) {
        return base + .15 * Math.max(0, bonusAd) + .10 * ap;
    }

    static boolean needsOrb(double current, double maximum, double projectedLoss) {
        return current > 0 && projectedLoss > 0 && current - projectedLoss < maximum * .30;
    }

    @Override public double incoming(Gear g, GearHit hit, double amount) {
        if (g.now >= orbReady && g.runes.has("null_orb") && "magic".equals(hit.kind())
                && needsOrb(g.p.getHealth(), g.hp(), FighterGear.projectedLoss(g, hit, amount))) {
            // Reserve the shield before the triggering impact itself is reconciled.
            double shield = orb(g.runes.scale(g, 40, 120), g.bonus("attack_damage"), g.ap());
            if (ArenaStatuses.shield(g.p, g.p, shield, 80, "timed", 0, 0, g.now, "",
                    "null_orb", "magic", "replace", false)) {
                orbReady = g.now + g.ticks(60);
                particles(g, g.p.getBoundingBox().getCenter(), ParticleTypes.WITCH, 9, .35);
            }
        }
        return amount;
    }

    static double returnSeconds(double distance) {
        return 2 + Math.clamp(distance / 5, 0, 3);
    }

    private void launchAery(Gear g, ServerPlayer target, boolean protect) {
        if (!g.runes.has("aery") || g.now < aeryReady) return;
        double duration = returnSeconds(Math.sqrt(ArenaGeometry.centerDistanceSqr(g.p, target)));
        double amount = arcane(protect ? g.runes.scale(g, 30, 100) : g.runes.scale(g, 10, 50),
                g.bonus("attack_damage"), g.ap());
        var point = target.getBoundingBox().getCenter();
        aeryReady = g.now + g.ticks(duration);
        returning = new Flight(point, null, g.now + g.ticks(1), aeryReady, 0);
        g.runes.display(g, "aery", 1, duration);
        particles(g, point, ParticleTypes.END_ROD, 7, .2);
        if (protect) g.shield(target, "aery", amount, 2);
        else g.runes.adaptive(g, target, amount);
    }

    @Override public void aid(Gear g, ServerPlayer target, double amount, boolean shield) {
        if (amount > 0 && target != g.p) launchAery(g, target, true);
    }

    static long shortenComet(long remaining, boolean periodic, boolean area) {
        int keep = periodic ? 95 : area ? 90 : 80;
        return Math.ceilDiv(Math.max(0, remaining) * keep, 100);
    }

    private void comet(Gear g, GearHit hit) {
        if (g.now < cometReady) {
            var skill = ArenaCatalog.snapshot().skill(ArenaServer.heroId(g.p), hit.skill());
            cometReady = g.now + shortenComet(cometReady - g.now, hit.periodic(), area(skill));
            return;
        }
        if (comet != null) return;
        double damage = arcane(g.runes.scale(g, 30, 130), g.bonus("attack_damage"), g.ap());
        var landing = hit.target().position().add(0, .1, 0);
        comet = new Flight(g.p.getBoundingBox().getCenter(), landing, g.now, g.now + g.ticks(COMET_SECONDS), damage);
        cometReady = g.now + g.ticks(g.runes.scale(g, 20, 8));
        g.runes.display(g, "comet", 1, COMET_SECONDS);
        particles(g, landing, ParticleTypes.ENCHANT, 6, COMET_RADIUS * .4);
    }

    @Override public void hit(Gear g, GearHit hit, double dealt) {
        if (dealt <= 0 || hit.proc() || !(hit.target() instanceof ServerPlayer target) ||
                g.room.side(target) != 1 - g.room.side(g.p)) return;
        if (g.runes.has("phase") && g.now >= phaseReady && g.runes.independent(g, hit)
                && phaseHits.computeIfAbsent(target.getUUID(), ignored -> new Combo()).add(g.now, g.ticks(3))) {
            phaseHits.clear();
            phaseReady = g.now + g.ticks(g.runes.scale(g, 30, 10));
            g.bonus("phase", "move_speed", g.ranged() ? g.runes.scale(g, .15, .40) : g.runes.scale(g, .25, .50), 3);
            g.bonus("phase", "slow_resist", .75, 3);
            g.runes.display(g, "phase", 1, 3);
            particles(g, g.p.position().add(0, .3, 0), ParticleTypes.ELECTRIC_SPARK, 9, .25);
        }
        if (hit.spell()) {
            if (g.runes.has("comet")) comet(g, hit);
            if (g.runes.has("manaflow") && manaHero(g) && mana.stack(g.now, g.ticks(1))) g.refresh();
            if (g.runes.has("scorch") && g.now >= scorchReady) {
                scorch = new Burn(target, g.now + g.ticks(1), g.runes.scale(g, 20, 40));
                scorchReady = g.now + g.ticks(10);
            }
        }
        if (target.isAlive() && !MatchParticipant.waiting(target)) launchAery(g, target, false);
    }

    static double cloakSpeed(int seconds) {
        return seconds < 100 ? .12 : seconds < 250 ? .22 : .32;
    }

    void summoned(Gear g, String id, int baseSeconds) {
        if (!g.runes.has("nimbus")) return;
        g.bonus("nimbus", "move_speed", cloakSpeed(baseSeconds), 2);
        g.bonus("nimbus", "ghost", 1, 2);
    }

    static int transcendenceHaste(int level) {
        return level >= 8 ? 10 : level >= 5 ? 5 : 0;
    }

    @Override public void takedown(Gear g, ServerPlayer victim, boolean assist) {
        boolean basic = g.runes.has("transcendence") && g.level() >= 11;
        boolean ultimate = g.runes.has("axiom");
        if (!basic && !ultimate) return;
        ArenaCombat combat = ArenaServer.combat(g.p);
        if (combat == null) return;
        var skills = combat.skills();
        for (int slot = 0; slot < 4; slot++) {
            if (!(slot == 3 ? ultimate : basic)) continue;
            String id = skills.activeSkill(slot);
            if (id != null) skills.reduceCooldown(id, 0, slot == 3 ? .07 : .20, g.now);
        }
    }

    static double gathering(int periods, boolean ap) {
        double force = 4d * periods * (periods + 1);
        return ap ? force : Math.round(force * .6);
    }

    static double amplifiedSpeed(double value) { return value > 0 ? value * 1.07 : value; }

    static void celerity(Map<String, Double> stats) {
        stats.computeIfPresent("flat_move_speed", (key, value) -> amplifiedSpeed(value));
        stats.compute("move_speed", (key, value) -> .01 + (value == null ? 0 : amplifiedSpeed(value)));
    }

    private static boolean manaHero(Gear g) {
        return "mana".equals(str(obj(ArenaServer.definition(g.p), "resource"), "type", ""));
    }

    private static boolean river(Gear g) {
        return !g.room.map().singleLane() && g.room.map().river(g.p.getX(), g.p.getZ());
    }

    void addMana(Gear g, Map<String, Double> extra) {
        if (mana.bonus() != 0 && g.runes.has("manaflow") && manaHero(g)) extra.merge("mana", (double)mana.bonus(), Double::sum);
    }
    @Override public void stats(Gear g, Map<String, Double> extra) {
        if (g.runes.has("transcendence")) extra.merge("ability_haste", (double)transcendenceHaste(g.level()), Double::sum);
        if (g.runes.has("focus") && (focused = g.p.getHealth() > .70 * g.hp()))
            g.runes.adaptive(g, extra, g.runes.scale(g, 3, 30));
        if (g.runes.has("waterwalking") && (inRiver = river(g))) {
            extra.merge("flat_move_speed", 10d, Double::sum);
            g.runes.adaptive(g, extra, g.runes.scale(g, 10, 30));
        }
        if (g.runes.has("gathering")) {
            stormPeriod = g.room.age() / TEN_MINUTES;
            boolean ap = g.runes.prefersAp(g);
            extra.merge(ap ? "ability_power" : "attack_damage", gathering(stormPeriod, ap), Double::sum);
        }
        if (g.runes.has("celerity")) celerity(extra);
    }

    @Override public void tick(Gear g) {
        if (g.runes.has("waterwalking") && inRiver != river(g)
                || g.runes.has("focus") && focused != (g.p.getHealth() > .70 * g.hp())
                || g.runes.has("gathering") && stormPeriod != g.room.age() / TEN_MINUTES) g.refresh();
        if (mana.bonus() == 250) {
            var combat = ArenaServer.combat(g.p);
            if (combat != null) {
                double amount = mana.restore(g.now, g.ticks(1), combat.maximumResource() - combat.resource());
                if (amount > 0) g.mana(amount);
            }
        }
        if (returning != null && g.now >= returning.launch) {
            if (g.now >= returning.land) returning = null;
            else if ((g.room.age() & 1) == 0) particles(g, arc(returning.start,
                    g.p.getBoundingBox().getCenter(), returning.launch, returning.land, g.now),
                    ParticleTypes.END_ROD, 1, .02);
        }
        if (comet != null) {
            if (g.now < comet.land) particles(g, arc(comet.start, comet.end, comet.launch, comet.land, g.now),
                    ParticleTypes.ELECTRIC_SPARK, 3, .055);
            else {
                var strike = comet;
                comet = null;
                particles(g, strike.end, ParticleTypes.SOUL_FIRE_FLAME, 14, COMET_RADIUS * .35);
                // Resolve against the original landing point so moving out really dodges it.
                for (var target : g.enemies(strike.end, COMET_RADIUS)) g.runes.adaptive(g, target, strike.damage);
            }
        }
        if (scorch != null && g.now >= scorch.at) {
            var burn = scorch;
            scorch = null;
            if (!burn.target.isRemoved() && burn.target.level() == g.p.level() && burn.target.isAlive()
                    && !MatchParticipant.waiting(burn.target) && g.room.side(burn.target) == 1 - g.room.side(g.p)
                    && g.damage(burn.target, burn.damage, "magic"))
                particles(g, burn.target, burn.target.getBoundingBox().getCenter(), ParticleTypes.FLAME, 7, .25);
        }
    }

    static Vec3 arc(Vec3 start, Vec3 end, long launch, long land, long now) {
        double t = Math.clamp((now - launch) / (double)Math.max(1L, land - launch), 0, 1);
        return start.lerp(end, t).add(0, 8 * t * (1 - t), 0);
    }

    private static void particles(Gear g, Vec3 at, SimpleParticleType type, int count, double spread) {
        particles(g, g.p, at, type, count, spread);
    }

    private static void particles(Gear g, ServerPlayer actor, Vec3 at, SimpleParticleType type, int count, double spread) {
        for (var viewer : g.room.humans()) {
            if (viewer.distanceToSqr(at) > 32 * 32 || !MatchVision.allowEffect(viewer, actor.getId(), at)) continue;
            g.room.level().sendParticles(viewer, type, false, false, at.x, at.y, at.z,
                    count, spread, spread, spread, .018);
        }
    }

    @Override public void death(Gear g, ServerPlayer killer) {
        phaseHits.clear();
        returning = comet = null;
        scorch = null;
        g.bonus("phase", "move_speed", 0, 0);
        g.bonus("phase", "slow_resist", 0, 0);
        g.bonus("nimbus", "move_speed", 0, 0);
        g.bonus("nimbus", "ghost", 0, 0);
    }
}
