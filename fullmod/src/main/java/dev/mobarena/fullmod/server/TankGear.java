package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** One instance per player per match. All deadlines use the room's pause-aware gear clock.
 * Spirit Visage and Dead Man's slow resistance live in the shared received-benefit pipeline. */
final class TankGear implements GearEffect {
    private static final String HEART = "heartsteel", FIRE = "sunfire", RADIANCE = "radiance",
            THORNS = "thornmail", RANDUIN = "randuin", FROZEN = "frozen_heart", FORCE = "force_nature",
            KAENIC = "kaenic", DESPAIR = "despair", JAKSHO = "jaksho", WARMOG = "warmog",
            DEADMAN = "deadman", ABYSSAL = "abyssal", WINTER = "fimbulwinter";
    private static final Set<String> WINTER_CONTROL = Set.of("slow", "root", "tether", "grounded", "stun",
            "suppression", "airborne", "grab", "charm", "fear", "taunt", "sleep");
    private static final double AURA = 7, BURN_RADIUS = 3.25;
    private final Map<UUID, Long> chargeSince = new HashMap<>();
    private double steelHealth, momentum;
    private Vec3 previous;
    private long lastFight = -1, nextBurn, nextDrain = -1, nextRegen, nextAura;
    private long natureUntil, magicShieldAt, jakshoSince = -1;
    private int natureStacks;
    private boolean fortified;
    private double jakArmor, jakResist;

    static double steelDamage(double itemHealth) { return 70 + .06 * Math.max(0, itemHealth); }
    static double sunfireDamage(double bonusHealth, boolean minionOrMonster) {
        return (20 + .01 * Math.max(0, bonusHealth)) * (minionOrMonster ? 1.5 : 1);
    }
    static double radianceDamage(double bonusHealth, boolean kill) {
        return (kill ? 20 : 15) + (kill ? .035 : .01) * Math.max(0, bonusHealth);
    }
    static double drainDamage(int level, double bonusHealth) {
        return 30 + 20 * (Math.clamp(level, 1, 18) - 1) / 17.0 + .03 * Math.max(0, bonusHealth);
    }
    static double winterShield(int level, double mana, int nearby) {
        double base = 100 + 80 * (Math.clamp(level, 1, 18) - 1) / 17.0 + .045 * Math.max(0, mana);
        return base * (1 + .8 * Math.max(0, nearby - 1));
    }
    static double advance(double prior, double distance) {
        // Twelve and a half blocks to fully charge. Teleports and respawns earn no momentum.
        return distance > 0 && distance <= 2 ? Math.min(100, prior + distance * 8) : prior;
    }
    static boolean charged(long since, long now, long required) {
        return since >= 0 && now - since >= required;
    }
    static double resistanceBonus(double totalBonus, double previousBoost) {
        return .30 * Math.max(0, totalBonus - previousBoost);
    }
    static double criticalDamage(double amount, boolean critical) { return critical ? .70 * amount : amount; }
    static int nextNature(int stacks, long until, long now) { return Math.min(8, now >= until ? 1 : stacks + 1); }
    static double thorns(double armor) { return 20 + .1 * Math.max(0, armor); }
    static double winterHealth(double mana) { return Math.max(0, mana) * .15; }
    static double warmogHealing(double bonusHealth, double maximum, boolean fighting) {
        return !fighting && bonusHealth >= 2000 ? .025 * maximum : 0;
    }
    static boolean winterTrigger(String status) { return status != null && WINTER_CONTROL.contains(status); }

    @Override public void equip(Gear g, String id, boolean worn) {
        switch (id) {
            case HEART -> chargeSince.clear();
            case DEADMAN -> {
                momentum = 0;
                previous = null;
                if (!worn) g.bonus(DEADMAN, "move_speed", 0, 0);
            }
            case JAKSHO -> {
                jakshoSince = -1;
                fortified = false;
                jakArmor = jakResist = 0;
            }
            case FORCE -> {
                natureStacks = 0;
                natureUntil = 0;
                if (!worn) {
                    g.bonus(FORCE, "magic_resist", 0, 0);
                    g.bonus(FORCE, "move_speed", 0, 0);
                }
            }
            case KAENIC -> {
                if (worn) magicShieldAt = g.now + g.ticks(15);
                else {
                    for (var layer : ArenaShields.layers(g.p))
                        if (layer.source == g.p && KAENIC.equals(layer.key)) layer.amount = 0;
                    ArenaShields.layers(g.p); // Prune just the spent capacity and refresh its presentation.
                }
            }
            case FIRE, RADIANCE -> {
                if (worn && nextBurn <= g.now) nextBurn = g.now + g.ticks(1);
            }
            case WARMOG -> nextRegen = g.now + g.ticks(8);
            case DESPAIR -> nextDrain = -1;
            default -> {}
        }
    }

    @Override public void death(Gear g, ServerPlayer killer) {
        chargeSince.clear();
        momentum = 0;
        previous = null;
        natureStacks = 0;
        natureUntil = 0;
        lastFight = jakshoSince = nextDrain = -1;
        jakArmor = jakResist = 0;
        fortified = false;
        magicShieldAt = g.now + g.ticks(15);
        nextRegen = g.now + g.ticks(8);
        nextBurn = g.now + g.ticks(1);
    }

    @Override public void stats(Gear g, Map<String, Double> extra) {
        if (steelHealth > 0) extra.merge("health", steelHealth, Double::sum);
        if (g.has(WINTER)) extra.merge("health", winterHealth(g.bonus("mana")), Double::sum);
        if (fortified && g.has(JAKSHO)) {
            extra.merge("armor", jakArmor, Double::sum);
            extra.merge("magic_resist", jakResist, Double::sum);
        }
    }

    @Override public void tick(Gear g) {
        if (g.has(HEART) || g.has(FROZEN)) aura(g);
        if ((g.has(FIRE) || g.has(RADIANCE)) && g.now >= nextBurn) {
            nextBurn = g.now + g.ticks(1);
            double health = g.bonus("health");
            for (LivingEntity enemy : g.enemies(g.p.position(), BURN_RADIUS)) {
                if (g.has(FIRE)) g.damage(enemy, sunfireDamage(health, MatchUnits.objective(enemy)), "magic_periodic");
                if (g.has(RADIANCE) && enemy.isAlive()) g.damage(enemy, radianceDamage(health, false), "magic_periodic");
            }
        }
        if (g.has(KAENIC)) {
            // Magic damage normally resets this deadline in hurt(). A shield-destroying skill
            // can also remove the layer without dealing magic damage.
            if (magicShieldAt == Long.MAX_VALUE && g.now % g.ticks(1) == 0
                    && ArenaShields.layers(g.p).stream().noneMatch(l -> l.source == g.p && KAENIC.equals(l.key)))
                magicShieldAt = g.now + g.ticks(15);
            if (g.now >= magicShieldAt && ArenaStatuses.shield(g.p, g.p, g.hp() * .15, 0, "permanent", 0, 0, g.now,
                    KAENIC, KAENIC, "magic", "replace", false)) magicShieldAt = Long.MAX_VALUE;
        }
        if (natureStacks > 0 && g.now >= natureUntil) natureStacks = 0;
        if (g.has(DEADMAN)) {
            Vec3 pos = g.p.position();
            if (previous != null) momentum = advance(momentum, pos.subtract(previous).horizontalDistance());
            previous = pos;
            if (momentum >= 100) g.bonus(DEADMAN, "move_speed", 20.0 / 340, .15);
        }
        if (g.has(JAKSHO)) fortify(g);
        if (g.has(DESPAIR)) drain(g);
        if (g.has(WARMOG) && g.now >= nextRegen && g.p.getHealth() < g.hp()) {
            double amount = warmogHealing(g.bonus("health"), g.hp(), recent(g, 8));
            if (amount > 0) {
                nextRegen = g.now + g.ticks(1);
                g.heal(amount);
            }
        }
    }

    private static String heartKey(UUID id) { return "heartsteel/" + id; }

    private void aura(Gear g) {
        boolean updateFrost = g.has(FROZEN) && g.now >= nextAura;
        if (!g.has(HEART) && !updateFrost) return;
        if (updateFrost) nextAura = g.now + g.ticks(.2);
        Set<UUID> near = null;
        if (g.has(HEART) && !chargeSince.isEmpty()) near = new HashSet<>();
        for (LivingEntity enemy : g.enemies(g.p.position(), AURA)) {
            if (!(enemy instanceof ServerPlayer player)) continue;
            UUID id = player.getUUID();
            if (g.has(HEART) && g.ready(heartKey(id))) {
                chargeSince.putIfAbsent(id, g.now);
                if (near != null) near.add(id);
            }
            if (updateFrost) {
                // An aura is continuously reapplied while the emitter remains nearby. A short
                // source lease prevents tenacity gaps and never replaces a stronger attack slow.
                ArenaStatuses.apply(g.p, player, "attack_slow", .20, 6, 1,
                        FROZEN + "/" + g.p.getUUID(), 1, false, g.now);
            }
        }
        if (near != null) chargeSince.keySet().retainAll(near);
    }

    private void fortify(Gear g) {
        if (!g.inCombat(5)) {
            jakshoSince = -1;
            if (fortified) {
                fortified = false;
                jakArmor = jakResist = 0;
                g.refresh();
            }
            return;
        }
        if (jakshoSince < 0) jakshoSince = g.now;
        if (!charged(jakshoSince, g.now, g.ticks(5))) return;
        double armor = resistanceBonus(g.bonus("armor"), jakArmor);
        double resist = resistanceBonus(g.bonus("magic_resist"), jakResist);
        if (!fortified || Math.abs(jakArmor - armor) > .005 || Math.abs(jakResist - resist) > .005) {
            fortified = true;
            jakArmor = armor;
            jakResist = resist;
            g.refresh();
        }
    }

    private boolean recent(Gear g, int seconds) {
        return g.inCombat(seconds) || lastFight >= 0 && g.now - lastFight < g.ticks(seconds);
    }
    private void drain(Gear g) {
        if (!recent(g, 5)) { nextDrain = -1; return; }
        if (nextDrain < 0) nextDrain = g.now + g.ticks(4);
        if (g.now < nextDrain) return;
        nextDrain = g.now + g.ticks(4);
        double total = 0, power = drainDamage(g.level(), g.bonus("health"));
        for (LivingEntity enemy : g.enemies(g.p.position(), 6.5)) {
            double before = effectiveHealth(enemy);
            if (g.damage(enemy, power, "magic")) total += Math.max(0, before - effectiveHealth(enemy));
        }
        if (total > 0) g.heal(total * 2.5);
    }
    private static double effectiveHealth(LivingEntity unit) {
        if (!unit.isAlive() || unit instanceof ServerPlayer p && MatchParticipant.waiting(p)) return 0;
        return unit.getHealth() + unit.getAbsorptionAmount() + ArenaStatuses.shieldAmount(unit);
    }

    @Override public void hit(Gear g, GearHit h, double dealt) {
        if (!(dealt > 0) || h.proc() || h.siege()) return;
        lastFight = g.now;
        if (!h.basic()) return;
        LivingEntity target = h.target();
        if (g.has(HEART) && target instanceof ServerPlayer hero) {
            UUID id = hero.getUUID();
            String key = heartKey(id);
            if (charged(chargeSince.getOrDefault(id, -1L), g.now, g.ticks(3)) && g.ready(key)
                    && ArenaGeometry.centerInRange(g.p, hero, AURA, false)) {
                chargeSince.remove(id);
                g.cd(key, 30);
                double damage = steelDamage(g.bonus("health"));
                if (g.damage(hero, damage, "physical")) {
                    steelHealth += damage * .08;
                    g.refresh();
                }
            }
        }
        if (g.has(DEADMAN) && momentum >= 100) {
            momentum = 0;
            g.bonus(DEADMAN, "move_speed", 0, 0);
            g.damage(target, 40 + g.base("attack_damage"), "physical");
        }
    }

    @Override public double incoming(Gear g, GearHit h, double amount) {
        if (g.has(RANDUIN)) amount = criticalDamage(amount, h.critical());
        if ("magic".equals(h.kind())) {
            // A single non-stacking susceptibility aura on the victim, including magic from allies.
            for (ServerPlayer other : g.room.players()) {
                if (other == g.p || !other.isAlive() || other.isSpectator() || MatchParticipant.waiting(other)
                        || g.room.side(other) == g.room.side(g.p) || !ArenaGeometry.centerInRange(g.p, other, AURA, false)) continue;
                Gear enemy = SeasonGear.get(other);
                if (enemy != null && enemy.has(ABYSSAL)) return amount * 1.12;
            }
        }
        return amount;
    }

    @Override public void hurt(Gear g, GearHit h, double dealt) {
        if (!(dealt > 0)) return;
        lastFight = g.now;
        if ("magic".equals(h.kind())) {
            if (g.has(KAENIC)) magicShieldAt = g.now + g.ticks(15);
            if (g.has(FORCE)) {
                natureStacks = nextNature(natureStacks, natureUntil, g.now);
                natureUntil = g.now + g.ticks(7);
                if (natureStacks == 8) {
                    g.bonus(FORCE, "magic_resist", 70, 7);
                    g.bonus(FORCE, "move_speed", .06, 7);
                }
            }
        }
        if (g.has(THORNS) && h.basic() && !h.proc() && h.source() != null && h.source() != g.p) {
            g.buff(h.source(), "grievous", .40, 3);
            g.damage(h.source(), thorns(g.bonus("armor")), "magic");
        }
    }

    @Override public void control(Gear g, ServerPlayer target, String status) {
        if (!g.has(WINTER) || !g.ready(WINTER) || !winterTrigger(status) || target == null || target == g.p
                || g.room.side(g.p) == g.room.side(target)) return;
        int nearby = 0;
        for (LivingEntity enemy : g.enemies(g.p.position(), AURA)) if (enemy instanceof ServerPlayer) nearby++;
        var resource = obj(ArenaServer.definition(g.p), "resource");
        double mana = str(resource, "type", "none").equals("mana") ? ArenaServer.resource(g.p) : 0;
        if (g.shield(g.p, WINTER, winterShield(g.level(), mana, nearby), 3)) g.cd(WINTER, 8);
    }

    @Override public boolean active(Gear g, String id) {
        if (!RANDUIN.equals(id) || !g.has(RANDUIN)) return false;
        for (LivingEntity target : g.enemies(g.p.position(), 5)) g.buff(target, "slow", .70, 2);
        return true;
    }

    @Override public void kill(Gear g, LivingEntity target) { explode(g, target); }
    @Override public void takedown(Gear g, ServerPlayer victim, boolean assist) {
        if (!assist) explode(g, victim);
    }
    private void explode(Gear g, LivingEntity victim) {
        if (!g.has(RADIANCE) || victim == null || MatchUnits.building(victim)) return;
        double amount = radianceDamage(g.bonus("health"), true);
        for (LivingEntity enemy : g.enemies(victim.position(), BURN_RADIUS))
            if (enemy != victim) g.damage(enemy, amount, "magic");
    }

    @Override public void describe(Gear g, JsonObject out) {
        if (g.has(HEART)) {
            long ready = chargeSince.values().stream().filter(since -> charged(since, g.now, g.ticks(3))).count();
            out.addProperty(HEART, "永久生命 +" + Math.round(steelHealth) + " · 已蓄力 " + ready + " 人");
        }
        if (g.has(DEADMAN)) out.addProperty(DEADMAN, "气势 " + (int)momentum + "/100");
        if (g.has(FORCE)) out.addProperty(FORCE, "吸收 " + natureStacks + "/8");
        if (g.has(JAKSHO)) out.addProperty(JAKSHO, fortified ? "双抗已强化" : "交战5秒后强化");
        if (g.has(KAENIC)) out.addProperty(KAENIC, magicShieldAt == Long.MAX_VALUE ? "魔法护盾已充能"
                : "距魔法护盾 " + (int)Math.ceil(Math.max(0, magicShieldAt - g.now) / (double)g.ticks(1)) + " 秒");
        if (g.has(WARMOG)) out.addProperty(WARMOG, g.bonus("health") >= 2000 ? "生命门槛已达成" : "额外生命不足2000");
    }
}
